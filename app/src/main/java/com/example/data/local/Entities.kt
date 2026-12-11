package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class UserRole {
    ADMIN,
    USER;

    companion object {
        fun fromRaw(raw: String): UserRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class AccountStatus {
    ACTIVE,
    SUSPENDED;

    companion object {
        fun fromRaw(raw: String): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val email: String,
    val passwordHash: String,
    val passwordSalt: String,
    val role: String,
    val status: String,
    val createdAt: Long
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
    val accountStatus: AccountStatus get() = AccountStatus.fromRaw(status)
}

@Entity(
    tableName = "pdf_notes",
    indices = [Index(value = ["subject"]), Index(value = ["className"])]
)
data class PdfNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subject: String,
    val className: String,
    val description: String,
    val vaultFileKey: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val uploadedByUserId: String,
    val uploadedByName: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "access_logs",
    indices = [Index(value = ["timestamp"])]
)
data class AccessLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val userName: String,
    val noteId: String,
    val noteTitle: String,
    val action: String,
    val timestamp: Long
)
