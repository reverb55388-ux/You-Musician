package com.example

import com.example.plugins.BuiltInPlugins
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginCapability
import com.example.plugins.PluginManifest
import com.example.plugins.PluginPermission
import com.example.plugins.PluginSecurityVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PluginSecurityAndCompatibilityTest {

    private val phoneProfile = DeviceProfile(
        apiLevel = 34,
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        isTablet = false,
        isLowRamDevice = false,
        hasBluetooth = true,
        manufacturer = "Samsung",
        model = "SM-A546B",
        appVersion = "1.1.0",
    )

    @Test
    fun `all built-in plugins pass signature verification and cover all 9 API capabilities`() {
        val all = BuiltInPlugins.all()
        assertTrue(all.size >= 9)
        all.forEach { plugin ->
            assertTrue(
                "Built-in plugin ${plugin.manifest.id} must have valid SHA-256 signature",
                PluginSecurityVerifier.verifySignature(plugin.manifest),
            )
        }
        val covered = all.flatMap { it.manifest.capabilities }.toSet()
        assertEquals(PluginCapability.entries.toSet(), covered)
    }

    @Test
    fun `tampered manifest fails SHA-256 signature check`() {
        val original = BuiltInPlugins.StudioEqPlugin().manifest
        val tampered = original.copy(permissions = original.permissions + PluginPermission.WRITE_METADATA)
        assertFalse(PluginSecurityVerifier.verifySignature(tampered))
    }

    @Test
    fun `semver comparison detects updates accurately`() {
        assertTrue(PluginSecurityVerifier.isUpdateAvailable("1.0.0", "1.1.0"))
        assertTrue(PluginSecurityVerifier.isUpdateAvailable("1.1.0", "2.0.0"))
        assertFalse(PluginSecurityVerifier.isUpdateAvailable("1.2.0", "1.2.0"))
        assertFalse(PluginSecurityVerifier.isUpdateAvailable("2.0.0", "1.9.9"))
    }

    @Test
    fun `compatibility check enforces API level, tablet, low-RAM, ABI, and Bluetooth constraints`() {
        val strictManifest = PluginManifest(
            id = "video.pro_codec",
            name = "Pro Video Codec",
            author = "Core",
            description = "Tablet high-RAM test manifest.",
            version = "1.0.0",
            minApiLevel = 33,
            minAppVersion = "1.1.0",
            supportedAbis = listOf("arm64-v8a"),
            supportsPhone = false,
            supportsTablet = true,
            supportsLowRam = false,
            requiresBluetooth = true,
            capabilities = setOf(PluginCapability.VIDEO),
            permissions = setOf(PluginPermission.VIDEO_ENHANCE),
        )

        val phoneResult = PluginSecurityVerifier.checkCompatibility(strictManifest, phoneProfile)
        assertFalse(phoneResult.compatible)
        assertTrue(phoneResult.reasons.any { it.contains("phone", ignoreCase = true) })

        val lowRamNoBtTablet = phoneProfile.copy(isTablet = true, isLowRamDevice = true, hasBluetooth = false)
        val tabletResult = PluginSecurityVerifier.checkCompatibility(strictManifest, lowRamNoBtTablet)
        assertFalse(tabletResult.compatible)
        assertTrue(tabletResult.reasons.any { it.contains("low-RAM", ignoreCase = true) })
        assertTrue(tabletResult.reasons.any { it.contains("Bluetooth", ignoreCase = true) })

        val validTablet = phoneProfile.copy(isTablet = true)
        assertTrue(PluginSecurityVerifier.checkCompatibility(strictManifest, validTablet).compatible)
    }

    @Test
    fun `declarative JSON verifier blocks APK, DEX, DexClassLoader, and insecure http`() {
        val maliciousPayloads = listOf(
            """{"id":"evil.dex","name":"Evil Dex","description":"loads payload.dex","version":"1.0.0","capabilities":["AUDIO"]}""",
            """{"id":"evil.apk","name":"Evil Apk","description":"installs helper.apk","version":"1.0.0","capabilities":["AUDIO"]}""",
            """{"id":"evil.cls","name":"Evil Loader","description":"uses DexClassLoader","version":"1.0.0","capabilities":["AUDIO"]}""",
            """{"id":"evil.http","name":"Evil Http","description":"http://example.com/plugin","version":"1.0.0","capabilities":["AUDIO"]}""",
        )
        maliciousPayloads.forEach { json ->
            val res = PluginSecurityVerifier.parseAndVerifyDeclarativeJson(json)
            assertTrue("Expected rejection for: $json", res.isFailure)
        }

        val validJson = """
            {
              "id": "library.chill_shelf",
              "name": "Chill Shelf Rules",
              "author": "Community",
              "description": "Adds a declarative shelf tag for acoustic tracks.",
              "version": "1.0.0",
              "capabilities": ["MUSIC_LIBRARY"],
              "permissions": ["READ_LIBRARY"]
            }
        """.trimIndent()
        val ok = PluginSecurityVerifier.parseAndVerifyDeclarativeJson(validJson)
        assertTrue(ok.isSuccess)
        assertEquals("library.chill_shelf", ok.getOrThrow().id)
        assertTrue(PluginSecurityVerifier.verifySignature(ok.getOrThrow()))
    }

    @Test
    fun `lyrics and metadata built-in plugins operate safely without inventing facts`() {
        val lyrics = BuiltInPlugins.SyncedLyricsCompanionPlugin().parseLyrics(
            "[00:12.500] First line\nPlain line",
        )
        assertEquals(2, lyrics.size)
        assertEquals(12_500L, lyrics[0].timestampMs)
        assertEquals("First line", lyrics[0].text)
        assertEquals(null, lyrics[1].timestampMs)

        val tagger = BuiltInPlugins.CleanMetadataTaggerPlugin()
        assertEquals("Late Night Song", tagger.normalizeTitle("Late_Night_Song.mp3", ""))
        assertEquals("Unknown", tagger.normalizeTag("   "))
    }
}
