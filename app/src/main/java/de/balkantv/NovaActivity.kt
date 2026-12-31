package de.balkantv

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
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
 * Dedicated full-screen WebView activity for the official NOVA Bulgaria live web player.
 *
 * Loads https://nova.bg/live directly without scraping or extracting unofficial URLs,
 * supports HTML5 fullscreen video, third-party cookies, hardware acceleration,
 * Fire TV D-pad navigation, Back button handling, and an external browser fallback.
 */
class NovaActivity : ComponentActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var mainLayout: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorText: TextView
    private lateinit var backButton: Button
    private lateinit var reloadButton: Button
    private lateinit var openBrowserButton: Button

    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        buildLayout()
        configureWebView()
        setupBackNavigation()

        webView.loadUrl(NetworkUtils.NOVA_LIVE_URL)
    }

    private fun buildLayout() {
        val bgPrimary = Color.parseColor("#090D16")
        val bgSecondary = Color.parseColor("#111827")
        val cardColor = Color.parseColor("#20283A")
        val accentGreen = Color.parseColor("#62D6A5")
        val textPrimary = Color.WHITE
        val textSecondary = Color.parseColor("#AAB3C5")

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(bgPrimary)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top TV bar with branding and Fire TV remote buttons
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgSecondary)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val titleContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleView = TextView(this).apply {
            text = "NOVA · OFFIZIELLER LIVESTREAM"
            setTextColor(textPrimary)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitleView = TextView(this).apply {
            text = "Offizieller Webplayer (nova.bg/live) · Zurück-Taste für Startseite"
            setTextColor(textSecondary)
            textSize = 12f
        }
        titleContainer.addView(titleView)
        titleContainer.addView(subtitleView)
        topBar.addView(titleContainer)

        backButton = createTvButton("← Startseite", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { finish() }
        }
        reloadButton = createTvButton("Neu laden", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener {
                errorOverlay.visibility = View.GONE
                webView.visibility = View.VISIBLE
                webView.loadUrl(NetworkUtils.NOVA_LIVE_URL)
            }
        }
        openBrowserButton = createTvButton("Im Browser öffnen", cardColor, accentGreen, textPrimary).apply {
            setOnClickListener { openInExternalBrowser() }
        }

        topBar.addView(backButton)
        topBar.addView(reloadButton)
        topBar.addView(openBrowserButton)

        // Slim loading bar
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            )
        }

        // WebView + Error overlay container
        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        webView = WebView(this).apply {
            setBackgroundColor(bgPrimary)
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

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
            text = "Bitte prüfe deine Internetverbindung oder öffne nova.bg/live im Fire TV Browser (z. B. Amazon Silk)."
            setTextColor(textSecondary)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(24))
        }
        val retryBtn = createTvButton("Erneut versuchen", accentGreen, Color.WHITE, bgPrimary).apply {
            setOnClickListener {
                errorOverlay.visibility = View.GONE
                webView.visibility = View.VISIBLE
                webView.loadUrl(NetworkUtils.NOVA_LIVE_URL)
            }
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

        contentFrame.addView(webView)
        contentFrame.addView(errorOverlay)

        mainLayout.addView(topBar)
        mainLayout.addView(progressBar)
        mainLayout.addView(contentFrame)

        rootContainer.addView(mainLayout)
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
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = NetworkUtils.DEFAULT_USER_AGENT
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                if (customVideoView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customVideoView = view
                customViewCallback = callback
                mainLayout.visibility = View.GONE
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
            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    webView.visibility = View.GONE
                    errorOverlay.visibility = View.VISIBLE
                    errorText.text = "NOVA Live konnte nicht geladen werden (${error?.description ?: "Netzwerkfehler"})."
                }
            }
        }
    }

    private fun exitCustomFullscreenView(): Boolean {
        val view = customVideoView ?: return false
        rootContainer.removeView(view)
        customVideoView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        mainLayout.visibility = View.VISIBLE
        return true
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (exitCustomFullscreenView()) {
                    return
                }
                // Return directly to the main app Home screen as required for Fire TV UX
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
        exitCustomFullscreenView()
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
