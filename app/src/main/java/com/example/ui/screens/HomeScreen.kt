package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyLibraryCard
import com.example.ui.components.TrackRow
import com.example.ui.theme.CategoryBlue
import com.example.ui.theme.CategoryGreen
import com.example.ui.theme.CategoryOrange
import com.example.ui.theme.CategoryPurple
import com.example.ui.theme.ElectricBlueStrong

private data class MediaShortcut(
    val label: String,
    val count: Int,
    val icon: ImageVector,
    val bgColor: Color,
    val section: LibrarySubTab,
    val testTag: String,
)

@Composable
fun HomeScreen(
    uiState: MainUiState,
    bottomContentPadding: PaddingValues,
    onImportClick: () -> Unit,
    onSyncChannelClick: () -> Unit,
    onOpenChannelTab: () -> Unit,
    onOpenDriveTab: () -> Unit,
    onOpenLibrarySection: (LibrarySubTab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMedia: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayAllShuffle: () -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onChangeCategory: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onShowDetails: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
) {
    val recentItems = uiState.tracks
        .sortedByDescending { if (it.uploadedAt > 0L) it.uploadedAt else it.addedAt }
        .take(12)
    val heroPainter = painterResource(R.drawable.img_hero_studio)

    val shortcuts = listOf(
        MediaShortcut("All Music", uiState.allMusicItems.size, Icons.Filled.LibraryMusic, CategoryBlue, LibrarySubTab.ALL_MUSIC, "circle_all_music"),
        MediaShortcut("Telegram", uiState.telegramMusicItems.size, Icons.Filled.Sync, Color(0xFF0284C7), LibrarySubTab.TELEGRAM_MUSIC, "circle_telegram"),
        MediaShortcut("Drive", uiState.googleDriveMusicItems.size, Icons.Filled.AddToDrive, Color(0xFF16A34A), LibrarySubTab.GOOGLE_DRIVE_MUSIC, "circle_drive"),
        MediaShortcut("YouTube", uiState.youtubeMusicItems.size, Icons.Filled.PlayCircle, Color(0xFFDC2626), LibrarySubTab.YOUTUBE_MUSIC, "circle_youtube"),
        MediaShortcut("Apple", uiState.appleMusicItems.size, Icons.Filled.Album, Color(0xFFEC4899), LibrarySubTab.APPLE_MUSIC, "circle_apple"),
        MediaShortcut("Spotify", uiState.spotifyItems.size, Icons.Filled.GraphicEq, Color(0xFF1DB954), LibrarySubTab.SPOTIFY, "circle_spotify"),
        MediaShortcut("Audio", uiState.audioItems.size, Icons.Filled.MusicNote, Color(0xFF0EA5E9), LibrarySubTab.AUDIO, "circle_audio"),
        MediaShortcut("Music Videos", uiState.musicVideoItems.size, Icons.Filled.MusicVideo, CategoryOrange, LibrarySubTab.MUSIC_VIDEOS, "circle_music_videos"),
        MediaShortcut("Videos", uiState.videoItems.size, Icons.Filled.Videocam, CategoryPurple, LibrarySubTab.VIDEOS, "circle_videos"),
        MediaShortcut("Voice", uiState.voiceItems.size, Icons.Filled.Mic, CategoryGreen, LibrarySubTab.VOICE, "circle_voice"),
        MediaShortcut("Images", uiState.imageItems.size, Icons.Filled.Image, Color(0xFFEC4899), LibrarySubTab.IMAGES, "circle_images"),
    )

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Brand Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.action_settings),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic,
                                ),
                            ) {
                                append("You ")
                            }
                            withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic,
                                ),
                            ) {
                                append("Musician")
                            }
                        },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        text = "— YOU MUSICIAN LIBRARY —",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("home_search_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search library",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(22.dp)),
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_studio,
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    placeholder = heroPainter,
                    error = heroPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color(0xFF0A1033).copy(alpha = 0.85f),
                                ),
                            ),
                        ),
                )
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                ) {
                    Text(
                        text = "Feel the Music\nLive the Moment",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.End,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (uiState.tracks.isEmpty()) {
                            "Connect Telegram, Drive, YouTube, Apple, or Spotify"
                        } else {
                            "${uiState.allMusicItems.size} audio • ${uiState.allVideoItems.size} video • ${uiState.imageItems.size} image"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.86f),
                        textAlign = TextAlign.End,
                    )
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = CircleShape,
                        color = ElectricBlueStrong,
                        modifier = Modifier
                            .clickable {
                                if (uiState.allMusicItems.isEmpty()) onImportClick() else onPlayAllShuffle()
                            }
                            .testTag("hero_primary_cta"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (uiState.allMusicItems.isEmpty()) Icons.Filled.FolderOpen else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.allMusicItems.isEmpty()) "Import Media" else "Play Now",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Scrollable multimedia category circles
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(shortcuts) { shortcut ->
                    CategoryCircleShortcut(
                        icon = shortcut.icon,
                        label = shortcut.label,
                        count = shortcut.count,
                        bgColor = shortcut.bgColor,
                        onClick = { onOpenLibrarySection(shortcut.section) },
                        modifier = Modifier
                            .width(78.dp)
                            .testTag(shortcut.testTag),
                    )
                }
            }
        }

        // Quick Action Tiles
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    QuickActionPill(
                        icon = Icons.Filled.Sync,
                        title = "Telegram Sync",
                        subtitle = if (uiState.preferences.backendBaseUrl.isBlank()) "@YouMusicianLibrary" else "Refresh now",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            if (uiState.preferences.backendBaseUrl.isBlank()) onOpenChannelTab()
                            else onSyncChannelClick()
                        },
                        modifier = Modifier.weight(1f).testTag("home_sync_tile"),
                    )
                    QuickActionPill(
                        icon = Icons.Filled.AddToDrive,
                        title = "Google Drive",
                        subtitle = uiState.preferences.driveAccountEmail.ifBlank { "Connect read-only" },
                        accentColor = Color(0xFF16A34A),
                        onClick = onOpenDriveTab,
                        modifier = Modifier.weight(1f).testTag("home_drive_tile"),
                    )
                }
                QuickActionPill(
                    icon = Icons.Filled.FolderOpen,
                    title = "Import Local Media",
                    subtitle = "${uiState.tracks.size} items • TG ${uiState.telegramItems.size} • Drive ${uiState.googleDriveItems.size} • YT ${uiState.youtubeMusicItems.size} • AM ${uiState.appleMusicItems.size} • SP ${uiState.spotifyItems.size}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onImportClick,
                    modifier = Modifier.fillMaxWidth().testTag("home_import_tile"),
                )
            }
        }

        // Recently Added or Honest Empty State
        if (uiState.tracks.isEmpty()) {
            item {
                EmptyLibraryCard(
                    onImportClick = onImportClick,
                    onOpenChannelClick = onOpenChannelTab,
                )
            }
        } else {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Recently Added",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onOpenLibrarySection(LibrarySubTab.RECENTLY_ADDED) }) {
                        Text("See All")
                    }
                }
            }

            items(recentItems, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    isCurrentTrack = uiState.playback.currentTrackId == track.id,
                    isPlaying = uiState.playback.isPlaying,
                    onClick = { onOpenMedia(track, recentItems) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onEnqueueNext(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onChangeCategory = { onChangeCategory(track) },
                    onEditMetadata = { onEditMetadata(track) },
                    onShowDetails = { onShowDetails(track) },
                    onDelete = { onDeleteTrack(track) },
                )
            }
        }
    }
}

@Composable
private fun CategoryCircleShortcut(
    icon: ImageVector,
    label: String,
    count: Int,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(bgColor),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
