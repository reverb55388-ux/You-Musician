package com.example.data.import

import com.example.data.model.MusicCategories

data class ParsedFilenameMetadata(
    val title: String,
    val artist: String,
    val suggestedCategory: String,
)

/**
 * Parses human-readable artist/title metadata from filenames when ID3 tags are absent.
 * Marks unidentifiable values as "Unknown" rather than inventing metadata.
 */
object FilenameMetadataParser {

    private val audioExtensions = Regex("""\.(mp3|m4a|aac|wav|flac|ogg|opus|wma|webm)$""", RegexOption.IGNORE_CASE)
    private val leadingTrackNum = Regex("""^\d{1,3}[\s._\-]+""")
    private val dashSeparator = Regex("""\s+[–—-]\s+""")

    fun parse(fileName: String, rawGenre: String? = null): ParsedFilenameMetadata {
        val stripped = fileName
            .substringAfterLast('/')
            .replace(audioExtensions, "")
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .replace(leadingTrackNum, "")
            .trim()

        val (artist, title) = if (dashSeparator.containsMatchIn(stripped)) {
            val parts = stripped.split(dashSeparator, limit = 2)
            val parsedArtist = parts[0].trim().ifBlank { MusicCategories.UNKNOWN }
            val parsedTitle = parts[1].trim().ifBlank { stripped.ifBlank { MusicCategories.UNKNOWN } }
            parsedArtist to parsedTitle
        } else {
            MusicCategories.UNKNOWN to stripped.ifBlank { MusicCategories.UNKNOWN }
        }

        val category = inferCategory(rawGenre, "$title $artist")
        return ParsedFilenameMetadata(
            title = title,
            artist = artist,
            suggestedCategory = category,
        )
    }

    fun inferCategory(rawGenre: String?, fallbackText: String = ""): String {
        val directGenre = rawGenre?.trim()
        if (!directGenre.isNullOrBlank()) {
            MusicCategories.PRESETS.firstOrNull { it.equals(directGenre, ignoreCase = true) }?.let {
                return it
            }
            if (directGenre.length <= 24) {
                return directGenre.replaceFirstChar { it.uppercase() }
            }
        }
        val combined = fallbackText.lowercase()
        return when {
            listOf("bangla", "bengali", "rabindra", "nazrul", "bhatiali").any { it in combined } -> "Bangla"
            listOf("hindi", "bollywood").any { it in combined } -> "Hindi"
            listOf("english").any { it in combined } -> "English"
            listOf("worship", "gospel", "praise", "hymn", "psalm").any { it in combined } -> "Worship"
            listOf("acoustic", "unplugged").any { it in combined } -> "Acoustic"
            listOf("instrumental", "backing track", "karaoke").any { it in combined } -> "Instrumental"
            listOf("lo-fi", "lofi", "chillhop").any { it in combined } -> "Lo-Fi"
            listOf("hip hop", "hip-hop", "rap").any { it in combined } -> "Hip-Hop"
            listOf("classical", "symphony", "sonata", "orchestra").any { it in combined } -> "Classical"
            listOf("jazz", "bossa", "swing", "blues").any { it in combined } -> "Jazz"
            listOf("rock", "metal", "indie", "punk").any { it in combined } -> "Rock"
            listOf("live session", "concert").any { it in combined } -> "Live Session"
            listOf("podcast", "episode", "sermon", "interview").any { it in combined } -> "Podcast"
            else -> MusicCategories.UNKNOWN
        }
    }
}
