package com.volumebutton

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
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
    private var callActive = false
    private var mediaPlaying = false

    @Suppress("DEPRECATION") // PhoneStateListener works fine on API 29+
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

    /** Separate flag so telephony state and playback config state are tracked independently. */
    private var playbackCallActive = false

    private val playbackListener = AudioManager.OnPlaybackConfigChangedCallback { configs ->
        val call = configs.any { cfg ->
            cfg.isActive && (
                cfg.audioAttributes.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                    cfg.audioAttributes.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                )
        }
        val media = configs.any { cfg ->
            cfg.isActive && cfg.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
        }
        val changed = call != playbackCallActive || media != mediaPlaying
        playbackCallActive = call
        mediaPlaying = media
        if (changed) notifyStream()
    }

    fun start() {
        // addOnPlaybackConfigChangedListener is available since API 29 (our minSdk).
        @Suppress("DEPRECATION")
        audioManager.addOnPlaybackConfigChangedListener(
            ContextCompat.getMainExecutor(context),
            playbackListener
        )
        if (hasPhonePermission() && telephonyManager != null) {
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
        }
        refreshFromCurrentState()
    }

    fun stop() {
        @Suppress("DEPRECATION")
        audioManager.removeOnPlaybackConfigChangedListener(playbackListener)
        if (hasPhonePermission()) {
            telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
        listener = null
    }

    fun setListener(listener: Listener?) {
        this.listener = listener
    }

    /** FR-4: currently resolved target stream. */
    fun resolveStream(): Int {
        val inCall = callActive || playbackCallActive
        return if (inCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
    }

    private fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    private fun refreshFromCurrentState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val configs = audioManager.audioPlaybackConfigurations
            playbackCallActive = configs.any {
                it.isActive && it.audioAttributes.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
            }
            mediaPlaying = configs.any {
                it.isActive && it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
            }
        }
        if (hasPhonePermission()) {
            val state = telephonyManager?.callState
            callActive = state == TelephonyManager.CALL_STATE_OFFHOOK ||
                state == TelephonyManager.CALL_STATE_RINGING
        }
        notifyStream()
    }

    private fun notifyStream() {
        listener?.onStreamChanged(resolveStream())
    }
}
