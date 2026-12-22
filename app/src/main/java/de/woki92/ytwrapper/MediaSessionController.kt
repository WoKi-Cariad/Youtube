package de.woki92.ytwrapper

import android.content.Context
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat

/**
 * Exposes playback to the system (F5): steering wheel keys, media center, notifications.
 * Commands go straight to the page via [PageBridge]. The bridge is looked up per command because
 * the WebView (and with it the bridge) is rebuilt after a renderer crash.
 */
class MediaSessionController(context: Context, private val bridge: () -> PageBridge) {

    private val session = MediaSessionCompat(context, "YtWrapper").apply {
        setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() = bridge().play()
            override fun onPause() = bridge().pause()
            override fun onStop() = bridge().pause()
            override fun onSkipToNext() = bridge().next()
            override fun onSkipToPrevious() = bridge().previous()
            override fun onSeekTo(pos: Long) = bridge().seekTo(pos)
            override fun onFastForward() = bridge().seekBy(SEEK_STEP_MS)
            override fun onRewind() = bridge().seekBy(-SEEK_STEP_MS)
        })
        isActive = true
    }

    private var lastMetadataKey: String? = null

    fun update(state: PlaybackSnapshot) {
        var actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP or
            PlaybackStateCompat.ACTION_SEEK_TO or PlaybackStateCompat.ACTION_FAST_FORWARD or
            PlaybackStateCompat.ACTION_REWIND or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
        if (state.hasNext) actions = actions or PlaybackStateCompat.ACTION_SKIP_TO_NEXT

        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(
                    if (state.playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    state.positionMs,
                    if (state.playing) state.rate else 0f,
                    SystemClock.elapsedRealtime(),
                )
                .build()
        )

        val key = "${state.title}|${state.artist}|${state.durationMs}|${state.artworkUrl}"
        if (key != lastMetadataKey) {
            lastMetadataKey = key
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, state.title)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, state.title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, state.artist)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, state.artist)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON_URI, state.artworkUrl)
                    .putString(MediaMetadataCompat.METADATA_KEY_ART_URI, state.artworkUrl)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
                    .build()
            )
        }
    }

    fun release() {
        session.isActive = false
        session.release()
    }

    private companion object {
        const val SEEK_STEP_MS = 10_000L
    }
}
