package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.InstalledPluginEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.PlaylistWithTracks
import com.example.data.model.PluginErrorLogEntity
import com.example.data.model.SyncLogEntity
import com.example.data.model.TelegramChannelEntity
import com.example.data.model.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface YouMusicianDao {

    // Tracks
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE contentHash = :hash LIMIT 1")
    suspend fun findByContentHash(hash: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE telegramFileUniqueId = :fileUniqueId LIMIT 1")
    suspend fun findByTelegramFileUniqueId(fileUniqueId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE telegramFileId = :fileId LIMIT 1")
    suspend fun findByTelegramFileId(fileId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun findByDriveFileId(driveFileId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE sourceType = :sourceType AND externalTrackId = :externalTrackId LIMIT 1")
    suspend fun findByExternalTrackId(sourceType: String, externalTrackId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE metadataFingerprint = :fingerprint LIMIT 1")
    suspend fun findByMetadataFingerprint(fingerprint: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTrack(track: TrackEntity): Long

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: Long, isFavorite: Boolean)

    @Query("UPDATE tracks SET category = :category WHERE id = :trackId")
    suspend fun updateCategory(trackId: Long, category: String)

    @Query(
        """
        UPDATE tracks
        SET title = :title,
            artist = :artist,
            album = :album,
            country = :country,
            language = :language,
            genre = :genre,
            category = :category,
            mediaType = :mediaType,
            metadataFingerprint = :metadataFingerprint
        WHERE id = :trackId
        """,
    )
    suspend fun updateTrackMetadata(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        country: String,
        language: String,
        genre: String,
        category: String,
        mediaType: String,
        metadataFingerprint: String,
    )

    @Query("UPDATE tracks SET lastPositionMs = :positionMs WHERE id = :trackId")
    suspend fun updateLastPosition(trackId: Long, positionMs: Long)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :trackId")
    suspend fun recordPlay(trackId: Long, playedAt: Long)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)

    // Playlists
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistWithTracks(playlistId: Long): Flow<PlaylistWithTracks?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrackCrossRef(crossRef: PlaylistTrackCrossRef): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getNextPlaylistPosition(playlistId: Long): Int

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long)

    // Sync logs
    @Query("SELECT * FROM sync_logs ORDER BY syncedAt DESC LIMIT 30")
    fun observeSyncLogs(): Flow<List<SyncLogEntity>>

    @Insert
    suspend fun insertSyncLog(log: SyncLogEntity): Long

    // Plugins
    @Query("SELECT * FROM installed_plugins ORDER BY installedAt DESC")
    fun observeInstalledPlugins(): Flow<List<InstalledPluginEntity>>

    @Query("SELECT * FROM installed_plugins WHERE pluginId = :pluginId LIMIT 1")
    suspend fun getInstalledPlugin(pluginId: String): InstalledPluginEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstalledPlugin(entity: InstalledPluginEntity)

    @Query("DELETE FROM installed_plugins WHERE pluginId = :pluginId")
    suspend fun deleteInstalledPlugin(pluginId: String)

    @Query("SELECT * FROM plugin_error_logs ORDER BY timestamp DESC LIMIT 50")
    fun observePluginErrorLogs(): Flow<List<PluginErrorLogEntity>>

    @Insert
    suspend fun insertPluginErrorLog(log: PluginErrorLogEntity): Long

    @Query("DELETE FROM plugin_error_logs")
    suspend fun clearPluginErrorLogs()

    // Multi-channel Telegram sources
    @Query("SELECT * FROM telegram_channels ORDER BY createdAt ASC")
    fun observeTelegramChannels(): Flow<List<TelegramChannelEntity>>

    @Query("SELECT * FROM telegram_channels WHERE channelUrl = :url LIMIT 1")
    suspend fun findTelegramChannelByUrl(url: String): TelegramChannelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTelegramChannel(channel: TelegramChannelEntity): Long

    @Query("DELETE FROM telegram_channels WHERE id = :channelId")
    suspend fun deleteTelegramChannel(channelId: Long)
}
