package com.ivy.data.drive

import android.accounts.Account
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.ivy.data.DataObserver
import com.ivy.data.DataWriteEvent
import com.ivy.data.backup.BackupDataUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class DriveStatus { READY, REVIEW_COPY, NEEDS_PERMISSION }

data class DriveState(
    val linked: Boolean,
    val automatic: Boolean,
    val status: DriveStatus,
    val lastCopy: Instant?,
    val account: String?,
)

class DrivePermissionRequired : Exception()

/**
 * Stores the user's Ivy Loans backup in their own Google Drive `appDataFolder`.
 *
 * Backup files are written with the [BackupDataUseCase] JSON format so they can be
 * restored by the same code that handles regular file backups. The
 * `drive.appdata` scope keeps the file private to this app.
 */
@Singleton
class DriveBackups @Inject constructor(
    @ApplicationContext context: Context,
    private val backup: BackupDataUseCase,
    private val dataObserver: DataObserver,
) {
    private val prefs = context.getSharedPreferences("drive_backups", Context.MODE_PRIVATE)
    private val authorization by lazy { Identity.getAuthorizationClient(context) }
    private val work by lazy { WorkManager.getInstance(context) }
    private val api by lazy { DriveApi() }
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(readState())
    val state = mutableState.asStateFlow()

    suspend fun requestLink(): AuthorizationResult =
        authorization.authorize(request(chooseAccount = !state.value.linked)).await()

    fun resolveLink(data: Intent): AuthorizationResult =
        authorization.getAuthorizationResultFromIntent(data)

    @Suppress("DEPRECATION")
    suspend fun link(result: AuthorizationResult) = mutex.withLock {
        val token = token(result)
        val account = api.account(token)
        val latest = api.copies(token).firstOrNull()
        val sameAccount = prefs.getString("accountId", null) == account.permissionId
        val acceptedId = if (sameAccount) prefs.getString("acceptedId", null) else null
        val automatic = if (sameAccount) state.value.automatic else true
        val status =
            if (latest != null && latest.id != acceptedId) DriveStatus.REVIEW_COPY
            else DriveStatus.READY

        check(
            prefs.edit().clear()
                .putString("accountId", account.permissionId)
                .putString("accountName", account.email)
                .putString("acceptedId", acceptedId)
                .putString("lastCopy", latest?.modified?.toString())
                .putBoolean("automatic", automatic)
                .putString("status", status.name)
                .commit()
        )
        refresh()
        schedule()
    }

    suspend fun disconnect() = mutex.withLock {
        check(prefs.edit().clear().commit())
        refresh()
        cancelWork()
    }

    suspend fun setAutomatic(enabled: Boolean) = mutex.withLock {
        if (!state.value.linked) return@withLock
        prefs.edit().putBoolean("automatic", enabled).apply()
        refresh()
        schedule()
    }

    suspend fun restore() = mutex.withLock {
        val token = authorizedToken()
        val latest = api.copies(token).firstOrNull() ?: throw NoSuchElementException()
        val bytes = api.download(token, latest.id)
        check(latest.md5 == null || checksum(bytes) == latest.md5)

        backup.importJson(String(bytes, Charsets.UTF_8), replaceLoans = true)
        dataObserver.post(DataWriteEvent.AllDataChange)

        accept(latest)
        schedule()
    }

    /**
     * Uploads this device's data immediately. It also resolves the "copy found on
     * Drive" conflict by explicitly choosing the local data.
     */
    suspend fun keepThisDevice() = mutex.withLock {
        val token = authorizedToken()
        val bytes = snapshotBytes()
        val copies = api.copies(token)
        publish(token, bytes, copies)
        schedule()
    }

    suspend fun sync() = mutex.withLock {
        val state = state.value
        if (!state.linked || !state.automatic || state.status != DriveStatus.READY) {
            return@withLock
        }
        val bytes = snapshotBytes()
        val token = authorizedToken()
        val copies = api.copies(token)
        val latest = copies.firstOrNull()
        if (latest != null && latest.md5 == checksum(bytes)) {
            accept(latest)
            return@withLock
        }
        if (latest != null && latest.id != prefs.getString("acceptedId", null)) {
            prefs.edit().putString("lastCopy", latest.modified.toString()).apply()
            setStatus(DriveStatus.REVIEW_COPY)
            return@withLock
        }
        publish(token, bytes, copies)
    }

    suspend fun permissionRequired() = mutex.withLock {
        if (state.value.linked) setStatus(DriveStatus.NEEDS_PERMISSION)
    }

    private suspend fun snapshotBytes(): ByteArray =
        backup.generateJsonBackup().toByteArray(Charsets.UTF_8)

    private suspend fun publish(token: String, bytes: ByteArray, previous: List<CloudBackup>) {
        val uploaded = api.upload(token, bytes)
        uploaded.md5?.let { check(it == checksum(bytes)) }
        accept(uploaded)
        // Keep the two most recent previous copies. A cleanup failure doesn't undo a backup.
        for (old in previous.drop(2)) {
            try {
                api.delete(token, old.id)
            } catch (_: java.io.IOException) {
                break
            }
        }
    }

    private suspend fun authorizedToken(): String {
        val result = authorization.authorize(request(chooseAccount = false)).await()
        val token = token(result)
        if (api.account(token).permissionId != prefs.getString("accountId", null)) {
            throw DrivePermissionRequired()
        }
        return token
    }

    private fun request(chooseAccount: Boolean): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(APP_DATA_SCOPE))).apply {
            if (chooseAccount) {
                setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
            } else {
                prefs.getString("accountName", null)?.let { setAccount(Account(it, "com.google")) }
            }
        }.build()

    private fun token(result: AuthorizationResult): String {
        if (result.hasResolution() || APP_DATA_SCOPE !in result.grantedScopes) {
            throw DrivePermissionRequired()
        }
        return result.accessToken ?: throw DrivePermissionRequired()
    }

    private fun accept(copy: CloudBackup) {
        prefs.edit()
            .putString("acceptedId", copy.id)
            .putString("lastCopy", copy.modified.toString())
            .putString("status", DriveStatus.READY.name)
            .apply()
        refresh()
    }

    private fun setStatus(status: DriveStatus) {
        prefs.edit().putString("status", status.name).apply()
        refresh()
    }

    private fun refresh() {
        mutableState.value = readState()
    }

    private fun readState() = DriveState(
        linked = prefs.contains("accountId"),
        automatic = prefs.getBoolean("automatic", false),
        status = prefs.getString("status", null)
            ?.let { runCatching { DriveStatus.valueOf(it) }.getOrNull() }
            ?: DriveStatus.READY,
        lastCopy = prefs.getString("lastCopy", null)
            ?.let { runCatching { Instant.parse(it) }.getOrNull() },
        account = prefs.getString("accountName", null),
    )

    private fun schedule() {
        val state = state.value
        if (!state.linked || !state.automatic || state.status != DriveStatus.READY) {
            cancelWork()
            return
        }
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        work.enqueueUniqueWork(
            FIRST_COPY,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<DriveBackupWorker>().setConstraints(online).build(),
        )
        work.enqueueUniquePeriodicWork(
            PERIODIC_COPY,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(online)
                .build(),
        )
    }

    private fun cancelWork() {
        work.cancelUniqueWork(FIRST_COPY)
        work.cancelUniqueWork(PERIODIC_COPY)
    }

    private fun checksum(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val APP_DATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val FIRST_COPY = "ivy-loans-drive-now"
        const val PERIODIC_COPY = "ivy-loans-drive-daily"
    }
}
