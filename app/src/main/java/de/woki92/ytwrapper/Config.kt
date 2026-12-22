package de.woki92.ytwrapper

/** Central PoC settings. Everything that differs per vehicle platform should end up here. */
object Config {
    const val START_URL = "https://m.youtube.com/"

    /** Origin the injected script and the JS bridge are limited to. */
    const val YOUTUBE_ORIGIN = "https://m.youtube.com"

    /** Hosts the WebView may navigate to. Everything else is blocked (no external browser in the car). */
    val ALLOWED_HOST_SUFFIXES = listOf(
        "youtube.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "consent.google.com",
        "consent.youtube.com",
    )

    /** F3: YouTube quality cap (hd720, hd1080, large ...). Empty string = no cap. */
    const val MAX_QUALITY = "hd720"

    /** F9: restore the last YouTube page if the app was used within this window. */
    const val SESSION_RESTORE_MS = 12L * 60 * 60 * 1000

    /** Release audio focus when the user has paused for this long. */
    const val ABANDON_FOCUS_AFTER_PAUSE_MS = 30_000L

    /** Volume while another source (e.g. navigation prompt) ducks us. */
    const val DUCK_VOLUME = 0.2f

    /** WebView text zoom in percent; tune per display (the old app forced a device scale factor of 1.4). */
    const val TEXT_ZOOM = 100

    /**
     * Remove the "; wv" WebView token from the user agent so YouTube serves the regular mobile site
     * instead of WebView-specific variants and app banners.
     */
    const val STRIP_WEBVIEW_UA_TOKEN = true
}
