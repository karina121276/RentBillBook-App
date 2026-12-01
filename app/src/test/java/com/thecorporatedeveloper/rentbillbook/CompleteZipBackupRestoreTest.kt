package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupArchiveKind
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupOperationProgress
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupProgressPhase
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupZipManager
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.CloudStorageTransport
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirebaseStorageService
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.settings.BackupRestoreExportScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class CompleteZipBackupRestoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeCloudStorageTransport : CloudStorageTransport {
        val objects = linkedMapOf<String, Pair<ByteArray, String>>()
        var failNextUpload = false

        override suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String) {
            if (failNextUpload) throw IOException("Simulated offline network failure")
            objects[cloudPath] = bytes.copyOf() to mimeType
        }

        override suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray {
            return objects[cloudPath]?.first?.copyOf()
                ?: throw IOException("Cloud object not found: $cloudPath")
        }

        override suspend fun deletePath(cloudPath: String) {
            objects.remove(cloudPath)
        }

        override suspend fun listPaths(prefixPath: String): List<String> =
            objects.keys.filter { it.startsWith(prefixPath) }
    }

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var transport: FakeCloudStorageTransport
    private lateinit var storageService: FirebaseStorageService
    private lateinit var syncService: FirestoreSyncService
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_zip_1"
    private val otherUid = "landlord_zip_other"

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        AttachmentStorageManager.backupsDir(context).deleteRecursively()

        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        runBlocking {
            securityManager.clearPin()
            securityManager.setLanguageCode("en")
        }
        transport = FakeCloudStorageTransport()
        storageService = FirebaseStorageService(
            context = context,
            transportOverride = transport,
            authenticatedUidOverride = { uid }
        )
        syncService = FirestoreSyncService(
            dbProvider = { throw IllegalStateException("Offline test Firestore") },
            localDb = db,
            storageService = storageService,
            securityManager = securityManager,
            authenticatedUidOverride = { uid }
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager, storageService)
        pdfService = PdfExportService(context)

        store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RentBillBookViewModel(
                    landlordId = uid,
                    landlordDisplayName = "Raj",
                    landlordEmail = "raj@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        viewModel = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        store.clear()
        db.close()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        AttachmentStorageManager.backupsDir(context).deleteRecursively()
    }

    private fun createTempSampleFile(name: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "zip_test_inputs").apply { mkdirs() }
        return File(dir, name).apply { writeBytes(bytes) }
    }

    @Test
    fun `complete ZIP backup packages all tables and 7 attachment categories with SHA-256 and zero PIN secrets`() = runBlocking {
        securityManager.savePin("4826")

        val propPhotoBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
        val tenantPhotoBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 5, 6, 7)
        val idProofBytes = "%PDF-1.4\nAadhaarIDProof\n".toByteArray()
        val agreementBytes = "%PDF-1.4\nRentAgreement11Months\n".toByteArray()
        val meterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 10, 11, 12)
        val payProofBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 13, 14, 15)
        val otherDocBytes = "%PDF-1.4\nPoliceVerification\n".toByteArray()

        val propExtFile = createTempSampleFile("building.png", propPhotoBytes)
        val tenantExtFile = createTempSampleFile("mangesh.jpg", tenantPhotoBytes)
        val idExtFile = createTempSampleFile("aadhaar.pdf", idProofBytes)
        val agrExtFile = createTempSampleFile("agreement.pdf", agreementBytes)
        val meterExtFile = createTempSampleFile("meter_101.jpg", meterBytes)
        val payExtFile = createTempSampleFile("upi_proof.png", payProofBytes)
        val otherExtFile = createTempSampleFile("police_ver.pdf", otherDocBytes)

        val prop = repository.saveProperty(
            uid, null, "Jay Malhar Heights", "Jejuri Pune", "Residential Building",
            photoPath = Uri.fromFile(propExtFile).toString(), notes = "Main building"
        ).getOrThrow()
        // Delete original external source file to confirm durable local copy was persisted!
        assertTrue(propExtFile.delete())

        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1200L, true, "M-101", null).getOrThrow()
        val tenant = repository.saveTenant(
            uid, null, "Mangesh Patil", "9876543210", "FAMILY", 3,
            profilePhotoPath = Uri.fromFile(tenantExtFile).toString(), notes = "Verified"
        ).getOrThrow()
        assertTrue(tenantExtFile.delete())

        val tenancy = repository.createTenancy(
            landlordId = uid, propertyId = prop.propertyId, unitId = unit.unitId,
            tenantId = tenant.tenantId, moveInDate = "2026-09-01", monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L, initialMeterReading = 1000L,
            depositAmountPaise = 1_000_000L, depositReceivedDate = "2026-09-01"
        ).getOrThrow()

        val meterDoc = repository.saveDocument(
            uid, "METER_PHOTO", "meter_101.jpg", Uri.fromFile(meterExtFile).toString(),
            "image/jpeg", meterBytes.size.toLong(), propertyId = prop.propertyId, unitId = unit.unitId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        val reading = repository.recordMeterReading(
            uid, prop.propertyId, unit.unitId, 1050L, "2026-10-01", meterDoc.documentId, false
        ).getOrThrow()
        assertEquals(50L, reading.unitsConsumed)

        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-09").getOrThrow()
        val (payment, receipt) = repository.recordPayment(uid, bill.billId, 300_000L, "UPI", "2026-10-05", "UTR123456", "Part payment").getOrThrow()

        repository.saveDocument(
            uid, "ID_PROOF", "aadhaar.pdf", Uri.fromFile(idExtFile).toString(),
            "application/pdf", idProofBytes.size.toLong(), tenantId = tenant.tenantId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        repository.saveDocument(
            uid, "AGREEMENT", "agreement.pdf", Uri.fromFile(agrExtFile).toString(),
            "application/pdf", agreementBytes.size.toLong(), propertyId = prop.propertyId, unitId = unit.unitId, tenantId = tenant.tenantId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        repository.saveDocument(
            uid, "PAYMENT_PROOF", "upi_proof.png", Uri.fromFile(payExtFile).toString(),
            "image/png", payProofBytes.size.toLong(), propertyId = prop.propertyId, unitId = unit.unitId, tenantId = tenant.tenantId, billId = bill.billId, paymentId = payment.paymentId
        ).getOrThrow()
        repository.saveDocument(
            uid, "OTHER", "police_ver.pdf", Uri.fromFile(otherExtFile).toString(),
            "application/pdf", otherDocBytes.size.toLong(), tenantId = tenant.tenantId
        ).getOrThrow()

        val phases = mutableListOf<BackupProgressPhase>()
        val report = repository.createCompleteZipBackup(uid, recordTimestamp = true) { p ->
            phases.add(p.phase)
        }.getOrThrow()

        assertTrue(report.fileName.matches(Regex("RentBillBook_Backup_\\d{4}-\\d{2}-\\d{2}\\.zip")))
        assertTrue(report.zipFile.exists() && report.zipSizeBytes > 0L)
        assertTrue(report.zipVerified)
        assertTrue(report.isCompleteWithoutMissingFiles)
        assertTrue(report.missingOrFailedAttachments.isEmpty())
        assertEquals(7, report.expectedAttachmentCount)
        assertEquals(7, report.includedAttachmentsCount)
        assertEquals(7, report.checksumVerifiedCount)
        assertEquals(1, report.recordCounts.properties)
        assertEquals(1, report.recordCounts.units)
        assertEquals(1, report.recordCounts.tenants)
        assertEquals(1, report.recordCounts.tenancies)
        assertEquals(1, report.recordCounts.meterReadings)
        assertEquals(1, report.recordCounts.bills)
        assertEquals(1, report.recordCounts.payments)
        assertEquals(1, report.recordCounts.receipts)
        assertEquals(1, report.recordCounts.deposits)
        assertEquals(5, report.recordCounts.documents)

        assertTrue(phases.contains(BackupProgressPhase.EXPORTING_DATABASE))
        assertTrue(phases.contains(BackupProgressPhase.PACKAGING_ZIP))
        assertTrue(phases.contains(BackupProgressPhase.VERIFYING_ZIP))
        assertTrue(phases.contains(BackupProgressPhase.COMPLETED))

        ZipFile(report.zipFile).use { zip ->
            val backupEntry = zip.getEntry("backup.json")
            val manifestEntry = zip.getEntry("manifest.json")
            assertNotNull(backupEntry)
            assertNotNull(manifestEntry)

            val backupText = zip.getInputStream(backupEntry).bufferedReader().readText()
            assertFalse(backupText.contains("4826"))
            assertFalse(backupText.contains("pinHash"))
            assertFalse(backupText.contains("pinSalt"))
            val backupJson = JSONObject(backupText)
            assertEquals("RentBillBook", backupJson.getString("app"))
            assertEquals(BackupZipManager.ZIP_BACKUP_VERSION, backupJson.getInt("backupVersion"))

            val manifestJson = JSONObject(zip.getInputStream(manifestEntry).bufferedReader().readText())
            assertEquals(7, manifestJson.getInt("attachmentCount"))

            val categoriesPresent = report.manifestEntries.map { it.fileCategory }.toSet()
            assertEquals(
                setOf(
                    "properties",
                    "tenant_photos",
                    "identity_proofs",
                    "agreements",
                    "meter_readings",
                    "payment_proofs",
                    "other_documents"
                ),
                categoriesPresent
            )

            // Verify every manifest entry matches exact binary content & SHA-256 in ZIP
            for (entry in report.manifestEntries) {
                val zipEntry = zip.getEntry(entry.zipPath)
                assertNotNull("Missing zip entry ${entry.zipPath}", zipEntry)
                val entryBytes = zip.getInputStream(zipEntry).readBytes()
                assertEquals(entry.fileSize, entryBytes.size.toLong())
                assertEquals(entry.checksum, AttachmentStorageManager.sha256Hex(entryBytes))
            }
        }
    }

    @Test
    fun `missing local and cloud attachments are explicitly reported and never replaced with dummy files`() = runBlocking {
        val sample = createTempSampleFile("lost_doc.pdf", "RealData".toByteArray())
        val doc = repository.saveDocument(
            uid, "AGREEMENT", "lost_doc.pdf", Uri.fromFile(sample).toString(),
            "application/pdf", 8L
        ).getOrThrow()

        // Simulate missing local binary before backup
        val localFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)
        assertNotNull(localFile)
        assertTrue(localFile!!.delete())

        val report = repository.createCompleteZipBackup(uid).getOrThrow()
        assertFalse(report.isCompleteWithoutMissingFiles)
        assertEquals(1, report.expectedAttachmentCount)
        assertEquals(0, report.includedAttachmentsCount)
        assertEquals(1, report.missingOrFailedAttachments.size)
        assertEquals("lost_doc.pdf", report.missingOrFailedAttachments.first().fileName)

        ZipFile(report.zipFile).use { zip ->
            assertEquals(0, zip.entries().toList().count { it.name.startsWith("attachments/") })
        }
    }

    @Test
    fun `complete ZIP restores into fresh database, reattaches all photos and files, and preserves exact financials`() = runBlocking {
        val propBytes = "PROPERTY_IMAGE_DATA_V1".toByteArray()
        val idBytes = "ID_PROOF_DATA_V1".toByteArray()
        val propFile = createTempSampleFile("prop_restore.jpg", propBytes)
        val idFile = createTempSampleFile("id_restore.pdf", idBytes)

        val prop = repository.saveProperty(
            uid, null, "Shree Heights", "Nagpur", "Residential Building",
            photoPath = Uri.fromFile(propFile).toString(), notes = "Corner plot"
        ).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 201", "ROOM", "2nd", 600_000L, 1000L, true, "M201", null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Anil Kumar", "9988776655", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            uid, prop.propertyId, unit.unitId, tenant.tenantId, "2026-10-01",
            600_000L, 1000L, 500L, 1_200_000L, "2026-10-01"
        ).getOrThrow()
        repository.recordMeterReading(uid, prop.propertyId, unit.unitId, 560L, "2026-11-01", null, false).getOrThrow()
        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-10").getOrThrow()
        repository.recordPayment(uid, bill.billId, 400_000L, "CASH", "2026-10-28", null, null).getOrThrow()
        val idDoc = repository.saveDocument(
            uid, "ID_PROOF", "id_restore.pdf", Uri.fromFile(idFile).toString(),
            "application/pdf", idBytes.size.toLong(), tenantId = tenant.tenantId
        ).getOrThrow()

        val backupReport = repository.createCompleteZipBackup(uid).getOrThrow()
        assertTrue(backupReport.isCompleteWithoutMissingFiles)
        val zipCopyOutsideApp = createTempSampleFile("portable_backup.zip", backupReport.zipFile.readBytes())

        // Simulate fresh install / wiped device: clear DB AND delete all private attachments & photos!
        repository.clearAllBusinessData(uid, checkConnectivity = false).getOrThrow()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        assertEquals(0, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(0, db.billingPaymentDao().getBills(uid).size)

        // Inspect & Restore from portable ZIP
        val inspection = repository.inspectAnyBackup(uid, Uri.fromFile(zipCopyOutsideApp), zipCopyOutsideApp.name).getOrThrow()
        assertEquals(BackupArchiveKind.ZIP_COMPLETE, inspection.archiveKind)
        assertEquals(2, inspection.manifestAttachmentCount)
        assertTrue(inspection.corruptedOrMissingEntries.isEmpty())

        val restoreReport = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.MERGE_KEEP_EXISTING,
            confirmOverwrite = false,
            uploadRestoredFilesToCloud = true
        ).getOrThrow()

        assertTrue(restoreReport.verifiedInDatabase)
        assertEquals(2, restoreReport.attachmentsExpected)
        assertEquals(2, restoreReport.attachmentsRestored)
        assertTrue(restoreReport.missingOrFailedAttachments.isEmpty())
        assertEquals(1, restoreReport.attachmentsUploadedToCloud) // 1 DocumentEntity uploaded to cloud storage

        // Verify restored DB entities, exact amounts & balances, and working file paths for viewing
        val restoredProp = db.propertyUnitDao().getProperty(uid, prop.propertyId)!!
        val restoredPropFile = AttachmentStorageManager.resolvePhotoModel(context, restoredProp.photoPath) as? File
        assertNotNull(restoredPropFile)
        assertArrayEquals(propBytes, restoredPropFile!!.readBytes())

        val restoredDoc = db.documentNotificationSyncDao().getDocuments(uid).first { it.documentId == idDoc.documentId }
        val restoredDocLocal = AttachmentStorageManager.findReadableLocalFileForDocument(context, restoredDoc)
        assertNotNull(restoredDocLocal)
        assertArrayEquals(idBytes, restoredDocLocal!!.readBytes())
        assertEquals("UPLOADED", restoredDoc.uploadStatus)

        val liveState = viewModel.uiState.first { it.bills.isNotEmpty() && it.payments.isNotEmpty() }
        assertEquals(1, liveState.receipts.size)
        assertEquals(1, liveState.deposits.size)

        val summary = BillingEngine.buildMonthlyFinancialSummary(
            yearMonth = "2026-10",
            bills = liveState.bills,
            payments = liveState.payments,
            allocations = liveState.allocations
        )
        assertEquals(660_000L, summary.totalBilledPaise) // 6000 rent + 60*10 electricity = 6600
        assertEquals(400_000L, summary.totalCollectionPaise)
        assertEquals(260_000L, summary.totalPendingPaise)
    }

    @Test
    fun `tampered ZIP SHA-256 and cross-account backups are detected and rejected cleanly`() = runBlocking {
        val sampleFile = createTempSampleFile("secret_agr.pdf", "ORIGINAL_BYTES".toByteArray())
        repository.saveDocument(
            uid, "AGREEMENT", "secret_agr.pdf", Uri.fromFile(sampleFile).toString(),
            "application/pdf", 14L
        ).getOrThrow()
        val backupReport = repository.createCompleteZipBackup(uid).getOrThrow()

        // Cross-account restore attempt must fail with SecurityException
        val crossAccount = repository.inspectAnyBackup(
            otherUid, Uri.fromFile(backupReport.zipFile), backupReport.fileName
        )
        assertTrue(crossAccount.isFailure)
        assertTrue(crossAccount.exceptionOrNull() is SecurityException)

        // Tamper with an attachment entry inside a copied ZIP without updating manifest checksum
        val tamperedZip = createTempSampleFile("tampered.zip", ByteArray(0))
        ZipFile(backupReport.zipFile).use { src ->
            ZipOutputStream(FileOutputStream(tamperedZip)).use { zos ->
                src.entries().toList().forEach { entry ->
                    zos.putNextEntry(ZipEntry(entry.name))
                    if (entry.name.startsWith("attachments/")) {
                        zos.write("CORRUPTED_BYTES".toByteArray())
                    } else {
                        zos.write(src.getInputStream(entry).readBytes())
                    }
                    zos.closeEntry()
                }
            }
        }

        val inspectTampered = repository.inspectAnyBackup(uid, Uri.fromFile(tamperedZip), "tampered.zip").getOrThrow()
        assertEquals(1, inspectTampered.corruptedOrMissingEntries.size)
        assertTrue(inspectTampered.corruptedOrMissingEntries.first().reason.contains("Checksum", ignoreCase = true))

        // Corrupt non-zip/non-json bytes must fail inspection
        val garbage = createTempSampleFile("corrupt.zip", "NOT_A_ZIP_OR_JSON".toByteArray())
        assertTrue(repository.inspectAnyBackup(uid, Uri.fromFile(garbage), "corrupt.zip").isFailure)
    }

    @Test
    fun `overwrite mode requires confirmation, replaces existing data when confirmed, and merge keeps existing data`() = runBlocking {
        val p1 = repository.saveProperty(uid, null, "Alpha Tower", "Pune", "Residential Building", photoPath = null, notes = null).getOrThrow()
        val backupWithOnlyAlpha = repository.createCompleteZipBackup(uid).getOrThrow()

        // Add Beta Tower after backup was taken
        val p2 = repository.saveProperty(uid, null, "Beta Plaza", "Mumbai", "Commercial Complex", photoPath = null, notes = null).getOrThrow()
        assertEquals(2, db.propertyUnitDao().getProperties(uid).size)

        val inspection = repository.inspectAnyBackup(
            uid, Uri.fromFile(backupWithOnlyAlpha.zipFile), backupWithOnlyAlpha.fileName
        ).getOrThrow()
        assertTrue(inspection.hasExistingLocalData)

        // Overwrite without explicit confirmation must fail
        val unconfirmedOverwrite = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.OVERWRITE_EXISTING,
            confirmOverwrite = false,
            uploadRestoredFilesToCloud = false
        )
        assertTrue(unconfirmedOverwrite.isFailure)
        assertEquals(2, db.propertyUnitDao().getProperties(uid).size)

        // Merge keeps Beta Plaza
        val mergeRes = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.MERGE_KEEP_EXISTING,
            confirmOverwrite = false,
            uploadRestoredFilesToCloud = false
        ).getOrThrow()
        assertEquals(2, db.propertyUnitDao().getProperties(uid).size)
        assertTrue(mergeRes.verifiedInDatabase)

        // Confirmed Overwrite replaces local business tables with snapshot (only Alpha Tower)
        val overwriteRes = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.OVERWRITE_EXISTING,
            confirmOverwrite = true,
            uploadRestoredFilesToCloud = false
        ).getOrThrow()
        assertTrue(overwriteRes.verifiedInDatabase)
        val afterOverwrite = db.propertyUnitDao().getProperties(uid)
        assertEquals(1, afterOverwrite.size)
        assertEquals(p1.propertyId, afterOverwrite.first().propertyId)
        assertFalse(afterOverwrite.any { it.propertyId == p2.propertyId })
    }

    @Test
    fun `offline upload marks FAILED preserving local file and retryPendingDocumentUploads promotes to UPLOADED`() = runBlocking {
        val docBytes = "TENANT_PAYMENT_PROOF_IMAGE".toByteArray()
        val extFile = createTempSampleFile("pay_retry.png", docBytes)
        val doc = repository.saveDocument(
            uid, "PAYMENT_PROOF", "pay_retry.png", Uri.fromFile(extFile).toString(),
            "image/png", docBytes.size.toLong()
        ).getOrThrow()
        assertEquals("PENDING_UPLOAD", doc.uploadStatus)

        // First upload attempt fails due to offline transport -> status FAILED, local file preserved!
        transport.failNextUpload = true
        val (up1, fail1) = repository.retryPendingDocumentUploads(uid).getOrThrow()
        assertEquals(0, up1)
        assertEquals(1, fail1)

        val afterFail = db.documentNotificationSyncDao().getDocuments(uid).first { it.documentId == doc.documentId }
        assertEquals("FAILED", afterFail.uploadStatus)
        val localCopy = AttachmentStorageManager.findReadableLocalFileForDocument(context, afterFail)
        assertNotNull(localCopy)
        assertArrayEquals(docBytes, localCopy!!.readBytes())

        // Network returns -> automatic retry uploads to cloud storage and updates status to UPLOADED
        transport.failNextUpload = false
        val (up2, fail2) = repository.retryPendingDocumentUploads(uid).getOrThrow()
        assertEquals(1, up2)
        assertEquals(0, fail2)

        val afterSuccess = db.documentNotificationSyncDao().getDocuments(uid).first { it.documentId == doc.documentId }
        assertEquals("UPLOADED", afterSuccess.uploadStatus)
        assertTrue(afterSuccess.storagePath.startsWith("landlords/$uid/payment-proofs/"))
        assertTrue(transport.objects.containsKey(afterSuccess.storagePath))
        assertArrayEquals(docBytes, transport.objects[afterSuccess.storagePath]?.first)
    }

    @Test
    fun `legacy JSON backup restores database records and explicitly reports unrecoverable attachments`() = runBlocking {
        val sampleFile = createTempSampleFile("legacy_id.pdf", "LEGACY_ID".toByteArray())
        repository.saveProperty(uid, null, "Legacy Building", "Nashik", "Residential Building", photoPath = null, notes = null).getOrThrow()
        val doc = repository.saveDocument(
            uid, "ID_PROOF", "legacy_id.pdf", Uri.fromFile(sampleFile).toString(),
            "application/pdf", 9L
        ).getOrThrow()

        val legacyJson = repository.createJsonBackup(uid, recordTimestamp = false)
        val legacyFile = createTempSampleFile("legacy_backup.json", legacyJson.toByteArray())

        // Clear DB and delete local attachment so binary cannot be recovered
        repository.clearAllBusinessData(uid, checkConnectivity = false).getOrThrow()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()

        val inspection = repository.inspectAnyBackup(uid, Uri.fromFile(legacyFile), "legacy_backup.json").getOrThrow()
        assertEquals(BackupArchiveKind.LEGACY_JSON, inspection.archiveKind)
        assertEquals(1, inspection.counts.properties)
        assertEquals(1, inspection.counts.documents)
        assertEquals(0, inspection.manifestAttachmentCount)

        val restoreReport = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.MERGE_KEEP_EXISTING,
            confirmOverwrite = false,
            uploadRestoredFilesToCloud = false
        ).getOrThrow()

        assertTrue(restoreReport.verifiedInDatabase)
        assertEquals(1, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(0, restoreReport.attachmentsRestored)
        assertEquals(1, restoreReport.missingOrFailedAttachments.size)
        assertEquals(doc.fileName, restoreReport.missingOrFailedAttachments.first().fileName)
    }

    @Test
    fun `BackupRestoreExportScreen creates ZIP backup, displays Verification Report, and enforces overwrite confirmation warning`() {
        val sampleFile = createTempSampleFile("ui_doc.pdf", "UI_DOC_CONTENT".toByteArray())
        transport.failNextUpload = true
        runBlocking {
            repository.saveProperty(uid, null, "UI Heights", "Pune", "Residential Building", photoPath = null, notes = null).getOrThrow()
            repository.saveDocument(
                uid, "OTHER", "ui_doc.pdf", Uri.fromFile(sampleFile).toString(),
                "application/pdf", 14L
            ).getOrThrow()
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                BackupRestoreExportScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(hasTestTag("pending_cloud_uploads_card")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Pending cloud uploads banner is shown when LOCAL_ONLY / FAILED doc exists
        composeRule.onNodeWithTag("pending_cloud_uploads_card").assertIsDisplayed()
        composeRule.onNodeWithTag("retry_cloud_uploads_button").assertIsDisplayed()

        // Create Complete ZIP Backup
        composeRule.onNodeWithTag("create_backup_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.latestBackupReport.value != null &&
                composeRule.onAllNodes(hasTestTag("backup_verification_report")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_verification_report").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("download_backup_zip_button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("share_backup_zip_button").performScrollTo().assertIsDisplayed().assertIsEnabled()

        val zipReport = viewModel.latestBackupReport.value!!
        assertTrue(zipReport.isCompleteWithoutMissingFiles)

        // Restore button remains disabled until a file is chosen in UI
        composeRule.onNodeWithTag("restore_data_button").performScrollTo().assertIsNotEnabled()
    }
}
