package com.volumebutton

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * FR-4..FR-7: automatic audio stream routing.
 *
 * - Active call (off-hook or active voice-communication playback) -> STREAM_VOICE_CALL
 * - Media playback -> STREAM_MUSIC
 * - Neither -> STREAM_MUSIC (default)
 *
 * FR-6: call has priority over media when both are active.
 */
class AudioRouter(private val context: Context) {

    interface Listener {
        fun onStreamChanged(streamType: Int)
    }

    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val telephonyManager: TelephonyManager? =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var listener: Listener? = null

    /** Telephony-reported call state (FR-6 source 1). */
    private var callActive = false

    /** Playback-config-reported call state (FR-6 source 2). */
    private var playbackCallActive = false

    /** Audio mode IN_COMMUNICATION — stable VoIP/call indicator (source 3). */
    private var modeActive = false

    /** Hysteresis: keep call state for a grace period after last voice-comm
     *  playback (VoIP apps pause tracks during silence -> no flapping). */
    private var playbackHoldUntil = 0L

    private var mediaPlaying = false

    @Suppress("DEPRECATION") // PhoneStateListener is the only option pre-API 31 callback API
    private val phoneStateListener = object : PhoneStateListener() {
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            val active = state == TelephonyManager.CALL_STATE_OFFHOOK ||
                state == TelephonyManager.CALL_STATE_RINGING
            if (active != callActive) {
                callActive = active
                notifyStream()
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val call = configs.any { isVoiceCommunication(it) }
            val media = configs.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }
            val now = android.os.SystemClock.elapsedRealtime()
            if (call) playbackHoldUntil = now + PLAY_CALL_GRACE_MS
            val held = now < playbackHoldUntil || call
            val changed = call != playbackCallActive || held != playbackHeld || media != mediaPlaying
            playbackCallActive = call
            playbackHeld = held
            mediaPlaying = media
            if (changed) notifyStream()
        }
    }

    /** True while a voice-communication playback session is (or was recently) active. */
    private var playbackHeld = false

    private val modeListener = AudioManager.OnModeChangedListener { mode ->
        val active = mode == AudioManager.MODE_IN_COMMUNICATION
        if (active != modeActive) {
            modeActive = active
            notifyStream()
        }
    }

    fun start() {
        audioManager.registerAudioPlaybackCallback(
            playbackCallback,
            Handler(Looper.getMainLooper())
        )
        audioManager.addOnModeChangedListener(
            ContextCompat.getMainExecutor(context),
            modeListener
        )
        if (hasPhonePermission() && telephonyManager != null) {
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
        }
        refreshFromCurrentState()
    }

    fun stop() {
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        audioManager.removeOnModeChangedListener(modeListener)
        if (hasPhonePermission()) {
            telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
        listener = null
    }

    fun setListener(listener: Listener?) {
        this.listener = listener
    }

    /** FR-4: currently resolved target stream. FR-6: call wins over media.
     *
     *  The call grace is evaluated against the current time on every call,
     *  so it expires reliably even when no further playback-config callback
     *  arrives after the call (a VoIP app like Teams/WhatsApp goes idle and
     *  fires no events). Previously the stored [playbackHeld] flag cleared
     *  only on the next callback, which could pin the target to
     *  STREAM_VOICE_CALL for an unbounded time after a call — media volume
     *  then looked "dead" until some unrelated playback event happened to
     *  fire. Now the stream returns to STREAM_MUSIC as soon as the grace
     *  window passes with no active call / call mode. */
    fun resolveStream(): Int {
        val now = android.os.SystemClock.elapsedRealtime()
        val voiceCallActive = playbackCallActive || now < playbackHoldUntil
        val inCall = callActive || voiceCallActive || modeActive
        return if (inCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
    }

    private fun isVoiceCommunication(config: AudioPlaybackConfiguration): Boolean {
        val usage = config.audioAttributes.usage
        return usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
            usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
    }

    private fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    private fun refreshFromCurrentState() {
        val configs = audioManager.activePlaybackConfigurations ?: emptyList()
        playbackCallActive = configs.any { isVoiceCommunication(it) }
        playbackHeld = playbackCallActive
        playbackHoldUntil = if (playbackCallActive)
            android.os.SystemClock.elapsedRealtime() + PLAY_CALL_GRACE_MS else 0L
        modeActive = audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        mediaPlaying = configs.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }
        if (hasPhonePermission()) {
            val state = telephonyManager?.callState
            callActive = state == TelephonyManager.CALL_STATE_OFFHOOK ||
                state == TelephonyManager.CALL_STATE_RINGING
        }
        notifyStream()
    }

    private fun notifyStream() {
        val stream = resolveStream()
        android.util.Log.i(
            TAG,
            "stream changed -> ${if (stream == AudioManager.STREAM_VOICE_CALL) "VOICE_CALL" else "MUSIC"} " +
                "(callActive=$callActive, playbackHeld=$playbackHeld, modeActive=$modeActive, media=$mediaPlaying)"
        )
        listener?.onStreamChanged(stream)
    }

    companion object {
        private const val TAG = "VolumeButton"

        /** Grace period (ms) to keep call state after last voice-comm playback. */
        private const val PLAY_CALL_GRACE_MS = 1_000L
    }
}
