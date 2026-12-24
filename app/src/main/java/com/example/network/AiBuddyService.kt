package com.example.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import com.example.data.ListeningStats
import com.example.data.MoodTag
import com.example.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class VibePlaylistSuggestion(
    val name: String,
    val description: String,
    val moodTags: List<MoodTag>,
    val trackIds: List<String>
)

data class TrackCleanupSuggestion(
    val title: String,
    val artist: String,
    val moodTags: List<MoodTag>
)

/**
 * Opt-in Gemini API Music Buddy (Bring Your Own Key).
 * Sends the user-entered key exclusively via the x-goog-api-key header; never logs or persists keys in backups.
 */
object AiBuddyService {

    private const val MODEL_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun callGemini(apiKey: String, prompt: String, expectJson: Boolean = false): String {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) throw IllegalStateException("Add your Gemini API Key in Profile → AI Music Buddy first.")

        val genCfg = JSONObject().apply {
            put("temperature", if (expectJson) 0.35 else 0.7)
            if (expectJson) put("responseMimeType", "application/json")
        }
        val bodyObj = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put("generationConfig", genCfg)
        }

        val req = Request.Builder()
            .url(MODEL_ENDPOINT)
            .header("x-goog-api-key", cleanKey)
            .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) {
                throw IllegalStateException("Invalid Gemini API Key — check your key in Profile settings.")
            }
            if (resp.code == 429) {
                throw IllegalStateException("AI Buddy rate limit hit — wait a moment and retry.")
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("AI Buddy unavailable (HTTP ${resp.code}).")
            }
            val root = JSONObject(resp.body?.string().orEmpty())
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
                .trim()
            if (text.isBlank()) throw IllegalStateException("AI Buddy returned an empty reply.")
            return text
        }
    }

    internal fun stripJsonFence(raw: String): String =
        raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

    suspend fun generateVibePlaylist(
        apiKey: String,
        vibePrompt: String,
        libraryTracks: List<Track>
    ): Result<VibePlaylistSuggestion> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPrompt = vibePrompt.trim()
            if (cleanPrompt.isBlank()) throw IllegalStateException("Describe a vibe first!")
            if (libraryTracks.isEmpty()) throw IllegalStateException("Add a few tracks to your library first.")

            val catalog = libraryTracks.take(40).joinToString("\n") {
                "- id=${it.id} | title=${it.title} | artist=${it.artist}"
            }
            val instruction = """
                You are a cozy indie-zine mixtape curator. Based on the user's vibe "$cleanPrompt", pick the best matching tracks from the library below.
                Respond ONLY with JSON matching this exact schema:
                {"name":"Short Mixtape Name","description":"One cozy sentence","moodTags":["LATE_NIGHT","STUDY"],"trackIds":["id1","id2"]}
                Allowed moodTags values ONLY: LATE_NIGHT, STUDY, GYM, RAINY_DAY, HYPE.
                Pick between 1 and 8 trackIds that exist verbatim in the list.
                Library:
                $catalog
            """.trimIndent()

            val raw = callGemini(apiKey, instruction, expectJson = true)
            val json = JSONObject(stripJsonFence(raw))
            val validIds = libraryTracks.map { it.id }.toSet()
            val chosenIds = mutableListOf<String>()
            val idsArr = json.optJSONArray("trackIds") ?: JSONArray()
            for (i in 0 until idsArr.length()) {
                val id = idsArr.optString(i)
                if (id in validIds && id !in chosenIds) chosenIds.add(id)
            }
            if (chosenIds.isEmpty()) chosenIds.addAll(libraryTracks.take(3).map { it.id })

            val moods = mutableListOf<MoodTag>()
            val mArr = json.optJSONArray("moodTags") ?: JSONArray()
            for (i in 0 until mArr.length()) {
                MoodTag.fromName(mArr.optString(i))?.let { if (it !in moods) moods.add(it) }
            }

            VibePlaylistSuggestion(
                name = json.optString("name").ifBlank { "Vibe Mixtape" }.take(38),
                description = json.optString("description").ifBlank { "Curated for: $cleanPrompt" }.take(120),
                moodTags = moods,
                trackIds = chosenIds
            )
        }
    }

    suspend fun cleanupTrackAndTag(
        apiKey: String,
        rawTitle: String,
        rawArtist: String
    ): Result<TrackCleanupSuggestion> = withContext(Dispatchers.IO) {
        runCatching {
            val instruction = """
                Clean up a messy music track filename and suggest 1 to 2 fitting mood sticker tags.
                Input title: "$rawTitle"
                Input artist: "$rawArtist"
                Respond ONLY with JSON:
                {"title":"Clean Song Title","artist":"Artist Name","moodTags":["STUDY"]}
                Allowed moodTags ONLY: LATE_NIGHT, STUDY, GYM, RAINY_DAY, HYPE.
            """.trimIndent()

            val json = JSONObject(stripJsonFence(callGemini(apiKey, instruction, expectJson = true)))
            val moods = mutableListOf<MoodTag>()
            val mArr = json.optJSONArray("moodTags") ?: JSONArray()
            for (i in 0 until mArr.length()) {
                MoodTag.fromName(mArr.optString(i))?.let { if (it !in moods) moods.add(it) }
            }
            TrackCleanupSuggestion(
                title = json.optString("title").ifBlank { rawTitle }.take(80),
                artist = json.optString("artist").ifBlank { rawArtist }.take(80),
                moodTags = moods.take(2)
            )
        }
    }

    suspend fun translateOrExplainLyrics(
        apiKey: String,
        lyricsLines: List<String>,
        explainOnly: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val snippet = lyricsLines.take(18).joinToString("\n").take(1400)
            if (snippet.isBlank()) throw IllegalStateException("Load lyrics for this track first.")
            val instruction = if (explainOnly) {
                "Explain the emotional meaning of these song lyrics in exactly 2 warm, concise sentences:\n$snippet"
            } else {
                "Translate these lyrics into natural, poetic English while preserving the vibe (keep line breaks concise). If already English, summarize each stanza poetically:\n$snippet"
            }
            callGemini(apiKey, instruction, expectJson = false)
        }
    }

    suspend fun generateWeeklyReflection(
        apiKey: String,
        stats: ListeningStats
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val artists = stats.topArtists.joinToString(", ") { "${it.first} (${it.second}m)" }.ifBlank { "just getting started" }
            val instruction = """
                Write a cozy, warm 3-line scrapbook journal reflection summarizing someone's music listening diary.
                Stats: ${stats.totalMinutes} minutes listened, ${stats.totalPlays} sessions, peak hour ${stats.favoriteHourLabel}, top artists: $artists.
                Keep it poetic, grounded, and exactly 3 short lines with no markdown bullets.
            """.trimIndent()
            callGemini(apiKey, instruction, expectJson = false)
        }
    }

    /**
     * Generates a cozy pastel indie-zine 300x300 WebP cover art image using Gemini-chosen
     * risograph palette & motifs, rendered natively on Canvas and saved to internal storage.
     */
    suspend fun generatePastelCoverArt(
        context: Context,
        apiKey: String,
        title: String,
        artist: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (context.filesDir.usableSpace < 10L * 1024L * 1024L) {
                throw IllegalStateException("Storage is running low — free up space first.")
            }
            val instruction = """
                Pick a cozy pastel risograph zine album cover palette for the song "$title" by "$artist".
                Respond ONLY with JSON:
                {"bg":"#F4E7D3","primary":"#C95B48","secondary":"#A7BF9E","accent":"#E6C574","motif":"sun"}
                Allowed motif values: sun, moon, vinyl, hills, waves. Use soft pastel hex colors.
            """.trimIndent()
            val json = JSONObject(stripJsonFence(callGemini(apiKey, instruction, expectJson = true)))

            val bg = safeParseHex(json.optString("bg"), 0xFFF4E7D3.toInt())
            val primary = safeParseHex(json.optString("primary"), 0xFFC95B48.toInt())
            val secondary = safeParseHex(json.optString("secondary"), 0xFFA7BF9E.toInt())
            val accent = safeParseHex(json.optString("accent"), 0xFFE6C574.toInt())
            val motif = json.optString("motif", "sun").lowercase()

            val size = 300
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val ink = 0xFF1F242D.toInt()

            // Base cream/pastel paper
            canvas.drawColor(bg)

            // Secondary risograph hill/arch layer
            paint.color = secondary
            when (motif) {
                "waves" -> {
                    canvas.drawOval(RectF(-40f, 165f, 220f, 340f), paint)
                    paint.color = primary
                    canvas.drawOval(RectF(80f, 190f, 360f, 350f), paint)
                }
                "hills" -> {
                    canvas.drawCircle(70f, 270f, 130f, paint)
                    paint.color = primary
                    canvas.drawCircle(245f, 285f, 125f, paint)
                }
                else -> {
                    canvas.drawRoundRect(RectF(36f, 168f, 264f, 320f), 90f, 90f, paint)
                }
            }

            // Central motif
            when (motif) {
                "moon" -> {
                    paint.color = accent
                    canvas.drawCircle(150f, 122f, 58f, paint)
                    paint.color = bg
                    canvas.drawCircle(176f, 108f, 46f, paint)
                }
                "vinyl" -> {
                    paint.color = ink
                    canvas.drawCircle(150f, 132f, 74f, paint)
                    paint.color = primary
                    canvas.drawCircle(150f, 132f, 30f, paint)
                    paint.color = bg
                    canvas.drawCircle(150f, 132f, 8f, paint)
                }
                else -> {
                    paint.color = accent
                    canvas.drawCircle(150f, 124f, 58f, paint)
                    paint.color = primary
                    paint.alpha = 185
                    canvas.drawCircle(164f, 134f, 36f, paint)
                    paint.alpha = 255
                }
            }

            // Hand-drawn charcoal ink border
            paint.style = Paint.Style.STROKE
            paint.color = ink
            paint.strokeWidth = 4f
            canvas.drawRoundRect(RectF(12f, 12f, 288f, 288f), 18f, 18f, paint)

            // Subtle tactile paper grain dots
            paint.style = Paint.Style.FILL
            paint.color = ink
            val rng = Random(title.hashCode())
            repeat(85) {
                paint.alpha = 12 + rng.nextInt(18)
                canvas.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 1.1f, paint)
            }

            val dir = File(context.filesDir, "artwork").apply { mkdirs() }
            val out = File(dir, "art_ai_${UUID.randomUUID().toString().take(8)}.webp")
            try {
                FileOutputStream(out).use { fos ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    bmp.compress(format, 78, fos)
                }
            } finally {
                bmp.recycle()
            }
            out.absolutePath
        }
    }

    private fun safeParseHex(raw: String, fallback: Int): Int =
        runCatching {
            val s = raw.trim()
            if (Regex("^#[0-9a-fA-F]{6}$").matches(s)) Color.parseColor(s) else fallback
        }.getOrDefault(fallback)
}
