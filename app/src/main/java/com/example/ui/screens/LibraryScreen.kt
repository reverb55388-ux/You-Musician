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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.SortOption
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyLibraryCard
import com.example.ui.components.TrackRow

enum class LibrarySubTab(val label: String) {
    ALL_MEDIA("All Media"),
    ALL_MUSIC("All Music"),
    TELEGRAM_MUSIC("Telegram Music"),
    GOOGLE_DRIVE_MUSIC("Google Drive Music"),
    YOUTUBE_MUSIC("YouTube Music"),
    APPLE_MUSIC("Apple Music"),
    SPOTIFY("Spotify"),
    DOWNLOADS("Downloads"),
    ALL_VIDEOS("All Videos"),
    AUDIO("Audio"),
    MUSIC_VIDEOS("Music Videos"),
    VIDEOS("Videos"),
    VOICE("Voice"),
    IMAGES("Images"),
    OTHER("Other"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    COUNTRY("Country"),
    LANGUAGE("Language"),
    GENRE("Genre"),
    FAVORITES("Favorites"),
    RECENTLY_PLAYED("Recently Played"),
    RECENTLY_ADDED("Recently Added"),
    PLAYLISTS("Playlists"),
}

@Composable
fun LibraryScreen(
    uiState: MainUiState,
    selectedSection: LibrarySubTab,
    onSelectSection: (LibrarySubTab) -> Unit,
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onImportClick: () -> Unit,
    onOpenChannelTab: () -> Unit,
    onOpenPlaylistsTab: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenMedia: (TrackEntity, List<TrackEntity>) -> Unit,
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

    val sectionBaseItems = remember(
        selectedSection,
        uiState.filteredTracks,
        uiState.tracks,
        uiState.filter.query,
    ) {
        val query = uiState.filter.query.trim()
        val matchesQuery: (TrackEntity) -> Boolean = { track ->
            if (query.isBlank()) true
            else {
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true) ||
                    track.caption.contains(query, ignoreCase = true) ||
                    track.originalFilename.contains(query, ignoreCase = true) ||
                    track.country.contains(query, ignoreCase = true) ||
                    track.language.contains(query, ignoreCase = true) ||
                    track.genre.contains(query, ignoreCase = true) ||
                    track.resolvedMediaType.label.contains(query, ignoreCase = true)
            }
        }
        when (selectedSection) {
            LibrarySubTab.ALL_MEDIA -> uiState.filteredTracks
            LibrarySubTab.ALL_MUSIC -> uiState.filteredTracks.filter { it.resolvedMediaType.isAudioPlayable }
            LibrarySubTab.TELEGRAM_MUSIC -> uiState.telegramMusicItems.filter(matchesQuery)
            LibrarySubTab.GOOGLE_DRIVE_MUSIC -> uiState.googleDriveMusicItems.filter(matchesQuery)
            LibrarySubTab.YOUTUBE_MUSIC -> uiState.youtubeMusicItems.filter(matchesQuery)
            LibrarySubTab.APPLE_MUSIC -> uiState.appleMusicItems.filter(matchesQuery)
            LibrarySubTab.SPOTIFY -> uiState.spotifyItems.filter(matchesQuery)
            LibrarySubTab.DOWNLOADS -> uiState.downloadsItems.filter(matchesQuery)
            LibrarySubTab.ALL_VIDEOS -> uiState.allVideoItems.filter(matchesQuery)
            LibrarySubTab.AUDIO -> uiState.tracks.filter { it.resolvedMediaType == MediaType.AUDIO && matchesQuery(it) }
            LibrarySubTab.MUSIC_VIDEOS -> uiState.tracks.filter { it.resolvedMediaType == MediaType.MUSIC_VIDEO && matchesQuery(it) }
            LibrarySubTab.VIDEOS -> uiState.tracks.filter { it.resolvedMediaType == MediaType.VIDEO && matchesQuery(it) }
            LibrarySubTab.VOICE -> uiState.tracks.filter { it.resolvedMediaType == MediaType.VOICE && matchesQuery(it) }
            LibrarySubTab.IMAGES -> uiState.tracks.filter { it.resolvedMediaType == MediaType.IMAGE && matchesQuery(it) }
            LibrarySubTab.OTHER -> uiState.tracks.filter { it.resolvedMediaType == MediaType.OTHER && matchesQuery(it) }
            LibrarySubTab.FAVORITES -> uiState.tracks.filter { it.isFavorite && matchesQuery(it) }
            LibrarySubTab.RECENTLY_PLAYED -> uiState.recentlyPlayedItems.filter(matchesQuery)
            LibrarySubTab.RECENTLY_ADDED -> uiState.tracks
                .filter(matchesQuery)
                .sortedByDescending { if (it.uploadedAt > 0L) it.uploadedAt else it.addedAt }
            else -> uiState.filteredTracks
        }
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

    val hasAudioPlayable = remember(sectionBaseItems) {
        sectionBaseItems.any { it.resolvedMediaType.isAudioPlayable && it.downloadable }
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
                if (uiState.isImporting || uiState.isSyncing) {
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
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort media")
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

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibrarySubTab.entries) { tab ->
                    val selected = selectedSection == tab
                    val countSuffix = when (tab) {
                        LibrarySubTab.ALL_MUSIC -> uiState.allMusicItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.TELEGRAM_MUSIC -> uiState.telegramMusicItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.GOOGLE_DRIVE_MUSIC -> uiState.googleDriveMusicItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.YOUTUBE_MUSIC -> uiState.youtubeMusicItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.APPLE_MUSIC -> uiState.appleMusicItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.SPOTIFY -> uiState.spotifyItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.DOWNLOADS -> uiState.downloadsItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.ALL_VIDEOS -> uiState.allVideoItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.AUDIO -> uiState.audioItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.MUSIC_VIDEOS -> uiState.musicVideoItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.VIDEOS -> uiState.videoItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.VOICE -> uiState.voiceItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.IMAGES -> uiState.imageItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.OTHER -> uiState.otherItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.FAVORITES -> uiState.favoriteTracks.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        LibrarySubTab.RECENTLY_PLAYED -> uiState.recentlyPlayedItems.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""
                        else -> ""
                    }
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
                                    onSelectSection(tab)
                                }
                            }
                            .testTag("lib_tab_${tab.name.lowercase()}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "${tab.label}$countSuffix",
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
                placeholder = { Text("Search music, video, voice, image, caption…") },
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

            if (selectedSection == LibrarySubTab.ALL_MEDIA || selectedSection == LibrarySubTab.ALL_MUSIC) {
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
                when (selectedSection) {
                    LibrarySubTab.COUNTRY -> {
                        items(countries, key = { "country_${it.key}" }) { (country, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Public,
                                title = country,
                                subtitle = "${tracks.size} item${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.LANGUAGE -> {
                        items(languages, key = { "lang_${it.key}" }) { (language, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Language,
                                title = language,
                                subtitle = "${tracks.size} item${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.GENRE -> {
                        items(genres, key = { "genre_${it.key}" }) { (genre, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.GraphicEq,
                                title = genre,
                                subtitle = "${tracks.size} item${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.ALBUMS -> {
                        items(albums, key = { "album_${it.key}" }) { (album, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Album,
                                title = album,
                                subtitle = "${tracks.size} item${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.ARTISTS -> {
                        items(artists, key = { "artist_${it.key}" }) { (artist, tracks) ->
                            GroupedCollectionRow(
                                icon = Icons.Filled.Person,
                                title = artist,
                                subtitle = "${tracks.size} item${if (tracks.size == 1) "" else "s"}",
                                onPlay = { onPlayAll(tracks, false) },
                            )
                        }
                    }
                    LibrarySubTab.IMAGES -> {
                        if (sectionBaseItems.isEmpty()) {
                            item {
                                EmptySectionCard(
                                    title = "No images yet",
                                    subtitle = "Album covers and photos published to @YouMusicianLibrary or imported from your device appear here.",
                                    onReset = if (uiState.filter.query.isNotBlank()) {
                                        { onQueryChange("") }
                                    } else null,
                                )
                            }
                        } else {
                            item {
                                Text(
                                    text = "${sectionBaseItems.size} image${if (sectionBaseItems.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(sectionBaseItems.chunked(2)) { pair ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    pair.forEach { imageTrack ->
                                        ImageGalleryCard(
                                            track = imageTrack,
                                            onClick = { onOpenMedia(imageTrack, sectionBaseItems) },
                                            onToggleFavorite = { onToggleFavorite(imageTrack) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (sectionBaseItems.isEmpty()) {
                            item {
                                EmptySectionCard(
                                    title = "No ${selectedSection.label.lowercase()} found",
                                    subtitle = if (uiState.filter.query.isNotBlank() || uiState.filter.selectedCategory != MusicCategories.ALL) {
                                        "Try clearing your search or choosing another filter."
                                    } else {
                                        "Items of this type from @YouMusicianLibrary or local imports will appear here."
                                    },
                                    onReset = if (uiState.filter.query.isNotBlank() || uiState.filter.selectedCategory != MusicCategories.ALL) {
                                        {
                                            onQueryChange("")
                                            onSelectCategory(MusicCategories.ALL)
                                        }
                                    } else null,
                                )
                            }
                        } else {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${sectionBaseItems.size} item${if (sectionBaseItems.size == 1) "" else "s"} • ${uiState.filter.sortOption.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (hasAudioPlayable) {
                                        OutlinedButton(
                                            onClick = { onPlayAll(sectionBaseItems, false) },
                                            modifier = Modifier.testTag("library_play_all_btn"),
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play")
                                        }
                                        OutlinedButton(
                                            onClick = { onPlayAll(sectionBaseItems, true) },
                                            modifier = Modifier.testTag("library_shuffle_btn"),
                                        ) {
                                            Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Shuffle")
                                        }
                                    }
                                }
                            }

                            items(sectionBaseItems, key = { it.id }) { track ->
                                TrackRow(
                                    track = track,
                                    isCurrentTrack = uiState.playback.currentTrackId == track.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onClick = { onOpenMedia(track, sectionBaseItems) },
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
private fun EmptySectionCard(
    title: String,
    subtitle: String,
    onReset: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(28.dp),
        ) {
            Icon(
                Icons.Filled.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onReset != null) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onReset) {
                    Text("Reset Filters")
                }
            }
        }
    }
}

@Composable
private fun ImageGalleryCard(
    track: TrackEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageModel = track.artworkUri?.takeIf { it.isNotBlank() } ?: track.uri
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("image_card_${track.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = track.title,
                    placeholder = painterResource(R.drawable.img_album_default),
                    error = painterResource(R.drawable.img_album_default),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .testTag("image_fav_${track.id}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                    ) {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorite ${track.title}",
                            tint = if (track.isFavorite) Color(0xFFFF4D6D) else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    if (track.width > 0 && track.height > 0) append("${track.width}×${track.height}")
                    else append("Image")
                    when (track.sourceType) {
                        "TELEGRAM" -> append(" • TG")
                        "GOOGLE_DRIVE" -> append(" • DRIVE")
                        "YOUTUBE_MUSIC" -> append(" • YT")
                        "APPLE_MUSIC" -> append(" • APPLE")
                        "SPOTIFY" -> append(" • SPOTIFY")
                        else -> append(" • LOCAL")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
