package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "protected_profiles")
data class ProtectedProfileEntity(
    @PrimaryKey val userId: String,
    val username: String,
    val fullName: String,
    val profilePicUrl: String,
    val isVerified: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUserId: String,
    val targetUserId: String,
    val targetUsername: String,
    val targetAvatarUrl: String,
    val actionType: String,
    val note: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "analytics_snapshots")
data class AnalyticsSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUserId: String,
    val followersCount: Int,
    val followingCount: Int,
    val postsCount: Int,
    val engagementRate: Float,
    val recordedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "saved_accounts")
data class SavedAccountEntity(
    @PrimaryKey val userId: String,
    val username: String,
    val fullName: String = "",
    val profilePicUrl: String = "",
    val sessionId: String,
    val csrfToken: String,
    val cookiesRaw: String,
    val lastUsedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_services")
data class ServicePackageEntity(
    @PrimaryKey val id: String,
    val serviceType: String,
    val quantity: Int,
    val priceSom: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "user_notifications")
data class UserNotificationEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val title: String,
    val message: String,
    val amountDelta: Long,
    val newBalance: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "follow_cooldowns",
    primaryKeys = ["targetUserId", "pooledAccountId"],
)
data class FollowCooldownEntity(
    val targetUserId: String,
    val pooledAccountId: String,
    val createdAt: Long = System.currentTimeMillis(),
)
