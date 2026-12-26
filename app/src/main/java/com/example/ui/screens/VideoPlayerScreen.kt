package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.YouMusicianApp
import com.example.data.model.TrackEntity
import com.example.ui.components.FormatUtils
import com.example.ui.components.MediaTypeBadge
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * In-app AndroidX Media3 ExoPlayer video player supporting:
 * - Streaming from authenticated Telegram backend (host-scoped X-Client-Key)
 * - Auto-resume from saved lastPositionMs
 * - Full-screen & landscape rotation toggle
 * - Clear error state & Open in Telegram fallback for >20 MB or unavailable streams
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    track: TrackEntity,
    fallbackTelegramUrl: String,
    onSavePosition: (Long, Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val app = context.applicationContext as? YouMusicianApp

    var isFullscreen by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(track.downloadable) }
    var playbackError by remember(track.id) {
        mutableStateOf(
            if (!track.downloadable) {
                track.streamWarning ?: "This video exceeds Telegram's 20 MB Bot API limit and cannot be streamed directly."
            } else {
                null
            },
        )
    }
    var retryCounter by remember { mutableStateOf(0) }

    val isDriveSource = track.sourceType == com.example.data.model.TrackSource.GOOGLE_DRIVE.name
    val openExternal = {
        val target = if (isDriveSource) {
            track.driveWebViewUrl?.takeIf { it.isNotBlank() } ?: "https://drive.google.com/file/d/${track.driveFileId.orEmpty()}/view"
        } else {
            track.telegramPostUrl?.takeIf { it.isNotBlank() } ?: fallbackTelegramUrl
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
        }
    }

    // Manage system bars & orientation cleanly for fullscreen/landscape playback.
    DisposableEffect(isFullscreen, isLandscape) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val exoPlayer = remember(track.id, retryCounter, track.downloadable) {
        if (!track.downloadable) {
            null
        } else {
            val okHttpClient = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(
                    com.example.network.DualSourceAuthInterceptor(
                        backendHostProvider = { app?.container?.backendHostRef?.get().orEmpty() },
                        backendClientKeyProvider = { app?.container?.clientKeyRef?.get().orEmpty() },
                        driveAccessTokenProvider = { app?.container?.driveAuthManager?.currentAccessToken() },
                    ),
                )
                .build()
            val dsFactory = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(okHttpClient))
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true,
                )
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(Uri.parse(track.uri)))
                    if (track.lastPositionMs > 1500L) {
                        seekTo(track.lastPositionMs)
                    }
                    playWhenReady = true
                    prepare()
                }
        }
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS && isDriveSource) {
                    "Google Drive session expired or access denied. Reconnect Google Drive in Sources to resume streaming."
                } else {
                    error.localizedMessage
                        ?: if (isDriveSource) {
                            "Unable to stream this video from Google Drive. Check your connection or open it in Drive."
                        } else {
                            "Unable to stream this video. Check your connection or open it directly in Telegram."
                        }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onSavePosition(track.id, exoPlayer.currentPosition.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Periodically persist playback position so users can resume later.
    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) return@LaunchedEffect
        while (true) {
            delay(3_000L)
            if (exoPlayer.isPlaying) {
                onSavePosition(track.id, exoPlayer.currentPosition.coerceAtLeast(0L))
            }
        }
    }

    BackHandler {
        if (isFullscreen || isLandscape) {
            isFullscreen = false
            isLandscape = false
        } else {
            onDismiss()
        }
    }

    Surface(
        color = if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_player_screen"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("video_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close video player")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (exoPlayer != null && playbackError == null && activity is com.example.MainActivity) {
                        IconButton(
                            onClick = { activity.enterVideoPictureInPicture() },
                            modifier = Modifier.testTag("video_pip_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureInPictureAlt,
                                contentDescription = "Enter Picture-in-Picture",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Toggle favorite",
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = if (isFullscreen) {
                    Modifier.fillMaxSize().background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                },
            ) {
                if (exoPlayer != null && playbackError == null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = true
                                keepScreenOn = true
                                player = exoPlayer
                            }
                        },
                        update = { playerView ->
                            playerView.player = exoPlayer
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (isBuffering && playbackError == null) {
                    CircularProgressIndicator(color = Color.White)
                }

                playbackError?.let { errorMsg ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.85f))
                            .padding(20.dp),
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (track.downloadable) {
                                OutlinedButton(onClick = {
                                    playbackError = null
                                    retryCounter += 1
                                }) {
                                    Icon(Icons.Filled.Replay, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry", color = Color.White)
                                }
                            }
                            Button(onClick = { openExternal() }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isDriveSource) "Open in Drive" else "Open in Telegram")
                            }
                        }
                    }
                }

                // Overlay controls for landscape & fullscreen
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    IconButton(
                        onClick = { isLandscape = !isLandscape },
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .testTag("video_rotate_btn"),
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = "Toggle landscape", tint = Color.White)
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .testTag("video_fullscreen_btn"),
                    ) {
                        Icon(
                            if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Toggle fullscreen",
                            tint = Color.White,
                        )
                    }
                }
            }

            if (!isFullscreen) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MediaTypeBadge(mediaType = track.resolvedMediaType)
                        if (track.width > 0 && track.height > 0) {
                            Text(
                                text = "${track.width}×${track.height}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (track.durationMs > 0L) {
                            Text(
                                text = "• ${FormatUtils.formatDuration(track.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (track.fileSizeBytes > 0L) {
                            Text(
                                text = "• ${FormatUtils.formatFileSize(track.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (track.lastPositionMs > 1500L) {
                        Text(
                            text = "Resumes from ${FormatUtils.formatDuration(track.lastPositionMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (track.caption.isNotBlank()) {
                        Text(
                            text = track.caption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (track.originalFilename.isNotBlank() && track.originalFilename != "Unknown") {
                        Text(
                            text = "Original file: ${track.originalFilename}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedButton(
                        onClick = { openExternal() },
                        modifier = Modifier.fillMaxWidth().testTag("video_open_external_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isDriveSource) "Open in Google Drive" else "View Post in Telegram")
                    }
                }
            }
        }
    }
}
