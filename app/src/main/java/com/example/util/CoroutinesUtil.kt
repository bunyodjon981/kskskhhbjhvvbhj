package com.example.util

import kotlinx.coroutines.CancellationException

/**
 * Like [kotlin.runCatching], but rethrows [CancellationException] so structured concurrency
 * is preserved and coroutine cancellations are never swallowed or shown as UI errors.
 */
inline fun <T> safeRunCatching(block: () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

fun Throwable.toUserFriendlyMessage(fallback: String): String {
    val msg = localizedMessage?.trim().orEmpty()
    if (msg.isBlank() ||
        msg.contains("StandaloneCoroutine", ignoreCase = true) ||
        msg.contains("JobCancellationException", ignoreCase = true) ||
        msg.contains("was cancelled", ignoreCase = true)
    ) {
        return fallback
    }
    return msg
}
