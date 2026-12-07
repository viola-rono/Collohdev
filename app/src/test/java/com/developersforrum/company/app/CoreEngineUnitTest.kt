package com.developersforrum.company.app

import com.developersforrum.company.app.core.CountryCatalog
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.media.QrCodeMatrixEncoder
import com.developersforrum.company.app.ui.viewmodel.AuthenticationViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreEngineUnitTest {

    @Test
    fun `normalizePhone strips leading trunk zero and formats valid E164`() {
        assertEquals("+234712345678", NativeCoreBridge.normalizePhone("NG", "0712 345 678"))
        assertEquals("+14155552671", NativeCoreBridge.normalizePhone("US", "(415) 555-2671"))
        assertNull(NativeCoreBridge.normalizePhone("NG", "123'; DROP TABLE users;--"))
        assertNull(NativeCoreBridge.normalizePhone("NG", "12"))
    }

    @Test
    fun `country catalog covers all countries and supports search`() {
        assertTrue(CountryCatalog.all().size > 230)
        val nigeria = CountryCatalog.search("234").firstOrNull()
        assertNotNull(nigeria)
        assertEquals("NG", nigeria?.isoCode)

        val kenya = CountryCatalog.search("Kenya").firstOrNull()
        assertNotNull(kenya)
        assertEquals("254", kenya?.dialCode)
    }

    @Test
    fun `silent country inference prioritizes sim network mcc timezone locale`() {
        assertEquals(
            "KE",
            NativeCoreBridge.inferCountryIso("", "ke", "en_US", "America/New_York", "")
        )
        assertEquals(
            "NG",
            NativeCoreBridge.inferCountryIso("", "", "en_US", "Africa/Lagos", "621")
        )
        assertEquals(
            "GB",
            NativeCoreBridge.inferCountryIso("", "", "", "Europe/London", "")
        )
    }

    @Test
    fun `otp validation and constant time compare behave strictly`() {
        assertTrue(NativeCoreBridge.isValidOtpFormat("482910"))
        assertFalse(NativeCoreBridge.isValidOtpFormat("48291"))
        assertFalse(NativeCoreBridge.isValidOtpFormat("48291a"))
        assertTrue(NativeCoreBridge.constantTimeEquals("abc123", "abc123"))
        assertFalse(NativeCoreBridge.constantTimeEquals("abc123", "abc124"))
    }

    @Test
    fun `cooldown formatting displays exact 60s and 1h timers`() {
        assertEquals("01:00", AuthenticationViewModel.formatMinuteSecond(60))
        assertEquals("00:30", AuthenticationViewModel.formatMinuteSecond(30))
        assertEquals("01:00:00", AuthenticationViewModel.formatHourWait(3600))
        assertEquals("59:59", AuthenticationViewModel.formatHourWait(3599))
    }

    @Test
    fun `default display name and random username enforce security defaults`() {
        assertEquals("devuser", NativeCoreBridge.defaultDisplayName("phone_otp", "+234 •••• 678"))
        assertEquals("alice.dev", NativeCoreBridge.defaultDisplayName("google", "alice.dev@gmail.com"))
        val generated = NativeCoreBridge.generateRandomUsername(13939313)
        assertTrue(generated.startsWith("dev"))
        assertEquals(11, generated.length)
        assertTrue(generated.drop(3).all { it.isDigit() })
    }

    @Test
    fun `profile sanitization strips html tags control chars and validates dob and image magic`() {
        assertEquals("Hello world", NativeCoreBridge.sanitizeTextField("<script>alert(1)</script>Hello   world\u0000", 50, false))
        assertEquals("dev_user99", NativeCoreBridge.sanitizeUsername("@Dev_User-99!"))
        assertTrue(NativeCoreBridge.isValidDateOfBirth("1999-05-12", 2026))
        assertFalse(NativeCoreBridge.isValidDateOfBirth("2020-01-01", 2026))
        assertFalse(NativeCoreBridge.isValidDateOfBirth("not-a-date", 2026))

        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val exeHeader = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte(), 0x90.toByte(), 0x00)
        assertTrue(NativeCoreBridge.isSupportedImageMagic(jpegHeader, 1024L))
        assertFalse(NativeCoreBridge.isSupportedImageMagic(jpegHeader, 11L * 1024L * 1024L))
        assertFalse(NativeCoreBridge.isSupportedImageMagic(exeHeader, 1024L))
    }

    @Test
    fun `settings sanitizers and support ticket validation enforce safe constraints`() {
        assertEquals("friends", NativeCoreBridge.sanitizeAudience("FRIENDS", allowFriends = true))
        assertEquals("nobody", NativeCoreBridge.sanitizeAudience("friends", allowFriends = false))
        assertEquals("auto", NativeCoreBridge.sanitizeThemeMode("invalid_mode"))
        assertEquals("#2563EB", NativeCoreBridge.sanitizeQrColorHex(" #2563eb "))
        assertEquals("#D11922", NativeCoreBridge.sanitizeQrColorHex("nothex"))
        assertEquals(5, NativeCoreBridge.sanitizeDownloadMaxMb(1))
        assertEquals(250, NativeCoreBridge.sanitizeDownloadMaxMb(999))

        val badTicket = NativeCoreBridge.validateAndSanitizeTicket("privacy", "Hi", "too short")
        assertFalse(badTicket.valid)
        val cleanTicket = NativeCoreBridge.validateAndSanitizeTicket(
            category = "account_security",
            subject = "<b>Login alert</b>",
            description = "<script>evil()</script>Suspicious login detected from unknown device."
        )
        assertTrue(cleanTicket.valid)
        assertEquals("Login alert", cleanTicket.subject)
        assertEquals("Suspicious login detected from unknown device.", cleanTicket.description)
    }

    @Test
    fun `qr encoder produces spec compliant iso18004 matrix with finders and timing patterns`() {
        val url = "https://devhub.developersforrum.com/u/dev13939313"
        val matrix = QrCodeMatrixEncoder.encode(url)
        val n = matrix.size
        assertTrue("Expected QR matrix >= 29x29 for URL payload, got $n", n >= 29)
        assertEquals(n * n, matrix.modules.size)

        // Verify 7x7 finder corners: outer ring dark, inner 5x5 ring light, 3x3 core dark
        val origins = listOf(0 to 0, (n - 7) to 0, 0 to (n - 7))
        for ((ox, oy) in origins) {
            assertTrue(matrix[ox, oy])
            assertTrue(matrix[ox + 6, oy + 6])
            assertFalse(matrix[ox + 1, oy + 1])
            assertFalse(matrix[ox + 5, oy + 5])
            assertTrue(matrix[ox + 3, oy + 3])
        }

        // Verify ISO-18004 fixed dark module at (8, n - 8)
        assertTrue(matrix[8, n - 8])

        // Verify alternating timing patterns along row 6 and column 6
        for (i in 8 until n - 8) {
            assertEquals(i % 2 == 0, matrix[i, 6])
            assertEquals(i % 2 == 0, matrix[6, i])
        }
    }

    @Test
    fun `community relationship resolves none follow back following and friends`() {
        assertEquals(
            NativeCoreBridge.CommunityRelationship.NONE,
            NativeCoreBridge.CommunityRelationship.fromFlags(iFollowThem = false, theyFollowMe = false)
        )
        assertEquals(
            NativeCoreBridge.CommunityRelationship.FOLLOW_BACK,
            NativeCoreBridge.CommunityRelationship.fromFlags(iFollowThem = false, theyFollowMe = true)
        )
        assertEquals(
            NativeCoreBridge.CommunityRelationship.FOLLOWING,
            NativeCoreBridge.CommunityRelationship.fromFlags(iFollowThem = true, theyFollowMe = false)
        )
        assertEquals(
            NativeCoreBridge.CommunityRelationship.FRIENDS,
            NativeCoreBridge.CommunityRelationship.fromFlags(iFollowThem = true, theyFollowMe = true)
        )
    }

    @Test
    fun `community follow rate limiter and bot risk score block burst and flip flop behavior`() {
        val nowMs = 1_700_000_000_000L
        val normal = NativeCoreBridge.evaluateFollowRisk(
            recentEvents = emptyList(),
            nowMs = nowMs,
            targetUserId = "u_1"
        )
        assertTrue(normal.allowed)
        assertTrue(normal.riskScore < 70)

        val rapidBurstEvents = (0 until 12).map { idx ->
            NativeCoreBridge.LocalFollowEvent(
                timestampMs = nowMs - (idx * 1500L),
                targetUserId = "u_$idx",
                isFollow = true
            )
        }
        val blockedRate = NativeCoreBridge.evaluateFollowRisk(
            recentEvents = rapidBurstEvents,
            nowMs = nowMs,
            targetUserId = "u_new"
        )
        assertFalse(blockedRate.allowed)
        assertTrue(blockedRate.riskScore >= 70)
        assertTrue(blockedRate.retryAfterSec >= 60)

        val flipFlopEvents = listOf(
            NativeCoreBridge.LocalFollowEvent(nowMs - 400L, "u_target", true),
            NativeCoreBridge.LocalFollowEvent(nowMs - 200L, "u_target", false),
            NativeCoreBridge.LocalFollowEvent(nowMs - 100L, "u_target", true)
        )
        val blockedFlipFlop = NativeCoreBridge.evaluateFollowRisk(
            recentEvents = flipFlopEvents,
            nowMs = nowMs,
            targetUserId = "u_target"
        )
        assertFalse(blockedFlipFlop.allowed)
        assertTrue(blockedFlipFlop.riskScore >= 70)
    }

    @Test
    fun `community search query sanitizer strips markup and normalizes casing`() {
        assertEquals("devuser", NativeCoreBridge.sanitizeSearchQuery("<script>x</script>  DevUser "))
        assertEquals("", NativeCoreBridge.sanitizeSearchQuery("   \u0000\n "))
    }

    @Test
    fun `compact count formatter matches social profile notation`() {
        assertEquals("0", NativeCoreBridge.formatCompactCount(-5))
        assertEquals("732", NativeCoreBridge.formatCompactCount(732))
        assertEquals("1.2K", NativeCoreBridge.formatCompactCount(1200))
        assertEquals("28.5K", NativeCoreBridge.formatCompactCount(28500))
        assertEquals("125K", NativeCoreBridge.formatCompactCount(125000))
        assertEquals("1.5M", NativeCoreBridge.formatCompactCount(1500000))
    }

    @Test
    fun `nickname sanitizer strips tags and leaves valid alias intact`() {
        assertEquals("Bestie Dev", NativeCoreBridge.sanitizeNickname("<b>Bestie   Dev</b>\u0000"))
        assertEquals(40, NativeCoreBridge.sanitizeNickname("a".repeat(60)).length)
    }

    @Test
    fun `report validator enforces reason allowlist and other details minimum`() {
        val validSpam = NativeCoreBridge.validateAndSanitizeUserReport("spam", "")
        assertTrue(validSpam.valid)

        val invalidReason = NativeCoreBridge.validateAndSanitizeUserReport("hack_db", "details")
        assertFalse(invalidReason.valid)

        val shortOther = NativeCoreBridge.validateAndSanitizeUserReport("other", "abc")
        assertFalse(shortOther.valid)

        val validOther = NativeCoreBridge.validateAndSanitizeUserReport(
            "harassment",
            "<script>x</script>Repeated unwanted mentions"
        )
        assertTrue(validOther.valid)
        assertEquals("Repeated unwanted mentions", validOther.details)
    }

    @Test
    fun `profile deep link builder produces safe canonical browser share url`() {
        assertEquals(
            "https://devhub.developersforrum.com/u/jane_beauty",
            NativeCoreBridge.buildProfileDeepLink("https://devhub.developersforrum.com/", "@Jane_Beauty!")
        )
    }

    @Test
    fun `post sanitizers enforce 130 char background limit audience fonts and 15 background catalog`() {
        assertEquals(
            "Hello DevHub!",
            NativeCoreBridge.sanitizePostText("<script>evil()</script>Hello DevHub!\u0000")
        )
        assertEquals(15, com.developersforrum.company.app.ui.screens.CreatePostCatalog.backgrounds.size)
        com.developersforrum.company.app.ui.screens.CreatePostCatalog.backgrounds.forEach { bg ->
            assertEquals(bg.id, NativeCoreBridge.sanitizeBackgroundId(bg.id))
        }
        assertEquals("", NativeCoreBridge.sanitizeBackgroundId("unknown_bg"))

        val shortText = "a".repeat(130)
        val overText = "a".repeat(131)
        assertFalse(NativeCoreBridge.shouldAutoRemoveBackground(shortText.length, "bg_sunset"))
        assertTrue(NativeCoreBridge.shouldAutoRemoveBackground(overText.length, "bg_sunset"))
        assertFalse(NativeCoreBridge.shouldAutoRemoveBackground(overText.length, ""))

        assertEquals("friends", NativeCoreBridge.sanitizePostAudience("FRIENDS"))
        assertEquals("subscribers", NativeCoreBridge.sanitizePostAudience("subscribers"))
        assertEquals("public", NativeCoreBridge.sanitizePostAudience("invalid_scope"))
        assertEquals("mono", NativeCoreBridge.sanitizeFontId("MONO"))
        assertEquals(28, NativeCoreBridge.sanitizeFontSizeSp(40))
        assertEquals(14, NativeCoreBridge.sanitizeFontSizeSp(8))
    }

    @Test
    fun `video magic validator and dhash hamming distance verify media safety`() {
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte())
        val webmHeader = byteArrayOf(0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte())
        val exeHeader = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte(), 0x90.toByte(), 0x00)

        assertTrue(NativeCoreBridge.isSupportedVideoMagic(mp4Header, 50L * 1024L * 1024L))
        assertTrue(NativeCoreBridge.isSupportedVideoMagic(webmHeader, 1024L))
        assertFalse(NativeCoreBridge.isSupportedVideoMagic(mp4Header, 201L * 1024L * 1024L))
        assertFalse(NativeCoreBridge.isSupportedVideoMagic(exeHeader, 1024L))

        val lumaA = ByteArray(72) { idx -> ((idx % 9) * 28).toByte() }
        val lumaB = lumaA.copyOf()
        val hashA = NativeCoreBridge.computeDHash64HexFromLuma9x8(lumaA)
        val hashB = NativeCoreBridge.computeDHash64HexFromLuma9x8(lumaB)
        assertEquals(16, hashA.length)
        assertEquals(0, NativeCoreBridge.hammingDistance64Hex(hashA, hashB))
    }
}
