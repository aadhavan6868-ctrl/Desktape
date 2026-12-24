package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.DemoTrackGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID
import kotlin.math.max

class MusicRepository(
    private val context: Context,
    private val db: AppDatabase,
    val settingsStore: SettingsStore
) {
    private val trackDao = db.trackDao()
    private val playlistDao = db.playlistDao()
    private val queueDao = db.queueDao()
    private val statsDao = db.listeningSessionDao()

    val tracksFlow: Flow<List<Track>> = trackDao.observeAllTracks().map { list -> list.map { it.toDomain() } }
    val playlistsFlow: Flow<List<Playlist>> = playlistDao.observePlaylists().map { list -> list.map { it.toDomain() } }
    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow

    val queuesFlow: Flow<List<QueueItemEntity>> = queueDao.observeAllQueues()

    val statsFlow: Flow<ListeningStats> = statsDao.observeSessions().map { sessions ->
        val totalSec = sessions.sumOf { it.listenedSeconds }
        val byArtist = sessions.groupBy { it.artist }
            .mapValues { (_, items) -> items.sumOf { it.listenedSeconds } / 60 }
            .entries.sortedByDescending { it.value }
            .take(4)
            .map { it.key to it.value.coerceAtLeast(1) }
        val favHour = sessions.groupBy { it.hourOfDay }
            .maxByOrNull { (_, items) -> items.sumOf { it.listenedSeconds } }?.key
        ListeningStats(
            totalMinutes = (totalSec / 60),
            totalPlays = sessions.size,
            topArtists = byArtist,
            favoriteHour = favHour
        )
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val demoFiles = DemoTrackGenerator.ensureDemoFiles(context)
        if (trackDao.countTracks() == 0) {
            val now = System.currentTimeMillis()
            val demoTracks = listOf(
                Track(
                    id = "demo_midnight_tea",
                    title = "Midnight Tea & Sketchbook",
                    artist = "Juniper Desk",
                    album = "Warm Paper Tapes",
                    durationMs = 28_000L,
                    sourceType = AudioSourceType.DEMO,
                    sourceUri = demoFiles["demo_midnight_tea"]?.absolutePath.orEmpty(),
                    localFilePath = demoFiles["demo_midnight_tea"]?.absolutePath,
                    isDownloaded = true,
                    fileSizeBytes = demoFiles["demo_midnight_tea"]?.length() ?: 0L,
                    artworkResKey = "midnight_tea",
                    accentColorHex = 0xFFC95B48,
                    stickerBadge = "PLAY",
                    moodTags = listOf(MoodTag.LATE_NIGHT, MoodTag.STUDY),
                    playCount = 4,
                    addedAt = now - 400_000L,
                    lrcContent = """
                        [00:00.00] Steam curls up beside the cassette deck
                        [00:05.50] Pencil scribbles soft across cream paper
                        [00:11.00] Warm tape hiss and quiet room dust
                        [00:16.80] Late night chords drifting out the window
                        [00:22.20] Turn the page and press rewind again
                    """.trimIndent()
                ),
                Track(
                    id = "demo_rainy_window",
                    title = "Raindrops on Bookshop Glass",
                    artist = "Fern & Lamp",
                    album = "Side A Drizzle",
                    durationMs = 28_000L,
                    sourceType = AudioSourceType.DEMO,
                    sourceUri = demoFiles["demo_rainy_window"]?.absolutePath.orEmpty(),
                    localFilePath = demoFiles["demo_rainy_window"]?.absolutePath,
                    isDownloaded = true,
                    fileSizeBytes = demoFiles["demo_rainy_window"]?.length() ?: 0L,
                    artworkResKey = "rainy_window",
                    accentColorHex = 0xFF8FA8B8,
                    stickerBadge = "TRENDING",
                    moodTags = listOf(MoodTag.RAINY_DAY, MoodTag.STUDY),
                    playCount = 2,
                    addedAt = now - 300_000L,
                    lrcContent = """
                        [00:00.00] Streetlamps melt into watercolor puddles
                        [00:06.00] Fern leaves tap the fogged-up windowpane
                        [00:12.00] Café murmur wraps around our headphones
                        [00:18.00] Soft electric piano under gentle rain
                        [00:23.00] Nowhere else to be tonight
                    """.trimIndent()
                ),
                Track(
                    id = "demo_golden_meadow",
                    title = "Bicycle in Clover Fields",
                    artist = "Sunlit Postcard",
                    album = "Pocket Stamps",
                    durationMs = 26_000L,
                    sourceType = AudioSourceType.DEMO,
                    sourceUri = demoFiles["demo_golden_meadow"]?.absolutePath.orEmpty(),
                    localFilePath = demoFiles["demo_golden_meadow"]?.absolutePath,
                    isDownloaded = true,
                    fileSizeBytes = demoFiles["demo_golden_meadow"]?.length() ?: 0L,
                    artworkResKey = "golden_meadow",
                    accentColorHex = 0xFFE6C574,
                    stickerBadge = "NEW",
                    moodTags = listOf(MoodTag.HYPE, MoodTag.GYM),
                    playCount = 1,
                    addedAt = now - 200_000L,
                    lrcContent = """
                        [00:00.00] Spokes spin bright through golden wildflowers
                        [00:05.50] Thermos tucked inside the woven basket
                        [00:11.00] Clouds shaped like stamps across the sky
                        [00:17.00] Coasting down the hill with open ears
                    """.trimIndent()
                ),
                Track(
                    id = "demo_vinyl_desk",
                    title = "Paperbacks & Turntable",
                    artist = "Milo Attic",
                    album = "Gouache Afternoon",
                    durationMs = 30_000L,
                    sourceType = AudioSourceType.DEMO,
                    sourceUri = demoFiles["demo_vinyl_desk"]?.absolutePath.orEmpty(),
                    localFilePath = demoFiles["demo_vinyl_desk"]?.absolutePath,
                    isDownloaded = true,
                    fileSizeBytes = demoFiles["demo_vinyl_desk"]?.length() ?: 0L,
                    artworkResKey = "vinyl_desk",
                    accentColorHex = 0xFFDCA6A0,
                    stickerBadge = "FAV",
                    moodTags = listOf(MoodTag.LATE_NIGHT, MoodTag.RAINY_DAY),
                    playCount = 0,
                    addedAt = now - 100_000L,
                    lrcContent = """
                        [00:00.00] Needle settles softly on groove number one
                        [00:06.50] Sunlight stretches past the monstera leaves
                        [00:13.00] Dog-eared chapters stacked beside warm tea
                        [00:19.50] Thirty-three RPM keeps the evening slow
                    """.trimIndent()
                ),
                Track(
                    id = "demo_paper_clouds",
                    title = "Cutout Paper Clouds",
                    artist = "Cassette Zine Club",
                    album = "Warm Paper Tapes",
                    durationMs = 26_000L,
                    sourceType = AudioSourceType.DEMO,
                    sourceUri = demoFiles["demo_paper_clouds"]?.absolutePath.orEmpty(),
                    localFilePath = demoFiles["demo_paper_clouds"]?.absolutePath,
                    isDownloaded = true,
                    fileSizeBytes = demoFiles["demo_paper_clouds"]?.length() ?: 0L,
                    artworkResKey = "midnight_tea",
                    accentColorHex = 0xFFA7BF9E,
                    stickerBadge = "",
                    moodTags = listOf(MoodTag.STUDY, MoodTag.HYPE),
                    playCount = 0,
                    addedAt = now - 50_000L,
                    lrcContent = """
                        [00:00.00] Masking tape corners on a fresh mixtape
                        [00:06.00] Handwritten titles in charcoal ink
                        [00:12.50] Drift along the warm Rhodes harmony
                        [00:18.50] Save this track for rainy mornings
                    """.trimIndent()
                )
            )
            trackDao.upsertAll(demoTracks.map { it.toEntity() })

            val playlists = listOf(
                Playlist(
                    id = "pl_tonights_deck",
                    name = "Tonight's Tape Deck",
                    description = "Warm Rhodes chords, gentle tape wobble & tea-time mixes",
                    isTerracottaFeatured = true,
                    stickerBadge = "FAV",
                    moodTags = listOf(MoodTag.LATE_NIGHT, MoodTag.STUDY),
                    trackIds = demoTracks.map { it.id }
                ),
                Playlist(
                    id = "pl_rainy_focus",
                    name = "Rainy Window Study",
                    description = "Soft acoustic & drizzle vibes for sketching and reading",
                    isTerracottaFeatured = false,
                    stickerBadge = "NEW",
                    moodTags = listOf(MoodTag.RAINY_DAY, MoodTag.STUDY),
                    trackIds = listOf("demo_rainy_window", "demo_midnight_tea", "demo_vinyl_desk")
                )
            )
            playlistDao.upsertAll(playlists.map { it.toEntity() })

            // Seed Queue 1 & Study Queue
            replaceQueue(0, demoTracks.map { it.id })
            replaceQueue(2, listOf("demo_midnight_tea", "demo_rainy_window", "demo_paper_clouds"))

            // Seed one cozy diary entry only? No, keep stats real and organic as user listens!
        } else {
            // Ensure demo file paths stay valid if app restored
            demoFiles.forEach { (id, file) ->
                val existing = trackDao.getTrackById(id)
                if (existing != null && (existing.localFilePath.isNullOrBlank() || !File(existing.localFilePath).exists())) {
                    trackDao.updateDownload(id, file.absolutePath, true, file.length())
                }
            }
        }
    }

    suspend fun importLocalAudio(uri: Uri): Result<Track> = withContext(Dispatchers.IO) {
        runCatching {
            if (context.filesDir.usableSpace < 20L * 1024L * 1024L) {
                throw IllegalStateException("Storage is running low — free up space and try again.")
            }
            val fileName = queryDisplayName(uri) ?: "local_${System.currentTimeMillis()}.mp3"
            val ext = fileName.substringAfterLast(".", "mp3").lowercase()
            val dir = File(context.filesDir, "local_audio").apply { mkdirs() }
            val id = "loc_${UUID.randomUUID().toString().take(8)}"
            val destFile = File(dir, "$id.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Could not open selected audio file")

            var title = fileName.substringBeforeLast(".").replace("_", " ")
            var artist = "Local Import"
            var album = "My Device"
            var durationMs = 0L

            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(destFile.absolutePath)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { album = it }
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
                // Keep filename-derived fallback tags if metadata extraction fails
            } finally {
                runCatching { mmr.release() }
            }

            val track = Track(
                id = id,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                sourceType = AudioSourceType.LOCAL,
                sourceUri = destFile.absolutePath,
                localFilePath = destFile.absolutePath,
                isDownloaded = true,
                fileSizeBytes = destFile.length(),
                artworkResKey = listOf("midnight_tea", "rainy_window", "golden_meadow", "vinyl_desk").random(),
                accentColorHex = defaultPastelHex((System.currentTimeMillis() % 5).toInt()),
                stickerBadge = "NEW"
            )
            trackDao.upsert(track.toEntity())
            track
        }
    }

    suspend fun upsertTrack(track: Track) = trackDao.upsert(track.toEntity())
    suspend fun upsertTracks(tracks: List<Track>) = trackDao.upsertAll(tracks.map { it.toEntity() })
    suspend fun deleteTrack(track: Track) = withContext(Dispatchers.IO) {
        track.localFilePath?.let { path ->
            val file = File(path)
            if (file.exists() && !path.contains("demo_tracks")) file.delete()
        }
        trackDao.deleteById(track.id)
    }

    suspend fun removeDownloadedCopy(track: Track) = withContext(Dispatchers.IO) {
        if (track.sourceType == AudioSourceType.DEMO || track.sourceType == AudioSourceType.LOCAL) {
            return@withContext
        }
        track.localFilePath?.let { path ->
            if (!path.contains("demo_tracks")) {
                runCatching { File(path).delete() }
            }
        }
        trackDao.updateDownload(track.id, null, false, 0L)
    }

    suspend fun saveDownloadRecord(trackId: String, file: File) {
        trackDao.updateDownload(trackId, file.absolutePath, true, file.length())
    }

    suspend fun recordPlay(track: Track) {
        trackDao.recordPlay(track.id, System.currentTimeMillis())
    }

    suspend fun logListeningSeconds(track: Track, seconds: Int) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        statsDao.insert(
            ListeningSessionEntity(
                trackId = track.id,
                artist = track.artist,
                listenedSeconds = seconds,
                hourOfDay = hour,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateMoodTags(trackId: String, tags: List<MoodTag>) {
        trackDao.updateMoods(trackId, tags.joinToString(",") { it.name })
    }

    suspend fun updateTrackLyrics(trackId: String, lrc: String) {
        trackDao.updateLyrics(trackId, lrc)
    }

    suspend fun updateTrackMetadata(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        artworkUri: String?
    ) {
        trackDao.updateMetadata(trackId, title.trim(), artist.trim(), album.trim(), artworkUri)
    }

    suspend fun copyArtworkToInternal(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (context.filesDir.usableSpace < 10L * 1024L * 1024L) return@runCatching null
            val maxDim = 300
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while ((bounds.outWidth / sample) > maxDim * 2 || (bounds.outHeight / sample) > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return@runCatching null

            val scale = minOf(1f, maxDim.toFloat() / max(decoded.width, decoded.height).toFloat())
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else decoded

            val dir = File(context.filesDir, "artwork").apply { mkdirs() }
            val out = File(dir, "art_${UUID.randomUUID().toString().take(8)}.webp")
            try {
                FileOutputStream(out).use { fos ->
                    val fmt = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    scaled.compress(fmt, 78, fos)
                }
            } finally {
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
            }
            out.absolutePath
        }.getOrNull()
    }

    suspend fun upsertPlaylist(playlist: Playlist) = playlistDao.upsert(playlist.toEntity())
    suspend fun deletePlaylist(id: String) = playlistDao.deleteById(id)

    suspend fun replaceQueue(queueIndex: Int, trackIds: List<String>) {
        queueDao.clearQueue(queueIndex)
        queueDao.insertAll(
            trackIds.mapIndexed { idx, tid ->
                QueueItemEntity(queueIndex = queueIndex, trackId = tid, positionOrder = idx)
            }
        )
    }

    suspend fun addToQueue(queueIndex: Int, trackId: String, playNext: Boolean, currentTrackId: String?) {
        val items = queueDao.getQueueItems(queueIndex).map { it.trackId }.toMutableList()
        if (playNext) {
            val curIdx = currentTrackId?.let { items.indexOf(it) } ?: -1
            if (curIdx >= 0) items.add(curIdx + 1, trackId) else items.add(0, trackId)
        } else {
            items.add(trackId)
        }
        replaceQueue(queueIndex, items)
    }

    suspend fun removeFromQueue(queueIndex: Int, trackId: String) {
        val items = queueDao.getQueueItems(queueIndex).map { it.trackId }.toMutableList()
        val idx = items.indexOfFirst { it == trackId }
        if (idx >= 0) items.removeAt(idx)
        replaceQueue(queueIndex, items)
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
