package com.example.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.model.TrackEntity

object MediaItemMapper {
    const val EXTRA_CATEGORY = "ym_category"
    const val EXTRA_SOURCE_TYPE = "ym_source_type"

    fun toMediaItem(track: TrackEntity): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_CATEGORY, track.category)
            putString(EXTRA_SOURCE_TYPE, track.sourceType)
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setGenre(track.category)
            .setExtras(extras)

        if (!track.artworkUri.isNullOrBlank()) {
            runCatching { Uri.parse(track.artworkUri) }.getOrNull()?.let { artUri ->
                metadataBuilder.setArtworkUri(artUri)
            }
        }

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.uri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}
