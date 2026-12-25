package com.example.data.model

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class TrackSource(val label: String) {
    LOCAL("Device"),
    TELEGRAM("Telegram"),
}

enum class SortOption(val label: String) {
    RECENT("Recently Added"),
    TITLE("Title A–Z"),
    ARTIST("Artist A–Z"),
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
        "Podcast",
        "Uncategorized",
    )

    const val ALL = "All"
    const val FAVORITES = "Favorites"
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
