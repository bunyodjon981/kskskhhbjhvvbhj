package com.example

import com.example.data.model.ServiceType
import com.example.data.remote.FirebaseSyncService
import com.example.data.remote.InstagramUrlParser
import com.example.data.remote.formatSom
import com.example.ui.viewmodel.ActionGateUiState
import com.example.util.safeRunCatching
import com.example.util.toUserFriendlyMessage
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `extractUsername parses plain username and @username`() {
        assertEquals("cristiano", InstagramUrlParser.extractUsername("cristiano"))
        assertEquals("cristiano", InstagramUrlParser.extractUsername(" @Cristiano "))
    }

    @Test
    fun `extractUsername parses full instagram profile urls`() {
        assertEquals(
            "natgeo",
            InstagramUrlParser.extractUsername("https://www.instagram.com/natgeo/?igsh=xyz123"),
        )
        assertEquals(
            "nasa",
            InstagramUrlParser.extractUsername("instagram.com/nasa/"),
        )
    }

    @Test
    fun `extractUsername rejects non-profile reserved paths`() {
        assertNull(InstagramUrlParser.extractUsername("https://www.instagram.com/reel/abc123/"))
        assertNull(InstagramUrlParser.extractUsername("https://www.instagram.com/p/xyz999/"))
        assertNull(InstagramUrlParser.extractUsername("   "))
    }

    @Test
    fun `extractShortCode parses reel, reels, p, and tv urls`() {
        assertEquals(
            "C5xYz12AbCd",
            InstagramUrlParser.extractShortCode("https://www.instagram.com/reel/C5xYz12AbCd/?igsh=abc"),
        )
        assertEquals(
            "D1aBcDeFgHi",
            InstagramUrlParser.extractShortCode("https://www.instagram.com/reels/D1aBcDeFgHi/"),
        )
        assertEquals(
            "B9pQrStUvWx",
            InstagramUrlParser.extractShortCode("https://www.instagram.com/user1/p/B9pQrStUvWx/"),
        )
        assertEquals(
            "A1b2C3d4E5",
            InstagramUrlParser.extractShortCode("instagram.com/tv/A1b2C3d4E5/"),
        )
        assertNull(InstagramUrlParser.extractShortCode("https://www.instagram.com/cristiano/"))
    }

    @Test
    fun `shortcodeToMediaId converts Instagram Base64 shortcodes accurately`() {
        val mediaId = InstagramUrlParser.shortcodeToMediaId("C5xYz12AbCd")
        assertNotNull(mediaId)
        assertTrue(mediaId!!.all { it.isDigit() })
        assertNull(InstagramUrlParser.shortcodeToMediaId("bad!code"))
    }

    @Test
    fun `defaultSeedPackages includes expected default tiers`() {
        val seeds = FirebaseSyncService.defaultSeedPackages()
        assertEquals(6, seeds.size)
        assertEquals(2, seeds.count { it.serviceType == ServiceType.VIDEO_LIKE })
        assertEquals(2, seeds.count { it.serviceType == ServiceType.FOLLOWERS })
        assertEquals(2, seeds.count { it.serviceType == ServiceType.COMMENTS })
    }

    @Test
    fun `formatSom formats uzbek currency with spaces`() {
        assertEquals("0 so'm", formatSom(0L))
        assertEquals("1 000 so'm", formatSom(1000L))
        assertEquals("25 500 so'm", formatSom(25500L))
        assertEquals("-2 000 so'm", formatSom(-2000L))
    }

    @Test
    fun `action gate locks at 10 combined actions unless follow is verified`() {
        assertFalse(ActionGateUiState(completedActions = 9, isFollowVerified = false).isLocked)
        assertTrue(ActionGateUiState(completedActions = 10, isFollowVerified = false).isLocked)
        assertFalse(ActionGateUiState(completedActions = 10, isFollowVerified = true).isLocked)
    }

    @Test(expected = CancellationException::class)
    fun `safeRunCatching rethrows CancellationException`() {
        safeRunCatching {
            throw CancellationException("StandaloneCoroutine was cancelled")
        }
    }

    @Test
    fun `toUserFriendlyMessage hides coroutine cancellation internals`() {
        val err = IllegalStateException("StandaloneCoroutine was cancelled")
        assertEquals("Ma'lumotlarni yuklashda xatolik", err.toUserFriendlyMessage("Ma'lumotlarni yuklashda xatolik"))
        val realErr = IllegalStateException("Internet aloqasi uzildi")
        assertEquals("Internet aloqasi uzildi", realErr.toUserFriendlyMessage("Xatolik"))
    }

    @Test
    fun `firebase database url points to minicoin rtdb`() {
        assertEquals(
            "https://minicoin-91a80-default-rtdb.firebaseio.com",
            FirebaseSyncService.FIREBASE_DB_URL,
        )
    }
}
