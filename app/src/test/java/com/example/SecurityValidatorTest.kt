package com.example

import com.example.network.SecurityValidator
import com.example.network.UrlValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityValidatorTest {

    @Test
    fun `accepts valid https backend URL and strips trailing slash`() {
        val result = SecurityValidator.validateBackendBaseUrl("https://api.youmusician.app/")
        assertTrue(result is UrlValidationResult.Valid)
        assertEquals("https://api.youmusician.app", (result as UrlValidationResult.Valid).normalizedUrl)
    }

    @Test
    fun `rejects cleartext http URL`() {
        val result = SecurityValidator.validateBackendBaseUrl("http://api.youmusician.app")
        assertTrue(result is UrlValidationResult.Invalid)
    }

    @Test
    fun `rejects direct api telegram org URL`() {
        val result = SecurityValidator.validateBackendBaseUrl("https://api.telegram.org/bot123456:ABCDEF")
        assertTrue(result is UrlValidationResult.Invalid)
    }

    @Test
    fun `sanitizeStreamUrl blocks direct telegram links and allows relative backend paths`() {
        val ok = SecurityValidator.sanitizeStreamUrl("https://proxy.example.com", "/api/tracks/abc/stream")
        assertEquals("https://proxy.example.com/api/tracks/abc/stream", ok)

        val blocked = SecurityValidator.sanitizeStreamUrl(
            "https://proxy.example.com",
            "https://api.telegram.org/file/bot123456789:ABCDEFGHIJKLMNOPQRSTUVWXYZ12345/music.mp3",
        )
        assertNull(blocked)
    }
}
