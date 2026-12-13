package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.SessionStorage
import com.example.data.model.IgSession
import com.example.ui.viewmodel.WebAuthDialogState
import kotlinx.coroutines.delay
import java.net.URLDecoder

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

private const val INSTAGRAM_LOGIN_URL = "https://www.instagram.com/accounts/login/"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InstagramWebLoginDialog(
    dialogState: WebAuthDialogState,
    onSessionCaptured: (IgSession) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var progress by remember { mutableIntStateOf(10) }
    var isPageLoading by remember { mutableStateOf(true) }
    var captured by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val startUrl = remember(dialogState.url) {
        val raw = dialogState.url
        if (raw.startsWith("http") && !raw.contains("applink.instagram.com")) {
            raw
        } else {
            INSTAGRAM_LOGIN_URL
        }
    }

    val isSignupFlow = remember(startUrl) {
        startUrl.contains("/accounts/emailsignup", ignoreCase = true)
    }

    var currentWebUrl by remember(startUrl) { mutableStateOf(startUrl) }

    var resolvedUsernameHint by remember(dialogState.usernameHint) {
        mutableStateOf(dialogState.usernameHint)
    }

    LaunchedEffect(startUrl, dialogState.forceInteractive) {
        while (!captured) {
            delay(800)
            val curLower = currentWebUrl.lowercase()
            val stillInAuthOrChallenge = curLower.contains("/accounts/login") ||
                curLower.contains("/accounts/emailsignup") ||
                curLower.contains("/challenge") ||
                curLower.contains("/checkpoint") ||
                curLower.contains("/two_factor") ||
                curLower.contains("/consent")
            if (dialogState.forceInteractive && (stillInAuthOrChallenge || !curLower.contains("instagram.com"))) {
                continue
            }
            runCatching { CookieManager.getInstance().flush() }
            val initial = SessionStorage.extractSessionFromWebViewCookies(resolvedUsernameHint)
            if (initial != null && initial.isValid) {
                if (resolvedUsernameHint.isBlank()) {
                    webViewRef?.evaluateJavascript(
                        """
                        (function() {
                          try {
                            var h = document.documentElement ? document.documentElement.innerHTML : '';
                            var m = h.match(/"viewer"\s*:\s*\{[^}]*"username"\s*:\s*"([A-Za-z0-9._]+)"/)
                                 || h.match(/"USERNAME"\s*:\s*"([A-Za-z0-9._]+)"/)
                                 || h.match(/"username"\s*:\s*"([A-Za-z0-9._]+)"/);
                            return m ? m[1] : '';
                          } catch(e) { return ''; }
                        })();
                        """.trimIndent()
                    ) { jsRes ->
                        val cleaned = jsRes?.trim('"', ' ', '\\')?.takeIf {
                            it.isNotBlank() && it != "null" && !it.contains("instagram", ignoreCase = true)
                        }
                        if (!cleaned.isNullOrBlank()) {
                            resolvedUsernameHint = cleaned
                        }
                    }
                }
                delay(450)
                runCatching { CookieManager.getInstance().flush() }
                val finalSession = SessionStorage.extractSessionFromWebViewCookies(resolvedUsernameHint)
                    ?: initial.copy(username = resolvedUsernameHint)
                if (!captured) {
                    captured = true
                    onSessionCaptured(finalSession)
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.padding(start = 10.dp)) {
                        Text(
                            text = "Instagram tasdiqlash",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = dialogState.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        statusBanner = null
                        webViewRef?.reload()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Sahifani yangilash",
                    )
                }
                TextButton(
                    onClick = {
                        CookieManager.getInstance().flush()
                        val session = SessionStorage.extractSessionFromWebViewCookies(dialogState.usernameHint)
                        if (session != null && session.isValid) {
                            captured = true
                            onSessionCaptured(session)
                        } else {
                            statusBanner = "Hali hisobga kirilmadi. Quyidagi Instagram formasida username va parolingizni kiritib kiring."
                        }
                    },
                ) {
                    Text("Tekshirish")
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Yopish",
                    )
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (!statusBanner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.White),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.WHITE)
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            setInitialScale(0)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                                textZoom = if (isSignupFlow) 92 else 98
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                loadsImagesAutomatically = true
                                javaScriptCanOpenWindowsAutomatically = true
                                setSupportMultipleWindows(false)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = if (isSignupFlow) MOBILE_CHROME_UA else DESKTOP_CHROME_UA
                            }
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                    if (newProgress >= 85) {
                                        isPageLoading = false
                                    }
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    return handleUrlNavigation(view, url)
                                }

                                @Deprecated("Deprecated in Java")
                                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                                    return handleUrlNavigation(view, url.orEmpty())
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    isPageLoading = true
                                    if (!url.isNullOrBlank()) currentWebUrl = url
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (!url.isNullOrBlank()) currentWebUrl = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    isPageLoading = false
                                    if (!url.isNullOrBlank()) currentWebUrl = url
                                    CookieManager.getInstance().flush()
                                    view?.evaluateJavascript(
                                        """
                                        (function() {
                                          try {
                                            var meta = document.querySelector('meta[name="viewport"]');
                                            if (!meta) {
                                              meta = document.createElement('meta');
                                              meta.name = 'viewport';
                                              if (document.head) document.head.appendChild(meta);
                                            }
                                            if (meta) {
                                              meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0';
                                            }
                                            if (document.documentElement) {
                                              document.documentElement.style.overflowX = 'hidden';
                                              document.documentElement.style.maxWidth = '100%';
                                            }
                                            if (document.body) {
                                              document.body.style.overflowX = 'hidden';
                                              document.body.style.maxWidth = '100%';
                                            }
                                          } catch(e) {}
                                        })();
                                        """.trimIndent(),
                                        null,
                                    )
                                    val curUrl = url.orEmpty().lowercase()
                                    val stillInAuthOrChallenge = curUrl.contains("/accounts/login") ||
                                        curUrl.contains("/accounts/emailsignup") ||
                                        curUrl.contains("/challenge") ||
                                        curUrl.contains("/checkpoint") ||
                                        curUrl.contains("/two_factor") ||
                                        curUrl.contains("/consent")
                                    if (!dialogState.forceInteractive || !stillInAuthOrChallenge) {
                                        val session = SessionStorage.extractSessionFromWebViewCookies(dialogState.usernameHint)
                                        if (session != null && session.isValid && !captured) {
                                            captured = true
                                            onSessionCaptured(session)
                                        }
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        val failingUrl = request.url?.toString().orEmpty()
                                        if (failingUrl.startsWith("intent://") || failingUrl.contains("applink.instagram.com")) {
                                            view?.loadUrl(INSTAGRAM_LOGIN_URL)
                                        } else {
                                            statusBanner = "Sahifa yuklanishida xatolik: internet aloqasini tekshirib Yangilash tugmasini bosing."
                                        }
                                    }
                                }
                            }

                            webViewRef = this
                            loadUrl(startUrl)
                        }
                    },
                )

                if (isPageLoading && progress < 35) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Instagram sahifasi ochilmoqda...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Black,
                        )
                    }
                }
            }
        }
    }
}

