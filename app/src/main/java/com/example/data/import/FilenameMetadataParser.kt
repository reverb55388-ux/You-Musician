package com.example.data.import

import com.example.data.model.MusicCategories

data class ParsedFilenameMetadata(
    val title: String,
    val artist: String,
    val suggestedCategory: String,
)

/**
 * Parses human-readable artist/title metadata and suggests a category when ID3 tags are absent.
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
            val parsedArtist = parts[0].trim().ifBlank { "Unknown Artist" }
            val parsedTitle = parts[1].trim().ifBlank { stripped }
            parsedArtist to parsedTitle
        } else {
            "Unknown Artist" to stripped.ifBlank { "Untitled Track" }
        }

        val category = inferCategory(rawGenre, "$title $artist")
        return ParsedFilenameMetadata(
            title = title,
            artist = artist,
            suggestedCategory = category,
        )
    }

    fun inferCategory(rawGenre: String?, fallbackText: String = ""): String {
        val combined = "${rawGenre.orEmpty()} $fallbackText".lowercase()
        val directGenre = rawGenre?.trim()
        if (!directGenre.isNullOrBlank()) {
            MusicCategories.PRESETS.firstOrNull { it.equals(directGenre, ignoreCase = true) }?.let {
                return it
            }
        }
        return when {
            listOf("bangla", "bengali", "rabindra", "nazrul", "bhatiali").any { it in combined } -> "Bangla"
            listOf("hindi", "bollywood", "arijit", "atif", "desi").any { it in combined } -> "Hindi"
            listOf("english", "billboard").any { it in combined } -> "English"
            listOf("worship", "gospel", "praise", "hymn", "psalm").any { it in combined } -> "Worship"
            listOf("acoustic", "unplugged", "guitar", "piano solo").any { it in combined } -> "Acoustic"
            listOf("instrumental", "backing track", "karaoke", "beat", "type beat").any { it in combined } -> "Instrumental"
            listOf("lo-fi", "lofi", "chillhop", "study").any { it in combined } -> "Lo-Fi"
            listOf("hip hop", "hip-hop", "rap", "trap").any { it in combined } -> "Hip-Hop"
            listOf("classical", "symphony", "sonata", "orchestra", "bach", "mozart").any { it in combined } -> "Classical"
            listOf("jazz", "bossa", "swing", "blues").any { it in combined } -> "Jazz"
            listOf("rock", "metal", "indie", "punk", "alt").any { it in combined } -> "Rock"
            listOf("live", "concert", "session", "rehearsal").any { it in combined } -> "Live Session"
            listOf("podcast", "episode", "sermon", "talk", "interview").any { it in combined } -> "Podcast"
            listOf("pop", "dance", "edm", "synth").any { it in combined } -> "Pop"
            !directGenre.isNullOrBlank() && directGenre.length <= 24 -> directGenre.replaceFirstChar { it.uppercase() }
            else -> "Uncategorized"
        }
    }
}
