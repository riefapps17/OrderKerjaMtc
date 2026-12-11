package com.example

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

class WebAppBridge(
    private val onPrintRequest: () -> Unit,
    private val onNotifyRequest: (String, String) -> Unit,
    private val onCloseRequest: () -> Unit = {}
) {
    @JavascriptInterface
    fun printPage() {
        onPrintRequest()
    }

    @JavascriptInterface
    fun showNotification(title: String, message: String) {
        onNotifyRequest(title, message)
    }

    @JavascriptInterface
    fun closePopup() {
        onCloseRequest()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderKerjaApp(
    onOpenFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Unit,
    onPrintWebView: (WebView?) -> Unit,
    onTriggerNotification: (String, String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeEndpoint by remember { mutableStateOf(MainActivity.PRIMARY_URL) }
    var currentUrl by remember { mutableStateOf(MainActivity.PRIMARY_URL) }
    var usingBackupUrl by remember { mutableStateOf(false) }
    var hasAutoFallenBack by remember { mutableStateOf(false) }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var popupPrintTriggered by remember { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var useSoftwareLayer by remember { mutableStateOf(isRunningOnEmulator()) }
    var blankCheckNonce by remember { mutableIntStateOf(0) }
    var blankCheckUrl by remember { mutableStateOf<String?>(null) }

    var isLoading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var showSplash by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("Order Kerja") }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }

    var isOffline by remember { mutableStateOf(!isNetworkAvailable(context)) }
    var showMenu by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    var isOrientationLocked by remember { mutableStateOf(false) }

    fun closePopup() {
        val currentPopup = popupWebView
        popupWebView = null
        popupPrintTriggered = false
        if (currentPopup != null) {
            (currentPopup.parent as? ViewGroup)?.removeView(currentPopup)
            try {
                currentPopup.destroy()
            } catch (_: Exception) {
            }
        }
    }

    // Dismiss splash smoothly once initial load completes or if an error overlay needs to show
    LaunchedEffect(isLoading, progress, loadErrorMessage) {
        if (loadErrorMessage != null) {
            showSplash = false
        } else if (showSplash && (!isLoading || progress >= 1f)) {
            delay(300L)
            showSplash = false
        }
    }

    fun switchToBackup(reason: String? = null) {
        if (!usingBackupUrl) {
            usingBackupUrl = true
            hasAutoFallenBack = true
            activeEndpoint = MainActivity.BACKUP_URL
            currentUrl = MainActivity.BACKUP_URL
            loadErrorMessage = null
            isLoading = true
            val wv = webViewInstance
            if (wv != null) {
                wv.loadUrl(MainActivity.BACKUP_URL)
            } else {
                webViewGeneration++
            }
            if (reason != null) {
                Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun switchToPrimary() {
        usingBackupUrl = false
        hasAutoFallenBack = false
        rendererCrashCount = 0
        activeEndpoint = MainActivity.PRIMARY_URL
        currentUrl = MainActivity.PRIMARY_URL
        loadErrorMessage = null
        isLoading = true
        val wv = webViewInstance
        if (wv != null) {
            wv.loadUrl(MainActivity.PRIMARY_URL)
        } else {
            webViewGeneration++
        }
    }

    // Monitor connectivity changes in real time and update WebView cacheMode
    DisposableEffect(context) {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOffline = false
                webViewInstance?.post {
                    webViewInstance?.settings?.cacheMode = WebSettings.LOAD_DEFAULT
                }
            }

            override fun onLost(network: Network) {
                val available = isNetworkAvailable(context)
                isOffline = !available
                if (!available) {
                    webViewInstance?.post {
                        webViewInstance?.settings?.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                    }
                }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
        }

        onDispose {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    // Sync WebView lifecycle with Activity lifecycle
    DisposableEffect(lifecycleOwner, webViewInstance) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> webViewInstance?.onResume()
                Lifecycle.Event.ON_PAUSE -> webViewInstance?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Safe coroutine-scoped blank page check (cancels automatically if WebView recreates or disposes)
    LaunchedEffect(blankCheckNonce, webViewGeneration) {
        val url = blankCheckUrl
        if (blankCheckNonce > 0 && !usingBackupUrl && !hasAutoFallenBack && url?.startsWith("http") == true) {
            delay(1800L)
            val wv = webViewInstance
            if (wv != null && wv.isAttachedToWindow && !usingBackupUrl && !hasAutoFallenBack) {
                wv.evaluateJavascript(
                    """
                    (function() {
                        if (!document.body) return 'EMPTY';
                        var text = (document.body.innerText || '').trim();
                        var media = document.querySelectorAll('iframe, canvas, img, svg, video, input, form').length;
                        return (text.length === 0 && media === 0) ? 'EMPTY' : 'OK';
                    })();
                    """.trimIndent()
                ) { result ->
                    if (result?.contains("EMPTY") == true && !usingBackupUrl && !hasAutoFallenBack) {
                        switchToBackup("Halaman utama kosong, beralih ke URL script asli")
                    }
                }
            }
        }
    }

    // Apply orientation lock or auto-rotation
    LaunchedEffect(isOrientationLocked) {
        val activity = context as? ComponentActivity
        activity?.requestedOrientation = if (isOrientationLocked) {
            ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Timeout fallback: if Primary URL takes > 12s to finish while online, fall back to GAS backup URL
    LaunchedEffect(isLoading, usingBackupUrl, isOffline, webViewGeneration) {
        if (isLoading && !usingBackupUrl && !hasAutoFallenBack && !isOffline && loadErrorMessage == null) {
            delay(12_000L)
            if (isLoading && !usingBackupUrl && !hasAutoFallenBack && loadErrorMessage == null) {
                switchToBackup("URL utama lambat merespons, beralih ke URL script asli")
            }
        }
    }

    // Handle hardware/gesture back button: never exit immediately; require 2x back press to show exit confirmation
    BackHandler(enabled = true) {
        when {
            popupWebView != null -> closePopup()
            showInfoDialog -> showInfoDialog = false
            showContactDialog -> showContactDialog = false
            showExitConfirmDialog -> showExitConfirmDialog = false
            webViewInstance?.canGoBack() == true -> webViewInstance?.goBack()
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime <= 2500L) {
                    lastBackPressTime = 0L
                    showExitConfirmDialog = true
                } else {
                    lastBackPressTime = now
                    Toast.makeText(
                        context,
                        "Tekan tombol kembali sekali lagi untuk keluar",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = pageTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    if (canGoBack) {
                        IconButton(
                            onClick = { webViewInstance?.goBack() },
                            modifier = Modifier.testTag("back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                },
                actions = {
                    if (canGoForward) {
                        IconButton(
                            onClick = { webViewInstance?.goForward() },
                            modifier = Modifier.testTag("forward_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.action_forward)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showMenu = !showMenu },
                        modifier = Modifier.testTag("menu_button")
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.action_menu)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_reload)) },
                            onClick = {
                                showMenu = false
                                loadErrorMessage = null
                                isLoading = true
                                webViewInstance?.reload()
                            },
                            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                            modifier = Modifier.testTag("menu_reload")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_switch_url)) },
                            onClick = {
                                showMenu = false
                                if (usingBackupUrl) {
                                    switchToPrimary()
                                    Toast.makeText(context, "Beralih ke URL Utama", Toast.LENGTH_SHORT).show()
                                } else {
                                    switchToBackup("Beralih ke URL Script Asli")
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                            modifier = Modifier.testTag("menu_switch_url")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isOrientationLocked) {
                                        stringResource(R.string.action_unlock_rotation)
                                    } else {
                                        stringResource(R.string.action_lock_rotation)
                                    }
                                )
                            },
                            onClick = {
                                showMenu = false
                                isOrientationLocked = !isOrientationLocked
                                Toast.makeText(
                                    context,
                                    if (isOrientationLocked) "Rotasi layar dikunci" else "Rotasi otomatis diaktifkan",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            leadingIcon = {
                                Icon(
                                    if (isOrientationLocked) Icons.Default.ScreenLockRotation else Icons.Default.ScreenRotation,
                                    contentDescription = null
                                )
                            },
                            modifier = Modifier.testTag("menu_toggle_rotation")
                        )
                        DropdownMenuItem(
                            text = { Text("Hapus Cache Web") },
                            onClick = {
                                showMenu = false
                                webViewInstance?.clearCache(true)
                                Toast.makeText(context, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
                            },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_about_app)) },
                            onClick = {
                                showMenu = false
                                showInfoDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                            modifier = Modifier.testTag("menu_about_app")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_contact_developer)) },
                            onClick = {
                                showMenu = false
                                showContactDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            modifier = Modifier.testTag("menu_contact_developer")
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_exit_app)) },
                            onClick = {
                                showMenu = false
                                (context as? ComponentActivity)?.finishAndRemoveTask()
                            },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
                            modifier = Modifier.testTag("menu_exit_app")
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            @SuppressLint("SetJavaScriptEnabled")
            key(webViewGeneration) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("webview_container"),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            isFocusable = true
                            isFocusableInTouchMode = true
                            overScrollMode = View.OVER_SCROLL_NEVER
                            setBackgroundColor(android.graphics.Color.WHITE)

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                            }
                            if (useSoftwareLayer) {
                                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                            }

                        // Enable first-party and third-party cookies (essential for GAS iframes)
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(true)
                            allowContentAccess = true
                            allowFileAccess = true
                            loadsImagesAutomatically = true
                            mediaPlaybackRequiresUserGesture = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            cacheMode = if (isOffline) {
                                WebSettings.LOAD_CACHE_ELSE_NETWORK
                            } else {
                                WebSettings.LOAD_DEFAULT
                            }
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            userAgentString = userAgentString.replace("; wv", "")
                        }

                        addJavascriptInterface(
                            WebAppBridge(
                                onPrintRequest = {
                                    post { onPrintWebView(this) }
                                },
                                onNotifyRequest = { title, msg ->
                                    post { onTriggerNotification(title, msg) }
                                }
                            ),
                            "AndroidBridge"
                        )

                        setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                            try {
                                val request = DownloadManager.Request(Uri.parse(url)).apply {
                                    setMimeType(mimetype)
                                    val cookies = CookieManager.getInstance().getCookie(url)
                                    if (!cookies.isNullOrEmpty()) {
                                        addRequestHeader("cookie", cookies)
                                    }
                                    addRequestHeader("User-Agent", userAgent)
                                    setDescription("Mengunduh dokumen...")
                                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                                    setTitle(fileName)
                                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                                }
                                val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                dm.enqueue(request)
                                Toast.makeText(ctx, "Mengunduh file...", Toast.LENGTH_SHORT).show()
                            } catch (_: Exception) {
                                try {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Exception) {
                                    Toast.makeText(ctx, "Tidak dapat mengunduh file", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val urlStr = uri.toString()
                                if (urlStr.startsWith("about:blank#blocked")) {
                                    if (!usingBackupUrl) {
                                        switchToBackup("Popup diblokir pada URL utama, beralih ke URL script asli")
                                    }
                                    return true
                                }
                                val scheme = uri.scheme?.lowercase() ?: return false
                                return if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                                    false
                                } else {
                                    try {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    } catch (_: Exception) {
                                    }
                                    true
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                loadErrorMessage = null
                                url?.let { currentUrl = it }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                view?.title?.let { if (it.isNotBlank()) pageTitle = it }
                                CookieManager.getInstance().flush()

                                // Wire window.print() in the GAS app to native Android PrintManager
                                view?.evaluateJavascript(
                                    """
                                    (function() {
                                        if (window.AndroidBridge && !window.__androidPrintHooked) {
                                            window.__androidPrintHooked = true;
                                            window.print = function() { window.AndroidBridge.printPage(); };
                                        }
                                    })();
                                    """.trimIndent(),
                                    null
                                )

                                // Trigger safe coroutine blank-page inspection
                                if (!usingBackupUrl && !hasAutoFallenBack && url?.startsWith("http") == true) {
                                    blankCheckUrl = url
                                    blankCheckNonce++
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    if (!usingBackupUrl && !hasAutoFallenBack && !isOffline) {
                                        switchToBackup("URL utama gangguan, beralih ke URL script asli")
                                    } else {
                                        loadErrorMessage = error?.description?.toString()
                                            ?: "Gagal memuat halaman. Periksa koneksi internet Anda."
                                    }
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                super.onReceivedHttpError(view, request, errorResponse)
                                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                                    isLoading = false
                                    if (!usingBackupUrl && !hasAutoFallenBack) {
                                        switchToBackup("URL utama error (${errorResponse?.statusCode}), beralih ke URL script asli")
                                    } else {
                                        loadErrorMessage = "Server merespons dengan kode ${errorResponse?.statusCode}"
                                    }
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                handler?.cancel()
                                if (!usingBackupUrl && !hasAutoFallenBack) {
                                    switchToBackup("Koneksi SSL URL utama bermasalah, beralih ke URL script asli")
                                } else {
                                    isLoading = false
                                    loadErrorMessage = "Sertifikat keamanan (SSL) tidak valid."
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                webViewInstance = null
                                (view?.parent as? ViewGroup)?.removeView(view)
                                try {
                                    view?.destroy()
                                } catch (_: Exception) {
                                }

                                rendererCrashCount++
                                if (rendererCrashCount <= 2) {
                                    isLoading = true
                                    loadErrorMessage = null
                                    useSoftwareLayer = true
                                    if (!usingBackupUrl) {
                                        usingBackupUrl = true
                                        hasAutoFallenBack = true
                                        activeEndpoint = MainActivity.BACKUP_URL
                                        currentUrl = MainActivity.BACKUP_URL
                                    }
                                    webViewGeneration++
                                } else {
                                    isLoading = false
                                    loadErrorMessage =
                                        "Proses render halaman terhenti. Ketuk Coba Lagi untuk memulai ulang WebView."
                                }
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                super.onProgressChanged(view, newProgress)
                                progress = newProgress / 100f
                                if (newProgress == 100) {
                                    isLoading = false
                                }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                super.onReceivedTitle(view, title)
                                title?.let { if (it.isNotBlank()) pageTitle = it }
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                if (filePathCallback != null) {
                                    onOpenFileChooser(filePathCallback, fileChooserParams)
                                    return true
                                }
                                return false
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                request?.grant(request.resources)
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                closePopup()

                                val popup = WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    isFocusable = true
                                    isFocusableInTouchMode = true
                                    overScrollMode = View.OVER_SCROLL_NEVER
                                    setBackgroundColor(android.graphics.Color.WHITE)

                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                                    }
                                    if (useSoftwareLayer) {
                                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                    }

                                    val popupCookies = CookieManager.getInstance()
                                    popupCookies.setAcceptCookie(true)
                                    popupCookies.setAcceptThirdPartyCookies(this, true)

                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        databaseEnabled = true
                                        javaScriptCanOpenWindowsAutomatically = true
                                        allowContentAccess = true
                                        allowFileAccess = true
                                        loadsImagesAutomatically = true
                                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                        setSupportZoom(true)
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                        userAgentString = userAgentString.replace("; wv", "")
                                    }

                                    addJavascriptInterface(
                                        WebAppBridge(
                                            onPrintRequest = {
                                                post {
                                                    if (!popupPrintTriggered) {
                                                        popupPrintTriggered = true
                                                        onPrintWebView(this)
                                                    }
                                                }
                                            },
                                            onNotifyRequest = { title, msg ->
                                                post { onTriggerNotification(title, msg) }
                                            },
                                            onCloseRequest = {
                                                post { closePopup() }
                                            }
                                        ),
                                        "AndroidBridge"
                                    )

                                    fun injectPopupHooks(target: WebView?) {
                                        target?.evaluateJavascript(
                                            """
                                            (function() {
                                                if (window.AndroidBridge) {
                                                    window.print = function() { window.AndroidBridge.printPage(); };
                                                    window.close = function() { window.AndroidBridge.closePopup(); };
                                                }
                                            })();
                                            """.trimIndent(),
                                            null
                                        )
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val uri = request?.url ?: return false
                                            if (uri.toString().startsWith("about:blank#blocked")) {
                                                return true
                                            }
                                            val scheme = uri.scheme?.lowercase() ?: return false
                                            return if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                                                false
                                            } else {
                                                try {
                                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                } catch (_: Exception) {
                                                }
                                                closePopup()
                                                true
                                            }
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            super.onPageStarted(view, url, favicon)
                                            injectPopupHooks(view)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            injectPopupHooks(view)

                                            if ((url == null || url == "about:blank") && !popupPrintTriggered) {
                                                view?.evaluateJavascript(
                                                    """
                                                    (function() {
                                                        return (document.body && document.body.innerHTML.trim().length > 0) ? 'HAS_CONTENT' : 'EMPTY';
                                                    })();
                                                    """.trimIndent()
                                                ) { res ->
                                                    if (res?.contains("HAS_CONTENT") == true && !popupPrintTriggered) {
                                                        view.postDelayed({
                                                            if (!popupPrintTriggered && popupWebView === view) {
                                                                popupPrintTriggered = true
                                                                onPrintWebView(view)
                                                            }
                                                        }, 300L)
                                                    }
                                                }
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            closePopup()
                                            return true
                                        }
                                    }

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onCloseWindow(window: WebView?) {
                                            closePopup()
                                        }

                                        override fun onShowFileChooser(
                                            webView: WebView?,
                                            filePathCallback: ValueCallback<Array<Uri>>?,
                                            fileChooserParams: FileChooserParams?
                                        ): Boolean {
                                            if (filePathCallback != null) {
                                                onOpenFileChooser(filePathCallback, fileChooserParams)
                                                return true
                                            }
                                            return false
                                        }
                                    }
                                }

                                popupWebView = popup
                                transport.webView = popup
                                resultMsg.sendToTarget()
                                return true
                            }
                        }

                        loadUrl(activeEndpoint)
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    webViewInstance = webView
                },
                onRelease = { webView ->
                    if (webViewInstance === webView) {
                        webViewInstance = null
                    }
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    try {
                        webView.destroy()
                    } catch (_: Exception) {
                    }
                }
            )
            }

            // Thin progress bar for subsequent navigations after splash closes
            AnimatedVisibility(
                visible = isLoading && !showSplash,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                LinearProgressIndicator(
                    progress = { if (progress > 0f) progress else 0.1f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Friendly error / offline fallback overlay so user never gets stuck on a white screen
            if (loadErrorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier.widthIn(max = 460.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (isOffline) "Koneksi Terputus" else "Halaman Tidak Dapat Dimuat",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = loadErrorMessage ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Button(
                                    onClick = {
                                        loadErrorMessage = null
                                        rendererCrashCount = 0
                                        isLoading = true
                                        val wv = webViewInstance
                                        if (wv != null) {
                                            wv.settings.cacheMode = if (isOffline) {
                                                WebSettings.LOAD_CACHE_ELSE_NETWORK
                                            } else {
                                                WebSettings.LOAD_DEFAULT
                                            }
                                            wv.loadUrl(activeEndpoint)
                                        } else {
                                            webViewGeneration++
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("retry_button")
                                ) {
                                    Text(stringResource(R.string.action_retry))
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        usingBackupUrl = false
                                        switchToBackup()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("switch_backup_button")
                                ) {
                                    Text(stringResource(R.string.action_use_backup))
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        loadErrorMessage = null
                                        isLoading = true
                                        webViewInstance?.settings?.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                                        webViewInstance?.loadUrl(activeEndpoint)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.action_load_cache))
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        AnimatedVisibility(
            visible = showSplash && loadErrorMessage == null,
            exit = fadeOut(animationSpec = tween(durationMillis = 350))
        ) {
            SplashScreenOverlay(
                progress = if (!isLoading) 1f else progress.coerceIn(0.05f, 1f)
            )
        }
    }

    val activePopup = popupWebView
    if (activePopup != null) {
        Dialog(
            onDismissRequest = { closePopup() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pratinjau Cetak",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { onPrintWebView(activePopup) },
                                modifier = Modifier.testTag("popup_print_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cetak")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = { closePopup() },
                                modifier = Modifier.testTag("popup_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Tutup"
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { activePopup },
                        onRelease = { view ->
                            (view.parent as? ViewGroup)?.removeView(view)
                        }
                    )
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Tentang Aplikasi") },
            text = {
                Text(
                    "Order Kerja (v${BuildConfig.VERSION_NAME})\n" +
                        "Aplikasi wrapper Android ringan untuk akses Google Apps Script Order Kerja.\n\n" +
                        "Fitur:\n" +
                        "• Failover otomatis ke URL Google Apps Script asli\n" +
                        "• Dukungan Print View (window.print)\n" +
                        "• Notifikasi Lokal\n" +
                        "• Rotasi Layar Otomatis & Kunci Rotasi\n" +
                        "• Caching Offline Otomatis\n" +
                        "• Upload Foto (Kamera & Galeri)\n\n" +
                        "Kontak Pembuat:\n" +
                        "rief.appscrip@gmail.com"
                )
            },
            confirmButton = {
                Button(onClick = { showInfoDialog = false }) {
                    Text("Tutup")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showInfoDialog = false
                        showContactDialog = true
                    }
                ) {
                    Text("Kontak Pembuat")
                }
            }
        )
    }

    if (showContactDialog) {
        val developerEmail = stringResource(R.string.developer_email)
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            icon = { Icon(Icons.Default.Email, contentDescription = null) },
            title = { Text(stringResource(R.string.action_contact_developer)) },
            text = {
                Column {
                    Text(
                        text = "Untuk pertanyaan, masukan, atau dukungan teknis aplikasi Order Kerja, hubungi pembuat melalui email:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = developerEmail,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showContactDialog = false
                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:$developerEmail")
                            putExtra(Intent.EXTRA_SUBJECT, "Aplikasi Order Kerja")
                        }
                        try {
                            context.startActivity(emailIntent)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "Aplikasi email tidak ditemukan. Email: $developerEmail",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    modifier = Modifier.testTag("send_email_button")
                ) {
                    Text("Kirim Email")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Developer Email", developerEmail))
                            Toast.makeText(context, "Email disalin", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("copy_email_button")
                    ) {
                        Text("Salin")
                    }
                    TextButton(onClick = { showContactDialog = false }) {
                        Text("Tutup")
                    }
                }
            }
        )
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
            title = { Text("Keluar Aplikasi") },
            text = { Text("Apakah Anda yakin ingin menutup aplikasi Order Kerja dan keluar?") },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirmDialog = false
                        (context as? ComponentActivity)?.finishAndRemoveTask()
                    },
                    modifier = Modifier.testTag("confirm_exit_button")
                ) {
                    Text("Ya, Keluar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExitConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_exit_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

private fun isNetworkAvailable(context: Context): Boolean {
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun isRunningOnEmulator(): Boolean {
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
    return abi.startsWith("x86", ignoreCase = true) ||
        Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
        Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
        Build.HARDWARE.contains("cutf", ignoreCase = true) ||
        Build.HARDWARE.contains("vsoc", ignoreCase = true) ||
        Build.BOARD.contains("cutf", ignoreCase = true) ||
        Build.FINGERPRINT.startsWith("generic", ignoreCase = true) ||
        Build.FINGERPRINT.startsWith("unknown", ignoreCase = true) ||
        Build.FINGERPRINT.contains("cf_", ignoreCase = true) ||
        Build.MODEL.contains("Emulator", ignoreCase = true) ||
        Build.MODEL.contains("Cuttlefish", ignoreCase = true) ||
        Build.MODEL.contains("Android SDK built for", ignoreCase = true) ||
        Build.PRODUCT.contains("sdk", ignoreCase = true) ||
        Build.PRODUCT.contains("emulator", ignoreCase = true) ||
        Build.PRODUCT.contains("cf_", ignoreCase = true) ||
        Build.DEVICE.contains("vsoc", ignoreCase = true) ||
        (Build.BRAND.startsWith("generic", ignoreCase = true) && Build.DEVICE.startsWith("generic", ignoreCase = true))
}

@Composable
private fun SplashScreenOverlay(progress: Float) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "splash_progress"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "splash_logo_pulse")
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_scale"
    )
    val percent = (animatedProgress * 100).toInt().coerceIn(0, 100)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF193B82),
                        Color(0xFF10285C),
                        Color(0xFF0A193B)
                    )
                )
            )
            .testTag("splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color(0xFF193B82),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .size(116.dp)
                    .scale(logoScale)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.maintenance_app_icon),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(30.dp))
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Animated percentage progress bar
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = animatedProgress)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFF59E0B),
                                    Color(0xFFFDE68A)
                                )
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "$percent%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.testTag("splash_percent_text")
            )
        }
    }
}
