package com.volumebutton

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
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
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.app.ServiceCompat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Persistent overlay with volume +/- buttons and a percent label between them.
 *
 * FR-1..FR-3: buttons with long-press repeat.
 * FR-4..FR-7: stream routing via [AudioRouter].
 * FR-19: the percent label acts as a drag handle; position is persisted.
 * FR-20/FR-21: size and opacity customization.
 */
class OverlayService : Service(), AudioRouter.Listener, ComponentCallbacks2 {

    companion object {
        const val ACTION_APPLY = "com.volumebutton.action.APPLY"
        const val ACTION_STOP = "com.volumebutton.action.STOP"
        const val CHANNEL_ID = "volume_overlay"
        private const val NOTIFICATION_ID = 1
        private const val REPEAT_INTERVAL_MS = 100L // FR-3
        private const val LONG_PRESS_DELAY_MS = 400L
        private const val DRAG_THRESHOLD_DP = 8
        private const val VOLUME_SYNC_INTERVAL_MS = 500L

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            sendIntent(context, Intent(context, OverlayService::class.java))
        }

        fun apply(context: Context) {
            // Never start the service from a settings change — only rebuild
            // an already-running overlay.
            if (!isRunning) return
            sendIntent(
                context,
                Intent(context, OverlayService::class.java).apply {
                    action = ACTION_APPLY
                }
            )
        }

        fun stop(context: Context) {
            sendIntent(
                context,
                Intent(context, OverlayService::class.java).apply {
                    action = ACTION_STOP
                }
            )
        }

        private fun sendIntent(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        @Volatile
        private var instance: OverlayService? = null

        /** True while the service is alive. */
        val isRunning: Boolean
            get() = instance != null

        /** True while the overlay window is actually attached to WindowManager.
         *  The settings start/stop label mirrors this, not just the service
         *  liveness — MIUI may remove the window while the service lives. */
        @Volatile
        var isOverlayVisible = false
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
    private var btnPlus: ImageButton? = null
    private var btnMinus: ImageButton? = null
    private var volumeText: TextView? = null

    private var repeatDirection = 0
    private var pendingRepeat: Runnable? = null
    private var repeatStarted = false
    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (repeatDirection != 0) {
                adjustVolume(repeatDirection)
                handler.postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
    }

    // Drag state (FR-19)
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragOriginX = 0
    private var dragOriginY = 0
    private var isDragging = false
    private var dragThresholdPx = 0

    /**
     * Live sync with system-side volume changes (hardware keys, system slider,
     * other apps). Android has no public volume-change callback API, so we
     * re-read the stream volume on a light 500ms timer and refresh the label
     * only when the value actually changed. Cost: one binder call per tick.
     */
    private val volumeSyncRunnable = object : Runnable {
        override fun run() {
            val stream = router.resolveStream()
            val maxValue = audioManager.getStreamMaxVolume(stream)
            val current = audioManager.getStreamVolume(stream)
            if (stream != trackedStream || current != trackedIndex) {
                syncIfNeeded(stream, maxValue, current)
                updateVolumeText()
            }
            handler.postDelayed(this, VOLUME_SYNC_INTERVAL_MS)
        }
    }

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
        instance = this
        buildOverlay()
        handler.postDelayed(volumeSyncRunnable, VOLUME_SYNC_INTERVAL_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every startForegroundService() call requires startForeground() within
        // 5 seconds — even when the service is already running (onCreate is
        // not re-invoked). Re-asserting is idempotent.
        startAsForeground()
        when (intent?.action) {
            ACTION_APPLY -> rebuildOverlay()
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                // Self-heal: MIUI/HyperOS may kill or freeze the process while
                // the device is locked, leaving no overlay window. Rebuild it
                // whenever the service is (re)started without a window.
                val v = overlayView
                if (v == null || !v.isAttachedToWindow) buildOverlay()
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
        val view = overlayView
        if (params != null && view != null) {
            val lp = view.layoutParams as WindowManager.LayoutParams
            lp.x = params.x
            lp.y = params.y
            runCatching { windowManager.updateViewLayout(view, lp) }
        }
    }

    private fun removeOverlay() {
        isOverlayVisible = false
        valueAnimators.forEach { it.cancel() }
        valueAnimators.clear()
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
        // Guarantee a single overlay window: MIUI/HyperOS may leave a stale
        // window behind when the process is frozen/killed and restarted,
        // and removeViewImmediate() can silently fail in that state.
        removeOverlay()
        dragThresholdPx = (DRAG_THRESHOLD_DP * resources.displayMetrics.density).toInt()
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_volume, null)
        overlayView = view

        btnPlus = view.findViewById(R.id.btn_plus)
        btnMinus = view.findViewById(R.id.btn_minus)
        volumeText = view.findViewById(R.id.text_volume)

        setupVolumeButton(btnMinus!!, -1)
        setupVolumeButton(btnPlus!!, 1)
        setupLabelDrag(volumeText!!)

        applyCustomization(view)
        updateVolumeText()

        windowManager.addView(view, buildLayoutParams(view))
        isOverlayVisible = true
    }

    /**
     * Tap = one volume step (on release); long press = repeat; drag = move overlay.
     * This keeps buttons repositionable (FR-19) without accidental volume steps.
     */
    private fun setupVolumeButton(button: ImageButton, direction: Int) {
        button.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    beginDrag(event)
                    repeatStarted = false
                    v.isPressed = true
                    pendingRepeat = Runnable {
                        repeatStarted = true
                        repeatDirection = direction
                        handler.postDelayed(repeatRunnable, REPEAT_INTERVAL_MS)
                    }
                    v.postDelayed(pendingRepeat!!, LONG_PRESS_DELAY_MS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (updateDrag(event)) {
                        // Dragging started — cancel tap/long-press behaviour.
                        v.isPressed = false
                        pendingRepeat?.let { v.removeCallbacks(it) }
                        pendingRepeat = null
                        handler.removeCallbacks(repeatRunnable)
                        repeatDirection = 0
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    pendingRepeat?.let { v.removeCallbacks(it) }
                    pendingRepeat = null
                    val wasRepeat = repeatStarted
                    val wasDrag = isDragging
                    handler.removeCallbacks(repeatRunnable)
                    repeatDirection = 0
                    endDrag()
                    if (!wasDrag && !wasRepeat && event.action == MotionEvent.ACTION_UP) {
                        adjustVolume(direction) // tap = one step
                    }
                    true
                }
                else -> false
            }
        }
    }

