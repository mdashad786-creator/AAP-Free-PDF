package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.AccessLogDao
import com.example.data.local.AccessLogEntity
import com.example.data.local.AccountStatus
import com.example.data.local.AppDatabase
import com.example.data.local.PdfNoteDao
import com.example.data.local.PdfNoteEntity
import com.example.data.local.UserDao
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.security.AccessToken
import com.example.security.PasswordHasher
import com.example.security.PdfRendererSession
import com.example.security.SamplePdfGenerator
import com.example.security.SecureVaultStorage
import com.example.security.TokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

data class AuthSession(
    val user: UserEntity,
    val token: AccessToken
)

class VaultRepository(
    private val userDao: UserDao,
    private val noteDao: PdfNoteDao,
    private val logDao: AccessLogDao,
    private val vaultStorage: SecureVaultStorage,
    val tokenManager: TokenManager = TokenManager()
) {
    constructor(context: Context) : this(
        userDao = AppDatabase.getInstance(context).userDao(),
        noteDao = AppDatabase.getInstance(context).pdfNoteDao(),
        logDao = AppDatabase.getInstance(context).accessLogDao(),
        vaultStorage = SecureVaultStorage(context)
    )

    fun observeNotes(): Flow<List<PdfNoteEntity>> = noteDao.observeAllNotes()
    fun observeUsers(): Flow<List<UserEntity>> = userDao.observeAllUsers()
    fun observeAccessLogs(): Flow<List<AccessLogEntity>> = logDao.observeRecentLogs()

    suspend fun hasAdminAccount(): Boolean = withContext(Dispatchers.IO) {
        userDao.countActiveAdmins() > 0
    }

    suspend fun ensureSeededSampleNotes() = withContext(Dispatchers.IO) {
        if (noteDao.countNotes() > 0) return@withContext
        val now = System.currentTimeMillis()
        SamplePdfGenerator.buildDefaultNotes().forEachIndexed { idx, (spec, bytes) ->
            val (vaultKey, pageCount) = vaultStorage.storeEncryptedPdf(bytes)
            val note = PdfNoteEntity(
                id = UUID.randomUUID().toString(),
                title = spec.title,
                subject = spec.subject,
                className = spec.className,
                description = spec.description,
                vaultFileKey = vaultKey,
                pageCount = pageCount,
                fileSizeBytes = bytes.size.toLong(),
                uploadedByUserId = "system_vault",
                uploadedByName = "Vault Curated",
                createdAt = now - ((3 - idx) * 60_000L),
                updatedAt = now - ((3 - idx) * 60_000L)
            )
            noteDao.upsertNote(note)
        }
    }

    suspend fun claimFirstAdmin(
        fullName: String,
        email: String,
        password: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = fullName.trim()
            val cleanEmail = email.trim().lowercase()
            require(cleanName.length >= 2) { "Full name must be at least 2 characters" }
            require(isValidEmail(cleanEmail)) { "Please enter a valid email address" }
            require(password.length >= 6) { "Password must be at least 6 characters" }
            check(userDao.countActiveAdmins() == 0) {
                "An administrator account already exists. Please sign in or register as a reader."
            }
            check(userDao.getUserByEmail(cleanEmail) == null) {
                "An account with this email already exists."
            }

            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(password.toCharArray(), salt)
            val user = UserEntity(
                id = UUID.randomUUID().toString(),
                fullName = cleanName,
                email = cleanEmail,
                passwordHash = hash,
                passwordSalt = salt,
                role = UserRole.ADMIN.name,
                status = AccountStatus.ACTIVE.name,
                createdAt = System.currentTimeMillis()
            )
            userDao.insertUser(user)
            val token = tokenManager.issueToken(user.id, UserRole.ADMIN)
            recordLog(user, "vault", "Admin Account", "ADMIN_CLAIMED")
            AuthSession(user, token)
        }
    }

    suspend fun registerUser(
        fullName: String,
        email: String,
        password: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = fullName.trim()
            val cleanEmail = email.trim().lowercase()
            require(cleanName.length >= 2) { "Full name must be at least 2 characters" }
            require(isValidEmail(cleanEmail)) { "Please enter a valid email address" }
            require(password.length >= 6) { "Password must be at least 6 characters" }
            check(userDao.getUserByEmail(cleanEmail) == null) {
                "An account with this email already exists."
            }

            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(password.toCharArray(), salt)
            val user = UserEntity(
                id = UUID.randomUUID().toString(),
                fullName = cleanName,
                email = cleanEmail,
                passwordHash = hash,
                passwordSalt = salt,
                role = UserRole.USER.name,
                status = AccountStatus.ACTIVE.name,
                createdAt = System.currentTimeMillis()
            )
            userDao.insertUser(user)
            val token = tokenManager.issueToken(user.id, UserRole.USER)
            recordLog(user, "auth", "User Registration", "USER_REGISTERED")
            AuthSession(user, token)
        }
    }

    suspend fun login(email: String, password: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanEmail = email.trim().lowercase()
                require(isValidEmail(cleanEmail)) { "Please enter a valid email address" }
                require(password.isNotEmpty()) { "Password is required" }

                val user = userDao.getUserByEmail(cleanEmail)
                    ?: throw IllegalArgumentException("Invalid email or password")

                val validPassword = PasswordHasher.verifyPassword(
                    password.toCharArray(),
                    user.passwordSalt,
                    user.passwordHash
                )
                require(validPassword) { "Invalid email or password" }
                check(user.accountStatus == AccountStatus.ACTIVE) {
                    "Your account has been suspended by an administrator."
                }

                val token = tokenManager.issueToken(user.id, user.userRole)
                recordLog(user, "auth", "Session Login", "LOGIN_SUCCESS")
                AuthSession(user, token)
            }
        }

    suspend fun refreshSessionToken(currentUserId: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = userDao.getUserById(currentUserId)
                    ?: throw IllegalStateException("Account no longer exists")
                check(user.accountStatus == AccountStatus.ACTIVE) {
                    "Account suspended"
                }
                val newToken = tokenManager.issueToken(user.id, user.userRole)
                AuthSession(user, newToken)
            }
        }

    suspend fun openSecurePdf(
        token: AccessToken?,
        noteId: String
    ): Result<Pair<PdfNoteEntity, PdfRendererSession>> = withContext(Dispatchers.IO) {
        runCatching {
            val activeToken = token ?: throw SecurityException("Authentication required")
            check(tokenManager.verifyToken(activeToken)) {
                "Access token expired or invalid. Please refresh your session."
            }
            val user = userDao.getUserById(activeToken.userId)
                ?: throw SecurityException("User account not found")
            check(user.accountStatus == AccountStatus.ACTIVE) {
                "Access denied: your account is suspended."
            }
            val note = noteDao.getNoteById(noteId)
                ?: throw IllegalArgumentException("Requested note no longer exists")

            val rendererSession = vaultStorage.openEncryptedPdfRenderer(note.vaultFileKey)
            recordLog(user, note.id, note.title, "VIEW_PDF")
            note to rendererSession
        }
    }

    suspend fun uploadPdfNote(
        adminToken: AccessToken?,
        context: Context,
        sourceUri: Uri,
        title: String,
        subject: String,
        className: String,
        description: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val admin = requireActiveAdmin(adminToken)
            val cleanTitle = title.trim()
            val cleanSubject = subject.trim()
            val cleanClass = className.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length >= 2) { "Title must be at least 2 characters" }
            require(cleanSubject.isNotBlank()) { "Subject is required" }
            require(cleanClass.isNotBlank()) { "Class is required" }

            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected PDF file")

            val (vaultKey, pageCount) = vaultStorage.storeEncryptedPdf(bytes)
            val now = System.currentTimeMillis()
            val note = PdfNoteEntity(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                subject = cleanSubject,
                className = cleanClass,
                description = cleanDesc,
                vaultFileKey = vaultKey,
                pageCount = pageCount,
                fileSizeBytes = bytes.size.toLong(),
                uploadedByUserId = admin.id,
                uploadedByName = admin.fullName,
                createdAt = now,
                updatedAt = now
            )
            noteDao.upsertNote(note)
            recordLog(admin, note.id, note.title, "UPLOAD_PDF")
        }
    }

    suspend fun updatePdfNote(
        adminToken: AccessToken?,
        noteId: String,
        title: String,
        subject: String,
        className: String,
        description: String,
        context: Context? = null,
        replacementUri: Uri? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val admin = requireActiveAdmin(adminToken)
            val existing = noteDao.getNoteById(noteId)
                ?: throw IllegalArgumentException("PDF note not found")

            val cleanTitle = title.trim()
            val cleanSubject = subject.trim()
            val cleanClass = className.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length >= 2) { "Title must be at least 2 characters" }
            require(cleanSubject.isNotBlank()) { "Subject is required" }
            require(cleanClass.isNotBlank()) { "Class is required" }

            var vaultKey = existing.vaultFileKey
            var pageCount = existing.pageCount
            var sizeBytes = existing.fileSizeBytes

            if (replacementUri != null && context != null) {
                val newBytes = context.contentResolver.openInputStream(replacementUri)?.use {
                    it.readBytes()
                } ?: throw IllegalStateException("Unable to read replacement PDF file")
                val (newKey, newPages) = vaultStorage.replaceEncryptedPdf(existing.vaultFileKey, newBytes)
                vaultKey = newKey
                pageCount = newPages
                sizeBytes = newBytes.size.toLong()
            }

            val updated = existing.copy(
                title = cleanTitle,
                subject = cleanSubject,
                className = cleanClass,
                description = cleanDesc,
                vaultFileKey = vaultKey,
                pageCount = pageCount,
                fileSizeBytes = sizeBytes,
                updatedAt = System.currentTimeMillis()
            )
            noteDao.upsertNote(updated)
            recordLog(
                admin,
                updated.id,
                updated.title,
                if (replacementUri != null) "REPLACE_PDF" else "UPDATE_NOTE"
            )
        }
    }

    suspend fun deletePdfNote(adminToken: AccessToken?, noteId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = requireActiveAdmin(adminToken)
                val existing = noteDao.getNoteById(noteId)
                    ?: throw IllegalArgumentException("PDF note not found")
                vaultStorage.deleteEncryptedPdf(existing.vaultFileKey)
                noteDao.deleteNoteById(noteId)
                recordLog(admin, existing.id, existing.title, "DELETE_PDF")
            }
        }

    suspend fun toggleUserStatus(adminToken: AccessToken?, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = requireActiveAdmin(adminToken)
                val target = userDao.getUserById(targetUserId)
                    ?: throw IllegalArgumentException("User not found")
                check(target.id != admin.id) {
                    "You cannot suspend your own active administrator account."
                }
                val nextStatus = if (target.accountStatus == AccountStatus.ACTIVE) {
                    AccountStatus.SUSPENDED
                } else {
                    AccountStatus.ACTIVE
                }
                userDao.updateUserStatus(target.id, nextStatus.name)
                recordLog(admin, target.id, target.fullName, "STATUS_${nextStatus.name}")
            }
        }

    suspend fun toggleUserRole(adminToken: AccessToken?, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = requireActiveAdmin(adminToken)
                val target = userDao.getUserById(targetUserId)
                    ?: throw IllegalArgumentException("User not found")
                if (target.userRole == UserRole.ADMIN && userDao.countActiveAdmins() <= 1) {
                    throw IllegalStateException("At least one active administrator is required.")
                }
                val nextRole = if (target.userRole == UserRole.ADMIN) {
                    UserRole.USER
                } else {
                    UserRole.ADMIN
                }
                userDao.updateUserRole(target.id, nextRole.name)
                recordLog(admin, target.id, target.fullName, "ROLE_${nextRole.name}")
            }
        }

    suspend fun deleteUser(adminToken: AccessToken?, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = requireActiveAdmin(adminToken)
                val target = userDao.getUserById(targetUserId)
                    ?: throw IllegalArgumentException("User not found")
                check(target.id != admin.id) {
                    "You cannot delete your own active administrator account."
                }
                if (target.userRole == UserRole.ADMIN && userDao.countActiveAdmins() <= 1) {
                    throw IllegalStateException("Cannot delete the last active administrator.")
                }
                userDao.deleteUserById(target.id)
                recordLog(admin, target.id, target.fullName, "DELETE_USER")
            }
        }

    private suspend fun requireActiveAdmin(token: AccessToken?): UserEntity {
        val activeToken = token ?: throw SecurityException("Authentication required")
        check(tokenManager.verifyToken(activeToken, requiredRole = UserRole.ADMIN)) {
            "Administrator authorization required or token expired."
        }
        val user = userDao.getUserById(activeToken.userId)
            ?: throw SecurityException("Administrator account not found")
        check(user.userRole == UserRole.ADMIN && user.accountStatus == AccountStatus.ACTIVE) {
            "Only active administrators can perform this action."
        }
        return user
    }

    private suspend fun recordLog(
        actor: UserEntity,
        noteId: String,
        noteTitle: String,
        action: String
    ) {
        logDao.insertLog(
            AccessLogEntity(
                id = UUID.randomUUID().toString(),
                userId = actor.id,
                userName = actor.fullName,
                noteId = noteId,
                noteTitle = noteTitle,
                action = action,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    private fun isValidEmail(email: String): Boolean {
        return email.contains("@") && email.contains(".") && email.length >= 5
    }
}
