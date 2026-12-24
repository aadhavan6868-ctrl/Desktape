package com.example.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.AppSettings
import com.example.data.AudioSourceType
import com.example.data.LyricLine
import com.example.data.MoodTag
import com.example.data.Playlist
import com.example.data.Track
import com.example.data.defaultPastelHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.ln

data class RankedTrackCandidate(
    val track: Track,
    val playCount: Long = 0L,
    val year: Int = 9999
)

object OnlineBridgeService {

    private const val USER_AGENT = "Desktape/1.0 (Android)"
    private const val PRIMARY_SAAVN_API = "https://jiosavan-api-with-playlist.vercel.app"
    private const val FALLBACK_SAAVN_API = "https://saavn.sumit.co"

    private val NON_ORIGINAL_PENALTY_TERMS = listOf(
        "sped up",
        "speed up",
        "slowed",
        "reverb",
        "nightcore",
        "remix",
        "rmix",
        "cover",
        "karaoke",
        "instrumental",
        "tribute",
        "lullaby",
        "live",
        "acoustic",
        "parody",
        "piano version",
        "piano cover",
        "violin",
        "bossa",
        "8d audio",
        "8d ",
        "lo-fi",
        "lofi",
        "mashup",
        "chipmunk",
        "bass boosted",
        "techno version",
        "bridgerton",
        "music box",
        "backing track",
        "ringtone",
        "in the style of"
    )

    // Fast 6s timeout for API search/stream rotation & LRCLIB lookups
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Generous read timeout solely for downloading full audio files
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Session cache of tracks that returned 404 / empty on LRCLIB so we never hammer them twice
    private val lrclibMissCache = ConcurrentHashMap.newKeySet<String>()

