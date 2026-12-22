package de.woki92.ytwrapper

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView

/**
 * Chromium pauses <video> elements as soon as the WebView's window is hidden (app in background).
 * While [keepPlaying] returns true the WebView keeps reporting itself visible, so audio continues
 * when the user switches to navigation (F5/E5). When nothing plays it behaves like a normal WebView.
 * Created in code only, never inflated from XML.
 */
@SuppressLint("ViewConstructor")
class BackgroundPlaybackWebView(
    context: Context,
    private val keepPlaying: () -> Boolean,
) : WebView(context) {

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(if (visibility != VISIBLE && keepPlaying()) VISIBLE else visibility)
    }
}
