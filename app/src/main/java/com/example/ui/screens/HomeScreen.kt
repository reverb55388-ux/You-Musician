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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.platform.LocalInspectionMode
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
import com.example.data.model.MusicCategories
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyLibraryCard
import com.example.ui.components.TrackRow
import com.example.ui.theme.CategoryBlue
import com.example.ui.theme.CategoryGreen
import com.example.ui.theme.CategoryOrange
import com.example.ui.theme.CategoryPurple
import com.example.ui.theme.ElectricBlueStrong

@Composable
fun HomeScreen(
    uiState: MainUiState,
    bottomContentPadding: PaddingValues,
    onImportClick: () -> Unit,
    onSyncChannelClick: () -> Unit,
    onOpenChannelTab: () -> Unit,
    onOpenLibraryCategory: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayAllShuffle: () -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onChangeCategory: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onShowDetails: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
) {
    val recentTracks = uiState.tracks.take(10)
    val heroPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_studio)
    } else {
        painterResource(R.drawable.img_hero_studio)
    }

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
        // Brand Header matching mockup: "You Musician — Music for Everyone —"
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
                        text = "— Music for Everyone —",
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
                        contentDescription = "Search music",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Hero Banner: "Feel the Music / Live the Moment"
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
                            "Import local audio or sync Telegram"
                        } else {
                            "${uiState.tracks.size} track${if (uiState.tracks.size == 1) "" else "s"} in your studio"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.End,
                    )
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = CircleShape,
                        color = ElectricBlueStrong,
                        modifier = Modifier
                            .clickable {
                                if (uiState.tracks.isEmpty()) onImportClick() else onPlayAllShuffle()
                            }
                            .testTag("hero_primary_cta"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (uiState.tracks.isEmpty()) Icons.Filled.FolderOpen else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.tracks.isEmpty()) "Import Now" else "Play Now",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // 4 Colorful Category Circle Shortcuts matching mockup
        item {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                CategoryCircleShortcut(
                    icon = Icons.Filled.MusicNote,
                    label = "All Songs",
                    bgColor = CategoryBlue,
                    onClick = { onOpenLibraryCategory(MusicCategories.ALL) },
                    modifier = Modifier.weight(1f).testTag("circle_all_songs"),
                )
                CategoryCircleShortcut(
                    icon = Icons.Filled.Spa,
                    label = "Bangla",
                    bgColor = CategoryGreen,
                    onClick = { onOpenLibraryCategory("Bangla") },
                    modifier = Modifier.weight(1f).testTag("circle_bangla"),
                )
                CategoryCircleShortcut(
                    icon = Icons.Filled.Album,
                    label = "Hindi",
                    bgColor = CategoryOrange,
                    onClick = { onOpenLibraryCategory("Hindi") },
                    modifier = Modifier.weight(1f).testTag("circle_hindi"),
                )
                CategoryCircleShortcut(
                    icon = Icons.Filled.Language,
                    label = "English",
                    bgColor = CategoryPurple,
                    onClick = { onOpenLibraryCategory("English") },
                    modifier = Modifier.weight(1f).testTag("circle_english"),
                )
            }
        }

        // Quick Action Tiles (Import & Telegram Sync)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                QuickActionPill(
                    icon = Icons.Filled.LibraryMusic,
                    title = "Import Music",
                    subtitle = "${uiState.tracks.size} saved",
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onImportClick,
                    modifier = Modifier.weight(1f).testTag("home_import_tile"),
                )
                QuickActionPill(
                    icon = Icons.Filled.Sync,
                    title = "Telegram Sync",
                    subtitle = if (uiState.preferences.backendBaseUrl.isBlank()) "Connect channel" else "Refresh now",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        if (uiState.preferences.backendBaseUrl.isBlank()) onOpenChannelTab()
                        else onSyncChannelClick()
                    },
                    modifier = Modifier.weight(1f).testTag("home_sync_tile"),
                )
            }
        }

        // Trending / Recent Songs or Honest Empty State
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
                        text = "Your Songs",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onOpenLibraryCategory(MusicCategories.ALL) }) {
                        Text("See All")
                    }
                }
            }

            items(recentTracks, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    isCurrentTrack = uiState.playback.currentTrackId == track.id,
                    isPlaying = uiState.playback.isPlaying,
                    onClick = { onPlayTrack(track, uiState.tracks) },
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
