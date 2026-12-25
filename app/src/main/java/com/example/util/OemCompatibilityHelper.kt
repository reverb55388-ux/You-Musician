package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class DeviceCompatibilityInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val ramTier: String,
    val isLowRamDevice: Boolean,
    val supportedAbis: String,
    val batteryGuidance: String,
)

/**
 * Provides RAM-tier detection and OEM-specific background playback guidance
 * without introducing any device-only restrictions.
 */
object OemCompatibilityHelper {

    fun inspectDevice(context: Context): DeviceCompatibilityInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val ramTier = when {
            isLowRam || totalRamGb in 0.1..3.5 -> "Low-RAM Optimized"
            totalRamGb in 3.5..6.5 -> "Balanced (Medium RAM)"
            totalRamGb > 6.5 -> "Full (High RAM)"
            else -> "Standard"
        }
        val mfg = Build.MANUFACTURER.orEmpty().trim()
        val abis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "Universal" }

        return DeviceCompatibilityInfo(
            manufacturer = mfg.replaceFirstChar { it.uppercase() }.ifBlank { "Android" },
            model = Build.MODEL.orEmpty().ifBlank { "Smartphone" },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
            apiLevel = Build.VERSION.SDK_INT,
            ramTier = ramTier,
            isLowRamDevice = isLowRam,
            supportedAbis = abis,
            batteryGuidance = guidanceForManufacturer(mfg),
        )
    }

    fun guidanceForManufacturer(rawManufacturer: String): String {
        val m = rawManufacturer.lowercase()
        return when {
            "samsung" in m ->
                "One UI: Settings → Apps → You Musician → Battery → Unrestricted."
            "xiaomi" in m || "redmi" in m || "poco" in m ->
                "MIUI / HyperOS: App info → Battery saver → No restrictions, and enable Autostart."
            "realme" in m || "oppo" in m || "oneplus" in m ->
                "ColorOS / OxygenOS / Realme UI: App info → Battery usage → Allow background activity."
            "vivo" in m || "iqoo" in m ->
                "Funtouch / OriginOS: Settings → Battery → Background power consumption → High background usage."
            "infinix" in m || "tecno" in m || "itel" in m ->
                "XOS / HiOS: Phone Master → Auto-start / Power Marathon → Exclude You Musician from battery optimization."
            "google" in m ->
                "Pixel: Settings → Apps → You Musician → App battery usage → Unrestricted."
            "motorola" in m ->
                "Motorola: Settings → Apps → You Musician → Battery → Unrestricted."
            "nokia" in m || "hmd" in m ->
                "Nokia: Settings → Apps → You Musician → Battery → Unrestricted."
            else ->
                "Settings → Apps → You Musician → Battery → Unrestricted (for uninterrupted screen-off playback)."
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
