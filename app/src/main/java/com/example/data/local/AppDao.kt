package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM protected_profiles ORDER BY addedAt DESC")
    fun observeProtectedProfiles(): Flow<List<ProtectedProfileEntity>>

    @Query("SELECT userId FROM protected_profiles")
    fun observeProtectedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProtectedProfile(profile: ProtectedProfileEntity)

    @Query("DELETE FROM protected_profiles WHERE userId = :userId")
    suspend fun removeProtectedProfile(userId: String)

    @Query("SELECT * FROM action_logs WHERE ownerUserId = :ownerUserId ORDER BY createdAt DESC LIMIT 100")
    fun observeRecentLogs(ownerUserId: String): Flow<List<ActionLogEntity>>

    @Insert
    suspend fun insertActionLog(log: ActionLogEntity)

    @Query("SELECT * FROM analytics_snapshots WHERE ownerUserId = :ownerUserId ORDER BY recordedAt ASC LIMIT 20")
    fun observeAnalyticsSnapshots(ownerUserId: String): Flow<List<AnalyticsSnapshotEntity>>

    @Query("SELECT COUNT(*) FROM action_logs WHERE ownerUserId = :ownerUserId AND actionType IN ('FOLLOW', 'UNFOLLOW')")
    fun observeCompletedActionCount(ownerUserId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM action_logs WHERE ownerUserId = :ownerUserId AND actionType IN ('FOLLOW', 'UNFOLLOW')")
    suspend fun getCompletedActionCount(ownerUserId: String): Int

    @Insert
    suspend fun insertSnapshot(snapshot: AnalyticsSnapshotEntity)

    @Query("SELECT * FROM saved_accounts ORDER BY lastUsedAt DESC")
    fun observeSavedAccounts(): Flow<List<SavedAccountEntity>>

    @Query("SELECT * FROM saved_accounts ORDER BY lastUsedAt DESC")
    suspend fun getSavedAccountsOnce(): List<SavedAccountEntity>

    @Query("SELECT * FROM saved_accounts WHERE userId = :userId LIMIT 1")
    suspend fun getSavedAccountById(userId: String): SavedAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedAccount(account: SavedAccountEntity)

    @Query("DELETE FROM saved_accounts WHERE userId = :userId")
    suspend fun deleteSavedAccount(userId: String)

    // --- Cached Services (Offline/Slow-internet resilient & synced with Firebase) ---

    @Query("SELECT * FROM cached_services ORDER BY serviceType ASC, quantity ASC")
    fun observeCachedServices(): Flow<List<ServicePackageEntity>>

    @Query("SELECT * FROM cached_services")
    suspend fun getCachedServicesOnce(): List<ServicePackageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedServices(items: List<ServicePackageEntity>)

    @Query("DELETE FROM cached_services WHERE id NOT IN (:activeIds)")
    suspend fun deleteServicesNotIn(activeIds: List<String>)

    @Query("DELETE FROM cached_services")
    suspend fun clearAllCachedServices()

    @Transaction
    suspend fun replaceCachedServices(items: List<ServicePackageEntity>) {
        if (items.isEmpty()) {
            clearAllCachedServices()
        } else {
            deleteServicesNotIn(items.map { it.id })
            insertCachedServices(items)
        }
    }

    // --- User Notifications ---

    @Query("SELECT * FROM user_notifications WHERE ownerUserId = :ownerUserId ORDER BY createdAt DESC LIMIT 50")
    fun observeNotifications(ownerUserId: String): Flow<List<UserNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(items: List<UserNotificationEntity>)

    // --- Unique Follow Pool Tracking ---

    @Query("SELECT pooledAccountId FROM follow_cooldowns WHERE targetUserId = :targetUserId AND createdAt >= :sinceTimestamp")
    suspend fun getUsedFollowerAccountIds(targetUserId: String, sinceTimestamp: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordUsedFollowerAccount(entry: FollowCooldownEntity)
}
