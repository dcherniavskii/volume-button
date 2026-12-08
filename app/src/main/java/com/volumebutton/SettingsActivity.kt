package com.volumebutton

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.button.MaterialButtonToggleGroup
import android.widget.Button
import android.widget.TextView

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
        setupStepGroup()
        setupSizeGroup()
        setupOpacitySlider()
        setupZoneGroup()
        setupAutoStart()
        setupStartStop()
    }

    override fun onResume() {
        super.onResume()
        setupPermissionBanner()
        updateStartStopButton()
    }

    private fun setupStartStop() {
        val button = findViewById<Button>(R.id.btn_start_stop)
        button.setOnClickListener {
            if (OverlayService.isRunning) {
                OverlayService.stop(this)
            } else {
                if (!Settings.canDrawOverlays(this)) {
                    Snackbar.make(
                        findViewById(R.id.settings_root),
                        R.string.permission_needed,
                        Snackbar.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                OverlayService.start(this)
            }
            button.postDelayed({ updateStartStopButton() }, 200)
        }
    }

    private fun updateStartStopButton() {
        findViewById<Button>(R.id.btn_start_stop).setText(
            if (OverlayService.isRunning) R.string.stop_overlay else R.string.start_overlay
        )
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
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

    private fun setupOpacitySlider() {
        val seek = findViewById<SeekBar>(R.id.seek_opacity)
        val label = findViewById<TextView>(R.id.opacity_label)
        seek.max = 70 // 30..100
        seek.progress = prefs.opacity - 30
        label.text = getString(R.string.opacity_value, prefs.opacity)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = progress + 30
                label.text = getString(R.string.opacity_value, value)
                prefs.opacity = value
                applySettings()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
    }

    private fun setupZoneGroup() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.group_zone)
        group.check(
            when (prefs.zone) {
                Prefs.ZONE_LEFT -> R.id.btn_zone_left
                Prefs.ZONE_BOTTOM -> R.id.btn_zone_bottom
                else -> R.id.btn_zone_right
            }
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.zone = when (checkedId) {
                R.id.btn_zone_left -> Prefs.ZONE_LEFT
                R.id.btn_zone_bottom -> Prefs.ZONE_BOTTOM
                else -> Prefs.ZONE_RIGHT
            }
            // Zone change resets a custom dragged position.
            prefs.clearPosition()
            applySettings()
        }
    }

    private fun setupAutoStart() {
        val switch = findViewById<MaterialSwitch>(R.id.switch_autostart)
        switch.isChecked = prefs.autoStart
        switch.setOnCheckedChangeListener { _, checked ->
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

    private fun applySettings() {
        OverlayService.apply(this)
    }
}
