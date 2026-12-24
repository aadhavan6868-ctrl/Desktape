package com.example.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.AudioSourceType
import com.example.data.Track
import com.example.data.defaultPastelHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class DriveAuthExpiredException(message: String = "Google Drive session expired. Tap Reconnect Drive.") :
    IllegalStateException(message)

object GoogleDriveService {

    private const val USER_AGENT = "Desktape/1.0 (Android)"
    private const val DRIVE_API = "https://www.googleapis.com/drive/v3/files"

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    /**
     * Explicit audio MIME mapping to avoid dynamic MimeMap sniffing on Android.
     */
    fun explicitAudioMimeFor(nameOrUrl: String): String {
        val clean = nameOrUrl.substringBefore("?").lowercase(Locale.ROOT)
        return when {
            clean.endsWith(".mp3") -> "audio/mpeg"
            clean.endsWith(".m4a") || clean.endsWith(".mp4") || clean.endsWith(".aac") -> "audio/mp4"
            clean.endsWith(".wav") -> "audio/wav"
            clean.endsWith(".flac") -> "audio/flac"
            clean.endsWith(".ogg") || clean.endsWith(".opus") -> "audio/ogg"
            else -> "audio/mp4"
        }
    }

    fun extensionForMimeOrName(mimeType: String?, fileName: String): String {
        val lowerMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        val lowerName = fileName.lowercase(Locale.ROOT)
        return when {
            lowerMime.contains("mpeg") || lowerName.endsWith(".mp3") -> "mp3"
            lowerMime.contains("wav") || lowerName.endsWith(".wav") -> "wav"
            lowerMime.contains("flac") || lowerName.endsWith(".flac") -> "flac"
            lowerMime.contains("ogg") || lowerName.endsWith(".ogg") -> "ogg"
            lowerName.endsWith(".mp4") -> "mp4"
            else -> "m4a"
        }
    }

    /**
     * Escapes single quotes and backslashes for Drive v3 query strings.
     */
    fun escapeDriveQuery(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'").trim()

    fun buildOAuthUrl(clientId: String): String {
        val cid = URLEncoder.encode(clientId.trim(), "UTF-8")
        val scope = URLEncoder.encode("https://www.googleapis.com/auth/drive.readonly", "UTF-8")
        val redirect = URLEncoder.encode("https://developers.google.com/oauthplayground", "UTF-8")
        return "https://accounts.google.com/o/oauth2/v2/auth?client_id=$cid&redirect_uri=$redirect&response_type=token&scope=$scope&prompt=consent"
    }

    fun openDriveOAuthInBrowser(context: Context, clientId: String): Boolean {
        if (clientId.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(buildOAuthUrl(clientId))
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /**
     * Lists audio files (.mp3, .m4a, .wav, .flac) from the specified Google Drive folder using API v3.
     */
    suspend fun listAudioFilesInFolder(
        accessToken: String,
        folderName: String
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = accessToken.trim()
            if (token.isBlank()) throw DriveAuthExpiredException("Connect Google Drive first.")

            val safeFolder = escapeDriveQuery(folderName.ifBlank { "My Music" })
            val folderQuery = "name = '$safeFolder' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
            val folderUrl = "$DRIVE_API?q=${URLEncoder.encode(folderQuery, "UTF-8")}&fields=files(id,name)&pageSize=5"
            val folderReq = Request.Builder()
                .url(folderUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .build()

            var folderId: String? = null
            apiClient.newCall(folderReq).execute().use { resp ->
                if (resp.code == 401) throw DriveAuthExpiredException()
                if (resp.code == 429) throw IllegalStateException("Drive rate limit hit. Please try again shortly.")
                if (!resp.isSuccessful) throw IllegalStateException("Google Drive error (HTTP ${resp.code})")
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    folderId = files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
                }
            }

            val audioFilter = "(mimeType contains 'audio/' or name contains '.mp3' or name contains '.m4a' or name contains '.wav' or name contains '.flac') and trashed = false"
            val finalQuery = if (folderId != null) "'${escapeDriveQuery(folderId!!)}' in parents and $audioFilter" else audioFilter
            val listUrl = "$DRIVE_API?q=${URLEncoder.encode(finalQuery, "UTF-8")}&fields=files(id,name,mimeType,size)&pageSize=50"
            val listReq = Request.Builder()
                .url(listUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .build()

            apiClient.newCall(listReq).execute().use { resp ->
                if (resp.code == 401) throw DriveAuthExpiredException()
                if (resp.code == 429) throw IllegalStateException("Drive rate limit hit. Try again in a moment.")
                if (!resp.isSuccessful) throw IllegalStateException("Google Drive list failed (HTTP ${resp.code})")
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                val tracks = mutableListOf<Track>()
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val f = files.optJSONObject(i) ?: continue
                        val fid = f.optString("id").trim()
                        val rawName = f.optString("name").trim()
                        if (fid.isBlank() || rawName.isBlank()) continue
                        val size = f.optString("size").toLongOrNull() ?: 0L
                        val mime = f.optString("mimeType").ifBlank { explicitAudioMimeFor(rawName) }
                        val titleNoExt = rawName.substringBeforeLast(".").replace("_", " ").trim()
                        tracks.add(
                            Track(
                                id = "drv_$fid",
                                title = titleNoExt.ifBlank { rawName },
                                artist = "Google Drive • ${mime.substringAfter("/")}",
                                album = folderName.ifBlank { "My Music" },
                                durationMs = 0L,
                                sourceType = AudioSourceType.DRIVE,
                                sourceUri = "$DRIVE_API/$fid?alt=media",
                                fileSizeBytes = size,
                                artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[i % 4],
                                accentColorHex = defaultPastelHex(i),
                                stickerBadge = if (i == 0) "CLOUD" else ""
                            )
                        )
                    }
                }
                tracks
            }
        }
    }

    /**
     * Downloads a Google Drive audio file atomically into app internal storage for offline playback & EQ support.
     */
    suspend fun downloadDriveTrackToInternal(
        context: Context,
        track: Track,
        accessToken: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var tmpFile: File? = null
        runCatching {
            val token = accessToken.trim()
            if (token.isBlank()) throw DriveAuthExpiredException("Connect Google Drive first.")
            if (context.filesDir.usableSpace < 20L * 1024L * 1024L) {
                throw IllegalStateException("Storage is running low — free up space before downloading.")
            }

            val dir = File(context.filesDir, "downloads").apply { mkdirs() }
            val safeName = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val ext = extensionForMimeOrName(null, track.title + if (track.artist.contains("mpeg")) ".mp3" else ".m4a")
            val outFile = File(dir, "$safeName.$ext")
            val temp = File(dir, "$safeName.$ext.tmp")
            tmpFile = temp

            val req = Request.Builder()
                .url(track.sourceUri)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw DriveAuthExpiredException()
                if (!resp.isSuccessful) throw IllegalStateException("Drive download failed (HTTP ${resp.code})")
                val body = resp.body ?: throw IllegalStateException("Empty Drive file response")
                val total = body.contentLength().takeIf { it > 0L } ?: track.fileSizeBytes
                var copied = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            copied += read
                            if (total > 0L) onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                            else onProgress(0.5f)
                        }
                    }
                }
                if (copied <= 0L) throw IllegalStateException("Downloaded Drive file was empty")
            }
            if (outFile.exists()) outFile.delete()
            if (!temp.renameTo(outFile)) {
                temp.copyTo(outFile, overwrite = true)
                temp.delete()
            }
            onProgress(1f)
            outFile
        }.onFailure {
            runCatching { tmpFile?.delete() }
        }
    }
}
