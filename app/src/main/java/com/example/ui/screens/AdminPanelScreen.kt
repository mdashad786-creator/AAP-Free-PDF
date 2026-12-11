package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccessLogEntity
import com.example.data.local.AccountStatus
import com.example.data.local.PdfNoteEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.i18n.LocalAppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    currentUserId: String,
    notes: List<PdfNoteEntity>,
    users: List<UserEntity>,
    logs: List<AccessLogEntity>,
    isBusy: Boolean,
    onUploadNote: (uri: Uri, title: String, subject: String, className: String, description: String, onDone: () -> Unit) -> Unit,
    onUpdateNote: (noteId: String, title: String, subject: String, className: String, description: String, replacementUri: Uri?, onDone: () -> Unit) -> Unit,
    onDeleteNote: (String) -> Unit,
    onToggleUserStatus: (String) -> Unit,
    onToggleUserRole: (String) -> Unit,
    onDeleteUser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<PdfNoteEntity?>(null) }
    var notePendingDelete by remember { mutableStateOf<PdfNoteEntity?>(null) }
    var userPendingDelete by remember { mutableStateOf<UserEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.adminPanelTitle,
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            Button(
                onClick = {
                    editingNote = null
                    showNoteDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("admin_upload_pdf_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(strings.uploadPdfBtn)
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("${strings.manageNotesTab} (${notes.size})") },
                modifier = Modifier.testTag("admin_tab_notes")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("${strings.manageUsersTab} (${users.size})") },
                modifier = Modifier.testTag("admin_tab_users")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(strings.auditLogsTab) },
                modifier = Modifier.testTag("admin_tab_logs")
            )
        }

        when (selectedTab) {
            0 -> AdminNotesList(
                notes = notes,
                onEdit = { note ->
                    editingNote = note
                    showNoteDialog = true
                },
                onDelete = { note -> notePendingDelete = note }
            )
            1 -> AdminUsersList(
                currentUserId = currentUserId,
                users = users,
                onToggleStatus = onToggleUserStatus,
                onToggleRole = onToggleUserRole,
                onDelete = { user -> userPendingDelete = user }
            )
            2 -> AdminAuditLogList(logs = logs)
        }
    }

    if (showNoteDialog) {
        NoteEditorDialog(
            existingNote = editingNote,
            isBusy = isBusy,
            onDismiss = { showNoteDialog = false },
            onSave = { uri, title, subject, className, description ->
                val target = editingNote
                if (target == null) {
                    if (uri != null) {
                        onUploadNote(uri, title, subject, className, description) {
                            showNoteDialog = false
                        }
                    }
                } else {
                    onUpdateNote(target.id, title, subject, className, description, uri) {
                        showNoteDialog = false
                    }
                }
            }
        )
    }

    notePendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { notePendingDelete = null },
            title = { Text(note.title) },
            text = { Text(strings.confirmDeleteNote) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteNote(note.id)
                        notePendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_note_btn")
                ) {
                    Text(strings.deleteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { notePendingDelete = null }) {
                    Text(strings.cancelBtn)
                }
            }
        )
    }

    userPendingDelete?.let { user ->
        AlertDialog(
            onDismissRequest = { userPendingDelete = null },
            title = { Text(user.fullName) },
            text = { Text(strings.confirmDeleteUser) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteUser(user.id)
                        userPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_user_btn")
                ) {
                    Text(strings.deleteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { userPendingDelete = null }) {
                    Text(strings.cancelBtn)
                }
            }
        )
    }
}

@Composable
private fun AdminNotesList(
    notes: List<PdfNoteEntity>,
    onEdit: (PdfNoteEntity) -> Unit,
    onDelete: (PdfNoteEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(notes, key = { it.id }) { note ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${note.subject} • ${note.className} • ${note.pageCount} ${strings.pagesSuffix}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${strings.uploadedByPrefix}: ${note.uploadedByName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    IconButton(
                        onClick = { onEdit(note) },
                        modifier = Modifier.testTag("admin_edit_note_${note.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = strings.editBtn)
                    }
                    IconButton(
                        onClick = { onDelete(note) },
                        modifier = Modifier.testTag("admin_delete_note_${note.id}")
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = strings.deleteBtn,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersList(
    currentUserId: String,
    users: List<UserEntity>,
    onToggleStatus: (String) -> Unit,
    onToggleRole: (String) -> Unit,
    onDelete: (UserEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(users, key = { it.id }) { user ->
            val isSelf = user.id == currentUserId
            val isAdmin = user.userRole == UserRole.ADMIN
            val isActive = user.accountStatus == AccountStatus.ACTIVE
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user.fullName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (isAdmin) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isAdmin) strings.roleAdmin else strings.roleUser,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (isActive) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isActive) strings.statusActive else strings.statusSuspended,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!isSelf) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onToggleStatus(user.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("admin_toggle_status_${user.id}")
                            ) {
                                Text(
                                    if (isActive) strings.suspendBtn else strings.activateBtn,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = { onToggleRole(user.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("admin_toggle_role_${user.id}")
                            ) {
                                Text(
                                    if (isAdmin) strings.makeUserBtn else strings.makeAdminBtn,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { onDelete(user) },
                                modifier = Modifier.testTag("admin_delete_user_${user.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = strings.deleteBtn,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAuditLogList(logs: List<AccessLogEntity>) {
    val strings = LocalAppStrings.current
    val formatter = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault()) }

    if (logs.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(strings.noLogsYet, style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(logs, key = { it.id }) { log ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${log.action} • ${log.noteTitle}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = log.userName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatter.format(Date(log.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    existingNote: PdfNoteEntity?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (uri: Uri?, title: String, subject: String, className: String, description: String) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember(existingNote) { mutableStateOf(existingNote?.title ?: "") }
    var subject by remember(existingNote) { mutableStateOf(existingNote?.subject ?: "") }
    var className by remember(existingNote) { mutableStateOf(existingNote?.className ?: "") }
    var description by remember(existingNote) { mutableStateOf(existingNote?.description ?: "") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    val canSave = !isBusy &&
        title.trim().length >= 2 &&
        subject.isNotBlank() &&
        className.isNotBlank() &&
        (existingNote != null || pickedUri != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existingNote == null) strings.uploadNoteTitle else strings.editNoteTitle)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.noteTitleLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_note_title_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text(strings.subjectLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_note_subject_input")
                )
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text(strings.classLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_note_class_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.descriptionLabel) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_note_desc_input")
                )

                OutlinedButton(
                    onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_pick_pdf_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        if (existingNote == null) strings.pickPdfBtn else strings.replacePdfBtn
                    )
                }

                Text(
                    text = if (pickedUri != null) {
                        strings.pdfSelectedLabel
                    } else if (existingNote == null) {
                        strings.noPdfPickedLabel
                    } else {
                        "${existingNote.pageCount} ${strings.pagesSuffix}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pickedUri != null) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(pickedUri, title, subject, className, description) },
                enabled = canSave,
                modifier = Modifier.testTag("admin_save_note_button")
            ) {
                Text(strings.saveNoteBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn)
            }
        }
    )
}
