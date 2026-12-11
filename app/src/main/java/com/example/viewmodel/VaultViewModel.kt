package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccessLogEntity
import com.example.data.local.PdfNoteEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.AuthSession
import com.example.data.repository.VaultRepository
import com.example.i18n.AppLanguage
import com.example.security.PdfRendererSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainDestination {
    LIBRARY,
    SECURITY,
    ADMIN
}

data class ReaderState(
    val isOpen: Boolean = false,
    val isLoadingPage: Boolean = false,
    val note: PdfNoteEntity? = null,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val pageBitmap: Bitmap? = null,
    val tokenExpired: Boolean = false,
    val errorMessage: String? = null
)

data class VaultUiState(
    val isInitializing: Boolean = true,
    val hasAdminAccount: Boolean = false,
    val session: AuthSession? = null,
    val tokenRemainingSeconds: Long = 0L,
    val activeDestination: MainDestination = MainDestination.LIBRARY,
    val language: AppLanguage = AppLanguage.EN,
    val isBusy: Boolean = false,
    val authError: String? = null,
    val statusMessage: String? = null
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = VaultRepository(application.applicationContext)
    private val prefs = application.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        VaultUiState(
            language = loadSavedLanguage()
        )
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedSubject = MutableStateFlow<String?>(null)
    val selectedSubject: StateFlow<String?> = _selectedSubject.asStateFlow()

    private val _selectedClass = MutableStateFlow<String?>(null)
    val selectedClass: StateFlow<String?> = _selectedClass.asStateFlow()

    private val _readerState = MutableStateFlow(ReaderState())
    val readerState: StateFlow<ReaderState> = _readerState.asStateFlow()

    private var activePdfSession: PdfRendererSession? = null

    val allNotes: StateFlow<List<PdfNoteEntity>> = repository.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val filteredNotes: StateFlow<List<PdfNoteEntity>> = combine(
        allNotes,
        _searchQuery,
        _selectedSubject,
        _selectedClass
    ) { notes, query, subject, classFilter ->
        val q = query.trim().lowercase()
        notes.filter { note ->
            val matchesSubject = subject == null || note.subject.equals(subject, ignoreCase = true)
            val matchesClass = classFilter == null || note.className.equals(classFilter, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.subject.lowercase().contains(q) ||
                note.className.lowercase().contains(q) ||
                note.description.lowercase().contains(q)
            matchesSubject && matchesClass && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allUsers: StateFlow<List<UserEntity>> = repository.observeUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val accessLogs: StateFlow<List<AccessLogEntity>> = repository.observeAccessLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        bootstrapVault()
        startTokenTicker()
    }

    private fun bootstrapVault() {
        viewModelScope.launch {
            runCatching { repository.ensureSeededSampleNotes() }
            val hasAdmin = runCatching { repository.hasAdminAccount() }.getOrDefault(false)
            _uiState.update {
                it.copy(
                    isInitializing = false,
                    hasAdminAccount = hasAdmin
                )
            }
        }
    }

    private fun startTokenTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val currentSession = _uiState.value.session
                if (currentSession != null) {
                    val remaining = repository.tokenManager.remainingSeconds(currentSession.token)
                    _uiState.update { it.copy(tokenRemainingSeconds = remaining) }
                    if (remaining <= 0L && _readerState.value.isOpen && !_readerState.value.tokenExpired) {
                        _readerState.update { it.copy(tokenExpired = true) }
                    }
                }
            }
        }
    }

    fun setLanguage(lang: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, lang.code).apply()
        _uiState.update { it.copy(language = lang) }
    }

    fun selectDestination(destination: MainDestination) {
        val role = _uiState.value.session?.user?.userRole
        if (destination == MainDestination.ADMIN && role != UserRole.ADMIN) return
        _uiState.update { it.copy(activeDestination = destination) }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectSubjectFilter(subject: String?) {
        _selectedSubject.value = subject
    }

    fun selectClassFilter(className: String?) {
        _selectedClass.value = className
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun claimFirstAdmin(fullName: String, email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, authError = null) }
            val result = repository.claimFirstAdmin(fullName, email, password)
            result.fold(
                onSuccess = { session ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            hasAdminAccount = true,
                            session = session,
                            tokenRemainingSeconds = repository.tokenManager.remainingSeconds(session.token),
                            activeDestination = MainDestination.LIBRARY,
                            authError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isBusy = false, authError = error.message ?: "Admin setup failed")
                    }
                }
            )
        }
    }

    fun registerUser(fullName: String, email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, authError = null) }
            val result = repository.registerUser(fullName, email, password)
            result.fold(
                onSuccess = { session ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            session = session,
                            tokenRemainingSeconds = repository.tokenManager.remainingSeconds(session.token),
                            activeDestination = MainDestination.LIBRARY,
                            authError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isBusy = false, authError = error.message ?: "Registration failed")
                    }
                }
            )
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, authError = null) }
            val result = repository.login(email, password)
            result.fold(
                onSuccess = { session ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            session = session,
                            tokenRemainingSeconds = repository.tokenManager.remainingSeconds(session.token),
                            activeDestination = MainDestination.LIBRARY,
                            authError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isBusy = false, authError = error.message ?: "Login failed")
                    }
                }
            )
        }
    }

    fun refreshToken() {
        val currentUserId = _uiState.value.session?.user?.id ?: return
        viewModelScope.launch {
            val result = repository.refreshSessionToken(currentUserId)
            result.fold(
                onSuccess = { refreshed ->
                    _uiState.update {
                        it.copy(
                            session = refreshed,
                            tokenRemainingSeconds = repository.tokenManager.remainingSeconds(refreshed.token),
                            statusMessage = "Access token refreshed (5 min TTL)"
                        )
                    }
                    if (_readerState.value.isOpen) {
                        _readerState.update { it.copy(tokenExpired = false) }
                    }
                },
                onFailure = { err ->
                    signOut()
                    _uiState.update { it.copy(authError = err.message) }
                }
            )
        }
    }

    fun signOut() {
        closePdfReader()
        _searchQuery.value = ""
        _selectedSubject.value = null
        _selectedClass.value = null
        _uiState.update {
            it.copy(
                session = null,
                tokenRemainingSeconds = 0L,
                activeDestination = MainDestination.LIBRARY,
                authError = null,
                statusMessage = null
            )
        }
    }

    fun openPdfNote(noteId: String, renderWidthPx: Int = 1280) {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            closePdfSessionInternal()
            _readerState.value = ReaderState(isOpen = true, isLoadingPage = true)
            val result = repository.openSecurePdf(session.token, noteId)
            result.fold(
                onSuccess = { (note, pdfSession) ->
                    activePdfSession = pdfSession
                    val total = pdfSession.pageCount
                    _readerState.value = ReaderState(
                        isOpen = true,
                        isLoadingPage = true,
                        note = note,
                        currentPage = 0,
                        totalPages = total
                    )
                    renderPageInternal(0, renderWidthPx)
                },
                onFailure = { err ->
                    val expired = !repository.tokenManager.verifyToken(session.token)
                    _readerState.value = ReaderState(
                        isOpen = true,
                        isLoadingPage = false,
                        tokenExpired = expired,
                        errorMessage = err.message ?: "Unable to open encrypted PDF"
                    )
                }
            )
        }
    }

    fun goToPage(pageIndex: Int, renderWidthPx: Int = 1280) {
        val state = _readerState.value
        val session = _uiState.value.session ?: return
        if (!repository.tokenManager.verifyToken(session.token)) {
            _readerState.update { it.copy(tokenExpired = true) }
            return
        }
        val clamped = pageIndex.coerceIn(0, (state.totalPages - 1).coerceAtLeast(0))
        if (clamped == state.currentPage && state.pageBitmap != null) return
        viewModelScope.launch {
            _readerState.update { it.copy(isLoadingPage = true, currentPage = clamped) }
            renderPageInternal(clamped, renderWidthPx)
        }
    }

    private suspend fun renderPageInternal(pageIndex: Int, renderWidthPx: Int) {
        val pdfSession = activePdfSession ?: return
        runCatching {
            pdfSession.renderPage(pageIndex, renderWidthPx)
        }.fold(
            onSuccess = { bmp ->
                _readerState.update {
                    it.copy(
                        isLoadingPage = false,
                        currentPage = pageIndex,
                        pageBitmap = bmp,
                        errorMessage = null
                    )
                }
            },
            onFailure = { err ->
                _readerState.update {
                    it.copy(
                        isLoadingPage = false,
                        errorMessage = err.message ?: "Failed to render page"
                    )
                }
            }
        )
    }

    fun closePdfReader() {
        closePdfSessionInternal()
        _readerState.value = ReaderState(isOpen = false)
    }

    private fun closePdfSessionInternal() {
        runCatching { activePdfSession?.close() }
        activePdfSession = null
    }

    fun uploadPdfNote(
        sourceUri: Uri,
        title: String,
        subject: String,
        className: String,
        description: String,
        onComplete: () -> Unit
    ) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = repository.uploadPdfNote(
                adminToken = token,
                context = getApplication(),
                sourceUri = sourceUri,
                title = title,
                subject = subject,
                className = className,
                description = description
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = "PDF encrypted and added to library")
                    }
                    onComplete()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = err.message ?: "Upload failed")
                    }
                }
            )
        }
    }

    fun updatePdfNote(
        noteId: String,
        title: String,
        subject: String,
        className: String,
        description: String,
        replacementUri: Uri?,
        onComplete: () -> Unit
    ) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = repository.updatePdfNote(
                adminToken = token,
                noteId = noteId,
                title = title,
                subject = subject,
                className = className,
                description = description,
                context = if (replacementUri != null) getApplication() else null,
                replacementUri = replacementUri
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = "PDF note updated securely")
                    }
                    onComplete()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = err.message ?: "Update failed")
                    }
                }
            )
        }
    }

    fun deletePdfNote(noteId: String) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            val result = repository.deletePdfNote(token, noteId)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(statusMessage = "Encrypted PDF removed from vault") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(statusMessage = err.message ?: "Delete failed") }
                }
            )
        }
    }

    fun toggleUserStatus(userId: String) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            val result = repository.toggleUserStatus(token, userId)
            result.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Unable to update user") }
            }
        }
    }

    fun toggleUserRole(userId: String) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            val result = repository.toggleUserRole(token, userId)
            result.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Unable to change role") }
            }
        }
    }

    fun deleteUser(userId: String) {
        val token = _uiState.value.session?.token
        viewModelScope.launch {
            val result = repository.deleteUser(token, userId)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(statusMessage = "User removed") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(statusMessage = err.message ?: "Unable to delete user") }
                }
            )
        }
    }

    private fun loadSavedLanguage(): AppLanguage {
        val code = prefs.getString(KEY_LANGUAGE, AppLanguage.EN.code)
        return AppLanguage.entries.firstOrNull { it.code == code } ?: AppLanguage.EN
    }

    override fun onCleared() {
        super.onCleared()
        closePdfSessionInternal()
    }

    companion object {
        private const val KEY_LANGUAGE = "app_language"
    }
}
