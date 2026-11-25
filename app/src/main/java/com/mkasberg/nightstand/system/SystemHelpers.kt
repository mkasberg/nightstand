package com.mkasberg.nightstand.system

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.net.toUri

private const val TAG = "SystemHelpers"
private const val PREFS = "nightstand_system"
private const val KEY_BATTERY_PROMPTED = "battery_prompted"

/**
 * On first launch, asks the user to exclude the app from battery optimisation (once). Some ROMs lack the
 * settings activity, so failures are swallowed. Returns true when the request was fired.
 */
fun requestBatteryOptimizationExemptionOnce(context: Context, launch: (Intent) -> Unit): Boolean {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (prefs.getBoolean(KEY_BATTERY_PROMPTED, false)) return false
    prefs.edit().putBoolean(KEY_BATTERY_PROMPTED, true).apply()
    val pm = context.getSystemService(PowerManager::class.java)
    if (pm.isIgnoringBatteryOptimizations(context.packageName)) return false
    return try {
        launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
        true
    } catch (e: Exception) {
        Log.w(TAG, "battery optimisation request unavailable: $e")
        false
    }
}

/**
 * What system auto-brightness would roughly pick, 0..1: the system brightness setting, which is also the
 * level the Echo Show's auto-brightness is anchored to. Null when unreadable.
 */
fun autoBrightnessEstimate(context: Context): Float? = try {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
} catch (e: Settings.SettingNotFoundException) {
    null
}
