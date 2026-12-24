package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sourceType: String,
    val sourceUri: String,
    val localFilePath: String?,
    val isDownloaded: Boolean,
    val fileSizeBytes: Long,
    val artworkResKey: String,
    val artworkUri: String?,
    val accentColorHex: Long,
    val stickerBadge: String,
    val moodTagsCsv: String,
    val playCount: Int,
    val lastPlayedAt: Long,
    val addedAt: Long,
    val youtubeVideoId: String?,
    val spotifyUrl: String?,
    val lrcContent: String?
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val isTerracottaFeatured: Boolean,
    val stickerBadge: String,
    val moodTagsCsv: String,
    val trackIdsCsv: String,
    val createdAt: Long
)

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val queueIndex: Int,
    val trackId: String,
    val positionOrder: Int
)

@Entity(tableName = "listening_sessions")
data class ListeningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val artist: String,
    val listenedSeconds: Int,
    val hourOfDay: Int,
    val timestamp: Long
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): TrackEntity?

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun countTracks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :now WHERE id = :id")
    suspend fun recordPlay(id: String, now: Long)

    @Query("UPDATE tracks SET localFilePath = :path, isDownloaded = :downloaded, fileSizeBytes = :size WHERE id = :id")
    suspend fun updateDownload(id: String, path: String?, downloaded: Boolean, size: Long)

    @Query("UPDATE tracks SET lrcContent = :lrc WHERE id = :id")
    suspend fun updateLyrics(id: String, lrc: String?)

    @Query("UPDATE tracks SET moodTagsCsv = :csv WHERE id = :id")
    suspend fun updateMoods(id: String, csv: String)

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album, artworkUri = :artworkUri WHERE id = :id")
    suspend fun updateMetadata(id: String, title: String, artist: String, album: String, artworkUri: String?)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isTerracottaFeatured DESC, createdAt ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(playlists: List<PlaylistEntity>)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY queueIndex ASC, positionOrder ASC")
    fun observeAllQueues(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE queueIndex = :queueIndex ORDER BY positionOrder ASC")
    suspend fun getQueueItems(queueIndex: Int): List<QueueItemEntity>

    @Query("DELETE FROM queue_items WHERE queueIndex = :queueIndex")
    suspend fun clearQueue(queueIndex: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<QueueItemEntity>)
}

@Dao
interface ListeningSessionDao {
    @Query("SELECT * FROM listening_sessions ORDER BY timestamp DESC")
    fun observeSessions(): Flow<List<ListeningSessionEntity>>

    @Insert
    suspend fun insert(session: ListeningSessionEntity)

    @Query("DELETE FROM listening_sessions")
    suspend fun clearAll()
}

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        QueueItemEntity::class,
        ListeningSessionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun listeningSessionDao(): ListeningSessionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "zinetape.db"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
    }
}

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    sourceType = runCatching { AudioSourceType.valueOf(sourceType) }.getOrDefault(AudioSourceType.LOCAL),
    sourceUri = sourceUri,
    localFilePath = localFilePath,
    isDownloaded = isDownloaded,
    fileSizeBytes = fileSizeBytes,
    artworkResKey = artworkResKey,
    artworkUri = artworkUri,
    accentColorHex = accentColorHex,
    stickerBadge = stickerBadge,
    moodTags = moodTagsCsv.split(",").mapNotNull { MoodTag.fromName(it.trim()) },
    playCount = playCount,
    lastPlayedAt = lastPlayedAt,
    addedAt = addedAt,
    youtubeVideoId = youtubeVideoId,
    spotifyUrl = spotifyUrl,
    lrcContent = lrcContent
)

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    sourceType = sourceType.name,
    sourceUri = sourceUri,
    localFilePath = localFilePath,
    isDownloaded = isDownloaded,
    fileSizeBytes = fileSizeBytes,
    artworkResKey = artworkResKey,
    artworkUri = artworkUri,
    accentColorHex = accentColorHex,
    stickerBadge = stickerBadge,
    moodTagsCsv = moodTags.joinToString(",") { it.name },
    playCount = playCount,
    lastPlayedAt = lastPlayedAt,
    addedAt = addedAt,
    youtubeVideoId = youtubeVideoId,
    spotifyUrl = spotifyUrl,
    lrcContent = lrcContent
)

fun PlaylistEntity.toDomain(): Playlist = Playlist(
    id = id,
    name = name,
    description = description,
    isTerracottaFeatured = isTerracottaFeatured,
    stickerBadge = stickerBadge,
    moodTags = moodTagsCsv.split(",").mapNotNull { MoodTag.fromName(it.trim()) },
    trackIds = trackIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    createdAt = createdAt
)

fun Playlist.toEntity(): PlaylistEntity = PlaylistEntity(
    id = id,
    name = name,
    description = description,
    isTerracottaFeatured = isTerracottaFeatured,
    stickerBadge = stickerBadge,
    moodTagsCsv = moodTags.joinToString(",") { it.name },
    trackIdsCsv = trackIds.joinToString(","),
    createdAt = createdAt
)
