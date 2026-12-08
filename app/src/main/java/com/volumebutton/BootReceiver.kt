package com.volumebutton

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * FR-13: restore overlay after device reboot when autostart is enabled.
 *
 * Also self-heals on unlock (USER_PRESENT / SCREEN_ON): MIUI/HyperOS may
 * freeze or kill the overlay process while the device is locked, leaving a
 * stale or unresponsive overlay. Starting the service again is idempotent —
 * if it is already running, OverlayService re-asserts the foreground state
 * and rebuilds the window only when it is missing.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        // Master switch: a disabled overlay must not come back on unlock/boot.
        if (!prefs.enabled) return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                if (!prefs.autoStart) return
                OverlayService.start(context)
            }
            Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                OverlayService.start(context)
            }
        }
    }
}
