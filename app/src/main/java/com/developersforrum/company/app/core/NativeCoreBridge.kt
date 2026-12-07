package com.developersforrum.company.app.core

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Bridge to the reusable C++20 core engine (/core-cpp).
 * Delegates to JNI (libdevhub_core.so) when packaged with Android NDK, and preserves exact
 * algorithmic parity when running without native shared objects in container previews.
 */
object NativeCoreBridge {

    private val nativeLoaded: Boolean = try {
        System.loadLibrary("devhub_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    private external fun nativeNormalizePhone(countryIso: String, nationalNumber: String): String
    private external fun nativeValidateOtp(otpCode: String): Boolean
    private external fun nativeInferCountryIso(
        networkIso: String,
        simIso: String,
        localeIso: String,
        timezoneId: String,
        mcc: String
    ): String

    private external fun nativeDeviceBindingDigest(
        stableId: String,
        packageName: String,
        attestationId: String
    ): String

    private external fun nativeComputeRequestProof(
        deviceId: String,
        nonce: String,
        timestampSec: Long,
        bodySha256: String,
        secret: String
    ): String

    fun normalizePhone(countryIso: String, rawNational: String): String? {
        if (nativeLoaded) {
            val normalized = nativeNormalizePhone(countryIso, rawNational)
            return normalized.ifEmpty { null }
        }
        val country = CountryCatalog.findByIso(countryIso) ?: return null
        val digits = StringBuilder(rawNational.length)
        for (ch in rawNational) {
            when {
                ch.isDigit() -> digits.append(ch)
                ch == ' ' || ch == '-' || ch == '(' || ch == ')' -> Unit
                else -> return null
            }
        }
        var cleaned = digits.toString()
        if (cleaned.length > country.minNationalLength && cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1)
        }
        if (cleaned.length < country.minNationalLength || cleaned.length > country.maxNationalLength) {
            return null
        }
        return "+${country.dialCode}$cleaned"
    }

    fun isValidOtpFormat(otp: String): Boolean {
        if (nativeLoaded) {
            return nativeValidateOtp(otp)
        }
        return otp.length == 6 && otp.all { it in '0'..'9' }
    }

    fun inferCountryIso(
        networkIso: String,
        simIso: String,
        localeIso: String,
        timezoneId: String,
        mcc: String
    ): String {
        if (nativeLoaded) {
            return nativeInferCountryIso(networkIso, simIso, localeIso, timezoneId, mcc)
        }
        return CountryCatalog.inferIsoFromSignals(
            networkIso = networkIso,
            simIso = simIso,
            localeIso = localeIso,
            timezoneId = timezoneId,
            mcc = mcc
        )
    }

    fun computeDeviceBindingDigest(
        stableId: String,
        packageName: String,
        attestationId: String
    ): String {
        if (nativeLoaded) {
            return nativeDeviceBindingDigest(stableId, packageName, attestationId)
        }
        val canonical = "devhub:v1|$packageName|$stableId|$attestationId"
        return sha256Hex(canonical.toByteArray(StandardCharsets.UTF_8))
    }

    fun computeRequestProof(
        deviceId: String,
        nonce: String,
        timestampSec: Long,
        bodySha256Hex: String,
        secret: String
    ): String {
        if (nativeLoaded) {
            return nativeComputeRequestProof(deviceId, nonce, timestampSec, bodySha256Hex, secret)
        }
        val msg = "$deviceId\n$nonce\n$timestampSec\n$bodySha256Hex"
        return hmacSha256Hex(secret.toByteArray(StandardCharsets.UTF_8), msg.toByteArray(StandardCharsets.UTF_8))
    }

    fun sha256Hex(input: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256Hex(key: ByteArray, message: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        val out = mac.doFinal(message)
        return out.joinToString("") { "%02x".format(it) }
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(StandardCharsets.UTF_8)
        val bBytes = b.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    fun defaultDisplayName(authProvider: String, identifierHint: String): String {
        if (authProvider == "google" && identifierHint.contains("@")) {
            val prefix = identifierHint.substringBefore("@")
            val cleaned = sanitizeTextField(prefix, maxChars = 32, allowNewlines = false)
            if (cleaned.isNotEmpty()) return cleaned
        }
        return "devuser"
    }

    fun generateRandomUsername(seedInt: Int): String {
        val positive = (seedInt.toLong() and 0x7FFF_FFFFL) % 90_000_000L
        return "dev${10_000_000L + positive}"
    }

    fun sanitizeTextField(raw: String, maxChars: Int, allowNewlines: Boolean): String {
        val noBlocks = raw
            .replace(Regex("(?is)<script\\b[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style\\b[^>]*>.*?</style>"), "")
        val noTags = noBlocks.replace(Regex("<[^>]*>"), "")
        val sb = StringBuilder(noTags.length)
        var prevSpace = false
        for (ch in noTags) {
            val code = ch.code
            if (code == 0 || (code < 0x20 && ch != '\n' && ch != '\t') || code == 0x7F) continue
            if (ch == '\n') {
                if (allowNewlines && sb.isNotEmpty()) {
                    sb.append('\n')
                    prevSpace = false
                }
                continue
            }
            if (ch == '\t' || ch == ' ') {
                if (!prevSpace && sb.isNotEmpty()) {
                    sb.append(' ')
                    prevSpace = true
                }
                continue
            }
            sb.append(ch)
            prevSpace = false
        }
        val trimmed = sb.toString().trim()
        return if (trimmed.length > maxChars) trimmed.substring(0, maxChars).trim() else trimmed
    }

    fun sanitizeUsername(raw: String): String {
        val trimmed = raw.trim().removePrefix("@").lowercase()
        val sb = StringBuilder(24)
        for (ch in trimmed) {
            if (ch in 'a'..'z' || ch in '0'..'9' || ch == '_') {
                sb.append(ch)
                if (sb.length == 24) break
            }
        }
        return sb.toString()
    }

    fun isValidDateOfBirth(dob: String, currentYear: Int): Boolean {
        if (dob.isEmpty()) return true
        if (!Regex("^(19|20)\\d{2}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$").matches(dob)) {
            return false
        }
        val year = dob.substring(0, 4).toIntOrNull() ?: return false
        return year in 1900..(currentYear - 13)
    }

    fun isSupportedImageMagic(header: ByteArray, byteSize: Long): Boolean {
        if (byteSize <= 0L || byteSize > 10L * 1024L * 1024L) return false
        val isJpeg = header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        val isPng = header.size >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte() && header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        val isWebp = header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        return isJpeg || isPng || isWebp
    }

    fun sanitizeAudience(raw: String, allowFriends: Boolean): String {
        return when (raw.trim().lowercase()) {
            "nobody" -> "nobody"
            "friends" -> if (allowFriends) "friends" else "nobody"
            "anyone" -> "anyone"
            else -> if (allowFriends) "anyone" else "nobody"
        }
    }

    fun sanitizeThemeMode(raw: String): String {
        return when (raw.trim().lowercase()) {
            "light" -> "light"
            "dark" -> "dark"
            else -> "auto"
        }
    }

    fun sanitizeQrColorHex(raw: String): String {
        val candidate = raw.trim().uppercase()
        return if (Regex("^#[0-9A-F]{6}$").matches(candidate)) candidate else "#D11922"
    }

    fun sanitizeDownloadMaxMb(mb: Int): Int = mb.coerceIn(5, 250)

    data class SanitizedTicketResult(
        val valid: Boolean,
        val category: String,
        val subject: String,
        val description: String,
        val error: String? = null
    )

    fun validateAndSanitizeTicket(
        category: String,
        subject: String,
        description: String
    ): SanitizedTicketResult {
        val cleanCat = when (category.trim().lowercase()) {
            "account_security", "harassment", "privacy", "technical", "other" -> category.trim().lowercase()
            else -> "other"
        }
        val cleanSubject = sanitizeTextField(subject, maxChars = 100, allowNewlines = false)
        val cleanDesc = sanitizeTextField(description, maxChars = 1500, allowNewlines = true)
        if (cleanSubject.length < 3) {
            return SanitizedTicketResult(false, cleanCat, cleanSubject, cleanDesc, "Subject must be at least 3 characters")
        }
        if (cleanDesc.length < 10) {
            return SanitizedTicketResult(false, cleanCat, cleanSubject, cleanDesc, "Description must be at least 10 characters")
        }
        return SanitizedTicketResult(true, cleanCat, cleanSubject, cleanDesc, null)
    }

    enum class CommunityRelationship(val wire: String) {
        NONE("none"),
        FOLLOW_BACK("follow_back"),
        FOLLOWING("following"),
        FRIENDS("friends");

        companion object {
            fun fromFlags(iFollowThem: Boolean, theyFollowMe: Boolean): CommunityRelationship {
                return when {
                    iFollowThem && theyFollowMe -> FRIENDS
                    iFollowThem -> FOLLOWING
                    theyFollowMe -> FOLLOW_BACK
                    else -> NONE
                }
            }

            fun fromWire(raw: String): CommunityRelationship {
                return entries.firstOrNull { it.wire == raw.trim().lowercase() } ?: NONE
            }
        }
    }

    data class LocalFollowEvent(
        val timestampMs: Long,
        val targetUserId: String,
        val isFollow: Boolean
    )

    data class FollowRiskAssessment(
        val allowed: Boolean,
        val riskScore: Int,
        val actionsInLastMinute: Int,
        val retryAfterSec: Long
    )

    fun evaluateFollowRisk(
        recentEvents: List<LocalFollowEvent>,
        nowMs: Long,
        targetUserId: String
    ): FollowRiskAssessment {
        val fiveMinMs = 300_000L
        val twoMinMs = 120_000L
        val oneMinMs = 60_000L
        val maxPerMinute = 12
        val riskBlockThreshold = 70

        var inMinute = 0
        var sameTargetTwoMin = 0
        var rapidSub1500 = 0
        var prevTs = -1L
        var lastEventTs = -1L
        val distinctTargets5m = HashSet<String>()

        for (ev in recentEvents) {
            val age = nowMs - ev.timestampMs
            if (age in 0L..fiveMinMs) {
                distinctTargets5m.add(ev.targetUserId)
                if (age <= oneMinMs) inMinute++
                if (age <= twoMinMs && ev.targetUserId == targetUserId) sameTargetTwoMin++
                if (prevTs > 0L && (ev.timestampMs - prevTs) in 0L until 1500L) {
                    rapidSub1500++
                }
                prevTs = ev.timestampMs
                if (ev.timestampMs > lastEventTs) lastEventTs = ev.timestampMs
            }
        }

        var score = 0
        if (lastEventTs > 0L) {
            val delta = nowMs - lastEventTs
            if (delta < 900L) score += 30
            else if (delta < 1800L) score += 15
        }
        score += (rapidSub1500 * 12).coerceAtMost(36)
        if (inMinute >= maxPerMinute) score += 50 else if (inMinute >= 8) score += 25
        if (sameTargetTwoMin >= 2) score += 35
        if (distinctTargets5m.size >= 10) score += 25
        score = score.coerceIn(0, 100)

        val blocked = inMinute >= maxPerMinute || score >= riskBlockThreshold
        return FollowRiskAssessment(
            allowed = !blocked,
            riskScore = score,
            actionsInLastMinute = inMinute,
            retryAfterSec = if (!blocked) 0L else if (score >= 85) 300L else 60L
        )
    }

    fun sanitizeSearchQuery(raw: String): String {
        return sanitizeTextField(raw, maxChars = 64, allowNewlines = false).lowercase()
    }

    fun sanitizeNickname(raw: String): String {
        return sanitizeTextField(raw, maxChars = 40, allowNewlines = false)
    }

    data class SanitizedUserReportResult(
        val valid: Boolean,
        val reason: String,
        val details: String
    )

    fun validateAndSanitizeUserReport(reason: String, details: String): SanitizedUserReportResult {
        val cleanReason = reason.trim().lowercase()
        val allowed = setOf("spam", "harassment", "impersonation", "inappropriate", "scam", "other")
        if (cleanReason !in allowed) {
            return SanitizedUserReportResult(valid = false, reason = "other", details = "")
        }
        val cleanDetails = sanitizeTextField(details, maxChars = 1000, allowNewlines = true)
        val valid = cleanReason != "other" || cleanDetails.length >= 5
        return SanitizedUserReportResult(valid = valid, reason = cleanReason, details = cleanDetails)
    }

    fun formatCompactCount(rawCount: Int): String {
        val count = rawCount.coerceAtLeast(0).toLong()
        if (count < 1000L) return count.toString()

        fun formatUnit(value: Long, divisor: Long, suffix: String): String {
            val tenths = (value * 10L) / divisor
            val whole = tenths / 10L
            val rem = tenths % 10L
            return if (rem == 0L || whole >= 100L) "$whole$suffix" else "$whole.$rem$suffix"
        }

        return when {
            count < 1_000_000L -> formatUnit(count, 1000L, "K")
            count < 1_000_000_000L -> formatUnit(count, 1_000_000L, "M")
            else -> formatUnit(count, 1_000_000_000L, "B")
        }
    }

    fun buildProfileDeepLink(baseUrl: String, username: String): String {
        val handle = sanitizeUsername(username).ifEmpty { "devuser" }
        val cleanBase = baseUrl.trim().trimEnd('/')
        return if (cleanBase.startsWith("https://")) {
            "$cleanBase/u/$handle"
        } else {
            "https://devhub.developersforrum.com/u/$handle"
        }
    }

    const val MAX_BG_POST_CHARS = 130
    const val MAX_POST_CHARS = 2000
    const val MAX_POST_PHOTOS = 20
    const val MAX_PHOTO_CAPTION_CHARS = 240
    const val MAX_POST_VIDEO_BYTES: Long = 200L * 1024L * 1024L

    fun sanitizePostText(raw: String, maxChars: Int = MAX_POST_CHARS): String {
        return sanitizeTextField(raw, maxChars = maxChars, allowNewlines = true)
    }

    fun sanitizePhotoCaption(raw: String): String {
        return sanitizeTextField(raw, maxChars = MAX_PHOTO_CAPTION_CHARS, allowNewlines = false)
    }

    fun sanitizePostAudience(raw: String): String {
        return when (raw.trim().lowercase()) {
            "public", "friends", "subscribers", "nobody" -> raw.trim().lowercase()
            else -> "public"
        }
    }

    fun sanitizeBackgroundId(raw: String): String {
        val clean = raw.trim().lowercase()
        val allowed = setOf(
            "bg_sunset", "bg_aurora", "bg_ocean", "bg_circuit", "bg_forest",
            "grad_crimson", "grad_violet", "grad_cobalt", "grad_ember", "grad_slate",
            "solid_crimson", "solid_obsidian", "solid_royal", "solid_teal", "solid_charcoal"
        )
        return if (clean in allowed) clean else ""
    }

    fun sanitizeFontId(raw: String): String {
        val clean = raw.trim().lowercase()
        val allowed = setOf("jakarta", "inter", "serif", "mono", "cursive", "display")
        return if (clean in allowed) clean else "jakarta"
    }

    fun sanitizeFontSizeSp(sp: Int): Int = sp.coerceIn(14, 28)

    fun shouldAutoRemoveBackground(textLength: Int, activeBackgroundId: String): Boolean {
        return activeBackgroundId.isNotEmpty() && textLength > MAX_BG_POST_CHARS
    }

    fun isSupportedVideoMagic(header: ByteArray, byteSize: Long): Boolean {
        if (byteSize <= 0L || byteSize > MAX_POST_VIDEO_BYTES) return false
        val isIsoBmff = header.size >= 12 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        val isEbml = header.size >= 4 &&
            header[0] == 0x1A.toByte() &&
            header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() &&
            header[3] == 0xA3.toByte()
        val isAvi = header.size >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'A'.code.toByte() &&
            header[9] == 'V'.code.toByte() &&
            header[10] == 'I'.code.toByte() &&
            header[11] == ' '.code.toByte()
        return isIsoBmff || isEbml || isAvi
    }

    fun computeDHash64HexFromLuma9x8(luma: ByteArray): String {
        if (luma.size < 72) return "0000000000000000"
        var hash = 0L
        var bit = 0
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val left = luma[row * 9 + col].toInt() and 0xFF
                val right = luma[row * 9 + col + 1].toInt() and 0xFF
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return "%016x".format(hash)
    }

    fun hammingDistance64Hex(aHex: String, bHex: String): Int {
        val a = aHex.toULongOrNull(16) ?: return 64
        val b = bHex.toULongOrNull(16) ?: return 64
        return (a xor b).countOneBits()
    }
}
