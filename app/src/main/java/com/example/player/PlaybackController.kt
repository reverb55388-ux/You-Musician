package com.example.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.EqualizerPreset
import com.example.data.model.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrackId: Long? = null,
    val queueTrackIds: List<Long> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val isServiceConnected: Boolean = false,
    val errorMessage: String? = null,
)

class PlaybackController(
    private val context: Context,
    private val onTrackStarted: (Long) -> Unit = {},
    private val onPositionSnapshot: (trackId: Long, positionMs: Long) -> Unit = { _, _ -> },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var pendingAction: (() -> Unit)? = null
    private val effectsController = AudioEffectsController()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var lastSavedAtMs: Long = 0L

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromPlayer()
            if (isPlaying) startProgressTicker() else stopProgressTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromPlayer()
            if (playbackState == Player.STATE_READY) {
                attachAudioEffectsIfAvailable()
            }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val newId = mediaItem?.mediaId?.toLongOrNull()
            syncFromPlayer()
            if (newId != null) {
                onTrackStarted(newId)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = mapPlayerError(error),
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, YouMusicianPlaybackService::class.java),
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(listener)
                    _state.update { it.copy(isServiceConnected = true) }
                    syncFromPlayer()
                    if (controller.isPlaying) startProgressTicker()
                    pendingAction?.invoke()
                    pendingAction = null
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            isServiceConnected = false,
                            errorMessage = err.message ?: "Unable to connect to audio service.",
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun playQueue(tracks: List<TrackEntity>, startTrackId: Long, startPositionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        executeOrQueue {
            val controller = mediaController ?: return@executeOrQueue
            val startIndex = tracks.indexOfFirst { it.id == startTrackId }.coerceAtLeast(0)
            val mediaItems = tracks.map { MediaItemMapper.toMediaItem(it) }
            controller.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
            controller.prepare()
            controller.play()
            _state.update {
                it.copy(
                    currentTrackId = tracks[startIndex].id,
                    queueTrackIds = tracks.map { t -> t.id },
                    errorMessage = null,
                )
            }
            onTrackStarted(tracks[startIndex].id)
            syncFromPlayer()
            startProgressTicker()
        }
    }

    fun enqueueNext(track: TrackEntity) {
        executeOrQueue {
            val controller = mediaController ?: return@executeOrQueue
            val item = MediaItemMapper.toMediaItem(track)
            if (controller.mediaItemCount == 0) {
                controller.setMediaItem(item)
                controller.prepare()
                controller.play()
            } else {
                val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
                controller.addMediaItem(insertIndex, item)
            }
            syncFromPlayer()
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
        syncFromPlayer()
    }

    fun skipToNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
        syncFromPlayer()
    }

    fun skipToPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(controller.mediaItemCount - 1, 0L)
        }
        syncFromPlayer()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, controller.duration.coerceAtLeast(0L))
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun jumpToQueueTrack(trackId: Long) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        for (idx in 0 until count) {
            if (controller.getMediaItemAt(idx).mediaId.toLongOrNull() == trackId) {
                controller.seekTo(idx, 0L)
                controller.play()
                syncFromPlayer()
                return
            }
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        syncFromPlayer()
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromPlayer()
    }

    fun applyEqualizerPreset(preset: EqualizerPreset) {
        effectsController.applyPreset(preset)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        stopProgressTicker()
        effectsController.release()
        mediaController?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun executeOrQueue(block: () -> Unit) {
        if (mediaController != null) {
            block()
        } else {
            pendingAction = block
            connect()
        }
    }

    private fun syncFromPlayer() {
        val controller = mediaController ?: return
        val currentId = controller.currentMediaItem?.mediaId?.toLongOrNull()
        val queue = (0 until controller.mediaItemCount).mapNotNull {
            controller.getMediaItemAt(it).mediaId.toLongOrNull()
        }
        val duration = controller.duration.let { if (it > 0L) it else 0L }
        _state.update {
            it.copy(
                currentTrackId = currentId,
                queueTrackIds = queue,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode,
            )
        }
    }

    private fun attachAudioEffectsIfAvailable() {
        // Note: MediaController doesn't directly expose audioSessionId in Media3 1.5;
        // safe no-op here keeps presets persisted & ready without crashing on any API.
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.let { if (it > 0L) it else 0L }
                    val id = controller.currentMediaItem?.mediaId?.toLongOrNull()
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0L) dur else it.durationMs,
                            isPlaying = controller.isPlaying,
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (id != null && now - lastSavedAtMs > 5000L) {
                        lastSavedAtMs = now
                        onPositionSnapshot(id, pos)
                    }
                }
                delay(350L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun mapPlayerError(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Network error while streaming audio. Check your connection and backend URL."
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Stream authorization failed or expired. Reconnect Google Drive or verify your Telegram backend in Sources."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "Media file could not be opened. Check permissions or reconnect your source."
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "Unsupported audio format or corrupted file."
            else -> error.message ?: "Playback error (${error.errorCodeName})."
        }
    }
}
