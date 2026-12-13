package com.example.data.model

enum class ServiceType(
    val idKey: String,
    val title: String,
    val shortUnit: String,
    val subtitle: String,
    val detailDescription: String,
) {
    VIDEO_LIKE(
        idKey = "VIDEO_LIKE",
        title = "Video uchun like",
        shortUnit = "ta like",
        subtitle = "Jonli o'zbek foydalanuvchilar • Like + prasmotr",
        detailDescription = "Sizning Instagram video yoki Reels postingizga jonli o'zbek foydalanuvchilar tomonidan haqiqiy like bosiladi. Har bir like bilan birga videoga qo'shimcha ko'rish (prasmotr) ham qo'shiladi. Tizim xavfsiz ishlaydi va hisobingizga hech qanday ban bermaydi.",
    ),
    FOLLOWERS(
        idKey = "FOLLOWERS",
        title = "Obuna yig'ish",
        shortUnit = "ta obuna",
        subtitle = "Jonli haqiqiy o'zbek obunachilar • Xavfsiz",
        detailDescription = "Profilingizga jonli va haqiqiy o'zbek foydalanuvchilardan iborat obunachilar yig'iladi. Har bir buyurtma faqat avval obuna bo'lmagan noyob hisoblardan 5 soniya oraliq bilan bajariladi va hisobga hech qanday ban xavfi tug'dirmaydi.",
    ),
    COMMENTS(
        idKey = "COMMENTS",
        title = "Kommentga izoh",
        shortUnit = "ta izoh",
        subtitle = "Jonli o'zbek foydalanuvchilardan izohlar",
        detailDescription = "Videongiz ostiga jonli o'zbek foydalanuvchilar tomonidan izohlar qoldiriladi. Izohlarni Avto (tasodifiy emojilar) yoki Qo'lda (har bir izoh matnini o'zingiz yozib) rejimida yuborishingiz mumkin. Hisobingiz uchun mutlaqo xavfsiz.",
    );

    companion object {
        fun fromKey(key: String?): ServiceType =
            entries.firstOrNull { it.idKey.equals(key, ignoreCase = true) } ?: VIDEO_LIKE
    }
}

data class ServicePackage(
    val id: String,
    val serviceType: ServiceType,
    val quantity: Int,
    val priceSom: Long,
    val active: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class FirebaseUserRecord(
    val userId: String,
    val username: String,
    val fullName: String = "",
    val profilePicUrl: String = "",
    val balanceSom: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class PooledIgAccount(
    val userId: String,
    val username: String,
    val fullName: String = "",
    val profilePicUrl: String = "",
    val sessionId: String,
    val csrfToken: String,
    val cookiesRaw: String,
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toIgSession(): IgSession = IgSession(
        userId = userId,
        username = username,
        sessionId = sessionId,
        csrfToken = csrfToken,
        cookiesRaw = cookiesRaw,
    )
}

data class UserNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val amountDelta: Long = 0L,
    val newBalance: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

data class AdminStats(
    val totalUsers: Int = 0,
    val totalOrders: Int = 0,
    val completedOrders: Int = 0,
    val activeIgAccounts: Int = 0,
)

data class IgMediaTarget(
    val mediaId: String,
    val shortCode: String,
    val thumbnailUrl: String = "",
    val videoUrl: String = "",
    val caption: String = "",
    val ownerUsername: String = "",
)

enum class CommentOrderMode(val label: String) {
    AUTO_EMOJI("Avto (Emoji)"),
    MANUAL("Qo'lda yozish"),
}

enum class OrderExecutionStatus {
    IDLE,
    SEARCHING_TARGET,
    TARGET_FOUND,
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED,
    COOLDOWN_24H,
}