private fun handleUrlNavigation(view: WebView?, url: String): Boolean {
    if (url.isBlank()) return false

    // Block intent://, instagram://, fb://, market:// and applink redirects
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
        val fallback = extractFallbackUrl(url)
        if (fallback != null && !fallback.contains("applink.instagram.com")) {
            view?.loadUrl(fallback)
        } else {
            view?.loadUrl(INSTAGRAM_LOGIN_URL)
        }
        return true
    }

    if (url.contains("applink.instagram.com", ignoreCase = true)) {
        val fallback = extractFallbackUrl(url)
        view?.loadUrl(
            if (fallback != null && !fallback.contains("applink.instagram.com")) fallback
            else INSTAGRAM_LOGIN_URL
        )
        return true
    }

    return false
}

private fun extractFallbackUrl(rawUrl: String): String? {
    // 1. Intent URI S.browser_fallback_url=...
    val browserFallbackMatch = Regex("S\\.browser_fallback_url=([^;]+)").find(rawUrl)
    if (browserFallbackMatch != null) {
        val decoded = runCatching {
            URLDecoder.decode(browserFallbackMatch.groupValues[1], "UTF-8")
        }.getOrNull()
        if (!decoded.isNullOrBlank() && decoded.startsWith("http")) return decoded
    }
    // 2. Query param fallback_url=...
    val queryFallback = runCatching {
        Uri.parse(rawUrl).getQueryParameter("fallback_url")
    }.getOrNull()
    if (!queryFallback.isNullOrBlank() && queryFallback.startsWith("http")) {
        return queryFallback
    }
    return null
}
