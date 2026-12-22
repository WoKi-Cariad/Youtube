package de.woki92.ytwrapper

import org.json.JSONObject

/** Playback state as reported by the injected script. */
data class PlaybackSnapshot(
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val rate: Float,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
) {
    companion object {
        val IDLE = PlaybackSnapshot(false, 0, -1, 1f, "", "", "", false, false)

        fun fromJson(json: JSONObject) = PlaybackSnapshot(
            playing = json.optBoolean("playing"),
            positionMs = json.optLong("positionMs"),
            durationMs = json.optLong("durationMs", -1),
            rate = json.optDouble("rate", 1.0).toFloat(),
            title = json.optString("title"),
            artist = json.optString("artist"),
            artworkUrl = json.optString("artworkUrl"),
            hasNext = json.optBoolean("hasNext"),
            hasPrevious = json.optBoolean("hasPrevious"),
        )
    }
}
