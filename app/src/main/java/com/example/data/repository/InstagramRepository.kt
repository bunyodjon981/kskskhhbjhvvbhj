package com.example.data.repository

import com.example.data.local.ActionLogEntity
import com.example.data.local.AnalyticsSnapshotEntity
import com.example.data.local.AppDao
import com.example.data.local.FollowCooldownEntity
import com.example.data.local.ProtectedProfileEntity
import com.example.data.local.SavedAccountEntity
import com.example.data.local.ServicePackageEntity
import com.example.data.local.SessionStorage
import com.example.data.local.UserNotificationEntity
import com.example.data.model.AccountAnalytics
import com.example.data.model.AdminStats
import com.example.data.model.FirebaseUserRecord
import com.example.data.model.IgFriendshipStatus
import com.example.data.model.IgMediaTarget
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.IgUserItem
import com.example.data.model.IgVideoPost
import com.example.data.model.LoginResult
import com.example.data.model.PooledIgAccount
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.UserNotificationItem
import com.example.data.model.UsersPage
import com.example.data.remote.FirebaseSyncService
import com.example.data.remote.InstagramApiClient
import com.example.util.safeRunCatching
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class InstagramRepository(
    private val api: InstagramApiClient,
    private val sessionStorage: SessionStorage,
    private val dao: AppDao,
    private val firebase: FirebaseSyncService = FirebaseSyncService(),
) {
    val sessionFlow: Flow<IgSession?> = sessionStorage.sessionFlow

    val savedAccountsFlow: Flow<List<SavedAccountEntity>> = dao.observeSavedAccounts()

    val protectedProfilesFlow: Flow<List<ProtectedProfileEntity>> = dao.observeProtectedProfiles()

    val protectedIdsFlow: Flow<Set<String>> = dao.observeProtectedIds().map { it.toSet() }

    val cachedServicesFlow: Flow<List<ServicePackage>> = dao.observeCachedServices().map { list ->
        list.map {
            ServicePackage(
                id = it.id,
                serviceType = ServiceType.fromKey(it.serviceType),
                quantity = it.quantity,
                priceSom = it.priceSom,
                active = true,
                updatedAt = it.updatedAt,
            )
        }
    }

    fun observeNotifications(userId: String): Flow<List<UserNotificationEntity>> =
        dao.observeNotifications(userId)

    fun observeActionLogs(ownerUserId: String): Flow<List<ActionLogEntity>> =
        dao.observeRecentLogs(ownerUserId)

    fun observeCompletedActionCount(ownerUserId: String): Flow<Int> =
        dao.observeCompletedActionCount(ownerUserId)

    suspend fun getCompletedActionCount(ownerUserId: String): Int =
        dao.getCompletedActionCount(ownerUserId)

    fun observeAnalyticsSnapshots(ownerUserId: String): Flow<List<AnalyticsSnapshotEntity>> =
        dao.observeAnalyticsSnapshots(ownerUserId)

    suspend fun getCurrentSession(): IgSession? = sessionStorage.getCurrentSession()

    suspend fun login(username: String, password: String): LoginResult {
        val result = api.loginWithCredentials(username, password)
        if (result is LoginResult.Success) {
            api.refreshBridgeSessionContext()
            val resolvedSession = resolveSessionUsername(result.session)
            sessionStorage.saveSession(resolvedSession)
            saveAccountEntry(resolvedSession)
            return LoginResult.Success(resolvedSession)
        }
        return result
    }

    suspend fun loginForPoolOnly(username: String, password: String): LoginResult {
        val result = api.loginWithCredentials(username, password)
        if (result is LoginResult.Success) {
            val resolvedSession = resolveSessionUsername(result.session)
            api.resetSessionState()
            return LoginResult.Success(resolvedSession)
        }
        return result
    }

    suspend fun saveWebViewSession(rawSession: IgSession): IgSession {
        api.refreshBridgeSessionContext()
        val resolved = resolveSessionUsername(rawSession)
        sessionStorage.saveSession(resolved)
        saveAccountEntry(resolved)
        return resolved
    }

    suspend fun saveAccountEntry(
        session: IgSession,
        fullName: String = "",
        profilePicUrl: String = "",
    ) {
        if (!session.isValid) return
        val existing = dao.getSavedAccountById(session.userId)
        dao.upsertSavedAccount(
            SavedAccountEntity(
                userId = session.userId,
                username = session.username.ifBlank { existing?.username.orEmpty() },
                fullName = fullName.ifBlank { existing?.fullName.orEmpty() },
                profilePicUrl = profilePicUrl.ifBlank { existing?.profilePicUrl.orEmpty() },
                sessionId = session.sessionId,
                csrfToken = session.csrfToken,
                cookiesRaw = session.cookiesRaw,
                lastUsedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun switchToAccount(account: SavedAccountEntity): IgSession {
        val session = IgSession(
            userId = account.userId,
            username = account.username,
            sessionId = account.sessionId,
            csrfToken = account.csrfToken,
            cookiesRaw = account.cookiesRaw,
        )
        api.applySessionCookies(session)
        sessionStorage.saveSession(session)
        dao.upsertSavedAccount(account.copy(lastUsedAt = System.currentTimeMillis()))
        return session
    }

    suspend fun deleteSavedAccount(userId: String) {
        dao.deleteSavedAccount(userId)
    }

    suspend fun prepareForNewAccountLogin() {
        api.resetSessionState()
    }

    suspend fun restoreSessionCookies(session: IgSession) {
        if (session.isValid) {
            api.applySessionCookies(session)
        }
    }

    private suspend fun resolveSessionUsername(session: IgSession): IgSession {
        if (session.username.isNotBlank()) return session
        val fromProfile = safeRunCatching { api.fetchProfileById(session.userId, session).username }.getOrNull()
        val resolvedUsername = fromProfile?.takeIf { it.isNotBlank() }
            ?: api.fetchCurrentAccountUsername(session).orEmpty()
        return if (resolvedUsername.isNotBlank()) {
            session.copy(username = resolvedUsername)
        } else {
            session
        }
    }

    suspend fun logout() {
        sessionStorage.clearSession()
        api.resetSessionState()
    }

    suspend fun fetchOwnProfile(session: IgSession): IgProfile {
        val activeSession = if (session.username.isBlank()) {
            val resolved = resolveSessionUsername(session)
            if (resolved.username.isNotBlank()) {
                sessionStorage.saveSession(resolved)
            }
            resolved
        } else {
            session
        }
        val liveById = safeRunCatching { api.fetchProfileById(activeSession.userId, activeSession) }.getOrNull()
        if (liveById != null && liveById.username.isNotBlank()) {
            return liveById
        }
        return if (activeSession.username.isNotBlank()) {
            api.fetchUserProfile(activeSession.username, activeSession)
        } else {
            api.fetchProfileById(activeSession.userId, activeSession)
        }
    }

    suspend fun fetchTargetProfile(input: String, session: IgSession?): IgProfile =
        api.fetchUserProfile(input, session)

    suspend fun fetchAllFollowersUpToLimit(
        userId: String,
        session: IgSession,
        maxPages: Int = 30,
    ): UsersPage {
        val collected = ArrayList<IgUserItem>()
        var cursor: String? = null
        var pages = 0
        do {
            val prevCursor = cursor
            val page = api.fetchFollowers(userId, cursor, session)
            collected.addAll(page.users)
            cursor = page.nextMaxId
            pages++
            if (page.users.isEmpty() || cursor == prevCursor) break
        } while (!cursor.isNullOrBlank() && pages < maxPages)
        return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
    }

    suspend fun fetchFollowersPage(userId: String, maxId: String?, session: IgSession): UsersPage =
        api.fetchFollowers(userId, maxId, session)

    suspend fun fetchAllFollowingUpToLimit(
        userId: String,
        session: IgSession,
        maxPages: Int = 30,
    ): UsersPage {
        val collected = ArrayList<IgUserItem>()
        var cursor: String? = null
        var pages = 0
        do {
            val prevCursor = cursor
            val page = api.fetchFollowing(userId, cursor, session)
            collected.addAll(page.users)
            cursor = page.nextMaxId
            pages++
            if (page.users.isEmpty() || cursor == prevCursor) break
        } while (!cursor.isNullOrBlank() && pages < maxPages)
        return UsersPage(users = collected.distinctBy { it.userId }, nextMaxId = cursor)
    }

    suspend fun fetchFollowingPage(userId: String, maxId: String?, session: IgSession): UsersPage =
        api.fetchFollowing(userId, maxId, session)

    suspend fun fetchVideos(userId: String, username: String, session: IgSession): List<IgVideoPost> =
        api.fetchUserVideos(userId, username, session)

    suspend fun fetchFriendshipStatus(targetUserId: String, session: IgSession): IgFriendshipStatus =
        api.fetchFriendshipStatus(targetUserId, session)

    suspend fun followUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = api.followUser(targetUserId, session, targetUsername)

    suspend fun unfollowUser(
        targetUserId: String,
        session: IgSession,
        targetUsername: String = "",
    ): IgFriendshipStatus = api.unfollowUser(targetUserId, session, targetUsername)

    suspend fun searchUsers(query: String, session: IgSession): List<IgUserItem> =
        api.searchUsers(query, session)

    suspend fun checkFollowsTargetAccount(targetUsername: String, session: IgSession): Boolean {
        if (session.username.equals(targetUsername, ignoreCase = true)) return true
        val targetProfile = api.fetchUserProfile(targetUsername, session)
        if (targetProfile.userId == session.userId) return true
        val status = api.fetchFriendshipStatus(targetProfile.userId, session)
        return status.following || status.outgoingRequest
    }

    suspend fun followTargetAccountByUsername(
        targetUsername: String,
        session: IgSession,
    ): IgFriendshipStatus {
        val targetProfile = api.fetchUserProfile(targetUsername, session)
        return api.followUser(
            targetUserId = targetProfile.userId,
            session = session,
            targetUsername = targetProfile.username.ifBlank { targetUsername },
        )
    }

    suspend fun toggleProtectedProfile(user: IgUserItem, protect: Boolean) {
        if (protect) {
            dao.upsertProtectedProfile(
                ProtectedProfileEntity(
                    userId = user.userId,
                    username = user.username,
                    fullName = user.fullName,
                    profilePicUrl = user.profilePicUrl,
                    isVerified = user.isVerified,
                )
            )
        } else {
            dao.removeProtectedProfile(user.userId)
        }
    }

    suspend fun logAction(
        ownerUserId: String,
        targetUserId: String,
        targetUsername: String,
        targetAvatarUrl: String,
        actionType: String,
        note: String,
    ) {
        dao.insertActionLog(
            ActionLogEntity(
                ownerUserId = ownerUserId,
                targetUserId = targetUserId,
                targetUsername = targetUsername,
                targetAvatarUrl = targetAvatarUrl,
                actionType = actionType,
                note = note,
            )
        )
    }

    suspend fun recordAnalyticsSnapshot(profile: IgProfile, analytics: AccountAnalytics) {
        dao.insertSnapshot(
            AnalyticsSnapshotEntity(
                ownerUserId = profile.userId,
                followersCount = profile.followersCount,
                followingCount = profile.followingCount,
                postsCount = profile.postsCount,
                engagementRate = analytics.engagementRatePercent,
            )
        )
    }

    fun computeAnalytics(
        profile: IgProfile,
        followers: List<IgUserItem>,
        following: List<IgUserItem>,
        videos: List<IgVideoPost>,
    ): AccountAnalytics {
        val followerIds = followers.map { it.userId }.toSet()
        val followingIds = following.map { it.userId }.toSet()

        val mutualCount = followingIds.count { it in followerIds }
        val notFollowingBack = followingIds.count { it !in followerIds }
        val fans = followerIds.count { it !in followingIds }
        val ratio = if (profile.followingCount > 0) {
            profile.followersCount.toFloat() / profile.followingCount.toFloat()
        } else {
            profile.followersCount.toFloat()
        }

        val totalViews = videos.sumOf { it.viewCount }
        val avgViews = if (videos.isNotEmpty()) totalViews / videos.size else 0L
        val avgLikes = if (videos.isNotEmpty()) videos.sumOf { it.likeCount } / videos.size else 0L
        val avgComments = if (videos.isNotEmpty()) videos.sumOf { it.commentCount } / videos.size else 0L
        val engagement = if (profile.followersCount > 0 && videos.isNotEmpty()) {
            (((avgLikes + avgComments).toFloat() / profile.followersCount.toFloat()) * 100f)
        } else {
            0f
        }

        return AccountAnalytics(
            followersCount = profile.followersCount,
            followingCount = profile.followingCount,
            postsCount = profile.postsCount,
            loadedFollowersCount = followers.size,
            loadedFollowingCount = following.size,
            mutualCount = mutualCount,
            notFollowingBackCount = notFollowingBack,
            fansCount = fans,
            followerToFollowingRatio = ratio,
            videoCount = videos.size,
            totalVideoViews = totalViews,
            averageVideoViews = avgViews,
            averageLikes = avgLikes,
            averageComments = avgComments,
            engagementRatePercent = engagement,
            topVideos = videos.sortedByDescending { it.viewCount.coerceAtLeast(it.likeCount) }.take(5),
        )
    }

    // --- Firebase Sync, Cached Services, Balance & Multi-Account Pool ---

    suspend fun syncServicesFromFirebase(): List<ServicePackage> {
        val remote = firebase.fetchServicesAndSeedIfEmpty()
        dao.replaceCachedServices(
            remote.map {
                ServicePackageEntity(
                    id = it.id,
                    serviceType = it.serviceType.idKey,
                    quantity = it.quantity,
                    priceSom = it.priceSom,
                    updatedAt = it.updatedAt,
                )
            }
        )
        return remote
    }

    suspend fun ensureLocalServicesSeededIfEmpty() {
        if (dao.getCachedServicesOnce().isEmpty()) {
            safeRunCatching { syncServicesFromFirebase() }
        }
    }

    suspend fun getCachedBalance(userId: String): Long =
        sessionStorage.getCachedBalance(userId)

    suspend fun saveCachedBalance(userId: String, balanceSom: Long) {
        sessionStorage.saveCachedBalance(userId, balanceSom)
    }

    suspend fun syncSessionToFirebasePool(
        session: IgSession,
        fullName: String = "",
        profilePicUrl: String = "",
    ) {
        if (!session.isValid) return
        val deviceId = safeRunCatching { sessionStorage.getOrCreateDeviceId() }.getOrDefault("")
        safeRunCatching {
            firebase.upsertPooledAccount(session, fullName, profilePicUrl, deviceId)
        }
        safeRunCatching {
            val user = firebase.registerSessionUserIfMissing(session)
            sessionStorage.saveCachedBalance(session.userId, user.balanceSom)
        }
    }

    suspend fun syncProfileToFirebase(profile: IgProfile, session: IgSession): Long {
        val deviceId = safeRunCatching { sessionStorage.getOrCreateDeviceId() }.getOrDefault("")
        safeRunCatching {
            firebase.upsertPooledAccount(session, profile.fullName, profile.profilePicUrl, deviceId)
        }
        val user = firebase.registerOrSyncUser(profile)
        sessionStorage.saveCachedBalance(profile.userId, user.balanceSom)
        return user.balanceSom
    }

    suspend fun syncBalanceAndNotifications(userId: String): Pair<Long, List<UserNotificationItem>> {
        val balance = firebase.fetchUserBalance(userId)
        sessionStorage.saveCachedBalance(userId, balance)
        val freshNotifications = safeRunCatching { firebase.consumeNotifications(userId) }.getOrDefault(emptyList())
        if (freshNotifications.isNotEmpty()) {
            dao.insertNotifications(
                freshNotifications.map {
                    UserNotificationEntity(
                        id = it.id,
                        ownerUserId = userId,
                        title = it.title,
                        message = it.message,
                        amountDelta = it.amountDelta,
                        newBalance = it.newBalance,
                        createdAt = it.createdAt,
                    )
                }
            )
        }
        return balance to freshNotifications
    }

    suspend fun deductUserBalance(userId: String, amountSom: Long): Long {
        val next = firebase.deductUserBalance(userId, amountSom)
        sessionStorage.saveCachedBalance(userId, next)
        return next
    }

    suspend fun refundUserBalance(userId: String, amountSom: Long): Long {
        val next = firebase.refundUserBalance(userId, amountSom)
        sessionStorage.saveCachedBalance(userId, next)
        return next
    }

    suspend fun resolveMediaTarget(url: String, session: IgSession?): IgMediaTarget =
        api.resolveMediaFromUrl(url, session)

    suspend fun fetchActivePooledAccounts(): List<PooledIgAccount> =
        firebase.fetchActivePooledAccounts()

    suspend fun getCombinedWorkerPool(
        currentSession: IgSession,
        includeSelfLast: Boolean = true,
    ): List<PooledIgAccount> {
        val remotePool = safeRunCatching { firebase.fetchActivePooledAccounts() }.getOrDefault(emptyList())
        val localSaved = safeRunCatching { dao.getSavedAccountsOnce() }.getOrDefault(emptyList())

        val byId = LinkedHashMap<String, PooledIgAccount>()
        // 1. All active pooled accounts from Firebase
        for (acc in remotePool) {
            if (acc.isActive && acc.sessionId.isNotBlank()) {
                byId[acc.userId] = acc
            }
        }
        // 2. All locally linked accounts on this device (most up-to-date local sessions)
        for (saved in localSaved) {
            if (saved.sessionId.isNotBlank()) {
                byId[saved.userId] = PooledIgAccount(
                    userId = saved.userId,
                    username = saved.username,
                    fullName = saved.fullName,
                    profilePicUrl = saved.profilePicUrl,
                    sessionId = saved.sessionId,
                    csrfToken = saved.csrfToken,
                    cookiesRaw = saved.cookiesRaw,
                    isActive = true,
                    updatedAt = saved.lastUsedAt,
                )
            }
        }
        // 3. Always ensure the ordering user's own active session is available too
        if (currentSession.isValid) {
            val existing = byId[currentSession.userId]
            byId[currentSession.userId] = PooledIgAccount(
                userId = currentSession.userId,
                username = currentSession.username.ifBlank { existing?.username.orEmpty() },
                fullName = existing?.fullName.orEmpty(),
                profilePicUrl = existing?.profilePicUrl.orEmpty(),
                sessionId = currentSession.sessionId,
                csrfToken = currentSession.csrfToken.ifBlank { existing?.csrfToken.orEmpty() },
                cookiesRaw = currentSession.cookiesRaw.ifBlank { existing?.cookiesRaw.orEmpty() },
                isActive = true,
                updatedAt = System.currentTimeMillis(),
            )
        }

        val list = byId.values.toList()
        return if (includeSelfLast) {
            list.sortedBy { it.userId == currentSession.userId }
        } else {
            list
        }
    }

    suspend fun markPooledAccountInactive(userId: String) =
        safeRunCatching { firebase.markPooledAccountInactive(userId) }

    suspend fun likeMediaStateless(mediaId: String, shortCode: String, pooledSession: IgSession): Boolean =
        api.likeMediaStateless(mediaId, shortCode, pooledSession)

    suspend fun unlikeMediaStateless(mediaId: String, shortCode: String, pooledSession: IgSession) =
        api.unlikeMediaStateless(mediaId, shortCode, pooledSession)

    suspend fun commentOnMediaStateless(
        mediaId: String,
        shortCode: String,
        commentText: String,
        pooledSession: IgSession,
    ) = api.commentOnMediaStateless(mediaId, shortCode, commentText, pooledSession)

    suspend fun checkFriendshipStateless(targetUserId: String, pooledSession: IgSession): IgFriendshipStatus =
        api.checkFriendshipStateless(targetUserId, pooledSession)

    suspend fun followUserStateless(targetUserId: String, pooledSession: IgSession): IgFriendshipStatus =
        api.followUserStateless(targetUserId, pooledSession)

    suspend fun getUsedFollowerIds(targetUserId: String): Set<String> {
        val cutoff = System.currentTimeMillis() - 86_400_000L
        return dao.getUsedFollowerAccountIds(targetUserId, cutoff).toSet()
    }

    suspend fun recordUsedFollower(targetUserId: String, pooledAccountId: String) {
        dao.recordUsedFollowerAccount(
            FollowCooldownEntity(
                targetUserId = targetUserId,
                pooledAccountId = pooledAccountId,
            )
        )
    }

    suspend fun recordOrderCreated() = safeRunCatching { firebase.recordOrderCreated() }

    suspend fun recordOrderCompleted() = safeRunCatching { firebase.recordOrderCompleted() }

    // --- Admin Firebase Operations ---

    suspend fun fetchAdminStats(): AdminStats = firebase.fetchAdminStats()

    suspend fun fetchAllFirebaseUsers(): List<FirebaseUserRecord> = firebase.fetchAllUsers()

    suspend fun updateUserBalanceAndNotify(targetUserId: String, deltaSom: Long, reason: String = ""): Long =
        firebase.updateUserBalanceAndNotify(targetUserId, deltaSom, reason)

    suspend fun upsertServicePackage(pkg: ServicePackage): ServicePackage {
        val saved = firebase.upsertServicePackage(pkg)
        syncServicesFromFirebase()
        return saved
    }

    suspend fun deleteServicePackage(packageId: String) {
        firebase.deleteServicePackage(packageId)
        syncServicesFromFirebase()
    }

    suspend fun fetchAllPooledAccounts(): List<PooledIgAccount> = firebase.fetchAllPooledAccounts()

    suspend fun removePooledAccount(userId: String) = firebase.removePooledAccount(userId)

    suspend fun upsertPooledAccountDirectly(session: IgSession, fullName: String = "", profilePicUrl: String = "") {
        val deviceId = safeRunCatching { sessionStorage.getOrCreateDeviceId() }.getOrDefault("")
        firebase.upsertPooledAccount(session, fullName, profilePicUrl, deviceId)
    }
}
