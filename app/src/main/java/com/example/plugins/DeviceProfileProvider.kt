package com.example.plugins

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import com.example.BuildConfig

object DeviceProfileProvider {

    fun inspect(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val smallestWidthDp = context.resources.configuration.smallestScreenWidthDp
        val isTablet = smallestWidthDp >= 600 ||
            (context.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        val hasBluetooth = context.packageManager?.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ?: false
        return DeviceProfile(
            apiLevel = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            isTablet = isTablet,
            isLowRamDevice = isLowRam,
            hasBluetooth = hasBluetooth,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            appVersion = BuildConfig.VERSION_NAME,
        )
    }
}
