package com.volumebutton

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.ServiceCompat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Persistent overlay with volume +/- buttons (FR-1..FR-12, FR-19..FR-22).
 *
 * Started as a foreground service; auto-restarted on boot via [BootReceiver].
 * Applies settings changes on [ACTION_APPLY].
 */
class OverlayService : Service(), AudioRouter.Listener, ComponentCallbacks2 {

    companion object {
        const val ACTION_APPLY = "com.volumebutton.action.APPLY"
        const val ACTION_STOP = "com.volumebutton.action.STOP"
        const val CHANNEL_ID = "volume_overlay"
        private const val NOTIFICATION_ID = 1
        private const val REPEAT_INTERVAL_MS = 100L // FR-3
        private const val LONG_PRESS_DELAY_MS = 400L
        private const val INDICATOR_HIDE_MS = 1500L // FR-12
        private const val DRAG_THRESHOLD_DP = 8

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun apply(context: Context) {
            sendAction(context, ACTION_APPLY)
        }

        fun stop(context: Context) {
            sendAction(context, ACTION_STOP)
        }

        private fun sendAction(context: Context, action: String) {
            val intent = Intent(context, OverlayService::class.java).apply {
                this.action = action
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        @Volatile
        var isRunning = false
            private set
    }

    private lateinit var prefs: Prefs
    private lateinit var router: AudioRouter
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private var overlayView: View? = null
    private var handleButton: ImageButton? = null
    private var expandedPanel: View? = null
    private var btnPlus: ImageButton? = null
    private var btnMinus: ImageButton? = null
    private var streamIcon: ImageView? = null
    private var volumeText: TextView? = null
    private var volumeBar: ProgressBar? = null

    private var repeatDirection = 0
    private var pendingRepeat: Runnable? = null
    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (repeatDirection != 0) {
                adjustVolume(repeatDirection)
                handler.postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
    }

    private val hideIndicatorRunnable = Runnable { updateIndicatorVisibility(false) }

    // Drag state (FR-19)
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragOriginX = 0
    private var dragOriginY = 0
    private var isDragging = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        // IMPORTANT: assign `router` before registering the listener —
        // AudioRouter.start() may invoke onStreamChanged() synchronously.
        router = AudioRouter(this)
        router.setListener(this)
        router.start()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startAsForeground()
        registerComponentCallbacks(this)
        buildOverlay()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_APPLY -> rebuildOverlay()
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    //region Overlay

    private fun rebuildOverlay() {
        val params = overlayView?.layoutParams as? WindowManager.LayoutParams
        removeOverlay()
        buildOverlay()
        // Keep position across rebuilds.
        if (params != null && overlayView != null) {
            val lp = overlayView!!.layoutParams as WindowManager.LayoutParams
            lp.x = params.x
            lp.y = params.y
            overlayView!!.layoutParams = lp
        }
    }

    private fun removeOverlay() {
        overlayView?.let {
            runCatching { windowManager.removeViewImmediate(it) }
        }
        overlayView = null
        handler.removeCallbacks(repeatRunnable)
        repeatDirection = 0
    }

    private fun buildOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_volume, null)
        overlayView = view

        handleButton = view.findViewById(R.id.btn_handle)
        expandedPanel = view.findViewById(R.id.panel_expanded)
        btnPlus = view.findViewById(R.id.btn_plus)
        btnMinus = view.findViewById(R.id.btn_minus)
        streamIcon = view.findViewById(R.id.icon_stream)
        volumeText = view.findViewById(R.id.text_volume)
        volumeBar = view.findViewById(R.id.bar_volume)

        view.findViewById<View>(R.id.btn_collapse).setOnClickListener {
            prefs.collapsed = true
            applyCollapsedState()
        }

        setupVolumeButton(btnMinus!!, -1)
        setupVolumeButton(btnPlus!!, 1)
        setupHandleDrag(view.findViewById(R.id.btn_handle))

        applyCustomization(view)
        applyCollapsedState()
        updateIndicatorVisibility(false)
        updateStreamIcon(router.resolveStream())

        windowManager.addView(view, buildLayoutParams(view))
    }