    /** FR-19: the percent label is also a drag handle. */
    private fun setupLabelDrag(label: TextView) {
        label.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    beginDrag(event)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    updateDrag(event)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    endDrag()
                    true
                }
                else -> false
            }
        }
    }

    private fun beginDrag(event: MotionEvent) {
        dragStartX = event.rawX
        dragStartY = event.rawY
        val lp = overlayView?.layoutParams as? WindowManager.LayoutParams ?: return
        dragOriginX = lp.x
        dragOriginY = lp.y
        isDragging = false
    }

    /** Returns true once the drag threshold is exceeded; updates position while dragging. */
    private fun updateDrag(event: MotionEvent): Boolean {
        val view = overlayView ?: return false
        val lp = view.layoutParams as? WindowManager.LayoutParams ?: return false
        if (!isDragging && draggedBeyondThreshold(event)) {
            isDragging = true
        }
        if (isDragging) {
            lp.x = clampX(dragOriginX + (event.rawX - dragStartX).roundToInt())
            lp.y = clampY(dragOriginY + (event.rawY - dragStartY).roundToInt())
            // Overlay windows require updateViewLayout — assigning layoutParams alone
            // does not move a WindowManager-managed view.
            runCatching { windowManager.updateViewLayout(view, lp) }
        }
        return isDragging
    }

    private fun endDrag() {
        if (isDragging) {
            val lp = overlayView?.layoutParams as? WindowManager.LayoutParams
            if (lp != null) {
                prefs.posX = lp.x // FR-19: persist position
                prefs.posY = lp.y
            }
        }
        isDragging = false
    }

    private fun draggedBeyondThreshold(event: MotionEvent): Boolean {
        val dx = abs(event.rawX - dragStartX)
        val dy = abs(event.rawY - dragStartY)
        return dx > dragThresholdPx || dy > dragThresholdPx
    }

    private fun applyCustomization(view: View) {
        // FR-21: opacity
        view.alpha = prefs.opacity.coerceIn(20, 100) / 100f
        // Button layout orientation + size (FR-20); text scales with buttons
        val root = view as android.widget.LinearLayout
        val sizePx = buttonSizePx()
        val vertical = prefs.orientation == Prefs.ORIENTATION_VERTICAL
        root.orientation =
            if (vertical) android.widget.LinearLayout.VERTICAL
            else android.widget.LinearLayout.HORIZONTAL

        val plus = btnPlus ?: return
        val minus = btnMinus ?: return
        val text = volumeText ?: return

        // Light icons in both themes, same color as the text
        val tint = android.content.res.ColorStateList.valueOf(
            androidx.core.content.ContextCompat.getColor(this, R.color.on_overlay)
        )
        plus.imageTintList = tint
        minus.imageTintList = tint
        text.setTextColor(tint.defaultColor)

        // Icons scale with the button size: FIT_CENTER + proportional padding
        val iconPad = (sizePx * 0.18f).roundToInt()
        for (b in listOf(plus, minus)) {
            b.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            b.setPadding(iconPad, iconPad, iconPad, iconPad)
        }

        // Text size scales with the button preset (reduced)
        val textSizeSp = when (prefs.sizePreset) {
            Prefs.SIZE_SMALL -> 11f
            Prefs.SIZE_LARGE -> 18f
            else -> 14f
        }
        text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        // Show/hide the value text per settings
        text.visibility = if (prefs.showText) View.VISIBLE else View.GONE
        val showText = prefs.showText

        // Spacing: a couple of dp when the value text is shown,
        // doubled+ gap when it is hidden (buttons must not stick together).
        val density = resources.displayMetrics.density
        val gapTextPx = (2 * density).roundToInt()
        val gapHiddenPx = (16 * density).roundToInt()

        // HyperOS-style icon background: rounded square (squircle-like) or
        // circle, per settings. Separate drawable instances per button —
        // sharing one RippleDrawable makes the ripple show on both buttons.
        plus.background = makeButtonBackground(sizePx)
        minus.background = makeButtonBackground(sizePx)

        val plusLp = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
        val minusLp = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
        val textLp = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER }

        if (vertical) {
            plusLp.gravity = Gravity.CENTER_HORIZONTAL
            minusLp.gravity = Gravity.CENTER_HORIZONTAL
            if (showText) {
                textLp.topMargin = gapTextPx
                textLp.bottomMargin = gapTextPx
            } else {
                minusLp.topMargin = gapHiddenPx
            }
        } else {
            if (showText) {
                textLp.marginStart = gapTextPx
                textLp.marginEnd = gapTextPx
            } else {
                plusLp.marginStart = gapHiddenPx
            }
        }

        root.removeAllViews()
        plus.layoutParams = plusLp
        minus.layoutParams = minusLp
        text.layoutParams = textLp
        if (vertical) {
            // Vertical: [+] on top, value in the middle, [-] at the bottom
            root.addView(plus)
            root.addView(text)
            root.addView(minus)
        } else {
            // Horizontal: [-] value [+]
            root.addView(minus)
            root.addView(text)
            root.addView(plus)
        }
    }

    private fun buttonSizePx(): Int {
        val baseDp = when (prefs.sizePreset) {
            Prefs.SIZE_SMALL -> 40
            Prefs.SIZE_LARGE -> 64
            else -> 52
        }
        return (baseDp * resources.displayMetrics.density).roundToInt()
    }

    /**
     * Button background per shape setting: circle or HyperOS-like rounded
     * square. Each call creates a fresh RippleDrawable — buttons must not
     * share one instance (otherwise the ripple animates on both).
     */
    private fun makeButtonBackground(sizePx: Int): android.graphics.drawable.Drawable {
        val shape = android.graphics.drawable.GradientDrawable().apply {
            setColor(
                androidx.core.content.ContextCompat.getColor(
                    this@OverlayService, R.color.overlay_button
                )
            )
            cornerRadius = if (prefs.buttonShape == Prefs.SHAPE_ROUND)
                sizePx / 2f // circle
            else
                sizePx * 0.25f // rounded square
        }
        return android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(
                    this@OverlayService, R.color.overlay_ripple
                )
            ),
            shape,
            null
        )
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
        // Always absolute top-left coordinates — drag math relies on it.
        lp.gravity = Gravity.TOP or Gravity.START

        val metrics = resources.displayMetrics
        if (prefs.posX != Prefs.POS_UNSET && prefs.posY != Prefs.POS_UNSET) {
            lp.x = prefs.posX.coerceIn(0, max(0, metrics.widthPixels))
            lp.y = prefs.posY.coerceIn(0, max(0, metrics.heightPixels))
        } else {
            // Default placement: center of the screen. Measure the inflated
            // view to center it exactly.
            view.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            lp.x = max(0, (metrics.widthPixels - view.measuredWidth) / 2)
            lp.y = max(0, (metrics.heightPixels - view.measuredHeight) / 2)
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

    /**
     * Virtual volume tracking in percent space (0..100).
     *
     * Stream volume is an integer index (0..max); with max=15 a "5%" step is
     * physically 0.75 index units, so naive index math overshoots ("5% -> 6%",
     * "1% -> 2%"). We track the exact percent value and map it to the nearest
     * index only when applying. Resyncs from the real stream on external
     * changes (hardware keys, system UI).
     */
    private var trackedStream = -1
    private var trackedIndex = -1
    private var trackedPercent = 0f

    /** FR-34: sideways slide animation state for the value text. */
    private var lastShownValue = -1
    private val valueAnimators = mutableListOf<ObjectAnimator>()

    /**
     * Snap a raw percent to the nearest multiple of the configured step.
     * Applied ONLY to changes made through the app's buttons — external
     * changes (hardware keys, system slider) are displayed as-is.
     */
    private fun quantize(percent: Float): Float {
        val step = Prefs.DEFAULT_STEP_PERCENT
        val snapped = (percent / step).roundToInt() * step
        return snapped.toFloat().coerceIn(0f, 100f)
    }

    private fun syncIfNeeded(stream: Int, max: Int, currentIndex: Int) {
        if (stream != trackedStream || currentIndex != trackedIndex) {
            trackedStream = stream
            trackedIndex = currentIndex
            // No quantization here: show the real system value unchanged.
            trackedPercent = if (max > 0) currentIndex * 100f / max else 0f
        }
    }

    private fun adjustVolume(direction: Int) {
        val stream = router.resolveStream() // FR-4..FR-7
        val maxValue = audioManager.getStreamMaxVolume(stream)
        val current = audioManager.getStreamVolume(stream)
        syncIfNeeded(stream, maxValue, current)

        val newPercent = quantize(trackedPercent + direction * Prefs.DEFAULT_STEP_PERCENT)
        val targetIndex = (newPercent / 100f * maxValue).roundToInt().coerceIn(0, maxValue)
        if (targetIndex != trackedIndex) {
            audioManager.setStreamVolume(stream, targetIndex, 0)
            trackedIndex = targetIndex
        }
        trackedPercent = newPercent
        updateVolumeText()
    }

    private fun updateVolumeText() {
        val text = volumeText ?: return
        val stream = router.resolveStream()
        val maxValue = audioManager.getStreamMaxVolume(stream)
        val current = audioManager.getStreamVolume(stream)
        syncIfNeeded(stream, maxValue, current)
        val shown = (trackedPercent / Prefs.DEFAULT_STEP_PERCENT).roundToInt()
        if (shown != lastShownValue) {
            if (lastShownValue >= 0) animateValueChange(shown > lastShownValue)
            lastShownValue = shown
        }
        text.text = getString(R.string.volume_percent, shown)
    }

    /**
     * FR-34: ~2s sideways slide of the value text while it changes.
     * The value slides out toward the direction of the change (increase ->
     * right, decrease -> left) and returns; the volume buttons stay in place.
     */
    private fun animateValueChange(increase: Boolean) {
        val text = volumeText ?: return
        val dir = if (increase) 1f else -1f
        val shiftPx = 24f * resources.displayMetrics.density
        valueAnimators.forEach { it.cancel() }
        valueAnimators.clear()
        val out = ObjectAnimator.ofFloat(text, View.TRANSLATION_X, dir * shiftPx)
        out.duration = 400
        out.interpolator = DecelerateInterpolator()
        out.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                val back = ObjectAnimator.ofFloat(text, View.TRANSLATION_X, 0f)
                back.duration = 1600
                back.interpolator = AccelerateDecelerateInterpolator()
                back.start()
                valueAnimators.add(back)
            }
        })
        out.start()
        valueAnimators.add(out)
    }

    //endregion

    //region AudioRouter.Listener

    override fun onStreamChanged(streamType: Int) {
        // FR-7: switch target stream automatically on context change.
        updateVolumeText()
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
        instance = null
        isOverlayVisible = false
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
