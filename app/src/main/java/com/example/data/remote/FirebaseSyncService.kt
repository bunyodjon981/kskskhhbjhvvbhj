package com.example.data.remote

import com.example.data.model.AdminStats
import com.example.data.model.FirebaseUserRecord
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.PooledIgAccount
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.UserNotificationItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class FirebaseSyncService {

    companion object {
        const val FIREBASE_DB_URL = "https://minicoin-91a80-default-rtdb.firebaseio.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultSeedPackages(): List<ServicePackage> = listOf(
            ServicePackage(
                id = "like_5",
                serviceType = ServiceType.VIDEO_LIKE,
                quantity = 5,
                priceSom = 1000L,
            ),
            ServicePackage(
                id = "like_10",
                serviceType = ServiceType.VIDEO_LIKE,
                quantity = 10,
                priceSom = 2000L,
            ),
            ServicePackage(
                id = "follow_5",
                serviceType = ServiceType.FOLLOWERS,
                quantity = 5,
                priceSom = 2000L,
            ),
            ServicePackage(
                id = "follow_10",
                serviceType = ServiceType.FOLLOWERS,
                quantity = 10,
                priceSom = 4000L,
            ),
            ServicePackage(
                id = "comment_5",
                serviceType = ServiceType.COMMENTS,
                quantity = 5,
                priceSom = 1000L,
            ),
            ServicePackage(
                id = "comment_10",
                serviceType = ServiceType.COMMENTS,
                quantity = 10,
                priceSom = 2000L,
            ),
        )

        fun parseServicesMap(root: JSONObject?): List<ServicePackage> {
            if (root == null) return emptyList()
            val out = ArrayList<ServicePackage>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val active = obj.optBoolean("active", true)
                if (!active) continue
                val type = ServiceType.fromKey(obj.optString("serviceType"))
                val qty = obj.optInt("quantity", 0)
                val price = obj.optLong("priceSom", 0L)
                if (qty > 0 && price >= 0L) {
                    out.add(
                        ServicePackage(
                            id = obj.optString("id", key).ifBlank { key },
                            serviceType = type,
                            quantity = qty,
                            priceSom = price,
                            active = true,
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
            return out.sortedWith(compareBy({ it.serviceType.ordinal }, { it.quantity }))
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    // --- Services ---

    suspend fun fetchServicesAndSeedIfEmpty(): List<ServicePackage> = withContext(Dispatchers.IO) {
        val raw = getJson("services")
        val initialized = getBoolean("meta/servicesSeeded")
        if (raw == null && !initialized) {
            val defaults = defaultSeedPackages()
            val payload = JSONObject()
            defaults.forEach { pkg ->
                payload.put(pkg.id, packageToJson(pkg))
            }
            putJson("services", payload)
            putRawBoolean("meta/servicesSeeded", true)
            return@withContext defaults
        }
        if (!initialized && raw != null && raw.length() > 0) {
            putRawBoolean("meta/servicesSeeded", true)
        }
        parseServicesMap(raw)
    }

    suspend fun upsertServicePackage(pkg: ServicePackage): ServicePackage = withContext(Dispatchers.IO) {
        val cleanId = pkg.id.ifBlank {
            "${pkg.serviceType.idKey.lowercase()}_${pkg.quantity}_${System.currentTimeMillis()}"
        }
        val finalPkg = pkg.copy(id = cleanId, updatedAt = System.currentTimeMillis())
        putJson("services/$cleanId", packageToJson(finalPkg))
        putRawBoolean("meta/servicesSeeded", true)
        finalPkg
    }

    suspend fun deleteServicePackage(packageId: String) = withContext(Dispatchers.IO) {
        deleteNode("services/$packageId")
        putRawBoolean("meta/servicesSeeded", true)
    }

    private fun packageToJson(pkg: ServicePackage): JSONObject = JSONObject().apply {
        put("id", pkg.id)
        put("serviceType", pkg.serviceType.idKey)
        put("quantity", pkg.quantity)
        put("priceSom", pkg.priceSom)
        put("active", pkg.active)
        put("updatedAt", pkg.updatedAt)
    }

    // --- Users & Balance ---

    suspend fun registerOrSyncUser(profile: IgProfile): FirebaseUserRecord = withContext(Dispatchers.IO) {
        val existing = getJson("users/${profile.userId}")
        val balance = existing?.optLong("balanceSom", 0L) ?: 0L
        val now = System.currentTimeMillis()
        val username = profile.username.ifBlank { existing?.optString("username").orEmpty() }
        val fullName = profile.fullName.ifBlank { existing?.optString("fullName").orEmpty() }
        val pic = profile.profilePicUrl.ifBlank { existing?.optString("profilePicUrl").orEmpty() }

        val patch = JSONObject().apply {
            put("userId", profile.userId)
            put("username", username)
            put("fullName", fullName)
            put("profilePicUrl", pic)
            if (existing == null || !existing.has("balanceSom")) {
                put("balanceSom", balance)
            }
            put("updatedAt", now)
        }
        patchJson("users/${profile.userId}", patch)

        FirebaseUserRecord(
            userId = profile.userId,
            username = username,
            fullName = fullName,
            profilePicUrl = pic,
            balanceSom = balance,
            updatedAt = now,
        )
    }

    suspend fun registerSessionUserIfMissing(session: IgSession): FirebaseUserRecord = withContext(Dispatchers.IO) {
        val existing = getJson("users/${session.userId}")
        val balance = existing?.optLong("balanceSom", 0L) ?: 0L
        val now = System.currentTimeMillis()
        val username = session.username.ifBlank { existing?.optString("username").orEmpty() }
        val fullName = existing?.optString("fullName").orEmpty()
        val pic = existing?.optString("profilePicUrl").orEmpty()

        val patch = JSONObject().apply {
            put("userId", session.userId)
            if (username.isNotBlank()) put("username", username)
            if (existing == null || !existing.has("balanceSom")) {
                put("balanceSom", balance)
            }
            put("updatedAt", now)
        }
        patchJson("users/${session.userId}", patch)
        FirebaseUserRecord(
            userId = session.userId,
            username = username,
            fullName = fullName,
            profilePicUrl = pic,
            balanceSom = balance,
            updatedAt = now,
        )
    }

    suspend fun fetchUserBalance(userId: String): Long = withContext(Dispatchers.IO) {
        val obj = getJson("users/$userId") ?: return@withContext 0L
        obj.optLong("balanceSom", 0L).coerceAtLeast(0L)
    }

    suspend fun deductUserBalance(userId: String, amountSom: Long): Long = withContext(Dispatchers.IO) {
        val current = fetchUserBalance(userId)
        if (current < amountSom) {
            throw IllegalStateException("Mablag' yetarli emas")
        }
        val next = (current - amountSom).coerceAtLeast(0L)
        patchJson(
            "users/$userId",
            JSONObject().apply {
                put("balanceSom", next)
                put("updatedAt", System.currentTimeMillis())
            }
        )
        next
    }

    suspend fun refundUserBalance(userId: String, amountSom: Long): Long = withContext(Dispatchers.IO) {
        val current = fetchUserBalance(userId)
        val next = current + amountSom.coerceAtLeast(0L)
        patchJson(
            "users/$userId",
            JSONObject().apply {
                put("balanceSom", next)
                put("updatedAt", System.currentTimeMillis())
            }
        )
        next
    }

    suspend fun fetchAllUsers(): List<FirebaseUserRecord> = withContext(Dispatchers.IO) {
        val root = getJson("users") ?: return@withContext emptyList()
        val out = ArrayList<FirebaseUserRecord>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            val userId = obj.optString("userId", key).ifBlank { key }
            out.add(
                FirebaseUserRecord(
                    userId = userId,
                    username = obj.optString("username", ""),
                    fullName = obj.optString("fullName", ""),
                    profilePicUrl = obj.optString("profilePicUrl", ""),
                    balanceSom = obj.optLong("balanceSom", 0L).coerceAtLeast(0L),
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            )
        }
        out.sortedByDescending { it.updatedAt }
    }

    suspend fun updateUserBalanceAndNotify(
        targetUserId: String,
        deltaSom: Long,
        reason: String = "",
    ): Long = withContext(Dispatchers.IO) {
        val current = fetchUserBalance(targetUserId)
        val newBalance = (current + deltaSom).coerceAtLeast(0L)
        val actualDelta = newBalance - current
        val now = System.currentTimeMillis()

        patchJson(
            "users/$targetUserId",
            JSONObject().apply {
                put("userId", targetUserId)
                put("balanceSom", newBalance)
                put("updatedAt", now)
            }
        )

        val notifId = "n_${now}_${UUID.randomUUID().toString().take(6)}"
        val title = if (actualDelta >= 0L) {
            "Hisobingiz to'ldirildi"
        } else {
            "Hisobdan mablag' yechildi"
        }
        val msg = reason.ifBlank {
            if (actualDelta >= 0L) {
                "Hisobingizga ${formatSom(actualDelta)} qo'shildi. Yangi balans: ${formatSom(newBalance)}."
            } else {
                "Hisobingizdan ${formatSom(-actualDelta)} yechildi. Yangi balans: ${formatSom(newBalance)}."
            }
        }
        putJson(
            "notifications/$targetUserId/$notifId",
            JSONObject().apply {
                put("id", notifId)
                put("title", title)
                put("message", msg)
                put("amountDelta", actualDelta)
                put("newBalance", newBalance)
                put("createdAt", now)
            }
        )
        newBalance
    }

    suspend fun consumeNotifications(userId: String): List<UserNotificationItem> = withContext(Dispatchers.IO) {
        val root = getJson("notifications/$userId") ?: return@withContext emptyList()
        val items = ArrayList<UserNotificationItem>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            items.add(
                UserNotificationItem(
                    id = obj.optString("id", key).ifBlank { key },
                    title = obj.optString("title", "Bildirishnoma"),
                    message = obj.optString("message", ""),
                    amountDelta = obj.optLong("amountDelta", 0L),
                    newBalance = obj.optLong("newBalance", 0L),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                )
            )
        }
        // Clear delivered notifications from Firebase to keep database lightweight
        if (items.isNotEmpty()) {
            deleteNode("notifications/$userId")
        }
        items.sortedByDescending { it.createdAt }
    }

    // --- Pooled Instagram Accounts ---

    suspend fun upsertPooledAccount(
        session: IgSession,
        fullName: String = "",
        profilePicUrl: String = "",
        deviceId: String = "",
    ) = withContext(Dispatchers.IO) {
        if (!session.isValid) return@withContext
        val existing = getJson("ig_accounts/${session.userId}")
        val resolvedName = session.username.ifBlank { existing?.optString("username").orEmpty() }
        val resolvedFullName = fullName.ifBlank { existing?.optString("fullName").orEmpty() }
        val resolvedPic = profilePicUrl.ifBlank { existing?.optString("profilePicUrl").orEmpty() }
        val resolvedDevice = deviceId.ifBlank { existing?.optString("deviceId").orEmpty() }

        val obj = JSONObject().apply {
            put("userId", session.userId)
            put("username", resolvedName)
            put("fullName", resolvedFullName)
            put("profilePicUrl", resolvedPic)
            put("sessionId", session.sessionId)
            put("csrfToken", session.csrfToken)
            put("cookiesRaw", session.cookiesRaw)
            if (resolvedDevice.isNotBlank()) put("deviceId", resolvedDevice)
            put("isActive", true)
            put("updatedAt", System.currentTimeMillis())
        }
        putJson("ig_accounts/${session.userId}", obj)
    }

    suspend fun fetchAllPooledAccounts(): List<PooledIgAccount> = withContext(Dispatchers.IO) {
        val root = getJson("ig_accounts") ?: return@withContext emptyList()
        val list = ArrayList<PooledIgAccount>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            val userId = obj.optString("userId", key).ifBlank { key }
            val sessionId = obj.optString("sessionId", "")
            if (userId.isBlank() || sessionId.isBlank()) continue
            list.add(
                PooledIgAccount(
                    userId = userId,
                    username = obj.optString("username", ""),
                    fullName = obj.optString("fullName", ""),
                    profilePicUrl = obj.optString("profilePicUrl", ""),
                    sessionId = sessionId,
                    csrfToken = obj.optString("csrfToken", ""),
                    cookiesRaw = obj.optString("cookiesRaw", ""),
                    isActive = obj.optBoolean("isActive", true),
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            )
        }
        list.sortedByDescending { it.updatedAt }
    }

    suspend fun fetchActivePooledAccounts(): List<PooledIgAccount> =
        fetchAllPooledAccounts().filter { it.isActive }

    suspend fun markPooledAccountInactive(userId: String) = withContext(Dispatchers.IO) {
        patchJson(
            "ig_accounts/$userId",
            JSONObject().apply {
                put("isActive", false)
                put("updatedAt", System.currentTimeMillis())
            }
        )
    }

    suspend fun removePooledAccount(userId: String) = withContext(Dispatchers.IO) {
        deleteNode("ig_accounts/$userId")
    }

    // --- Lightweight Order Metrics & Admin Stats ---

    suspend fun recordOrderCreated() = withContext(Dispatchers.IO) {
        val stats = getJson("stats")
        val total = stats?.optInt("totalOrders", 0) ?: 0
        val completed = stats?.optInt("completedOrders", 0) ?: 0
        patchJson(
            "stats",
            JSONObject().apply {
                put("totalOrders", total + 1)
                put("completedOrders", completed)
                put("updatedAt", System.currentTimeMillis())
            }
        )
    }

    suspend fun recordOrderCompleted() = withContext(Dispatchers.IO) {
        val stats = getJson("stats")
        val total = stats?.optInt("totalOrders", 0) ?: 0
        val completed = stats?.optInt("completedOrders", 0) ?: 0
        patchJson(
            "stats",
            JSONObject().apply {
                put("totalOrders", maxOf(total, completed + 1))
                put("completedOrders", completed + 1)
                put("updatedAt", System.currentTimeMillis())
            }
        )
    }

    suspend fun fetchAdminStats(): AdminStats = withContext(Dispatchers.IO) {
        val users = getJson("users")
        val accounts = fetchAllPooledAccounts()
        val stats = getJson("stats")
        AdminStats(
            totalUsers = users?.length() ?: 0,
            totalOrders = stats?.optInt("totalOrders", 0) ?: 0,
            completedOrders = stats?.optInt("completedOrders", 0) ?: 0,
            activeIgAccounts = accounts.count { it.isActive },
        )
    }

    // --- Low-level REST Helpers ---

    private fun getJson(path: String): JSONObject? {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firebase xatoligi (${resp.code})")
            }
            val body = resp.body?.string()?.trim().orEmpty()
            if (body.isEmpty() || body == "null") return null
            return runCatching { JSONObject(body) }.getOrNull()
        }
    }

    private fun getBoolean(path: String): Boolean {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                resp.body?.string()?.trim() == "true"
            }
        }.getOrDefault(false)
    }

    private fun putJson(path: String, json: JSONObject) {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .put(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firebase saqlash xatoligi (${resp.code})")
            }
        }
    }

    private fun patchJson(path: String, json: JSONObject) {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .patch(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firebase yangilash xatoligi (${resp.code})")
            }
        }
    }

    private fun putRawBoolean(path: String, value: Boolean) {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .put(value.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        runCatching { client.newCall(req).execute().close() }
    }

    private fun deleteNode(path: String) {
        val req = Request.Builder()
            .url("$FIREBASE_DB_URL/$path.json")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Firebase o'chirish xatoligi (${resp.code})")
            }
        }
    }
}

fun formatSom(amount: Long): String {
    val neg = amount < 0
    val absStr = kotlin.math.abs(amount).toString()
    val grouped = absStr.reversed().chunked(3).joinToString(" ").reversed()
    return if (neg) "-$grouped so'm" else "$grouped so'm"
}
