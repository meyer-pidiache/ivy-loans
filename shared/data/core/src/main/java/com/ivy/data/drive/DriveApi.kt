package com.ivy.data.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

private val apiRoot = "https://www.googleapis.com/drive/v3".toHttpUrl()
private val uploadRoot = "https://www.googleapis.com/upload/drive/v3".toHttpUrl()
private val jsonMime = "application/json".toMediaType()
private const val BACKUP_NAME = "ivy-loans-backup.json"

internal data class DriveAccount(val permissionId: String, val email: String?)
internal data class CloudBackup(val id: String, val modified: Instant, val md5: String?)
class DriveHttpError(val code: Int) : IOException("Drive HTTP $code")

internal class DriveApi {
    private val client = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun account(token: String): DriveAccount {
        val url = apiRoot.newBuilder()
            .addPathSegment("about")
            .addQueryParameter("fields", "user(permissionId,emailAddress)")
            .build()
        return call(Request.Builder().url(url), token) {
            val user = JSONObject(it.body!!.string()).getJSONObject("user")
            DriveAccount(
                permissionId = user.getString("permissionId"),
                email = user.optString("emailAddress").takeIf(String::isNotBlank)
            )
        }
    }

    suspend fun copies(token: String): List<CloudBackup> {
        val url = apiRoot.newBuilder().addPathSegment("files")
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "name = '$BACKUP_NAME'")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("pageSize", "10")
            .addQueryParameter("fields", "files(id,modifiedTime,md5Checksum)")
            .build()
        return call(Request.Builder().url(url), token) { response ->
            val list = JSONObject(response.body!!.string()).getJSONArray("files")
            List(list.length()) { index -> list.getJSONObject(index).toBackup() }
        }
    }

    suspend fun upload(token: String, bytes: ByteArray): CloudBackup {
        val url = uploadRoot.newBuilder().addPathSegment("files")
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id,modifiedTime,md5Checksum")
            .build()
        val metadata = JSONObject()
            .put("name", BACKUP_NAME)
            .put("parents", JSONArray().put("appDataFolder"))
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(metadata.toString().toRequestBody(jsonMime))
            .addPart(bytes.toRequestBody(jsonMime))
            .build()
        return call(Request.Builder().url(url).post(body), token) {
            JSONObject(it.body!!.string()).toBackup()
        }
    }

    suspend fun download(token: String, id: String): ByteArray {
        val url = apiRoot.newBuilder()
            .addPathSegment("files")
            .addPathSegment(id)
            .addQueryParameter("alt", "media")
            .build()
        return call(Request.Builder().url(url), token) { it.body!!.bytes() }
    }

    suspend fun delete(token: String, id: String) {
        val url = apiRoot.newBuilder()
            .addPathSegment("files")
            .addPathSegment(id)
            .build()
        call(Request.Builder().url(url).delete(), token) { Unit }
    }

    private suspend fun <T> call(
        request: Request.Builder,
        token: String,
        read: (Response) -> T
    ): T = withContext(Dispatchers.IO) {
        client.newCall(request.header("Authorization", "Bearer $token").build()).execute().use {
            if (!it.isSuccessful) throw DriveHttpError(it.code)
            read(it)
        }
    }

    private fun JSONObject.toBackup() = CloudBackup(
        id = getString("id"),
        modified = Instant.parse(getString("modifiedTime")),
        md5 = optString("md5Checksum").takeIf(String::isNotBlank)
    )
}
