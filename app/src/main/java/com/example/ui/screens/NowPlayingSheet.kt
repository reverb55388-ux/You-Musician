package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.R
import com.example.data.model.EqualizerPreset
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.ArtworkImage
import com.example.ui.components.FormatUtils

@Composable
fun NowPlayingScreen(
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onJumpToQueueTrack: (Long) -> Unit,
    onSelectEqPreset: (EqualizerPreset) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val track = uiState.currentTrack ?: return
    val playback = uiState.playback
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }

    val duration = (if (playback.durationMs > 0L) playback.durationMs else track.durationMs).coerceAtLeast(1L)
    val displayedPosition = if (isDragging) (dragValue * duration).toLong() else playback.positionMs.coerceIn(0L, duration)
    val sliderFraction = if (isDragging) dragValue else (displayedPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF141840),
                        Color(0xFF281856),
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("now_playing_close_btn"),
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { showQueue = true },
                    modifier = Modifier.testTag("now_playing_queue_btn"),
                ) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Open queue", tint = Color.White)
                }
            }

            Spacer(Modifier.weight(1f))

            // Large rounded square artwork matching mockup
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(24.dp)),
            ) {
                ArtworkImage(
                    artworkUri = track.artworkUri,
                    contentDescription = stringResource(R.string.cd_album_art),
                    size = 340.dp,
                    cornerRadius = 24.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.weight(1f))

            // Centered Title & Artist
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))

            // Seek Slider
            Slider(
                value = sliderFraction,
                onValueChange = {
                    isDragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    onSeekTo((dragValue * duration).toLong())
                    isDragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF38BDF8),
                    activeTrackColor = Color(0xFF38BDF8),
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("now_playing_seek_slider"),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = FormatUtils.formatDuration(displayedPosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = FormatUtils.formatDuration(duration),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Transport Controls with white ring play/pause button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.testTag("shuffle_btn")) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = stringResource(R.string.action_shuffle),
                        tint = if (playback.shuffleEnabled) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.75f),
                    )
                }
                IconButton(onClick = onSkipPrevious, modifier = Modifier.testTag("prev_btn")) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.action_previous),
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, Color.White, CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("main_play_pause_btn"),
                ) {
                    if (playback.isBuffering) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (playback.isPlaying) R.string.action_pause else R.string.action_play,
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.testTag("next_btn")) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.action_next),
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.testTag("repeat_btn")) {
                    val icon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
                    val tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.75f)
                    Icon(icon, contentDescription = stringResource(R.string.action_repeat), tint = tint)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Bottom action row matching mockup: Favorite | Playlist | Equalizer | Share
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = { onToggleFavorite(track) },
                    modifier = Modifier.testTag("now_playing_fav_btn"),
                ) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(R.string.action_favorite),
                        tint = if (track.isFavorite) Color(0xFFEC4899) else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = { onAddToPlaylist(track) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = { showEq = !showEq }) {
                    Icon(
                        Icons.Filled.GraphicEq,
                        contentDescription = "Equalizer preset",
                        tint = if (showEq) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Listening to \"${track.title}\" by ${track.artist} on You Musician (${uiState.preferences.telegramChannelInviteUrl})",
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share Track"))
                        }
                    },
                    modifier = Modifier.testTag("now_playing_share_btn"),
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = "Share track",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (showEq) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    items(EqualizerPreset.entries) { preset ->
                        FilterChip(
                            selected = preset == uiState.preferences.equalizerPreset,
                            onClick = { onSelectEqPreset(preset) },
                            label = { Text(preset.label) },
                        )
                    }
                }
            }

            if (!playback.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = playback.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }

    if (showQueue) {
        val queue = uiState.queueTracks
        AlertDialog(
            onDismissRequest = { showQueue = false },
            title = { Text("Up Next (${queue.size})") },
            text = {
                if (queue.isEmpty()) {
                    Text("Queue is empty.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(320.dp),
                    ) {
                        items(queue, key = { it.id }) { qTrack ->
                            val isCurrent = qTrack.id == track.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onJumpToQueueTrack(qTrack.id)
                                        showQueue = false
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp),
                                ) {
                                    ArtworkImage(qTrack.artworkUri, stringResource(R.string.cd_album_art), 38.dp, 8.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(qTrack.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(qTrack.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isCurrent) {
                                        Icon(Icons.Filled.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQueue = false }) { Text("Close") } },
        )
    }
}
