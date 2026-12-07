package com.ivy.data.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import java.io.IOException

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DriveBackupEntryPoint {
    fun driveBackups(): DriveBackups
}

class DriveBackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val drive = EntryPointAccessors
            .fromApplication(applicationContext, DriveBackupEntryPoint::class.java)
            .driveBackups()
        return try {
            drive.sync()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: DrivePermissionRequired) {
            drive.permissionRequired()
            Result.success()
        } catch (error: DriveHttpError) {
            when (error.code) {
                401, 403 -> {
                    drive.permissionRequired()
                    Result.success()
                }

                408, 429, in 500..599 -> Result.retry()
                else -> Result.failure()
            }
        } catch (error: ApiException) {
            when (error.statusCode) {
                CommonStatusCodes.NETWORK_ERROR,
                CommonStatusCodes.TIMEOUT,
                CommonStatusCodes.INTERNAL_ERROR -> Result.retry()

                else -> {
                    drive.permissionRequired()
                    Result.success()
                }
            }
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.failure()
        }
    }
}
