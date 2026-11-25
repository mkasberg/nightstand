package com.mkasberg.nightstand

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mkasberg.nightstand.ui.nav.NightstandApp
import com.mkasberg.nightstand.ui.nav.SystemActions

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    /**
     * Id of the alarm that is ringing, or null. While set, the ringing screen replaces the clock and the
     * volume keys snooze. Phase 4: set from the full-screen alarm intent's extra and clear on dismiss/snooze.
     */
    var ringingAlarmId: String? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        container = (application as NightstandApplication).container
        // Phase 4: read the ringing alarm id from intent extras (and in onNewIntent).
        setContent {
            NightstandApp(
                container = container,
                system = SystemActions(
                    onOtherApps = { launchOtherApps(this) },
                    // Phase 4: onPickFolder (OpenDocumentTree), onPickSoundFile (OpenDocument audio/*), onPreviewSound.
                ),
                ringingAlarmId = ringingAlarmId,
            )
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val id = ringingAlarmId
        if (id != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            container.alarmController.snooze(id) // Phase 4: the controller stops the sound and schedules the snooze.
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
    }

    private fun enterImmersive() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
