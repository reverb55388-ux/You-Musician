package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.YouMusicianDatabase
import com.example.plugins.BuiltInPlugins
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginCapability
import com.example.plugins.PluginExecutionContext
import com.example.plugins.PluginManager
import com.example.plugins.PluginManifest
import com.example.plugins.PluginPermission
import com.example.plugins.PluginSecurityVerifier
import com.example.plugins.PluginStatus
import com.example.plugins.YouMusicianPlugin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PluginManagerRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: YouMusicianDatabase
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

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YouMusicianDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `full plugin lifecycle install disable enable update uninstall persists in Room`() = runTest {
        val dao = db.youMusicianDao()
        val manager = PluginManager(dao, phoneProfile)
        val eqId = "audio.studio_eq"
        val perms = setOf(PluginPermission.AUDIO_EFFECTS, PluginPermission.READ_LIBRARY)

        val installRes = manager.installPlugin(eqId, perms)
        assertTrue(installRes.ok)

        var rec = manager.pluginRecords.first().first { it.manifest.id == eqId }
        assertTrue(rec.isInstalled)
        assertTrue(rec.isEnabled)
        assertTrue(rec.updateAvailable)
        assertEquals(PluginStatus.UPDATE_AVAILABLE, rec.status)

        assertTrue(manager.setPluginEnabled(eqId, false).ok)
        rec = manager.pluginRecords.first().first { it.manifest.id == eqId }
        assertFalse(rec.isEnabled)

        assertTrue(manager.setPluginEnabled(eqId, true).ok)
        rec = manager.pluginRecords.first().first { it.manifest.id == eqId }
        assertTrue(rec.isEnabled)

        assertTrue(manager.updatePlugin(eqId).ok)
        rec = manager.pluginRecords.first().first { it.manifest.id == eqId }
        assertEquals("1.1.0", rec.installedVersion)
        assertFalse(rec.updateAvailable)
        assertEquals(PluginStatus.ENABLED, rec.status)

        assertTrue(manager.uninstallPlugin(eqId).ok)
        rec = manager.pluginRecords.first().first { it.manifest.id == eqId }
        assertFalse(rec.isInstalled)
        assertEquals(PluginStatus.AVAILABLE, rec.status)
    }

    @Test
    fun `permission and compatibility gates reject invalid installs safely`() = runTest {
        val dao = db.youMusicianDao()
        val noBtProfile = phoneProfile.copy(hasBluetooth = false)
        val manager = PluginManager(dao, noBtProfile)

        // Missing required permission
        val missingPerm = manager.installPlugin("audio.studio_eq", setOf(PluginPermission.AUDIO_EFFECTS))
        assertFalse(missingPerm.ok)
        assertTrue(missingPerm.message.contains("permission", ignoreCase = true))

        // Incompatible device (Bluetooth required)
        val incompat = manager.installPlugin("bluetooth.headset_guard", setOf(PluginPermission.BLUETOOTH_AUDIO))
        assertFalse(incompat.ok)
        assertTrue(incompat.message.contains("Bluetooth", ignoreCase = true))
    }

    @Test
    fun `crashing plugin is isolated automatically without breaking host app`() = runTest {
        val dao = db.youMusicianDao()
        val unsigned = PluginManifest(
            id = "test.crash_demo",
            name = "Crash Test Plugin",
            author = "QA",
            description = "Throws intentionally during health checks.",
            version = "1.0.0",
            capabilities = setOf(PluginCapability.AUDIO),
            permissions = emptySet(),
        )
        val crashingPlugin = object : YouMusicianPlugin {
            override val manifest = unsigned.copy(
                signatureSha256 = PluginSecurityVerifier.computeManifestSha256(unsigned),
            )
            override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
                throw IllegalStateException("Simulated plugin crash")
            }
        }
        val manager = PluginManager(dao, phoneProfile, BuiltInPlugins.all() + crashingPlugin)
        assertTrue(manager.installPlugin("test.crash_demo", emptySet()).ok)

        // First failure: caught & logged safely
        val f1 = manager.runHealthCheck("test.crash_demo")
        assertFalse(f1.ok)
        var rec = manager.pluginRecords.first().first { it.manifest.id == "test.crash_demo" }
        assertEquals(1, rec.failureCount)

        // Second consecutive failure: auto-isolated (disabled)
        val f2 = manager.runHealthCheck("test.crash_demo")
        assertFalse(f2.ok)
        rec = manager.pluginRecords.first().first { it.manifest.id == "test.crash_demo" }
        assertFalse(rec.isEnabled)
        assertEquals(PluginStatus.ERROR_ISOLATED, rec.status)

        val logs = dao.observePluginErrorLogs().first()
        assertTrue(logs.any { it.level == "ISOLATED" && it.pluginId == "test.crash_demo" })
    }

    @Test
    fun `declarative extension installs valid JSON and rejects untrusted APK payload`() = runTest {
        val dao = db.youMusicianDao()
        val manager = PluginManager(dao, phoneProfile)

        val bad = manager.installDeclarativeExtension(
            """{"id":"bad.apk","name":"Bad Apk","description":"download evil.apk","version":"1.0.0","capabilities":["AUDIO"]}""",
            emptySet(),
        )
        assertFalse(bad.ok)

        val good = manager.installDeclarativeExtension(
            """{"id":"library.night_mix","name":"Night Mix Shelf","description":"Late-night acoustic filter rules.","version":"1.0.0","capabilities":["MUSIC_LIBRARY"],"permissions":["READ_LIBRARY"]}""",
            emptySet(),
        )
        assertTrue(good.ok)
        val rec = manager.pluginRecords.first().first { it.manifest.id == "library.night_mix" }
        assertTrue(rec.isDeclarativeExtension)
        assertTrue(rec.isEnabled)
    }

    @Test
    fun `migration 3 to 4 preserves existing media rows and adds plugin tables`() {
        val dbName = "migration_test_3_4_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `mediaType` TEXT NOT NULL DEFAULT 'AUDIO'
                        )
                        """.trimIndent(),
                    )
                    db.execSQL("INSERT INTO tracks (title, mediaType) VALUES ('Preserved Song', 'AUDIO')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        YouMusicianDatabase.MIGRATION_3_4.migrate(sqliteDb)

        sqliteDb.query("SELECT title FROM tracks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Preserved Song", c.getString(0))
        }
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='installed_plugins'").use { c ->
            assertTrue(c.moveToFirst())
        }
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='plugin_error_logs'").use { c ->
            assertTrue(c.moveToFirst())
        }
        helper.close()
        context.deleteDatabase(dbName)
    }
}
