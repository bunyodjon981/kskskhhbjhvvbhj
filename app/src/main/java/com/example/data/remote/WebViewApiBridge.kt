package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.local.SessionStorage
import com.example.data.model.IgSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class BridgeHttpResponse(
    val statusCode: Int,
    val body: String,
    val error: String? = null,
)

data class DomActionResult(
    val success: Boolean,
    val isAlreadyInDesiredState: Boolean = false,
    val isPrivateRequested: Boolean = false,
    val isRateLimited: Boolean = false,
    val isChallenge: Boolean = false,
    val isNotFound: Boolean = false,
    val message: String = "",
)

class WebViewApiBridge(private val appContext: Context) {

    companion object {
        const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private const val ORIGIN_URL = "https://www.instagram.com/"
    }

    private val initMutex = Mutex()
    private val actionMutex = Mutex()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<BridgeHttpResponse>>()

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var pageLoaded = false

    @Volatile
    private var readyDeferred: CompletableDeferred<Unit>? = null

    @Volatile
    private var latestWwwClaim: String = "0"

    private inner class JsBridge {
        @JavascriptInterface
        fun onFetchResult(requestId: String, jsonPayload: String) {
            val deferred = pending.remove(requestId) ?: return
            val parsed = runCatching {
                val obj = JSONObject(jsonPayload)
                val claim = obj.optString("claim", "")
                if (claim.isNotBlank() && claim != "null") {
                    latestWwwClaim = claim
                }
                BridgeHttpResponse(
                    statusCode = obj.optInt("status", 0),
                    body = obj.optString("body", ""),
                    error = obj.optString("error", "").takeIf { it.isNotBlank() },
                )
            }.getOrElse {
                BridgeHttpResponse(statusCode = 0, body = "", error = it.localizedMessage)
            }
            deferred.complete(parsed)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateAttachedWebView(context: Context): WebView {
        val wv = ensureWebViewInstance(context)
        (wv.parent as? ViewGroup)?.removeView(wv)
        return wv
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewInstance(context: Context): WebView {
        webView?.let { return it }
        CookieManager.getInstance().setAcceptCookie(true)
        val wv = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(1, 1)
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = false
            visibility = View.VISIBLE
            setLayerType(View.LAYER_TYPE_NONE, null)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = CHROME_UA
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(JsBridge(), "AndroidIgBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val u = request?.url?.toString().orEmpty()
                    return !u.startsWith("http://") && !u.startsWith("https://") ||
                        u.contains("applink.instagram.com", ignoreCase = true)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank() && url.contains("instagram.com")) {
                        pageLoaded = true
                        readyDeferred?.complete(Unit)
                    }
                }
            }
        }
        webView = wv
        return wv
    }

    private fun ensureSessionCookiesInManager(session: IgSession?) {
        if (session == null) return
        runCatching {
            val manager = CookieManager.getInstance()
            manager.setAcceptCookie(true)
            val existing = manager.getCookie("https://www.instagram.com").orEmpty()
            val existingMap = SessionStorage.parseCookieString(existing)
            if (existingMap["sessionid"] != session.sessionId && session.sessionId.isNotBlank()) {
                val parsed = SessionStorage.parseCookieString(session.cookiesRaw).toMutableMap()
                parsed["sessionid"] = session.sessionId
                parsed["ds_user_id"] = session.userId
                if (session.csrfToken.isNotBlank()) {
                    parsed["csrftoken"] = session.csrfToken
                }
                parsed.forEach { (k, v) ->
                    manager.setCookie("https://www.instagram.com", "$k=$v; Path=/; Domain=.instagram.com")
                }
                manager.flush()
            }
        }
    }

