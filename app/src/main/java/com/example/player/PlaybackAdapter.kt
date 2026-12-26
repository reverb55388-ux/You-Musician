package com.example.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.TrackAvailability
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.SecurityValidator

sealed class PlaybackDispatchResult {
    data class PlayAudioInExoPlayer(val track: TrackEntity, val queue: List<TrackEntity>) : PlaybackDispatchResult()
    data class PlayVideoInExoPlayer(val track: TrackEntity) : PlaybackDispatchResult()
    data class OpenedOfficialApp(val track: TrackEntity, val sourceLabel: String, val url: String) : PlaybackDispatchResult()
    data class OpenImageViewer(val track: TrackEntity) : PlaybackDispatchResult()
    data class ShowDetails(val track: TrackEntity) : PlaybackDispatchResult()
    data class Error(val message: String) : PlaybackDispatchResult()
}

/**
 * Common playback adapter contract separating direct Media3 ExoPlayer sources
 * (Device, Telegram, Google Drive) from licensed services that require official
 * playback apps/SDKs (YouTube Music, Apple Music, Spotify).
 */
interface PlaybackAdapter {
    fun supportsSource(source: TrackSource): Boolean
    fun dispatch(track: TrackEntity, contextList: List<TrackEntity>): PlaybackDispatchResult
}

class ExoPlayerMediaAdapter : PlaybackAdapter {
    override fun supportsSource(source: TrackSource): Boolean = source.supportsDirectExoPlayer

    override fun dispatch(track: TrackEntity, contextList: List<TrackEntity>): PlaybackDispatchResult {
        if (!track.downloadable && track.resolvedAvailability == TrackAvailability.EXCEEDS_LIMIT) {
            val tgUrl = track.telegramPostUrl?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
            return if (tgUrl != null) {
                PlaybackDispatchResult.OpenedOfficialApp(track, "Telegram", tgUrl)
            } else {
                PlaybackDispatchResult.ShowDetails(track)
            }
        }
        return when {
            track.resolvedMediaType.isAudioPlayable -> PlaybackDispatchResult.PlayAudioInExoPlayer(track, contextList)
            track.resolvedMediaType.isVideoPlayable -> PlaybackDispatchResult.PlayVideoInExoPlayer(track)
            track.resolvedMediaType == com.example.data.model.MediaType.IMAGE -> PlaybackDispatchResult.OpenImageViewer(track)
            else -> PlaybackDispatchResult.ShowDetails(track)
        }
    }
}

class OfficialExternalAppAdapter : PlaybackAdapter {
    override fun supportsSource(source: TrackSource): Boolean = !source.supportsDirectExoPlayer

    override fun dispatch(track: TrackEntity, contextList: List<TrackEntity>): PlaybackDispatchResult {
        val source = track.resolvedSource
        if (track.resolvedAvailability == TrackAvailability.UNAVAILABLE) {
            return PlaybackDispatchResult.Error("This ${source.label} track is currently unavailable in your region or catalog.")
        }
        val safeUrl = track.externalPlaybackUrl?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
            ?: track.uri.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
            ?: return PlaybackDispatchResult.Error("No valid official ${source.label} playback link is available.")
        return PlaybackDispatchResult.OpenedOfficialApp(
            track = track,
            sourceLabel = source.label,
            url = safeUrl,
        )
    }
}

/**
 * Unified router directing each media item through the policy-compliant adapter.
 * Never forces YouTube Music, Apple Music, or Spotify streams into ExoPlayer.
 */
object PlaybackRouter {
    private val adapters: List<PlaybackAdapter> = listOf(
        ExoPlayerMediaAdapter(),
        OfficialExternalAppAdapter(),
    )

    fun route(track: TrackEntity, contextList: List<TrackEntity>): PlaybackDispatchResult {
        val source = track.resolvedSource
        val adapter = adapters.firstOrNull { it.supportsSource(source) }
            ?: OfficialExternalAppAdapter()
        return adapter.dispatch(track, contextList)
    }

    fun launchOfficialUrl(context: Context, httpsUrl: String): Boolean {
        if (!SecurityValidator.isSafeExternalHttpsUrl(httpsUrl)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(httpsUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
