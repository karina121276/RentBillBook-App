package com.thecorporatedeveloper.rentbillbook.feature.settings

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupArchiveKind
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupProgressPhase
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteBackupReport
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteRestoreReport
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.backup.UnifiedBackupInspectionSummary
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsGreenBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import java.util.Locale

private enum class BackupExportFormat { PDF, EXCEL, JSON }

/**
 * Screen 41: Complete ZIP Backup, Validated Restore (ZIP + Legacy JSON), and Export screen.
 */
@Composable
fun BackupRestoreExportScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
    val latestBackupReport by viewModel.latestBackupReport.collectAsStateWithLifecycle()
    val latestRestoreReport by viewModel.latestRestoreReport.collectAsStateWithLifecycle()
    val attachmentUploadProgress by viewModel.attachmentUploadProgress.collectAsStateWithLifecycle()
    val attachmentErrors by viewModel.attachmentErrors.collectAsStateWithLifecycle()

    var selectedBackupName by remember { mutableStateOf<String?>(null) }
    var inspectionSummary by remember { mutableStateOf<UnifiedBackupInspectionSummary?>(null) }
    var restoreValidationError by remember { mutableStateOf<String?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var selectedRestoreMode by remember { mutableStateOf(RestoreMode.MERGE_KEEP_EXISTING) }
    var overwriteConfirmed by remember { mutableStateOf(false) }

    var selectedExportFormat by remember { mutableStateOf(BackupExportFormat.PDF) }
    var isBusy by remember { mutableStateOf(false) }

    val createZipDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { targetUri: Uri? ->
        val report = latestBackupReport ?: return@rememberLauncherForActivityResult
        if (targetUri == null) return@rememberLauncherForActivityResult
        isBusy = true
        viewModel.saveBackupZipToUri(report.zipFile, targetUri) { res ->
            isBusy = false
            res.onSuccess { bytesWritten ->
                viewModel.showMessage("Saved ${report.fileName} (${formatReadableBytes(bytesWritten)})")
            }.onFailure { err ->
                viewModel.showMessage("Failed to save ZIP: ${err.message}")
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "backup.zip"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
            }
        }
        selectedBackupName = displayName
        restoreValidationError = null
        inspectionSummary = null
        isBusy = true
        viewModel.inspectBackupFile(uri, displayName) { check ->
            isBusy = false
            check.onSuccess { summary ->
                inspectionSummary = summary
                restoreValidationError = null
                selectedRestoreMode = RestoreMode.MERGE_KEEP_EXISTING
                overwriteConfirmed = false
            }.onFailure { err ->
                inspectionSummary = null
                restoreValidationError = err.message ?: "Invalid or unsupported backup file."
            }
        }
    }

    val lastBackupText = if (state.securityPrefs.lastBackupEpochMs > 0L) {
        DateUtils.formatEpochToDisplay(state.securityPrefs.lastBackupEpochMs)
    } else {
        stringResource(R.string.backup_never)
    }

    val pendingCloudDocs = remember(state.documents) {
        state.documents.count { it.uploadStatus in setOf("LOCAL_ONLY", "PENDING_UPLOAD", "FAILED", "UPLOADING") }
    }
    val latestAttachmentError = remember(state.documents, attachmentErrors) {
        state.documents.firstOrNull { it.uploadStatus == "FAILED" }?.let { attachmentErrors[it.documentId] }
            ?: attachmentErrors.values.firstOrNull()
    }

    val activeProgressVisible = isBusy || (
        backupProgress.phase != BackupProgressPhase.IDLE &&
            backupProgress.phase != BackupProgressPhase.COMPLETED &&
            backupProgress.phase != BackupProgressPhase.FAILED
        )

    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_backup_restore"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.backup_restore_title),
                onBack = onBack,
                backTestTag = "backup_back_button"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (activeProgressVisible && backupProgress.message.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_progress_card"),
                        shape = RoundedCornerShape(16.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, SettingsBlueBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = BrandBlue
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = backupProgress.phase.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = backupProgress.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.testTag("backup_progress_message")
                            )
                            Spacer(Modifier.height(8.dp))
                            if (backupProgress.totalItems > 0) {
                                LinearProgressIndicator(
                                    progress = { backupProgress.fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = BrandBlue
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = BrandBlue
                                )
                            }
                        }
                    }
                }

                if (pendingCloudDocs > 0 || attachmentUploadProgress != null) {
                    val uploadProg = attachmentUploadProgress
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pending_cloud_uploads_card"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (!latestAttachmentError.isNullOrBlank() && uploadProg == null) SoftRedSurface else SettingsAmberSurface,
                        border = BorderStroke(
                            1.dp,
                            if (!latestAttachmentError.isNullOrBlank() && uploadProg == null) StatusRed.copy(alpha = 0.35f) else SettingsAmberBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudQueue,
                                    contentDescription = null,
                                    tint = if (!latestAttachmentError.isNullOrBlank() && uploadProg == null) StatusRed else StatusOrange,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (uploadProg != null) {
                                            "Uploading ${uploadProg.currentFileName} (${(uploadProg.currentIndex + 1).coerceAtMost(uploadProg.totalCount.coerceAtLeast(1))}/${uploadProg.totalCount.coerceAtLeast(1)})"
                                        } else {
                                            "$pendingCloudDocs attachment(s) pending cloud sync"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            uploadProg != null -> "Transferring file to Firebase Storage…"
                                            !latestAttachmentError.isNullOrBlank() -> latestAttachmentError
                                            else -> "Stored safely on device; retry upload when online."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (!latestAttachmentError.isNullOrBlank() && uploadProg == null) StatusRed else TextSecondary,
                                        modifier = Modifier.testTag("pending_cloud_uploads_subtitle")
                                    )
                                }
                                TextButton(
                                    enabled = !isBusy && !state.isSyncing && uploadProg == null,
                                    onClick = { viewModel.retryPendingCloudUploads() },
                                    modifier = Modifier.testTag("retry_cloud_uploads_button")
                                ) {
                                    Text(
                                        text = if (uploadProg != null) "Syncing…" else "Sync Now",
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary
                                    )
                                }
                            }
                            if (uploadProg != null) {
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { uploadProg.fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("attachment_upload_progress_bar"),
                                    color = BrandBlue
                                )
                            }
                        }
                    }
                }

                // 1. Soft-Blue Complete ZIP Backup Card
                SettingsSurfaceCard(
                    containerColor = LightBlueCard,
                    borderColor = SettingsBlueBorder,
                    cornerRadius = 20.dp,
                    contentPadding = 16.dp,
                    modifier = Modifier.testTag("backup_data_card")
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        PastelIconTile(
                            icon = Icons.Filled.FolderZip,
                            tint = BrandBlue,
                            containerColor = SurfaceWhite,
                            size = 44.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.backup_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.backup_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.backup_last_backup, lastBackupText),
                        style = MaterialTheme.typography.labelMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("backup_last_timestamp")
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            viewModel.createCompleteZipBackup { res ->
                                isBusy = false
                                res.onSuccess { report ->
                                    val msg = if (report.isCompleteWithoutMissingFiles) {
                                        "Complete ZIP backup ready: ${report.fileName}"
                                    } else {
                                        "Backup created with ${report.missingOrFailedAttachments.size} missing attachment(s)"
                                    }
                                    viewModel.showMessage(msg)
                                }.onFailure { err ->
                                    viewModel.showMessage("Backup failed: ${err.message}")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("create_backup_button"),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.backup_create_action),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    latestBackupReport?.let { report ->
                        Spacer(Modifier.height(12.dp))
                        BackupVerificationReportCard(
                            report = report,
                            isBusy = isBusy,
                            onDownloadZip = { createZipDocumentLauncher.launch(report.fileName) },
                            onShareZip = { viewModel.shareBackupZip(report.zipFile) }
                        )
                    }
                }

                // 2. Soft-Green Restore Data Card (.zip or legacy .json)
                SettingsSurfaceCard(
                    containerColor = SoftGreenSurface,
                    borderColor = SettingsGreenBorder,
                    cornerRadius = 20.dp,
                    contentPadding = 16.dp,
                    modifier = Modifier.testTag("restore_data_card")
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        PastelIconTile(
                            icon = Icons.Filled.CloudDownload,
                            tint = StatusGreen,
                            containerColor = SurfaceWhite,
                            size = 44.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.restore_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.restore_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceWhite,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = selectedBackupName
                                        ?: stringResource(R.string.restore_select_placeholder),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selectedBackupName != null) TextPrimary else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("restore_selected_filename")
                                )
                            }
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                openDocumentLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/json",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("choose_backup_file_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.25.dp, StatusGreen),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceWhite,
                                contentColor = StatusGreen
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.restore_choose_file),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    inspectionSummary?.let { summary ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_validation_summary"),
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceWhite,
                            border = BorderStroke(
                                1.dp,
                                if (summary.corruptedOrMissingEntries.isEmpty()) SettingsGreenBorder else StatusOrange
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                val kindLabel = when (summary.archiveKind) {
                                    BackupArchiveKind.ZIP_COMPLETE ->
                                        "Validated Complete ZIP Backup (v${summary.backupVersion})"
                                    BackupArchiveKind.LEGACY_JSON ->
                                        "Validated Legacy JSON Backup (v${summary.backupVersion}) • Metadata Only"
                                }
                                Text(
                                    text = kindLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (summary.archiveKind == BackupArchiveKind.ZIP_COMPLETE) StatusGreen else StatusOrange,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${summary.counts.properties} properties • ${summary.counts.units} units • ${summary.counts.tenants} tenants • ${summary.counts.meterReadings} readings • ${summary.counts.bills} bills • ${summary.counts.payments} payments • ${summary.manifestAttachmentCount} attachment file(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                if (summary.archiveKind == BackupArchiveKind.LEGACY_JSON && summary.counts.documents > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Notice: Legacy JSON backup contains ${summary.counts.documents} attachment metadata record(s) without binary files; local/cloud files will be linked if available.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusOrange
                                    )
                                }
                                if (summary.corruptedOrMissingEntries.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${summary.corruptedOrMissingEntries.size} integrity issue(s): " +
                                            summary.corruptedOrMissingEntries.take(3).joinToString("; ") { "${it.fileName}: ${it.reason}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusRed
                                    )
                                }
                            }
                        }
                    }

                    if (!restoreValidationError.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_validation_error"),
                            shape = RoundedCornerShape(12.dp),
                            color = SoftRedSurface
                        ) {
                            Text(
                                text = restoreValidationError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    val canRestore = inspectionSummary != null && !isBusy
                    Button(
                        enabled = canRestore,
                        onClick = { showRestoreConfirmDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("restore_data_button"),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusGreen,
                            disabledContainerColor = StatusGreen.copy(alpha = 0.25f),
                            disabledContentColor = TextSecondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.restore_data_action),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    latestRestoreReport?.let { restoreReport ->
                        Spacer(Modifier.height(12.dp))
                        RestoreVerificationReportCard(report = restoreReport)
                    }
                }

                // 3. Soft-Amber Export Data Card with 3 Selectable Format Tiles
                SettingsSurfaceCard(
                    containerColor = SettingsAmberSurface,
                    borderColor = SettingsAmberBorder,
                    cornerRadius = 20.dp,
                    contentPadding = 16.dp,
                    modifier = Modifier.testTag("export_data_card")
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        PastelIconTile(
                            icon = Icons.Filled.Download,
                            tint = StatusOrange,
                            containerColor = SurfaceWhite,
                            size = 44.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.export_card_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExportOptionTile(
                            icon = Icons.Filled.PictureAsPdf,
                            iconTint = StatusRed,
                            title = stringResource(R.string.export_pdf_title),
                            subtitle = stringResource(R.string.export_pdf_sub),
                            selected = selectedExportFormat == BackupExportFormat.PDF,
                            testTag = "export_format_pdf",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedExportFormat = BackupExportFormat.PDF }
                        )
                        ExportOptionTile(
                            icon = Icons.Filled.TableChart,
                            iconTint = StatusGreen,
                            title = stringResource(R.string.export_excel_title),
                            subtitle = stringResource(R.string.export_excel_sub),
                            selected = selectedExportFormat == BackupExportFormat.EXCEL,
                            testTag = "export_format_excel",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedExportFormat = BackupExportFormat.EXCEL }
                        )
                        ExportOptionTile(
                            icon = Icons.Filled.DataObject,
                            iconTint = StatusPurple,
                            title = stringResource(R.string.export_json_title),
                            subtitle = stringResource(R.string.export_json_sub),
                            selected = selectedExportFormat == BackupExportFormat.JSON,
                            testTag = "export_format_json",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedExportFormat = BackupExportFormat.JSON }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            isBusy = true
                            val callback: (Result<String>) -> Unit = { res ->
                                isBusy = false
                                res.onSuccess { fileName -> viewModel.showMessage("Exported: $fileName") }
                                    .onFailure { err -> viewModel.showMessage("Export failed: ${err.message}") }
                            }
                            when (selectedExportFormat) {
                                BackupExportFormat.PDF -> viewModel.exportReportsPdf(callback)
                                BackupExportFormat.EXCEL -> viewModel.exportExcel(callback)
                                BackupExportFormat.JSON -> viewModel.exportJsonAppData(callback)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_selected_button"),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.export_selected_action),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showRestoreConfirmDialog && inspectionSummary != null) {
        val summary = inspectionSummary!!
        AlertDialog(
            onDismissRequest = { if (!isBusy) showRestoreConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.restore_confirm_title),
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.restore_confirm_message, summary.totalRecords),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${summary.manifestAttachmentCount} packaged attachment(s) will also be extracted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedRestoreMode = RestoreMode.MERGE_KEEP_EXISTING
                                overwriteConfirmed = false
                            }
                            .padding(vertical = 4.dp)
                            .testTag("restore_mode_merge")
                    ) {
                        RadioButton(
                            selected = selectedRestoreMode == RestoreMode.MERGE_KEEP_EXISTING,
                            onClick = {
                                selectedRestoreMode = RestoreMode.MERGE_KEEP_EXISTING
                                overwriteConfirmed = false
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Safe Merge (Keep Existing)",
                                style = MaterialTheme.typography.labelLarge,
                                color = NavyPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Adds missing records and reconnects attachments without removing current data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedRestoreMode = RestoreMode.OVERWRITE_EXISTING }
                            .padding(vertical = 4.dp)
                            .testTag("restore_mode_overwrite")
                    ) {
                        RadioButton(
                            selected = selectedRestoreMode == RestoreMode.OVERWRITE_EXISTING,
                            onClick = { selectedRestoreMode = RestoreMode.OVERWRITE_EXISTING }
                        )
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Overwrite Existing Data",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusRed,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Replaces current local records with exact snapshot from this backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (selectedRestoreMode == RestoreMode.OVERWRITE_EXISTING) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_overwrite_warning"),
                            shape = RoundedCornerShape(10.dp),
                            color = SoftRedSurface
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (summary.hasExistingLocalData) {
                                        "Warning: You currently have ${summary.existingLocalRecordCount} existing local record(s). Overwriting will replace them permanently with the backup snapshot."
                                    } else {
                                        "Warning: Existing local business tables will be cleared before restoring this backup."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { overwriteConfirmed = !overwriteConfirmed }
                                        .testTag("restore_overwrite_confirm_checkbox")
                                ) {
                                    Checkbox(
                                        checked = overwriteConfirmed,
                                        onCheckedChange = { overwriteConfirmed = it }
                                    )
                                    Text(
                                        text = "I understand existing data will be replaced.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StatusRed
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val confirmAllowed = !isBusy && (
                    selectedRestoreMode == RestoreMode.MERGE_KEEP_EXISTING || overwriteConfirmed
                    )
                Button(
                    enabled = confirmAllowed,
                    onClick = {
                        isBusy = true
                        viewModel.restoreFromUnifiedBackup(
                            inspection = summary,
                            mode = selectedRestoreMode,
                            confirmOverwrite = overwriteConfirmed
                        ) { res ->
                            isBusy = false
                            showRestoreConfirmDialog = false
                            res.onSuccess { report ->
                                val msg = if (report.missingOrFailedAttachments.isEmpty()) {
                                    "Restored ${report.totalRestoredRecords} record(s) & ${report.attachmentsRestored} attachment(s)."
                                } else {
                                    "Restored ${report.totalRestoredRecords} record(s); ${report.missingOrFailedAttachments.size} attachment(s) missing."
                                }
                                viewModel.showMessage(msg)
                            }.onFailure { err ->
                                restoreValidationError = err.message ?: "Restore failed."
                                viewModel.showMessage("Restore failed: ${err.message}")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedRestoreMode == RestoreMode.OVERWRITE_EXISTING) StatusRed else StatusGreen
                    ),
                    modifier = Modifier.testTag("confirm_restore_button")
                ) {
                    Text(stringResource(R.string.restore_data_action))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isBusy,
                    onClick = { showRestoreConfirmDialog = false }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun BackupVerificationReportCard(
    report: CompleteBackupReport,
    isBusy: Boolean,
    onDownloadZip: () -> Unit,
    onShareZip: () -> Unit
) {
    val allClean = report.isCompleteWithoutMissingFiles
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_verification_report"),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, if (allClean) SettingsGreenBorder else StatusOrange)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (allClean) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (allClean) StatusGreen else StatusOrange,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (allClean) "Backup Verified (SHA-256)" else "Backup Created With Missing Files",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (allClean) StatusGreen else StatusOrange,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${report.fileName} • ${formatReadableBytes(report.zipSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Records: ${report.recordCounts.properties} properties, ${report.recordCounts.units} units, ${report.recordCounts.tenants} tenants, ${report.recordCounts.tenancies} tenancies, ${report.recordCounts.meterReadings} readings, ${report.recordCounts.bills} bills, ${report.recordCounts.payments} payments, ${report.recordCounts.receipts} receipts, ${report.recordCounts.deposits} deposits, ${report.recordCounts.documents} documents",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Attachments packaged: ${report.includedAttachmentsCount} / ${report.expectedAttachmentCount} (${report.checksumVerifiedCount} SHA-256 verified)",
                style = MaterialTheme.typography.labelMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold
            )

            if (report.missingOrFailedAttachments.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_missing_attachments_warning"),
                    shape = RoundedCornerShape(10.dp),
                    color = SoftRedSurface
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${report.missingOrFailedAttachments.size} attachment(s) could not be packaged:",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusRed,
                            fontWeight = FontWeight.Bold
                        )
                        report.missingOrFailedAttachments.take(5).forEach { missing ->
                            Text(
                                text = "• ${missing.fileName} (${missing.category}): ${missing.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = onDownloadZip,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_backup_zip_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.25.dp, BrandBlue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.backup_save_zip_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Button(
                    enabled = !isBusy,
                    onClick = onShareZip,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_backup_zip_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.backup_share_zip_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun RestoreVerificationReportCard(
    report: CompleteRestoreReport
) {
    val clean = report.verifiedInDatabase && report.missingOrFailedAttachments.isEmpty()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restore_verification_report"),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, if (clean) SettingsGreenBorder else StatusOrange)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (clean) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (clean) StatusGreen else StatusOrange,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (clean) "Restore Verified in Database" else "Restore Completed With Warnings",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (clean) StatusGreen else StatusOrange,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Restored ${report.totalRestoredRecords} record(s): ${report.restoredCounts.properties} properties, ${report.restoredCounts.units} units, ${report.restoredCounts.tenants} tenants, ${report.restoredCounts.bills} bills, ${report.restoredCounts.payments} payments, ${report.restoredCounts.documents} documents",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Attachments restored: ${report.attachmentsRestored} / ${report.attachmentsExpected} • Cloud synced: ${report.attachmentsUploadedToCloud} • Queued: ${report.attachmentsQueuedForCloud}",
                style = MaterialTheme.typography.labelMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold
            )

            if (report.missingOrFailedAttachments.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_missing_attachments_list"),
                    shape = RoundedCornerShape(10.dp),
                    color = SoftRedSurface
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${report.missingOrFailedAttachments.size} missing or unrecoverable attachment(s):",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusRed,
                            fontWeight = FontWeight.Bold
                        )
                        report.missingOrFailedAttachments.take(5).forEach { missing ->
                            Text(
                                text = "• ${missing.fileName} (${missing.category}): ${missing.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportOptionTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) IceBlueSurface else SurfaceWhite,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) NavyPrimary else BorderSubtle
        ),
        shadowElevation = if (selected) 3.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

private fun formatReadableBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
