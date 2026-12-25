package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MusicCategories
import com.example.data.model.SortOption
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyLibraryCard
import com.example.ui.components.TrackRow

enum class LibrarySubTab(val label: String) {
    SONGS("Songs"),
    COUNTRY("Country"),
    LANGUAGE("Language"),
    GENRE("Genre"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
}

@Composable
fun LibraryScreen(
    uiState: MainUiState,
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onImportClick: () -> Unit,
    onOpenChannelTab: () -> Unit,
    onOpenPlaylistsTab: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayAll: (List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onChangeCategory: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onShowDetails: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var subTab by remember { mutableStateOf(LibrarySubTab.SONGS) }

    val filterCategories = remember(uiState.categories) {
        buildList {
            add(MusicCategories.ALL)
            add(MusicCategories.FAVORITES)
            add("Bangla")
            add("Hindi")
            add("English")
            addAll(uiState.categories.map { it.name })
        }.distinct()
    }

    val albums = remember(uiState.tracks) {
        uiState.tracks.groupBy { it.album.ifBlank { MusicCategories.UNKNOWN } }
            .entries.sortedByDescending { it.value.size }
    }
    val artists = remember(uiState.tracks) {
        uiState.tracks.groupBy { it.artist.ifBlank { MusicCategories.UNKNOWN } }
            .entries.sortedByDescending { it.value.size }
    }
    val countries = remember(uiState.tracks) {
        uiState.tracks.groupBy { it.country.ifBlank { MusicCategories.UNKNOWN } }
            .entries.sortedByDescending { it.value.size }
    }
    val languages = remember(uiState.tracks) {
        uiState.tracks.groupBy { it.language.ifBlank { MusicCategories.UNKNOWN } }
            .entries.sortedByDescending { it.value.size }
    }
    val genres = remember(uiState.tracks) {
        uiState.tracks.groupBy { it.genre.ifBlank { MusicCategories.UNKNOWN } }
            .entries.sortedByDescending { it.value.size }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "My Library",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f),
                )
                if (uiState.isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Box {
                    IconButton(
                        onClick = { sortMenuOpen = true },
                        modifier = Modifier.testTag("library_sort_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort tracks")
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt.label,
                                        fontWeight = if (opt == uiState.filter.sortOption) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    sortMenuOpen = false
                                    onSelectSort(opt)
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Scrollable organization tabs: Songs | Country | Language | Genre | Artists | Albums | Playlists
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibrarySubTab.entries) { tab ->
                    val selected = subTab == tab
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable {
                                if (tab == LibrarySubTab.PLAYLISTS) {
                                    onOpenPlaylistsTab()
                                } else {
                                    subTab = tab
                                }
                            }
                            .testTag("lib_tab_${tab.name.lowercase()}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = uiState.filter.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search song, artist, country, language…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.filter.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input"),
            )

            if (subTab == LibrarySubTab.SONGS) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filterCategories) { category ->
                        FilterChip(
                            selected = uiState.filter.selectedCategory == category,
                            onClick = { onSelectCategory(category) },
                            label = { Text(category) },
                            modifier = Modifier.testTag("filter_chip_$category"),
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (uiState.duplicateGroups.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDuplicates)
                            .testTag("duplicate_banner"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                Icons.Filled.FileCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.duplicateGroups.size} potential duplicate group(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = "Tap to review and clean up extra copies",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.tracks.isEmpty()) {
                item {
                    EmptyLibraryCard(
                        onImportClick = onImportClick,
                        onOpenChannelClick = onOpenChannelTab,
                    )
                }
            } else {
                when (subTab) {
                    LibrarySubTab.COUNTRY -> {
                        items(countries, key = { "country_${it.key}" }) { (country, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Public,
                                title = country,
                                subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.LANGUAGE -> {
                        items(languages, key = { "lang_${it.key}" }) { (language, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Language,
                                title = language,
                                subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.GENRE -> {
                        items(genres, key = { "genre_${it.key}" }) { (genre, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.GraphicEq,
                                title = genre,
                                subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.ALBUMS -> {
                        items(albums, key = { "album_${it.key}" }) { (album, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Album,
                                title = album,
                                subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.ARTISTS -> {
                        items(artists, key = { "artist_${it.key}" }) { (artist, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Person,
                                title = artist,
                                subtitle = "${tracks.size} song${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.SONGS, LibrarySubTab.PLAYLISTS -> {
                        if (uiState.filteredTracks.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(28.dp),
                                    ) {
                                        Text("No matching tracks", style = MaterialTheme.typography.titleMedium)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "Try clearing your search or choosing another filter.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = {
                                                onQueryChange("")
                                                onSelectCategory(MusicCategories.ALL)
                                            },
                                        ) {
                                            Text("Reset Filters")
                                        }
                                    }
                                }
                            }
                        } else {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${uiState.filteredTracks.size} track${if (uiState.filteredTracks.size == 1) "" else "s"} • ${uiState.filter.sortOption.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = { onPlayAll(uiState.filteredTracks, false) },
                                        modifier = Modifier.testTag("library_play_all_btn"),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play")
                                    }
                                    OutlinedButton(
                                        onClick = { onPlayAll(uiState.filteredTracks, true) },
                                        modifier = Modifier.testTag("library_shuffle_btn"),
                                    ) {
                                        Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Shuffle")
                                    }
                                }
                            }

                            items(uiState.filteredTracks, key = { it.id }) { track ->
                                TrackRow(
                                    track = track,
                                    isCurrentTrack = uiState.playback.currentTrackId == track.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onClick = { onPlayTrack(track, uiState.filteredTracks) },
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
            }
        }
    }
}

@Composable
private fun GroupedCollectionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onPlay: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play $title")
            }
        }
    }
}
