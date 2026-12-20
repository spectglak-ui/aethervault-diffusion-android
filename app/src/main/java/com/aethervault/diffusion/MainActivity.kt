package com.aethervault.diffusion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var logoWebView: WebView
    private lateinit var setupPanel: ScrollView
    private lateinit var urlInput: EditText
    private lateinit var videoContainer: FrameLayout
    private lateinit var discoveredContainer: LinearLayout

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var clearHistoryOnLoad = false

    private val prefs by lazy { getSharedPreferences("aethervault", Context.MODE_PRIVATE) }
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private data class DiscoveredServer(
        val serviceName: String,
        val hostAddress: String,
        val port: Int,
    ) {
        val url: String get() = "http://$hostAddress:$port/"
    }

    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val discoveredServers = ConcurrentHashMap<String, DiscoveredServer>()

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
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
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
        discoveredContainer = findViewById(R.id.discoveredContainer)
        nsdManager = getSystemService(Context.NSD_SERVICE) as? NsdManager

        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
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

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                val host = request.url?.host.orEmpty()
                val msg = when {
                    host.endsWith(".local", ignoreCase = true) &&
                        error.errorCode == ERROR_HOST_LOOKUP ->
                        "Nom « $host » introuvable sur ce Wi-Fi (utilisez l'IP de secours ou désactivez le DNS privé Android)."
                    error.errorCode == ERROR_TIMEOUT || error.errorCode == ERROR_CONNECT ->
                        "PC injoignable sur $host (vérifiez le pare-feu Windows / réseau Privé et la même box Wi-Fi)."
                    else ->
                        "Connexion impossible (${error.description})."
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                showSetup()
            }

            // Certificats auto-signés : acceptés uniquement pour les adresses du réseau local.
            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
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

    private fun resolveLocalHostIfNeeded(rawUrl: String): String {
        val uri = Uri.parse(rawUrl)
        val host = uri.host ?: return rawUrl
        if (!host.endsWith(".local", ignoreCase = true)) return rawUrl

        val label = host.substringBeforeLast(".local").lowercase()
        val match = discoveredServers.values.firstOrNull {
            it.serviceName.lowercase().startsWith(label) && (uri.port == -1 || uri.port == it.port)
        } ?: discoveredServers.values.firstOrNull { uri.port == -1 || uri.port == it.port }

        if (match != null) {
            return uri.buildUpon().encodedAuthority("${match.hostAddress}:${match.port}").build().toString()
        }

        val resolvedIp = runCatching {
            val latch = CountDownLatch(1)
            var found: String? = null
            ioExecutor.execute {
                found = runCatching {
                    InetAddress.getAllByName(host)
                        .firstOrNull { it is Inet4Address }
                        ?.hostAddress
                }.getOrNull()
                latch.countDown()
            }
            latch.await(1500, TimeUnit.MILLISECONDS)
            found
        }.getOrNull()

        return if (!resolvedIp.isNullOrBlank()) {
            val authority = if (uri.port > 0) "$resolvedIp:${uri.port}" else resolvedIp
            uri.buildUpon().encodedAuthority(authority).build().toString()
        } else {
            rawUrl
        }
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

        ioExecutor.execute {
            val targetUrl = resolveLocalHostIfNeeded(url)
            runOnUiThread {
                if (webView.visibility == View.VISIBLE) {
                    webView.loadUrl(targetUrl)
                }
            }
        }
    }

    private fun renderDiscoveredServers() {
        runOnUiThread {
            while (discoveredContainer.childCount > 1) {
                discoveredContainer.removeViewAt(1)
            }
            val list = discoveredServers.values.sortedBy { it.serviceName }
            if (list.isEmpty()) {
                discoveredContainer.visibility = View.GONE
                return@runOnUiThread
            }
            discoveredContainer.visibility = View.VISIBLE
            for (srv in list) {
                val btn = MaterialButton(
                    this,
                    null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle
                ).apply {
                    text = "${srv.serviceName} (${srv.hostAddress}:${srv.port})"
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 8 }
                    setOnClickListener { openUrl(srv.url) }
                }
                discoveredContainer.addView(btn)
            }
        }
    }

    private fun startDiscovery() {
        val mgr = nsdManager ?: return
        if (discoveryListener != null) return
        runCatching {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifi != null) {
                multicastLock = wifi.createMulticastLock("aethervault-mdns").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_aethervault._tcp")) return
                @Suppress("DEPRECATION")
                mgr.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val hostIp = serviceInfo.host?.hostAddress ?: return
                        if (serviceInfo.port <= 0) return
                        discoveredServers[serviceInfo.serviceName] = DiscoveredServer(
                            serviceName = serviceInfo.serviceName,
                            hostAddress = hostIp,
                            port = serviceInfo.port,
                        )
                        renderDiscoveredServers()
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                discoveredServers.remove(service.serviceName)
                renderDiscoveredServers()
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        discoveryListener = listener
        runCatching {
            mgr.discoverServices("_aethervault._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            discoveryListener = null
        }
    }

    private fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
            discoveryListener = null
        }
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun insetsController() = WindowInsetsControllerCompat(window, window.decorView)

    // Plein écran immersif : aucune barre, aucune bordure (un balayage depuis le bord les affiche brièvement).
    private fun showWeb() {
        stopDiscovery()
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
        startDiscovery()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && webView.visibility == View.VISIBLE) {
            insetsController().hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        stopDiscovery()
        logoWebView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::setupPanel.isInitialized && setupPanel.visibility == View.VISIBLE) {
            logoWebView.onResume()
            startDiscovery()
        }
    }

    override fun onDestroy() {
        stopDiscovery()
        ioExecutor.shutdownNow()
        logoWebView.stopLoading()
        logoWebView.destroy()
        webView.destroy()
        super.onDestroy()
    }
}
