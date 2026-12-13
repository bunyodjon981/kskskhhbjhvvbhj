package com.example.data.remote

import java.math.BigInteger
import java.net.URI

object InstagramUrlParser {

    private val reservedPaths = setOf(
        "p", "reel", "reels", "stories", "explore", "accounts", "direct", "tv", "about", "legal", "developer"
    )

    private val validUsernameRegex = Regex("^[A-Za-z0-9._]{1,30}$")
    private val validShortCodeRegex = Regex("^[A-Za-z0-9_-]{5,30}$")
    private const val IG_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /**
     * Parses either a full Instagram profile URL (e.g., https://www.instagram.com/cristiano/?igsh=...)
     * or a plain username / @username into a normalized lowercase username.
     */
    fun extractUsername(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val candidate = if (trimmed.contains("instagram.com", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val normalizedUrl = if (trimmed.startsWith("http", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val pathSegments = runCatching {
                URI(normalizedUrl).path.orEmpty()
                    .split("/")
                    .filter { it.isNotBlank() }
            }.getOrElse { emptyList() }

            val first = pathSegments.firstOrNull()?.removePrefix("@") ?: return null
            if (first.lowercase() in reservedPaths) return null
            first
        } else {
            trimmed.removePrefix("@").trim().substringBefore("?").substringBefore("/")
        }

        val cleaned = candidate.trim()
        return if (validUsernameRegex.matches(cleaned)) cleaned.lowercase() else null
    }

    /**
     * Extracts Instagram post/reel/video shortcode from URLs like:
     * - https://www.instagram.com/reel/ABC123xyz/?igsh=...
     * - https://www.instagram.com/reels/ABC123xyz/
     * - https://www.instagram.com/p/ABC123xyz/
     * - https://www.instagram.com/username/reel/ABC123xyz/
     */
    fun extractShortCode(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val normalizedUrl = if (trimmed.startsWith("http", ignoreCase = true)) {
            trimmed
        } else if (trimmed.contains("instagram.com", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            return if (validShortCodeRegex.matches(trimmed) && trimmed.length >= 8) trimmed else null
        }

        val segments = runCatching {
            URI(normalizedUrl).path.orEmpty()
                .split("/")
                .filter { it.isNotBlank() }
        }.getOrElse { emptyList() }

        val typeMarkers = setOf("p", "reel", "reels", "tv")
        for (i in 0 until segments.size - 1) {
            if (segments[i].lowercase() in typeMarkers) {
                val code = segments[i + 1]
                if (validShortCodeRegex.matches(code)) return code
            }
        }
        return null
    }

    /**
     * Converts an Instagram media shortcode into its numeric media PK/ID.
     */
    fun shortcodeToMediaId(shortCode: String): String? {
        if (!validShortCodeRegex.matches(shortCode)) return null
        var mediaId = BigInteger.ZERO
        val base = BigInteger.valueOf(64L)
        for (ch in shortCode) {
            val idx = IG_ALPHABET.indexOf(ch)
            if (idx < 0) return null
            mediaId = mediaId.multiply(base).add(BigInteger.valueOf(idx.toLong()))
        }
        return if (mediaId > BigInteger.ZERO) mediaId.toString() else null
    }
}