    private fun setupVolumeButton(button: ImageButton, direction: Int) {
        button.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    adjustVolume(direction) // FR-2: immediate step
                    // FR-3: start repeating only if the button stays pressed.
                    pendingRepeat = Runnable {
                        repeatDirection = direction
                        handler.postDelayed(repeatRunnable, REPEAT_INTERVAL_MS)
                    }
                    v.postDelayed(pendingRepeat!!, LONG_PRESS_DELAY_MS)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    pendingRepeat?.let { v.removeCallbacks(it) }
                    pendingRepeat = null
                    handler.removeCallbacks(repeatRunnable)
                    repeatDirection = 0
                    true
                }
                else -> false
            }
        }
    }

    private fun setupHandleDrag(handle: View) {
        val threshold = (DRAG_THRESHOLD_DP * resources.displayMetrics.density).toInt()
        handle.setOnTouchListener { _, event ->
            val lp = overlayView?.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX
                    dragStartY = event.rawY
                    dragOriginX = lp.x
                    dragOriginY = lp.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - dragStartX
                    val dy = event.rawY - dragStartY
                    if (!isDragging && (abs(dx) > threshold || abs(dy) > threshold)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        lp.x = clampX(dragOriginX + dx.roundToInt())
                        lp.y = clampY(dragOriginY + dy.roundToInt())
                        overlayView?.layoutParams = lp
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        prefs.posX = lp.x // FR-19: persist position
                        prefs.posY = lp.y
                    } else {
                        // Tap toggles expanded/collapsed (FR-11).
                        prefs.collapsed = !prefs.collapsed
                        applyCollapsedState()
                    }
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun applyCustomization(view: View) {
        // FR-21: opacity
        view.alpha = prefs.opacity.coerceIn(30, 100) / 100f
        // FR-20: button size
        val sizePx = buttonSizePx()
        btnPlus?.layoutParams = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
        btnMinus?.layoutParams = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
    }

    private fun buttonSizePx(): Int {
        val baseDp = when (prefs.sizePreset) {
            Prefs.SIZE_SMALL -> 48
            Prefs.SIZE_LARGE -> 88
            else -> 64
        }
        return (baseDp * resources.displayMetrics.density).roundToInt()
    }

    private fun applyCollapsedState() {
        val collapsed = prefs.collapsed
        handleButton?.visibility = if (collapsed) View.VISIBLE else View.GONE
        expandedPanel?.visibility = if (collapsed) View.GONE else View.VISIBLE
    }

    private fun buildLayoutParams(view: View): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START

        val metrics = resources.displayMetrics
        if (prefs.posX != Prefs.POS_UNSET && prefs.posY != Prefs.POS_UNSET) {
            lp.x = prefs.posX.coerceIn(0, max(0, metrics.widthPixels - view.width))
            lp.y = prefs.posY.coerceIn(0, max(0, metrics.heightPixels - view.height))
        } else {
            // FR-22: default zone placement
            when (prefs.zone) {
                Prefs.ZONE_LEFT -> {
                    lp.x = 0
                    lp.y = metrics.heightPixels / 3
                }
                Prefs.ZONE_BOTTOM -> {
                    lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    lp.x = 0
                    lp.y = metrics.heightPixels / 8
                }
                else -> {
                    lp.gravity = Gravity.TOP or Gravity.END
                    lp.x = 0
                    lp.y = metrics.heightPixels / 3
                }
            }
        }
        return lp
    }

    private fun clampX(x: Int): Int {
        val view = overlayView ?: return x
        val maxX = max(0, resources.displayMetrics.widthPixels - view.width)
        return x.coerceIn(0, maxX)
    }

    private fun clampY(y: Int): Int {
        val view = overlayView ?: return y
        val maxY = max(0, resources.displayMetrics.heightPixels - view.height)
        return y.coerceIn(0, maxY)
    }

    //endregion

    //region Volume

    private fun adjustVolume(direction: Int) {
        val stream = router.resolveStream() // FR-4..FR-7
        val maxValue = audioManager.getStreamMaxVolume(stream)
        val step = max(1, (maxValue * prefs.stepPercent / 100f).roundToInt())
        val current = audioManager.getStreamVolume(stream)
        val target = (current + direction * step).coerceIn(0, maxValue)
        audioManager.setStreamVolume(stream, target, 0)
        updateIndicatorVisibility(true)
        handler.removeCallbacks(hideIndicatorRunnable)
        handler.postDelayed(hideIndicatorRunnable, INDICATOR_HIDE_MS)
    }

    private fun updateIndicatorVisibility(visible: Boolean) {
        if (!::router.isInitialized) return
        val stream = router.resolveStream()
        val maxValue = max(1, audioManager.getStreamMaxVolume(stream))
        val value = audioManager.getStreamVolume(stream)
        streamIcon?.setImageResource(
            if (stream == AudioManager.STREAM_VOICE_CALL) R.drawable.ic_call else R.drawable.ic_music_note
        )
        volumeBar?.let {
            it.max = maxValue
            it.progress = value
            it.visibility = if (visible) View.VISIBLE else View.GONE
        }
        volumeText?.let {
            it.text = getString(R.string.volume_percent, value * 100 / maxValue)
            it.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    private fun updateStreamIcon(stream: Int) {
        streamIcon?.setImageResource(
            if (stream == AudioManager.STREAM_VOICE_CALL) R.drawable.ic_call else R.drawable.ic_music_note
        )
    }

    //endregion

    //region AudioRouter.Listener

    override fun onStreamChanged(streamType: Int) {
        // FR-7: switch target stream automatically on context change.
        updateStreamIcon(streamType)
        updateIndicatorVisibility(
            volumeBar?.visibility == View.VISIBLE
        )
    }

    //endregion

    //region Lifecycle

    /** FR-15/FR-16: react to system theme (dark/light) changes. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        val nightMask = Configuration.UI_MODE_NIGHT_MASK
        if (newConfig.uiMode and nightMask != resources.configuration.uiMode and nightMask) {
            rebuildOverlay()
        }
    }

    override fun onTrimMemory(level: Int) = Unit
    override fun onLowMemory() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterComponentCallbacks(this)
        router.stop()
        removeOverlay()
        isRunning = false
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID)
        else
            @Suppress("DEPRECATION")
            Notification.Builder(this)

        return builder
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(R.drawable.ic_volume_up)
            .setOngoing(true)
            .build()
    }

    //endregion
}
