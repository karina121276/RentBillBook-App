package com.thecorporatedeveloper.rentbillbook.core.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyReminderEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.BackupReconciliationReport
import com.thecorporatedeveloper.rentbillbook.core.firebase.SyncReconciliationEngine
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

enum class BackupProgressPhase(val label: String) {
    IDLE("Idle"),
    EXPORTING_DATABASE("Exporting database records"),
    GATHERING_ATTACHMENTS("Gathering photos & documents"),
    PACKAGING_ZIP("Packaging ZIP archive"),
    VERIFYING_ZIP("Verifying ZIP integrity & checksums"),
    INSPECTING_ARCHIVE("Validating backup archive"),
    EXTRACTING_ATTACHMENTS("Extracting & verifying attachments"),
    RESTORING_DATABASE("Restoring records into database"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

data class BackupOperationProgress(
    val phase: BackupProgressPhase = BackupProgressPhase.IDLE,
    val completedItems: Int = 0,
    val totalItems: Int = 0,
    val message: String = ""
) {
    val fraction: Float
        get() = if (totalItems > 0) (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f) else 0f
}

data class AttachmentManifestEntry(
    val attachmentId: String,
    val sourceType: String, // DOCUMENT, PROPERTY_PHOTO, TENANT_PHOTO, LANDLORD_PHOTO, RECEIPT_PDF
    val documentId: String?,
    val originalFilename: String,
    val fileCategory: String, // properties, tenant_photos, identity_proofs, agreements, meter_readings, payment_proofs, other_documents
    val propertyId: String? = null,
    val unitId: String? = null,
    val tenantId: String? = null,
    val tenancyId: String? = null,
    val billId: String? = null,
    val paymentId: String? = null,
    val receiptId: String? = null,
    val zipPath: String,
    val mimeType: String,
    val fileSize: Long,
    val firebaseStoragePath: String? = null,
    val checksum: String
)

data class MissingAttachmentReport(
    val attachmentId: String,
    val fileName: String,
    val category: String,
    val reason: String
)

data class BackupRecordCounts(
    val properties: Int = 0,
    val units: Int = 0,
    val meters: Int = 0,
    val tenants: Int = 0,
    val tenancies: Int = 0,
    val rateHistory: Int = 0,
    val meterReadings: Int = 0,
    val bills: Int = 0,
    val billLineItems: Int = 0,
    val payments: Int = 0,
    val paymentAllocations: Int = 0,
    val deposits: Int = 0,
    val receipts: Int = 0,
    val documents: Int = 0,
    val notifications: Int = 0,
    val auditLogs: Int = 0,
    val tenancyReminders: Int = 0
) {
    val totalCoreRecords: Int
        get() = properties + units + tenants + tenancies + meterReadings + bills + payments + deposits + receipts + documents + rateHistory
}

data class CompleteBackupReport(
    val zipFile: File,
    val fileName: String,
    val zipSizeBytes: Long,
    val backupVersion: Int,
    val landlordId: String,
    val exportedAtUtc: String,
    val recordCounts: BackupRecordCounts,
    val expectedAttachmentCount: Int,
    val includedAttachmentsCount: Int,
    val missingOrFailedAttachments: List<MissingAttachmentReport>,
    val checksumVerifiedCount: Int,
    val zipVerified: Boolean,
    val manifestEntries: List<AttachmentManifestEntry>
) {
    val isCompleteWithoutMissingFiles: Boolean
        get() = zipVerified && missingOrFailedAttachments.isEmpty()
}

enum class BackupArchiveKind { ZIP_COMPLETE, LEGACY_JSON }

enum class RestoreMode {
    MERGE_KEEP_EXISTING,
    OVERWRITE_EXISTING
}

data class UnifiedBackupInspectionSummary(
    val archiveKind: BackupArchiveKind,
    val displayName: String,
    val stagedFile: File?,
    val legacyJsonText: String?,
    val backupVersion: Int,
    val landlordId: String,
    val exportedAtUtc: String,
    val counts: BackupRecordCounts,
    val manifestAttachmentCount: Int,
    val corruptedOrMissingEntries: List<MissingAttachmentReport>,
    val existingLocalRecordCount: Int
) {
    val totalRecords: Int
        get() = counts.totalCoreRecords

    val hasExistingLocalData: Boolean
        get() = existingLocalRecordCount > 0
}

data class CompleteRestoreReport(
    val archiveKind: BackupArchiveKind,
    val mode: RestoreMode,
    val restoredCounts: BackupRecordCounts,
    val totalRestoredRecords: Int,
    val attachmentsExpected: Int,
    val attachmentsRestored: Int,
    val attachmentsUploadedToCloud: Int,
    val attachmentsQueuedForCloud: Int,
    val missingOrFailedAttachments: List<MissingAttachmentReport>,
    val verifiedInDatabase: Boolean,
    val reconciliationReport: BackupReconciliationReport = BackupReconciliationReport()
)

/**
 * Handles complete portable `.zip` backups containing `backup.json`, `manifest.json`, and
 * all actual binary attachments (`attachments/...`) with SHA-256 verification, plus backwards-compatible
 * legacy `.json` inspection and recovery.
 */
class BackupZipManager(
    private val context: Context,
    private val db: RentBillBookDatabase,
    private val securityManager: PinSecurityManager
) {
    companion object {
        const val ZIP_BACKUP_VERSION = 3
        const val BACKUP_FORMAT_ZIP_V1 = "RENTBILLBOOK_ZIP_V1"
        const val BACKUP_APP_ID = "RentBillBook"
        const val MAX_ZIP_JSON_BYTES = 25L * 1024L * 1024L
        const val MAX_ZIP_ATTACHMENT_BYTES = 15L * 1024L * 1024L

        val CATEGORY_FOLDERS = listOf(
            "properties",
            "tenant_photos",
            "identity_proofs",
            "agreements",
            "meter_readings",
            "payment_proofs",
            "payment_qr",
            "other_documents"
        )

        internal fun isSafeZipAttachmentPath(zipPath: String): Boolean {
            if (zipPath.isBlank() || zipPath.length > 512) return false
            if (zipPath.startsWith("/") || zipPath.contains("\\") || zipPath.contains('\u0000')) return false
            val segments = zipPath.split("/")
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) return false
            return segments.size >= 3 && segments[0] == "attachments"
        }

        internal fun readZipEntryBounded(zf: ZipFile, entry: ZipEntry, maxBytes: Long): ByteArray {
            if (entry.size > maxBytes) {
                throw IllegalArgumentException("ZIP entry '${entry.name}' exceeds maximum allowed size ($maxBytes bytes).")
            }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            zf.getInputStream(entry).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException("ZIP entry '${entry.name}' exceeds maximum allowed size ($maxBytes bytes).")
                    }
                    out.write(buf, 0, read)
                }
            }
            return out.toByteArray()
        }
    }

    private data class AttachmentCandidate(
        val attachmentId: String,
        val sourceType: String,
        val documentId: String?,
        val fileName: String,
        val fileCategory: String,
        val mimeType: String,
        val localSourcePath: String?,
        val cloudPath: String?,
        val docEntity: DocumentEntity? = null,
        val propertyId: String? = null,
        val unitId: String? = null,
        val tenantId: String? = null,
        val tenancyId: String? = null,
        val billId: String? = null,
        val paymentId: String? = null,
        val receiptId: String? = null
    )

    fun buildZipBackupFileName(dateIso: String = DateUtils.todayIso()): String =
        "RentBillBook_Backup_${dateIso}.zip"

    fun folderForDocumentType(documentType: String): String = when (documentType.uppercase()) {
        "PROPERTY_PHOTO" -> "properties"
        "TENANT_PHOTO" -> "tenant_photos"
        "ID_PROOF" -> "identity_proofs"
        "AGREEMENT" -> "agreements"
        "METER_PHOTO" -> "meter_readings"
        "PAYMENT_PROOF" -> "payment_proofs"
        else -> "other_documents"
    }

    /**
     * Exports all database entities and all referenced local/cloud attachments into a verified ZIP file.
     * Missing or unreadable attachments are never silently hidden; they are returned explicitly in
     * [CompleteBackupReport.missingOrFailedAttachments].
     */
    suspend fun createCompleteZipBackup(
        landlordId: String,
        recordTimestamp: Boolean = true,
        backupFileName: String = buildZipBackupFileName(),
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteBackupReport> {
        val backupsDir = AttachmentStorageManager.backupsDir(context)
        val finalFile = File(backupsDir, AttachmentStorageManager.sanitizeFileName(backupFileName, "RentBillBook_Backup.zip"))
        val tempFile = File(backupsDir, "${finalFile.name}.tmp")
        if (tempFile.exists()) tempFile.delete()

        return try {
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.EXPORTING_DATABASE,
                    completedItems = 0,
                    totalItems = 4,
                    message = "Exporting RentBillBook database records…"
                )
            )

            val landlord = db.landlordDao().getLandlord(landlordId)
            val devices = db.landlordDao().getDevices(landlordId)
            val properties = db.propertyUnitDao().getProperties(landlordId)
            val units = db.propertyUnitDao().getAllUnits(landlordId)
            val meters = db.propertyUnitDao().getMeters(landlordId)
            val tenants = db.tenantTenancyDao().getTenants(landlordId)
            val tenancies = db.tenantTenancyDao().getTenancies(landlordId)
            val rateHistory = db.electricityDao().getRateHistory(landlordId)
            val meterReadings = db.electricityDao().getMeterReadings(landlordId)
            val bills = db.billingPaymentDao().getBills(landlordId)
            val billLineItems = db.billingPaymentDao().getAllLineItems(landlordId)
            val payments = db.billingPaymentDao().getPayments(landlordId)
            val allocations = db.billingPaymentDao().getAllocations(landlordId)
            val deposits = db.tenantTenancyDao().getDeposits(landlordId)
            val receipts = db.billingPaymentDao().getReceipts(landlordId)
            val documents = db.documentNotificationSyncDao().getDocuments(landlordId)
            val notifications = db.documentNotificationSyncDao().getNotifications(landlordId)
            val auditLogs = db.documentNotificationSyncDao().getAuditLogs(landlordId)
            val reminders = db.reminderDao().getReminders(landlordId)

            val exportedAtUtc = DateUtils.nowUtcIso()
            val backupJson = buildCompleteBackupJson(
                landlordId = landlordId,
                exportedAtUtc = exportedAtUtc,
                landlord = landlord,
                devices = devices,
                properties = properties,
                units = units,
                meters = meters,
                tenants = tenants,
                tenancies = tenancies,
                rateHistory = rateHistory,
                meterReadings = meterReadings,
                bills = bills,
                billLineItems = billLineItems,
                payments = payments,
                allocations = allocations,
                deposits = deposits,
                receipts = receipts,
                documents = documents,
                notifications = notifications,
                auditLogs = auditLogs,
                reminders = reminders
            )

            val counts = BackupRecordCounts(
                properties = properties.size,
                units = units.size,
                meters = meters.size,
                tenants = tenants.size,
                tenancies = tenancies.size,
                rateHistory = rateHistory.size,
                meterReadings = meterReadings.size,
                bills = bills.size,
                billLineItems = billLineItems.size,
                payments = payments.size,
                paymentAllocations = allocations.size,
                deposits = deposits.size,
                receipts = receipts.size,
                documents = documents.size,
                notifications = notifications.size,
                auditLogs = auditLogs.size,
                tenancyReminders = reminders.size
            )

            // Collect all attachment candidates cleanly
            val candidates = collectAttachmentCandidates(
                landlordId = landlordId,
                landlord = landlord,
                properties = properties,
                tenants = tenants,
                documents = documents,
                receipts = receipts
            )

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.GATHERING_ATTACHMENTS,
                    completedItems = 0,
                    totalItems = candidates.size.coerceAtLeast(1),
                    message = "Gathering ${candidates.size} attachment(s)…"
                )
            )

            val manifestEntries = mutableListOf<AttachmentManifestEntry>()
            val missingAttachments = mutableListOf<MissingAttachmentReport>()
            val usedZipPaths = HashSet<String>()

            ZipOutputStream(FileOutputStream(tempFile).buffered()).use { zos ->
                // 1. Write backup.json
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write(backupJson.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                // 2. Write each attachment binary into its category folder
                candidates.forEachIndexed { idx, candidate ->
                    onProgress(
                        BackupOperationProgress(
                            phase = BackupProgressPhase.PACKAGING_ZIP,
                            completedItems = idx,
                            totalItems = candidates.size.coerceAtLeast(1),
                            message = "Packaging ${candidate.fileName} (${idx + 1}/${candidates.size})"
                        )
                    )

                    val resolved = resolveAttachmentBytes(landlordId, candidate)
                    if (resolved == null) {
                        missingAttachments += MissingAttachmentReport(
                            attachmentId = candidate.attachmentId,
                            fileName = candidate.fileName,
                            category = candidate.fileCategory,
                            reason = "Attachment file not found in local device storage."
                        )
                    } else {
                        val (bytes, resolvedMime) = resolved
                        if (bytes.isEmpty()) {
                            missingAttachments += MissingAttachmentReport(
                                attachmentId = candidate.attachmentId,
                                fileName = candidate.fileName,
                                category = candidate.fileCategory,
                                reason = "Attachment binary is empty (0 bytes)."
                            )
                        } else {
                            val safeName = AttachmentStorageManager.sanitizeFileName(candidate.fileName, candidate.attachmentId)
                            val ext = AttachmentStorageManager.sanitizeExtension(safeName, resolvedMime)
                            val withExt = if (safeName.contains('.')) safeName else "$safeName.$ext"
                            var zipPath = "attachments/${candidate.fileCategory}/${candidate.attachmentId}_$withExt"
                            var suffix = 1
                            while (!usedZipPaths.add(zipPath)) {
                                zipPath = "attachments/${candidate.fileCategory}/${candidate.attachmentId}_${suffix}_$withExt"
                                suffix++
                            }

                            val checksum = AttachmentStorageManager.sha256Hex(bytes)
                            zos.putNextEntry(ZipEntry(zipPath))
                            zos.write(bytes)
                            zos.closeEntry()

                            manifestEntries += AttachmentManifestEntry(
                                attachmentId = candidate.attachmentId,
                                sourceType = candidate.sourceType,
                                documentId = candidate.documentId,
                                originalFilename = candidate.fileName,
                                fileCategory = candidate.fileCategory,
                                propertyId = candidate.propertyId,
                                unitId = candidate.unitId,
                                tenantId = candidate.tenantId,
                                tenancyId = candidate.tenancyId,
                                billId = candidate.billId,
                                paymentId = candidate.paymentId,
                                receiptId = candidate.receiptId,
                                zipPath = zipPath,
                                mimeType = resolvedMime,
                                fileSize = bytes.size.toLong(),
                                firebaseStoragePath = candidate.cloudPath,
                                checksum = checksum
                            )
                        }
                    }
                }

                // 3. Write manifest.json
                val manifestJson = buildManifestJson(
                    landlordId = landlordId,
                    exportedAtUtc = exportedAtUtc,
                    entries = manifestEntries,
                    missing = missingAttachments
                )
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifestJson.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            // 4. Verify the ZIP archive integrity before committing final file
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.VERIFYING_ZIP,
                    completedItems = 0,
                    totalItems = manifestEntries.size.coerceAtLeast(1),
                    message = "Verifying ZIP contents & SHA-256 checksums…"
                )
            )
            val verification = verifyZipIntegrity(
                zipFile = tempFile,
                expectedLandlordId = landlordId,
                onProgress = { done, total ->
                    onProgress(
                        BackupOperationProgress(
                            phase = BackupProgressPhase.VERIFYING_ZIP,
                            completedItems = done,
                            totalItems = total.coerceAtLeast(1),
                            message = "Verified $done of $total attachment(s) in ZIP"
                        )
                    )
                }
            )
            if (!verification.verified || verification.mismatchedEntries.isNotEmpty()) {
                tempFile.delete()
                val errDetail = verification.errorMessage
                    ?: "ZIP integrity check failed (${verification.mismatchedEntries.size} mismatched entries)."
                onProgress(BackupOperationProgress(BackupProgressPhase.FAILED, 0, 1, errDetail))
                return Result.failure(IllegalStateException(errDetail))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            if (recordTimestamp) {
                securityManager.recordLastBackup(System.currentTimeMillis())
            }

            val report = CompleteBackupReport(
                zipFile = finalFile,
                fileName = finalFile.name,
                zipSizeBytes = finalFile.length(),
                backupVersion = ZIP_BACKUP_VERSION,
                landlordId = landlordId,
                exportedAtUtc = exportedAtUtc,
                recordCounts = counts,
                expectedAttachmentCount = candidates.size,
                includedAttachmentsCount = manifestEntries.size,
                missingOrFailedAttachments = missingAttachments,
                checksumVerifiedCount = verification.verifiedCount,
                zipVerified = true,
                manifestEntries = manifestEntries
            )

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.COMPLETED,
                    completedItems = 1,
                    totalItems = 1,
                    message = "Backup verified: ${finalFile.name}"
                )
            )
            Result.success(report)
        } catch (ce: CancellationException) {
            if (tempFile.exists()) tempFile.delete()
            throw ce
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.FAILED,
                    completedItems = 0,
                    totalItems = 1,
                    message = e.message ?: "Backup generation failed."
                )
            )
            Result.failure(e)
        }
    }

    /**
     * Inspects any user-picked backup file from SAF URI (supports `.zip` complete backup AND legacy `.json`).
     */
    suspend fun inspectBackupUri(
        landlordId: String,
        uri: Uri,
        displayName: String = "backup"
    ): Result<UnifiedBackupInspectionSummary> {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalArgumentException("Unable to read the selected backup file."))
            inspectBackupBytes(landlordId, displayName, rawBytes)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectBackupFile(
        landlordId: String,
        file: File
    ): Result<UnifiedBackupInspectionSummary> {
        return try {
            if (!file.exists() || file.length() <= 0L) {
                return Result.failure(IllegalArgumentException("Selected backup file is empty or missing."))
            }
            inspectBackupBytes(landlordId, file.name, file.readBytes())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectBackupBytes(
        landlordId: String,
        displayName: String,
        rawBytes: ByteArray
    ): Result<UnifiedBackupInspectionSummary> {
        if (rawBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected backup file is empty."))
        }
        val existingCount = countExistingLocalBusinessRecords(landlordId)
        val looksLikeZip = rawBytes.size >= 2 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()
        if (looksLikeZip || displayName.endsWith(".zip", ignoreCase = true)) {
            val stagingDir = AttachmentStorageManager.restoreStagingDir(context)
            stagingDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) old.delete()
            }
            val stagedFile = File(stagingDir, "staged_${UUID.randomUUID().toString().take(8)}_${AttachmentStorageManager.sanitizeFileName(displayName, "backup.zip")}")
            stagedFile.writeBytes(rawBytes)
            return inspectZipFileInternal(landlordId, displayName, stagedFile, existingCount)
        }

        // Legacy JSON path
        val jsonText = rawBytes.toString(Charsets.UTF_8)
        return inspectLegacyJsonInternal(landlordId, displayName, jsonText, existingCount)
    }

    private fun inspectZipFileInternal(
        landlordId: String,
        displayName: String,
        stagedFile: File,
        existingCount: Int
    ): Result<UnifiedBackupInspectionSummary> {
        return try {
            val verification = verifyZipIntegrity(stagedFile, expectedLandlordId = landlordId)
            val backupRoot = verification.backupJson
                ?: return Result.failure(
                    IllegalArgumentException(verification.errorMessage ?: "Invalid RentBillBook ZIP backup (missing backup.json).")
                )
            val version = backupRoot.optInt("backupVersion", -1)
            val appName = backupRoot.optString("app", "")
            if (version !in 1..ZIP_BACKUP_VERSION || appName != BACKUP_APP_ID) {
                return Result.failure(IllegalArgumentException("Unsupported or corrupted RentBillBook backup archive."))
            }
            val owner = backupRoot.optString("landlordId", "")
            if (owner != landlordId) {
                return Result.failure(SecurityException("Backup belongs to a different landlord account and cannot be restored here."))
            }
            val counts = extractRecordCounts(backupRoot)
            val corrupted = verification.mismatchedEntries
            val manifestCount = verification.manifestEntries.size

            Result.success(
                UnifiedBackupInspectionSummary(
                    archiveKind = BackupArchiveKind.ZIP_COMPLETE,
                    displayName = displayName,
                    stagedFile = stagedFile,
                    legacyJsonText = null,
                    backupVersion = version,
                    landlordId = owner,
                    exportedAtUtc = backupRoot.optString("exportedAtUtc", ""),
                    counts = counts,
                    manifestAttachmentCount = manifestCount,
                    corruptedOrMissingEntries = corrupted,
                    existingLocalRecordCount = existingCount
                )
            )
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Corrupted ZIP backup file: ${e.message ?: "invalid archive"}"))
        }
    }

    private fun inspectLegacyJsonInternal(
        landlordId: String,
        displayName: String,
        jsonText: String,
        existingCount: Int
    ): Result<UnifiedBackupInspectionSummary> {
        return try {
            if (jsonText.isBlank()) {
                return Result.failure(IllegalArgumentException("Selected backup file is empty."))
            }
            val root = JSONObject(jsonText)
            val version = root.optInt("backupVersion", -1)
            if (version !in 1..ZIP_BACKUP_VERSION || root.optString("app") != BACKUP_APP_ID) {
                return Result.failure(IllegalArgumentException("Unsupported or corrupted RentBillBook backup file."))
            }
            val owner = root.optString("landlordId", "")
            if (owner != landlordId) {
                return Result.failure(SecurityException("Backup belongs to a different landlord account and cannot be restored here."))
            }
            Result.success(
                UnifiedBackupInspectionSummary(
                    archiveKind = BackupArchiveKind.LEGACY_JSON,
                    displayName = displayName,
                    stagedFile = null,
                    legacyJsonText = jsonText,
                    backupVersion = version,
                    landlordId = owner,
                    exportedAtUtc = root.optString("exportedAtUtc", ""),
                    counts = extractRecordCounts(root),
                    manifestAttachmentCount = 0,
                    corruptedOrMissingEntries = emptyList(),
                    existingLocalRecordCount = existingCount
                )
            )
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid JSON backup file: ${e.message ?: "corrupted content"}"))
        }
    }

    /**
     * Restores from an inspected backup (ZIP complete archive OR legacy JSON backup), supporting
     * safe merge or explicit user-confirmed overwrite, inside a single atomic Room transaction.
     */
    suspend fun restoreFromInspectedBackup(
        landlordId: String,
        inspection: UnifiedBackupInspectionSummary,
        mode: RestoreMode,
        confirmOverwrite: Boolean,
        onReconcileReminders: suspend () -> Unit = {},
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteRestoreReport> {
        if (mode == RestoreMode.OVERWRITE_EXISTING && inspection.hasExistingLocalData && !confirmOverwrite) {
            return Result.failure(
                IllegalStateException("Explicit confirmation is required before overwriting existing local data.")
            )
        }
        return when (inspection.archiveKind) {
            BackupArchiveKind.ZIP_COMPLETE -> {
                val staged = inspection.stagedFile
                    ?: return Result.failure(IllegalStateException("Staged ZIP file is no longer available."))
                restoreFromZipFile(
                    landlordId = landlordId,
                    zipFile = staged,
                    mode = mode,
                    confirmOverwrite = confirmOverwrite,
                    onReconcileReminders = onReconcileReminders,
                    onProgress = onProgress
                )
            }
            BackupArchiveKind.LEGACY_JSON -> {
                val jsonText = inspection.legacyJsonText
                    ?: return Result.failure(IllegalStateException("Legacy JSON payload is missing."))
                restoreFromLegacyJson(
                    landlordId = landlordId,
                    jsonText = jsonText,
                    mode = mode,
                    confirmOverwrite = confirmOverwrite,
                    onReconcileReminders = onReconcileReminders,
                    onProgress = onProgress
                )
            }
        }
    }

    suspend fun restoreFromZipFile(
        landlordId: String,
        zipFile: File,
        mode: RestoreMode,
        confirmOverwrite: Boolean,
        onReconcileReminders: suspend () -> Unit = {},
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteRestoreReport> {
        return try {
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.INSPECTING_ARCHIVE,
                    completedItems = 0,
                    totalItems = 1,
                    message = "Validating ZIP archive & ownership…"
                )
            )
            val existingCount = countExistingLocalBusinessRecords(landlordId)
            if (mode == RestoreMode.OVERWRITE_EXISTING && existingCount > 0 && !confirmOverwrite) {
                return Result.failure(
                    IllegalStateException("Explicit confirmation is required before overwriting existing local data.")
                )
            }

            val verification = verifyZipIntegrity(zipFile, expectedLandlordId = landlordId)
            val backupRoot = verification.backupJson
                ?: return Result.failure(IllegalArgumentException(verification.errorMessage ?: "Missing backup.json in ZIP."))
            if (backupRoot.optString("landlordId") != landlordId) {
                return Result.failure(SecurityException("Backup belongs to a different landlord account."))
            }

            // 1. Extract & verify all attachment binaries BEFORE mutating database
            val manifestEntries = verification.manifestEntries
            val missingOrFailed = verification.mismatchedEntries.toMutableList()
            val restoredDocFiles = mutableMapOf<String, File>()       // documentId -> local File
            val restoredPropPhotoFiles = mutableMapOf<String, File>() // propertyId -> local File
            val restoredTenantPhotoFiles = mutableMapOf<String, File>() // tenantId -> local File
            var restoredLandlordPhotoFile: File? = null
            var restoredOwnerPaymentQr: AttachmentStorageManager.PersistedQrImage? = null
            val restoredReceiptPdfFiles = mutableMapOf<String, File>() // receiptId -> local File

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.EXTRACTING_ATTACHMENTS,
                    completedItems = 0,
                    totalItems = manifestEntries.size.coerceAtLeast(1),
                    message = "Extracting ${manifestEntries.size} attachment(s)…"
                )
            )

            ZipFile(zipFile).use { zf ->
                manifestEntries.forEachIndexed { idx, entry ->
                    onProgress(
                        BackupOperationProgress(
                            phase = BackupProgressPhase.EXTRACTING_ATTACHMENTS,
                            completedItems = idx,
                            totalItems = manifestEntries.size.coerceAtLeast(1),
                            message = "Extracting ${entry.originalFilename} (${idx + 1}/${manifestEntries.size})"
                        )
                    )
                    if (!isSafeZipAttachmentPath(entry.zipPath)) {
                        missingOrFailed += MissingAttachmentReport(
                            attachmentId = entry.attachmentId,
                            fileName = entry.originalFilename,
                            category = entry.fileCategory,
                            reason = "Unsafe attachment path rejected (${entry.zipPath})."
                        )
                        return@forEachIndexed
                    }
                    val ze = zf.getEntry(entry.zipPath)
                    if (ze == null) {
                        missingOrFailed += MissingAttachmentReport(
                            attachmentId = entry.attachmentId,
                            fileName = entry.originalFilename,
                            category = entry.fileCategory,
                            reason = "Attachment missing from ZIP archive (${entry.zipPath})."
                        )
                        return@forEachIndexed
                    }
                    val bytes = readZipEntryBounded(zf, ze, MAX_ZIP_ATTACHMENT_BYTES)
                    val actualChecksum = AttachmentStorageManager.sha256Hex(bytes)
                    if (bytes.size.toLong() != entry.fileSize || actualChecksum != entry.checksum) {
                        missingOrFailed += MissingAttachmentReport(
                            attachmentId = entry.attachmentId,
                            fileName = entry.originalFilename,
                            category = entry.fileCategory,
                            reason = "Checksum or size mismatch during restore extraction."
                        )
                        return@forEachIndexed
                    }

                    when (entry.sourceType) {
                        "DOCUMENT" -> {
                            val docId = entry.documentId ?: entry.attachmentId
                            val persisted = AttachmentStorageManager.persistDocumentBytes(
                                context = context,
                                documentId = docId,
                                fileName = entry.originalFilename,
                                bytes = bytes,
                                mimeType = entry.mimeType,
                                cloudPath = entry.firebaseStoragePath
                            )
                            if (persisted != null) {
                                restoredDocFiles[docId] = persisted.file
                            } else {
                                missingOrFailed += MissingAttachmentReport(
                                    attachmentId = entry.attachmentId,
                                    fileName = entry.originalFilename,
                                    category = entry.fileCategory,
                                    reason = "Unable to persist restored attachment to app storage."
                                )
                            }
                        }
                        "PROPERTY_PHOTO" -> {
                            val propId = entry.propertyId ?: entry.attachmentId.removePrefix("prop_photo_")
                            val persisted = AttachmentStorageManager.persistEntityPhotoBytes(
                                context = context,
                                prefix = "property",
                                entityId = propId,
                                fileName = entry.originalFilename,
                                bytes = bytes,
                                mimeType = entry.mimeType,
                                cloudPath = entry.firebaseStoragePath
                            )
                            if (persisted != null) restoredPropPhotoFiles[propId] = persisted
                        }
                        "TENANT_PHOTO" -> {
                            val tenantId = entry.tenantId ?: entry.attachmentId.removePrefix("tenant_photo_")
                            val persisted = AttachmentStorageManager.persistEntityPhotoBytes(
                                context = context,
                                prefix = "tenant",
                                entityId = tenantId,
                                fileName = entry.originalFilename,
                                bytes = bytes,
                                mimeType = entry.mimeType,
                                cloudPath = entry.firebaseStoragePath
                            )
                            if (persisted != null) restoredTenantPhotoFiles[tenantId] = persisted
                        }
                        "LANDLORD_PHOTO" -> {
                            val persisted = AttachmentStorageManager.persistEntityPhotoBytes(
                                context = context,
                                prefix = "landlord_avatar",
                                entityId = landlordId,
                                fileName = entry.originalFilename,
                                bytes = bytes,
                                mimeType = entry.mimeType,
                                cloudPath = entry.firebaseStoragePath
                            )
                            if (persisted != null) restoredLandlordPhotoFile = persisted
                        }
                        "OWNER_PAYMENT_QR" -> {
                            val persisted = AttachmentStorageManager.persistOwnerPaymentQrBytes(
                                context = context,
                                landlordId = landlordId,
                                bytes = bytes
                            ).getOrNull()
                            if (persisted != null) {
                                restoredOwnerPaymentQr = persisted
                            } else {
                                missingOrFailed += MissingAttachmentReport(
                                    attachmentId = entry.attachmentId,
                                    fileName = entry.originalFilename,
                                    category = entry.fileCategory,
                                    reason = "Unable to persist restored Payment QR image to local app storage."
                                )
                            }
                        }
                        "RECEIPT_PDF" -> {
                            val receiptId = entry.receiptId ?: entry.attachmentId.removePrefix("receipt_pdf_")
                            val docId = "rcpt_$receiptId"
                            val persisted = AttachmentStorageManager.persistDocumentBytes(
                                context = context,
                                documentId = docId,
                                fileName = entry.originalFilename,
                                bytes = bytes,
                                mimeType = "application/pdf",
                                cloudPath = entry.firebaseStoragePath
                            )
                            if (persisted != null) restoredReceiptPdfFiles[receiptId] = persisted.file
                        }
                    }
                }
            }

            // Detect any DocumentEntity in backup.json whose attachment binary was NOT restored
            val docsArr = backupRoot.optJSONArray("documents") ?: JSONArray()
            for (i in 0 until docsArr.length()) {
                val d = docsArr.getJSONObject(i)
                val docId = d.getString("documentId")
                if (!restoredDocFiles.containsKey(docId)) {
                    // Check if maybe it was missing from ZIP during backup creation
                    val alreadyListed = missingOrFailed.any { it.attachmentId == docId }
                    if (!alreadyListed) {
                        val fileName = d.optString("fileName", docId)
                        val docType = d.optString("documentType", "OTHER")
                        val localFallback = AttachmentStorageManager.findReadableLocalFileForDocument(
                            context,
                            DocumentEntity(
                                documentId = docId,
                                landlordId = landlordId,
                                documentType = docType,
                                fileName = fileName,
                                storagePath = d.optString("storagePath", ""),
                                mimeType = d.optString("mimeType", "application/octet-stream"),
                                fileSize = d.optLong("fileSize", 0L),
                                uploadedAt = d.optLong("uploadedAt", System.currentTimeMillis()),
                                uploadStatus = "LOCAL_ONLY"
                            )
                        )
                        if (localFallback != null) {
                            restoredDocFiles[docId] = localFallback
                        } else {
                            missingOrFailed += MissingAttachmentReport(
                                attachmentId = docId,
                                fileName = fileName,
                                category = folderForDocumentType(docType),
                                reason = "Attachment binary was absent from backup ZIP and not found in local storage."
                            )
                        }
                    }
                }
            }

            // 2. Restore database atomically inside Room transaction
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.RESTORING_DATABASE,
                    completedItems = 0,
                    totalItems = 1,
                    message = "Restoring all database records…"
                )
            )

            val restoredCounts = applyJsonRecordsInTransaction(
                landlordId = landlordId,
                root = backupRoot,
                mode = mode,
                restoredDocFiles = restoredDocFiles,
                restoredPropPhotoFiles = restoredPropPhotoFiles,
                restoredTenantPhotoFiles = restoredTenantPhotoFiles,
                restoredLandlordPhotoFile = restoredLandlordPhotoFile,
                restoredOwnerPaymentQr = restoredOwnerPaymentQr,
                restoredReceiptPdfFiles = restoredReceiptPdfFiles
            )

            // 3. Reconcile reminders
            onReconcileReminders()

            // 4. Queue Firestore metadata sync for restored documents (attachments remain local-only)
            if (restoredDocFiles.isNotEmpty()) {
                val allDocs = db.documentNotificationSyncDao().getDocuments(landlordId)
                for (doc in allDocs.filter { restoredDocFiles.containsKey(it.documentId) }) {
                    val localFile = restoredDocFiles[doc.documentId]
                    val normalized = doc.copy(
                        storagePath = localFile?.absolutePath ?: doc.storagePath,
                        uploadStatus = "LOCAL_ONLY"
                    )
                    db.documentNotificationSyncDao().upsertDocument(normalized)
                    enqueueDocSync(landlordId, normalized)
                }
            }

            // 5. Verify restored DB counts & financial reconciliation integrity
            val verifiedInDb = verifyRestoredCountsInDb(landlordId, backupRoot, mode)
            val reconciliation = buildLocalReconciliationReport(landlordId)
            val totalRestored = restoredCounts.totalCoreRecords
            val totalRestoredAttachments = restoredDocFiles.size + restoredPropPhotoFiles.size +
                restoredTenantPhotoFiles.size + (if (restoredLandlordPhotoFile != null) 1 else 0) +
                (if (restoredOwnerPaymentQr != null) 1 else 0) + restoredReceiptPdfFiles.size

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.COMPLETED,
                    completedItems = 1,
                    totalItems = 1,
                    message = "Restore completed ($totalRestored records, $totalRestoredAttachments attachments)."
                )
            )

            Result.success(
                CompleteRestoreReport(
                    archiveKind = BackupArchiveKind.ZIP_COMPLETE,
                    mode = mode,
                    restoredCounts = restoredCounts,
                    totalRestoredRecords = totalRestored,
                    attachmentsExpected = manifestEntries.size.coerceAtLeast(restoredDocFiles.size),
                    attachmentsRestored = totalRestoredAttachments,
                    attachmentsUploadedToCloud = 0,
                    attachmentsQueuedForCloud = 0,
                    missingOrFailedAttachments = missingOrFailed,
                    verifiedInDatabase = verifiedInDb,
                    reconciliationReport = reconciliation
                )
            )
        } catch (e: Exception) {
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.FAILED,
                    completedItems = 0,
                    totalItems = 1,
                    message = e.message ?: "ZIP restore failed."
                )
            )
            Result.failure(e)
        }
    }

    /**
     * Restores from a legacy JSON backup file, recovering any attachments present locally
     * and explicitly listing unrecoverable attachments instead of hiding losses.
     */
    suspend fun restoreFromLegacyJson(
        landlordId: String,
        jsonText: String,
        mode: RestoreMode,
        confirmOverwrite: Boolean,
        onReconcileReminders: suspend () -> Unit = {},
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteRestoreReport> {
        return try {
            val existingCount = countExistingLocalBusinessRecords(landlordId)
            if (mode == RestoreMode.OVERWRITE_EXISTING && existingCount > 0 && !confirmOverwrite) {
                return Result.failure(
                    IllegalStateException("Explicit confirmation is required before overwriting existing local data.")
                )
            }
            val root = JSONObject(jsonText)
            val version = root.optInt("backupVersion", -1)
            if (version !in 1..ZIP_BACKUP_VERSION || root.optString("app") != BACKUP_APP_ID) {
                return Result.failure(IllegalArgumentException("Unsupported or corrupted RentBillBook backup file."))
            }
            if (root.optString("landlordId") != landlordId) {
                return Result.failure(SecurityException("Backup belongs to a different landlord account and cannot be restored here."))
            }

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.EXTRACTING_ATTACHMENTS,
                    completedItems = 0,
                    totalItems = 1,
                    message = "Checking local attachment availability for legacy JSON backup…"
                )
            )

            val missingOrFailed = mutableListOf<MissingAttachmentReport>()
            val recoveredDocFiles = mutableMapOf<String, File>()
            val recoveredPropPhotoFiles = mutableMapOf<String, File>()
            val recoveredTenantPhotoFiles = mutableMapOf<String, File>()

            val docsArr = root.optJSONArray("documents") ?: JSONArray()
            for (i in 0 until docsArr.length()) {
                val d = docsArr.getJSONObject(i)
                val docId = d.getString("documentId")
                val docType = d.optString("documentType", "OTHER")
                val fileName = d.optString("fileName", docId)
                val storagePath = d.optString("storagePath", "")
                val mimeType = d.optString("mimeType", "application/octet-stream")
                val dummyDoc = DocumentEntity(
                    documentId = docId,
                    landlordId = landlordId,
                    documentType = docType,
                    fileName = fileName,
                    storagePath = storagePath,
                    mimeType = mimeType,
                    fileSize = d.optLong("fileSize", 0L),
                    uploadedAt = d.optLong("uploadedAt", System.currentTimeMillis()),
                    uploadStatus = "LOCAL_ONLY"
                )
                val localFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, dummyDoc)
                if (localFile != null) {
                    recoveredDocFiles[docId] = localFile
                } else {
                    missingOrFailed += MissingAttachmentReport(
                        attachmentId = docId,
                        fileName = fileName,
                        category = folderForDocumentType(docType),
                        reason = "Legacy JSON backup contains metadata only; binary was not found in local storage."
                    )
                }
            }

            // Also check property & tenant photos referenced in legacy JSON
            val propsArr = root.optJSONArray("properties") ?: JSONArray()
            for (i in 0 until propsArr.length()) {
                val p = propsArr.getJSONObject(i)
                val propId = p.getString("propertyId")
                val photoPath = p.optString("photoPath").ifBlank { null } ?: continue
                val local = AttachmentStorageManager.findReadableLocalFileForPath(context, photoPath, "property", propId)
                if (local != null) {
                    recoveredPropPhotoFiles[propId] = local
                } else {
                    missingOrFailed += MissingAttachmentReport(
                        attachmentId = "prop_photo_$propId",
                        fileName = photoPath.substringAfterLast('/'),
                        category = "properties",
                        reason = "Legacy JSON backup does not bundle property photo binaries."
                    )
                }
            }

            val tenantsArr = root.optJSONArray("tenants") ?: JSONArray()
            for (i in 0 until tenantsArr.length()) {
                val t = tenantsArr.getJSONObject(i)
                val tenantId = t.getString("tenantId")
                val photoPath = t.optString("profilePhotoPath").ifBlank { null } ?: continue
                val local = AttachmentStorageManager.findReadableLocalFileForPath(context, photoPath, "tenant", tenantId)
                if (local != null) {
                    recoveredTenantPhotoFiles[tenantId] = local
                } else {
                    missingOrFailed += MissingAttachmentReport(
                        attachmentId = "tenant_photo_$tenantId",
                        fileName = photoPath.substringAfterLast('/'),
                        category = "tenant_photos",
                        reason = "Legacy JSON backup does not bundle tenant photo binaries."
                    )
                }
            }

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.RESTORING_DATABASE,
                    completedItems = 0,
                    totalItems = 1,
                    message = "Restoring database records from legacy JSON backup…"
                )
            )

            val restoredCounts = applyJsonRecordsInTransaction(
                landlordId = landlordId,
                root = root,
                mode = mode,
                restoredDocFiles = recoveredDocFiles,
                restoredPropPhotoFiles = recoveredPropPhotoFiles,
                restoredTenantPhotoFiles = recoveredTenantPhotoFiles,
                restoredLandlordPhotoFile = null,
                restoredOwnerPaymentQr = null,
                restoredReceiptPdfFiles = emptyMap()
            )

            onReconcileReminders()

            val verifiedInDb = verifyRestoredCountsInDb(landlordId, root, mode)
            val reconciliation = buildLocalReconciliationReport(landlordId)
            val expectedCount = docsArr.length() + recoveredPropPhotoFiles.size + recoveredTenantPhotoFiles.size

            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.COMPLETED,
                    completedItems = 1,
                    totalItems = 1,
                    message = "Legacy JSON restore finished."
                )
            )

            Result.success(
                CompleteRestoreReport(
                    archiveKind = BackupArchiveKind.LEGACY_JSON,
                    mode = mode,
                    restoredCounts = restoredCounts,
                    totalRestoredRecords = restoredCounts.totalCoreRecords,
                    attachmentsExpected = expectedCount,
                    attachmentsRestored = recoveredDocFiles.size + recoveredPropPhotoFiles.size + recoveredTenantPhotoFiles.size,
                    attachmentsUploadedToCloud = 0,
                    attachmentsQueuedForCloud = 0,
                    missingOrFailedAttachments = missingOrFailed,
                    verifiedInDatabase = verifiedInDb,
                    reconciliationReport = reconciliation
                )
            )
        } catch (e: Exception) {
            onProgress(
                BackupOperationProgress(
                    phase = BackupProgressPhase.FAILED,
                    completedItems = 0,
                    totalItems = 1,
                    message = e.message ?: "Legacy JSON restore failed."
                )
            )
            Result.failure(e)
        }
    }

    private suspend fun applyJsonRecordsInTransaction(
        landlordId: String,
        root: JSONObject,
        mode: RestoreMode,
        restoredDocFiles: Map<String, File>,
        restoredPropPhotoFiles: Map<String, File>,
        restoredTenantPhotoFiles: Map<String, File>,
        restoredLandlordPhotoFile: File?,
        restoredOwnerPaymentQr: AttachmentStorageManager.PersistedQrImage? = null,
        restoredReceiptPdfFiles: Map<String, File>
    ): BackupRecordCounts {
        var counts = BackupRecordCounts()

        db.withTransaction {
            if (mode == RestoreMode.OVERWRITE_EXISTING) {
                clearLandlordBusinessTablesOnly(landlordId)
            }

            // Optional landlord profile & Payment QR non-secret metadata restore (never overwrite PIN hashes/salts)
            val lJson = root.optJSONObject("landlord")
            val qrJson = root.optJSONObject("paymentQrSettings")
            if (lJson != null || qrJson != null || restoredOwnerPaymentQr != null) {
                val existingLandlord = db.landlordDao().getLandlord(landlordId)
                if (existingLandlord != null) {
                    fun optPaymentStr(key: String): String? {
                        val fromLandlord = lJson?.takeIf { it.has(key) && !it.isNull(key) }
                            ?.optString(key)?.trim()?.ifBlank { null }
                        if (fromLandlord != null) return fromLandlord
                        return qrJson?.takeIf { it.has(key) && !it.isNull(key) }
                            ?.optString(key)?.trim()?.ifBlank { null }
                    }

                    val backupOwnerName = optPaymentStr("paymentOwnerName")
                    val backupUpiId = optPaymentStr("paymentUpiId")
                    val backupInstructions = optPaymentStr("paymentInstructions")

                    val finalOwnerName = if (mode == RestoreMode.OVERWRITE_EXISTING) {
                        backupOwnerName
                    } else {
                        existingLandlord.paymentOwnerName ?: backupOwnerName
                    }
                    val finalUpiId = if (mode == RestoreMode.OVERWRITE_EXISTING) {
                        backupUpiId
                    } else {
                        existingLandlord.paymentUpiId ?: backupUpiId
                    }
                    val finalInstructions = if (mode == RestoreMode.OVERWRITE_EXISTING) {
                        backupInstructions
                    } else {
                        existingLandlord.paymentInstructions ?: backupInstructions
                    }

                    val (finalQrPath, finalQrName, finalQrMime, finalQrSize, finalQrSha) = when {
                        restoredOwnerPaymentQr != null && (mode == RestoreMode.OVERWRITE_EXISTING || existingLandlord.paymentQrImagePath.isNullOrBlank()) -> {
                            listOf(
                                restoredOwnerPaymentQr.file.absolutePath,
                                restoredOwnerPaymentQr.fileName,
                                restoredOwnerPaymentQr.mimeType,
                                restoredOwnerPaymentQr.fileSizeBytes,
                                restoredOwnerPaymentQr.sha256
                            )
                        }
                        mode == RestoreMode.OVERWRITE_EXISTING -> {
                            // Clear any stale local QR files if overwrite backup had no QR image
                            AttachmentStorageManager.deleteOwnerPaymentQrFiles(context, landlordId)
                            listOf(null, null, null, null, null)
                        }
                        else -> {
                            listOf(
                                existingLandlord.paymentQrImagePath,
                                existingLandlord.paymentQrFileName,
                                existingLandlord.paymentQrMimeType,
                                existingLandlord.paymentQrFileSize,
                                existingLandlord.paymentQrSha256
                            )
                        }
                    }

                    val restoredPhoto = restoredLandlordPhotoFile?.absolutePath
                        ?: lJson?.optString("profilePhotoPath")?.ifBlank { null }
                        ?: existingLandlord.profilePhotoPath

                    val updatedLandlord = existingLandlord.copy(
                        fullName = if (mode == RestoreMode.OVERWRITE_EXISTING) {
                            lJson?.optString("fullName")?.ifBlank { existingLandlord.fullName }
                                ?: existingLandlord.fullName
                        } else {
                            existingLandlord.fullName
                        },
                        phone = lJson?.optString("phone")?.ifBlank { null } ?: existingLandlord.phone,
                        profilePhotoPath = restoredPhoto,
                        preferredLanguage = lJson?.optString("preferredLanguage")?.ifBlank { existingLandlord.preferredLanguage }
                            ?: existingLandlord.preferredLanguage,
                        paymentOwnerName = finalOwnerName,
                        paymentUpiId = finalUpiId,
                        paymentInstructions = finalInstructions,
                        paymentQrImagePath = finalQrPath as? String,
                        paymentQrFileName = finalQrName as? String,
                        paymentQrMimeType = finalQrMime as? String,
                        paymentQrFileSize = finalQrSize as? Long,
                        paymentQrSha256 = finalQrSha as? String,
                        updatedAt = System.currentTimeMillis()
                    )
                    db.landlordDao().upsert(updatedLandlord)

                    enqueueSyncInTx(landlordId, "LANDLORD", landlordId, "UPDATE", JSONObject().apply {
                        put("fullName", updatedLandlord.fullName)
                        put("email", updatedLandlord.email)
                        put("phone", updatedLandlord.phone ?: JSONObject.NULL)
                        put("preferredLanguage", updatedLandlord.preferredLanguage)
                        put("accountStatus", updatedLandlord.accountStatus)
                        put("paymentOwnerName", updatedLandlord.paymentOwnerName ?: JSONObject.NULL)
                        put("paymentUpiId", updatedLandlord.paymentUpiId ?: JSONObject.NULL)
                        put("paymentInstructions", updatedLandlord.paymentInstructions ?: JSONObject.NULL)
                        put("paymentQrFileName", updatedLandlord.paymentQrFileName ?: JSONObject.NULL)
                        put("paymentQrMimeType", updatedLandlord.paymentQrMimeType ?: JSONObject.NULL)
                        put("paymentQrFileSize", updatedLandlord.paymentQrFileSize ?: JSONObject.NULL)
                        put("paymentQrSha256", updatedLandlord.paymentQrSha256 ?: JSONObject.NULL)
                    })
                }
            }

            // Precompute fallback property electricity rate for V1 backups lacking defaultElectricityRatePaise
            val v1FallbackRateByProp = HashMap<String, Long>()
            val ratesPreviewArr = root.optJSONArray("rateHistory") ?: JSONArray()
            val latestPropRateTime = HashMap<String, String>()
            for (i in 0 until ratesPreviewArr.length()) {
                val r = ratesPreviewArr.getJSONObject(i)
                if (r.optString("rateType") == "PROPERTY_DEFAULT" && r.optLong("amountPaise", 0L) > 0L) {
                    val pid = r.optString("propertyId")
                    val eff = r.optString("effectiveFrom")
                    if (pid.isNotBlank() && eff >= (latestPropRateTime[pid] ?: "")) {
                        latestPropRateTime[pid] = eff
                        v1FallbackRateByProp[pid] = r.optLong("amountPaise", 0L)
                    }
                }
            }
            val unitsPreviewArr = root.optJSONArray("units") ?: JSONArray()
            val unitRatesByProp = HashMap<String, MutableSet<Long>>()
            for (i in 0 until unitsPreviewArr.length()) {
                val u = unitsPreviewArr.getJSONObject(i)
                val pid = u.optString("propertyId")
                val rate = u.optLong("electricityRatePaise", 0L)
                if (pid.isNotBlank() && rate > 0L) {
                    unitRatesByProp.getOrPut(pid) { HashSet() }.add(rate)
                }
            }

            // 1. Properties
            var propCount = 0
            val propsArr = root.optJSONArray("properties") ?: JSONArray()
            for (i in 0 until propsArr.length()) {
                val p = propsArr.getJSONObject(i)
                val id = p.getString("propertyId")
                val existing = db.propertyUnitDao().getProperty(landlordId, id)
                if (existing == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val photoPath = restoredPropPhotoFiles[id]?.absolutePath
                        ?: p.optString("photoPath").ifBlank { null }
                    val explicitRate = if (p.has("defaultElectricityRatePaise") && !p.isNull("defaultElectricityRatePaise")) {
                        p.optLong("defaultElectricityRatePaise", 0L)
                    } else 0L
                    val derivedRate = when {
                        explicitRate > 0L -> explicitRate
                        (v1FallbackRateByProp[id] ?: 0L) > 0L -> v1FallbackRateByProp[id] ?: 0L
                        unitRatesByProp[id]?.size == 1 -> unitRatesByProp[id]!!.first()
                        else -> 0L
                    }
                    val entity = PropertyEntity(
                        propertyId = id,
                        landlordId = landlordId,
                        propertyName = p.getString("propertyName"),
                        address = p.getString("address"),
                        propertyType = p.optString("propertyType", "Residential Building"),
                        totalUnits = p.optInt("totalUnits", 0),
                        floorCount = if (p.has("floorCount") && !p.isNull("floorCount")) p.getInt("floorCount") else null,
                        defaultElectricityRatePaise = maxOf(0L, derivedRate),
                        photoPath = photoPath,
                        notes = p.optString("notes").ifBlank { null },
                        createdAt = p.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = p.optLong("updatedAt", System.currentTimeMillis()),
                        isActive = p.optBoolean("isActive", true)
                    )
                    db.propertyUnitDao().upsertProperty(entity)
                    enqueueSyncInTx(landlordId, "PROPERTY", id, "CREATE", JSONObject().apply {
                        put("propertyName", entity.propertyName)
                        put("address", entity.address)
                        put("propertyType", entity.propertyType)
                        put("totalUnits", entity.totalUnits)
                        put("defaultElectricityRatePaise", entity.defaultElectricityRatePaise)
                        if (entity.floorCount != null) put("floorCount", entity.floorCount)
                        if (entity.photoPath != null) put("photoPath", entity.photoPath)
                        if (entity.notes != null) put("notes", entity.notes)
                        put("active", entity.isActive)
                    })
                    propCount++
                } else if (restoredPropPhotoFiles.containsKey(id) && existing.photoPath.isNullOrBlank()) {
                    db.propertyUnitDao().upsertProperty(existing.copy(photoPath = restoredPropPhotoFiles[id]?.absolutePath))
                }
            }

            // 2. Units
            var unitCount = 0
            val unitsArr = root.optJSONArray("units") ?: JSONArray()
            for (i in 0 until unitsArr.length()) {
                val u = unitsArr.getJSONObject(i)
                val id = u.getString("unitId")
                if (db.propertyUnitDao().getUnit(landlordId, id) == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = UnitEntity(
                        unitId = id,
                        landlordId = landlordId,
                        propertyId = u.getString("propertyId"),
                        unitName = u.getString("unitName"),
                        unitType = u.optString("unitType", "ROOM"),
                        floor = u.optString("floor").ifBlank { null },
                        monthlyRentPaise = u.getLong("monthlyRentPaise"),
                        electricityRatePaise = u.getLong("electricityRatePaise"),
                        meterApplicable = u.optBoolean("meterApplicable", true),
                        meterNumber = u.optString("meterNumber").ifBlank { null },
                        occupancyStatus = u.optString("occupancyStatus", "VACANT"),
                        notes = u.optString("notes").ifBlank { null },
                        isActive = u.optBoolean("isActive", true),
                        createdAt = u.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = u.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.propertyUnitDao().upsertUnit(entity)
                    enqueueSyncInTx(landlordId, "UNIT", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId)
                        put("unitName", entity.unitName)
                        put("unitType", entity.unitType)
                        if (entity.floor != null) put("floor", entity.floor)
                        put("monthlyRentPaise", entity.monthlyRentPaise)
                        put("electricityRatePaise", entity.electricityRatePaise)
                        put("meterApplicable", entity.meterApplicable)
                        if (entity.meterNumber != null) put("meterNumber", entity.meterNumber)
                        put("occupancyStatus", entity.occupancyStatus)
                        put("active", entity.isActive)
                    })
                    unitCount++
                }
            }

            // 3. Meters
            var meterCount = 0
            val existingMeterIds = db.propertyUnitDao().getMeters(landlordId).map { it.meterId }.toHashSet()
            val metersArr = root.optJSONArray("meters") ?: JSONArray()
            for (i in 0 until metersArr.length()) {
                val m = metersArr.getJSONObject(i)
                val id = m.getString("meterId")
                if (existingMeterIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = MeterEntity(
                        meterId = id,
                        landlordId = landlordId,
                        unitId = m.getString("unitId"),
                        meterNumber = m.getString("meterNumber"),
                        isActive = m.optBoolean("isActive", true),
                        createdAt = m.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.propertyUnitDao().upsertMeter(entity)
                    meterCount++
                }
            }

            // 4. Tenants
            var tenantCount = 0
            val tenantsArr = root.optJSONArray("tenants") ?: JSONArray()
            for (i in 0 until tenantsArr.length()) {
                val t = tenantsArr.getJSONObject(i)
                val id = t.getString("tenantId")
                val existing = db.tenantTenancyDao().getTenant(landlordId, id)
                if (existing == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val photoPath = restoredTenantPhotoFiles[id]?.absolutePath
                        ?: t.optString("profilePhotoPath").ifBlank { null }
                    val entity = TenantEntity(
                        tenantId = id,
                        landlordId = landlordId,
                        fullName = t.getString("fullName"),
                        mobileNumber = t.getString("mobileNumber"),
                        tenantType = t.optString("tenantType", "INDIVIDUAL"),
                        memberCount = t.optInt("memberCount", 1),
                        profilePhotoPath = photoPath,
                        notes = t.optString("notes").ifBlank { null },
                        isActive = t.optBoolean("isActive", true),
                        createdAt = t.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = t.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertTenant(entity)
                    enqueueSyncInTx(landlordId, "TENANT", id, "CREATE", JSONObject().apply {
                        put("fullName", entity.fullName)
                        put("mobileNumber", entity.mobileNumber)
                        put("tenantType", entity.tenantType)
                        put("memberCount", entity.memberCount)
                        if (entity.profilePhotoPath != null) put("profilePhotoPath", entity.profilePhotoPath)
                        if (entity.notes != null) put("notes", entity.notes)
                        put("active", entity.isActive)
                    })
                    tenantCount++
                } else if (restoredTenantPhotoFiles.containsKey(id) && existing.profilePhotoPath.isNullOrBlank()) {
                    db.tenantTenancyDao().upsertTenant(existing.copy(profilePhotoPath = restoredTenantPhotoFiles[id]?.absolutePath))
                }
            }

            // 5. Tenancies
            var tenancyCount = 0
            val tenanciesArr = root.optJSONArray("tenancies") ?: JSONArray()
            for (i in 0 until tenanciesArr.length()) {
                val tc = tenanciesArr.getJSONObject(i)
                val id = tc.getString("tenancyId")
                if (db.tenantTenancyDao().getTenancy(landlordId, id) == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val depAmt = tc.optLong("depositAmountPaise", 0L)
                    val depStatus = tc.optString("depositStatus").ifBlank { if (depAmt > 0L) "PAID" else "UNPAID" }
                    val entity = TenancyEntity(
                        tenancyId = id,
                        landlordId = landlordId,
                        propertyId = tc.getString("propertyId"),
                        unitId = tc.getString("unitId"),
                        tenantId = tc.getString("tenantId"),
                        moveInDate = tc.getString("moveInDate"),
                        moveOutDate = tc.optString("moveOutDate").ifBlank { null },
                        monthlyRentPaise = tc.getLong("monthlyRentPaise"),
                        electricityRatePaise = tc.getLong("electricityRatePaise"),
                        initialMeterReading = tc.optLong("initialMeterReading", 0L),
                        initialReadingDocumentId = tc.optString("initialReadingDocumentId").ifBlank { null },
                        depositAmountPaise = if (depStatus == "PAID") depAmt else 0L,
                        depositReceivedDate = if (depStatus == "PAID") tc.optString("depositReceivedDate").ifBlank { null } else null,
                        depositStatus = depStatus,
                        tenancyStatus = tc.optString("tenancyStatus", "ACTIVE"),
                        notes = tc.optString("notes").ifBlank { null },
                        createdAt = tc.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = tc.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertTenancy(entity)
                    enqueueSyncInTx(landlordId, "TENANCY", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId)
                        put("unitId", entity.unitId)
                        put("tenantId", entity.tenantId)
                        put("moveInDate", entity.moveInDate)
                        if (entity.moveOutDate != null) put("moveOutDate", entity.moveOutDate)
                        put("monthlyRentPaise", entity.monthlyRentPaise)
                        put("electricityRatePaise", entity.electricityRatePaise)
                        put("initialMeterReading", entity.initialMeterReading)
                        if (entity.initialReadingDocumentId != null) put("initialReadingDocumentId", entity.initialReadingDocumentId)
                        put("depositAmountPaise", entity.depositAmountPaise)
                        if (entity.depositReceivedDate != null) put("depositReceivedDate", entity.depositReceivedDate)
                        put("depositStatus", entity.depositStatus)
                        put("tenancyStatus", entity.tenancyStatus)
                    })
                    tenancyCount++
                }
            }

            // 6. Rate History
            var rateCount = 0
            val existingRateIds = db.electricityDao().getRateHistory(landlordId).map { it.rateId }.toHashSet()
            val ratesArr = root.optJSONArray("rateHistory") ?: JSONArray()
            for (i in 0 until ratesArr.length()) {
                val r = ratesArr.getJSONObject(i)
                val id = r.getString("rateId")
                if (existingRateIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = RateHistoryEntity(
                        rateId = id,
                        landlordId = landlordId,
                        propertyId = r.getString("propertyId"),
                        unitId = r.optString("unitId").ifBlank { null },
                        rateType = r.optString("rateType", "PROPERTY_DEFAULT"),
                        amountPaise = r.getLong("amountPaise"),
                        effectiveFrom = r.getString("effectiveFrom"),
                        effectiveTo = r.optString("effectiveTo").ifBlank { null },
                        createdAt = r.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.electricityDao().upsertRate(entity)
                    enqueueSyncInTx(landlordId, "RATE_HISTORY", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId)
                        if (entity.unitId != null) put("unitId", entity.unitId)
                        put("rateType", entity.rateType)
                        put("amountPaise", entity.amountPaise)
                        put("effectiveFrom", entity.effectiveFrom)
                    })
                    rateCount++
                }
            }

            // 7. Meter Readings
            var readingCount = 0
            val readingsArr = root.optJSONArray("meterReadings") ?: JSONArray()
            for (i in 0 until readingsArr.length()) {
                val mr = readingsArr.getJSONObject(i)
                val id = mr.getString("readingId")
                if (db.electricityDao().getReading(landlordId, id) == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = MeterReadingEntity(
                        readingId = id,
                        landlordId = landlordId,
                        propertyId = mr.getString("propertyId"),
                        unitId = mr.getString("unitId"),
                        tenancyId = mr.getString("tenancyId"),
                        previousReading = mr.getLong("previousReading"),
                        currentReading = mr.getLong("currentReading"),
                        unitsConsumed = mr.getLong("unitsConsumed"),
                        ratePaise = mr.getLong("ratePaise"),
                        electricityAmountPaise = mr.getLong("electricityAmountPaise"),
                        readingDate = mr.getString("readingDate"),
                        photoDocumentId = mr.optString("photoDocumentId").ifBlank { null },
                        billId = mr.optString("billId").ifBlank { null },
                        createdAt = mr.optLong("createdAt", System.currentTimeMillis()),
                        correctionStatus = mr.optString("correctionStatus", "NORMAL"),
                        billingPeriodStart = mr.optString("billingPeriodStart").ifBlank { null },
                        billingPeriodEnd = mr.optString("billingPeriodEnd").ifBlank { null }
                    )
                    db.electricityDao().upsertReading(entity)
                    enqueueSyncInTx(landlordId, "METER_READING", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId)
                        put("unitId", entity.unitId)
                        put("tenancyId", entity.tenancyId)
                        put("previousReading", entity.previousReading)
                        put("currentReading", entity.currentReading)
                        put("unitsConsumed", entity.unitsConsumed)
                        put("ratePaise", entity.ratePaise)
                        put("electricityAmountPaise", entity.electricityAmountPaise)
                        put("readingDate", entity.readingDate)
                        if (entity.photoDocumentId != null) put("photoDocumentId", entity.photoDocumentId)
                        put("correctionStatus", entity.correctionStatus)
                        if (entity.billId != null) put("billId", entity.billId)
                        if (entity.billingPeriodStart != null) put("billingPeriodStart", entity.billingPeriodStart)
                        if (entity.billingPeriodEnd != null) put("billingPeriodEnd", entity.billingPeriodEnd)
                    })
                    readingCount++
                }
            }

            // Identify units (and tenants) that have active restored payments so newly created bills on Firestore
            // start in clean pre-payment state and receive exact balances atomically per room/tenancy.
            val paymentsArr = root.optJSONArray("payments") ?: JSONArray()
            val unitsWithRestoredPayments = HashSet<String>()
            val billsWithRestoredPayments = HashSet<String>()
            for (i in 0 until paymentsArr.length()) {
                val pObj = paymentsArr.getJSONObject(i)
                val pStatus = pObj.optString("paymentStatus", "ACCEPTED")
                if (!pStatus.equals("REVERSED", ignoreCase = true) &&
                    !pStatus.equals("REJECTED", ignoreCase = true)
                ) {
                    unitsWithRestoredPayments.add(pObj.optString("unitId"))
                    billsWithRestoredPayments.add(pObj.optString("billId"))
                }
            }

            // 8. Bills
            var billCount = 0
            val billsArr = root.optJSONArray("bills") ?: JSONArray()
            for (i in 0 until billsArr.length()) {
                val b = billsArr.getJSONObject(i)
                val id = b.getString("billId")
                val tenancyId = b.getString("tenancyId")
                val periodStart = b.getString("billingPeriodStart")
                val periodEnd = b.getString("billingPeriodEnd")
                val existsById = db.billingPaymentDao().getBill(landlordId, id) != null
                val existsByPeriod = db.billingPaymentDao().findBillForPeriod(landlordId, tenancyId, periodStart, periodEnd) != null
                if ((!existsById && !existsByPeriod) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = BillEntity(
                        billId = id,
                        landlordId = landlordId,
                        billNumber = b.getString("billNumber"),
                        propertyId = b.getString("propertyId"),
                        unitId = b.getString("unitId"),
                        tenantId = b.getString("tenantId"),
                        tenancyId = tenancyId,
                        billingPeriodStart = periodStart,
                        billingPeriodEnd = periodEnd,
                        billDate = b.getString("billDate"),
                        rentAmountPaise = b.getLong("rentAmountPaise"),
                        electricityAmountPaise = b.getLong("electricityAmountPaise"),
                        previousOutstandingPaise = b.getLong("previousOutstandingPaise"),
                        totalCurrentChargesPaise = b.getLong("totalCurrentChargesPaise"),
                        totalPayablePaise = b.getLong("totalPayablePaise"),
                        totalPaidPaise = b.getLong("totalPaidPaise"),
                        remainingAmountPaise = b.getLong("remainingAmountPaise"),
                        status = b.optString("status", "NOT_PAID"),
                        calculationSnapshot = b.optString("calculationSnapshot").ifBlank { null },
                        correctionVersion = b.optInt("correctionVersion", 1),
                        createdAt = b.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = b.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.billingPaymentDao().upsertBill(entity)
                    val replayPaymentsOnCloud = entity.unitId in unitsWithRestoredPayments || entity.billId in billsWithRestoredPayments
                    val cloudInitialPaid = if (replayPaymentsOnCloud) 0L else entity.totalPaidPaise
                    val cloudInitialRemaining = if (replayPaymentsOnCloud) entity.totalPayablePaise else entity.remainingAmountPaise
                    val cloudInitialStatus = if (replayPaymentsOnCloud) "NOT_PAID" else entity.status
                    enqueueSyncInTx(landlordId, "BILL", id, "CREATE", JSONObject().apply {
                        put("billNumber", entity.billNumber)
                        put("propertyId", entity.propertyId)
                        put("unitId", entity.unitId)
                        put("tenantId", entity.tenantId)
                        put("tenancyId", entity.tenancyId)
                        put("billingPeriodStart", entity.billingPeriodStart)
                        put("billingPeriodEnd", entity.billingPeriodEnd)
                        put("billDate", entity.billDate)
                        put("rentAmountPaise", entity.rentAmountPaise)
                        put("electricityAmountPaise", entity.electricityAmountPaise)
                        put("previousOutstandingPaise", entity.previousOutstandingPaise)
                        put("totalCurrentChargesPaise", entity.totalCurrentChargesPaise)
                        put("totalPayablePaise", entity.totalPayablePaise)
                        put("totalPaidPaise", cloudInitialPaid)
                        put("remainingAmountPaise", cloudInitialRemaining)
                        put("status", cloudInitialStatus)
                        if (entity.calculationSnapshot != null) put("calculationSnapshot", entity.calculationSnapshot)
                        put("correctionVersion", entity.correctionVersion)
                    })
                    billCount++
                }
            }

            // 9. Bill Line Items
            var lineItemCount = 0
            val existingLineItemIds = db.billingPaymentDao().getAllLineItems(landlordId).map { it.lineItemId }.toHashSet()
            val lineItemsArr = root.optJSONArray("billLineItems") ?: JSONArray()
            val newLineItems = mutableListOf<BillLineItemEntity>()
            for (i in 0 until lineItemsArr.length()) {
                val li = lineItemsArr.getJSONObject(i)
                val id = li.getString("lineItemId")
                if (existingLineItemIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = BillLineItemEntity(
                        lineItemId = id,
                        landlordId = landlordId,
                        billId = li.getString("billId"),
                        itemType = li.getString("itemType"),
                        description = li.getString("description"),
                        quantity = li.optLong("quantity", 1L),
                        unitRatePaise = li.optLong("unitRatePaise", 0L),
                        amountPaise = li.getLong("amountPaise"),
                        referenceId = li.optString("referenceId").ifBlank { null }
                    )
                    newLineItems.add(entity)
                    enqueueSyncInTx(landlordId, "BILL_LINE_ITEM", id, "CREATE", JSONObject().apply {
                        put("billId", entity.billId)
                        put("itemType", entity.itemType)
                        put("description", entity.description)
                        put("quantity", entity.quantity)
                        put("unitRatePaise", entity.unitRatePaise)
                        put("amountPaise", entity.amountPaise)
                        if (entity.referenceId != null) put("referenceId", entity.referenceId)
                    })
                    lineItemCount++
                }
            }
            if (newLineItems.isNotEmpty()) {
                db.billingPaymentDao().upsertLineItems(newLineItems)
            }

            // 10. Payments (sorted chronologically so historical payments replay oldest-first)
            var paymentCount = 0
            val sortedPaymentObjects = (0 until paymentsArr.length())
                .map { paymentsArr.getJSONObject(it) }
                .sortedWith(
                    compareBy<JSONObject> { it.optString("paymentDate", "") }
                        .thenBy { it.optLong("createdAt", 0L) }
                        .thenBy { it.optString("paymentId", "") }
                )
            for (p in sortedPaymentObjects) {
                val id = p.getString("paymentId")
                val idempotencyKey = p.optString("idempotencyKey").ifBlank { "restored_$id" }
                val existsById = db.billingPaymentDao().getPayment(landlordId, id) != null
                val existsByKey = db.billingPaymentDao().getPaymentByIdempotencyKey(landlordId, idempotencyKey) != null
                if ((!existsById && !existsByKey) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = PaymentEntity(
                        paymentId = id,
                        landlordId = landlordId,
                        paymentNumber = p.getString("paymentNumber"),
                        tenantId = p.getString("tenantId"),
                        unitId = p.getString("unitId"),
                        billId = p.getString("billId"),
                        amountPaise = p.getLong("amountPaise"),
                        paymentMethod = p.optString("paymentMethod", "CASH"),
                        paymentDate = p.getString("paymentDate"),
                        recordedAt = p.optString("recordedAt", DateUtils.nowUtcIso()),
                        transactionReference = p.optString("transactionReference").ifBlank { null },
                        notes = p.optString("notes").ifBlank { null },
                        proofDocumentId = p.optString("proofDocumentId").ifBlank { null },
                        // Always start PENDING_SYNC until Firestore explicitly confirms persistence
                        syncStatus = "PENDING_SYNC",
                        paymentStatus = p.optString("paymentStatus", "ACCEPTED").ifBlank { "ACCEPTED" },
                        receiptId = p.optString("receiptId").ifBlank { null },
                        idempotencyKey = idempotencyKey,
                        createdAt = p.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.billingPaymentDao().upsertPayment(entity)
                    enqueueSyncInTx(landlordId, "PAYMENT", id, "CREATE", JSONObject().apply {
                        put("paymentNumber", entity.paymentNumber)
                        put("tenantId", entity.tenantId)
                        put("unitId", entity.unitId)
                        put("billId", entity.billId)
                        put("amountPaise", entity.amountPaise)
                        put("paymentMethod", entity.paymentMethod)
                        put("paymentDate", entity.paymentDate)
                        put("recordedAt", entity.recordedAt)
                        if (entity.transactionReference != null) put("transactionReference", entity.transactionReference)
                        if (entity.notes != null) put("notes", entity.notes)
                        if (entity.proofDocumentId != null) put("proofDocumentId", entity.proofDocumentId)
                        put("syncStatus", "PENDING_SYNC")
                        put("paymentStatus", entity.paymentStatus)
                        if (entity.receiptId != null) put("receiptId", entity.receiptId)
                        put("idempotencyKey", entity.idempotencyKey)
                        put("isRestored", true)
                    })
                    paymentCount++
                }
            }

            // 11. Payment Allocations (preserved with original allocationIds & enqueued for Firestore sync)
            var allocCount = 0
            val existingAllocIds = db.billingPaymentDao().getAllocations(landlordId).map { it.allocationId }.toHashSet()
            val allocsArr = root.optJSONArray("paymentAllocations") ?: JSONArray()
            val newAllocs = mutableListOf<PaymentAllocationEntity>()
            for (i in 0 until allocsArr.length()) {
                val a = allocsArr.getJSONObject(i)
                val id = a.getString("allocationId")
                if (existingAllocIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = PaymentAllocationEntity(
                        allocationId = id,
                        landlordId = landlordId,
                        paymentId = a.getString("paymentId"),
                        originalBillId = a.getString("originalBillId"),
                        allocatedAmountPaise = a.getLong("allocatedAmountPaise"),
                        createdAt = a.optLong("createdAt", System.currentTimeMillis())
                    )
                    newAllocs.add(entity)
                    enqueueSyncInTx(landlordId, "PAYMENT_ALLOCATION", id, "CREATE", JSONObject().apply {
                        put("paymentId", entity.paymentId)
                        put("originalBillId", entity.originalBillId)
                        put("allocatedAmountPaise", entity.allocatedAmountPaise)
                    })
                    allocCount++
                }
            }
            if (newAllocs.isNotEmpty()) {
                db.billingPaymentDao().upsertAllocations(newAllocs)
            }

            // 12. Deposits
            var depositCount = 0
            val existingDepositIds = db.tenantTenancyDao().getDeposits(landlordId).map { it.depositId }.toHashSet()
            val depositsArr = root.optJSONArray("deposits") ?: JSONArray()
            for (i in 0 until depositsArr.length()) {
                val d = depositsArr.getJSONObject(i)
                val id = d.getString("depositId")
                if (existingDepositIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val entity = DepositEntity(
                        depositId = id,
                        landlordId = landlordId,
                        tenancyId = d.getString("tenancyId"),
                        tenantId = d.getString("tenantId"),
                        unitId = d.getString("unitId"),
                        depositAmountPaise = d.getLong("depositAmountPaise"),
                        receivedDate = d.getString("receivedDate"),
                        refundAmountPaise = d.optLong("refundAmountPaise", 0L),
                        refundDate = d.optString("refundDate").ifBlank { null },
                        status = d.optString("status", "ACTIVE"),
                        createdAt = d.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = d.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertDeposit(entity)
                    enqueueSyncInTx(landlordId, "DEPOSIT", id, "CREATE", JSONObject().apply {
                        put("tenancyId", entity.tenancyId)
                        put("tenantId", entity.tenantId)
                        put("unitId", entity.unitId)
                        put("depositAmountPaise", entity.depositAmountPaise)
                        put("receivedDate", entity.receivedDate)
                        put("refundAmountPaise", entity.refundAmountPaise)
                        if (entity.refundDate != null) put("refundDate", entity.refundDate)
                        put("status", entity.status)
                    })
                    depositCount++
                }
            }

            // 13. Receipts
            var receiptCount = 0
            val existingReceiptIds = db.billingPaymentDao().getReceipts(landlordId).map { it.receiptId }.toHashSet()
            val receiptsArr = root.optJSONArray("receipts") ?: JSONArray()
            for (i in 0 until receiptsArr.length()) {
                val rc = receiptsArr.getJSONObject(i)
                val id = rc.getString("receiptId")
                if (existingReceiptIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    val pdfPath = restoredReceiptPdfFiles[id]?.absolutePath
                        ?: rc.optString("pdfStoragePath").ifBlank { null }
                    val entity = ReceiptEntity(
                        receiptId = id,
                        landlordId = landlordId,
                        receiptNumber = rc.getString("receiptNumber"),
                        paymentId = rc.getString("paymentId"),
                        tenantId = rc.getString("tenantId"),
                        billId = rc.getString("billId"),
                        amountPaise = rc.getLong("amountPaise"),
                        receiptDate = rc.getString("receiptDate"),
                        pdfStoragePath = pdfPath,
                        status = rc.optString("status", "ISSUED")
                    )
                    db.billingPaymentDao().upsertReceipt(entity)
                    enqueueSyncInTx(landlordId, "RECEIPT", id, "CREATE", JSONObject().apply {
                        put("receiptNumber", entity.receiptNumber)
                        put("paymentId", entity.paymentId)
                        put("tenantId", entity.tenantId)
                        put("billId", entity.billId)
                        put("amountPaise", entity.amountPaise)
                        put("receiptDate", entity.receiptDate)
                        if (entity.pdfStoragePath != null) put("pdfStoragePath", entity.pdfStoragePath)
                        put("status", entity.status)
                    })
                    receiptCount++
                }
            }

            // 14. Documents (reconnect restored local files cleanly!)
            var docCount = 0
            val existingDocIds = db.documentNotificationSyncDao().getDocuments(landlordId).map { it.documentId }.toHashSet()
            val docsArr = root.optJSONArray("documents") ?: JSONArray()
            for (i in 0 until docsArr.length()) {
                val doc = docsArr.getJSONObject(i)
                val id = doc.getString("documentId")
                val restoredFile = restoredDocFiles[id]
                val existingDoc = db.documentNotificationSyncDao().getDocuments(landlordId).firstOrNull { it.documentId == id }
                if (existingDoc == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    existingDocIds.add(id)
                    val resolvedPath = restoredFile?.absolutePath ?: doc.optString("storagePath")
                    val resolvedSize = restoredFile?.length() ?: doc.optLong("fileSize", 0L)
                    val resolvedStatus = "LOCAL_ONLY"
                    val entity = DocumentEntity(
                        documentId = id,
                        landlordId = landlordId,
                        propertyId = doc.optString("propertyId").ifBlank { null },
                        unitId = doc.optString("unitId").ifBlank { null },
                        tenantId = doc.optString("tenantId").ifBlank { null },
                        tenancyId = doc.optString("tenancyId").ifBlank { null },
                        billId = doc.optString("billId").ifBlank { null },
                        paymentId = doc.optString("paymentId").ifBlank { null },
                        documentType = doc.optString("documentType", "OTHER"),
                        fileName = doc.getString("fileName"),
                        storagePath = resolvedPath,
                        mimeType = doc.optString("mimeType", "application/octet-stream"),
                        fileSize = resolvedSize,
                        uploadedAt = doc.optLong("uploadedAt", System.currentTimeMillis()),
                        uploadStatus = resolvedStatus
                    )
                    db.documentNotificationSyncDao().upsertDocument(entity)
                    if (restoredFile != null) {
                        AttachmentStorageManager.indexDocumentLocalFile(context, id, restoredFile)
                    }
                    docCount++
                } else if (restoredFile != null) {
                    // Ensure an existing doc also gets its local file reconnected if needed
                    AttachmentStorageManager.indexDocumentLocalFile(
                        context,
                        id,
                        restoredFile,
                        existingDoc.storagePath.takeIf { it.startsWith("landlords/$landlordId/") }
                    )
                }
            }

            // 15. Notifications (strictly filter to the 4 permitted types)
            var notifCount = 0
            val existingNotifIds = db.documentNotificationSyncDao().getNotifications(landlordId).map { it.notificationId }.toHashSet()
            val notifsArr = root.optJSONArray("notifications") ?: JSONArray()
            for (i in 0 until notifsArr.length()) {
                val n = notifsArr.getJSONObject(i)
                val type = n.optString("notificationType", "")
                if (!NotificationTypes.isAllowed(type)) continue
                val id = n.getString("notificationId")
                if (existingNotifIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    db.documentNotificationSyncDao().upsertNotification(
                        NotificationEntity(
                            notificationId = id,
                            landlordId = landlordId,
                            title = n.getString("title"),
                            message = n.getString("message"),
                            notificationType = type,
                            relatedEntityId = n.optString("relatedEntityId").ifBlank { null },
                            isRead = n.optBoolean("isRead", false),
                            createdAt = n.optLong("createdAt", System.currentTimeMillis()),
                            relatedEntityType = n.optString("relatedEntityType").ifBlank { null },
                            propertyId = n.optString("propertyId").ifBlank { null },
                            unitId = n.optString("unitId").ifBlank { null },
                            tenantId = n.optString("tenantId").ifBlank { null },
                            tenancyId = n.optString("tenancyId").ifBlank { null },
                            billId = n.optString("billId").ifBlank { null },
                            paymentId = n.optString("paymentId").ifBlank { null },
                            billingPeriod = n.optString("billingPeriod").ifBlank { null },
                            isResolved = n.optBoolean("isResolved", false)
                        )
                    )
                    notifCount++
                }
            }

            // 16. Audit Logs
            var auditCount = 0
            val existingAuditIds = db.documentNotificationSyncDao().getAuditLogs(landlordId).map { it.auditId }.toHashSet()
            val auditArr = root.optJSONArray("auditLogs") ?: JSONArray()
            for (i in 0 until auditArr.length()) {
                val al = auditArr.getJSONObject(i)
                val id = al.getString("auditId")
                if (existingAuditIds.add(id) || mode == RestoreMode.OVERWRITE_EXISTING) {
                    db.documentNotificationSyncDao().insertAuditLog(
                        AuditLogEntity(
                            auditId = id,
                            landlordId = landlordId,
                            entityType = al.getString("entityType"),
                            entityId = al.getString("entityId"),
                            actionType = al.getString("actionType"),
                            previousValues = al.optString("previousValues").ifBlank { null },
                            newValues = al.optString("newValues").ifBlank { null },
                            performedBy = landlordId,
                            deviceId = al.optString("deviceId", securityManager.getOrCreateDeviceId()),
                            createdAt = al.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    auditCount++
                }
            }

            // 17. Tenancy Reminders
            var reminderCount = 0
            val remindersArr = root.optJSONArray("tenancyReminders") ?: JSONArray()
            for (i in 0 until remindersArr.length()) {
                val rem = remindersArr.getJSONObject(i)
                val id = rem.getString("reminderId")
                if (db.reminderDao().getReminder(landlordId, id) == null || mode == RestoreMode.OVERWRITE_EXISTING) {
                    db.reminderDao().upsertReminder(
                        TenancyReminderEntity(
                            reminderId = id,
                            landlordId = landlordId,
                            tenancyId = rem.getString("tenancyId"),
                            propertyId = rem.getString("propertyId"),
                            unitId = rem.getString("unitId"),
                            tenantId = rem.getString("tenantId"),
                            cycleKey = rem.getString("cycleKey"),
                            billingPeriodStart = rem.getString("billingPeriodStart"),
                            billingPeriodEnd = rem.getString("billingPeriodEnd"),
                            dueDate = rem.getString("dueDate"),
                            stage = rem.optString("stage", "READING_PENDING"),
                            readingCompleted = rem.optBoolean("readingCompleted", false),
                            billCompleted = rem.optBoolean("billCompleted", false),
                            readingId = rem.optString("readingId").ifBlank { null },
                            billId = rem.optString("billId").ifBlank { null },
                            lastNotifiedSlotKey = rem.optString("lastNotifiedSlotKey").ifBlank { null },
                            lastNotifiedDate = rem.optString("lastNotifiedDate").ifBlank { null },
                            dailySentCount = rem.optInt("dailySentCount", 0).coerceIn(0, 2),
                            lastNotifiedDeviceId = rem.optString("lastNotifiedDeviceId").ifBlank { null },
                            createdAt = rem.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = rem.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    reminderCount++
                }
            }

            // Record restore audit log only (backup/restore must not emit in-app notifications)
            db.documentNotificationSyncDao().insertAuditLog(
                AuditLogEntity(
                    auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    landlordId = landlordId,
                    entityType = "BACKUP",
                    entityId = landlordId,
                    actionType = "RESTORE_${mode.name}",
                    newValues = JSONObject().apply {
                        put("properties", propCount)
                        put("units", unitCount)
                        put("tenants", tenantCount)
                        put("bills", billCount)
                        put("payments", paymentCount)
                        put("documents", docCount)
                    }.toString(),
                    performedBy = landlordId,
                    deviceId = securityManager.getOrCreateDeviceId(),
                    createdAt = System.currentTimeMillis()
                )
            )

            counts = BackupRecordCounts(
                properties = propCount,
                units = unitCount,
                meters = meterCount,
                tenants = tenantCount,
                tenancies = tenancyCount,
                rateHistory = rateCount,
                meterReadings = readingCount,
                bills = billCount,
                billLineItems = lineItemCount,
                payments = paymentCount,
                paymentAllocations = allocCount,
                deposits = depositCount,
                receipts = receiptCount,
                documents = docCount,
                notifications = notifCount,
                auditLogs = auditCount,
                tenancyReminders = reminderCount
            )
        }

        return counts
    }

    private suspend fun buildLocalReconciliationReport(landlordId: String): BackupReconciliationReport {
        val tenants = db.tenantTenancyDao().getTenants(landlordId)
        val bills = db.billingPaymentDao().getBills(landlordId)
        val payments = db.billingPaymentDao().getPayments(landlordId)
        val allocations = db.billingPaymentDao().getAllocations(landlordId)
        val syncQueue = db.documentNotificationSyncDao().getAllSyncQueueItems(landlordId)
        return SyncReconciliationEngine.verifyLocalFinancialIntegrity(
            tenants = tenants,
            bills = bills,
            payments = payments,
            allocations = allocations,
            syncQueue = syncQueue
        )
    }

    private suspend fun verifyRestoredCountsInDb(
        landlordId: String,
        root: JSONObject,
        mode: RestoreMode
    ): Boolean {
        val expectedProps = root.optJSONArray("properties")?.length() ?: 0
        val expectedUnits = root.optJSONArray("units")?.length() ?: 0
        val expectedTenants = root.optJSONArray("tenants")?.length() ?: 0
        val expectedBills = root.optJSONArray("bills")?.length() ?: 0
        val expectedPayments = root.optJSONArray("payments")?.length() ?: 0
        val expectedAllocations = root.optJSONArray("paymentAllocations")?.length() ?: 0

        val actualProps = db.propertyUnitDao().getProperties(landlordId).size
        val actualUnits = db.propertyUnitDao().getAllUnits(landlordId).size
        val actualTenants = db.tenantTenancyDao().getTenants(landlordId).size
        val actualBills = db.billingPaymentDao().getBills(landlordId).size
        val actualPayments = db.billingPaymentDao().getPayments(landlordId).size
        val actualAllocations = db.billingPaymentDao().getAllocations(landlordId).size

        return if (mode == RestoreMode.OVERWRITE_EXISTING) {
            actualProps == expectedProps &&
                actualUnits == expectedUnits &&
                actualTenants == expectedTenants &&
                actualBills == expectedBills &&
                actualPayments == expectedPayments &&
                actualAllocations == expectedAllocations
        } else {
            actualProps >= expectedProps &&
                actualUnits >= expectedUnits &&
                actualTenants >= expectedTenants &&
                actualBills >= expectedBills &&
                actualPayments >= expectedPayments &&
                actualAllocations >= expectedAllocations
        }
    }

    private suspend fun clearLandlordBusinessTablesOnly(landlordId: String) {
        db.billingPaymentDao().clearBillLineItems(landlordId)
        db.billingPaymentDao().clearAllocations(landlordId)
        db.billingPaymentDao().clearReceipts(landlordId)
        db.billingPaymentDao().clearPayments(landlordId)
        db.billingPaymentDao().clearBills(landlordId)
        db.electricityDao().clearReadings(landlordId)
        db.electricityDao().clearRateHistory(landlordId)
        db.propertyUnitDao().clearMeters(landlordId)
        db.tenantTenancyDao().clearDeposits(landlordId)
        db.reminderDao().clearReminders(landlordId)
        db.tenantTenancyDao().clearTenancies(landlordId)
        db.tenantTenancyDao().clearTenants(landlordId)
        db.propertyUnitDao().clearUnits(landlordId)
        db.propertyUnitDao().clearProperties(landlordId)
        db.documentNotificationSyncDao().clearDocuments(landlordId)
        db.documentNotificationSyncDao().clearNotifications(landlordId)
        db.documentNotificationSyncDao().clearAuditLogs(landlordId)
        db.documentNotificationSyncDao().clearSyncQueue(landlordId)
    }

    private var lastQueuedTimestampMs: Long = 0L

    private fun nextMonotonicSyncTimestamp(): Long {
        val now = System.currentTimeMillis()
        lastQueuedTimestampMs = if (now > lastQueuedTimestampMs) now else lastQueuedTimestampMs + 1L
        return lastQueuedTimestampMs
    }

    private suspend fun enqueueSyncInTx(
        landlordId: String,
        entityType: String,
        entityId: String,
        opType: String,
        payload: JSONObject
    ) {
        db.documentNotificationSyncDao().enqueueSync(
            SyncQueueEntity(
                operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                landlordId = landlordId,
                entityType = entityType,
                entityId = entityId,
                operationType = opType,
                payload = payload.toString(),
                createdAt = nextMonotonicSyncTimestamp(),
                retryCount = 0,
                syncStatus = "PENDING_SYNC"
            )
        )
    }

    private suspend fun enqueueDocSync(landlordId: String, doc: DocumentEntity) {
        enqueueSyncInTx(
            landlordId,
            "DOCUMENT",
            doc.documentId,
            "CREATE",
            JSONObject().apply {
                if (doc.propertyId != null) put("propertyId", doc.propertyId)
                if (doc.unitId != null) put("unitId", doc.unitId)
                if (doc.tenantId != null) put("tenantId", doc.tenantId)
                if (doc.tenancyId != null) put("tenancyId", doc.tenancyId)
                if (doc.billId != null) put("billId", doc.billId)
                if (doc.paymentId != null) put("paymentId", doc.paymentId)
                put("documentType", doc.documentType)
                put("fileName", doc.fileName)
                put("storagePath", doc.storagePath)
                put("mimeType", doc.mimeType)
                put("fileSize", doc.fileSize)
                put("uploadStatus", doc.uploadStatus)
            }
        )
    }

    private suspend fun countExistingLocalBusinessRecords(landlordId: String): Int {
        return db.propertyUnitDao().getProperties(landlordId).size +
            db.propertyUnitDao().getAllUnits(landlordId).size +
            db.tenantTenancyDao().getTenants(landlordId).size +
            db.tenantTenancyDao().getTenancies(landlordId).size +
            db.electricityDao().getMeterReadings(landlordId).size +
            db.billingPaymentDao().getBills(landlordId).size +
            db.billingPaymentDao().getPayments(landlordId).size +
            db.tenantTenancyDao().getDeposits(landlordId).size +
            db.documentNotificationSyncDao().getDocuments(landlordId).size
    }

    private fun collectAttachmentCandidates(
        landlordId: String,
        landlord: LandlordEntity?,
        properties: List<PropertyEntity>,
        tenants: List<TenantEntity>,
        documents: List<DocumentEntity>,
        receipts: List<ReceiptEntity>
    ): List<AttachmentCandidate> {
        val list = mutableListOf<AttachmentCandidate>()

        // 1. All DocumentEntity rows
        documents.forEach { doc ->
            val category = folderForDocumentType(doc.documentType)
            val cloudPath = doc.storagePath.takeIf { it.startsWith("landlords/$landlordId/") }
            list += AttachmentCandidate(
                attachmentId = doc.documentId,
                sourceType = "DOCUMENT",
                documentId = doc.documentId,
                fileName = doc.fileName.ifBlank { "${doc.documentId}.bin" },
                fileCategory = category,
                mimeType = AttachmentStorageManager.inferMimeType(doc.fileName, doc.mimeType),
                localSourcePath = doc.storagePath,
                cloudPath = cloudPath,
                docEntity = doc,
                propertyId = doc.propertyId,
                unitId = doc.unitId,
                tenantId = doc.tenantId,
                tenancyId = doc.tenancyId,
                billId = doc.billId,
                paymentId = doc.paymentId
            )
        }

        // 2. Property photos
        properties.forEach { prop ->
            val rawPhoto = prop.photoPath?.trim()?.ifBlank { null } ?: return@forEach
            val fileName = rawPhoto.substringAfterLast('/').ifBlank { "${prop.propertyId}.jpg" }
            val mime = AttachmentStorageManager.inferMimeType(fileName, "image/jpeg")
            list += AttachmentCandidate(
                attachmentId = "prop_photo_${prop.propertyId}",
                sourceType = "PROPERTY_PHOTO",
                documentId = null,
                fileName = fileName,
                fileCategory = "properties",
                mimeType = mime,
                localSourcePath = rawPhoto,
                cloudPath = rawPhoto.takeIf { it.startsWith("landlords/$landlordId/") },
                propertyId = prop.propertyId
            )
        }

        // 3. Tenant profile photos
        tenants.forEach { tenant ->
            val rawPhoto = tenant.profilePhotoPath?.trim()?.ifBlank { null } ?: return@forEach
            val fileName = rawPhoto.substringAfterLast('/').ifBlank { "${tenant.tenantId}.jpg" }
            val mime = AttachmentStorageManager.inferMimeType(fileName, "image/jpeg")
            list += AttachmentCandidate(
                attachmentId = "tenant_photo_${tenant.tenantId}",
                sourceType = "TENANT_PHOTO",
                documentId = null,
                fileName = fileName,
                fileCategory = "tenant_photos",
                mimeType = mime,
                localSourcePath = rawPhoto,
                cloudPath = rawPhoto.takeIf { it.startsWith("landlords/$landlordId/") },
                tenantId = tenant.tenantId
            )
        }

        // 4. Landlord profile photo
        landlord?.profilePhotoPath?.trim()?.ifBlank { null }?.let { rawPhoto ->
            val fileName = rawPhoto.substringAfterLast('/').ifBlank { "landlord_${landlordId}.jpg" }
            val mime = AttachmentStorageManager.inferMimeType(fileName, "image/jpeg")
            list += AttachmentCandidate(
                attachmentId = "landlord_photo_$landlordId",
                sourceType = "LANDLORD_PHOTO",
                documentId = null,
                fileName = fileName,
                fileCategory = "tenant_photos",
                mimeType = mime,
                localSourcePath = rawPhoto,
                cloudPath = rawPhoto.takeIf { it.startsWith("landlords/$landlordId/") }
            )
        }

        // 4b. Owner Payment UPI QR Code image (stored strictly locally, bundled in ZIP backup)
        landlord?.let { owner ->
            val qrFile = AttachmentStorageManager.findOwnerPaymentQrFile(
                context = context,
                landlordId = landlordId,
                storedPath = owner.paymentQrImagePath
            )
            val qrPath = qrFile?.absolutePath ?: owner.paymentQrImagePath?.trim()?.ifBlank { null }
            if (qrPath != null) {
                val fileName = owner.paymentQrFileName?.takeIf { it.isNotBlank() }
                    ?: qrFile?.name
                    ?: qrPath.substringAfterLast('/').ifBlank { "owner_payment_qr_${landlordId}.png" }
                val mime = owner.paymentQrMimeType?.takeIf { it.isNotBlank() }
                    ?: AttachmentStorageManager.inferMimeType(fileName, "image/png")
                list += AttachmentCandidate(
                    attachmentId = "owner_payment_qr_$landlordId",
                    sourceType = "OWNER_PAYMENT_QR",
                    documentId = null,
                    fileName = fileName,
                    fileCategory = "payment_qr",
                    mimeType = mime,
                    localSourcePath = qrPath,
                    cloudPath = null
                )
            }
        }

        // 5. Generated receipt PDFs with non-null storage paths
        receipts.forEach { rc ->
            val pdfPath = rc.pdfStoragePath?.trim()?.ifBlank { null } ?: return@forEach
            val fileName = pdfPath.substringAfterLast('/').ifBlank { "${rc.receiptNumber}.pdf" }
            list += AttachmentCandidate(
                attachmentId = "receipt_pdf_${rc.receiptId}",
                sourceType = "RECEIPT_PDF",
                documentId = null,
                fileName = fileName,
                fileCategory = "other_documents",
                mimeType = "application/pdf",
                localSourcePath = pdfPath,
                cloudPath = pdfPath.takeIf { it.startsWith("landlords/$landlordId/") },
                tenantId = rc.tenantId,
                billId = rc.billId,
                paymentId = rc.paymentId,
                receiptId = rc.receiptId
            )
        }

        return list
    }

    private suspend fun resolveAttachmentBytes(
        landlordId: String,
        candidate: AttachmentCandidate
    ): Pair<ByteArray, String>? {
        val localFile: File? = when (candidate.sourceType) {
            "DOCUMENT" -> candidate.docEntity?.let {
                AttachmentStorageManager.findReadableLocalFileForDocument(context, it)
            }
            "PROPERTY_PHOTO" -> AttachmentStorageManager.findReadableLocalFileForPath(
                context, candidate.localSourcePath, "property", candidate.propertyId ?: candidate.attachmentId
            )
            "TENANT_PHOTO" -> AttachmentStorageManager.findReadableLocalFileForPath(
                context, candidate.localSourcePath, "tenant", candidate.tenantId ?: candidate.attachmentId
            )
            "LANDLORD_PHOTO" -> AttachmentStorageManager.findReadableLocalFileForPath(
                context, candidate.localSourcePath, "landlord_avatar", landlordId
            )
            "OWNER_PAYMENT_QR" -> AttachmentStorageManager.findOwnerPaymentQrFile(
                context, landlordId, candidate.localSourcePath
            )
            else -> candidate.localSourcePath?.let { AttachmentStorageManager.resolveDirectLocalFile(context, it) }
        }

        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            val bytes = runCatching { localFile.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                return bytes to AttachmentStorageManager.inferMimeType(localFile.name, candidate.mimeType)
            }
        }

        // Try direct read if localSourcePath is a content:// URI not yet materialized
        candidate.localSourcePath?.let { raw ->
            val directBytes = AttachmentStorageManager.readBytesFromLocalUriOrPath(context, raw)
            if (directBytes != null && directBytes.isNotEmpty()) {
                return directBytes to AttachmentStorageManager.inferMimeType(candidate.fileName, candidate.mimeType)
            }
        }

        return null
    }

    private data class ZipIntegrityCheckResult(
        val verified: Boolean,
        val backupJson: JSONObject? = null,
        val manifestEntries: List<AttachmentManifestEntry> = emptyList(),
        val verifiedCount: Int = 0,
        val mismatchedEntries: List<MissingAttachmentReport> = emptyList(),
        val errorMessage: String? = null
    )

    private fun verifyZipIntegrity(
        zipFile: File,
        expectedLandlordId: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ZipIntegrityCheckResult {
        return try {
            ZipFile(zipFile).use { zf ->
                val backupEntry = zf.getEntry("backup.json")
                    ?: return ZipIntegrityCheckResult(
                        verified = false,
                        errorMessage = "ZIP archive is missing backup.json."
                    )
                val backupText = readZipEntryBounded(zf, backupEntry, MAX_ZIP_JSON_BYTES).toString(Charsets.UTF_8)
                val backupJson = JSONObject(backupText)
                if (backupJson.optString("app") != BACKUP_APP_ID) {
                    return ZipIntegrityCheckResult(
                        verified = false,
                        errorMessage = "Selected ZIP is not a RentBillBook backup."
                    )
                }
                if (backupJson.optString("landlordId") != expectedLandlordId) {
                    return ZipIntegrityCheckResult(
                        verified = false,
                        backupJson = backupJson,
                        errorMessage = "Backup belongs to a different landlord account and cannot be restored here."
                    )
                }

                val manifestEntry = zf.getEntry("manifest.json")
                    ?: return ZipIntegrityCheckResult(
                        verified = false,
                        backupJson = backupJson,
                        errorMessage = "ZIP archive is missing manifest.json."
                    )
                val manifestText = readZipEntryBounded(zf, manifestEntry, MAX_ZIP_JSON_BYTES).toString(Charsets.UTF_8)
                val manifestJson = JSONObject(manifestText)
                val arr = manifestJson.optJSONArray("attachments") ?: JSONArray()
                val entries = parseManifestArray(arr)
                val mismatches = mutableListOf<MissingAttachmentReport>()
                var verifiedCount = 0

                entries.forEachIndexed { idx, entry ->
                    if (!isSafeZipAttachmentPath(entry.zipPath)) {
                        mismatches += MissingAttachmentReport(
                            attachmentId = entry.attachmentId,
                            fileName = entry.originalFilename,
                            category = entry.fileCategory,
                            reason = "Unsafe attachment path rejected: ${entry.zipPath}"
                        )
                        onProgress(idx + 1, entries.size)
                        return@forEachIndexed
                    }
                    val ze = zf.getEntry(entry.zipPath)
                    if (ze == null) {
                        mismatches += MissingAttachmentReport(
                            attachmentId = entry.attachmentId,
                            fileName = entry.originalFilename,
                            category = entry.fileCategory,
                            reason = "Manifest entry missing in ZIP: ${entry.zipPath}"
                        )
                    } else {
                        val bytes = readZipEntryBounded(zf, ze, MAX_ZIP_ATTACHMENT_BYTES)
                        val sha = AttachmentStorageManager.sha256Hex(bytes)
                        if (bytes.size.toLong() != entry.fileSize || sha != entry.checksum) {
                            mismatches += MissingAttachmentReport(
                                attachmentId = entry.attachmentId,
                                fileName = entry.originalFilename,
                                category = entry.fileCategory,
                                reason = "Checksum or file size verification failed for ${entry.zipPath}"
                            )
                        } else {
                            verifiedCount++
                        }
                    }
                    onProgress(idx + 1, entries.size)
                }

                ZipIntegrityCheckResult(
                    verified = mismatches.isEmpty(),
                    backupJson = backupJson,
                    manifestEntries = entries,
                    verifiedCount = verifiedCount,
                    mismatchedEntries = mismatches
                )
            }
        } catch (e: Exception) {
            ZipIntegrityCheckResult(
                verified = false,
                errorMessage = "Corrupted ZIP archive: ${e.message ?: "unreadable file"}"
            )
        }
    }

    private fun parseManifestArray(arr: JSONArray): List<AttachmentManifestEntry> {
        val list = mutableListOf<AttachmentManifestEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list += AttachmentManifestEntry(
                attachmentId = o.getString("attachmentId"),
                sourceType = o.optString("sourceType", "DOCUMENT"),
                documentId = o.optString("documentId").ifBlank { null },
                originalFilename = o.getString("originalFilename"),
                fileCategory = o.getString("fileCategory"),
                propertyId = o.optString("propertyId").ifBlank { null },
                unitId = o.optString("unitId").ifBlank { null },
                tenantId = o.optString("tenantId").ifBlank { null },
                tenancyId = o.optString("tenancyId").ifBlank { null },
                billId = o.optString("billId").ifBlank { null },
                paymentId = o.optString("paymentId").ifBlank { null },
                receiptId = o.optString("receiptId").ifBlank { null },
                zipPath = o.getString("zipPath"),
                mimeType = o.optString("mimeType", "application/octet-stream"),
                fileSize = o.getLong("fileSize"),
                firebaseStoragePath = o.optString("firebaseStoragePath").ifBlank { null },
                checksum = o.getString("checksum")
            )
        }
        return list
    }

    private fun buildManifestJson(
        landlordId: String,
        exportedAtUtc: String,
        entries: List<AttachmentManifestEntry>,
        missing: List<MissingAttachmentReport>
    ): JSONObject {
        val root = JSONObject()
        root.put("backupVersion", ZIP_BACKUP_VERSION)
        root.put("backupFormat", BACKUP_FORMAT_ZIP_V1)
        root.put("app", BACKUP_APP_ID)
        root.put("landlordId", landlordId)
        root.put("generatedAtUtc", exportedAtUtc)
        root.put("attachmentCount", entries.size)
        root.put("missingAttachmentCount", missing.size)

        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("attachmentId", e.attachmentId)
                put("sourceType", e.sourceType)
                if (e.documentId != null) put("documentId", e.documentId)
                put("originalFilename", e.originalFilename)
                put("fileCategory", e.fileCategory)
                if (e.propertyId != null) put("propertyId", e.propertyId)
                if (e.unitId != null) put("unitId", e.unitId)
                if (e.tenantId != null) put("tenantId", e.tenantId)
                if (e.tenancyId != null) put("tenancyId", e.tenancyId)
                if (e.billId != null) put("billId", e.billId)
                if (e.paymentId != null) put("paymentId", e.paymentId)
                if (e.receiptId != null) put("receiptId", e.receiptId)
                put("zipPath", e.zipPath)
                put("mimeType", e.mimeType)
                put("fileSize", e.fileSize)
                put("firebaseStoragePath", e.firebaseStoragePath ?: JSONObject.NULL)
                put("checksum", e.checksum)
            })
        }
        root.put("attachments", arr)

        val missingArr = JSONArray()
        missing.forEach { m ->
            missingArr.put(JSONObject().apply {
                put("attachmentId", m.attachmentId)
                put("fileName", m.fileName)
                put("category", m.category)
                put("reason", m.reason)
            })
        }
        root.put("missingAttachments", missingArr)
        return root
    }

    private fun buildCompleteBackupJson(
        landlordId: String,
        exportedAtUtc: String,
        landlord: LandlordEntity?,
        devices: List<UserDeviceEntity>,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        meters: List<MeterEntity>,
        tenants: List<TenantEntity>,
        tenancies: List<TenancyEntity>,
        rateHistory: List<RateHistoryEntity>,
        meterReadings: List<MeterReadingEntity>,
        bills: List<BillEntity>,
        billLineItems: List<BillLineItemEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        deposits: List<DepositEntity>,
        receipts: List<ReceiptEntity>,
        documents: List<DocumentEntity>,
        notifications: List<NotificationEntity>,
        auditLogs: List<AuditLogEntity>,
        reminders: List<TenancyReminderEntity>
    ): JSONObject {
        val root = JSONObject()
        root.put("backupVersion", ZIP_BACKUP_VERSION)
        root.put("backupFormat", BACKUP_FORMAT_ZIP_V1)
        root.put("app", BACKUP_APP_ID)
        root.put("landlordId", landlordId)
        root.put("exportedAtUtc", exportedAtUtc)

        if (landlord != null) {
            root.put("landlord", JSONObject().apply {
                put("landlordId", landlord.landlordId)
                put("fullName", landlord.fullName)
                put("email", landlord.email)
                if (landlord.phone != null) put("phone", landlord.phone)
                if (landlord.profilePhotoPath != null) put("profilePhotoPath", landlord.profilePhotoPath)
                put("preferredLanguage", landlord.preferredLanguage)
                put("accountStatus", landlord.accountStatus)
                if (landlord.paymentOwnerName != null) put("paymentOwnerName", landlord.paymentOwnerName)
                if (landlord.paymentUpiId != null) put("paymentUpiId", landlord.paymentUpiId)
                if (landlord.paymentInstructions != null) put("paymentInstructions", landlord.paymentInstructions)
                if (landlord.paymentQrFileName != null) put("paymentQrFileName", landlord.paymentQrFileName)
                if (landlord.paymentQrMimeType != null) put("paymentQrMimeType", landlord.paymentQrMimeType)
                if (landlord.paymentQrFileSize != null) put("paymentQrFileSize", landlord.paymentQrFileSize)
                if (landlord.paymentQrSha256 != null) put("paymentQrSha256", landlord.paymentQrSha256)
                put("createdAt", landlord.createdAt)
                put("updatedAt", landlord.updatedAt)
            })
            val hasPaymentSettings = listOf(
                landlord.paymentOwnerName,
                landlord.paymentUpiId,
                landlord.paymentInstructions,
                landlord.paymentQrFileName,
                landlord.paymentQrSha256
            ).any { !it.isNullOrBlank() }
            if (hasPaymentSettings) {
                root.put("paymentQrSettings", JSONObject().apply {
                    if (landlord.paymentOwnerName != null) put("paymentOwnerName", landlord.paymentOwnerName)
                    if (landlord.paymentUpiId != null) put("paymentUpiId", landlord.paymentUpiId)
                    if (landlord.paymentInstructions != null) put("paymentInstructions", landlord.paymentInstructions)
                    if (landlord.paymentQrFileName != null) put("paymentQrFileName", landlord.paymentQrFileName)
                    if (landlord.paymentQrMimeType != null) put("paymentQrMimeType", landlord.paymentQrMimeType)
                    if (landlord.paymentQrFileSize != null) put("paymentQrFileSize", landlord.paymentQrFileSize)
                    if (landlord.paymentQrSha256 != null) put("paymentQrSha256", landlord.paymentQrSha256)
                })
            }
        }

        val devicesArr = JSONArray()
        devices.forEach { d ->
            devicesArr.put(JSONObject().apply {
                put("deviceId", d.deviceId)
                put("deviceName", d.deviceName)
                put("platform", d.platform)
                put("registeredAt", d.registeredAt)
                put("lastActiveAt", d.lastActiveAt)
                put("lastSuccessfulSyncAt", d.lastSuccessfulSyncAt)
                put("status", d.status)
            })
        }
        root.put("devices", devicesArr)

        val propsArr = JSONArray()
        properties.forEach { p ->
            propsArr.put(JSONObject().apply {
                put("propertyId", p.propertyId)
                put("propertyName", p.propertyName)
                put("address", p.address)
                put("propertyType", p.propertyType)
                put("totalUnits", p.totalUnits)
                put("defaultElectricityRatePaise", p.defaultElectricityRatePaise)
                if (p.floorCount != null) put("floorCount", p.floorCount)
                if (p.photoPath != null) put("photoPath", p.photoPath)
                if (p.notes != null) put("notes", p.notes)
                put("isActive", p.isActive)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("properties", propsArr)

        val unitsArr = JSONArray()
        units.forEach { u ->
            unitsArr.put(JSONObject().apply {
                put("unitId", u.unitId)
                put("propertyId", u.propertyId)
                put("unitName", u.unitName)
                put("unitType", u.unitType)
                if (u.floor != null) put("floor", u.floor)
                put("monthlyRentPaise", u.monthlyRentPaise)
                put("electricityRatePaise", u.electricityRatePaise)
                put("meterApplicable", u.meterApplicable)
                if (u.meterNumber != null) put("meterNumber", u.meterNumber)
                put("occupancyStatus", u.occupancyStatus)
                if (u.notes != null) put("notes", u.notes)
                put("isActive", u.isActive)
                put("createdAt", u.createdAt)
                put("updatedAt", u.updatedAt)
            })
        }
        root.put("units", unitsArr)

        val metersArr = JSONArray()
        meters.forEach { m ->
            metersArr.put(JSONObject().apply {
                put("meterId", m.meterId)
                put("unitId", m.unitId)
                put("meterNumber", m.meterNumber)
                put("isActive", m.isActive)
                put("createdAt", m.createdAt)
            })
        }
        root.put("meters", metersArr)

        val tenantsArr = JSONArray()
        tenants.forEach { t ->
            tenantsArr.put(JSONObject().apply {
                put("tenantId", t.tenantId)
                put("fullName", t.fullName)
                put("mobileNumber", t.mobileNumber)
                put("tenantType", t.tenantType)
                put("memberCount", t.memberCount)
                if (t.profilePhotoPath != null) put("profilePhotoPath", t.profilePhotoPath)
                if (t.notes != null) put("notes", t.notes)
                put("isActive", t.isActive)
                put("createdAt", t.createdAt)
                put("updatedAt", t.updatedAt)
            })
        }
        root.put("tenants", tenantsArr)

        val tenanciesArr = JSONArray()
        tenancies.forEach { tc ->
            tenanciesArr.put(JSONObject().apply {
                put("tenancyId", tc.tenancyId)
                put("propertyId", tc.propertyId)
                put("unitId", tc.unitId)
                put("tenantId", tc.tenantId)
                put("moveInDate", tc.moveInDate)
                if (tc.moveOutDate != null) put("moveOutDate", tc.moveOutDate)
                put("monthlyRentPaise", tc.monthlyRentPaise)
                put("electricityRatePaise", tc.electricityRatePaise)
                put("initialMeterReading", tc.initialMeterReading)
                if (tc.initialReadingDocumentId != null) put("initialReadingDocumentId", tc.initialReadingDocumentId)
                put("depositAmountPaise", tc.depositAmountPaise)
                if (tc.depositReceivedDate != null) put("depositReceivedDate", tc.depositReceivedDate)
                put("depositStatus", tc.depositStatus)
                put("tenancyStatus", tc.tenancyStatus)
                if (tc.notes != null) put("notes", tc.notes)
                put("createdAt", tc.createdAt)
                put("updatedAt", tc.updatedAt)
            })
        }
        root.put("tenancies", tenanciesArr)

        val ratesArr = JSONArray()
        rateHistory.forEach { r ->
            ratesArr.put(JSONObject().apply {
                put("rateId", r.rateId)
                put("propertyId", r.propertyId)
                if (r.unitId != null) put("unitId", r.unitId)
                put("rateType", r.rateType)
                put("amountPaise", r.amountPaise)
                put("effectiveFrom", r.effectiveFrom)
                if (r.effectiveTo != null) put("effectiveTo", r.effectiveTo)
                put("createdAt", r.createdAt)
            })
        }
        root.put("rateHistory", ratesArr)

        val readingsArr = JSONArray()
        meterReadings.forEach { mr ->
            readingsArr.put(JSONObject().apply {
                put("readingId", mr.readingId)
                put("propertyId", mr.propertyId)
                put("unitId", mr.unitId)
                put("tenancyId", mr.tenancyId)
                put("previousReading", mr.previousReading)
                put("currentReading", mr.currentReading)
                put("unitsConsumed", mr.unitsConsumed)
                put("ratePaise", mr.ratePaise)
                put("electricityAmountPaise", mr.electricityAmountPaise)
                put("readingDate", mr.readingDate)
                if (mr.photoDocumentId != null) put("photoDocumentId", mr.photoDocumentId)
                if (mr.billId != null) put("billId", mr.billId)
                put("createdAt", mr.createdAt)
                put("correctionStatus", mr.correctionStatus)
                if (mr.billingPeriodStart != null) put("billingPeriodStart", mr.billingPeriodStart)
                if (mr.billingPeriodEnd != null) put("billingPeriodEnd", mr.billingPeriodEnd)
            })
        }
        root.put("meterReadings", readingsArr)

        val billsArr = JSONArray()
        bills.forEach { b ->
            billsArr.put(JSONObject().apply {
                put("billId", b.billId)
                put("billNumber", b.billNumber)
                put("propertyId", b.propertyId)
                put("unitId", b.unitId)
                put("tenantId", b.tenantId)
                put("tenancyId", b.tenancyId)
                put("billingPeriodStart", b.billingPeriodStart)
                put("billingPeriodEnd", b.billingPeriodEnd)
                put("billDate", b.billDate)
                put("rentAmountPaise", b.rentAmountPaise)
                put("electricityAmountPaise", b.electricityAmountPaise)
                put("previousOutstandingPaise", b.previousOutstandingPaise)
                put("totalCurrentChargesPaise", b.totalCurrentChargesPaise)
                put("totalPayablePaise", b.totalPayablePaise)
                put("totalPaidPaise", b.totalPaidPaise)
                put("remainingAmountPaise", b.remainingAmountPaise)
                put("status", b.status)
                if (b.calculationSnapshot != null) put("calculationSnapshot", b.calculationSnapshot)
                put("correctionVersion", b.correctionVersion)
                put("createdAt", b.createdAt)
                put("updatedAt", b.updatedAt)
            })
        }
        root.put("bills", billsArr)

        val lineItemsArr = JSONArray()
        billLineItems.forEach { li ->
            lineItemsArr.put(JSONObject().apply {
                put("lineItemId", li.lineItemId)
                put("billId", li.billId)
                put("itemType", li.itemType)
                put("description", li.description)
                put("quantity", li.quantity)
                put("unitRatePaise", li.unitRatePaise)
                put("amountPaise", li.amountPaise)
                if (li.referenceId != null) put("referenceId", li.referenceId)
            })
        }
        root.put("billLineItems", lineItemsArr)

        val paymentsArr = JSONArray()
        payments.forEach { p ->
            paymentsArr.put(JSONObject().apply {
                put("paymentId", p.paymentId)
                put("paymentNumber", p.paymentNumber)
                put("tenantId", p.tenantId)
                put("unitId", p.unitId)
                put("billId", p.billId)
                put("amountPaise", p.amountPaise)
                put("paymentMethod", p.paymentMethod)
                put("paymentDate", p.paymentDate)
                put("recordedAt", p.recordedAt)
                if (p.transactionReference != null) put("transactionReference", p.transactionReference)
                if (p.notes != null) put("notes", p.notes)
                if (p.proofDocumentId != null) put("proofDocumentId", p.proofDocumentId)
                put("syncStatus", p.syncStatus)
                put("paymentStatus", p.paymentStatus)
                if (p.receiptId != null) put("receiptId", p.receiptId)
                put("idempotencyKey", p.idempotencyKey)
                put("createdAt", p.createdAt)
            })
        }
        root.put("payments", paymentsArr)

        val allocsArr = JSONArray()
        allocations.forEach { a ->
            allocsArr.put(JSONObject().apply {
                put("allocationId", a.allocationId)
                put("paymentId", a.paymentId)
                put("originalBillId", a.originalBillId)
                put("allocatedAmountPaise", a.allocatedAmountPaise)
                put("createdAt", a.createdAt)
            })
        }
        root.put("paymentAllocations", allocsArr)

        val depositsArr = JSONArray()
        deposits.forEach { d ->
            depositsArr.put(JSONObject().apply {
                put("depositId", d.depositId)
                put("tenancyId", d.tenancyId)
                put("tenantId", d.tenantId)
                put("unitId", d.unitId)
                put("depositAmountPaise", d.depositAmountPaise)
                put("receivedDate", d.receivedDate)
                put("refundAmountPaise", d.refundAmountPaise)
                if (d.refundDate != null) put("refundDate", d.refundDate)
                put("status", d.status)
                put("createdAt", d.createdAt)
                put("updatedAt", d.updatedAt)
            })
        }
        root.put("deposits", depositsArr)

        val receiptsArr = JSONArray()
        receipts.forEach { rc ->
            receiptsArr.put(JSONObject().apply {
                put("receiptId", rc.receiptId)
                put("receiptNumber", rc.receiptNumber)
                put("paymentId", rc.paymentId)
                put("tenantId", rc.tenantId)
                put("billId", rc.billId)
                put("amountPaise", rc.amountPaise)
                put("receiptDate", rc.receiptDate)
                if (rc.pdfStoragePath != null) put("pdfStoragePath", rc.pdfStoragePath)
                put("status", rc.status)
            })
        }
        root.put("receipts", receiptsArr)

        val docsArr = JSONArray()
        documents.forEach { doc ->
            docsArr.put(JSONObject().apply {
                put("documentId", doc.documentId)
                if (doc.propertyId != null) put("propertyId", doc.propertyId)
                if (doc.unitId != null) put("unitId", doc.unitId)
                if (doc.tenantId != null) put("tenantId", doc.tenantId)
                if (doc.tenancyId != null) put("tenancyId", doc.tenancyId)
                if (doc.billId != null) put("billId", doc.billId)
                if (doc.paymentId != null) put("paymentId", doc.paymentId)
                put("documentType", doc.documentType)
                put("fileName", doc.fileName)
                put("storagePath", doc.storagePath)
                put("mimeType", doc.mimeType)
                put("fileSize", doc.fileSize)
                put("uploadedAt", doc.uploadedAt)
                put("uploadStatus", doc.uploadStatus)
            })
        }
        root.put("documents", docsArr)

        val notifsArr = JSONArray()
        notifications.filter { NotificationTypes.isAllowed(it.notificationType) }.forEach { n ->
            notifsArr.put(JSONObject().apply {
                put("notificationId", n.notificationId)
                put("title", n.title)
                put("message", n.message)
                put("notificationType", n.notificationType)
                if (n.relatedEntityId != null) put("relatedEntityId", n.relatedEntityId)
                if (n.relatedEntityType != null) put("relatedEntityType", n.relatedEntityType)
                if (n.propertyId != null) put("propertyId", n.propertyId)
                if (n.unitId != null) put("unitId", n.unitId)
                if (n.tenantId != null) put("tenantId", n.tenantId)
                if (n.tenancyId != null) put("tenancyId", n.tenancyId)
                if (n.billId != null) put("billId", n.billId)
                if (n.paymentId != null) put("paymentId", n.paymentId)
                if (n.billingPeriod != null) put("billingPeriod", n.billingPeriod)
                put("isRead", n.isRead)
                put("isResolved", n.isResolved)
                put("createdAt", n.createdAt)
            })
        }
        root.put("notifications", notifsArr)

        val auditArr = JSONArray()
        auditLogs.forEach { al ->
            auditArr.put(JSONObject().apply {
                put("auditId", al.auditId)
                put("entityType", al.entityType)
                put("entityId", al.entityId)
                put("actionType", al.actionType)
                if (al.previousValues != null) put("previousValues", al.previousValues)
                if (al.newValues != null) put("newValues", al.newValues)
                put("performedBy", al.performedBy)
                put("deviceId", al.deviceId)
                put("createdAt", al.createdAt)
            })
        }
        root.put("auditLogs", auditArr)

        val remArr = JSONArray()
        reminders.forEach { rem ->
            remArr.put(JSONObject().apply {
                put("reminderId", rem.reminderId)
                put("tenancyId", rem.tenancyId)
                put("propertyId", rem.propertyId)
                put("unitId", rem.unitId)
                put("tenantId", rem.tenantId)
                put("cycleKey", rem.cycleKey)
                put("billingPeriodStart", rem.billingPeriodStart)
                put("billingPeriodEnd", rem.billingPeriodEnd)
                put("dueDate", rem.dueDate)
                put("stage", rem.stage)
                put("readingCompleted", rem.readingCompleted)
                put("billCompleted", rem.billCompleted)
                if (rem.readingId != null) put("readingId", rem.readingId)
                if (rem.billId != null) put("billId", rem.billId)
                if (rem.lastNotifiedSlotKey != null) put("lastNotifiedSlotKey", rem.lastNotifiedSlotKey)
                if (rem.lastNotifiedDate != null) put("lastNotifiedDate", rem.lastNotifiedDate)
                put("dailySentCount", rem.dailySentCount)
                if (rem.lastNotifiedDeviceId != null) put("lastNotifiedDeviceId", rem.lastNotifiedDeviceId)
                put("createdAt", rem.createdAt)
                put("updatedAt", rem.updatedAt)
            })
        }
        root.put("tenancyReminders", remArr)

        return root
    }

    private fun extractRecordCounts(root: JSONObject): BackupRecordCounts {
        return BackupRecordCounts(
            properties = root.optJSONArray("properties")?.length() ?: 0,
            units = root.optJSONArray("units")?.length() ?: 0,
            meters = root.optJSONArray("meters")?.length() ?: 0,
            tenants = root.optJSONArray("tenants")?.length() ?: 0,
            tenancies = root.optJSONArray("tenancies")?.length() ?: 0,
            rateHistory = root.optJSONArray("rateHistory")?.length() ?: 0,
            meterReadings = root.optJSONArray("meterReadings")?.length() ?: 0,
            bills = root.optJSONArray("bills")?.length() ?: 0,
            billLineItems = root.optJSONArray("billLineItems")?.length() ?: 0,
            payments = root.optJSONArray("payments")?.length() ?: 0,
            paymentAllocations = root.optJSONArray("paymentAllocations")?.length() ?: 0,
            deposits = root.optJSONArray("deposits")?.length() ?: 0,
            receipts = root.optJSONArray("receipts")?.length() ?: 0,
            documents = root.optJSONArray("documents")?.length() ?: 0,
            notifications = root.optJSONArray("notifications")?.length() ?: 0,
            auditLogs = root.optJSONArray("auditLogs")?.length() ?: 0,
            tenancyReminders = root.optJSONArray("tenancyReminders")?.length() ?: 0
        )
    }

    fun copyZipToOutputUri(zipFile: File, targetUri: Uri): Result<Long> {
        return try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                BufferedInputStream(FileInputStream(zipFile)).use { input ->
                    input.copyTo(out)
                }
                out.flush()
            } ?: return Result.failure(IllegalStateException("Unable to open destination file for writing."))
            Result.success(zipFile.length())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
