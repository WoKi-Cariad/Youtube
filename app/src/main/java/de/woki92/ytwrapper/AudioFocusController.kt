package de.woki92.ytwrapper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Event-driven audio focus handling (F4). No polling: Android tells us when focus comes back.
 *
 * LOSS                    -> pause, do not resume automatically
 * LOSS_TRANSIENT          -> pause, resume on GAIN if we were playing (navigation prompt, phone call)
 * LOSS_TRANSIENT_CAN_DUCK -> lower volume, restore on GAIN
 */
class AudioFocusController(context: Context, private val player: Player) {

    interface Player {
        val isPlaying: Boolean
        fun pauseForFocusLoss()
        fun resumeAfterFocusGain()
        fun setDucked(ducked: Boolean)
    }

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var hasFocus = false
    private var resumeOnGain = false
    private var ducked = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        .setAcceptsDelayedFocusGain(true)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(::onFocusChange, mainHandler)
        .build()

    private val abandonRunnable = Runnable { abandon() }

    /** True while playback is paused only because another source has transient focus. */
    val isWaitingForTransientGain: Boolean get() = resumeOnGain

    /** Call when playback starts. Returns false if we must not play now. */
    fun onPlaybackStarted(): Boolean {
        mainHandler.removeCallbacks(abandonRunnable)
        if (hasFocus) return true
        return when (audioManager.requestAudioFocus(request)) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> { hasFocus = true; true }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> { resumeOnGain = true; false }
            else -> false
        }
    }

    /** Call when the user paused. Focus is released after a grace period so other media can take over. */
    fun onPlaybackPausedByUser() {
        if (resumeOnGain) return
        mainHandler.removeCallbacks(abandonRunnable)
        mainHandler.postDelayed(abandonRunnable, Config.ABANDON_FOCUS_AFTER_PAUSE_MS)
    }

    fun abandon() {
        mainHandler.removeCallbacks(abandonRunnable)
        resumeOnGain = false
        if (ducked) { ducked = false; player.setDucked(false) }
        if (hasFocus) audioManager.abandonAudioFocusRequest(request)
        hasFocus = false
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (ducked) { ducked = false; player.setDucked(false) }
                if (resumeOnGain) { resumeOnGain = false; player.resumeAfterFocusGain() }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                resumeOnGain = false
                player.pauseForFocusLoss()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnGain = resumeOnGain || player.isPlaying
                player.pauseForFocusLoss()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                ducked = true
                player.setDucked(true)
            }
        }
    }
}
