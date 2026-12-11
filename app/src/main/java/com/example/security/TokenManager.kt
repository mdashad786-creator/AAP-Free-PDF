package com.example.security

import android.util.Base64
import com.example.data.local.UserRole
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class AccessToken(
    val tokenId: String,
    val userId: String,
    val role: UserRole,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
    val signature: String
) {
    val shortCode: String get() = tokenId.take(8).uppercase()
}

class TokenManager {
    private val hmacKeyBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val hmacKeySpec = SecretKeySpec(hmacKeyBytes, "HmacSHA256")

    fun issueToken(
        userId: String,
        role: UserRole,
        ttlMillis: Long = DEFAULT_TTL_MS
    ): AccessToken {
        val now = System.currentTimeMillis()
        val expiresAt = now + ttlMillis
        val tokenId = UUID.randomUUID().toString()
        val signature = signPayload(tokenId, userId, role, now, expiresAt)
        return AccessToken(
            tokenId = tokenId,
            userId = userId,
            role = role,
            issuedAtMs = now,
            expiresAtMs = expiresAt,
            signature = signature
        )
    }

    fun verifyToken(
        token: AccessToken?,
        requiredRole: UserRole? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (token == null) return false
        if (nowMs >= token.expiresAtMs) return false
        if (requiredRole != null && token.role != requiredRole) return false
        val expectedSig = signPayload(
            token.tokenId,
            token.userId,
            token.role,
            token.issuedAtMs,
            token.expiresAtMs
        )
        return MessageDigest.isEqual(
            token.signature.toByteArray(Charsets.UTF_8),
            expectedSig.toByteArray(Charsets.UTF_8)
        )
    }

    fun remainingSeconds(token: AccessToken?, nowMs: Long = System.currentTimeMillis()): Long {
        if (token == null) return 0L
        return ((token.expiresAtMs - nowMs).coerceAtLeast(0L)) / 1000L
    }

    private fun signPayload(
        tokenId: String,
        userId: String,
        role: UserRole,
        issuedAtMs: Long,
        expiresAtMs: Long
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(hmacKeySpec)
        val payload = "$tokenId|$userId|${role.name}|$issuedAtMs|$expiresAtMs"
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    companion object {
        const val DEFAULT_TTL_MS: Long = 5 * 60 * 1000L // 5-minute short-lived token
    }
}
