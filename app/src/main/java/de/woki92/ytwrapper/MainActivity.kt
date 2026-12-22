package de.woki92.ytwrapper

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.StrictMode
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.createBitmap
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import de.woki92.ytwrapper.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

/**
 * Single activity hosting one WebView with m.youtube.com.
 * Rule: nothing blocking on the main thread (StrictMode logs violations in debug builds).
 */
class MainActivity : AppCompatActivity(), AudioFocusController.Player {

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    private lateinit var bridge: PageBridge
    private lateinit var audioFocus: AudioFocusController
    private lateinit var mediaSession: MediaSessionController
    private lateinit var connectivity: ConnectivityController
    private lateinit var sessionStore: SessionStore
    private var driving: DrivingRestrictionController? = null

    private var playback = PlaybackSnapshot.IDLE
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var videoBlocked = false
    private var online = true
    private var mainFrameError = false

    override val isPlaying: Boolean get() = playback.playing

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) enableStrictMode()
        // Edge-to-edge is enforced from targetSdk 35; enable it on all versions and pad for the system bars.
        val barColor = getColor(R.color.background)
        enableEdgeToEdge(SystemBarStyle.dark(barColor), SystemBarStyle.dark(barColor))

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        sessionStore = SessionStore(applicationContext)
        audioFocus = AudioFocusController(this, this)
        createWebView()
        mediaSession = MediaSessionController(this) { bridge }

        connectivity = ConnectivityController(this, ::onOnlineChanged).also { it.start() }
        driving = DrivingRestrictionController.create(this, ::onVideoBlockedChanged)
        onBackPressedDispatcher.addCallback(this, backCallback)

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            lifecycleScope.launch { webView.loadUrl(sessionStore.lastUrl() ?: Config.START_URL) }
        }
    }

    // ---- WebView -------------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView() {
        webView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(getColor(R.color.background))
            // Keep the renderer at high priority even when hidden, so audio continues in the background.
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            with(settings) {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                textZoom = Config.TEXT_ZOOM
                allowFileAccess = false
                allowContentAccess = false
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                if (Config.STRIP_WEBVIEW_UA_TOKEN) userAgentString = userAgentString.replace("; wv)", ")")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // YouTube has its own dark theme (prefers-color-scheme); no forced darkening on top.
                settings.isAlgorithmicDarkeningAllowed = false
            }
            webViewClient = Client()
            webChromeClient = ChromeClient()
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        bridge = PageBridge(webView, ::onPlaybackState).also { it.install(assets) }
        binding.webContainer.addView(webView)
    }

    /** The renderer can be killed by the system (low memory) or crash. Rebuild instead of crashing the app. */
    private fun recreateWebView() {
        val url = webView.url
        exitFullscreen()
        binding.webContainer.removeView(webView)
        webView.destroy()
        onPlaybackState(PlaybackSnapshot.IDLE)
        createWebView()
        webView.loadUrl(url ?: Config.START_URL)
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            if (uri.scheme != "https" && uri.scheme != "http") return true // intent:, vnd.youtube: ("Open App") etc.
            return !isAllowedHost(uri)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            mainFrameError = false
            bridge.onPageStarted(url)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (!mainFrameError) hideMessage()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            mainFrameError = true
            if (online) {
                showMessage(getString(R.string.load_error_title), error.description?.toString().orEmpty(), withRetry = true)
            } else {
                showOffline()
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "Renderer gone (crash=${detail.didCrash()}), recreating WebView")
            if (view == webView) recreateWebView()
            return true
        }
    }

    private inner class ChromeClient : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            customView = view
            customViewCallback = callback
            binding.fullscreenContainer.addView(view)
            binding.fullscreenContainer.visibility = View.VISIBLE
            setSystemBarsHidden(true)
        }

        override fun onHideCustomView() = exitFullscreen()

        /** Avoid the grey default poster before the first video frame. */
        override fun getDefaultVideoPoster(): Bitmap = createBitmap(1, 1)

        /** No camera, microphone or other device access for the page. */
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()
    }

    private fun exitFullscreen() {
        val view = customView ?: return
        binding.fullscreenContainer.removeView(view)
        binding.fullscreenContainer.visibility = View.GONE
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        setSystemBarsHidden(false)
    }

    private fun setSystemBarsHidden(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (hidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun isAllowedHost(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return Config.ALLOWED_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
    }

    // F12: back leaves fullscreen first, then goes back in YouTube, then closes the app.
    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            when {
                customView != null -> exitFullscreen()
                webView.canGoBack() -> webView.goBack()
                else -> {
                    // Since Android 12 the root activity is only moved to the back, so re-enable for the next visit.
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        }
    }

    // ---- Playback, audio focus, media session ---------------------------------------------------

    private fun onPlaybackState(state: PlaybackSnapshot) {
        val wasPlaying = playback.playing
        playback = state
        if (state.playing && !wasPlaying) {
            if (!audioFocus.onPlaybackStarted()) bridge.pause()
        } else if (!state.playing && wasPlaying) {
            audioFocus.onPlaybackPausedByUser()
        }
        mediaSession.update(state)
        if (state.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun pauseForFocusLoss() = bridge.pause()
    override fun resumeAfterFocusGain() = bridge.play()
    override fun setDucked(ducked: Boolean) = bridge.setVolume(if (ducked) Config.DUCK_VOLUME else 1f)

    // ---- Driving restrictions, connectivity, overlays -----------------------------------------

    /** F6 (assumption Q3): while driving the video is covered, audio keeps playing. */
    private fun onVideoBlockedChanged(blocked: Boolean) {
        videoBlocked = blocked
        if (blocked) exitFullscreen()
        updateOverlay()
    }

    private fun onOnlineChanged(isOnline: Boolean) {
        val cameBack = isOnline && !online
        online = isOnline
        if (cameBack && mainFrameError) webView.reload()
        updateOverlay()
    }

    private fun updateOverlay() {
        when {
            videoBlocked -> showMessage(getString(R.string.driving_title), getString(R.string.driving_body), withRetry = false)
            !online -> showOffline()
            mainFrameError -> Unit // error message stays until reload succeeds
            else -> hideMessage()
        }
    }

    private fun showOffline() =
        showMessage(getString(R.string.offline_title), getString(R.string.offline_body), withRetry = true)

    private fun showMessage(title: String, body: String, withRetry: Boolean) {
        if (videoBlocked && title != getString(R.string.driving_title)) return
        binding.messageTitle.text = title
        binding.messageBody.text = body
        binding.messageAction.visibility = if (withRetry) View.VISIBLE else View.GONE
        binding.messageAction.setOnClickListener { webView.reload() }
        binding.messageOverlay.visibility = View.VISIBLE
    }

    private fun hideMessage() {
        if (videoBlocked || !online) return
        binding.messageOverlay.visibility = View.GONE
    }

    // ---- Lifecycle --------------------------------------------------------------------------

    override fun onStart() {
        super.onStart()
        webView.onResume()
    }

    override fun onStop() {
        super.onStop()
        // Keep running in the background while audio plays (car: user switches to navigation).
        if (!playback.playing) webView.onPause()
        CookieManager.getInstance().flush()
        val url = webView.url
        lifecycleScope.launch { sessionStore.save(url) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        connectivity.stop()
        driving?.release()
        audioFocus.abandon()
        mediaSession.release()
        binding.webContainer.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    private fun enableStrictMode() {
        // penaltyLog only: WebView itself does some disk I/O on the main thread during init.
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
