package com.example.data.remote

import androidx.core.text.HtmlCompat
import com.example.data.local.SessionStorage
import com.example.data.model.IgFriendshipStatus
import com.example.data.model.IgMediaTarget
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.IgUserItem
import com.example.data.model.IgVideoPost
import com.example.data.model.LoginResult
import com.example.data.model.UsersPage
import com.example.util.safeRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class InstagramApiException(
    val code: Int,
    override val message: String,
    val isRateLimited: Boolean = false,
    val isChallengeOrExpired: Boolean = false,
    val checkpointUrl: String? = null,
) : Exception(message)

class InstagramApiClient(
    private val webBridge: WebViewApiBridge? = null,
) {

    private class MemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val existing = store.getOrPut(host) { mutableListOf() }
            synchronized(existing) {
                for (cookie in cookies) {
                    existing.removeAll { it.name == cookie.name }
                    if (cookie.value.isNotBlank()) {
                        existing.add(cookie)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return store[url.host]?.toList() ?: emptyList()
        }

        fun getAllCookiesForDomain(): Map<String, String> {
            val merged = LinkedHashMap<String, String>()
            store.values.forEach { list ->
                synchronized(list) {
                    list.forEach { merged[it.name] = it.value }
                }
            }
            return merged
        }

        fun clear() = store.clear()
    }

    private val cookieJar = MemoryCookieJar()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Dedicated cookie-isolated client for pooled Firebase accounts (never touches CookieManager or active user's cookieJar)
    private val statelessClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private companion object {
        const val USER_AGENT = WebViewApiBridge.CHROME_UA
        const val MOBILE_IG_UA =
            "Instagram 275.0.0.27.98 Android (33/13; 420dpi; 1080x2400; Google/oriole; Pixel 6; oriole; gs101; en_US; 458229237)"
        const val IG_APP_ID = "936619743392459"
        const val MOBILE_IG_APP_ID = "567067343352427"
        const val ASBD_ID = "129477"
        const val BASE_URL = "https://www.instagram.com"
        const val MOBILE_BASE_URL = "https://i.instagram.com"
        const val GRAPHQL_FOLLOWERS_HASH = "c76146de99bb02f6415203be841dd25a"
        const val GRAPHQL_FOLLOWING_HASH = "d04b0a864b4b54837c0d870b0e77e076"
    }

    suspend fun resetSessionState() {
        cookieJar.clear()
        webBridge?.clearAllCookies()
    }

    suspend fun refreshBridgeSessionContext() {
        webBridge?.reset()
    }

    suspend fun applySessionCookies(session: IgSession) {
        cookieJar.clear()
        webBridge?.clearAllCookies()
        val parsed = SessionStorage.parseCookieString(session.cookiesRaw).toMutableMap()
        if (session.sessionId.isNotBlank()) parsed["sessionid"] = session.sessionId
        if (session.userId.isNotBlank()) parsed["ds_user_id"] = session.userId
        if (session.csrfToken.isNotBlank()) parsed["csrftoken"] = session.csrfToken
        syncCookiesToWebView(parsed)
    }

    suspend fun loginWithCredentials(rawUsername: String, password: String): LoginResult =
        withContext(Dispatchers.IO) {
            val cleanUser = InstagramUrlParser.extractUsername(rawUsername) ?: rawUsername.trim()
            if (cleanUser.isBlank() || password.isBlank()) {
                return@withContext LoginResult.Error("Username va parolni kiriting")
            }

            cookieJar.clear()

            val initReq = Request.Builder()
                .url("$BASE_URL/accounts/login/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var csrfToken = ""
            runCatching {
                client.newCall(initReq).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    csrfToken = cookieJar.getAllCookiesForDomain()["csrftoken"].orEmpty()
                    if (csrfToken.isBlank()) {
                        val match = Regex("\"csrf_token\"\\s*:\\s*\"([^\"]+)\"").find(html)
                        csrfToken = match?.groupValues?.getOrNull(1).orEmpty()
                    }
                }
            }

            if (csrfToken.isBlank()) {
                val sharedDataReq = Request.Builder()
                    .url("$BASE_URL/api/v1/web/data/shared_data/")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "*/*")
                    .header("X-IG-App-ID", IG_APP_ID)
                    .get()
                    .build()
                runCatching {
                    client.newCall(sharedDataReq).execute().use { resp ->
                        resp.body?.string()
                        csrfToken = cookieJar.getAllCookiesForDomain()["csrftoken"].orEmpty()
                    }
                }
            }

            val epochSeconds = System.currentTimeMillis() / 1000L
            val encPassword = "#PWD_INSTAGRAM_BROWSER:0:$epochSeconds:$password"

            val formBody = FormBody.Builder()
                .add("enc_password", encPassword)
                .add("username", cleanUser)
                .add("queryParams", "{}")
                .add("optIntoOneTap", "false")
                .build()

            val loginReq = Request.Builder()
                .url("$BASE_URL/api/v1/web/accounts/login/ajax/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "*/*")
                .header("X-CSRFToken", csrfToken)
                .header("X-IG-App-ID", IG_APP_ID)
                .header("X-ASBD-ID", ASBD_ID)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", "$BASE_URL/accounts/login/")
                .header("Origin", BASE_URL)
                .post(formBody)
                .build()

            return@withContext safeRunCatching {
                client.newCall(loginReq).execute().use { resp ->
                    val bodyStr = stripJsonPrefix(resp.body?.string().orEmpty())
                    val json = runCatching { JSONObject(bodyStr) }.getOrNull()

                    if (json == null) {
                        return@use LoginResult.WebVerificationRequired(
                            checkpointUrl = "$BASE_URL/accounts/login/",
                            reason = "Instagram xavfsizlik tekshiruvini talab qilmoqda. Brauzer oynasida kiring.",
                        )
                    }

                    val authenticated = json.optBoolean("authenticated", false)
                    val userId = json.optString("userId", "")
                    val twoFactor = json.optBoolean("two_factor_required", false)
                    val checkpointUrl = json.optString("checkpoint_url", "")
                    val message = json.optString("message", "")
                    val errorType = json.optString("error_type", "")

                    if (authenticated && userId.isNotBlank()) {
                        val cookiesMap = cookieJar.getAllCookiesForDomain()
                        val sessionId = cookiesMap["sessionid"].orEmpty()
                        val finalCsrf = cookiesMap["csrftoken"].orEmpty().ifBlank { csrfToken }
                        val cookiesRaw = cookiesMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
                        syncCookiesToWebView(cookiesMap)

                        if (sessionId.isNotBlank()) {
                            LoginResult.Success(
                                IgSession(
                                    userId = userId,
                                    username = cleanUser,
                                    sessionId = sessionId,
                                    csrfToken = finalCsrf,
                                    cookiesRaw = cookiesRaw,
                                )
                            )
                        } else {
                            LoginResult.WebVerificationRequired(
                                checkpointUrl = "$BASE_URL/accounts/login/",
                                reason = "Brauzer orqali sessiyani tasdiqlang.",
                            )
                        }
                    } else if (twoFactor || checkpointUrl.isNotBlank() ||
                        message.contains("checkpoint", ignoreCase = true) ||
                        message.contains("challenge", ignoreCase = true) ||
                        errorType.contains("checkpoint", ignoreCase = true)
                    ) {
                        val cookiesMap = cookieJar.getAllCookiesForDomain()
                        syncCookiesToWebView(cookiesMap)
                        val fullCheckpoint = when {
                            checkpointUrl.startsWith("http") && !checkpointUrl.contains("applink") -> checkpointUrl
                            checkpointUrl.startsWith("/") -> "$BASE_URL$checkpointUrl"
                            else -> "$BASE_URL/accounts/login/"
                        }
                        LoginResult.WebVerificationRequired(
                            checkpointUrl = fullCheckpoint,
                            reason = when {
                                twoFactor -> "Ikki bosqichli himoya (2FA) kodi talab qilinadi."
                                else -> "Instagram xavfsizlik tekshiruvini yakunlang."
                            },
                        )
                    } else if (json.has("user") && !json.optBoolean("user", true)) {
                        LoginResult.Error("Bunday Instagram username topilmadi")
                    } else if (json.has("authenticated") && !authenticated) {
                        LoginResult.Error("Parol noto'g'ri. Tekshirib qayta kiriting yoki brauzer orqali kiring.")
                    } else if (resp.code == 400 || resp.code == 403 || resp.code == 429) {
                        syncCookiesToWebView(cookieJar.getAllCookiesForDomain())
                        LoginResult.WebVerificationRequired(
                            checkpointUrl = "$BASE_URL/accounts/login/",
                            reason = "Instagram qo'shimcha tasdiqlash so'ramoqda. Brauzer orqali kiring.",
                        )
                    } else {
                        LoginResult.Error(
                            message.ifBlank { "Kirishda xatolik (${resp.code}). Brauzer orqali ulanishni sinab ko'ring." }
                        )
                    }
                }
            }.getOrElse { e ->
                LoginResult.Error("Tarmoq xatoligi: ${e.localizedMessage ?: "ulanib bo'lmadi"}")
            }
        }

    suspend fun fetchUserProfile(username: String, session: IgSession?): IgProfile =
        withContext(Dispatchers.IO) {
            val clean = InstagramUrlParser.extractUsername(username)
                ?: throw InstagramApiException(400, "Noto'g'ri username yoki havola")
            val encoded = URLEncoder.encode(clean, "UTF-8")

            // 1. Primary JSON endpoint: web_profile_info
            val primaryResult = safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/users/web_profile_info/?username=$encoded", session)
                val userObj = json.optJSONObject("data")?.optJSONObject("user")
                    ?: json.optJSONObject("graphql")?.optJSONObject("user")
                if (userObj != null) parseWebProfileUser(userObj, clean) else null
            }
            val primary = primaryResult.getOrNull()
            if (primary != null && primary.userId.isNotBlank()) {
                return@withContext primary
            }

            // 2. Fallback: topsearch -> userId -> profile
            if (session != null) {
                val matched = safeRunCatching {
                    searchUsers(clean, session).firstOrNull {
                        it.username.equals(clean, ignoreCase = true)
                    }
                }.getOrNull()
                if (matched != null) {
                    val byId = safeRunCatching { fetchProfileById(matched.userId, session) }.getOrNull()
                    if (byId != null && byId.username.isNotBlank()) {
                        return@withContext byId
                    }
                    val htmlEnriched = safeRunCatching { fetchProfileFromHtml(clean, session) }.getOrNull()
                    if (htmlEnriched != null) {
                        return@withContext htmlEnriched.copy(
                            userId = htmlEnriched.userId.ifBlank { matched.userId },
                            profilePicUrl = htmlEnriched.profilePicUrl.ifBlank { matched.profilePicUrl },
                            isVerified = htmlEnriched.isVerified || matched.isVerified,
                            isPrivate = htmlEnriched.isPrivate || matched.isPrivate,
                        )
                    }
                    return@withContext IgProfile(
                        userId = matched.userId,
                        username = matched.username,
                        fullName = matched.fullName,
                        biography = "",
                        profilePicUrl = matched.profilePicUrl,
                        isVerified = matched.isVerified,
                        isPrivate = matched.isPrivate,
                        followersCount = 0,
                        followingCount = 0,
                        postsCount = 0,
                    )
                }
            }

            // 3. Fallback: scrape public/authenticated profile HTML
            val htmlProfile = safeRunCatching { fetchProfileFromHtml(clean, session) }.getOrNull()
            if (htmlProfile != null && htmlProfile.username.isNotBlank()) {
                return@withContext htmlProfile
            }

            throw (primaryResult.exceptionOrNull() as? InstagramApiException)
                ?: InstagramApiException(404, "@$clean profili topilmadi")
        }

    private suspend fun fetchProfileFromHtml(username: String, session: IgSession?): IgProfile? {
        val encoded = URLEncoder.encode(username, "UTF-8")
        val html = executeRawText("$BASE_URL/$encoded/", session) ?: return null
        if (html.isBlank()) return null

        val id = Regex("\"profilePage_(\\d+)\"").find(html)?.groupValues?.getOrNull(1)
            ?: Regex("\"target_id\"\\s*:\\s*\"(\\d+)\"").find(html)?.groupValues?.getOrNull(1)
            ?: Regex("\"user_id\"\\s*:\\s*\"(\\d+)\"").find(html)?.groupValues?.getOrNull(1)
            ?: ""

        val rawOgTitle = Regex("<meta\\s+property=\"og:title\"\\s+content=\"([^\"]+)\"").find(html)
            ?.groupValues?.getOrNull(1)
            .orEmpty()
        val decodedTitle = decodeHtmlEntities(rawOgTitle)
        val fullName = (if (decodedTitle.contains("(@")) {
            decodedTitle.substringBefore("(@")
        } else {
            decodedTitle.substringBefore("•")
        }).trim()

        val rawPicUrl = Regex("<meta\\s+property=\"og:image\"\\s+content=\"([^\"]+)\"").find(html)
            ?.groupValues?.getOrNull(1)
            .orEmpty()
        val picUrl = decodeHtmlEntities(rawPicUrl)

        val rawDesc = Regex("<meta\\s+(?:property=\"og:description\"|name=\"description\")\\s+content=\"([^\"]+)\"").find(html)
            ?.groupValues?.getOrNull(1)
            .orEmpty()
        val desc = decodeHtmlEntities(rawDesc)

        // Prefer exact JSON counts embedded in HTML when available
        val jsonFollowers = Regex("\"edge_followed_by\"\\s*:\\s*\\{\"count\"\\s*:\\s*(\\d+)\\}").find(html)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("\"follower_count\"\\s*:\\s*(\\d+)").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val jsonFollowing = Regex("\"edge_follow\"\\s*:\\s*\\{\"count\"\\s*:\\s*(\\d+)\\}").find(html)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("\"following_count\"\\s*:\\s*(\\d+)").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val jsonPosts = Regex("\"edge_owner_to_timeline_media\"\\s*:\\s*\\{\"count\"\\s*:\\s*(\\d+)").find(html)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("\"media_count\"\\s*:\\s*(\\d+)").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val followers = jsonFollowers ?: parseMetaCount(desc, "Followers|Подписчиков|obunachi")
        val following = jsonFollowing ?: parseMetaCount(desc, "Following|Подписок|obuna")
        val posts = jsonPosts ?: parseMetaCount(desc, "Posts|Публикаций|post")

        if (id.isBlank() && picUrl.isBlank() && followers == 0 && fullName.isBlank()) {
            return null
        }

        return IgProfile(
            userId = id,
            username = username,
            fullName = fullName.ifBlank { username },
            biography = "",
            profilePicUrl = picUrl,
            isVerified = html.contains("\"is_verified\":true"),
            isPrivate = html.contains("\"is_private\":true"),
            followersCount = followers,
            followingCount = following,
            postsCount = posts,
        )
    }

    private fun decodeHtmlEntities(text: String): String {
        if (text.isBlank()) return ""
        return runCatching {
            HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
        }.getOrDefault(text)
    }

    private fun parseMetaCount(description: String, labelPattern: String): Int {
        val regex = Regex("([\\d.,\\s]+[KMBkmb]?)\\s+(?:$labelPattern)", RegexOption.IGNORE_CASE)
        var raw = regex.find(description)?.groupValues?.getOrNull(1)?.trim() ?: return 0
        raw = raw.replace(" ", "")
        val hasSuffix = raw.lastOrNull()?.lowercaseChar() in setOf('k', 'm', 'b')
        return if (hasSuffix) {
            val suffix = raw.last().lowercaseChar()
            val num = raw.dropLast(1).replace(",", ".").toDoubleOrNull() ?: return 0
            val mult = when (suffix) {
                'k' -> 1_000.0
                'm' -> 1_000_000.0
                'b' -> 1_000_000_000.0
                else -> 1.0
            }
            (num * mult).toInt()
        } else {
            raw.replace(",", "").replace(".", "").toIntOrNull() ?: 0
        }
    }

    private fun parseWebProfileUser(userObj: JSONObject, fallbackUsername: String): IgProfile {
        val picHd = userObj.optString("profile_pic_url_hd", "")
        val picNormal = userObj.optString("profile_pic_url", "")
        return IgProfile(
            userId = userObj.optString("id", "").ifBlank { userObj.optString("pk", "") },
            username = userObj.optString("username", fallbackUsername),
            fullName = userObj.optString("full_name", "").ifBlank { fallbackUsername },
            biography = userObj.optString("biography", ""),
            profilePicUrl = picHd.ifBlank { picNormal },
            isVerified = userObj.optBoolean("is_verified", false),
            isPrivate = userObj.optBoolean("is_private", false),
            followersCount = userObj.optJSONObject("edge_followed_by")?.optInt("count", 0)
                ?: userObj.optInt("follower_count", 0),
            followingCount = userObj.optJSONObject("edge_follow")?.optInt("count", 0)
                ?: userObj.optInt("following_count", 0),
            postsCount = userObj.optJSONObject("edge_owner_to_timeline_media")?.optInt("count", 0)
                ?: userObj.optInt("media_count", 0),
            externalUrl = userObj.optString("external_url", ""),
        )
    }

    suspend fun fetchCurrentAccountUsername(session: IgSession): String? =
        withContext(Dispatchers.IO) {
            safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/accounts/edit/web_form_data/", session)
                json.optJSONObject("form_data")?.optString("username")?.takeIf { it.isNotBlank() }
                    ?: json.optJSONObject("user")?.optString("username")?.takeIf { it.isNotBlank() }
            }.getOrNull()?.let { return@withContext it }

            safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/accounts/current_user/?edit=true", session)
                json.optJSONObject("user")?.optString("username")?.takeIf { it.isNotBlank() }
                    ?: json.optJSONObject("form_data")?.optString("username")?.takeIf { it.isNotBlank() }
            }.getOrNull()?.let { return@withContext it }

            safeRunCatching {
                val html = executeRawText("$BASE_URL/accounts/edit/", session).orEmpty()
                Regex("\"username\"\\s*:\\s*\"([A-Za-z0-9._]+)\"").find(html)
                    ?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            }.getOrNull()?.let { return@withContext it }

            safeRunCatching {
                val html = executeRawText("$BASE_URL/", session).orEmpty()
                val viewerMatch = Regex("\"viewer\"\\s*:\\s*\\{[^}]*\"username\"\\s*:\\s*\"([A-Za-z0-9._]+)\"").find(html)
                    ?: Regex("\"USERNAME\"\\s*:\\s*\"([A-Za-z0-9._]+)\"").find(html)
                    ?: Regex("\"username\"\\s*:\\s*\"([A-Za-z0-9._]+)\"").find(html)
                viewerMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

    suspend fun fetchProfileById(userId: String, session: IgSession): IgProfile =
        withContext(Dispatchers.IO) {
            val mobileAttempt = safeRunCatching {
                val json = executeMobileGet("$MOBILE_BASE_URL/api/v1/users/$userId/info/", session)
                parseMobileUserInfo(json, userId)
            }.getOrNull()
            if (mobileAttempt != null && mobileAttempt.username.isNotBlank()) return@withContext mobileAttempt

            val webAttempt = safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/users/$userId/info/", session)
                parseMobileUserInfo(json, userId)
            }.getOrNull()
            if (webAttempt != null && webAttempt.username.isNotBlank()) return@withContext webAttempt

            if (userId == session.userId) {
                val formJson = safeRunCatching {
                    executeGet("$BASE_URL/api/v1/accounts/edit/web_form_data/", session)
                }.getOrNull()
                val formData = formJson?.optJSONObject("form_data")
                val resolvedName = formData?.optString("username")?.takeIf { it.isNotBlank() }
                    ?: fetchCurrentAccountUsername(session)

                if (!resolvedName.isNullOrBlank()) {
                    val full = safeRunCatching { fetchUserProfile(resolvedName, session) }.getOrNull()
                    if (full != null) {
                        return@withContext full.copy(
                            userId = full.userId.ifBlank { userId },
                            fullName = full.fullName.ifBlank { formData?.optString("first_name").orEmpty() },
                            biography = full.biography.ifBlank { formData?.optString("biography").orEmpty() },
                        )
                    }
                    return@withContext IgProfile(
                        userId = userId,
                        username = resolvedName,
                        fullName = formData?.optString("first_name").orEmpty().ifBlank { resolvedName },
                        biography = formData?.optString("biography").orEmpty(),
                        profilePicUrl = "",
                        isVerified = false,
                        isPrivate = false,
                        followersCount = 0,
                        followingCount = 0,
                        postsCount = 0,
                        externalUrl = formData?.optString("external_url").orEmpty(),
                    )
                }
            }

            throw InstagramApiException(
                404,
                "Instagram profilini yuklab bo'lmadi. Iltimos chiqib brauzer orqali qayta ulaning.",
                isChallengeOrExpired = true,
            )
        }

    private fun parseMobileUserInfo(json: JSONObject, fallbackUserId: String): IgProfile? {
        val userObj = json.optJSONObject("user") ?: return null
        val hdUrl = userObj.optJSONObject("hd_profile_pic_url_info")?.optString("url").orEmpty()
        return IgProfile(
            userId = userObj.optString("pk", fallbackUserId).ifBlank { fallbackUserId },
            username = userObj.optString("username", ""),
            fullName = userObj.optString("full_name", ""),
            biography = userObj.optString("biography", ""),
            profilePicUrl = hdUrl.ifBlank { userObj.optString("profile_pic_url", "") },
            isVerified = userObj.optBoolean("is_verified", false),
            isPrivate = userObj.optBoolean("is_private", false),
            followersCount = userObj.optInt("follower_count", 0),
            followingCount = userObj.optInt("following_count", 0),
            postsCount = userObj.optInt("media_count", 0),
            externalUrl = userObj.optString("external_url", ""),
        )
    }

    suspend fun fetchUserVideos(userId: String, username: String, session: IgSession): List<IgVideoPost> =
        withContext(Dispatchers.IO) {
            val resultMap = LinkedHashMap<String, IgVideoPost>()

            // 1. Web Reels / Clips endpoint
            safeRunCatching {
                val params = mapOf(
                    "target_user_id" to userId,
                    "page_size" to "24",
                    "include_feed_video" to "true",
                )
                val json = executePost("$BASE_URL/api/v1/clips/user/", params, session)
                extractVideosFromItemsArray(json.optJSONArray("items"), resultMap)
            }

            // 1b. Clips endpoint without include_feed_video if empty
            if (resultMap.isEmpty()) {
                safeRunCatching {
                    val params = mapOf(
                        "target_user_id" to userId,
                        "page_size" to "24",
                    )
                    val json = executePost("$BASE_URL/api/v1/clips/user/", params, session)
                    extractVideosFromItemsArray(json.optJSONArray("items"), resultMap)
                }
            }

            // 2. Web User Feed by username (Instagram Web's actual profile feed endpoint)
            if (username.isNotBlank()) {
                safeRunCatching {
                    val encoded = URLEncoder.encode(username, "UTF-8")
                    val json = executeGet("$BASE_URL/api/v1/feed/user/$encoded/username/?count=33", session)
                    extractVideosFromItemsArray(json.optJSONArray("items"), resultMap)
                }
            }

            // 3. Web User Feed by userId
            safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/feed/user/$userId/?count=33", session)
                extractVideosFromItemsArray(json.optJSONArray("items"), resultMap)
            }

            // 4. Mobile Clips & Feed fallback via i.instagram.com
            if (resultMap.isEmpty()) {
                safeRunCatching {
                    val json = executeMobileGet("$MOBILE_BASE_URL/api/v1/feed/user/$userId/?count=33", session)
                    extractVideosFromItemsArray(json.optJSONArray("items"), resultMap)
                }
            }

            // 5. Merge from web_profile_info timeline + felix video edges
            if (username.isNotBlank()) {
                safeRunCatching {
                    val encoded = URLEncoder.encode(username, "UTF-8")
                    val json = executeGet("$BASE_URL/api/v1/users/web_profile_info/?username=$encoded", session)
                    val user = json.optJSONObject("data")?.optJSONObject("user")
                    extractVideosFromTimelineEdges(
                        user?.optJSONObject("edge_owner_to_timeline_media")?.optJSONArray("edges"),
                        resultMap,
                    )
                    extractVideosFromTimelineEdges(
                        user?.optJSONObject("edge_felix_video_timeline")?.optJSONArray("edges"),
                        resultMap,
                    )
                }
            }

            resultMap.values
                .distinctBy { it.shortCode.ifBlank { it.id } }
                .sortedByDescending { it.takenAtEpochSeconds }
        }

    private fun extractVideosFromItemsArray(
        items: JSONArray?,
        resultMap: LinkedHashMap<String, IgVideoPost>,
    ) {
        if (items == null) return
        for (i in 0 until items.length()) {
            val rawItem = items.optJSONObject(i) ?: continue
            val media = rawItem.optJSONObject("media") ?: rawItem
            val mediaType = media.optInt("media_type", 1)
            val productType = media.optString("product_type", "")
            val hasVideo = mediaType == 2 ||
                productType.equals("clips", ignoreCase = true) ||
                productType.equals("igtv", ignoreCase = true) ||
                media.has("video_versions") ||
                media.has("video_dash_manifest") ||
                media.has("clips_metadata") ||
                media.optDouble("video_duration", 0.0) > 0.0

            if (hasVideo) {
                parseFeedVideoItem(media)?.let { post ->
                    if (!resultMap.containsKey(post.id)) {
                        resultMap[post.id] = post
                    }
                }
            } else if (mediaType == 8 || media.has("carousel_media")) {
                // Check carousel slides for video items
                val carousel = media.optJSONArray("carousel_media")
                val caption = media.optJSONObject("caption")?.optString("text").orEmpty()
                val shortCode = media.optString("code", "")
                val likes = media.optLong("like_count", 0L)
                val comments = media.optLong("comment_count", 0L)
                val takenAt = media.optLong("taken_at", 0L)
                if (carousel != null) {
                    for (j in 0 until carousel.length()) {
                        val slide = carousel.optJSONObject(j) ?: continue
                        if (slide.optInt("media_type", 1) == 2 ||
                            slide.has("video_versions") ||
                            slide.optDouble("video_duration", 0.0) > 0.0
                        ) {
                            parseFeedVideoItem(slide)?.let { slideVideo ->
                                val enriched = slideVideo.copy(
                                    shortCode = slideVideo.shortCode.ifBlank { shortCode },
                                    caption = slideVideo.caption.ifBlank { caption },
                                    likeCount = if (slideVideo.likeCount > 0) slideVideo.likeCount else likes,
                                    commentCount = if (slideVideo.commentCount > 0) slideVideo.commentCount else comments,
                                    takenAtEpochSeconds = if (slideVideo.takenAtEpochSeconds > 0) slideVideo.takenAtEpochSeconds else takenAt,
                                )
                                if (!resultMap.containsKey(enriched.id)) {
                                    resultMap[enriched.id] = enriched
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractVideosFromTimelineEdges(
        edges: JSONArray?,
        resultMap: LinkedHashMap<String, IgVideoPost>,
    ) {
        if (edges == null) return
        for (i in 0 until edges.length()) {
            val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
            val isVideo = node.optBoolean("is_video", false) ||
                node.optString("__typename").equals("GraphVideo", ignoreCase = true)
            if (isVideo) {
                val id = node.optString("id", "")
                if (id.isNotBlank() && !resultMap.containsKey(id)) {
                    val captionEdges = node.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
                    val caption = captionEdges?.optJSONObject(0)?.optJSONObject("node")?.optString("text").orEmpty()
                    resultMap[id] = IgVideoPost(
                        id = id,
                        shortCode = node.optString("shortcode", ""),
                        thumbnailUrl = node.optString("thumbnail_src", "").ifBlank { node.optString("display_url", "") },
                        videoUrl = node.optString("video_url", ""),
                        caption = caption,
                        viewCount = node.optLong("video_view_count", 0L),
                        likeCount = node.optJSONObject("edge_liked_by")?.optLong("count", 0L)
                            ?: node.optJSONObject("edge_media_preview_like")?.optLong("count", 0L) ?: 0L,
                        commentCount = node.optJSONObject("edge_media_to_comment")?.optLong("count", 0L) ?: 0L,
                        durationSeconds = node.optDouble("video_duration", 0.0),
                        takenAtEpochSeconds = node.optLong("taken_at_timestamp", 0L),
                    )
                }
            } else {
                // Check carousel children in GraphSidecar
                val sidecarEdges = node.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
                if (sidecarEdges != null) {
                    val parentCaptionEdges = node.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
                    val parentCaption = parentCaptionEdges?.optJSONObject(0)?.optJSONObject("node")?.optString("text").orEmpty()
                    val parentShortCode = node.optString("shortcode", "")
                    val parentLikes = node.optJSONObject("edge_liked_by")?.optLong("count", 0L)
                        ?: node.optJSONObject("edge_media_preview_like")?.optLong("count", 0L) ?: 0L
                    val parentComments = node.optJSONObject("edge_media_to_comment")?.optLong("count", 0L) ?: 0L
                    val parentTakenAt = node.optLong("taken_at_timestamp", 0L)
                    for (j in 0 until sidecarEdges.length()) {
                        val child = sidecarEdges.optJSONObject(j)?.optJSONObject("node") ?: continue
                        val childIsVideo = child.optBoolean("is_video", false) ||
                            child.optString("__typename").equals("GraphVideo", ignoreCase = true)
                        if (childIsVideo) {
                            val cid = child.optString("id", "")
                            if (cid.isNotBlank() && !resultMap.containsKey(cid)) {
                                resultMap[cid] = IgVideoPost(
                                    id = cid,
                                    shortCode = child.optString("shortcode", "").ifBlank { parentShortCode },
                                    thumbnailUrl = child.optString("thumbnail_src", "").ifBlank { child.optString("display_url", "") },
                                    videoUrl = child.optString("video_url", ""),
                                    caption = parentCaption,
                                    viewCount = child.optLong("video_view_count", 0L),
                                    likeCount = parentLikes,
                                    commentCount = parentComments,
                                    durationSeconds = child.optDouble("video_duration", 0.0),
                                    takenAtEpochSeconds = parentTakenAt,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun fetchFollowers(userId: String, maxId: String?, session: IgSession): UsersPage =
        withContext(Dispatchers.IO) {
            for (pageSize in listOf(50, 25)) {
                val urlBuilder = StringBuilder("$BASE_URL/api/v1/friendships/$userId/followers/?count=$pageSize")
                if (!maxId.isNullOrBlank()) {
                    urlBuilder.append("&max_id=").append(URLEncoder.encode(maxId, "UTF-8"))
                }
                val restResult = safeRunCatching {
                    val json = executeGet(urlBuilder.toString(), session)
                    val users = parseUsersArray(json.optJSONArray("users"))
                    val next = json.optString("next_max_id", "").takeIf { it.isNotBlank() && it != "null" }
                    UsersPage(users = users, nextMaxId = next)
                }
                if (restResult.isSuccess) {
                    return@withContext restResult.getOrThrow()
                }
            }

            // Fallback: i.instagram.com mobile friendships/followers
            val mobileResult = safeRunCatching {
                val mobileUrl = StringBuilder("$MOBILE_BASE_URL/api/v1/friendships/$userId/followers/?count=50")
                if (!maxId.isNullOrBlank()) {
                    mobileUrl.append("&max_id=").append(URLEncoder.encode(maxId, "UTF-8"))
                }
                val json = executeMobileGet(mobileUrl.toString(), session)
                val users = parseUsersArray(json.optJSONArray("users"))
                val next = json.optString("next_max_id", "").takeIf { it.isNotBlank() && it != "null" }
                UsersPage(users = users, nextMaxId = next)
            }
            if (mobileResult.isSuccess) {
                return@withContext mobileResult.getOrThrow()
            }

            // Fallback: GraphQL followers query
            val vars = JSONObject().apply {
                put("id", userId)
                put("include_reel", false)
                put("fetch_mutual", true)
                put("first", 50)
                if (!maxId.isNullOrBlank()) put("after", maxId)
            }.toString()
            val encodedVars = URLEncoder.encode(vars, "UTF-8")
            val json = executeGet("$BASE_URL/graphql/query/?query_hash=$GRAPHQL_FOLLOWERS_HASH&variables=$encodedVars", session)
            val edge = json.optJSONObject("data")?.optJSONObject("user")?.optJSONObject("edge_followed_by")
            parseGraphQlUsersEdge(edge)
        }

    suspend fun fetchFollowing(userId: String, maxId: String?, session: IgSession): UsersPage =
        withContext(Dispatchers.IO) {
            for (pageSize in listOf(50, 25)) {
                val urlBuilder = StringBuilder("$BASE_URL/api/v1/friendships/$userId/following/?count=$pageSize")
                if (!maxId.isNullOrBlank()) {
                    urlBuilder.append("&max_id=").append(URLEncoder.encode(maxId, "UTF-8"))
                }
                val restResult = safeRunCatching {
                    val json = executeGet(urlBuilder.toString(), session)
                    val users = parseUsersArray(json.optJSONArray("users"))
                    val next = json.optString("next_max_id", "").takeIf { it.isNotBlank() && it != "null" }
                    UsersPage(users = users, nextMaxId = next)
                }
                if (restResult.isSuccess) {
                    return@withContext restResult.getOrThrow()
                }
            }

            val mobileResult = safeRunCatching {
                val mobileUrl = StringBuilder("$MOBILE_BASE_URL/api/v1/friendships/$userId/following/?count=50")
                if (!maxId.isNullOrBlank()) {
                    mobileUrl.append("&max_id=").append(URLEncoder.encode(maxId, "UTF-8"))
                }
                val json = executeMobileGet(mobileUrl.toString(), session)
                val users = parseUsersArray(json.optJSONArray("users"))
                val next = json.optString("next_max_id", "").takeIf { it.isNotBlank() && it != "null" }
                UsersPage(users = users, nextMaxId = next)
            }
            if (mobileResult.isSuccess) {
                return@withContext mobileResult.getOrThrow()
            }

            val vars = JSONObject().apply {
                put("id", userId)
                put("include_reel", false)
                put("fetch_mutual", true)
                put("first", 50)
                if (!maxId.isNullOrBlank()) put("after", maxId)
            }.toString()
            val encodedVars = URLEncoder.encode(vars, "UTF-8")
            val json = executeGet("$BASE_URL/graphql/query/?query_hash=$GRAPHQL_FOLLOWING_HASH&variables=$encodedVars", session)
            val edge = json.optJSONObject("data")?.optJSONObject("user")?.optJSONObject("edge_follow")
            parseGraphQlUsersEdge(edge)
        }

    private fun parseGraphQlUsersEdge(edge: JSONObject?): UsersPage {
        if (edge == null) throw InstagramApiException(404, "Ro'yxat topilmadi")
        val edges = edge.optJSONArray("edges") ?: JSONArray()
        val list = ArrayList<IgUserItem>(edges.length())
        for (i in 0 until edges.length()) {
            val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
            val id = node.optString("id", "")
            if (id.isBlank()) continue
            list.add(
                IgUserItem(
                    userId = id,
                    username = node.optString("username", ""),
                    fullName = node.optString("full_name", ""),
                    profilePicUrl = node.optString("profile_pic_url", ""),
                    isVerified = node.optBoolean("is_verified", false),
                    isPrivate = node.optBoolean("is_private", false),
                    followedByMe = node.optBoolean("followed_by_viewer", false),
                    outgoingRequest = node.optBoolean("requested_by_viewer", false),
                )
            )
        }
        val pageInfo = edge.optJSONObject("page_info")
        val hasNext = pageInfo?.optBoolean("has_next_page", false) ?: false
        val endCursor = pageInfo?.optString("end_cursor", "").orEmpty().takeIf { hasNext && it.isNotBlank() }
        return UsersPage(users = list, nextMaxId = endCursor)
    }

    suspend fun fetchFriendshipStatus(targetUserId: String, session: IgSession): IgFriendshipStatus =
        withContext(Dispatchers.IO) {
            val webAttempt = safeRunCatching {
                val json = executeGet("$BASE_URL/api/v1/friendships/show/$targetUserId/", session)
                IgFriendshipStatus(
                    following = json.optBoolean("following", false),
                    followedBy = json.optBoolean("followed_by", false),
                    outgoingRequest = json.optBoolean("outgoing_request", false),
                    incomingRequest = json.optBoolean("incoming_request", false),
                )
            }
            if (webAttempt.isSuccess) return@withContext webAttempt.getOrThrow()

            val json = executeMobileGet("$MOBILE_BASE_URL/api/v1/friendships/show/$targetUserId/", session)
            IgFriendshipStatus(
                following = json.optBoolean("following", false),
                followedBy = json.optBoolean("followed_by", false),
                outgoingRequest = json.optBoolean("outgoing_request", false),
                incomingRequest = json.optBoolean("incoming_request", false),
            )
        }

    suspend fun followUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = withContext(Dispatchers.IO) {
        // 1. Instagram Web friendships/create endpoint (matches current Polaris web)
        val webCreate = safeRunCatching {
            executePost(
                "$BASE_URL/api/v1/friendships/create/$targetUserId/",
                mapOf("container_module" to "profile", "user_id" to targetUserId),
                session,
            )
        }
        if (webCreate.isSuccess) {
            return@withContext parseFriendshipMutation(webCreate.getOrThrow(), defaultFollowing = true)
        }
        val firstErr = webCreate.exceptionOrNull() as? InstagramApiException
        if (firstErr != null && firstErr.isRateLimited) throw firstErr

        // 2. Instagram Web v1/web/friendships/follow endpoint
        val webFollow = safeRunCatching {
            executePost(
                "$BASE_URL/api/v1/web/friendships/$targetUserId/follow/",
                mapOf("container_module" to "profile"),
                session,
            )
        }
        if (webFollow.isSuccess) {
            return@withContext parseFriendshipMutation(webFollow.getOrThrow(), defaultFollowing = true)
        }
        val secondErr = webFollow.exceptionOrNull() as? InstagramApiException
        if (secondErr != null && secondErr.isRateLimited) throw secondErr

        // 3. Mobile API i.instagram.com fallback
        val mobileAttempt = safeRunCatching {
            executeMobilePost(
                "$MOBILE_BASE_URL/api/v1/friendships/create/$targetUserId/",
                mapOf("user_id" to targetUserId, "_uid" to session.userId),
                session,
            )
        }
        if (mobileAttempt.isSuccess) {
            return@withContext parseFriendshipMutation(mobileAttempt.getOrThrow(), defaultFollowing = true)
        }
        val thirdErr = mobileAttempt.exceptionOrNull() as? InstagramApiException
        if (thirdErr != null && thirdErr.isRateLimited) throw thirdErr

        // 4. Real WebView DOM fallback: open profile page & click Follow button directly
        if (targetUsername.isNotBlank() && webBridge != null) {
            val domRes = webBridge.performProfileAction(targetUsername, follow = true, session = session)
            if (domRes.success) {
                return@withContext IgFriendshipStatus(
                    following = !domRes.isPrivateRequested,
                    outgoingRequest = domRes.isPrivateRequested,
                )
            }
            if (domRes.isRateLimited) {
                throw InstagramApiException(429, domRes.message, isRateLimited = true)
            }
            if (domRes.isChallenge) {
                throw InstagramApiException(403, domRes.message, isChallengeOrExpired = true)
            }
            if (domRes.message.isNotBlank()) {
                throw InstagramApiException(400, domRes.message)
            }
        }

        val candidates = listOfNotNull(firstErr, secondErr, thirdErr)
        throw (candidates.firstOrNull { it.isChallengeOrExpired }
            ?: candidates.firstOrNull { it.code != 404 }
            ?: candidates.firstOrNull()
            ?: InstagramApiException(400, "Obuna bo'lish amalga oshmadi"))
    }

    suspend fun unfollowUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = withContext(Dispatchers.IO) {
        // 1. Instagram Web friendships/destroy endpoint
        val webDestroy = safeRunCatching {
            executePost(
                "$BASE_URL/api/v1/friendships/destroy/$targetUserId/",
                mapOf("container_module" to "profile", "user_id" to targetUserId),
                session,
            )
        }
        if (webDestroy.isSuccess) {
            return@withContext parseFriendshipMutation(webDestroy.getOrThrow(), defaultFollowing = false)
        }
        val firstErr = webDestroy.exceptionOrNull() as? InstagramApiException
        if (firstErr != null && firstErr.isRateLimited) throw firstErr

        // 2. Instagram Web v1/web/friendships/unfollow endpoint
        val webUnfollow = safeRunCatching {
            executePost(
                "$BASE_URL/api/v1/web/friendships/$targetUserId/unfollow/",
                mapOf("container_module" to "profile"),
                session,
            )
        }
        if (webUnfollow.isSuccess) {
            return@withContext parseFriendshipMutation(webUnfollow.getOrThrow(), defaultFollowing = false)
        }
        val secondErr = webUnfollow.exceptionOrNull() as? InstagramApiException
        if (secondErr != null && secondErr.isRateLimited) throw secondErr

        // 3. Mobile API i.instagram.com fallback
        val mobileAttempt = safeRunCatching {
            executeMobilePost(
                "$MOBILE_BASE_URL/api/v1/friendships/destroy/$targetUserId/",
                mapOf("user_id" to targetUserId, "_uid" to session.userId),
                session,
            )
        }
        if (mobileAttempt.isSuccess) {
            return@withContext parseFriendshipMutation(mobileAttempt.getOrThrow(), defaultFollowing = false)
        }
        val thirdErr = mobileAttempt.exceptionOrNull() as? InstagramApiException
        if (thirdErr != null && thirdErr.isRateLimited) throw thirdErr

        // 4. Real WebView DOM fallback: open profile -> Following -> click Unfollow confirmation
        if (targetUsername.isNotBlank() && webBridge != null) {
            val domRes = webBridge.performProfileAction(targetUsername, follow = false, session = session)
            if (domRes.success) {
                return@withContext IgFriendshipStatus(following = false)
            }
            if (domRes.isRateLimited) {
                throw InstagramApiException(429, domRes.message, isRateLimited = true)
            }
            if (domRes.isChallenge) {
                throw InstagramApiException(403, domRes.message, isChallengeOrExpired = true)
            }
            if (domRes.message.isNotBlank()) {
                throw InstagramApiException(400, domRes.message)
            }
        }

        val candidates = listOfNotNull(firstErr, secondErr, thirdErr)
        throw (candidates.firstOrNull { it.isChallengeOrExpired }
            ?: candidates.firstOrNull { it.code != 404 }
            ?: candidates.firstOrNull()
            ?: InstagramApiException(400, "Obunani uzish amalga oshmadi"))
    }

    private fun parseFriendshipMutation(json: JSONObject, defaultFollowing: Boolean): IgFriendshipStatus {
        val statusObj = json.optJSONObject("friendship_status")
        val resultStr = json.optString("result", "")
        val following = when {
            statusObj != null -> statusObj.optBoolean("following", defaultFollowing)
            resultStr.equals("requested", ignoreCase = true) -> false
            resultStr.equals("following", ignoreCase = true) -> true
            else -> defaultFollowing
        }
        val outgoing = when {
            statusObj != null -> statusObj.optBoolean("outgoing_request", false)
            resultStr.equals("requested", ignoreCase = true) -> true
            else -> false
        }
        return IgFriendshipStatus(
            following = following,
            followedBy = statusObj?.optBoolean("followed_by", false) ?: false,
            outgoingRequest = outgoing,
            incomingRequest = statusObj?.optBoolean("incoming_request", false) ?: false,
        )
    }

    suspend fun searchUsers(query: String, session: IgSession): List<IgUserItem> =
        withContext(Dispatchers.IO) {
            val clean = query.trim().removePrefix("@")
            if (clean.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val json = executeGet(
                "$BASE_URL/api/v1/web/search/topsearch/?context=blended&query=$encoded&include_reel=false",
                session,
            )
            val usersArr = json.optJSONArray("users") ?: return@withContext emptyList()
            val out = ArrayList<IgUserItem>(usersArr.length())
            for (i in 0 until usersArr.length()) {
                val u = usersArr.optJSONObject(i)?.optJSONObject("user") ?: continue
                val id = u.optString("pk", "").ifBlank { u.optString("id", "") }
                if (id.isNotBlank()) {
                    out.add(
                        IgUserItem(
                            userId = id,
                            username = u.optString("username", ""),
                            fullName = u.optString("full_name", ""),
                            profilePicUrl = u.optString("profile_pic_url", ""),
                            isVerified = u.optBoolean("is_verified", false),
                            isPrivate = u.optBoolean("is_private", false),
                        )
                    )
                }
            }
            out
        }

    private fun parseUsersArray(arr: JSONArray?): List<IgUserItem> {
        if (arr == null) return emptyList()
        val list = ArrayList<IgUserItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("pk", "").ifBlank { obj.optString("id", "") }
            if (id.isBlank()) continue
            val fs = obj.optJSONObject("friendship_status")
            list.add(
                IgUserItem(
                    userId = id,
                    username = obj.optString("username", ""),
                    fullName = obj.optString("full_name", ""),
                    profilePicUrl = obj.optString("profile_pic_url", ""),
                    isVerified = obj.optBoolean("is_verified", false),
                    isPrivate = obj.optBoolean("is_private", false),
                    followedByMe = fs?.optBoolean("following", false) ?: false,
                    followsMe = fs?.optBoolean("followed_by", false) ?: false,
                    outgoingRequest = fs?.optBoolean("outgoing_request", false) ?: false,
                )
            )
        }
        return list
    }

    private fun parseFeedVideoItem(media: JSONObject): IgVideoPost? {
        val id = media.optString("pk", "").ifBlank { media.optString("id", "") }
        if (id.isBlank()) return null

        val imageCandidates = media.optJSONObject("image_versions2")?.optJSONArray("candidates")
            ?: media.optJSONObject("cover_media")?.optJSONObject("image_versions2")?.optJSONArray("candidates")
        val thumbUrl = imageCandidates?.optJSONObject(0)?.optString("url").orEmpty()
        val videoVersions = media.optJSONArray("video_versions")
        val videoUrl = videoVersions?.optJSONObject(0)?.optString("url").orEmpty()
        val caption = media.optJSONObject("caption")?.optString("text").orEmpty()

        val playCount = media.optLong("play_count", 0L)
        val igPlayCount = media.optLong("ig_play_count", 0L)
        val viewCount = media.optLong("view_count", 0L)
        val fbPlayCount = media.optLong("fb_play_count", 0L)
        val resolvedViews = maxOf(playCount, igPlayCount, viewCount, fbPlayCount)

        return IgVideoPost(
            id = id,
            shortCode = media.optString("code", ""),
            thumbnailUrl = thumbUrl,
            videoUrl = videoUrl,
            caption = caption,
            viewCount = resolvedViews,
            likeCount = media.optLong("like_count", 0L),
            commentCount = media.optLong("comment_count", 0L),
            durationSeconds = media.optDouble("video_duration", 0.0),
            takenAtEpochSeconds = media.optLong("taken_at", 0L),
        )
    }

    private suspend fun executeRawText(url: String, session: IgSession?): String? {
        if (session != null && webBridge != null) {
            val resp = webBridge.request(
                url = url,
                method = "GET",
                csrfFallback = session.csrfToken,
                session = session,
                isXhr = false,
            )
            if (resp.statusCode in 200..299 && resp.body.isNotBlank()) {
                return resp.body
            }
        }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
        if (session != null) {
            val cookieHeader = buildCookieHeader(session)
            if (cookieHeader.isNotBlank()) builder.header("Cookie", cookieHeader)
        }
        return runCatching {
            client.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private suspend fun executeGet(url: String, session: IgSession?): JSONObject {
        if (session != null && webBridge != null) {
            val bridgeAttempt = safeRunCatching {
                executeViaWebBridge(url, "GET", emptyMap(), session)
            }
            if (bridgeAttempt.isSuccess) return bridgeAttempt.getOrThrow()
            val err = bridgeAttempt.exceptionOrNull() as? InstagramApiException
            if (err != null && err.isRateLimited) throw err
        }

        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-IG-App-ID", IG_APP_ID)
            .header("X-ASBD-ID", ASBD_ID)
            .header("X-IG-WWW-Claim", "0")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Referer", "$BASE_URL/")
            .get()

        if (session != null) {
            val cookieHeader = buildCookieHeader(session)
            if (cookieHeader.isNotBlank()) builder.header("Cookie", cookieHeader)
            if (session.csrfToken.isNotBlank()) builder.header("X-CSRFToken", session.csrfToken)
        }

        return executeAndParse(builder.build())
    }

    private suspend fun executePost(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject {
        if (webBridge != null) {
            val bridgeAttempt = safeRunCatching {
                executeViaWebBridge(url, "POST", formParams, session)
            }
            if (bridgeAttempt.isSuccess) return bridgeAttempt.getOrThrow()
            val err = bridgeAttempt.exceptionOrNull() as? InstagramApiException
            if (err != null && err.isRateLimited) throw err
        }

        val formBuilder = FormBody.Builder()
        formParams.forEach { (k, v) -> formBuilder.add(k, v) }
        val cookieHeader = buildCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-IG-App-ID", IG_APP_ID)
            .header("X-ASBD-ID", ASBD_ID)
            .header("X-IG-WWW-Claim", "0")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-CSRFToken", readLiveCsrf(session))
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Referer", "$BASE_URL/")
            .header("Origin", BASE_URL)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
            }
            .post(formBuilder.build())
            .build()

        return executeAndParse(req)
    }

    private fun executeMobileGet(url: String, session: IgSession): JSONObject {
        val cookieHeader = buildCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_IG_UA)
            .header("Accept", "*/*")
            .header("X-IG-App-ID", MOBILE_IG_APP_ID)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                val csrf = readLiveCsrf(session)
                if (csrf.isNotBlank()) header("X-CSRFToken", csrf)
            }
            .get()
            .build()
        return executeAndParse(req)
    }

    private fun executeMobilePost(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject {
        val formBuilder = FormBody.Builder()
        formParams.forEach { (k, v) -> formBuilder.add(k, v) }
        val cookieHeader = buildCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_IG_UA)
            .header("Accept", "*/*")
            .header("X-IG-App-ID", MOBILE_IG_APP_ID)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                val csrf = readLiveCsrf(session)
                if (csrf.isNotBlank()) header("X-CSRFToken", csrf)
            }
            .post(formBuilder.build())
            .build()
        return executeAndParse(req)
    }

    private suspend fun executeViaWebBridge(
        url: String,
        method: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject {
        val bridge = webBridge ?: throw InstagramApiException(500, "Brauzer ko'prigi mavjud emas")
        val resp = bridge.request(url, method, formParams, session.csrfToken, session = session, isXhr = true)
        if (!resp.error.isNullOrBlank()) {
            throw InstagramApiException(resp.statusCode, "Tarmoq xatoligi: ${resp.error}")
        }
        return parseJsonOrThrow(resp.statusCode, resp.body)
    }

    private fun readLiveCsrf(session: IgSession): String {
        val live = runCatching {
            val raw = android.webkit.CookieManager.getInstance().getCookie("https://www.instagram.com").orEmpty()
            SessionStorage.parseCookieString(raw)["csrftoken"]
        }.getOrNull()
        return live?.takeIf { it.isNotBlank() } ?: session.csrfToken
    }

    private fun buildCookieHeader(session: IgSession): String {
        val map = LinkedHashMap<String, String>()
        map.putAll(SessionStorage.parseCookieString(session.cookiesRaw))
        runCatching {
            val live = android.webkit.CookieManager.getInstance().getCookie("https://www.instagram.com").orEmpty()
            map.putAll(SessionStorage.parseCookieString(live))
        }
        if (session.sessionId.isNotBlank()) map["sessionid"] = session.sessionId
        if (session.userId.isNotBlank()) map["ds_user_id"] = session.userId
        if (session.csrfToken.isNotBlank() && !map.containsKey("csrftoken")) {
            map["csrftoken"] = session.csrfToken
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun syncCookiesToWebView(cookies: Map<String, String>) {
        if (cookies.isEmpty()) return
        runCatching {
            val manager = android.webkit.CookieManager.getInstance()
            manager.setAcceptCookie(true)
            cookies.forEach { (k, v) ->
                manager.setCookie("https://www.instagram.com", "$k=$v; Path=/; Domain=.instagram.com")
            }
            manager.flush()
        }
    }

    private fun executeAndParse(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            return parseJsonOrThrow(resp.code, raw)
        }
    }

    private fun extractCheckpointUrl(json: JSONObject?): String? {
        if (json == null) return null
        val direct = json.optString("checkpoint_url", "").ifBlank {
            json.optJSONObject("challenge")?.optString("url", "").orEmpty()
        }.trim()
        if (direct.isBlank()) return null
        return when {
            direct.startsWith("http") && !direct.contains("applink.instagram.com") -> direct
            direct.startsWith("/") -> "$BASE_URL$direct"
            else -> null
        }
    }

    private fun parseJsonOrThrow(code: Int, rawBody: String): JSONObject {
        val cleaned = stripJsonPrefix(rawBody)
        val json = runCatching { JSONObject(cleaned) }.getOrNull()
        val checkpointUrl = extractCheckpointUrl(json)

        if (code == 429) {
            throw InstagramApiException(
                code = 429,
                message = "Instagram so'rovlar limitiga yetdi (429). Biroz kuting.",
                isRateLimited = true,
            )
        }
        if (code == 401 || json?.optBoolean("require_login", false) == true) {
            throw InstagramApiException(
                code = code,
                message = json?.optString("message").orEmpty()
                    .ifBlank { "Sessiya tugagan yoki tekshiruv kerak. Qaytadan ulaning." },
                isChallengeOrExpired = true,
                checkpointUrl = checkpointUrl,
            )
        }
        if (code == 403) {
            val rawMsg = json?.optString("message").orEmpty().ifBlank { rawBody.take(180) }
            val isCsrf = rawMsg.contains("csrf", ignoreCase = true)
            throw InstagramApiException(
                code = 403,
                message = if (isCsrf) {
                    "CSRF token yangilanishi talab qilinadi"
                } else {
                    rawMsg.ifBlank { "Sessiya tugagan yoki tekshiruv kerak. Qaytadan ulaning." }
                },
                isChallengeOrExpired = !isCsrf,
                checkpointUrl = checkpointUrl,
            )
        }
        val statusStr = json?.optString("status", "").orEmpty()
        val isFailBody = statusStr.equals("fail", ignoreCase = true) ||
            json?.optBoolean("spam", false) == true
        if (code !in 200..299 || isFailBody) {
            val msg = json?.optString("message").orEmpty().ifBlank {
                if (code !in 200..299) "Server xatoligi ($code)" else "Instagram amalni rad etdi"
            }
            val feedbackTitle = json?.optString("feedback_title").orEmpty()
            val feedbackMsg = json?.optString("feedback_message").orEmpty()
            val fullMsg = listOf(msg, feedbackTitle, feedbackMsg)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" — ")
            val isChallenge = !checkpointUrl.isNullOrBlank() ||
                fullMsg.contains("checkpoint", ignoreCase = true) ||
                fullMsg.contains("challenge", ignoreCase = true) ||
                fullMsg.contains("login_required", ignoreCase = true) ||
                fullMsg.contains("user_has_logged_out", ignoreCase = true)
            val isSpamOrWait = json?.optBoolean("spam", false) == true ||
                fullMsg.contains("wait", ignoreCase = true) ||
                fullMsg.contains("try again later", ignoreCase = true) ||
                fullMsg.contains("feedback_required", ignoreCase = true) ||
                fullMsg.contains("limit", ignoreCase = true)
            throw InstagramApiException(
                code = code,
                message = when {
                    isChallenge -> "Instagram xavfsizlik tekshiruvini so'ramoqda. Brauzerda tasdiqlang."
                    isSpamOrWait -> "Instagram vaqtinchalik cheklov qo'ydi ($code). Bir necha daqiqa kuting."
                    else -> fullMsg
                },
                isRateLimited = code == 429 || isSpamOrWait,
                isChallengeOrExpired = isChallenge,
                checkpointUrl = checkpointUrl,
            )
        }
        if (json == null) {
            val trimmed = rawBody.trimStart()
            if (trimmed.startsWith("<") && (trimmed.contains("login", ignoreCase = true) || trimmed.contains("challenge", ignoreCase = true))) {
                throw InstagramApiException(
                    code = code,
                    message = "Instagram sessiyani tasdiqlashni so'ramoqda. Qayta ulaning.",
                    isChallengeOrExpired = true,
                )
            }
            throw InstagramApiException(code, "Instagram javobini o'qib bo'lmadi ($code)")
        }
        return json
    }

    private val statelessCookiesByUser = ConcurrentHashMap<String, MutableMap<String, String>>()

    // --- Multi-Account Stateless Media / Like / Comment / Follow Endpoints ---

    suspend fun resolveMediaFromUrl(rawUrl: String, fallbackSession: IgSession?): IgMediaTarget =
        withContext(Dispatchers.IO) {
            val shortCode = InstagramUrlParser.extractShortCode(rawUrl)
                ?: throw InstagramApiException(400, "Instagram video havolasini to'g'ri kiriting")
            val computedMediaId = InstagramUrlParser.shortcodeToMediaId(shortCode)
                ?: throw InstagramApiException(400, "Video kodini aniqlab bo'lmadi")

            var resolvedMediaId = computedMediaId
            var thumbnailUrl = ""
            var videoUrl = ""
            var caption = ""
            var ownerUsername = ""

            // 1. Try Media Info API if session available
            if (fallbackSession != null) {
                safeRunCatching {
                    val json = executeStatelessGet(
                        "$BASE_URL/api/v1/media/$computedMediaId/info/",
                        fallbackSession,
                    )
                    val item = json.optJSONArray("items")?.optJSONObject(0)
                    if (item != null) {
                        resolvedMediaId = item.optString("pk", computedMediaId).ifBlank { computedMediaId }
                        val candidates = item.optJSONObject("image_versions2")?.optJSONArray("candidates")
                            ?: item.optJSONObject("cover_media")?.optJSONObject("image_versions2")?.optJSONArray("candidates")
                        thumbnailUrl = candidates?.optJSONObject(0)?.optString("url").orEmpty()
                        videoUrl = item.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url").orEmpty()
                        caption = item.optJSONObject("caption")?.optString("text").orEmpty()
                        ownerUsername = item.optJSONObject("user")?.optString("username").orEmpty()
                    }
                }
            }

            // 2. Fallback: public/authenticated post HTML scraping (og:image, og:description, media_id)
            if (thumbnailUrl.isBlank()) {
                val postUrl = "$BASE_URL/p/$shortCode/"
                val html = safeRunCatching {
                    executeStatelessRawText(postUrl, fallbackSession)
                }.getOrNull().orEmpty()
                if (html.isNotBlank()) {
                    val ogImg = Regex("<meta\\s+(?:property|name)=\"og:image\"\\s+content=\"([^\"]+)\"")
                        .find(html)?.groupValues?.getOrNull(1).orEmpty()
                    if (ogImg.isNotBlank()) thumbnailUrl = decodeHtmlEntities(ogImg)

                    val ogVideo = Regex("<meta\\s+(?:property|name)=\"og:video\"\\s+content=\"([^\"]+)\"")
                        .find(html)?.groupValues?.getOrNull(1).orEmpty()
                    if (videoUrl.isBlank() && ogVideo.isNotBlank()) videoUrl = decodeHtmlEntities(ogVideo)

                    val htmlMediaId = Regex("\"media_id\"\\s*:\\s*\"(\\d+)\"").find(html)?.groupValues?.getOrNull(1)
                        ?: Regex("instagram://media\\?id=(\\d+)").find(html)?.groupValues?.getOrNull(1)
                    if (!htmlMediaId.isNullOrBlank()) resolvedMediaId = htmlMediaId

                    val ogTitle = Regex("<meta\\s+(?:property|name)=\"og:title\"\\s+content=\"([^\"]+)\"")
                        .find(html)?.groupValues?.getOrNull(1).orEmpty()
                    if (caption.isBlank() && ogTitle.isNotBlank()) caption = decodeHtmlEntities(ogTitle)

                    val userMatch = Regex("\"@?([A-Za-z0-9._]{2,30})\"\\s*(?:on Instagram|Instagramda)").find(caption)
                        ?.groupValues?.getOrNull(1)
                        ?: Regex("\"owner\"\\s*:\\s*\\{[^}]*\"username\"\\s*:\\s*\"([A-Za-z0-9._]+)\"").find(html)
                            ?.groupValues?.getOrNull(1)
                    if (ownerUsername.isBlank() && !userMatch.isNullOrBlank()) {
                        ownerUsername = userMatch
                    }
                }
            }

            // 3. Fallback: Instagram oEmbed API for thumbnail/author if still missing
            if (thumbnailUrl.isBlank()) {
                safeRunCatching {
                    val encoded = URLEncoder.encode("$BASE_URL/reel/$shortCode/", "UTF-8")
                    val req = Request.Builder()
                        .url("$BASE_URL/api/v1/oembed/?url=$encoded")
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()
                    statelessClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string().orEmpty())
                            if (thumbnailUrl.isBlank()) thumbnailUrl = json.optString("thumbnail_url", "")
                            if (ownerUsername.isBlank()) ownerUsername = json.optString("author_name", "")
                            if (caption.isBlank()) caption = json.optString("title", "")
                            val rawId = json.optString("media_id", "").substringBefore("_")
                            if (rawId.all { it.isDigit() } && rawId.isNotBlank()) {
                                resolvedMediaId = rawId
                            }
                        }
                    }
                }
            }

            IgMediaTarget(
                mediaId = resolvedMediaId,
                shortCode = shortCode,
                thumbnailUrl = thumbnailUrl,
                videoUrl = videoUrl,
                caption = caption,
                ownerUsername = ownerUsername,
            )
        }

    /**
     * Checks if pooled account already liked the media; if not, views media info (adds view) & likes it.
     * Returns true if newly liked, false if already liked before.
     */
    suspend fun likeMediaStateless(
        mediaId: String,
        shortCode: String,
        pooledSession: IgSession,
    ): Boolean = withContext(Dispatchers.IO) {
        // Check best-effort if already liked + trigger natural media view/info hit
        val infoCheck = safeRunCatching {
            val info = executeStatelessGet("$BASE_URL/api/v1/media/$mediaId/info/", pooledSession)
            val item = info.optJSONArray("items")?.optJSONObject(0)
            item?.optBoolean("has_liked", false) ?: false
        }
        val infoErr = infoCheck.exceptionOrNull() as? InstagramApiException
        if (infoErr != null && infoErr.code == 401) throw infoErr
        if (infoCheck.getOrNull() == true) {
            return@withContext false
        }

        // Simulate watching the reel/post page briefly so a video view is also recorded
        if (shortCode.isNotBlank()) {
            safeRunCatching {
                executeStatelessRawText("$BASE_URL/reel/$shortCode/", pooledSession)
            }
        }

        val webAttempt = safeRunCatching {
            executeStatelessPostWithCsrfRetry(
                url = "$BASE_URL/api/v1/web/likes/$mediaId/like/",
                formParams = emptyMap(),
                session = pooledSession,
                referer = if (shortCode.isNotBlank()) "$BASE_URL/reel/$shortCode/" else "$BASE_URL/",
            )
        }
        if (webAttempt.isSuccess) return@withContext true
        val webErr = webAttempt.exceptionOrNull() as? InstagramApiException
        if (webErr != null && (webErr.isChallengeOrExpired || webErr.isRateLimited)) throw webErr

        val freshCsrf = buildStatelessCookieHeader(pooledSession).second
        val mobileAttempt = safeRunCatching {
            executeStatelessMobilePostWithCsrfRetry(
                url = "$MOBILE_BASE_URL/api/v1/media/$mediaId/like/",
                formParams = buildMap {
                    put("media_id", mediaId)
                    put("_uid", pooledSession.userId)
                    if (freshCsrf.isNotBlank()) put("_csrftoken", freshCsrf)
                },
                session = pooledSession,
            )
        }
        if (mobileAttempt.isSuccess) return@withContext true

        // Fallback via live WebView bridge if pooledSession is the active WebView session
        if (isMatchingActiveWebViewUser(pooledSession)) {
            val bridgeAttempt = safeRunCatching {
                executeViaWebBridgePost(
                    "$BASE_URL/api/v1/web/likes/$mediaId/like/",
                    emptyMap(),
                    pooledSession,
                )
            }
            if (bridgeAttempt.isSuccess) return@withContext true
        }

        val mobErr = mobileAttempt.exceptionOrNull() as? InstagramApiException
        throw (mobErr ?: webErr ?: InstagramApiException(400, "Like bosish amalga oshmadi"))
    }

    suspend fun unlikeMediaStateless(
        mediaId: String,
        shortCode: String,
        pooledSession: IgSession,
    ) = withContext(Dispatchers.IO) {
        val webAttempt = safeRunCatching {
            executeStatelessPostWithCsrfRetry(
                url = "$BASE_URL/api/v1/web/likes/$mediaId/unlike/",
                formParams = emptyMap(),
                session = pooledSession,
                referer = if (shortCode.isNotBlank()) "$BASE_URL/reel/$shortCode/" else "$BASE_URL/",
            )
        }
        if (webAttempt.isSuccess) return@withContext

        val freshCsrf = buildStatelessCookieHeader(pooledSession).second
        val mobAttempt = safeRunCatching {
            executeStatelessMobilePostWithCsrfRetry(
                url = "$MOBILE_BASE_URL/api/v1/media/$mediaId/unlike/",
                formParams = buildMap {
                    put("media_id", mediaId)
                    put("_uid", pooledSession.userId)
                    if (freshCsrf.isNotBlank()) put("_csrftoken", freshCsrf)
                },
                session = pooledSession,
            )
        }
        if (mobAttempt.isSuccess) return@withContext

        if (isMatchingActiveWebViewUser(pooledSession)) {
            executeViaWebBridgePost(
                "$BASE_URL/api/v1/web/likes/$mediaId/unlike/",
                emptyMap(),
                pooledSession,
            )
        } else {
            mobAttempt.getOrThrow()
        }
    }

    suspend fun commentOnMediaStateless(
        mediaId: String,
        shortCode: String,
        commentText: String,
        pooledSession: IgSession,
    ) = withContext(Dispatchers.IO) {
        val cleanText = commentText.trim()
        if (cleanText.isBlank()) throw InstagramApiException(400, "Izoh matni bo'sh")

        val referer = if (shortCode.isNotBlank()) "$BASE_URL/reel/$shortCode/" else "$BASE_URL/"
        val webAttempt = safeRunCatching {
            executeStatelessPostWithCsrfRetry(
                url = "$BASE_URL/api/v1/web/comments/$mediaId/add/",
                formParams = mapOf("comment_text" to cleanText),
                session = pooledSession,
                referer = referer,
            )
        }
        if (webAttempt.isSuccess) return@withContext
        val webErr = webAttempt.exceptionOrNull() as? InstagramApiException
        if (webErr != null && (webErr.isChallengeOrExpired || webErr.isRateLimited)) throw webErr

        val freshCsrf = buildStatelessCookieHeader(pooledSession).second
        val mobileAttempt = safeRunCatching {
            executeStatelessMobilePostWithCsrfRetry(
                url = "$MOBILE_BASE_URL/api/v1/media/$mediaId/comment/",
                formParams = buildMap {
                    put("comment_text", cleanText)
                    put("idempotence_token", java.util.UUID.randomUUID().toString())
                    put("container_module", "comments_v2_feed_timeline")
                    put("_uid", pooledSession.userId)
                    if (freshCsrf.isNotBlank()) put("_csrftoken", freshCsrf)
                },
                session = pooledSession,
            )
        }
        if (mobileAttempt.isSuccess) return@withContext

        // Fallback via live WebView bridge if pooledSession is the active WebView session
        if (isMatchingActiveWebViewUser(pooledSession)) {
            val bridgeAttempt = safeRunCatching {
                executeViaWebBridgePost(
                    "$BASE_URL/api/v1/web/comments/$mediaId/add/",
                    mapOf("comment_text" to cleanText),
                    pooledSession,
                )
            }
            if (bridgeAttempt.isSuccess) return@withContext
        }

        val mobErr = mobileAttempt.exceptionOrNull() as? InstagramApiException
        throw (mobErr ?: webErr ?: InstagramApiException(400, "Izoh yuborishda xatolik"))
    }

    suspend fun checkFriendshipStateless(
        targetUserId: String,
        pooledSession: IgSession,
    ): IgFriendshipStatus = withContext(Dispatchers.IO) {
        val webAttempt = safeRunCatching {
            val json = executeStatelessGet("$BASE_URL/api/v1/friendships/show/$targetUserId/", pooledSession)
            IgFriendshipStatus(
                following = json.optBoolean("following", false),
                followedBy = json.optBoolean("followed_by", false),
                outgoingRequest = json.optBoolean("outgoing_request", false),
                incomingRequest = json.optBoolean("incoming_request", false),
            )
        }
        if (webAttempt.isSuccess) return@withContext webAttempt.getOrThrow()
        val webErr = webAttempt.exceptionOrNull() as? InstagramApiException
        if (webErr != null && webErr.isChallengeOrExpired) throw webErr

        val json = executeStatelessMobileGet(
            "$MOBILE_BASE_URL/api/v1/friendships/show/$targetUserId/",
            pooledSession,
        )
        IgFriendshipStatus(
            following = json.optBoolean("following", false),
            followedBy = json.optBoolean("followed_by", false),
            outgoingRequest = json.optBoolean("outgoing_request", false),
            incomingRequest = json.optBoolean("incoming_request", false),
        )
    }

    suspend fun followUserStateless(
        targetUserId: String,
        pooledSession: IgSession,
    ): IgFriendshipStatus = withContext(Dispatchers.IO) {
        val webCreate = safeRunCatching {
            executeStatelessPostWithCsrfRetry(
                url = "$BASE_URL/api/v1/friendships/create/$targetUserId/",
                formParams = mapOf("container_module" to "profile", "user_id" to targetUserId),
                session = pooledSession,
            )
        }
        if (webCreate.isSuccess) {
            return@withContext parseFriendshipMutation(webCreate.getOrThrow(), defaultFollowing = true)
        }
        val err1 = webCreate.exceptionOrNull() as? InstagramApiException
        if (err1 != null && (err1.isRateLimited || err1.isChallengeOrExpired)) throw err1

        val webFollow = safeRunCatching {
            executeStatelessPostWithCsrfRetry(
                url = "$BASE_URL/api/v1/web/friendships/$targetUserId/follow/",
                formParams = mapOf("container_module" to "profile"),
                session = pooledSession,
            )
        }
        if (webFollow.isSuccess) {
            return@withContext parseFriendshipMutation(webFollow.getOrThrow(), defaultFollowing = true)
        }
        val err2 = webFollow.exceptionOrNull() as? InstagramApiException
        if (err2 != null && (err2.isRateLimited || err2.isChallengeOrExpired)) throw err2

        val freshCsrf = buildStatelessCookieHeader(pooledSession).second
        val mobileAttempt = safeRunCatching {
            executeStatelessMobilePostWithCsrfRetry(
                url = "$MOBILE_BASE_URL/api/v1/friendships/create/$targetUserId/",
                formParams = buildMap {
                    put("user_id", targetUserId)
                    put("_uid", pooledSession.userId)
                    if (freshCsrf.isNotBlank()) put("_csrftoken", freshCsrf)
                },
                session = pooledSession,
            )
        }
        if (mobileAttempt.isSuccess) {
            return@withContext parseFriendshipMutation(mobileAttempt.getOrThrow(), defaultFollowing = true)
        }

        if (isMatchingActiveWebViewUser(pooledSession)) {
            val bridgeAttempt = safeRunCatching {
                executeViaWebBridgePost(
                    "$BASE_URL/api/v1/friendships/create/$targetUserId/",
                    mapOf("container_module" to "profile", "user_id" to targetUserId),
                    pooledSession,
                )
            }
            if (bridgeAttempt.isSuccess) {
                return@withContext parseFriendshipMutation(bridgeAttempt.getOrThrow(), defaultFollowing = true)
            }
        }

        val err3 = mobileAttempt.exceptionOrNull() as? InstagramApiException
        throw (err3 ?: err2 ?: err1 ?: InstagramApiException(400, "Obuna bo'lish amalga oshmadi"))
    }

    private fun isMatchingActiveWebViewUser(session: IgSession): Boolean {
        if (webBridge == null) return false
        val activeWebUserId = runCatching { SessionStorage.extractSessionFromWebViewCookies()?.userId }.getOrNull()
        return activeWebUserId != null && activeWebUserId == session.userId
    }

    private suspend fun executeViaWebBridgePost(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject = executeViaWebBridge(
        url = url,
        method = "POST",
        formParams = formParams,
        session = session.copy(csrfToken = readLiveCsrf(session)),
    )

    private fun captureStatelessSetCookies(userId: String, headers: List<String>) {
        if (userId.isBlank() || headers.isEmpty()) return
        val map = statelessCookiesByUser.getOrPut(userId) { ConcurrentHashMap() }
        for (raw in headers) {
            val pair = raw.substringBefore(";").trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val name = pair.substring(0, eq).trim()
                val value = pair.substring(eq + 1).trim()
                if (name.isNotBlank() && value.isNotBlank() && value != "\"\"") {
                    map[name] = value
                }
            }
        }
    }

    private fun buildStatelessCookieHeader(session: IgSession): Pair<String, String> {
        val map = LinkedHashMap<String, String>()
        map.putAll(SessionStorage.parseCookieString(session.cookiesRaw))
        statelessCookiesByUser[session.userId]?.let { cached ->
            map.putAll(cached)
        }
        if (session.sessionId.isNotBlank()) map["sessionid"] = session.sessionId
        if (session.userId.isNotBlank()) map["ds_user_id"] = session.userId
        val csrf = map["csrftoken"]?.takeIf { it.isNotBlank() } ?: session.csrfToken
        if (csrf.isNotBlank()) map["csrftoken"] = csrf
        val header = map.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return header to csrf
    }

    private fun bootstrapStatelessCsrf(session: IgSession): String {
        val (cookieHeader, _) = buildStatelessCookieHeader(session)
        // 1. Try shared_data endpoint
        runCatching {
            val req = Request.Builder()
                .url("$BASE_URL/api/v1/web/data/shared_data/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "*/*")
                .header("X-IG-App-ID", IG_APP_ID)
                .apply {
                    if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                }
                .get()
                .build()
            statelessClient.newCall(req).execute().use { resp ->
                captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
                val body = resp.body?.string().orEmpty()
                val fromJson = Regex("\"csrf_token\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.getOrNull(1)
                if (!fromJson.isNullOrBlank()) {
                    statelessCookiesByUser.getOrPut(session.userId) { ConcurrentHashMap() }["csrftoken"] = fromJson
                }
            }
        }
        val firstCsrf = statelessCookiesByUser[session.userId]?.get("csrftoken").orEmpty()
        if (firstCsrf.isNotBlank()) return firstCsrf

        // 2. Try Instagram homepage HTML
        val updatedCookie = buildStatelessCookieHeader(session).first
        runCatching {
            val req = Request.Builder()
                .url("$BASE_URL/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .apply {
                    if (updatedCookie.isNotBlank()) header("Cookie", updatedCookie)
                }
                .get()
                .build()
            statelessClient.newCall(req).execute().use { resp ->
                captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
                val html = resp.body?.string().orEmpty()
                val fromHtml = Regex("\"csrf_token\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                if (!fromHtml.isNullOrBlank()) {
                    statelessCookiesByUser.getOrPut(session.userId) { ConcurrentHashMap() }["csrftoken"] = fromHtml
                }
            }
        }
        return statelessCookiesByUser[session.userId]?.get("csrftoken").orEmpty()
    }

    private fun executeStatelessRawText(url: String, session: IgSession?): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
        if (session != null) {
            val (cookieHeader, _) = buildStatelessCookieHeader(session)
            if (cookieHeader.isNotBlank()) builder.header("Cookie", cookieHeader)
        }
        return runCatching {
            statelessClient.newCall(builder.build()).execute().use { resp ->
                if (session != null) {
                    captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
                }
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun executeStatelessGet(url: String, session: IgSession): JSONObject {
        val (cookieHeader, csrf) = buildStatelessCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-IG-App-ID", IG_APP_ID)
            .header("X-ASBD-ID", ASBD_ID)
            .header("X-IG-WWW-Claim", "0")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "$BASE_URL/")
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                if (csrf.isNotBlank()) header("X-CSRFToken", csrf)
            }
            .get()
            .build()
        statelessClient.newCall(req).execute().use { resp ->
            captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
            val raw = resp.body?.string().orEmpty()
            return parseJsonOrThrow(resp.code, raw)
        }
    }

    private fun executeStatelessPostWithCsrfRetry(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
        referer: String = "$BASE_URL/",
    ): JSONObject {
        if (buildStatelessCookieHeader(session).second.isBlank()) {
            bootstrapStatelessCsrf(session)
        }
        return try {
            executeStatelessPost(url, formParams, session, referer)
        } catch (e: InstagramApiException) {
            if (e.code == 403 && !e.isChallengeOrExpired) {
                bootstrapStatelessCsrf(session)
                executeStatelessPost(url, formParams, session, referer)
            } else {
                throw e
            }
        }
    }

    private fun executeStatelessPost(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
        referer: String = "$BASE_URL/",
    ): JSONObject {
        val formBuilder = FormBody.Builder()
        formParams.forEach { (k, v) -> formBuilder.add(k, v) }
        val (cookieHeader, csrf) = buildStatelessCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-IG-App-ID", IG_APP_ID)
            .header("X-ASBD-ID", ASBD_ID)
            .header("X-IG-WWW-Claim", "0")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-CSRFToken", csrf)
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Referer", referer)
            .header("Origin", BASE_URL)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
            }
            .post(formBuilder.build())
            .build()
        statelessClient.newCall(req).execute().use { resp ->
            captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
            val raw = resp.body?.string().orEmpty()
            return parseJsonOrThrow(resp.code, raw)
        }
    }

    private fun executeStatelessMobileGet(url: String, session: IgSession): JSONObject {
        val (cookieHeader, csrf) = buildStatelessCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_IG_UA)
            .header("Accept", "*/*")
            .header("X-IG-App-ID", MOBILE_IG_APP_ID)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                if (csrf.isNotBlank()) header("X-CSRFToken", csrf)
            }
            .get()
            .build()
        statelessClient.newCall(req).execute().use { resp ->
            captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
            val raw = resp.body?.string().orEmpty()
            return parseJsonOrThrow(resp.code, raw)
        }
    }

    private fun executeStatelessMobilePostWithCsrfRetry(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject {
        if (buildStatelessCookieHeader(session).second.isBlank()) {
            bootstrapStatelessCsrf(session)
        }
        return try {
            executeStatelessMobilePost(url, formParams, session)
        } catch (e: InstagramApiException) {
            if (e.code == 403 && !e.isChallengeOrExpired) {
                val freshCsrf = bootstrapStatelessCsrf(session)
                val updated = formParams.toMutableMap().apply {
                    if (freshCsrf.isNotBlank() && containsKey("_csrftoken")) {
                        put("_csrftoken", freshCsrf)
                    }
                }
                executeStatelessMobilePost(url, updated, session)
            } else {
                throw e
            }
        }
    }

    private fun executeStatelessMobilePost(
        url: String,
        formParams: Map<String, String>,
        session: IgSession,
    ): JSONObject {
        val formBuilder = FormBody.Builder()
        formParams.forEach { (k, v) -> formBuilder.add(k, v) }
        val (cookieHeader, csrf) = buildStatelessCookieHeader(session)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_IG_UA)
            .header("Accept", "*/*")
            .header("X-IG-App-ID", MOBILE_IG_APP_ID)
            .apply {
                if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                if (csrf.isNotBlank()) header("X-CSRFToken", csrf)
            }
            .post(formBuilder.build())
            .build()
        statelessClient.newCall(req).execute().use { resp ->
            captureStatelessSetCookies(session.userId, resp.headers("Set-Cookie"))
            val raw = resp.body?.string().orEmpty()
            return parseJsonOrThrow(resp.code, raw)
        }
    }

    private fun stripJsonPrefix(raw: String): String {
        val trimmed = raw.trimStart()
        return if (trimmed.startsWith("for (;;);")) {
            trimmed.removePrefix("for (;;);").trimStart()
        } else {
            trimmed
        }
    }
}
