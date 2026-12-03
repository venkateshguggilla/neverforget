package com.venky.reminder.backup

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The result of asking Google for access. */
sealed interface DriveAuth {
    data class Granted(val token: String) : DriveAuth

    /** The user has to pick an account or allow access first: launch [intent]. */
    data class NeedsUser(val intent: PendingIntent) : DriveAuth
}

/** The backup file in the user's Drive. */
data class DriveFile(val id: String, val modifiedAt: Long, val sizeBytes: Long)

/**
 * The user's Google Drive, through its hidden app-data folder: only NeverForget can see what's
 * there, and NeverForget can't see anything else in the Drive. Plain HTTPS calls to the Drive
 * REST API, with tokens from Google's authorization API.
 */
class GoogleDrive(private val context: Context) {
    private val client = Identity.getAuthorizationClient(context)

    /** Asks for access, silently when [email] already allowed it. */
    suspend fun authorize(email: String?): DriveAuth {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(SCOPES)
            .apply { if (email != null) setAccount(Account(email, ACCOUNT_TYPE)) }
            .build()
        val result = try {
            client.authorize(request).await()
        } catch (e: ApiException) {
            throw DriveException.from(e)
        }
        return result.toAuth()
    }

    /** Reads the answer once the user has finished the screen from [DriveAuth.NeedsUser]. */
    fun resultFromIntent(data: Intent?): String {
        val result = try {
            client.getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            throw DriveException.from(e)
        }
        return (result.toAuth() as? DriveAuth.Granted)?.token ?: throw DriveException("Google didn't allow access.")
    }

    private fun AuthorizationResult.toAuth(): DriveAuth {
        if (hasResolution()) return DriveAuth.NeedsUser(requireNotNull(pendingIntent))
        val token = accessToken ?: throw DriveException("Google didn't give access to Drive.")
        if (DRIVE_APPDATA !in grantedScopes) throw DriveException("NeverForget needs permission to keep its backup in your Drive.")
        return DriveAuth.Granted(token)
    }

    /** Forgets a token Google rejected, so the next [authorize] fetches a fresh one. */
    suspend fun clearToken(token: String) {
        runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    /** Disconnects: the app's access to this account's Drive is withdrawn. */
    suspend fun revoke(email: String) {
        runCatching {
            client.revokeAccess(
                RevokeAccessRequest.builder().setAccount(Account(email, ACCOUNT_TYPE)).setScopes(SCOPES).build()
            ).await()
        }.onFailure { Log.w(TAG, "Revoke failed", it) }
    }

    suspend fun email(token: String): String =
        JSONObject(request(token, "GET", "https://www.googleapis.com/oauth2/v3/userinfo")).getString("email")

    /** The backup file, or null when this account has none. */
    suspend fun find(token: String): DriveFile? {
        val q = URLEncoder.encode("name = '$FILE_NAME' and trashed = false", "UTF-8")
        val url = "$FILES?spaces=appDataFolder&q=$q&orderBy=modifiedTime%20desc&fields=files(id,modifiedTime,size)"
        val files = JSONObject(request(token, "GET", url)).optJSONArray("files") ?: return null
        if (files.length() == 0) return null
        val f = files.getJSONObject(0)
        return DriveFile(f.getString("id"), Instant.parse(f.getString("modifiedTime")).toEpochMilli(), f.optLong("size"))
    }

    /** Writes [json] over the existing backup, or creates it in the app folder. */
    suspend fun upload(token: String, existingId: String?, json: String) {
        if (existingId != null) {
            request(token, "PATCH", "$UPLOAD/$existingId?uploadType=media", body = json, contentType = JSON)
            return
        }
        val boundary = "neverforget${System.nanoTime()}"
        val metadata = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder"))
        val body = buildString {
            append("--$boundary\r\nContent-Type: $JSON\r\n\r\n$metadata\r\n")
            append("--$boundary\r\nContent-Type: $JSON\r\n\r\n$json\r\n")
            append("--$boundary--")
        }
        request(token, "POST", "$UPLOAD?uploadType=multipart", body = body, contentType = "multipart/related; boundary=$boundary")
    }

    suspend fun download(token: String, id: String): String = request(token, "GET", "$FILES/$id?alt=media")

    private suspend fun request(
        token: String,
        method: String,
        url: String,
        body: String? = null,
        contentType: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            // HttpURLConnection has no PATCH; Google APIs accept the override header.
            if (method == "PATCH") {
                conn.requestMethod = "POST"
                conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                conn.requestMethod = method
            }
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            if (code == 401) throw DriveException.Unauthorized()
            if (code !in 200..299) {
                val detail = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.w(TAG, "$method $url -> $code $detail")
                throw DriveException(if (code == 403) "Google Drive refused the request. Is the Drive API turned on for this app?" else "Google Drive error ($code).")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            throw DriveException("Couldn't reach Google Drive. Check your connection.", e)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TAG = "GoogleDrive"
        private const val ACCOUNT_TYPE = "com.google"
        private const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        private val SCOPES = listOf(Scope(DRIVE_APPDATA), Scope("https://www.googleapis.com/auth/userinfo.email"))
        private const val FILES = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FILE_NAME = "neverforget-backup.json"
        private const val JSON = "application/json; charset=UTF-8"
        private const val TIMEOUT_MS = 20_000
    }
}

open class DriveException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The token expired or was withdrawn. */
    class Unauthorized : DriveException("Google sign-in expired.")

    companion object {
        fun from(e: ApiException) = DriveException(
            when (e.statusCode) {
                // The app isn't registered with Google (no OAuth client for this package + signing key).
                CommonStatusCodes.DEVELOPER_ERROR ->
                    "Google sign-in isn't set up for this app yet. It needs an OAuth client in Google Cloud for this app."
                CommonStatusCodes.NETWORK_ERROR -> "Couldn't reach Google. Check your connection."
                CommonStatusCodes.CANCELED -> "Sign-in was cancelled."
                else -> "Google sign-in failed (${e.statusCode})."
            },
            e,
        )
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