    /**
     * Checks whether a URL points directly to a playable audio stream file (rather than a Piped API endpoint).
     */
    fun isDirectAudioStreamUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("http")) return false
        if (url.contains("/streams/", ignoreCase = true)) return false
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains(".mp4") ||
            lower.contains(".m4a") ||
            lower.contains(".mp3") ||
            lower.contains(".aac") ||
            lower.contains(".wav") ||
            lower.contains(".flac") ||
            lower.contains(".ogg") ||
            lower.contains("saavncdn.com") ||
            lower.contains("googlevideo.com")
    }

    /**
     * Decodes common HTML named and numeric entities returned by music catalog APIs.
     */
    fun decodeHtmlEntities(raw: String): String {
        if (!raw.contains('&')) return raw
        var s = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        s = Regex("&#(\\d+);").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
        s = Regex("&#x([0-9a-fA-F]+);").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
        return s
    }

    private fun normalizeText(input: String): String =
        input.lowercase(Locale.ROOT)
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun primaryArtistOf(artist: String): String =
        artist.substringBefore(",").substringBefore("&").substringBefore(" feat").substringBefore(" ft.").trim()

    /**
     * Ranks search candidates so the official original studio track by the original artist
     * always rises to #1, demoting covers, sped-up, slowed, remix, karaoke, and live versions
     * unless the user explicitly searched for them. Also deduplicates compilation re-uploads.
     */
    fun rankAndDeduplicateTracks(
        query: String,
        candidates: List<RankedTrackCandidate>
    ): List<Track> {
        if (candidates.isEmpty()) return emptyList()
        val normQuery = normalizeText(query)
        val rawQueryLower = query.lowercase(Locale.ROOT)
        val queryTokens = normQuery.split(" ").filter { it.length >= 2 }

        // Compute normalized score for each candidate
        val scored = candidates.map { c ->
            val t = c.track
            val titleRawLower = t.title.lowercase(Locale.ROOT)
            val albumRawLower = t.album.lowercase(Locale.ROOT)
            val artistRawLower = t.artist.lowercase(Locale.ROOT)
            val normTitle = normalizeText(t.title)
            val normArtist = normalizeText(t.artist)
            val normAlbum = normalizeText(t.album)

            var score = 0.0

            // Title match quality
            when {
                normTitle == normQuery -> score += 120.0
                normQuery.isNotBlank() && normQuery.contains(normTitle) && normTitle.length >= 3 -> score += 85.0
                normQuery.isNotBlank() && normTitle.startsWith(normQuery) -> score += 75.0
                normQuery.isNotBlank() && normTitle.contains(normQuery) -> score += 55.0
            }

            // Token overlap across title + artist
            if (queryTokens.isNotEmpty()) {
                val combined = "$normTitle $normArtist"
                val matched = queryTokens.count { tok -> combined.contains(tok) }
                score += (matched.toDouble() / queryTokens.size.toDouble()) * 65.0
                val artistMatched = queryTokens.count { tok -> normArtist.contains(tok) }
                if (artistMatched > 0) score += 25.0 * artistMatched
            }

            // Original single / album bonus (song name matches album name)
            if (normAlbum.isNotBlank() && normTitle.isNotBlank()) {
                when {
                    normAlbum == normTitle -> score += 28.0
                    normAlbum == "$normTitle ep" -> score += 18.0
                }
            }

            // Penalize compilation albums unless query mentions them
            if ((albumRawLower.contains("viral") ||
                    albumRawLower.contains("greatest hits") ||
                    albumRawLower.contains("karaoke") ||
                    albumRawLower.contains("covers") ||
                    albumRawLower.contains("workout") ||
                    albumRawLower.contains("party mix") ||
                    albumRawLower.contains("season ")) &&
                !rawQueryLower.contains("hits") &&
                !rawQueryLower.contains("cover") &&
                !rawQueryLower.contains("karaoke")
            ) {
                score -= 22.0
            }

            // Strong penalty for non-original variants unless explicitly requested
            val combinedRaw = "$titleRawLower $albumRawLower $artistRawLower"
            for (term in NON_ORIGINAL_PENALTY_TERMS) {
                val cleanTerm = term.trim()
                if (combinedRaw.contains(term) && !rawQueryLower.contains(cleanTerm)) {
                    score -= 110.0
                }
            }

            // Popularity signal (log-scaled play count — huge discriminator between official & cover!)
            if (c.playCount > 0L) {
                score += ln(c.playCount.toDouble() + 1.0) * 14.0
            }

            // Slight preference for original earlier release year among equal plays
            if (c.year in 1950..2100) {
                score += ((2030 - c.year).coerceIn(0, 80)) * 0.15
            }

            // Slight preference for full-length song durations (90s..480s)
            val durSec = t.durationMs / 1000L
            if (durSec in 90L..480L) score += 8.0

            c to score
        }.sortedByDescending { it.second }

        // Deduplicate compilation re-uploads sharing normalized title + primary artist + ~duration
        val deduped = mutableListOf<RankedTrackCandidate>()
        for ((cand, _) in scored) {
            val normTitle = normalizeText(cand.track.title)
            val normPrimArtist = normalizeText(primaryArtistOf(cand.track.artist))
            val durSec = cand.track.durationMs / 1000L
            val isDup = deduped.any { kept ->
                normalizeText(kept.track.title) == normTitle &&
                    normalizeText(primaryArtistOf(kept.track.artist)) == normPrimArtist &&
                    (durSec == 0L || kept.track.durationMs == 0L || abs(durSec - kept.track.durationMs / 1000L) <= 4L)
            }
            if (!isDup) deduped.add(cand)
        }

        return deduped.mapIndexed { idx, cand ->
            cand.track.copy(
                accentColorHex = defaultPastelHex(idx),
                artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[idx % 4],
                stickerBadge = if (idx == 0) "TOP" else ""
            )
        }
    }

    /**
     * Primary hybrid search: fetches high-quality 320kbps AAC MP4 tracks with official 500x500 artwork,
     * falls back to mirror & user-configured Piped instances, and ranks official originals at #1.
     */
    suspend fun searchOnlineMusic(
        query: String,
        pipedInstances: List<String>
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())

        var lastError: Exception? = null

        // 1. Primary high-quality catalog (320kbps AAC MP4 + 500x500 official art)
        for (base in listOf(PRIMARY_SAAVN_API, FALLBACK_SAAVN_API)) {
            val res = searchSaavnCatalog(base, cleanQuery)
            if (res.isSuccess) {
                val ranked = res.getOrThrow()
                if (ranked.isNotEmpty()) {
                    return@withContext Result.success(ranked)
                }
            } else {
                lastError = res.exceptionOrNull() as? Exception
            }
        }

        // 2. Secondary fallback: user-configured Piped instances
        val piped = searchPiped(cleanQuery, pipedInstances)
        if (piped.isSuccess && !piped.getOrNull().isNullOrEmpty()) {
            return@withContext piped
        }
        Result.failure(
            piped.exceptionOrNull() ?: lastError ?: IllegalStateException("All online music sources unavailable")
        )
    }

    private fun searchSaavnCatalog(baseUrl: String, query: String): Result<List<Track>> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("$baseUrl/api/search/songs?query=$encoded&limit=18")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: return@runCatching emptyList()
            val results = dataObj.optJSONArray("results") ?: return@runCatching emptyList()
            val candidates = mutableListOf<RankedTrackCandidate>()
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue

                val downloadArr = obj.optJSONArray("downloadUrl") ?: JSONArray()
                val bestAudioUrl = pickBestQualityUrl(downloadArr) ?: continue

                val imageArr = obj.optJSONArray("image") ?: JSONArray()
                val bestArtUrl = pickHighestResImage(imageArr)

                val title = decodeHtmlEntities(obj.optString("name").ifBlank { "Untitled" })
                val albumName = decodeHtmlEntities(obj.optJSONObject("album")?.optString("name").orEmpty())
                    .ifBlank { "Single" }
                val primaryArtists = obj.optJSONObject("artists")?.optJSONArray("primary")
                val artist = buildString {
                    if (primaryArtists != null && primaryArtists.length() > 0) {
                        for (j in 0 until minOf(primaryArtists.length(), 3)) {
                            val nm = decodeHtmlEntities(primaryArtists.optJSONObject(j)?.optString("name").orEmpty())
                            if (nm.isNotBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(nm)
                            }
                        }
                    }
                }.ifBlank { "Unknown Artist" }

                val durationSec = obj.optLong("duration", 0L).coerceAtLeast(0L)
                val playCount = if (obj.isNull("playCount")) 0L else obj.optLong("playCount", 0L)
                val year = obj.optString("year").toIntOrNull() ?: 9999

                candidates.add(
                    RankedTrackCandidate(
                        track = Track(
                            id = "sn_$id",
                            title = title,
                            artist = artist,
                            album = albumName,
                            durationMs = durationSec * 1000L,
                            sourceType = AudioSourceType.ONLINE,
                            sourceUri = bestAudioUrl,
                            artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[i % 4],
                            artworkUri = bestArtUrl,
                            accentColorHex = defaultPastelHex(i),
                            stickerBadge = ""
                        ),
                        playCount = playCount,
                        year = year
                    )
                )
            }
            rankAndDeduplicateTracks(query, candidates)
        }
    }

    private fun pickBestQualityUrl(arr: JSONArray): String? {
        var bestUrl: String? = null
        var bestScore = -1
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (!url.startsWith("http")) continue
            val q = item.optString("quality").lowercase(Locale.ROOT)
            val kbps = Regex("(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: i
            if (kbps >= bestScore) {
                bestScore = kbps
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun pickHighestResImage(arr: JSONArray): String? {
        var bestUrl: String? = null
        var bestRes = -1
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (!url.startsWith("http")) continue
            val q = item.optString("quality").lowercase(Locale.ROOT)
            val res = Regex("(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: i
            if (res >= bestRes) {
                bestRes = res
                bestUrl = url
            }
        }
        return bestUrl
    }

    /**
     * Searches audio tracks across a configurable list of Piped API instances
     * with automatic fallback rotation if an instance fails or times out.
     */
    suspend fun searchPiped(
        query: String,
        instances: List<String>
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        var lastError: Exception? = null
        for (rawBase in instances) {
            val base = rawBase.trim().trimEnd('/')
            if (!base.startsWith("http")) continue
            try {
                val req = Request.Builder()
                    .url("$base/search?q=$encoded&filter=music_songs")
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val items = json.optJSONArray("items") ?: JSONArray()
                    val candidates = mutableListOf<RankedTrackCandidate>()
                    for (i in 0 until minOf(items.length(), 15)) {
                        val obj = items.optJSONObject(i) ?: continue
                        val urlPath = obj.optString("url")
                        val videoId = urlPath.substringAfter("v=", "").ifBlank {
                            urlPath.substringAfterLast("/").takeIf { it.length >= 6 } ?: ""
                        }
                        if (videoId.isBlank()) continue
                        val title = decodeHtmlEntities(obj.optString("title").ifBlank { "Untitled" })
                        val artist = decodeHtmlEntities(obj.optString("uploaderName").ifBlank { "Unknown Artist" })
                        val durationSec = obj.optLong("duration", 0L)
                        val thumb = obj.optString("thumbnail").takeIf { it.startsWith("http") }
                        candidates.add(
                            RankedTrackCandidate(
                                track = Track(
                                    id = "yt_$videoId",
                                    title = title,
                                    artist = artist,
                                    album = "Online Stream",
                                    durationMs = durationSec * 1000L,
                                    sourceType = AudioSourceType.ONLINE,
                                    sourceUri = "$base/streams/$videoId",
                                    artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[i % 4],
                                    artworkUri = thumb,
                                    accentColorHex = defaultPastelHex(i),
                                    youtubeVideoId = videoId
                                )
                            )
                        )
                    }
                    if (candidates.isNotEmpty()) {
                        return@withContext Result.success(rankAndDeduplicateTracks(query, candidates))
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("All Piped instances unavailable"))
    }

    /**
     * Resolves the best audio-only stream URL from Piped with fallback instance rotation.
     * Strongly prefers mp4/m4a streams for Android MediaPlayer compatibility.
     */
    suspend fun resolvePipedAudioStream(
        videoId: String,
        instances: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (rawBase in instances) {
            val base = rawBase.trim().trimEnd('/')
            if (!base.startsWith("http")) continue
            try {
                val req = Request.Builder()
                    .url("$base/streams/$videoId")
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val streams = json.optJSONArray("audioStreams") ?: JSONArray()
                    var bestMp4Url: String? = null
                    var bestMp4Bitrate = -1
                    var bestOtherUrl: String? = null
                    var bestOtherBitrate = -1
                    for (i in 0 until streams.length()) {
                        val s = streams.optJSONObject(i) ?: continue
                        val url = s.optString("url")
                        if (!url.startsWith("http")) continue
                        val mime = s.optString("mimeType").lowercase(Locale.ROOT)
                        val bitrate = s.optInt("bitrate", 0)
                        if (mime.contains("mp4") || mime.contains("m4a")) {
                            if (bitrate > bestMp4Bitrate) {
                                bestMp4Bitrate = bitrate
                                bestMp4Url = url
                            }
                        } else if (bitrate > bestOtherBitrate) {
                            bestOtherBitrate = bitrate
                            bestOtherUrl = url
                        }
                    }
                    val chosen = bestMp4Url ?: bestOtherUrl
                    if (chosen != null) {
                        return@withContext Result.success(chosen)
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("Could not resolve audio stream"))
    }

    /**
     * Downloads an audio stream to internal app storage atomically (.tmp -> final) with live progress updates.
     */
    suspend fun downloadTrackToInternal(
        context: Context,
        track: Track,
        instances: List<String>,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var tmpFile: File? = null
        runCatching {
            if (context.filesDir.usableSpace < 20L * 1024L * 1024L) {
                throw IllegalStateException("Storage is running low — free up space before downloading.")
            }
            val streamUrl = when {
                isDirectAudioStreamUrl(track.sourceUri) -> track.sourceUri
                track.sourceType == AudioSourceType.ONLINE && !track.youtubeVideoId.isNullOrBlank() ->
                    resolvePipedAudioStream(track.youtubeVideoId, instances).getOrThrow()
                track.sourceUri.startsWith("http") -> track.sourceUri
                !track.localFilePath.isNullOrBlank() -> {
                    val existing = File(track.localFilePath)
                    if (existing.exists()) {
                        onProgress(1f)
                        return@runCatching existing
                    }
                    throw IllegalStateException("Source file missing")
                }
                else -> throw IllegalStateException("No downloadable URL on this track")
            }

            val dir = File(context.filesDir, "downloads").apply { mkdirs() }
            val safeName = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val ext = when {
                streamUrl.contains(".mp3", ignoreCase = true) -> "mp3"
                streamUrl.contains(".wav", ignoreCase = true) -> "wav"
                streamUrl.contains(".flac", ignoreCase = true) -> "flac"
                streamUrl.contains(".mp4", ignoreCase = true) -> "mp4"
                else -> "m4a"
            }
            val outFile = File(dir, "$safeName.$ext")
            val temp = File(dir, "$safeName.$ext.tmp")
            tmpFile = temp

            val req = Request.Builder().url(streamUrl).header("User-Agent", USER_AGENT).build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: throw IllegalStateException("Empty download body")
                val total = body.contentLength()
                var copied = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            copied += read
                            if (total > 0L) {
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                            } else {
                                onProgress(0.5f)
                            }
                        }
                    }
                }
                if (copied <= 0L) throw IllegalStateException("Downloaded file was empty")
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

    /**
     * Strips leading track numbers, file extensions, and common noise tags like (Slowed) or [Official Video]
     * before querying LRCLIB so matches succeed reliably.
     */
    fun cleanLyricsQuery(raw: String): String {
        var s = decodeHtmlEntities(raw).trim()
        s = s.replace(Regex("""\.(mp3|m4a|wav|flac|mp4|ogg)$""", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""^\s*\d{1,3}\s*[-_.]\s*"""), "")
        s = s.replace(
            Regex(
                """\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|lyrics?|visualizer|slowed(?:\s*\+\s*reverb)?|sped\s*up|reverb|nightcore|remaster(?:ed)?(?:\s*\d{4})?|hd|4k|hq|explicit|clean|audio|video)\s*[\)\]]""",
                RegexOption.IGNORE_CASE
            ),
            ""
        )
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    /**
     * Auto-fetches synced lyrics from LRCLIB on demand with noise stripping, primary-artist/search fallbacks,
     * and a session miss cache so 404 tracks aren't re-requested repeatedly.
     */
    suspend fun fetchSyncedLyrics(title: String, artist: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = cleanLyricsQuery(title)
            val cleanArtist = decodeHtmlEntities(artist).trim()
            val primary = primaryArtistOf(cleanArtist)
            val cacheKey = "${cleanTitle.lowercase(Locale.ROOT)}|${primary.lowercase(Locale.ROOT)}"
            if (lrclibMissCache.contains(cacheKey)) {
                throw IllegalStateException("No lyrics available for this track")
            }

            // 1. Exact match with full artist, then primary artist for collaborations
            val artistCandidates = listOf(cleanArtist, primary).distinct().filter { it.isNotBlank() }
            for (art in artistCandidates) {
                val t = URLEncoder.encode(cleanTitle, "UTF-8")
                val a = URLEncoder.encode(art, "UTF-8")
                val found = runCatching {
                    val req = Request.Builder()
                        .url("https://lrclib.net/api/get?track_name=$t&artist_name=$a")
                        .header("User-Agent", USER_AGENT)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.code == 429) return@use null
                        if (!resp.isSuccessful) return@use null
                        val json = JSONObject(resp.body?.string().orEmpty())
                        extractLyricsField(json)
                    }
                }.getOrNull()
                if (!found.isNullOrBlank()) return@runCatching found
            }

            // 2. Fuzzy search fallback for punctuation differences (e.g. "APT." / "Rosé")
            val q = URLEncoder.encode("$cleanTitle $primary".trim(), "UTF-8")
            val searchReq = Request.Builder()
                .url("https://lrclib.net/api/search?q=$q")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(searchReq).execute().use { resp ->
                if (resp.code == 404) {
                    lrclibMissCache.add(cacheKey)
                    throw IllegalStateException("No lyrics available for this track")
                }
                if (!resp.isSuccessful) throw IllegalStateException("Lyrics lookup unavailable (HTTP ${resp.code})")
                val arr = JSONArray(resp.body?.string().orEmpty())
                var plainFallback: String? = null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics")
                    if (synced.isNotBlank() && synced != "null") return@runCatching synced
                    val plain = obj.optString("plainLyrics")
                    if (plainFallback == null && plain.isNotBlank() && plain != "null") plainFallback = plain
                }
                plainFallback ?: run {
                    lrclibMissCache.add(cacheKey)
                    throw IllegalStateException("No lyrics available for this track")
                }
            }
        }
    }

    private fun extractLyricsField(json: JSONObject): String? {
        val synced = json.optString("syncedLyrics")
        if (synced.isNotBlank() && synced != "null") return synced
        val plain = json.optString("plainLyrics")
        if (plain.isNotBlank() && plain != "null") return plain
        return null
    }

    fun parseLrc(lrcRaw: String?): List<LyricLine> {
        if (lrcRaw.isNullOrBlank()) return emptyList()
        val timeRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
        val lines = mutableListOf<LyricLine>()
        var plainIndex = 0
        for (rawLine in lrcRaw.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val match = timeRegex.find(trimmed)
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = trimmed.replace(timeRegex, "").trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(min * 60_000L + sec * 1000L + ms, text))
                }
            } else if (!trimmed.startsWith("[")) {
                lines.add(LyricLine(plainIndex * 3500L, trimmed))
                plainIndex++
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /**
     * Parses Exportify Spotify CSV backup or generic "Track Name, Artist Name, Album Name, Track URI" CSV.
     */
    fun parseSpotifyCsv(csvContent: String): List<Track> {
        val rows = csvContent.lines().filter { it.isNotBlank() }
        if (rows.size < 2) return emptyList()
        val headers = splitCsvLine(rows.first()).map { it.lowercase(Locale.ROOT) }
        val titleIdx = headers.indexOfFirst { it.contains("track name") || it == "title" || it == "name" }.takeIf { it >= 0 } ?: 0
        val artistIdx = headers.indexOfFirst { it.contains("artist") }.takeIf { it >= 0 } ?: 1
        val albumIdx = headers.indexOfFirst { it.contains("album") }.takeIf { it >= 0 } ?: -1
        val uriIdx = headers.indexOfFirst { it.contains("track uri") || it.contains("spotify") || it == "url" }.takeIf { it >= 0 } ?: -1

        return rows.drop(1).mapIndexedNotNull { idx, line ->
            val cols = splitCsvLine(line)
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isBlank()) return@mapIndexedNotNull null
            val artist = cols.getOrNull(artistIdx)?.trim()?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"
            val album = if (albumIdx >= 0) cols.getOrNull(albumIdx)?.trim().orEmpty().ifBlank { "Spotify Import" } else "Spotify Import"
            val rawUri = if (uriIdx >= 0) cols.getOrNull(uriIdx)?.trim().orEmpty() else ""
            val spotifyUrl = when {
                rawUri.startsWith("spotify:track:") -> "https://open.spotify.com/track/${rawUri.removePrefix("spotify:track:")}"
                rawUri.startsWith("http") -> rawUri
                else -> null
            }
            Track(
                id = "sp_${UUID.randomUUID().toString().take(8)}",
                title = title,
                artist = artist,
                album = album,
                durationMs = 0L,
                sourceType = AudioSourceType.SPOTIFY_REF,
                sourceUri = "",
                artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[idx % 4],
                accentColorHex = defaultPastelHex(idx),
                stickerBadge = if (idx == 0) "NEW" else "",
                spotifyUrl = spotifyUrl
            )
        }
    }

    internal fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    /**
     * Reads user-owned playlists from Spotify Web API using current 2026 `/me/playlists` & `/items` endpoints.
     */
    suspend fun fetchSpotifyUserPlaylists(accessToken: String): Result<List<Pair<String, List<Track>>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = accessToken.trim()
                if (token.isBlank()) throw IllegalStateException("Paste a Spotify OAuth token first.")
                val req = Request.Builder()
                    .url("https://api.spotify.com/v1/me/playlists?limit=20")
                    .header("Authorization", "Bearer $token")
                    .build()
                val playlists = mutableListOf<Pair<String, List<Track>>>()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Spotify API error HTTP ${resp.code}")
                    val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        val p = items.optJSONObject(i) ?: continue
                        val pid = p.optString("id")
                        val pName = p.optString("name", "Spotify Mix")
                        // 2026 /items endpoint for playlist tracks
                        val tracksReq = Request.Builder()
                            .url("https://api.spotify.com/v1/playlists/$pid/items?limit=50")
                            .header("Authorization", "Bearer $token")
                            .build()
                        val tracks = mutableListOf<Track>()
                        client.newCall(tracksReq).execute().use { tResp ->
                            if (tResp.isSuccessful) {
                                val tItems = JSONObject(tResp.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
                                for (j in 0 until tItems.length()) {
                                    val entry = tItems.optJSONObject(j) ?: continue
                                    val item = entry.optJSONObject("item") ?: entry.optJSONObject("track") ?: continue
                                    val tName = item.optString("name")
                                    if (tName.isBlank()) continue
                                    val artistsArr = item.optJSONArray("artists") ?: JSONArray()
                                    val artistName = artistsArr.optJSONObject(0)?.optString("name") ?: "Unknown Artist"
                                    val spId = item.optString("id")
                                    tracks.add(
                                        Track(
                                            id = "sp_${spId.ifBlank { UUID.randomUUID().toString().take(8) }}",
                                            title = tName,
                                            artist = artistName,
                                            album = item.optJSONObject("album")?.optString("name") ?: pName,
                                            durationMs = item.optLong("duration_ms", 0L),
                                            sourceType = AudioSourceType.SPOTIFY_REF,
                                            artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[j % 4],
                                            accentColorHex = defaultPastelHex(j),
                                            spotifyUrl = if (spId.isNotBlank()) "https://open.spotify.com/track/$spId" else null
                                        )
                                    )
                                }
                            }
                        }
                        playlists.add(pName to tracks)
                    }
                }
                playlists
            }
        }

    fun exportM3u8(playlistName: String, tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:$playlistName")
        for (t in tracks) {
            val sec = (t.durationMs / 1000L).coerceAtLeast(-1L)
            appendLine("#EXTINF:$sec,${t.artist} - ${t.title}")
            val ref = when {
                !t.youtubeVideoId.isNullOrBlank() -> "https://music.youtube.com/watch?v=${t.youtubeVideoId}"
                t.sourceUri.isNotBlank() -> t.sourceUri
                !t.localFilePath.isNullOrBlank() -> t.localFilePath
                else -> "search:${t.artist} - ${t.title}"
            }
            appendLine(ref)
        }
    }

    fun parseM3u8(content: String, playlistNameFallback: String = "Imported Mix"): Pair<String, List<Track>> {
        var plName = playlistNameFallback
        val tracks = mutableListOf<Track>()
        var pendingTitle = ""
        var pendingArtist = "Unknown Artist"
        var pendingDurationMs = 0L

        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("#PLAYLIST:") -> plName = line.removePrefix("#PLAYLIST:").trim().ifBlank { plName }
                line.startsWith("#EXTINF:") -> {
                    val after = line.removePrefix("#EXTINF:")
                    val sec = after.substringBefore(",").toLongOrNull() ?: 0L
                    pendingDurationMs = sec.coerceAtLeast(0L) * 1000L
                    val meta = after.substringAfter(",", "").trim()
                    if (meta.contains(" - ")) {
                        pendingArtist = meta.substringBefore(" - ").trim()
                        pendingTitle = meta.substringAfter(" - ").trim()
                    } else {
                        pendingTitle = meta
                    }
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    val vidId = Regex("""(?:v=|youtu\.be/)([A-Za-z0-9_-]{6,})""").find(line)?.groupValues?.get(1)
                    val title = pendingTitle.ifBlank { line.substringAfterLast("/").substringBefore("?") }
                    tracks.add(
                        Track(
                            id = if (vidId != null) "yt_$vidId" else "imp_${UUID.randomUUID().toString().take(8)}",
                            title = title,
                            artist = pendingArtist,
                            album = plName,
                            durationMs = pendingDurationMs,
                            sourceType = if (vidId != null) AudioSourceType.ONLINE else AudioSourceType.DIRECT_URL,
                            sourceUri = if (line.startsWith("http")) line else "",
                            artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk")[tracks.size % 4],
                            accentColorHex = defaultPastelHex(tracks.size),
                            youtubeVideoId = vidId
                        )
                    )
                    pendingTitle = ""
                    pendingArtist = "Unknown Artist"
                    pendingDurationMs = 0L
                }
            }
        }
        return plName to tracks
    }

    fun exportFullBackupJson(
        tracks: List<Track>,
        playlists: List<Playlist>,
        settings: AppSettings
    ): String {
        val root = JSONObject()
        root.put("app", "Desktape")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val trackArr = JSONArray()
        for (t in tracks) {
            trackArr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("artist", t.artist)
                put("album", t.album)
                put("durationMs", t.durationMs)
                put("sourceType", t.sourceType.name)
                put("sourceUri", t.sourceUri)
                put("artworkResKey", t.artworkResKey)
                put("artworkUri", t.artworkUri ?: "")
                put("accentColorHex", t.accentColorHex)
                put("stickerBadge", t.stickerBadge)
                put("moodTags", JSONArray(t.moodTags.map { it.name }))
                put("playCount", t.playCount)
                put("youtubeVideoId", t.youtubeVideoId ?: "")
                put("spotifyUrl", t.spotifyUrl ?: "")
                put("lrcContent", t.lrcContent ?: "")
            })
        }
        root.put("tracks", trackArr)

        val plArr = JSONArray()
        for (p in playlists) {
            plArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("description", p.description)
                put("isTerracottaFeatured", p.isTerracottaFeatured)
                put("stickerBadge", p.stickerBadge)
                put("moodTags", JSONArray(p.moodTags.map { it.name }))
                put("trackIds", JSONArray(p.trackIds))
            })
        }
        root.put("playlists", plArr)

        root.put("settings", JSONObject().apply {
            put("darkMode", settings.darkMode)
            put("offlineOnly", settings.offlineOnly)
            put("crossfadeSeconds", settings.crossfadeSeconds)
            put("playbackSpeed", settings.playbackSpeed.toDouble())
            put("spotifyClientId", settings.spotifyClientId)
            put("pipedInstances", JSONArray(settings.pipedInstances))
        })
        return root.toString(2)
    }

    fun parseBackupJson(jsonRaw: String): Triple<List<Track>, List<Playlist>, List<String>?> {
        val root = JSONObject(jsonRaw)
        val tracks = mutableListOf<Track>()
        val trackArr = root.optJSONArray("tracks") ?: JSONArray()
        for (i in 0 until trackArr.length()) {
            val o = trackArr.optJSONObject(i) ?: continue
            val moods = mutableListOf<MoodTag>()
            val mArr = o.optJSONArray("moodTags") ?: JSONArray()
            for (j in 0 until mArr.length()) {
                MoodTag.fromName(mArr.optString(j))?.let { moods.add(it) }
            }
            tracks.add(
                Track(
                    id = o.optString("id").ifBlank { "imp_${UUID.randomUUID().toString().take(8)}" },
                    title = o.optString("title", "Untitled"),
                    artist = o.optString("artist", "Unknown Artist"),
                    album = o.optString("album", "Imported"),
                    durationMs = o.optLong("durationMs", 0L),
                    sourceType = runCatching { AudioSourceType.valueOf(o.optString("sourceType")) }.getOrDefault(AudioSourceType.DIRECT_URL),
                    sourceUri = o.optString("sourceUri"),
                    artworkResKey = o.optString("artworkResKey", "midnight_tea"),
                    artworkUri = o.optString("artworkUri").takeIf { it.isNotBlank() },
                    accentColorHex = o.optLong("accentColorHex", defaultPastelHex(i)),
                    stickerBadge = o.optString("stickerBadge"),
                    moodTags = moods,
                    playCount = o.optInt("playCount", 0),
                    youtubeVideoId = o.optString("youtubeVideoId").takeIf { it.isNotBlank() },
                    spotifyUrl = o.optString("spotifyUrl").takeIf { it.isNotBlank() },
                    lrcContent = o.optString("lrcContent").takeIf { it.isNotBlank() }
                )
            )
        }

        val playlists = mutableListOf<Playlist>()
        val plArr = root.optJSONArray("playlists") ?: JSONArray()
        for (i in 0 until plArr.length()) {
            val o = plArr.optJSONObject(i) ?: continue
            val ids = mutableListOf<String>()
            val idArr = o.optJSONArray("trackIds") ?: JSONArray()
            for (j in 0 until idArr.length()) ids.add(idArr.optString(j))
            val moods = mutableListOf<MoodTag>()
            val mArr = o.optJSONArray("moodTags") ?: JSONArray()
            for (j in 0 until mArr.length()) MoodTag.fromName(mArr.optString(j))?.let { moods.add(it) }
            playlists.add(
                Playlist(
                    id = o.optString("id").ifBlank { "pl_${UUID.randomUUID().toString().take(8)}" },
                    name = o.optString("name", "Restored Mix"),
                    description = o.optString("description"),
                    isTerracottaFeatured = o.optBoolean("isTerracottaFeatured", false),
                    stickerBadge = o.optString("stickerBadge"),
                    moodTags = moods,
                    trackIds = ids
                )
            )
        }

        val instances = root.optJSONObject("settings")?.optJSONArray("pipedInstances")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }.filter { it.startsWith("http") }
        }
        return Triple(tracks, playlists, instances)
    }

    fun openInMetrolistOrYtMusic(context: Context, track: Track) {
        val uri = if (!track.youtubeVideoId.isNullOrBlank()) {
            Uri.parse("https://music.youtube.com/watch?v=${track.youtubeVideoId}")
        } else {
            val q = URLEncoder.encode("${track.artist} ${track.title}", "UTF-8")
            Uri.parse("https://music.youtube.com/search?q=$q")
        }
        launchExternalUrl(context, uri)
    }

    fun openInSpotify(context: Context, track: Track) {
        val uri = if (!track.spotifyUrl.isNullOrBlank()) {
            Uri.parse(track.spotifyUrl)
        } else {
            val q = URLEncoder.encode("${track.artist} ${track.title}", "UTF-8")
            Uri.parse("https://open.spotify.com/search/$q")
        }
        launchExternalUrl(context, uri)
    }

    private fun launchExternalUrl(context: Context, uri: Uri) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
