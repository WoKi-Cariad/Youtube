package de.woki92.ytwrapper

import android.content.res.AssetManager
import android.util.Log
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * The only connection between native code and the YouTube page.
 *
 * - Injects assets/inject/youtube.js (+ youtube.css) at document start, limited to [Config.YOUTUBE_ORIGIN].
 * - Receives playback events through a WebMessageListener (no addJavascriptInterface).
 * - Sends commands by calling window.__ytw.cmd(...).
 */
class PageBridge(
    private val webView: WebView,
    private val onState: (PlaybackSnapshot) -> Unit,
) {
    /** False on very old WebViews without document-start scripts; then [onPageStarted] injects instead. */
    var hasDocumentStartScript = false
        private set
    private lateinit var script: String

    fun install(assets: AssetManager) {
        script = buildScript(assets)
        val origins = setOf(Config.YOUTUBE_ORIGIN)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(webView, BRIDGE_NAME, origins) { _, message, sourceOrigin, isMainFrame, _ ->
                if (!isMainFrame || sourceOrigin.toString().trimEnd('/') != Config.YOUTUBE_ORIGIN) return@addWebMessageListener
                handleMessage(message.data ?: return@addWebMessageListener)
            }
        } else {
            Log.w(TAG, "WEB_MESSAGE_LISTENER not supported: MediaSession/audio focus will not see playback state")
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, script, origins)
            hasDocumentStartScript = true
        }
    }

    /** Fallback for WebViews without DOCUMENT_START_SCRIPT. */
    fun onPageStarted(url: String?) {
        if (!hasDocumentStartScript && url != null && url.startsWith(Config.YOUTUBE_ORIGIN)) {
            webView.evaluateJavascript(script, null)
        }
    }

    fun play() = cmd("play")
    fun pause() = cmd("pause")
    fun next() = cmd("next")
    fun previous() = cmd("previous")
    fun seekTo(positionMs: Long) = cmd("seekTo", positionMs.toString())
    fun seekBy(deltaMs: Long) = cmd("seekBy", deltaMs.toString())
    fun setVolume(volume: Float) = cmd("volume", volume.toString())
    fun requestReport() = cmd("report")

    private fun cmd(name: String, arg: String = "null") {
        webView.evaluateJavascript("window.__ytw&&window.__ytw.cmd('$name',$arg)", null)
    }

    private fun handleMessage(data: String) {
        try {
            val json = JSONObject(data)
            if (json.optString("type") == "state") onState(PlaybackSnapshot.fromJson(json))
        } catch (e: Exception) {
            Log.w(TAG, "Invalid bridge message", e)
        }
    }

    private fun buildScript(assets: AssetManager): String {
        val js = assets.open("inject/youtube.js").bufferedReader().use { it.readText() }
        val css = assets.open("inject/youtube.css").bufferedReader().use { it.readText() }
        return js
            .replace("__YTW_CSS__", JSONObject.quote(css))
            .replace("__YTW_MAX_QUALITY__", JSONObject.quote(Config.MAX_QUALITY))
    }

    private companion object {
        const val TAG = "PageBridge"
        const val BRIDGE_NAME = "ytwBridge"
    }
}
