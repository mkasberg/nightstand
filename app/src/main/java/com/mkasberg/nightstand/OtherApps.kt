package com.mkasberg.nightstand

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** The LineageOS launcher (Trebuchet). */
const val LAUNCHER_PACKAGE = "com.android.launcher3"

/**
 * Quick menu "Other apps": opens the stock launcher explicitly. If it is missing, offers any other home app
 * (never ourselves) through a chooser.
 */
fun launchOtherApps(context: Context) {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent(home).setPackage(LAUNCHER_PACKAGE))
    } catch (e: ActivityNotFoundException) {
        val chooser = Intent.createChooser(home, "Open apps with")
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            // No other home app: nothing to open.
        }
    }
}
