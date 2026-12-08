package com.volumebutton

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.button.MaterialButtonToggleGroup
import android.widget.Button
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * FR-18..FR-22: minimal customization settings.
 * Changes are applied to the running overlay immediately (ACTION_APPLY).
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)

        setupPermissionBanner()
        requestRuntimePermissionsOnce()
        setupStepGroup()
        setupSizeGroup()
        setupOpacityGroup()
        setupOrientationGroup()
        setupShapeGroup()
        setupShowText()
        setupSysVolumeUi()
        setupAutoStart()
        setupBatterySection()
        setupEnabled()
        updateAutostartAvailability()
    }

    override fun onResume() {
        super.onResume()
        setupPermissionBanner()
        updateAutostartAvailability()
    }

    private fun setupBatterySection() {
        val root = findViewById<View>(R.id.settings_root)
        findViewById<Button>(R.id.btn_battery_settings).setOnClickListener {
            // MIUI/HyperOS aggressively kills background apps; ask for a
            // battery optimization exemption so the overlay survives doze.
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            )
            try {
                startActivity(intent)
            } catch (e: Exception) {
                Snackbar.make(root, R.string.battery_request_failed, Snackbar.LENGTH_LONG).show()
            }
        }
        findViewById<Button>(R.id.btn_app_settings).setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
            Snackbar.make(root, R.string.miui_autostart_hint, Snackbar.LENGTH_LONG).show()
        }
    }

    /** Replaces the old start/stop button: master on/off for the overlay.
     *  Enabling is only possible after overlay permission is granted. */
    private var suppressEnabledListener = false

    private fun setupEnabled() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_enabled)
        suppressEnabledListener = true
        switch.isChecked = prefs.enabled
        suppressEnabledListener = false
        switch.setOnCheckedChangeListener { _, checked ->
            if (suppressEnabledListener) return@setOnCheckedChangeListener
            if (checked && !Settings.canDrawOverlays(this)) {
                Snackbar.make(
                    findViewById(R.id.settings_root),
                    R.string.permission_needed,
                    Snackbar.LENGTH_LONG
                ).show()
                // Revert: cannot be enabled without permissions.
                suppressEnabledListener = true
                switch.isChecked = false
                suppressEnabledListener = false
                return@setOnCheckedChangeListener
            }
            prefs.enabled = checked
            updateAutostartAvailability()
            if (checked) {
                OverlayService.start(this)
            } else {
                OverlayService.stop(this)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Refresh the permission banner whenever the screen returns to the app.
        if (hasFocus) setupPermissionBanner()
    }

    private fun setupPermissionBanner() {
        val banner = findViewById<View>(R.id.permission_banner)
        val button = findViewById<Button>(R.id.btn_grant_permission)
        val canDraw = Settings.canDrawOverlays(this)
        banner.visibility = if (canDraw) android.view.View.GONE else android.view.View.VISIBLE
        button.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    /** Request dangerous runtime permissions once: notifications (API 33+)
     *  and phone state (needed for cellular call detection, FR-4/FR-6). */
    private fun requestRuntimePermissionsOnce() {
        val wanted = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) wanted += Manifest.permission.POST_NOTIFICATIONS
        }
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) wanted += Manifest.permission.READ_PHONE_STATE
        if (wanted.isNotEmpty()) {
            requestPermissions(wanted.toTypedArray(), 100)
        }
    }

    private fun setupStepGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_step)
        val index = when (prefs.stepPercent) {
            Prefs.STEP_1 -> 0
            Prefs.STEP_2 -> 1
            Prefs.STEP_10 -> 3
            else -> 2
        }
        group.check(group.getChildAt(index).id)
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.stepPercent = when (checkedId) {
                R.id.btn_step_1 -> Prefs.STEP_1
                R.id.btn_step_2 -> Prefs.STEP_2
                R.id.btn_step_10 -> Prefs.STEP_10
                else -> Prefs.STEP_5
            }
            applySettings()
        }
    }

    private fun setupSizeGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_size)
        group.check(
            when (prefs.sizePreset) {
                Prefs.SIZE_SMALL -> R.id.btn_size_s
                Prefs.SIZE_LARGE -> R.id.btn_size_l
                else -> R.id.btn_size_m
            }
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.sizePreset = when (checkedId) {
                R.id.btn_size_s -> Prefs.SIZE_SMALL
                R.id.btn_size_l -> Prefs.SIZE_LARGE
                else -> Prefs.SIZE_MEDIUM
            }
            applySettings()
        }
    }

    private fun setupOpacityGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_opacity)
        val nearest = listOf(20, 40, 60, 80, 100).minByOrNull {
            kotlin.math.abs(it - prefs.opacity)
        } ?: 100
        group.check(
            when (nearest) {
                20 -> R.id.btn_op_20
                40 -> R.id.btn_op_40
                60 -> R.id.btn_op_60
                80 -> R.id.btn_op_80
                else -> R.id.btn_op_100
            }
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.opacity = when (checkedId) {
                R.id.btn_op_20 -> 20
                R.id.btn_op_40 -> 40
                R.id.btn_op_60 -> 60
                R.id.btn_op_80 -> 80
                else -> 100
            }
            applySettings()
        }
    }

    private fun setupOrientationGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_layout)
        group.check(
            if (prefs.orientation == Prefs.ORIENTATION_VERTICAL) R.id.btn_layout_v
            else R.id.btn_layout_h
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.orientation = if (checkedId == R.id.btn_layout_v)
                Prefs.ORIENTATION_VERTICAL else Prefs.ORIENTATION_HORIZONTAL
            applySettings()
        }
    }

    private fun setupShapeGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_shape)
        group.check(
            if (prefs.buttonShape == Prefs.SHAPE_ROUND) R.id.btn_shape_round
            else R.id.btn_shape_rounded
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.buttonShape = if (checkedId == R.id.btn_shape_round)
                Prefs.SHAPE_ROUND else Prefs.SHAPE_ROUNDED
            applySettings()
        }
    }

    private fun setupShowText() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_show_text)
        switch.isChecked = prefs.showText
        switch.setOnCheckedChangeListener { _, checked ->
            prefs.showText = checked
            applySettings()
        }
    }

    private fun setupSysVolumeUi() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_sys_volume_ui)
        switch.isChecked = prefs.showSystemVolumeUi
        switch.setOnCheckedChangeListener { _, checked ->
            prefs.showSystemVolumeUi = checked
        }
    }

    private fun setupAutoStart() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_autostart)
        suppressAutostartListener = true
        switch.isChecked = prefs.autoStart
        suppressAutostartListener = false
        switch.setOnCheckedChangeListener { _, checked ->
            if (suppressAutostartListener) return@setOnCheckedChangeListener
            prefs.autoStart = checked
            if (!checked) {
                Snackbar.make(
                    findViewById(R.id.settings_root),
                    R.string.autostart_disabled_hint,
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private var suppressAutostartListener = false

    /**
     * Autostart is only meaningful (and only editable) while the master
     * switch is on: with master off the autostart switch is disabled and
     * shown off, but the saved value is preserved; turning the master back
     * on restores the saved value on the switch.
     */
    private fun updateAutostartAvailability() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_autostart)
        val masterOn = prefs.enabled
        suppressAutostartListener = true
        switch.isEnabled = masterOn
        switch.isChecked = masterOn && prefs.autoStart
        suppressAutostartListener = false
    }

    private fun applySettings() {
        // Only rebuild a RUNNING overlay — changing a setting must never
        // start the overlay while it is disabled (user-reported bug).
        if (OverlayService.isRunning) OverlayService.apply(this)
    }
}
