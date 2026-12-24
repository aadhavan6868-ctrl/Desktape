package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.StickerButter
import com.example.ui.theme.StickerLavender
import com.example.ui.theme.StickerMist
import com.example.ui.theme.StickerRose
import com.example.ui.theme.StickerSage
import com.example.ui.theme.ZinePalette

enum class AudioSourceType(val label: String) {
    DEMO("Demo Tape"),
    LOCAL("Local File"),
    ONLINE("Online Stream"),
    DIRECT_URL("Direct URL"),
    SPOTIFY_REF("Spotify Import"),
    DRIVE("Cloud Drive")
}

enum class MoodTag(val label: String) {
    LATE_NIGHT("Late Night"),
    STUDY("Study"),
    GYM("Gym"),
    RAINY_DAY("Rainy Day"),
    HYPE("Hype");

    fun color(palette: ZinePalette): Color = when (this) {
        LATE_NIGHT -> palette.stickerRose
        STUDY -> palette.stickerSage
        GYM -> palette.stickerMist
        RAINY_DAY -> palette.stickerLavender
        HYPE -> palette.stickerButter
    }

    companion object {
        fun fromName(raw: String): MoodTag? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) }
    }
}

enum class PlayerVisualMode(val label: String) {
    ART("Art"),
    VINYL("Vinyl"),
    CASSETTE("Cassette")
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_45("45m", 45),
    MIN_60("60m", 60),
    END_OF_TRACK("End of Track", -1)
}

enum class EqPreset(val label: String, val bandsDb: List<Float>, val bassBoost: Int) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f), 0),
    WARM_LOFI("Warm Lofi", listOf(3.5f, 2f, -1f, -2.5f, -4f), 450),
    BASS_BOOST("Bass Boost", listOf(6f, 4f, 0f, 0.5f, 1.5f), 850),
    VOCAL("Vocal Clarity", listOf(-2f, 0f, 3.5f, 4f, 1f), 150),
    HEADPHONES("Headphones", listOf(2.5f, 1f, 0.5f, 2f, 3f), 350)
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    DOWNLOADS("Downloads"),
    DRIVE("Cloud (Drive)"),
    LOCAL("Local"),
    AUTO("Auto")
}

enum class AppTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    PROFILE("Profile")
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "Desktape Vol. 1",
    val durationMs: Long = 0L,
    val sourceType: AudioSourceType = AudioSourceType.DEMO,
    val sourceUri: String = "",
    val localFilePath: String? = null,
    val isDownloaded: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val artworkResKey: String = "midnight_tea",
    val artworkUri: String? = null,
    val accentColorHex: Long = 0xFFC95B48,
    val stickerBadge: String = "",
    val moodTags: List<MoodTag> = emptyList(),
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val youtubeVideoId: String? = null,
    val spotifyUrl: String? = null,
    val lrcContent: String? = null,
    val downloadProgress: Float? = null
) {
    val isOfflineAvailable: Boolean
        get() = sourceType == AudioSourceType.DEMO ||
            sourceType == AudioSourceType.LOCAL ||
            (isDownloaded && !localFilePath.isNullOrBlank())

    val playableLocation: String?
        get() = when {
            !localFilePath.isNullOrBlank() -> localFilePath
            sourceUri.isNotBlank() -> sourceUri
            else -> null
        }

    val accentColor: Color
        get() = Color(accentColorHex)
}

data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val isTerracottaFeatured: Boolean = false,
    val stickerBadge: String = "",
    val moodTags: List<MoodTag> = emptyList(),
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class LyricLine(
    val timeMs: Long,
    val text: String
)

enum class RainPreset(
    val label: String,
    val defaultIntensity: Float,
    val toneHz: Float,
    val droplets: Float
) {
    DRIZZLE("Drizzle", 0.35f, 1100f, 0.25f),
    STEADY("Steady", 0.65f, 1600f, 0.45f),
    HEAVY("Downpour", 0.90f, 2400f, 0.72f),
    TIN_ROOF("On Roof", 0.72f, 1900f, 0.88f)
}

data class AmbienceState(
    val rain: Float = 0f,
    val rainToneHz: Float = RainPreset.STEADY.toneHz,
    val rainDroplets: Float = RainPreset.STEADY.droplets,
    val rainPreset: RainPreset = RainPreset.STEADY,
    val vinylCrackle: Float = 0f,
    val forestWind: Float = 0f,
    val cafeHum: Float = 0f
) {
    val isRainActive: Boolean
        get() = rain > 0.01f

    val isAnyActive: Boolean
        get() = isRainActive || vinylCrackle > 0.01f || forestWind > 0.01f || cafeHum > 0.01f
}

data class ListeningStats(
    val totalMinutes: Int = 0,
    val totalPlays: Int = 0,
    val topArtists: List<Pair<String, Int>> = emptyList(),
    val favoriteHour: Int? = null
) {
    val favoriteHourLabel: String
        get() = favoriteHour?.let { hour ->
            when {
                hour == 0 -> "12 AM"
                hour < 12 -> "$hour AM"
                hour == 12 -> "12 PM"
                else -> "${hour - 12} PM"
            }
        } ?: "--"
}

data class AppSettings(
    val darkMode: Boolean = false,
    val offlineOnly: Boolean = false,
    val crossfadeSeconds: Int = 3,
    val playbackSpeed: Float = 1.0f,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoost: Int = 0,
    val pipedInstances: List<String> = DEFAULT_PIPED_INSTANCES,
    val spotifyClientId: String = "",
    val spotifyAccessToken: String = "",
    val driveClientId: String = "",
    val driveFolderName: String = "My Music",
    val geminiApiKey: String = "",
    val activeQueueIndex: Int = 0,
    val lastTrackId: String? = null,
    val lastPositionMs: Long = 0L,
    val visualMode: PlayerVisualMode = PlayerVisualMode.ART
)

data class DownloadStatus(
    val progress: Float,
    val isError: Boolean = false,
    val message: String? = null
)

data class QueueDeck(
    val index: Int,
    val name: String,
    val tracks: List<Track> = emptyList()
)

val DEFAULT_QUEUE_NAMES = listOf("Queue 1", "Queue 2", "Study Queue")

val DEFAULT_PIPED_INSTANCES = listOf(
    "https://pipedapi.ducks.party",
    "https://api.piped.private.coffee"
)

fun pastelForIndex(index: Int, palette: ZinePalette): Color = when (index % 5) {
    0 -> palette.stickerSage
    1 -> palette.stickerButter
    2 -> palette.stickerRose
    3 -> palette.stickerMist
    else -> palette.stickerLavender
}

fun defaultPastelHex(index: Int): Long = when (index % 5) {
    0 -> StickerSage.value.toLong()
    1 -> StickerButter.value.toLong()
    2 -> StickerRose.value.toLong()
    3 -> StickerMist.value.toLong()
    else -> StickerLavender.value.toLong()
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
}
