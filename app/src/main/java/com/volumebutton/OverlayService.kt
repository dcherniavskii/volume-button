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
        private const val INDICATOR_HIDE_DELAY_MS = 2000L // hide ~2 s after the last app-initiated change
        private const val INDICATOR_MARGIN_DP = 16
        private const val INDICATOR_SWIPE_STEP_DP = 16 // one volume step per ~16 dp of swipe over the digits
        private const val ANIM_IN_MS = 220L
        private const val ANIM_OUT_MS = 200L
        private const val ANIM_SCALE_IN = 0.8f
        private const val ANIM_SCALE_OUT = 0.92f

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

    /** Transient large volume digits next to the overlay; shown on
     *  app-initiated volume changes only. */
    private var indicatorView: TextView? = null

    /**
     * System volume step, learned at runtime from AudioManager (the same API
     * hardware keys use) — no hardcoded values. Net-zero probe: raise then
     * lower, so the volume ends where it started.
     */
    private var learnedStep = 0
    private var learnedStepStream = -1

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
            val current = audioManager.getStreamVolume(stream)
            if (stream != trackedStream || current != trackedIndex) {
                syncIfNeeded(stream, current)
                updateVolumeText()
            }
            handler.postDelayed(this, VOLUME_SYNC_INTERVAL_MS)
        }
    }

    /** Hides the large indicator a few seconds after the last app-initiated change. */
    private val hideIndicatorRunnable = Runnable { hideLargeIndicator() }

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
                dismissOverlayWithAnimation()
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
        buildOverlay(animate = false)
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
        overlayView?.let {
            runCatching { windowManager.removeViewImmediate(it) }
        }
        overlayView = null
        removeLargeIndicatorNow()
        handler.removeCallbacks(repeatRunnable)
        repeatDirection = 0
    }

    /** Master-switch off: iOS-style fade-out + slight scale-down, then
     *  remove the window and stop the service. */
    private fun dismissOverlayWithAnimation() {
        val view = overlayView
        if (view == null || !view.isAttachedToWindow) {
            stopSelf()
            return
        }
        isOverlayVisible = false
        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .scaleX(ANIM_SCALE_OUT)
            .scaleY(ANIM_SCALE_OUT)
            .setDuration(ANIM_OUT_MS)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction {
                removeOverlay()
                stopSelf()
            }
            .start()
    }

    private fun buildOverlay(animate: Boolean = true) {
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

        if (animate) {
            // iOS-style appearance: hidden state before addView — no
            // first-frame flash. The default pivot is the view center.
            view.alpha = 0f
            view.scaleX = ANIM_SCALE_IN
            view.scaleY = ANIM_SCALE_IN
        }
        windowManager.addView(view, buildLayoutParams(view))
        isOverlayVisible = true
        if (animate) {
            // Fade in to the configured overlay opacity (applyCustomization
            // sets the same value on the view).
            view.animate()
                .alpha(prefs.opacity.coerceIn(20, 100) / 100f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(ANIM_IN_MS)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.2f))
                .start()
        }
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
            moveIndicatorWithOverlay()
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
        // Button layout orientation + size (FR-20); text scales with buttons.
        // Root stays horizontal: [big readout][panel]; panel orientation per
        // settings.
        val root = view as android.widget.LinearLayout
        val panel = view.findViewById<android.widget.LinearLayout>(R.id.panel_buttons)
        val sizePx = buttonSizePx()
        val vertical = prefs.orientation == Prefs.ORIENTATION_VERTICAL
        panel.orientation =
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

        panel.removeAllViews()
        plus.layoutParams = plusLp
        minus.layoutParams = minusLp
        text.layoutParams = textLp
        if (vertical) {
            // Vertical: [+] on top, value in the middle, [-] at the bottom
            panel.addView(plus)
            panel.addView(text)
            panel.addView(minus)
        } else {
            // Horizontal: [-] value [+]
            panel.addView(minus)
            panel.addView(text)
            panel.addView(plus)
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
     * Tracked stream/index state for sync with external changes, plus the
     * displayed volume index (shown as a percent of the stream maximum).
     * The step magnitude comes from the device (probeStep learns it via the
     * same AudioManager call hardware keys use) — no hardcoded values.
     * [shownIndex] keeps working on firmware where the volume readback is
     * decoupled from the real state (MIUI): there it is advanced internally
     * by one system step per press instead of following the stale readback.
     */
    private var trackedStream = -1
    private var trackedIndex = -1
    private var shownIndex = -1

    private fun systemStep(stream: Int): Int {
        if (learnedStepStream != stream) probeStep(stream)
        return if (learnedStep > 0) learnedStep else 1
    }

    private fun syncIfNeeded(stream: Int, currentIndex: Int) {
        // The system readback changed (external volume change) or the target
        // stream switched (MUSIC <-> VOICE_CALL around a call): the displayed
        // value must follow the new stream's system index. On firmware with
        // decoupled readback the readback never changes, so this never fires
        // and the internal [shownIndex] (advanced per press) stays
        // authoritative.
        if (stream != trackedStream || currentIndex != trackedIndex) {
            trackedStream = stream
            trackedIndex = currentIndex
            shownIndex = currentIndex
        }
    }

    /**
     * Net-zero probe of the system volume step: adjust up, read the delta,
     * adjust back (down at the upper boundary). Volume ends unchanged.
     */
    private fun probeStep(stream: Int) {
        val before = audioManager.getStreamVolume(stream)
        audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
        var delta = audioManager.getStreamVolume(stream) - before
        if (delta == 0) {
            audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
            delta = before - audioManager.getStreamVolume(stream)
        } else {
            audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
        }
        learnedStep = if (delta > 0) delta else 1
        learnedStepStream = stream
    }

    private fun adjustVolume(direction: Int) {
        val stream = router.resolveStream() // FR-4..FR-7
        val max = audioManager.getStreamMaxVolume(stream)
        val current = audioManager.getStreamVolume(stream)
        syncIfNeeded(stream, current)

        // Snap to the system step grid. When the volume sits exactly on a
        // grid point, step with the same AudioManager.adjustStreamVolume()
        // call the hardware keys use (identical to the system buttons). When
        // it sits between grid points — e.g. a value set by the system
        // slider (19 with step 10) — move to the nearest grid point in the
        // press direction, so the result is always a multiple of the step
        // (19 + -> 30, not 29).
        val step = systemStep(stream)
        val gridPos = (current.toDouble() / step).roundToInt()
        if (gridPos * step == current) {
            audioManager.adjustStreamVolume(
                stream,
                if (direction > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                0
            )
        } else {
            val target = ((gridPos + direction) * step).coerceIn(0, max)
            audioManager.setStreamVolume(stream, target, 0)
        }

        // Update the displayed index. When the readback reflects the change
        // (normal firmware) use it directly; when it does not move (readback
        // decoupled from the real state, or a min/max boundary) advance the
        // internal estimate by one system step so the value still moves.
        val readback = audioManager.getStreamVolume(stream)
        trackedIndex = readback
        val base = if (shownIndex < 0) current else shownIndex
        shownIndex = if (readback != current) {
            readback
        } else {
            (base + direction * step).coerceIn(0, max)
        }
        updateVolumeText()
        showLargeIndicator()
    }

    /** Current displayed volume as a percent of the stream maximum — one
     *  scale for every device and every stream (music, call):
     *  round(index / max * 100). Shared by the label and the large indicator. */
    private fun currentPercent(): Int {
        val stream = router.resolveStream()
        val max = audioManager.getStreamMaxVolume(stream)
        val current = audioManager.getStreamVolume(stream)
        syncIfNeeded(stream, current)
        if (shownIndex < 0) shownIndex = current
        return if (max > 0) ((shownIndex.toDouble() * 100) / max).roundToInt() else 0
    }

    private fun updateVolumeText() {
        val text = volumeText ?: return
        text.text = getString(R.string.volume_percent, currentPercent())
    }

    //endregion

    //region Large indicator

    /**
     * Transient large volume digits next to the overlay, shown on
     * app-initiated volume changes (tap / long press) and hidden a few
     * seconds after the last one. A separate window keeps the digits from
     * shifting the buttons; opacity matches the buttons (overlay opacity).
     * While shown the window is touchable — swiping over the digits adjusts
     * the volume (see [setupIndicatorSwipe]).
     */
    private fun showLargeIndicator() {
        if (!prefs.showLargeIndicator) return
        val overlay = overlayView ?: return
        val view = indicatorView ?: (LayoutInflater.from(this)
            .inflate(R.layout.overlay_indicator, null) as TextView).also {
                indicatorView = it
                setupIndicatorSwipe(it) // set once — the view is cached and reused
            }
        // Digit size follows the button size preset (S/M/L), like the value font.
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, indicatorTextSizeSp())
        view.text = getString(R.string.volume_percent, currentPercent())
        val params = buildIndicatorParams(view, overlay)
        // Scale around the window center so the digits never shift position.
        view.pivotX = params.width / 2f
        view.pivotY = params.height / 2f
        runCatching {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
                // A volume change during the hide animation smoothly restores
                // the digits; on a fully visible view this is a no-op.
                view.animate().cancel()
                view.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(ANIM_IN_MS)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .start()
            } else {
                // Set the hidden state before addView — no first-frame flash.
                view.alpha = 0f
                view.scaleX = ANIM_SCALE_IN
                view.scaleY = ANIM_SCALE_IN
                windowManager.addView(view, params)
                view.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(ANIM_IN_MS)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.2f))
                    .start()
            }
        }
        handler.removeCallbacks(hideIndicatorRunnable)
        handler.postDelayed(hideIndicatorRunnable, INDICATOR_HIDE_DELAY_MS)
    }

    /** Timer path: iOS-style fade-out + slight scale-down, then removal. */
    private fun hideLargeIndicator() {
        handler.removeCallbacks(hideIndicatorRunnable)
        val view = indicatorView ?: return
        if (!view.isAttachedToWindow) return
        view.animate().cancel()
        view.animate()
            .alpha(0f)
            .scaleX(ANIM_SCALE_OUT)
            .scaleY(ANIM_SCALE_OUT)
            .setDuration(ANIM_OUT_MS)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction {
                if (view.isAttachedToWindow) {
                    runCatching { windowManager.removeViewImmediate(view) }
                }
            }
            .start()
    }

    /** Rebuild/destroy path: remove immediately, no animation. */
    private fun removeLargeIndicatorNow() {
        handler.removeCallbacks(hideIndicatorRunnable)
        val view = indicatorView ?: return
        view.animate().cancel()
        if (view.isAttachedToWindow) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
    }

    /** Large indicator digit size follows the button size preset (S/M/L),
     *  mirroring the value font scaling. */
    private fun indicatorTextSizeSp(): Float = when (prefs.sizePreset) {
        Prefs.SIZE_SMALL -> 36f
        Prefs.SIZE_LARGE -> 60f
        else -> 48f
    }

    /**
     * Digits beside the buttons: vertical layout — left screen half puts
     * them to the right, right half puts them to the left; horizontal layout
     * — top half puts them below, bottom half puts them above. The side is
     * recomputed on every show, so dragging to the other half flips it.
     * The window has a fixed size (width of the widest readout, "100%",
     * text centered inside), so the digits never move while the volume
     * changes; positions are clamped to the screen bounds.
     */
    private fun buildIndicatorParams(view: TextView, overlay: View): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

        // Fixed footprint: a variable text width would shift a wrap-content
        // window and make the digits jump left/right on every step.
        view.gravity = Gravity.CENTER
        view.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val shadowPad = 8 // px buffer so the halo shadow is not clipped at window edges
        val fixedW = max(
            1,
            view.paint.measureText(getString(R.string.volume_percent, 100)).roundToInt()
        ) + 2 * shadowPad
        val fixedH = max(1, view.measuredHeight) + 2 * shadowPad

        val lp = WindowManager.LayoutParams(
            fixedW,
            fixedH,
            type,
            // Touchable while shown: swiping over the digits adjusts the
            // volume (see setupIndicatorSwipe); touches outside the window
            // still pass through to the app below.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        // Same opacity as the buttons: the overlay opacity setting applies.
        lp.alpha = prefs.opacity.coerceIn(20, 100) / 100f

        applyIndicatorPosition(lp, overlay)
        return lp
    }

    /**
     * Placement of the indicator window (fixed size lp.width × lp.height)
     * relative to the overlay: vertical layout — left screen half puts the
     * digits to the right, right half to the left; horizontal layout — top
     * half puts them below, bottom half above. Clamped to screen bounds.
     * Shared by show and drag-follow so both use identical math.
     */
    private fun applyIndicatorPosition(lp: WindowManager.LayoutParams, overlay: View) {
        val metrics = resources.displayMetrics
        val overlayLp = overlay.layoutParams as? WindowManager.LayoutParams
        val ox = overlayLp?.x ?: 0
        val oy = overlayLp?.y ?: 0
        val ow = max(1, overlay.width)
        val oh = max(1, overlay.height)
        val margin = (INDICATOR_MARGIN_DP * metrics.density).roundToInt()
        val iw = lp.width
        val ih = lp.height

        var x: Int
        var y: Int
        if (prefs.orientation == Prefs.ORIENTATION_VERTICAL) {
            val leftHalf = ox + ow / 2 < metrics.widthPixels / 2
            x = if (leftHalf) ox + ow + margin else ox - iw - margin
            y = oy + oh / 2 - ih / 2
        } else {
            val topHalf = oy + oh / 2 < metrics.heightPixels / 2
            y = if (topHalf) oy + oh + margin else oy - ih - margin
            x = ox + ow / 2 - iw / 2
        }
        lp.x = x.coerceIn(0, max(0, metrics.widthPixels - iw))
        lp.y = y.coerceIn(0, max(0, metrics.heightPixels - ih))
    }

    /** Keeps the large digits beside the overlay while it is dragged. */
    private fun moveIndicatorWithOverlay() {
        val overlay = overlayView ?: return
        val indicator = indicatorView ?: return
        if (!indicator.isAttachedToWindow) return
        val lp = indicator.layoutParams as? WindowManager.LayoutParams ?: return
        applyIndicatorPosition(lp, overlay)
        runCatching { windowManager.updateViewLayout(indicator, lp) }
    }

    //region Indicator swipe

    /**
     * Swipe over the large digits adjusts the volume: the volume follows the
     * finger along the layout axis (vertical layout — up/down, horizontal —
     * left/right), one system step per [INDICATOR_SWIPE_STEP_DP] of movement.
     * Swiping toward the «+» button (up in vertical, right in horizontal)
     * raises the volume. Each step goes through [adjustVolume] — the same
     * semantics as a button tap — which also restarts the hide timer.
     */
    private var swipeActive = false
    private var swipeVertical = true
    private var swipeStart = 0f
    private var swipeStepPx = 1

    private fun setupIndicatorSwipe(view: TextView) {
        swipeStepPx = max(1, (INDICATOR_SWIPE_STEP_DP * resources.displayMetrics.density).roundToInt())
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    swipeActive = true
                    swipeVertical = prefs.orientation == Prefs.ORIENTATION_VERTICAL
                    swipeStart = if (swipeVertical) event.rawY else event.rawX
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (swipeActive) {
                        consumeSwipeDistance(if (swipeVertical) event.rawY else event.rawX)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    swipeActive = false
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Distance-consumption accumulation: each full step distance crossed
     * fires one volume step and advances the virtual start, so the remainder
     * carries over and reversing direction re-fires only after the distance
     * is consumed back — no double-fire from jitter around the threshold.
     */
    private fun consumeSwipeDistance(pos: Float) {
        var delta = pos - swipeStart
        while (abs(delta) >= swipeStepPx) {
            val sign = if (delta > 0) 1 else -1
            // Toward «+» raises: up (negative dy) in vertical layout,
            // right (positive dx) in horizontal layout.
            val direction = if (swipeVertical) -sign else sign
            adjustVolume(direction)
            swipeStart += sign * swipeStepPx
            delta -= sign * swipeStepPx
        }
    }

    //endregion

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
