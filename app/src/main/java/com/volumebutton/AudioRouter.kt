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
            val changed = call != playbackCallActive || media != mediaPlaying
            playbackCallActive = call
            mediaPlaying = media
            if (changed) notifyStream()
        }
    }

    fun start() {
        audioManager.registerAudioPlaybackCallback(
            playbackCallback,
            Handler(Looper.getMainLooper())
        )
        if (hasPhonePermission() && telephonyManager != null) {
            telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
        }
        refreshFromCurrentState()
    }

    fun stop() {
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        if (hasPhonePermission()) {
            telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
        listener = null
    }

    fun setListener(listener: Listener?) {
        this.listener = listener
    }

    /** FR-4: currently resolved target stream. FR-6: call wins over media. */
    fun resolveStream(): Int {
        val inCall = callActive || playbackCallActive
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
                "(callActive=$callActive, playbackCallActive=$playbackCallActive, media=$mediaPlaying)"
        )
        listener?.onStreamChanged(stream)
    }

    companion object {
        private const val TAG = "VolumeButton"
    }
}
