package com.aethervault.diffusion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var logoWebView: WebView
    private lateinit var setupPanel: ScrollView
    private lateinit var urlInput: EditText
    private lateinit var videoContainer: FrameLayout

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var clearHistoryOnLoad = false

    private val prefs by lazy { getSharedPreferences("aethervault", Context.MODE_PRIVATE) }

    private val scanLauncher = registerForActivityResult(ScanContract()) { result ->
        result.contents?.let { openUrl(it) }
    }

    private val chromeClient = object : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) {
                callback.onCustomViewHidden()
                return
            }
            customView = view
            customViewCallback = callback
            videoContainer.addView(
                view,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            videoContainer.visibility = View.VISIBLE
        }

        override fun onHideCustomView() {
            val view = customView ?: return
            videoContainer.removeView(view)
            videoContainer.visibility = View.GONE
            customViewCallback?.onCustomViewHidden()
            customView = null
            customViewCallback = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        logoWebView = findViewById(R.id.logoAnimation)
        setupPanel = findViewById(R.id.setupPanel)
        urlInput = findViewById(R.id.urlInput)
        videoContainer = findViewById(R.id.videoContainer)

        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setupWebView()
        setupLogoAnimation()

        urlInput.setText(prefs.getString("url", ""))
        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                openUrl(urlInput.text.toString()); true
            } else false
        }
        findViewById<View>(R.id.openButton).setOnClickListener { openUrl(urlInput.text.toString()) }
        findViewById<View>(R.id.scanButton).setOnClickListener {
            scanLauncher.launch(
                ScanOptions()
                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setPrompt("Scannez le QR code de la diffusion")
                    .setBeepEnabled(false)
                    .setOrientationLocked(false)
            )
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> chromeClient.onHideCustomView()
                    webView.visibility != View.VISIBLE -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                    webView.canGoBack() -> webView.goBack()
                    else -> showSetup()
                }
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupLogoAnimation() {
        logoWebView.setBackgroundColor(Color.TRANSPARENT)
        logoWebView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        logoWebView.isVerticalScrollBarEnabled = false
        logoWebView.isHorizontalScrollBarEnabled = false
        logoWebView.overScrollMode = View.OVER_SCROLL_NEVER
        logoWebView.isFocusable = false
        logoWebView.isFocusableInTouchMode = false

        logoWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = false
            loadsImagesAutomatically = true
        }
        logoWebView.webViewClient = WebViewClient()
        logoWebView.loadUrl("file:///android_asset/aether-logo.html")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.setBackgroundColor(Color.BLACK)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (clearHistoryOnLoad && url != "about:blank") {
                    view.clearHistory()
                    clearHistoryOnLoad = false
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    Toast.makeText(this@MainActivity, "Impossible de joindre la diffusion.", Toast.LENGTH_LONG).show()
                    showSetup()
                }
            }

            // Certificats auto-signés : acceptés uniquement pour les adresses du réseau local.
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                if (isLocalHost(Uri.parse(error.url).host)) handler.proceed() else handler.cancel()
            }
        }
        webView.webChromeClient = chromeClient
    }

    private fun isLocalHost(host: String?): Boolean {
        if (host == null) return false
        return host == "localhost" || host.endsWith(".local") ||
            Regex("^(10\\.|127\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[01])\\.).*").matches(host)
    }

    private fun openUrl(raw: String) {
        var url = raw.trim()
        if (url.isEmpty()) return
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "http://$url"
        if (Uri.parse(url).host.isNullOrEmpty()) {
            Toast.makeText(this, "Adresse invalide.", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putString("url", url).apply()
        urlInput.setText(url)
        showWeb()
        clearHistoryOnLoad = true
        webView.loadUrl(url)
    }

    private fun insetsController() = WindowInsetsControllerCompat(window, window.decorView)

    // Plein écran immersif : aucune barre, aucune bordure (un balayage depuis le bord les affiche brièvement).
    private fun showWeb() {
        logoWebView.onPause()
        setupPanel.visibility = View.GONE
        webView.visibility = View.VISIBLE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        insetsController().apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun showSetup() {
        logoWebView.onResume()
        webView.loadUrl("about:blank")
        webView.visibility = View.GONE
        setupPanel.visibility = View.VISIBLE
        WindowCompat.setDecorFitsSystemWindows(window, true)
        insetsController().show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && webView.visibility == View.VISIBLE) {
            insetsController().hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        logoWebView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::setupPanel.isInitialized && setupPanel.visibility == View.VISIBLE) {
            logoWebView.onResume()
        }
    }

    override fun onDestroy() {
        logoWebView.stopLoading()
        logoWebView.destroy()
        webView.destroy()
        super.onDestroy()
    }
}
