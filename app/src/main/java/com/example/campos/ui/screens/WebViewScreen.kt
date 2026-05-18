package com.example.makeshell.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    url: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assetLoader = remember {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    // ── Camera / microphone permission ─────────────────────────────────────────
    val pendingWebRequest = remember { mutableStateOf<PermissionRequest?>(null) }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingWebRequest.value ?: return@rememberLauncherForActivityResult
        if (granted) req.grant(req.resources) else req.deny()
        pendingWebRequest.value = null
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingWebRequest.value ?: return@rememberLauncherForActivityResult
        if (granted) req.grant(req.resources) else req.deny()
        pendingWebRequest.value = null
    }

    val cameraAndMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingWebRequest.value ?: return@rememberLauncherForActivityResult
        if (results.values.all { it }) req.grant(req.resources) else req.deny()
        pendingWebRequest.value = null
    }

    // ── Geolocation ────────────────────────────────────────────────────────────
    val pendingGeoCallback = remember { mutableStateOf<GeolocationPermissions.Callback?>(null) }
    val pendingGeoOrigin  = remember { mutableStateOf<String?>(null) }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val cb     = pendingGeoCallback.value ?: return@rememberLauncherForActivityResult
        val origin = pendingGeoOrigin.value  ?: return@rememberLauncherForActivityResult
        val granted = results.values.any { it }
        cb.invoke(origin, granted, false)
        pendingGeoCallback.value = null
        pendingGeoOrigin.value   = null
    }

    // ── File import — <input type="file"> ──────────────────────────────────────
    val pendingFileCallback = remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val cb = pendingFileCallback.value
        pendingFileCallback.value = null
        cb?.onReceiveValue(if (uri != null) arrayOf(uri) else arrayOf())
    }

    // ── File export — window.AndroidBridge.saveFile() ─────────────────────────
    val pendingExportData = remember { mutableStateOf<Pair<String, String>?>(null) }

    val exportFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val data = pendingExportData.value
        pendingExportData.value = null
        if (uri != null && data != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(data.second.toByteArray(Charsets.UTF_8))
                }
                Log.d("MakeShell", "Exported ${data.first}")
            } catch (e: Exception) {
                Log.e("MakeShell", "Export write failed: ${e.message}", e)
            }
        }
    }

    BackHandler {
        if (webViewRef.value?.canGoBack() == true) {
            webViewRef.value?.goBack()
        } else {
            onExit()
        }
    }

    // ── System bars ────────────────────────────────────────────────────────────
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val ctrl = WindowCompat.getInsetsController(window, window.decorView)
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.show(WindowInsetsCompat.Type.statusBars())
            ctrl.hide(WindowInsetsCompat.Type.navigationBars())
            ctrl.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // ── Network reconnect ──────────────────────────────────────────────────────
    DisposableEffect(Unit) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val mainHandler = Handler(Looper.getMainLooper())

        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post {
                    Log.d("MakeShell", "Network available — notifying JS")
                    webViewRef.value?.evaluateJavascript(
                        "window.__nativeNetworkAvailable && window.__nativeNetworkAvailable()", null
                    )
                }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        try {
            cm.registerNetworkCallback(request, networkCallback)
        } catch (e: Exception) {
            Log.e("MakeShell", "Failed to register network callback: ${e.message}", e)
        }

        onDispose {
            try { cm.unregisterNetworkCallback(networkCallback) } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef.value = this
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true              // IndexedDB / WebSQL
                        allowFileAccess = false
                        allowContentAccess = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        mediaPlaybackRequiresUserGesture = false  // allow autoplay / audio
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                        setGeolocationEnabled(true)
                        cacheMode = WebSettings.LOAD_DEFAULT
                        setSafeBrowsingEnabled(false)       // avoid false-positive blocks on local assets
                        javaScriptCanOpenWindowsAutomatically = true  // window.open() for popups
                        setSupportMultipleWindows(false)    // keep everything in one window
                    }

                    // ── Service Workers ────────────────────────────────────────
                    // Required for PWA offline support and some React app caching patterns.
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) {
                        ServiceWorkerControllerCompat.getInstance().apply {
                            setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                                override fun shouldInterceptRequest(
                                    request: WebResourceRequest
                                ): WebResourceResponse? {
                                    return assetLoader.shouldInterceptRequest(request.url)
                                }
                            })
                        }
                    }

                    // JS bridge — exposed as window.AndroidBridge in JavaScript.
                    addJavascriptInterface(object : Any() {
                        @JavascriptInterface
                        fun saveFile(filename: String, content: String) {
                            Handler(Looper.getMainLooper()).post {
                                pendingExportData.value = Pair(filename, content)
                                exportFileLauncher.launch(filename)
                            }
                        }
                    }, "AndroidBridge")

                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                            Log.d("MakeShell_JS", "[${msg.messageLevel()}] ${msg.message()} " +
                                "(${msg.sourceId()}:${msg.lineNumber()})")
                            return true
                        }

                        // Camera / microphone permission forwarding for getUserMedia
                        override fun onPermissionRequest(request: PermissionRequest) {
                            val wantsVideo = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                            val wantsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)

                            val hasCamera = ContextCompat.checkSelfPermission(
                                ctx, android.Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED

                            val hasMic = ContextCompat.checkSelfPermission(
                                ctx, android.Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            pendingWebRequest.value = request

                            when {
                                wantsVideo && wantsAudio -> {
                                    if (hasCamera && hasMic) {
                                        request.grant(request.resources)
                                        pendingWebRequest.value = null
                                    } else {
                                        val perms = buildList {
                                            if (!hasCamera) add(android.Manifest.permission.CAMERA)
                                            if (!hasMic)    add(android.Manifest.permission.RECORD_AUDIO)
                                        }.toTypedArray()
                                        cameraAndMicLauncher.launch(perms)
                                    }
                                }
                                wantsVideo -> {
                                    if (hasCamera) { request.grant(request.resources); pendingWebRequest.value = null }
                                    else cameraPermLauncher.launch(android.Manifest.permission.CAMERA)
                                }
                                wantsAudio -> {
                                    if (hasMic) { request.grant(request.resources); pendingWebRequest.value = null }
                                    else micPermLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                }
                                else -> request.deny()
                            }
                        }

                        // Geolocation permission forwarding
                        override fun onGeolocationPermissionsShowPrompt(
                            origin: String,
                            callback: GeolocationPermissions.Callback
                        ) {
                            val hasFine = ContextCompat.checkSelfPermission(
                                ctx, android.Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasCoarse = ContextCompat.checkSelfPermission(
                                ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasFine || hasCoarse) {
                                callback.invoke(origin, true, false)
                            } else {
                                pendingGeoCallback.value = callback
                                pendingGeoOrigin.value   = origin
                                locationPermLauncher.launch(arrayOf(
                                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                                ))
                            }
                        }

                        // File picker for <input type="file"> — accepts any file type
                        override fun onShowFileChooser(
                            webView: WebView,
                            callback: ValueCallback<Array<Uri>>,
                            params: FileChooserParams
                        ): Boolean {
                            pendingFileCallback.value?.onReceiveValue(arrayOf())
                            pendingFileCallback.value = callback
                            importFileLauncher.launch(arrayOf("*/*"))
                            return true
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            return assetLoader.shouldInterceptRequest(request.url)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun shouldInterceptRequest(
                            view: WebView,
                            url: String
                        ): WebResourceResponse? {
                            return assetLoader.shouldInterceptRequest(Uri.parse(url))
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: android.webkit.WebResourceError
                        ) {
                            Log.e("MakeShell_WV", "Error: ${error.description} for ${request.url}")
                        }
                    }

                    loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { webView -> webViewRef.value = webView }
        )
    }
}
