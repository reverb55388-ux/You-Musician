package com.example

import com.example.data.import.FilenameMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Test

class FilenameMetadataParserTest {

    @Test
    fun `parses artist and title with leading track number`() {
        val parsed = FilenameMetadataParser.parse("03 - Acoustic_Sessions - Morning Light.mp3")
        assertEquals("Acoustic Sessions", parsed.artist)
        assertEquals("Morning Light", parsed.title)
        assertEquals("Acoustic", parsed.suggestedCategory)
    }

    @Test
    fun `marks missing artist as Unknown instead of inventing metadata`() {
        val parsed = FilenameMetadataParser.parse("lofi_midnight_study.flac")
        assertEquals("Unknown", parsed.artist)
        assertEquals("lofi midnight study", parsed.title)
        assertEquals("Lo-Fi", parsed.suggestedCategory)
    }

    @Test
    fun `prefers matching preset genre over fallback text`() {
        val category = FilenameMetadataParser.inferCategory("Jazz", "random track title")
        assertEquals("Jazz", category)
    }

    @Test
    fun `returns Unknown when category cannot be identified`() {
        val category = FilenameMetadataParser.inferCategory(null, "track_001_final")
        assertEquals("Unknown", category)
    }
}
