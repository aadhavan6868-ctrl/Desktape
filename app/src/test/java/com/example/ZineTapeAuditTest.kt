package com.example

import com.example.data.AppSettings
import com.example.data.AudioSourceType
import com.example.data.MoodTag
import com.example.data.Playlist
import com.example.data.Track
import com.example.network.AiBuddyService
import com.example.network.GoogleDriveService
import com.example.network.OnlineBridgeService
import com.example.network.RankedTrackCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZineTapeAuditTest {

    @Test
    fun `decodeHtmlEntities decodes named decimal and hex entities`() {
        val raw = "Lights Out &amp; Loud &#039;26 &quot;Mix&quot; &lt;3 &#x2014; Hi"
        assertEquals("Lights Out & Loud '26 \"Mix\" <3 — Hi", OnlineBridgeService.decodeHtmlEntities(raw))
    }

    @Test
    fun `isDirectAudioStreamUrl distinguishes direct media from piped stream endpoints`() {
        assertTrue(OnlineBridgeService.isDirectAudioStreamUrl("https://aac.saavncdn.com/123/abc_320.mp4"))
        assertTrue(OnlineBridgeService.isDirectAudioStreamUrl("https://cdn.example.com/song.m4a"))
        assertTrue(OnlineBridgeService.isDirectAudioStreamUrl("https://cdn.example.com/song.mp3?token=1"))
        assertFalse(OnlineBridgeService.isDirectAudioStreamUrl("https://pipedapi.ducks.party/streams/kIft-LUHHVA"))
        assertFalse(OnlineBridgeService.isDirectAudioStreamUrl(""))
        assertFalse(OnlineBridgeService.isDirectAudioStreamUrl(null))
    }

    @Test
    fun `rankAndDeduplicateTracks puts official Espresso original first and collapses compilations`() {
        val candidates = listOf(
            RankedTrackCandidate(
                track = Track(
                    id = "sped",
                    title = "Espresso (Sped Up)",
                    artist = "skyemane, Sapphink",
                    album = "Espresso",
                    durationMs = 143_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 1_938L,
                year = 2024
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "piano",
                    title = "Espresso (Piano Version)",
                    artist = "Clavier",
                    album = "Relaxing Piano Covers",
                    durationMs = 123_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 199L,
                year = 2025
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "comp_2026",
                    title = "Espresso",
                    artist = "Sabrina Carpenter",
                    album = "Girls Trip",
                    durationMs = 175_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 19_586_804L,
                year = 2026
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "orig_2024",
                    title = "Espresso",
                    artist = "Sabrina Carpenter",
                    album = "Espresso",
                    durationMs = 175_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 19_586_812L,
                year = 2024
            )
        )

        val ranked = OnlineBridgeService.rankAndDeduplicateTracks("Espresso", candidates)
        assertEquals("orig_2024", ranked.first().id)
        assertEquals("TOP", ranked.first().stickerBadge)
        // Duplicate Girls Trip entry with identical title/artist/duration collapsed
        assertEquals(1, ranked.count { it.artist == "Sabrina Carpenter" })
    }

    @Test
    fun `rankAndDeduplicateTracks puts Billie Eilish above covers for Birds of a Feather`() {
        val candidates = listOf(
            RankedTrackCandidate(
                track = Track(
                    id = "violin",
                    title = "Birds of a Feather (Bridgerton Season Four (Covers from the Netflix Series))",
                    artist = "Gemini Strings",
                    album = "Violin Covers of Popular Songs",
                    durationMs = 200_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 1_256L,
                year = 2026
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "cast",
                    title = "Birds of a Feather",
                    artist = "Chicken Girls Cast",
                    album = "Birds of a Feather",
                    durationMs = 145_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 75_466L,
                year = 2017
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "billie",
                    title = "BIRDS OF A FEATHER",
                    artist = "Billie Eilish",
                    album = "HIT ME HARD AND SOFT",
                    durationMs = 210_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 2_495_389L,
                year = 2024
            )
        )

        val ranked = OnlineBridgeService.rankAndDeduplicateTracks("Birds of a Feather", candidates)
        assertEquals("billie", ranked.first().id)
    }

    @Test
    fun `rankAndDeduplicateTracks honors explicit remix queries`() {
        val candidates = listOf(
            RankedTrackCandidate(
                track = Track(
                    id = "orig",
                    title = "Espresso",
                    artist = "Sabrina Carpenter",
                    album = "Espresso",
                    durationMs = 175_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 19_586_812L,
                year = 2024
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "remix",
                    title = "Espresso Remix",
                    artist = "Sabrina Carpenter, Mark Ronson",
                    album = "Espresso Remix",
                    durationMs = 182_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 1_000_000L,
                year = 2024
            )
        )

        val ranked = OnlineBridgeService.rankAndDeduplicateTracks("Espresso remix", candidates)
        assertEquals("remix", ranked.first().id)
    }

    @Test
    fun `rankAndDeduplicateTracks handles multi-artist Die With A Smile and keeps single over compilation`() {
        val candidates = listOf(
            RankedTrackCandidate(
                track = Track(
                    id = "piano_cover",
                    title = "Die With A Smile (Piano Version)",
                    artist = "Clavier",
                    album = "Covers",
                    durationMs = 180_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 432L,
                year = 2025
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "mayhem_dup",
                    title = "Die With A Smile",
                    artist = "Lady Gaga, Bruno Mars",
                    album = "MAYHEM",
                    durationMs = 250_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 24_112_768L,
                year = 2025
            ),
            RankedTrackCandidate(
                track = Track(
                    id = "single_orig",
                    title = "Die With A Smile",
                    artist = "Lady Gaga, Bruno Mars",
                    album = "Die With A Smile",
                    durationMs = 250_000L,
                    sourceType = AudioSourceType.ONLINE
                ),
                playCount = 24_112_906L,
                year = 2024
            )
        )

        val ranked = OnlineBridgeService.rankAndDeduplicateTracks("Die With A Smile", candidates)
        assertEquals("single_orig", ranked.first().id)
        assertEquals(2, ranked.size)
    }

    @Test
    fun `parseLrc parses timestamps sorts lines and skips metadata tags`() {
        val raw = """
            [ar:Sabrina Carpenter]
            [ti:Espresso]
            [00:10.50] Late night espresso
            [00:02.5] First line
            [00:05.125] Second line
        """.trimIndent()
        val lines = OnlineBridgeService.parseLrc(raw)
        assertEquals(3, lines.size)
        assertEquals(2_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(5_125L, lines[1].timeMs)
        assertEquals("Second line", lines[1].text)
        assertEquals(10_500L, lines[2].timeMs)
        assertEquals("Late night espresso", lines[2].text)
    }

    @Test
    fun `parseSpotifyCsv handles quoted commas and escaped quotes`() {
        val csv = """
            "Track Name","Artist Name(s)","Album Name","Track URI"
            "Good Luck, Babe!","Chappell Roan","The ""Midwest"" Single","spotify:track:0WbMK4wrZ1wFSty9F7FCgu"
            "APT.","ROSÉ, Bruno Mars","rosie","spotify:track:5vNRhkKd0yEAg8suGBpjeY"
        """.trimIndent()
        val tracks = OnlineBridgeService.parseSpotifyCsv(csv)
        assertEquals(2, tracks.size)
        assertEquals("Good Luck, Babe!", tracks[0].title)
        assertEquals("The \"Midwest\" Single", tracks[0].album)
        assertEquals("https://open.spotify.com/track/0WbMK4wrZ1wFSty9F7FCgu", tracks[0].spotifyUrl)
        assertEquals("ROSÉ, Bruno Mars", tracks[1].artist)
    }

    @Test
    fun `exportM3u8 and parseM3u8 round-trip track metadata`() {
        val track = Track(
            id = "sn_123",
            title = "Starboy",
            artist = "The Weeknd",
            durationMs = 230_000L,
            sourceType = AudioSourceType.ONLINE,
            sourceUri = "https://aac.saavncdn.com/starboy_320.mp4"
        )
        val m3u = OnlineBridgeService.exportM3u8("Night Drive", listOf(track))
        val (name, parsed) = OnlineBridgeService.parseM3u8(m3u)
        assertEquals("Night Drive", name)
        assertEquals(1, parsed.size)
        assertEquals("Starboy", parsed[0].title)
        assertEquals("The Weeknd", parsed[0].artist)
        assertEquals(230_000L, parsed[0].durationMs)
    }

    @Test
    fun `backup JSON round-trip preserves artworkUri moods and fallback instances`() {
        val track = Track(
            id = "sn_999",
            title = "Espresso",
            artist = "Sabrina Carpenter",
            album = "Espresso",
            durationMs = 175_000L,
            sourceType = AudioSourceType.ONLINE,
            sourceUri = "https://aac.saavncdn.com/espresso_320.mp4",
            artworkUri = "https://c.saavncdn.com/123/espresso-500x500.jpg",
            moodTags = listOf(MoodTag.HYPE, MoodTag.GYM),
            playCount = 7
        )
        val playlist = Playlist(
            id = "pl_1",
            name = "Pop Tape",
            description = "Original singles",
            moodTags = listOf(MoodTag.HYPE),
            trackIds = listOf("sn_999")
        )
        val settings = AppSettings(pipedInstances = listOf("https://pipedapi.ducks.party"))
        val json = OnlineBridgeService.exportFullBackupJson(listOf(track), listOf(playlist), settings)
        val (restoredTracks, restoredPlaylists, restoredInstances) = OnlineBridgeService.parseBackupJson(json)

        assertEquals(1, restoredTracks.size)
        assertEquals("https://c.saavncdn.com/123/espresso-500x500.jpg", restoredTracks[0].artworkUri)
        assertEquals(listOf(MoodTag.HYPE, MoodTag.GYM), restoredTracks[0].moodTags)
        assertEquals(1, restoredPlaylists.size)
        assertEquals("Pop Tape", restoredPlaylists[0].name)
        assertNotNull(restoredInstances)
        assertEquals(listOf("https://pipedapi.ducks.party"), restoredInstances)
    }

    @Test
    fun `cleanLyricsQuery strips track numbers file extensions and noise tags`() {
        assertEquals(
            "Espresso",
            OnlineBridgeService.cleanLyricsQuery("01_Espresso (Official Video) [HD].mp3")
        )
        assertEquals(
            "Die With A Smile",
            OnlineBridgeService.cleanLyricsQuery("04 - Die With A Smile (Slowed + Reverb)")
        )
        assertEquals(
            "Birds of a Feather",
            OnlineBridgeService.cleanLyricsQuery("Birds of a Feather [Official Lyric Video]")
        )
    }

    @Test
    fun `explicitAudioMimeFor maps supported extensions cleanly`() {
        assertEquals("audio/mpeg", GoogleDriveService.explicitAudioMimeFor("track.mp3"))
        assertEquals("audio/mp4", GoogleDriveService.explicitAudioMimeFor("https://cdn.example.com/song.m4a?alt=media"))
        assertEquals("audio/wav", GoogleDriveService.explicitAudioMimeFor("demo.WAV"))
        assertEquals("audio/flac", GoogleDriveService.explicitAudioMimeFor("master.flac"))
        assertEquals("audio/ogg", GoogleDriveService.explicitAudioMimeFor("voice.ogg"))
    }

    @Test
    fun `extensionForMimeOrName resolves expected file extensions`() {
        assertEquals("mp3", GoogleDriveService.extensionForMimeOrName("audio/mpeg", "song"))
        assertEquals("m4a", GoogleDriveService.extensionForMimeOrName("audio/mp4", "song"))
        assertEquals("flac", GoogleDriveService.extensionForMimeOrName("audio/flac", "song"))
        assertEquals("wav", GoogleDriveService.extensionForMimeOrName(null, "demo.wav"))
    }

    @Test
    fun `escapeDriveQuery escapes backslashes and single quotes`() {
        assertEquals("Bob\\'s \\\\ Mix", GoogleDriveService.escapeDriveQuery("Bob's \\ Mix"))
    }

    @Test
    fun `stripJsonFence removes markdown code fences around JSON`() {
        val fenced = "```json\n{\"name\":\"Rainy Desk\"}\n```"
        assertEquals("{\"name\":\"Rainy Desk\"}", AiBuddyService.stripJsonFence(fenced))
        assertEquals("{\"a\":1}", AiBuddyService.stripJsonFence("  {\"a\":1}  "))
    }
}
