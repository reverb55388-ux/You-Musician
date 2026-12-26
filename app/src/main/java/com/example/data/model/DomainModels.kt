package com.example.data.model

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class TrackSource(val label: String, val shortBadge: String) {
    LOCAL("Device", "LOCAL"),
    TELEGRAM("Telegram", "TG"),
    GOOGLE_DRIVE("Google Drive", "DRIVE"),
    YOUTUBE_MUSIC("YouTube Music", "YT"),
    APPLE_MUSIC("Apple Music", "APPLE"),
    SPOTIFY("Spotify", "SPOTIFY");

    val supportsDirectExoPlayer: Boolean
        get() = this == LOCAL || this == TELEGRAM || this == GOOGLE_DRIVE

    companion object {
        fun fromRaw(raw: String?): TrackSource {
            val upper = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == upper } ?: LOCAL
        }
    }
}

enum class TrackAvailability(val label: String) {
    AVAILABLE("Available"),
    EXTERNAL_APP_REQUIRED("Official App"),
    UNAVAILABLE("Unavailable"),
    PREMIUM_REQUIRED("Premium Needed"),
    EXCEEDS_LIMIT("Open in Telegram"),
}

enum class MediaType(val label: String, val shortBadge: String) {
    AUDIO("Audio", "AUDIO"),
    MUSIC_VIDEO("Music Video", "MV"),
    VIDEO("Video", "VIDEO"),
    VOICE("Voice", "VOICE"),
    IMAGE("Image", "IMG"),
    OTHER("Attachment", "FILE");

    val isAudioPlayable: Boolean
        get() = this == AUDIO || this == VOICE

    val isVideoPlayable: Boolean
        get() = this == VIDEO || this == MUSIC_VIDEO

    companion object {
        fun fromRaw(raw: String?): MediaType {
            val upper = raw?.trim()?.uppercase()?.replace(" ", "_").orEmpty()
            return entries.firstOrNull { it.name == upper } ?: AUDIO
        }
    }
}

enum class SortOption(val label: String) {
    RECENT_UPLOADED("Recently Added"),
    RECENTLY_PLAYED("Recently Played"),
    TITLE("Song Title A–Z"),
    ARTIST("Artist A–Z"),
    ALBUM("Album A–Z"),
    COUNTRY("Country A–Z"),
    LANGUAGE("Language A–Z"),
    GENRE("Genre A–Z"),
    MOST_PLAYED("Most Played"),
    DURATION("Duration"),
}

enum class EqualizerPreset(val label: String, val subtitle: String) {
    FLAT("Flat", "Balanced studio reference"),
    BASS_BOOST("Bass Boost", "Enhanced low-end punch"),
    VOCAL("Vocal", "Clear mids for voice & acoustic"),
    STUDIO("Studio Warm", "Subtle warmth and sparkle"),
    ACOUSTIC("Acoustic", "Natural open room presence"),
}

enum class AudioQuality(val label: String) {
    AUTO("Auto (Recommended)"),
    HIGH("High Quality"),
    STANDARD("Data Saver"),
}

object MusicCategories {
    val PRESETS = listOf(
        "Bangla",
        "Hindi",
        "English",
        "Worship",
        "Acoustic",
        "Instrumental",
        "Pop",
        "Hip-Hop",
        "Lo-Fi",
        "Classical",
        "Rock",
        "Jazz",
        "Live Session",
        "Music Video",
        "Video",
        "Voice",
        "Image",
        "Podcast",
        "Unknown",
    )

    const val ALL = "All"
    const val FAVORITES = "Favorites"
    const val UNKNOWN = "Unknown"
}

data class CategorySummary(
    val name: String,
    val trackCount: Int,
)

data class ImportReport(
    val importedCount: Int = 0,
    val exactDuplicatesSkipped: Int = 0,
    val metadataDuplicatesSkipped: Int = 0,
    val failedCount: Int = 0,
    val skippedItems: List<String> = emptyList(),
    val failedItems: List<String> = emptyList(),
    val sourceLabel: String = "Local Import",
) {
    val totalDuplicatesSkipped: Int
        get() = exactDuplicatesSkipped + metadataDuplicatesSkipped
}

data class DuplicateGroup(
    val reason: String,
    val tracks: List<TrackEntity>,
)
