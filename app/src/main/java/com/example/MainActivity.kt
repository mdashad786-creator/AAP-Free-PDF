package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.UserRole
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsForLanguage
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SecurePdfViewerScreen
import com.example.ui.screens.SecurityStatusScreen
import com.example.ui.theme.SecureNotesTheme
import com.example.viewmodel.MainDestination
import com.example.viewmodel.VaultViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SecureNotesTheme {
                SecureNotesAppRoot()
            }
        }
    }
}

@Composable
fun SecureNotesAppRoot(viewModel: VaultViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allNotes by viewModel.allNotes.collectAsStateWithLifecycle()
    val filteredNotes by viewModel.filteredNotes.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedSubject by viewModel.selectedSubject.collectAsStateWithLifecycle()
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val accessLogs by viewModel.accessLogs.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()

    val localizedStrings = remember(uiState.language) {
        stringsForLanguage(uiState.language)
    }

    CompositionLocalProvider(LocalAppStrings provides localizedStrings) {
        if (uiState.isInitializing) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@CompositionLocalProvider
        }

        val session = uiState.session
        if (session == null) {
            AuthScreen(
                hasAdminAccount = uiState.hasAdminAccount,
                isBusy = uiState.isBusy,
                authError = uiState.authError,
                language = uiState.language,
                onLanguageChange = viewModel::setLanguage,
                onClaimFirstAdmin = viewModel::claimFirstAdmin,
                onRegisterUser = viewModel::registerUser,
                onLogin = viewModel::login,
                onClearError = viewModel::clearAuthError
            )
        } else if (readerState.isOpen) {
            SecurePdfViewerScreen(
                readerState = readerState,
                user = session.user,
                token = session.token,
                tokenRemainingSeconds = uiState.tokenRemainingSeconds,
                onPrevPage = { viewModel.goToPage(readerState.currentPage - 1) },
                onNextPage = { viewModel.goToPage(readerState.currentPage + 1) },
                onRefreshToken = viewModel::refreshToken,
                onClose = viewModel::closePdfReader
            )
        } else {
            AuthenticatedShell(
                uiState = uiState,
                allNotes = allNotes,
                filteredNotes = filteredNotes,
                searchQuery = searchQuery,
                selectedSubject = selectedSubject,
                selectedClass = selectedClass,
                allUsers = allUsers,
                accessLogs = accessLogs,
                viewModel = viewModel
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    uiState: com.example.viewmodel.VaultUiState,
    allNotes: List<com.example.data.local.PdfNoteEntity>,
    filteredNotes: List<com.example.data.local.PdfNoteEntity>,
    searchQuery: String,
    selectedSubject: String?,
    selectedClass: String?,
    allUsers: List<com.example.data.local.UserEntity>,
    accessLogs: List<com.example.data.local.AccessLogEntity>,
    viewModel: VaultViewModel
) {
    val strings = LocalAppStrings.current
    val session = uiState.session ?: return
    val isAdmin = session.user.userRole == UserRole.ADMIN
    val snackbarHostState = remember { SnackbarHostState() }

    androidx.activity.compose.BackHandler(
        enabled = uiState.activeDestination != MainDestination.LIBRARY
    ) {
        viewModel.selectDestination(MainDestination.LIBRARY)
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val destinations = remember(isAdmin) {
        if (isAdmin) {
            listOf(MainDestination.LIBRARY, MainDestination.ADMIN, MainDestination.SECURITY)
        } else {
            listOf(MainDestination.LIBRARY, MainDestination.SECURITY)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = session.user.fullName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = uiState.activeDestination == dest
                            val (label, icon) = destinationMeta(dest, selected, strings)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectDestination(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = uiState.activeDestination == dest
                            val (label, icon) = destinationMeta(dest, selected, strings)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectDestination(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (uiState.activeDestination) {
                            MainDestination.LIBRARY -> LibraryScreen(
                                allNotes = allNotes,
                                filteredNotes = filteredNotes,
                                searchQuery = searchQuery,
                                selectedSubject = selectedSubject,
                                selectedClass = selectedClass,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectSubject = viewModel::selectSubjectFilter,
                                onSelectClass = viewModel::selectClassFilter,
                                onOpenNote = { note -> viewModel.openPdfNote(note.id) }
                            )

                            MainDestination.ADMIN -> if (isAdmin) {
                                AdminPanelScreen(
                                    currentUserId = session.user.id,
                                    notes = allNotes,
                                    users = allUsers,
                                    logs = accessLogs,
                                    isBusy = uiState.isBusy,
                                    onUploadNote = viewModel::uploadPdfNote,
                                    onUpdateNote = viewModel::updatePdfNote,
                                    onDeleteNote = viewModel::deletePdfNote,
                                    onToggleUserStatus = viewModel::toggleUserStatus,
                                    onToggleUserRole = viewModel::toggleUserRole,
                                    onDeleteUser = viewModel::deleteUser
                                )
                            }

                            MainDestination.SECURITY -> SecurityStatusScreen(
                                user = session.user,
                                token = session.token,
                                tokenRemainingSeconds = uiState.tokenRemainingSeconds,
                                language = uiState.language,
                                onLanguageChange = viewModel::setLanguage,
                                onRefreshToken = viewModel::refreshToken,
                                onSignOut = viewModel::signOut
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun destinationMeta(
    dest: MainDestination,
    selected: Boolean,
    strings: com.example.i18n.AppStrings
) = when (dest) {
    MainDestination.LIBRARY -> strings.libraryTab to if (selected) {
        Icons.Filled.MenuBook
    } else {
        Icons.Outlined.MenuBook
    }
    MainDestination.ADMIN -> strings.adminTab to if (selected) {
        Icons.Filled.AdminPanelSettings
    } else {
        Icons.Outlined.AdminPanelSettings
    }
    MainDestination.SECURITY -> strings.securityTab to if (selected) {
        Icons.Filled.Shield
    } else {
        Icons.Outlined.Shield
    }
}
