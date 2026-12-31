package de.balkantv

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import de.balkantv.util.NetworkUtils

/**
 * Dedicated full-screen WebView activity for the official NOVA Bulgaria live player.
 *
 * - Opens https://nova.bg/live directly in full-screen TV presentation.
 * - Keeps top bar hidden by default (press UP or MENU to reveal) so pressing OK/DPAD_CENTER
 *   immediately taps the embedded player to start playback rather than hitting a UI button.
 * - Uses InputDevice.SOURCE_TOUCHSCREEN on synthetic center taps so Chromium WebView
 *   activates the cross-origin player poster / play button reliably, and auto-taps once
 *   after page load.
 */
class NovaActivity : ComponentActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var topBar: LinearLayout
    private lateinit var webView: WebView
    private lateinit var loadingOverlay: LinearLayout
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorText: TextView
    private lateinit var backButton: Button
    private lateinit var reloadButton: Button
    private lateinit var openBrowserButton: Button

    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var hasAutoTappedCurrentLoad: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideTopBarRunnable = Runnable {
        if (errorOverlay.visibility != View.VISIBLE) {
            topBar.visibility = View.GONE
            webView.requestFocus()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        buildLayout()
        configureWebView()
        setupBackNavigation()

        hasAutoTappedCurrentLoad = false
        webView.loadUrl(NetworkUtils.NOVA_LIVE_URL)
        webView.requestFocus()
    }

    private fun buildLayout() {
        val bgPrimary = Color.parseColor("#090D16")
        val bgSecondary = Color.parseColor("#E6111827")
        val cardColor = Color.parseColor("#20283A")
        val accentGreen = Color.parseColor("#62D6A5")
        val textPrimary = Color.WHITE
        val textSecondary = Color.parseColor("#AAB3C5")

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(webView)

        loadingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bgPrimary)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val spinner = ProgressBar(this).apply {
            isIndeterminate = true
        }
        val loadingTitle = TextView(this).apply {
            text = "NOVA · OFFIZIELLER LIVESTREAM"
            setTextColor(accentGreen)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(6))
        }
        val loadingSubtitle = TextView(this).apply {
            text = "Vollbild-Player wird geladen …"
            setTextColor(textSecondary)
            textSize = 14f
        }
        loadingOverlay.addView(spinner)
        loadingOverlay.addView(loadingTitle)
        loadingOverlay.addView(loadingSubtitle)
        rootContainer.addView(loadingOverlay)

        errorOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bgPrimary)
            setPadding(dp(48), dp(32), dp(48), dp(32))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        errorText = TextView(this).apply {
            text = "Der offizielle NOVA-Player konnte nicht geladen werden."
            setTextColor(textPrimary)
            textSize = 18f
            gravity = Gravity.CENTER
        }
        val errorHint = TextView(this).apply {
            text = "Bitte prüfe deine Verbindung oder öffne play.nova.bg/live/nova-play im Fire TV Browser (Amazon Silk). Hinweis: Einzelne Sendungen können rechtlich oder regional eingeschränkt sein."
            setTextColor(textSecondary)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(24))
        }
        val retryBtn = createTvButton("Erneut versuchen", accentGreen, Color.WHITE, bgPrimary).apply {
            setOnClickListener { reloadNova() }
        }
        val fallbackBtn = createTvButton("Im Browser öffnen", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { openInExternalBrowser() }
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        btnRow.addView(retryBtn)
        btnRow.addView(fallbackBtn)
        errorOverlay.addView(errorText)
        errorOverlay.addView(errorHint)
        errorOverlay.addView(btnRow)
        rootContainer.addView(errorOverlay)

        // Hidden by default so OK/DPAD_CENTER immediately activates the video player.
        // Press DPAD_UP or MENU to reveal this bar.
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgSecondary)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val titleContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(this).apply {
            text = "NOVA · OFFIZIELLER LIVESTREAM"
            setTextColor(textPrimary)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitleView = TextView(this).apply {
            text = "OK = Start/Play · >> / Rechts = Werbung überspringen · Hoch/Menü = Leiste · Zurück = Startseite"
            setTextColor(textSecondary)
            textSize = 12f
        }
        titleContainer.addView(titleView)
        titleContainer.addView(subtitleView)
        topBar.addView(titleContainer)

        val skipAdButton = createTvButton("Werbung überspringen", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener {
                topBar.visibility = View.GONE
                webView.requestFocus()
                mainHandler.postDelayed({ triggerSkipAdTap() }, 120L)
            }
        }
        backButton = createTvButton("← Startseite", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { finish() }
        }
        reloadButton = createTvButton("Neu laden", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { reloadNova() }
        }
        openBrowserButton = createTvButton("Im Browser öffnen", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { openInExternalBrowser() }
        }
        topBar.addView(skipAdButton)
        topBar.addView(backButton)
        topBar.addView(reloadButton)
        topBar.addView(openBrowserButton)

        rootContainer.addView(topBar)
        setContentView(rootContainer)
    }

    private fun createTvButton(
        label: String,
        normalBg: Int,
        focusBg: Int,
        textColor: Int
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(textColor)
            setBackgroundColor(normalBg)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(10)
            }
            setOnFocusChangeListener { v, hasFocus ->
                v.setBackgroundColor(if (hasFocus) focusBg else normalBg)
                setTextColor(if (hasFocus) Color.parseColor("#090D16") else textColor)
                v.scaleX = if (hasFocus) 1.05f else 1.0f
                v.scaleY = if (hasFocus) 1.05f else 1.0f
                if (hasFocus) {
                    scheduleHideTopBar(6_000L)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = DESKTOP_CHROME_UA
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                if (customVideoView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customVideoView = view
                customViewCallback = callback
                topBar.visibility = View.GONE
                loadingOverlay.visibility = View.GONE
                rootContainer.addView(
                    view,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }

            override fun onHideCustomView() {
                exitCustomFullscreenView()
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val allowed = request.resources.filter {
                    it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                }.toTypedArray()
                if (allowed.isNotEmpty()) {
                    request.grant(allowed)
                } else {
                    request.deny()
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectFullscreenPlayerPresentation(view)
                mainHandler.postDelayed({
                    loadingOverlay.visibility = View.GONE
                    webView.requestFocus()
                    // Re-apply after Next.js client hydration mounts the player
                    injectFullscreenPlayerPresentation(webView)
                    if (!hasAutoTappedCurrentLoad) {
                        hasAutoTappedCurrentLoad = true
                        simulateCenterTapOnWebView()
                    }
                }, 2_200L)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    loadingOverlay.visibility = View.GONE
                    errorOverlay.visibility = View.VISIBLE
                    topBar.visibility = View.VISIBLE
                    errorText.text = "NOVA Live konnte nicht geladen werden (${error?.description ?: "Netzwerkfehler"})."
                }
            }
        }
    }

    private fun injectFullscreenPlayerPresentation(view: WebView?) {
        val script = """
            (function() {
                try {
                    var consentSelectors = [
                        '#didomi-notice-agree-button',
                        '#onetrust-accept-btn-handler',
                        'button[mode="primary"]',
                        '.qc-cmp2-summary-buttons button:last-child'
                    ];
                    consentSelectors.forEach(function(sel) {
                        var btn = document.querySelector(sel);
                        if (btn) { try { btn.click(); } catch (e) {} }
                    });

                    var styleId = 'balkan-tv-fullscreen-style';
                    if (!document.getElementById(styleId)) {
                        var style = document.createElement('style');
                        style.id = styleId;
                        style.textContent = [
                            'html, body { margin: 0 !important; padding: 0 !important; background: #000 !important; overflow: hidden !important; width: 100vw !important; height: 100vh !important; }',
                            'header, footer, nav, #mobile-header, [data-testid="tabs-container-testId"], .main-content, .horizontal-list-container { display: none !important; visibility: hidden !important; pointer-events: none !important; }',
                            '[data-testid="linear-container-testId"], .live-player-container { position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; padding: 0 !important; margin: 0 !important; z-index: 9999 !important; background: #000 !important; }',
                            '.live-player-container .video-player-wrapper { width: 100% !important; height: 100% !important; max-width: 100% !important; max-height: 100% !important; }',
                            '.live-player-container video { width: 100% !important; height: 100% !important; object-fit: contain !important; }'
                        ].join('\n');
                        document.head.appendChild(style);
                    }

                    // Try clicking a mounted play button or calling video.play() once hydrated
                    var playBtn = document.querySelector('.live-player-container button[aria-label*="Play"], .live-player-container .vjs-big-play-button, .live-player-container [class*="play"]');
                    var video = document.querySelector('.live-player-container video, video');
                    if (video && video.paused) {
                        var p = video.play();
                        if (p && typeof p.catch === 'function') {
                            p.catch(function() {
                                if (playBtn) { try { playBtn.click(); } catch (e) {} }
                            });
                        }
                    } else if (!video && playBtn) {
                        try { playBtn.click(); } catch (e) {}
                    }
                } catch (e) {}
            })();
        """.trimIndent()
        view?.evaluateJavascript(script, null)
    }

    private fun reloadNova() {
        errorOverlay.visibility = View.GONE
        loadingOverlay.visibility = View.VISIBLE
        topBar.visibility = View.GONE
        hasAutoTappedCurrentLoad = false
        webView.loadUrl(NetworkUtils.NOVA_LIVE_URL)
        webView.requestFocus()
    }

    private fun showTopBarTemporarily() {
        topBar.visibility = View.VISIBLE
        backButton.requestFocus()
        scheduleHideTopBar(6_000L)
    }

    private fun scheduleHideTopBar(delayMs: Long) {
        mainHandler.removeCallbacks(hideTopBarRunnable)
        mainHandler.postDelayed(hideTopBarRunnable, delayMs)
    }

    private fun simulateCenterTapOnWebView() {
        tapWebViewAt(0.5f, 0.5f)
    }

    /**
     * Triggers a synthetic touchscreen tap on the bottom-left skip-ad button area
     * of the official NOVA player (safe with cross-origin IMA iframes and avoids
     * triggering ad-blocker detection).
     */
    private fun triggerSkipAdTap() {
        Toast.makeText(this, "Werbung überspringen …", Toast.LENGTH_SHORT).show()
        tapWebViewAt(0.11f, 0.87f)
        mainHandler.postDelayed({
            tapWebViewAt(0.09f, 0.90f)
        }, 120L)
    }

    private fun tapWebViewAt(xFraction: Float, yFraction: Float) {
        val x = webView.width * xFraction
        val y = webView.height * yFraction
        if (x <= 0f || y <= 0f) return
        webView.requestFocus()
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        val up = MotionEvent.obtain(downTime, downTime + 60, MotionEvent.ACTION_UP, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (topBar.visibility != View.VISIBLE && customVideoView == null) {
                    showTopBarTemporarily()
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (topBar.visibility == View.VISIBLE && errorOverlay.visibility != View.VISIBLE) {
                    topBar.visibility = View.GONE
                    webView.requestFocus()
                    return true
                }
            }

            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (topBar.visibility != View.VISIBLE && errorOverlay.visibility != View.VISIBLE) {
                    triggerSkipAdTap()
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (topBar.visibility != View.VISIBLE && errorOverlay.visibility != View.VISIBLE) {
                    simulateCenterTapOnWebView()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun exitCustomFullscreenView(): Boolean {
        val view = customVideoView ?: return false
        rootContainer.removeView(view)
        customVideoView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        return true
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (exitCustomFullscreenView()) {
                    return
                }
                if (topBar.visibility == View.VISIBLE && errorOverlay.visibility != View.VISIBLE) {
                    topBar.visibility = View.GONE
                    webView.requestFocus()
                    return
                }
                finish()
            }
        })
    }

    private fun openInExternalBrowser() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(NetworkUtils.NOVA_LIVE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "Kein externer Browser auf diesem Gerät gefunden (z. B. Amazon Silk installieren).",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(hideTopBarRunnable)
        exitCustomFullscreenView()
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}
