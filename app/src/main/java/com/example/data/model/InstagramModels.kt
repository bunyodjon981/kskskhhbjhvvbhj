package com.example.data.model

data class IgSession(
    val userId: String,
    val username: String,
    val sessionId: String,
    val csrfToken: String,
    val cookiesRaw: String,
) {
    val isValid: Boolean
        get() = userId.isNotBlank() && sessionId.isNotBlank()
}

data class IgProfile(
    val userId: String,
    val username: String,
    val fullName: String,
    val biography: String,
    val profilePicUrl: String,
    val isVerified: Boolean,
    val isPrivate: Boolean,
    val followersCount: Int,
    val followingCount: Int,
    val postsCount: Int,
    val externalUrl: String = "",
)

data class IgUserItem(
    val userId: String,
    val username: String,
    val fullName: String,
    val profilePicUrl: String,
    val isVerified: Boolean = false,
    val isPrivate: Boolean = false,
    val followsMe: Boolean = false,
    val followedByMe: Boolean = false,
    val outgoingRequest: Boolean = false,
)

data class IgFriendshipStatus(
    val following: Boolean = false,
    val followedBy: Boolean = false,
    val outgoingRequest: Boolean = false,
    val incomingRequest: Boolean = false,
)

data class IgVideoPost(
    val id: String,
    val shortCode: String,
    val thumbnailUrl: String,
    val videoUrl: String,
    val caption: String,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
    val durationSeconds: Double,
    val takenAtEpochSeconds: Long,
)

data class AccountAnalytics(
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val loadedFollowersCount: Int = 0,
    val loadedFollowingCount: Int = 0,
    val mutualCount: Int = 0,
    val notFollowingBackCount: Int = 0,
    val fansCount: Int = 0,
    val followerToFollowingRatio: Float = 0f,
    val videoCount: Int = 0,
    val totalVideoViews: Long = 0L,
    val averageVideoViews: Long = 0L,
    val averageLikes: Long = 0L,
    val averageComments: Long = 0L,
    val engagementRatePercent: Float = 0f,
    val topVideos: List<IgVideoPost> = emptyList(),
)

data class UsersPage(
    val users: List<IgUserItem>,
    val nextMaxId: String?,
)

sealed interface LoginResult {
    data class Success(val session: IgSession) : LoginResult
    data class WebVerificationRequired(
        val checkpointUrl: String,
        val reason: String,
    ) : LoginResult
    data class Error(val message: String) : LoginResult
}

enum class UnfollowMode(
    val title: String,
    val subtitle: String,
) {
    FOLLOWING_ME(
        title = "Menga obuna bo'lganlar",
        subtitle = "Obuna bo'lganlaringizni birma-bir tekshirib, sizga obuna bo'lganlardan obunani qaytarib oladi",
    ),
    NOT_FOLLOWING_ME(
        title = "Menga obuna bo'lmaganlar",
        subtitle = "Siz obuna bo'lgan, lekin sizga javoban obuna bo'lmagan profillardan obunani uzadi",
    ),
    ALL(
        title = "Barchasidan uzish",
        subtitle = "Himoyalangan profillardan tashqari barcha obuna bo'lgan accountlardan birma-bir uzadi",
    ),
}

enum class AutomationStatus {
    IDLE,
    RUNNING,
    STOPPED,
    COMPLETED,
    RATE_LIMITED,
    ERROR,
}

data class AutomationLogItem(
    val id: String,
    val username: String,
    val avatarUrl: String,
    val statusLabel: String,
    val isSuccess: Boolean,
    val isSkipped: Boolean,
    val timestampMillis: Long = System.currentTimeMillis(),
)
