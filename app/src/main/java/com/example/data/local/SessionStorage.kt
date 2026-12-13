package com.example.data.local

import android.content.Context
import android.webkit.CookieManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.IgSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.net.URLDecoder

private val Context.sessionDataStore by preferencesDataStore(name = "ig_session_prefs")

class SessionStorage(private val context: Context) {

    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val USERNAME = stringPreferencesKey("username")
        val SESSION_ID = stringPreferencesKey("session_id")
        val CSRF_TOKEN = stringPreferencesKey("csrf_token")
        val COOKIES_RAW = stringPreferencesKey("cookies_raw")
        val DEVICE_ID = stringPreferencesKey("device_id")
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.sessionDataStore.data.map { it[Keys.DEVICE_ID].orEmpty() }.first()
        if (existing.isNotBlank()) return existing
        val generated = "dev_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.DEVICE_ID] = generated
        }
        return generated
    }

    val sessionFlow: Flow<IgSession?> = context.sessionDataStore.data.map { prefs ->
        val userId = prefs[Keys.USER_ID].orEmpty()
        val sessionId = prefs[Keys.SESSION_ID].orEmpty()
        if (userId.isBlank() || sessionId.isBlank()) {
            null
        } else {
            IgSession(
                userId = userId,
                username = prefs[Keys.USERNAME].orEmpty(),
                sessionId = sessionId,
                csrfToken = prefs[Keys.CSRF_TOKEN].orEmpty(),
                cookiesRaw = prefs[Keys.COOKIES_RAW].orEmpty(),
            )
        }
    }

    suspend fun getCurrentSession(): IgSession? = sessionFlow.first()

    suspend fun saveSession(session: IgSession) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.USERNAME] = session.username
            prefs[Keys.SESSION_ID] = session.sessionId
            prefs[Keys.CSRF_TOKEN] = session.csrfToken
            prefs[Keys.COOKIES_RAW] = session.cookiesRaw
        }
    }

    suspend fun saveCachedBalance(userId: String, balanceSom: Long) {
        if (userId.isBlank()) return
        context.sessionDataStore.edit { prefs ->
            prefs[androidx.datastore.preferences.core.longPreferencesKey("balance_$userId")] = balanceSom
        }
    }

    suspend fun getCachedBalance(userId: String): Long {
        if (userId.isBlank()) return 0L
        return context.sessionDataStore.data.map { prefs ->
            prefs[androidx.datastore.preferences.core.longPreferencesKey("balance_$userId")] ?: 0L
        }.first()
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.SESSION_ID)
            prefs.remove(Keys.CSRF_TOKEN)
            prefs.remove(Keys.COOKIES_RAW)
        }
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    companion object {
        fun parseCookieString(rawCookie: String): Map<String, String> {
            if (rawCookie.isBlank()) return emptyMap()
            return rawCookie.split(";")
                .mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null
                    else {
                        val k = part.substring(0, idx).trim()
                        val v = part.substring(idx + 1).trim()
                        if (k.isNotEmpty()) k to v else null
                    }
                }
                .toMap()
        }

        fun extractSessionFromWebViewCookies(usernameHint: String = ""): IgSession? {
            val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
            val urls = listOf(
                "https://www.instagram.com",
                "https://instagram.com",
                "https://m.instagram.com",
            )
            val merged = LinkedHashMap<String, String>()
            for (u in urls) {
                val raw = manager.getCookie(u).orEmpty()
                merged.putAll(parseCookieString(raw))
            }

            val sessionId = merged["sessionid"].orEmpty()
            if (sessionId.isBlank()) return null

            val dsUserId = merged["ds_user_id"].orEmpty().ifBlank {
                runCatching {
                    URLDecoder.decode(sessionId, "UTF-8").substringBefore(":").takeIf { id ->
                        id.isNotBlank() && id.all { it.isDigit() }
                    }.orEmpty()
                }.getOrDefault("")
            }
            if (dsUserId.isBlank()) return null

            val csrfToken = merged["csrftoken"].orEmpty()
            val mergedRaw = merged.entries.joinToString("; ") { "${it.key}=${it.value}" }

            return IgSession(
                userId = dsUserId,
                username = usernameHint,
                sessionId = sessionId,
                csrfToken = csrfToken,
                cookiesRaw = mergedRaw,
            )
        }
    }
}
