package com.volumebutton

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * FR-13: restore overlay after device reboot when autostart is enabled.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Prefs(context)
        if (!prefs.autoStart) return
        OverlayService.start(context)
    }
}