    private fun readLiveCsrfToken(fallback: String): String {
        val live = runCatching {
            val raw = CookieManager.getInstance().getCookie("https://www.instagram.com").orEmpty()
            SessionStorage.parseCookieString(raw)["csrftoken"]
        }.getOrNull()
        return live?.takeIf { it.isNotBlank() } ?: fallback
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureInitialized(session: IgSession?) {
        ensureSessionCookiesInManager(session)
        if (webView != null && pageLoaded) return

        initMutex.withLock {
            if (webView != null && pageLoaded) return@withLock

            val deferred = CompletableDeferred<Unit>()
            readyDeferred = deferred

            withContext(Dispatchers.Main) {
                val wv = ensureWebViewInstance(appContext)
                val currentUrl = wv.url.orEmpty()
                if (!currentUrl.contains("instagram.com")) {
                    wv.loadUrl(ORIGIN_URL)
                } else {
                    pageLoaded = true
                    deferred.complete(Unit)
                }
            }

            try {
                withTimeout(15_000) {
                    deferred.await()
                }
            } catch (_: TimeoutCancellationException) {
                // Proceed even if initial load timed out; subsequent fetch will verify.
            }
            pageLoaded = true
        }
    }

    suspend fun reset() {
        initMutex.withLock {
            pageLoaded = false
            latestWwwClaim = "0"
            withContext(Dispatchers.Main) {
                webView?.loadUrl("about:blank")
            }
        }
    }

    suspend fun clearAllCookies() {
        initMutex.withLock {
            pageLoaded = false
            latestWwwClaim = "0"
            withContext(Dispatchers.Main) {
                webView?.let { wv ->
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                }
            }
        }
        try {
            val manager = CookieManager.getInstance()
            withTimeout(3_000) {
                suspendCancellableCoroutine { cont ->
                    manager.removeAllCookies {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
            manager.flush()
        } catch (c: CancellationException) {
            if (c !is TimeoutCancellationException) throw c
        } catch (_: Throwable) {
        }
    }

    suspend fun request(
        url: String,
        method: String = "GET",
        formParams: Map<String, String> = emptyMap(),
        csrfFallback: String = "",
        session: IgSession? = null,
        isXhr: Boolean = true,
    ): BridgeHttpResponse = actionMutex.withLock {
        ensureInitialized(session)
        val wv = webView ?: return@withLock BridgeHttpResponse(0, "", "WebView tayyor emas")

        val liveCsrf = readLiveCsrfToken(csrfFallback)
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<BridgeHttpResponse>()
        pending[requestId] = deferred

        val encodedBody = if (method.equals("POST", ignoreCase = true) && formParams.isNotEmpty()) {
            formParams.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
        } else {
            ""
        }

        val headersJson = if (isXhr) {
            """
            {
              'accept': '*/*',
              'x-ig-app-id': '936619743392459',
              'x-asbd-id': '129477',
              'x-requested-with': 'XMLHttpRequest',
              'x-ig-www-claim': claimVal,
              'x-csrftoken': csrf
            }
            """.trimIndent()
        } else {
            """
            {
              'accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8'
            }
            """.trimIndent()
        }

        val js = """
            (async function() {
              try {
                var m = document.cookie.match(/(?:^|;\s*)csrftoken=([^;]+)/);
                var docCsrf = m ? decodeURIComponent(m[1]) : '';
                var csrf = ${JSONObject.quote(liveCsrf)} || docCsrf;
                if (!csrf && document.documentElement) {
                  var hm = document.documentElement.innerHTML.match(/"csrf_token"\s*:\s*"([^"]+)"/);
                  if (hm) csrf = hm[1];
                }
                var claimVal = ${JSONObject.quote(latestWwwClaim)};
                if (!claimVal || claimVal === '0') {
                  try {
                    claimVal = sessionStorage.getItem('www-claim-v2') || localStorage.getItem('www-claim-v2') || '0';
                  } catch(_) { claimVal = '0'; }
                }
                var opts = {
                  method: ${JSONObject.quote(method.uppercase())},
                  credentials: 'include',
                  headers: $headersJson
                };
                if (${if (isXhr) "true" else "false"} && document.documentElement) {
                  var rh = document.documentElement.innerHTML.match(/"rollout_hash"\s*:\s*"([^"]+)"/);
                  if (rh && rh[1]) opts.headers['x-instagram-ajax'] = rh[1];
                }
                if (${JSONObject.quote(method.uppercase())} === 'POST') {
                  opts.headers['content-type'] = 'application/x-www-form-urlencoded';
                  opts.body = ${JSONObject.quote(encodedBody)};
                }
                var res = await fetch(${JSONObject.quote(url)}, opts);
                var newClaim = res.headers ? (res.headers.get('x-ig-set-www-claim') || '') : '';
                var txt = await res.text();
                AndroidIgBridge.onFetchResult(${JSONObject.quote(requestId)}, JSON.stringify({
                  status: res.status,
                  claim: newClaim,
                  body: txt
                }));
              } catch (e) {
                AndroidIgBridge.onFetchResult(${JSONObject.quote(requestId)}, JSON.stringify({
                  status: 0,
                  claim: '',
                  body: '',
                  error: String(e)
                }));
              }
            })();
        """.trimIndent()

        withContext(Dispatchers.Main) {
            wv.evaluateJavascript(js, null)
        }

        return@withLock try {
            withTimeout(25_000) {
                deferred.await()
            }
        } catch (_: TimeoutCancellationException) {
            pending.remove(requestId)
            BridgeHttpResponse(0, "", "So'rov vaqti tugadi")
        } catch (c: CancellationException) {
            pending.remove(requestId)
            throw c
        } catch (e: Exception) {
            pending.remove(requestId)
            BridgeHttpResponse(0, "", e.localizedMessage ?: "So'rov bajarilmadi")
        }
    }

    suspend fun performProfileAction(
        username: String,
        follow: Boolean,
        session: IgSession,
    ): DomActionResult = actionMutex.withLock {
        val clean = username.trim().removePrefix("@")
        if (clean.isBlank()) {
            return@withLock DomActionResult(success = false, message = "Username bo'sh")
        }

        ensureSessionCookiesInManager(session)
        val wv = webView ?: withContext(Dispatchers.Main) {
            ensureWebViewInstance(appContext)
        }

        val loadDeferred = CompletableDeferred<Unit>()
        readyDeferred = loadDeferred
        val profileUrl = "https://www.instagram.com/$clean/"

        withContext(Dispatchers.Main) {
            wv.loadUrl(profileUrl)
        }

        try {
            withTimeout(12_000) {
                loadDeferred.await()
            }
        } catch (_: TimeoutCancellationException) {
        }
        pageLoaded = true

        // Poll until Instagram's React profile header finishes rendering for this exact username
        val checkScript = buildCheckProfileStateJs(clean)
        var currentState = "LOADING"
        for (attempt in 0 until 20) {
            currentState = evaluateString(wv, checkScript)
            if (currentState != "LOADING") break
            delay(350)
        }

        when (currentState) {
            "LOGIN", "CHALLENGE" -> {
                return@withLock DomActionResult(
                    success = false,
                    isChallenge = true,
                    message = "Instagram sessiyani tasdiqlashni so'ramoqda. Brauzerda tasdiqlang.",
                )
            }
            "NOT_FOUND" -> {
                return@withLock DomActionResult(
                    success = false,
                    isNotFound = true,
                    message = "@$clean profili topilmadi",
                )
            }
            "LOADING" -> {
                return@withLock DomActionResult(
                    success = false,
                    message = "@$clean sahifasi yuklanmadi",
                )
            }
        }

        if (follow) {
            if (currentState == "FOLLOWING" || currentState == "REQUESTED") {
                return@withLock DomActionResult(
                    success = true,
                    isAlreadyInDesiredState = true,
                    isPrivateRequested = currentState == "REQUESTED",
                )
            }
            if (currentState != "FOLLOW") {
                return@withLock DomActionResult(
                    success = false,
                    message = "Obuna tugmasi topilmadi ($currentState)",
                )
            }

            val clicked = evaluateString(wv, CLICK_FOLLOW_JS)
            if (clicked != "CLICKED") {
                return@withLock DomActionResult(success = false, message = "Obuna tugmasini bosib bo'lmadi")
            }

            for (attempt in 0 until 14) {
                delay(350)
                val next = evaluateString(wv, checkScript)
                if (next == "FOLLOWING" || next == "REQUESTED") {
                    return@withLock DomActionResult(
                        success = true,
                        isPrivateRequested = next == "REQUESTED",
                    )
                }
                if (next == "RATE_LIMIT") {
                    return@withLock DomActionResult(
                        success = false,
                        isRateLimited = true,
                        message = "Instagram vaqtinchalik cheklov qo'ydi. Biroz kuting.",
                    )
                }
                if (next == "CHALLENGE" || next == "LOGIN") {
                    return@withLock DomActionResult(
                        success = false,
                        isChallenge = true,
                        message = "Instagram tasdiqlash so'ramoqda.",
                    )
                }
            }
            return@withLock DomActionResult(
                success = false,
                message = "Obuna bo'lish holati tasdiqlanmadi",
            )
        } else {
            if (currentState == "FOLLOW") {
                return@withLock DomActionResult(
                    success = true,
                    isAlreadyInDesiredState = true,
                )
            }
            if (currentState != "FOLLOWING" && currentState != "REQUESTED") {
                return@withLock DomActionResult(
                    success = false,
                    message = "Obunani uzish tugmasi topilmadi ($currentState)",
                )
            }

            val openedMenu = evaluateString(wv, CLICK_FOLLOWING_JS)
            if (openedMenu != "CLICKED") {
                return@withLock DomActionResult(success = false, message = "Obuna tugmasini bosib bo'lmadi")
            }

            // Wait for Instagram confirmation dialog ("Unfollow") and click it
            var confirmed = false
            for (attempt in 0 until 14) {
                delay(280)
                val stateNow = evaluateString(wv, checkScript)
                if (stateNow == "FOLLOW") {
                    return@withLock DomActionResult(success = true)
                }
                val clickConfirm = evaluateString(wv, CLICK_UNFOLLOW_CONFIRM_JS)
                if (clickConfirm == "CLICKED") {
                    confirmed = true
                    break
                }
            }

            if (!confirmed) {
                return@withLock DomActionResult(
                    success = false,
                    message = "Obunani uzishni tasdiqlash oynasi topilmadi",
                )
            }

            for (attempt in 0 until 14) {
                delay(350)
                val next = evaluateString(wv, checkScript)
                if (next == "FOLLOW") {
                    return@withLock DomActionResult(success = true)
                }
                if (next == "RATE_LIMIT") {
                    return@withLock DomActionResult(
                        success = false,
                        isRateLimited = true,
                        message = "Instagram vaqtinchalik cheklov qo'ydi. Biroz kuting.",
                    )
                }
                if (next == "CHALLENGE" || next == "LOGIN") {
                    return@withLock DomActionResult(
                        success = false,
                        isChallenge = true,
                        message = "Instagram tasdiqlash so'ramoqda.",
                    )
                }
            }
            return@withLock DomActionResult(
                success = false,
                message = "Obunani uzish holati tasdiqlanmadi",
            )
        }
    }

    private suspend fun evaluateString(wv: WebView, script: String): String {
        val deferred = CompletableDeferred<String>()
        withContext(Dispatchers.Main) {
            wv.evaluateJavascript(script) { raw ->
                val cleaned = raw?.trim()?.removeSurrounding("\"")?.replace("\\\"", "\"") ?: ""
                deferred.complete(cleaned)
            }
        }
        return try {
            withTimeout(5_000) { deferred.await() }
        } catch (_: TimeoutCancellationException) {
            ""
        }
    }

    private fun buildCheckProfileStateJs(expectedUsername: String): String {
        val quotedUser = JSONObject.quote(expectedUsername.lowercase())
        return """
        (function() {
          try {
            var href = (window.location && window.location.href || '').toLowerCase();
            if (href.indexOf('/accounts/login') >= 0) return 'LOGIN';
            if (href.indexOf('/challenge') >= 0 || href.indexOf('/checkpoint') >= 0) return 'CHALLENGE';
            if (href.indexOf($quotedUser) < 0) return 'LOADING';
            var bodyTxt = (document.body && document.body.innerText || '').toLowerCase();
            if (bodyTxt.indexOf('try again later') >= 0 || bodyTxt.indexOf('we restrict certain activity') >= 0) return 'RATE_LIMIT';
            if (bodyTxt.indexOf("page isn't available") >= 0 || bodyTxt.indexOf('may be broken') >= 0) return 'NOT_FOUND';

            var followLabels = ['follow','follow back','подписаться','подписаться в ответ',"obuna bo'lish","obuna bo‘lish",'takip et','seguir','suivre','folgen'];
            var followingLabels = ['following','вы подписаны','подписки','obunadasiz',"obuna bo'lgansiz",'takiptesin','siguiendo','abonné(e)'];
            var requestedLabels = ['requested','запрос отправлен',"so'rov yuborildi",'istek gönderildi'];

            var els = document.querySelectorAll('header button, header [role="button"], main button, main [role="button"]');
            for (var i = 0; i < els.length; i++) {
              var t = (els[i].innerText || els[i].textContent || '').trim().toLowerCase();
              if (followingLabels.indexOf(t) >= 0) return 'FOLLOWING';
              if (requestedLabels.indexOf(t) >= 0) return 'REQUESTED';
              if (followLabels.indexOf(t) >= 0) return 'FOLLOW';
            }
            return 'LOADING';
          } catch (e) {
            return 'LOADING';
          }
        })();
        """.trimIndent()
    }

    private val CLICK_FOLLOW_JS = """
        (function() {
          var followLabels = ['follow','follow back','подписаться','подписаться в ответ',"obuna bo'lish","obuna bo‘lish",'takip et','seguir','suivre','folgen'];
          var els = document.querySelectorAll('header button, header [role="button"], main button, main [role="button"]');
          for (var i = 0; i < els.length; i++) {
            var t = (els[i].innerText || els[i].textContent || '').trim().toLowerCase();
            if (followLabels.indexOf(t) >= 0) {
              els[i].click();
              return 'CLICKED';
            }
          }
          return 'NONE';
        })();
    """.trimIndent()

    private val CLICK_FOLLOWING_JS = """
        (function() {
          var labels = ['following','requested','вы подписаны','подписки','запрос отправлен','obunadasiz',"obuna bo'lgansiz","so'rov yuborildi",'takiptesin','istek gönderildi','siguiendo','abonné(e)'];
          var els = document.querySelectorAll('header button, header [role="button"], main button, main [role="button"]');
          for (var i = 0; i < els.length; i++) {
            var t = (els[i].innerText || els[i].textContent || '').trim().toLowerCase();
            if (labels.indexOf(t) >= 0) {
              els[i].click();
              return 'CLICKED';
            }
          }
          return 'NONE';
        })();
    """.trimIndent()

    private val CLICK_UNFOLLOW_CONFIRM_JS = """
        (function() {
          var labels = ['unfollow','отменить подписку','отписаться','obunani bekor qilish','obunadan chiqish','takibi bırak','takipten çık','dejar de seguir','ne plus suivre'];
          var els = document.querySelectorAll('[role="dialog"] button, [role="dialog"] [role="button"], button, [role="button"]');
          for (var i = 0; i < els.length; i++) {
            var t = (els[i].innerText || els[i].textContent || '').trim().toLowerCase();
            if (labels.indexOf(t) >= 0) {
              els[i].click();
              return 'CLICKED';
            }
          }
          return 'NONE';
        })();
    """.trimIndent()
}
