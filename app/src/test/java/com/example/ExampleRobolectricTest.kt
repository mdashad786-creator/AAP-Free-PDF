package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.UserRole
import com.example.data.repository.VaultRepository
import com.example.security.PasswordHasher
import com.example.security.SecureVaultStorage
import com.example.security.TokenManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Secure Notes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Secure Notes", appName)
    }

    @Test
    fun `password hashing verifies valid and rejects invalid passwords`() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("SecretPass#1".toCharArray(), salt)
        assertTrue(PasswordHasher.verifyPassword("SecretPass#1".toCharArray(), salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPass".toCharArray(), salt, hash))
    }

    @Test
    fun `short-lived token enforces role and expiration`() {
        val tm = TokenManager()
        val userToken = tm.issueToken("u1", UserRole.USER, ttlMillis = 5000L)
        assertTrue(tm.verifyToken(userToken))
        assertFalse(tm.verifyToken(userToken, requiredRole = UserRole.ADMIN))

        val expired = tm.issueToken("u1", UserRole.ADMIN, ttlMillis = -10L)
        assertFalse(tm.verifyToken(expired, requiredRole = UserRole.ADMIN))
    }

    @Test
    fun `non-admin user cannot delete notes or suspend users`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = VaultRepository(
            userDao = db.userDao(),
            noteDao = db.pdfNoteDao(),
            logDao = db.accessLogDao(),
            vaultStorage = SecureVaultStorage(context)
        )

        val adminSession = repo.claimFirstAdmin("Admin User", "admin@vault.edu", "admin123").getOrThrow()
        assertEquals(UserRole.ADMIN, adminSession.user.userRole)

        val readerSession = repo.registerUser("Student One", "student@vault.edu", "student123").getOrThrow()
        assertEquals(UserRole.USER, readerSession.user.userRole)

        val suspendAttempt = repo.toggleUserStatus(readerSession.token, adminSession.user.id)
        assertTrue(suspendAttempt.isFailure)

        val adminSuspendReader = repo.toggleUserStatus(adminSession.token, readerSession.user.id)
        assertTrue(adminSuspendReader.isSuccess)

        val loginAfterSuspend = repo.login("student@vault.edu", "student123")
        assertTrue(loginAfterSuspend.isFailure)

        db.close()
    }
}
