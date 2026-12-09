package com.volumebutton

import android.content.Context
import android.content.SharedPreferences

/**
 * FR-23: all settings persisted between restarts.
 */
class Prefs(context: Context) {

    companion object {
        const val STEPS_10 = 10
        const val STEPS_20 = 20

        const val SIZE_SMALL = 0
        const val SIZE_MEDIUM = 1
        const val SIZE_LARGE = 2

        const val SHAPE_ROUNDED = 0 // HyperOS-style rounded square
        const val SHAPE_ROUND = 1   // circle

        const val ORIENTATION_HORIZONTAL = 0
        const val ORIENTATION_VERTICAL = 1

        const val POS_UNSET = Int.MIN_VALUE
    }

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("volume_button_prefs", Context.MODE_PRIVATE)

    /** FR-18: volume step in percent of max (default 5%). */
    /** Correct hardware-key volume changes to the log step grid. */
    var logPhysicalKeys: Boolean
        get() = sp.getBoolean("log_physical_keys", false)
        set(value) = sp.edit().putBoolean("log_physical_keys", value).apply()

    /** Number of steps over the full volume range: 10 or 20 (log grid). */
    var stepCount: Int
        get() = sp.getInt("step_count", STEPS_10)
        set(value) = sp.edit().putInt("step_count", value).apply()

    /** FR-20: button size preset (S/M/L). */
    var sizePreset: Int
        get() = sp.getInt("size_preset", SIZE_MEDIUM)
        set(value) = sp.edit().putInt("size_preset", value).apply()

    /** FR-21: overlay opacity, 30..100 percent (default 100 for maximum legibility). */
    var opacity: Int
        get() = sp.getInt("opacity", 100)
        set(value) = sp.edit().putInt("opacity", value).apply()

    /** Button shape: rounded square (HyperOS-like) or circle. */
    var buttonShape: Int
        get() = sp.getInt("button_shape", SHAPE_ROUNDED)
        set(value) = sp.edit().putInt("button_shape", value).apply()

    /** Master on/off for the overlay (replaces the start/stop button).
     *  Default OFF: the user enables it explicitly after granting permissions. */
    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(value) = sp.edit().putBoolean("enabled", value).apply()

    /** Button layout orientation: horizontal row or vertical column. */
    var orientation: Int
        get() = sp.getInt("orientation", ORIENTATION_VERTICAL)
        set(value) = sp.edit().putInt("orientation", value).apply()

    /** FR-19: saved custom position (absolute px). POS_UNSET when not dragged yet. */
    var posX: Int
        get() = sp.getInt("pos_x", POS_UNSET)
        set(value) = sp.edit().putInt("pos_x", value).apply()

    var posY: Int
        get() = sp.getInt("pos_y", POS_UNSET)
        set(value) = sp.edit().putInt("pos_y", value).apply()

    /** Show/hide the volume value text between the buttons (default on). */
    var showText: Boolean
        get() = sp.getBoolean("show_text", true)
        set(value) = sp.edit().putBoolean("show_text", value).apply()

    /** FR-13/FR-14: autostart after reboot (default off per request). */
    var autoStart: Boolean
        get() = sp.getBoolean("auto_start", false)
        set(value) = sp.edit().putBoolean("auto_start", value).apply()

    /** FR-11: remember collapsed/expanded state. */
    var collapsed: Boolean
        get() = sp.getBoolean("collapsed", true)
        set(value) = sp.edit().putBoolean("collapsed", value).apply()

    fun clearPosition() = sp.edit()
        .remove("pos_x")
        .remove("pos_y")
        .apply()
}
