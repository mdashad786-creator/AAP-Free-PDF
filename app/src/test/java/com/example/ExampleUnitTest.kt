package com.example

import com.example.data.local.AccountStatus
import com.example.data.local.UserRole
import com.example.i18n.AppLanguage
import com.example.i18n.stringsForLanguage
import com.example.security.AccessToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `roles and statuses parse safely with defaults`() {
        assertEquals(UserRole.ADMIN, UserRole.fromRaw("ADMIN"))
        assertEquals(UserRole.USER, UserRole.fromRaw("UNKNOWN"))
        assertEquals(AccountStatus.SUSPENDED, AccountStatus.fromRaw("SUSPENDED"))
        assertEquals(AccountStatus.ACTIVE, AccountStatus.fromRaw("INVALID"))
    }

    @Test
    fun `bilingual English and Hindi strings are populated`() {
        val en = stringsForLanguage(AppLanguage.EN)
        val hi = stringsForLanguage(AppLanguage.HI)
        assertEquals("Secure Notes Library", en.appTitle)
        assertTrue(hi.appTitle.isNotBlank())
        assertTrue(hi.readerProtectedBadge.contains("FLAG_SECURE"))
    }

    @Test
    fun `access token short code truncates cleanly`() {
        val token = AccessToken(
            tokenId = "abcd1234-5678-90ef",
            userId = "u1",
            role = UserRole.USER,
            issuedAtMs = 1000L,
            expiresAtMs = 301000L,
            signature = "sig"
        )
        assertEquals("ABCD1234", token.shortCode)
    }
}
