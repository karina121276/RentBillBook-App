package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.content.Context
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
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
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class PaymentConflictException(message: String) : Exception(message)
class DeviceRevokedException(message: String) : Exception(message)

data class AttachmentUploadProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L
) {
    val fraction: Float
        get() {
            if (totalCount <= 0) return 0f
            val fileFraction = if (totalBytes > 0L) {
                (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
            return ((currentIndex.toFloat() + fileFraction) / totalCount.toFloat()).coerceIn(0f, 1f)
        }
}

data class AttachmentFailureDetail(
    val documentId: String,
    val fileName: String,
    val errorMessage: String
)

data class AttachmentSyncBatchResult(
    val uploadedCount: Int,
    val failedCount: Int,
    val failures: List<AttachmentFailureDetail> = emptyList()
) {
    val firstErrorSummary: String?
        get() = failures.firstOrNull()?.errorMessage
}

/**
 * Real Cloud Firestore push & pull synchronization engine targeting the provisioned custom database ID.
 * Enforces strict landlord isolation under /landlords/{landlordId}/... and 1:1 parity with firestore.rules.
 */
class FirestoreSyncService(
    private val dbProvider: () -> FirebaseFirestore,
    private val localDb: RentBillBookDatabase,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth },
    private val storageService: FirebaseStorageService? = null,
    private val securityManager: PinSecurityManager? = null,
    private val authenticatedUidOverride: (() -> String?)? = null
) {
    private val db: FirebaseFirestore by lazy { dbProvider() }
    private val auth: FirebaseAuth by lazy { authProvider() }
    private val syncMutex = Mutex()

    constructor(
        context: Context,
        localDb: RentBillBookDatabase,
        storageService: FirebaseStorageService? = null,
        securityManager: PinSecurityManager? = PinSecurityManager(context.applicationContext)
    ) : this(
        dbProvider = {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id).trim()
            require(dbId.isNotBlank() && dbId != "(default)") {
                "firestore_database_id must be configured to a named Firestore database."
            }
            FirebaseFirestore.getInstance(dbId)
        },
        localDb = localDb,
        storageService = storageService,
        securityManager = securityManager
    )

    private fun requireLandlordUid(expectedLandlordId: String): String {
        val uid = authenticatedUidOverride?.invoke() ?: auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedLandlordId) { "Signed-in user does not match requested landlord." }
        return uid
    }

    private fun landlordDoc(landlordId: String) =
        db.collection("landlords").document(landlordId)

    /**
     * Checks if this device was remotely revoked by the landlord on another device.
     */
    suspend fun isDeviceRevoked(landlordId: String, deviceId: String): Boolean {
        val path = "landlords/$landlordId/devices/$deviceId"
        return try {
            requireLandlordUid(landlordId)
            val snap = landlordDoc(landlordId).collection("devices").document(deviceId).get().await()
            if (!snap.exists()) false else snap.getString("status") == "REVOKED"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    /**
     * Processes all pending items in the local Room SyncQueue, then pulls remote updates from Firestore.
     */
    suspend fun syncAll(landlordId: String, deviceId: String): Result<Int> = syncMutex.withLock {
        return@withLock try {
            requireLandlordUid(landlordId)
            if (isDeviceRevoked(landlordId, deviceId)) {
                localDb.landlordDao().revokeDevice(landlordId, deviceId)
                return@withLock Result.failure(DeviceRevokedException("This device has been removed from your RentBillBook account."))
            }

            if (securityManager?.getPendingCloudWipeLandlord() == landlordId) {
                val wipeRes = clearAllLandlordBusinessDataInternal(landlordId)
                if (wipeRes.isFailure) {
                    return@withLock Result.failure(
                        wipeRes.exceptionOrNull() ?: IllegalStateException("Pending cloud data wipe failed.")
                    )
                }
                securityManager.setPendingCloudWipeLandlord(null)
            }

            val syncDao = localDb.documentNotificationSyncDao()
            val pending = syncDao.getPendingSyncItems(landlordId)
            var processedCount = 0

            for (item in pending) {
                val pushRes = pushQueueItem(item)
                if (pushRes.isSuccess) {
                    syncDao.updateSyncItemStatus(item.operationId, "SYNCED", item.retryCount, null)
                    processedCount++
                } else {
                    val err = pushRes.exceptionOrNull()
                    if (err is PaymentConflictException) {
                        syncDao.updateSyncItemStatus(
                            item.operationId,
                            "NEEDS_ATTENTION",
                            item.retryCount + 1,
                            err.message
                        )
                    } else {
                        syncDao.updateSyncItemStatus(
                            item.operationId,
                            "SYNC_FAILED",
                            item.retryCount + 1,
                            err?.localizedMessage ?: "Sync error"
                        )
                    }
                }
            }

            // Automatically retry any LOCAL_ONLY, PENDING_UPLOAD, FAILED, or stale UPLOADING documents
            // and never report UPLOADED until Firebase Storage confirms completion.
            val batchRes = uploadPendingOrFailedDocumentsInternal(landlordId, pushFirestoreRecord = true)
            processedCount += batchRes.uploadedCount

            pullRemoteChanges(landlordId)

            // Update device lastSuccessfulSyncAt on server and locally
            val now = System.currentTimeMillis()
            val deviceRef = landlordDoc(landlordId).collection("devices").document(deviceId)
            try {
                val snap = deviceRef.get().await()
                if (snap.exists()) {
                    deviceRef.update(
                        mapOf(
                            "lastActiveAt" to FieldValue.serverTimestamp(),
                            "lastSuccessfulSyncAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                val localDevice = localDb.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == deviceId }
                if (localDevice != null) {
                    localDb.landlordDao().upsertDevice(
                        localDevice.copy(lastActiveAt = now, lastSuccessfulSyncAt = now)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, deviceRef.path)
            }

            syncDao.pruneSyncedQueue(now - 7L * 24L * 3600L * 1000L)
            Result.success(processedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "landlords/$landlordId")
            Result.failure(e)
        }
    }

    private suspend fun pushQueueItem(item: SyncQueueEntity): Result<Unit> {
        val landlordId = item.landlordId
        val docPath = if (item.entityType == "LANDLORD") {
            "landlords/$landlordId"
        } else {
            "landlords/$landlordId/${collectionNameFor(item.entityType)}/${item.entityId}"
        }
        return try {
            requireLandlordUid(landlordId)
            val json = JSONObject(item.payload)

            if (item.entityType == "PAYMENT" && item.operationType == "CREATE") {
                pushPaymentWithConflictCheck(landlordId, item.entityId, json)
                return Result.success(Unit)
            }

            val ref = if (item.entityType == "LANDLORD") {
                landlordDoc(landlordId)
            } else {
                landlordDoc(landlordId).collection(collectionNameFor(item.entityType)).document(item.entityId)
            }

            when (item.operationType) {
                "DELETE" -> {
                    if (item.entityType == "DOCUMENT" && storageService != null) {
                        val cloudPath = json.optNonBlank("storagePath")
                        if (!cloudPath.isNullOrBlank()) {
                            storageService.deleteCloudFileIfOwned(landlordId, cloudPath)
                        }
                    }
                    ref.delete().await()
                }
                "CREATE" -> {
                    if (item.entityType == "DOCUMENT" && storageService != null) {
                        val uploadOutcome = maybeUploadLocalDocumentToStorage(landlordId, item.entityId, json)
                        if (uploadOutcome.isFailure) {
                            return Result.failure(
                                uploadOutcome.exceptionOrNull()
                                    ?: IllegalStateException("Attachment upload to Firebase Storage failed.")
                            )
                        }
                    } else if (storageService != null) {
                        maybeUploadEntityAssetToStorage(landlordId, item.entityType, item.entityId, json)
                    }
                    val existingSnap = ref.get().await()
                    if (!existingSnap.exists()) {
                        val map = buildCreateMap(item.entityType, landlordId, json)
                        ref.set(map).await()
                    } else if (isMutableOnCreateRetry(item.entityType, existingSnap)) {
                        val updateMap = buildUpdateMap(item.entityType, json)
                        if (updateMap.isNotEmpty()) {
                            ref.update(updateMap).await()
                        }
                    }
                }
                "UPDATE" -> {
                    if (storageService != null && item.entityType != "DOCUMENT") {
                        maybeUploadEntityAssetToStorage(landlordId, item.entityType, item.entityId, json)
                    }
                    val existingSnap = ref.get().await()
                    if (!existingSnap.exists()) {
                        val hydrated = hydratePayloadForCreate(item.entityType, landlordId, item.entityId, json)
                        if (hydrated != null) {
                            val map = buildCreateMap(item.entityType, landlordId, hydrated)
                            ref.set(map).await()
                        }
                    } else if (canApplyUpdate(item.entityType, existingSnap, json)) {
                        val updateMap = buildUpdateMap(item.entityType, json)
                        if (updateMap.isNotEmpty()) {
                            ref.update(updateMap).await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PaymentConflictException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Uploads local entity photo/PDF assets (Property photo, Tenant photo, Landlord avatar, Receipt PDF)
     * to structured Firebase Storage paths before writing metadata to Firestore.
     * Preserves local cached copy via AttachmentStorageManager.indexCloudLocalFile.
     */
    private suspend fun maybeUploadEntityAssetToStorage(
        landlordId: String,
        entityType: String,
        entityId: String,
        json: JSONObject
    ) {
        val svc = storageService ?: return
        val fieldName = when (entityType) {
            "PROPERTY" -> "photoPath"
            "TENANT", "LANDLORD" -> "profilePhotoPath"
            "RECEIPT" -> "pdfStoragePath"
            else -> return
        }
        val rawPath = json.optNonBlank(fieldName) ?: return
        if (rawPath.startsWith("landlords/$landlordId/")) return

        val uploadRes = svc.uploadEntityFile(
            landlordId = landlordId,
            entityType = entityType,
            entityId = entityId,
            localUriOrPath = rawPath
        )
        uploadRes.onSuccess { cloudPath ->
            json.put(fieldName, cloudPath)
            when (entityType) {
                "PROPERTY" -> {
                    localDb.propertyUnitDao().getProperty(landlordId, entityId)?.let { prop ->
                        localDb.propertyUnitDao().upsertProperty(prop.copy(photoPath = cloudPath))
                    }
                }
                "TENANT" -> {
                    localDb.tenantTenancyDao().getTenant(landlordId, entityId)?.let { tenant ->
                        localDb.tenantTenancyDao().upsertTenant(tenant.copy(profilePhotoPath = cloudPath))
                    }
                }
                "LANDLORD" -> {
                    localDb.landlordDao().getLandlord(landlordId)?.let { landlord ->
                        localDb.landlordDao().upsert(landlord.copy(profilePhotoPath = cloudPath))
                    }
                }
                "RECEIPT" -> {
                    localDb.billingPaymentDao().getReceipts(landlordId)
                        .firstOrNull { it.receiptId == entityId }
                        ?.let { receipt ->
                            localDb.billingPaymentDao().upsertReceipt(receipt.copy(pdfStoragePath = cloudPath))
                        }
                }
            }
        }
    }

    /**
     * Uploads a local document binary to private Firebase Storage.
     * Tracks UPLOADING -> UPLOADED/FAILED without deleting local files prior to cloud confirmation,
     * and returns the real Result<String> so failures propagate to SyncQueue and UI diagnostics.
     */
    private suspend fun maybeUploadLocalDocumentToStorage(
        landlordId: String,
        documentId: String,
        json: JSONObject
    ): Result<String> {
        val svc = storageService
            ?: return Result.failure(IllegalStateException("Firebase Storage service is not configured."))
        val docDao = localDb.documentNotificationSyncDao()
        val existingLocal = docDao.getDocuments(landlordId).firstOrNull { it.documentId == documentId }
        val status = existingLocal?.uploadStatus ?: json.optString("uploadStatus", "PENDING_UPLOAD")
        val currentPath = existingLocal?.storagePath?.takeIf { it.isNotBlank() } ?: json.optString("storagePath", "")
        if (status == "UPLOADED" && currentPath.startsWith("landlords/$landlordId/")) {
            return Result.success(currentPath)
        }
        if (currentPath.isBlank()) {
            return Result.failure(IllegalStateException("Attachment storage path is empty."))
        }

        val targetDoc = existingLocal ?: DocumentEntity(
            documentId = documentId,
            landlordId = landlordId,
            propertyId = json.optNonBlank("propertyId"),
            unitId = json.optNonBlank("unitId"),
            tenantId = json.optNonBlank("tenantId"),
            tenancyId = json.optNonBlank("tenancyId"),
            billId = json.optNonBlank("billId"),
            paymentId = json.optNonBlank("paymentId"),
            documentType = json.optString("documentType", "OTHER"),
            fileName = json.optString("fileName", "document"),
            storagePath = currentPath,
            mimeType = json.optString("mimeType", "application/octet-stream"),
            fileSize = json.optLong("fileSize", 1L),
            uploadedAt = System.currentTimeMillis(),
            uploadStatus = "UPLOADING"
        )

        if (existingLocal != null) {
            docDao.upsertDocument(existingLocal.copy(uploadStatus = "UPLOADING"))
        }

        val uploadRes = svc.uploadLocalDocument(targetDoc)
        return uploadRes.onSuccess { cloudPath ->
            json.put("storagePath", cloudPath)
            json.put("uploadStatus", "UPLOADED")
            if (existingLocal != null) {
                docDao.upsertDocument(
                    existingLocal.copy(storagePath = cloudPath, uploadStatus = "UPLOADED")
                )
            }
        }.onFailure {
            // Retain original local file and storagePath untouched; mark FAILED for automatic retry.
            json.put("uploadStatus", "FAILED")
            if (existingLocal != null) {
                docDao.upsertDocument(existingLocal.copy(uploadStatus = "FAILED"))
            }
        }
    }

    /**
     * Checks whether any pending/failed SyncQueue items or un-uploaded documents remain for [landlordId],
     * used by SyncWorker to schedule exponential backoff retry instead of stopping early.
     */
    suspend fun hasPendingOrFailedWork(landlordId: String): Boolean {
        val dao = localDb.documentNotificationSyncDao()
        val pendingQueue = dao.getPendingSyncItems(landlordId)
        if (pendingQueue.isNotEmpty()) return true
        val pendingDocs = dao.getDocuments(landlordId).any { doc ->
            doc.uploadStatus in setOf("LOCAL_ONLY", "PENDING_UPLOAD", "FAILED", "UPLOADING") ||
                (doc.uploadStatus == "UPLOADED" && !doc.storagePath.startsWith("landlords/$landlordId/"))
        }
        return pendingDocs
    }

    /**
     * Uploads all LOCAL_ONLY, PENDING_UPLOAD, FAILED, or stale UPLOADING documents for [landlordId]
     * to Firebase Storage. Returns Pair(uploadedCount, failedCount) for backward compatibility.
     */
    suspend fun retryPendingDocumentUploads(landlordId: String): Pair<Int, Int> {
        val batch = retryPendingDocumentUploadsDetailed(landlordId)
        return batch.uploadedCount to batch.failedCount
    }

    /**
     * Uploads all pending/failed documents for [landlordId] with real progress callbacks and exact
     * per-attachment error details. Also retries un-uploaded local property/tenant photos.
     */
    suspend fun retryPendingDocumentUploadsDetailed(
        landlordId: String,
        onProgress: (AttachmentUploadProgress) -> Unit = {}
    ): AttachmentSyncBatchResult = syncMutex.withLock {
        requireLandlordUid(landlordId)
        val batch = uploadPendingOrFailedDocumentsInternal(
            landlordId = landlordId,
            pushFirestoreRecord = true,
            onlyDocumentId = null,
            onProgress = onProgress
        )
        // Best-effort retry for local property/tenant photos not yet uploaded to Storage
        retryPendingEntityPhotosInternal(landlordId)
        batch
    }

    /**
     * Retries uploading a single specific document immediately from Tenant Details or Preview.
     */
    suspend fun retrySingleDocumentUpload(
        landlordId: String,
        documentId: String,
        onProgress: (AttachmentUploadProgress) -> Unit = {}
    ): AttachmentSyncBatchResult = syncMutex.withLock {
        requireLandlordUid(landlordId)
        uploadPendingOrFailedDocumentsInternal(
            landlordId = landlordId,
            pushFirestoreRecord = true,
            onlyDocumentId = documentId,
            onProgress = onProgress
        )
    }

    private suspend fun retryPendingEntityPhotosInternal(landlordId: String) {
        val svc = storageService ?: return
        val props = localDb.propertyUnitDao().getProperties(landlordId)
        for (prop in props) {
            val raw = prop.photoPath?.takeIf { it.isNotBlank() && !it.startsWith("landlords/$landlordId/") } ?: continue
            svc.uploadEntityFile(landlordId, "PROPERTY", prop.propertyId, raw).onSuccess { cloudPath ->
                localDb.propertyUnitDao().upsertProperty(prop.copy(photoPath = cloudPath))
                runCatching {
                    landlordDoc(landlordId).collection("properties").document(prop.propertyId)
                        .update(mapOf("photoPath" to cloudPath, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }
            }
        }
        val tenants = localDb.tenantTenancyDao().getTenants(landlordId)
        for (tenant in tenants) {
            val raw = tenant.profilePhotoPath?.takeIf { it.isNotBlank() && !it.startsWith("landlords/$landlordId/") } ?: continue
            svc.uploadEntityFile(landlordId, "TENANT", tenant.tenantId, raw).onSuccess { cloudPath ->
                localDb.tenantTenancyDao().upsertTenant(tenant.copy(profilePhotoPath = cloudPath))
                runCatching {
                    landlordDoc(landlordId).collection("tenants").document(tenant.tenantId)
                        .update(mapOf("profilePhotoPath" to cloudPath, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }
            }
        }
    }

    private suspend fun uploadPendingOrFailedDocumentsInternal(
        landlordId: String,
        pushFirestoreRecord: Boolean,
        onlyDocumentId: String? = null,
        onProgress: (AttachmentUploadProgress) -> Unit = {}
    ): AttachmentSyncBatchResult {
        val svc = storageService ?: return AttachmentSyncBatchResult(0, 0)
        val docDao = localDb.documentNotificationSyncDao()
        val allDocs = docDao.getDocuments(landlordId)
        val candidates = allDocs.filter { doc ->
            val matchesId = onlyDocumentId == null || doc.documentId == onlyDocumentId
            matchesId && (
                doc.uploadStatus in setOf("LOCAL_ONLY", "PENDING_UPLOAD", "FAILED", "UPLOADING") ||
                    (doc.uploadStatus == "UPLOADED" && !doc.storagePath.startsWith("landlords/$landlordId/"))
                )
        }
        var uploaded = 0
        var failed = 0
        val failures = mutableListOf<AttachmentFailureDetail>()
        val total = candidates.size

        candidates.forEachIndexed { index, doc ->
            onProgress(
                AttachmentUploadProgress(
                    currentIndex = index,
                    totalCount = total,
                    currentFileName = doc.fileName,
                    bytesTransferred = 0L,
                    totalBytes = doc.fileSize.coerceAtLeast(1L)
                )
            )
            docDao.upsertDocument(doc.copy(uploadStatus = "UPLOADING"))
            val uploadRes = svc.uploadLocalDocument(doc) { transferred, totalBytes ->
                onProgress(
                    AttachmentUploadProgress(
                        currentIndex = index,
                        totalCount = total,
                        currentFileName = doc.fileName,
                        bytesTransferred = transferred,
                        totalBytes = totalBytes.coerceAtLeast(1L)
                    )
                )
            }
            uploadRes.onSuccess { cloudPath ->
                val updatedDoc = doc.copy(storagePath = cloudPath, uploadStatus = "UPLOADED")
                docDao.upsertDocument(updatedDoc)

                // Mark any pending/failed sync queue CREATE entries for this document as SYNCED
                val existingQueueItems = docDao.getPendingSyncItems(landlordId)
                    .filter { it.entityType == "DOCUMENT" && it.entityId == doc.documentId }

                var firestoreSynced = !pushFirestoreRecord
                if (pushFirestoreRecord) {
                    val fsRes = runCatching {
                        val docRef = landlordDoc(landlordId).collection("documents").document(doc.documentId)
                        val snap = docRef.get().await()
                        if (!snap.exists()) {
                            val payload = JSONObject().apply {
                                if (updatedDoc.propertyId != null) put("propertyId", updatedDoc.propertyId)
                                if (updatedDoc.unitId != null) put("unitId", updatedDoc.unitId)
                                if (updatedDoc.tenantId != null) put("tenantId", updatedDoc.tenantId)
                                if (updatedDoc.tenancyId != null) put("tenancyId", updatedDoc.tenancyId)
                                if (updatedDoc.billId != null) put("billId", updatedDoc.billId)
                                if (updatedDoc.paymentId != null) put("paymentId", updatedDoc.paymentId)
                                put("documentType", updatedDoc.documentType)
                                put("fileName", updatedDoc.fileName)
                                put("storagePath", cloudPath)
                                put("mimeType", updatedDoc.mimeType)
                                put("fileSize", updatedDoc.fileSize)
                                put("uploadStatus", "UPLOADED")
                            }
                            docRef.set(buildCreateMap("DOCUMENT", landlordId, payload)).await()
                        } else {
                            docRef.update(
                                mapOf(
                                    "storagePath" to cloudPath,
                                    "uploadStatus" to "UPLOADED"
                                )
                            ).await()
                        }
                    }
                    firestoreSynced = fsRes.isSuccess
                    if (fsRes.isFailure) {
                        // Queue a metadata-only UPDATE so Firestore converges without re-uploading binary
                        docDao.enqueueSync(
                            SyncQueueEntity(
                                operationId = "sync_docmeta_${doc.documentId}",
                                landlordId = landlordId,
                                entityType = "DOCUMENT",
                                entityId = doc.documentId,
                                operationType = "UPDATE",
                                payload = JSONObject().apply {
                                    put("storagePath", cloudPath)
                                    put("uploadStatus", "UPLOADED")
                                }.toString(),
                                createdAt = System.currentTimeMillis(),
                                retryCount = 0,
                                syncStatus = "PENDING_SYNC",
                                lastError = fsRes.exceptionOrNull()?.localizedMessage
                            )
                        )
                    }
                }
                if (firestoreSynced) {
                    existingQueueItems.forEach { q ->
                        docDao.updateSyncItemStatus(q.operationId, "SYNCED", q.retryCount, null)
                    }
                }
                uploaded++
            }.onFailure { err ->
                val reason = err.message?.takeIf { it.isNotBlank() } ?: FirebaseStorageService.formatUploadError(err)
                docDao.upsertDocument(doc.copy(uploadStatus = "FAILED"))
                val existingQueueItems = docDao.getPendingSyncItems(landlordId)
                    .filter { it.entityType == "DOCUMENT" && it.entityId == doc.documentId }
                if (existingQueueItems.isEmpty()) {
                    docDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_docretry_${doc.documentId}",
                            landlordId = landlordId,
                            entityType = "DOCUMENT",
                            entityId = doc.documentId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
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
                                put("uploadStatus", "FAILED")
                            }.toString(),
                            createdAt = System.currentTimeMillis(),
                            retryCount = 1,
                            syncStatus = "SYNC_FAILED",
                            lastError = reason
                        )
                    )
                } else {
                    existingQueueItems.forEach { q ->
                        docDao.updateSyncItemStatus(q.operationId, "SYNC_FAILED", q.retryCount + 1, reason)
                    }
                }
                failures += AttachmentFailureDetail(
                    documentId = doc.documentId,
                    fileName = doc.fileName,
                    errorMessage = reason
                )
                failed++
            }
        }
        return AttachmentSyncBatchResult(
            uploadedCount = uploaded,
            failedCount = failed,
            failures = failures
        )
    }

    private fun isMutableOnCreateRetry(entityType: String, existingSnap: DocumentSnapshot): Boolean = when (entityType) {
        "LANDLORD", "DEVICE", "PROPERTY", "UNIT", "TENANT", "DEPOSIT", "DOCUMENT", "NOTIFICATION", "TENANCY_REMINDER" -> true
        "TENANCY" -> existingSnap.getString("tenancyStatus") != "MOVED_OUT"
        else -> false
    }

    private fun canApplyUpdate(entityType: String, existingSnap: DocumentSnapshot, json: JSONObject): Boolean = when (entityType) {
        "TENANCY" -> {
            if (existingSnap.getString("tenancyStatus") != "MOVED_OUT") {
                true
            } else {
                // Past tenancies permit move-out date / notes corrections only
                json.has("moveOutDate") || json.has("notes")
            }
        }
        "PAYMENT" -> existingSnap.getString("paymentStatus") != "REVERSED"
        "METER_READING" -> if (json.optBoolean("isEdit", false)) {
            existingSnap.getString("billId").isNullOrBlank()
        } else {
            true
        }
        "BILL" -> if (json.optBoolean("isCorrection", false)) {
            (existingSnap.getLong("totalPaidPaise") ?: 0L) == 0L
        } else {
            true
        }
        else -> true
    }

    /**
     * Hydrates a full CREATE payload from local Room when an UPDATE operation arrives for a document
     * that has not yet been created on Firestore (e.g., partial occupancy/status update).
     */
    private suspend fun hydratePayloadForCreate(
        entityType: String,
        landlordId: String,
        entityId: String,
        patch: JSONObject
    ): JSONObject? {
        return when (entityType) {
            "LANDLORD" -> localDb.landlordDao().getLandlord(landlordId)?.let { l ->
                JSONObject().apply {
                    put("fullName", patch.optNonBlank("fullName") ?: l.fullName)
                    put("email", l.email)
                    (patch.optNonBlank("phone") ?: l.phone)?.let { put("phone", it) }
                    (patch.optNonBlank("profilePhotoPath") ?: l.profilePhotoPath)?.let { put("profilePhotoPath", it) }
                    put("preferredLanguage", patch.optNonBlank("preferredLanguage") ?: l.preferredLanguage)
                    put("accountStatus", patch.optNonBlank("accountStatus") ?: l.accountStatus)
                }
            }
            "DEVICE" -> localDb.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == entityId }?.let { d ->
                JSONObject().apply {
                    put("deviceName", patch.optNonBlank("deviceName") ?: d.deviceName)
                    put("platform", d.platform)
                    put("status", patch.optNonBlank("status") ?: d.status)
                }
            }
            "PROPERTY" -> localDb.propertyUnitDao().getProperty(landlordId, entityId)?.let { p ->
                JSONObject().apply {
                    put("propertyName", p.propertyName)
                    put("address", p.address)
                    put("propertyType", p.propertyType)
                    put("totalUnits", p.totalUnits)
                    p.floorCount?.let { put("floorCount", it) }
                    p.photoPath?.let { put("photoPath", it) }
                    p.notes?.let { put("notes", it) }
                    put("active", p.isActive)
                }
            }
            "UNIT" -> localDb.propertyUnitDao().getUnit(landlordId, entityId)?.let { u ->
                JSONObject().apply {
                    put("propertyId", u.propertyId)
                    put("unitName", u.unitName)
                    put("unitType", u.unitType)
                    u.floor?.let { put("floor", it) }
                    put("monthlyRentPaise", u.monthlyRentPaise)
                    put("electricityRatePaise", u.electricityRatePaise)
                    put("meterApplicable", u.meterApplicable)
                    u.meterNumber?.let { put("meterNumber", it) }
                    put("occupancyStatus", patch.optNonBlank("occupancyStatus") ?: u.occupancyStatus)
                    u.notes?.let { put("notes", it) }
                }
            }
            "TENANT" -> localDb.tenantTenancyDao().getTenant(landlordId, entityId)?.let { t ->
                JSONObject().apply {
                    put("fullName", t.fullName)
                    put("mobileNumber", t.mobileNumber)
                    put("tenantType", t.tenantType)
                    put("memberCount", t.memberCount)
                    t.profilePhotoPath?.let { put("profilePhotoPath", it) }
                    t.notes?.let { put("notes", it) }
                }
            }
            "TENANCY" -> localDb.tenantTenancyDao().getTenancy(landlordId, entityId)?.let { tc ->
                JSONObject().apply {
                    put("propertyId", tc.propertyId)
                    put("unitId", tc.unitId)
                    put("tenantId", tc.tenantId)
                    put("moveInDate", tc.moveInDate)
                    tc.moveOutDate?.let { put("moveOutDate", it) }
                    put("monthlyRentPaise", tc.monthlyRentPaise)
                    put("electricityRatePaise", tc.electricityRatePaise)
                    put("initialMeterReading", tc.initialMeterReading)
                    tc.initialReadingDocumentId?.let { put("initialReadingDocumentId", it) }
                    put("depositAmountPaise", tc.depositAmountPaise)
                    tc.depositReceivedDate?.let { put("depositReceivedDate", it) }
                    put("depositStatus", tc.depositStatus)
                    put("tenancyStatus", tc.tenancyStatus)
                    tc.notes?.let { put("notes", it) }
                }
            }
            "DEPOSIT" -> localDb.tenantTenancyDao().getDeposits(landlordId).firstOrNull { it.depositId == entityId }?.let { dep ->
                JSONObject().apply {
                    put("tenancyId", dep.tenancyId)
                    put("tenantId", dep.tenantId)
                    put("unitId", dep.unitId)
                    put("depositAmountPaise", dep.depositAmountPaise)
                    put("receivedDate", dep.receivedDate)
                    put("refundAmountPaise", dep.refundAmountPaise)
                    dep.refundDate?.let { put("refundDate", it) }
                    put("status", dep.status)
                }
            }
            "NOTIFICATION" -> localDb.documentNotificationSyncDao().getNotifications(landlordId).firstOrNull { it.notificationId == entityId }?.let { n ->
                JSONObject().apply {
                    put("title", n.title)
                    put("message", n.message)
                    put("notificationType", n.notificationType)
                    n.relatedEntityId?.let { put("relatedEntityId", it) }
                    put("read", n.isRead)
                }
            }
            "TENANCY_REMINDER" -> localDb.reminderDao().getReminder(landlordId, entityId)?.let { r ->
                JSONObject().apply {
                    put("tenancyId", r.tenancyId)
                    put("propertyId", r.propertyId)
                    put("unitId", r.unitId)
                    put("tenantId", r.tenantId)
                    put("cycleKey", r.cycleKey)
                    put("billingPeriodStart", r.billingPeriodStart)
                    put("billingPeriodEnd", r.billingPeriodEnd)
                    put("dueDate", r.dueDate)
                    put("stage", patch.optNonBlank("stage") ?: r.stage)
                    put("readingCompleted", if (patch.has("readingCompleted")) patch.getBoolean("readingCompleted") else r.readingCompleted)
                    put("billCompleted", if (patch.has("billCompleted")) patch.getBoolean("billCompleted") else r.billCompleted)
                    (patch.optNonBlank("readingId") ?: r.readingId)?.let { put("readingId", it) }
                    (patch.optNonBlank("billId") ?: r.billId)?.let { put("billId", it) }
                    (patch.optNonBlank("lastNotifiedSlotKey") ?: r.lastNotifiedSlotKey)?.let { put("lastNotifiedSlotKey", it) }
                    (patch.optNonBlank("lastNotifiedDate") ?: r.lastNotifiedDate)?.let { put("lastNotifiedDate", it) }
                    put("dailySentCount", if (patch.has("dailySentCount")) patch.getInt("dailySentCount") else r.dailySentCount)
                    (patch.optNonBlank("lastNotifiedDeviceId") ?: r.lastNotifiedDeviceId)?.let { put("lastNotifiedDeviceId", it) }
                }
            }
            else -> null
        }
    }

    /**
     * Multi-device atomic transaction guard for offline payments:
     * Verifies on the authoritative Firestore bill that accepting this payment does not exceed remaining balance.
     * Promotes accepted payments from PENDING -> ACCEPTED and receipt from PROVISIONAL -> ISSUED.
     * Flags conflicting overpayments as REJECTED / NEEDS_ATTENTION without silently overwriting!
     */
    private suspend fun pushPaymentWithConflictCheck(
        landlordId: String,
        paymentId: String,
        json: JSONObject
    ) {
        val root = landlordDoc(landlordId)
        val paymentRef = root.collection("payments").document(paymentId)
        val billId = json.getString("billId")
        val billRef = root.collection("bills").document(billId)
        val amountPaise = json.getLong("amountPaise")
        val receiptId = json.optString("receiptId", "").ifBlank { null }

        val receiptRef = receiptId?.let { root.collection("receipts").document(it) }

        db.runTransaction { tx ->
            // Firestore requires ALL reads to execute before ANY writes in a transaction.
            val existingPay = tx.get(paymentRef)
            if (existingPay.exists()) {
                // Idempotent retry — already recorded on server
                return@runTransaction
            }
            val billSnap = tx.get(billRef)
            val rSnap = receiptRef?.let { tx.get(it) }

            if (billSnap.exists()) {
                val serverRemaining = billSnap.getLong("remainingAmountPaise") ?: 0L
                val serverTotalPayable = billSnap.getLong("totalPayablePaise") ?: 0L
                val serverTotalPaid = billSnap.getLong("totalPaidPaise") ?: 0L
                if (amountPaise > serverRemaining) {
                    throw PaymentConflictException(
                        "Multi-device conflict: Payment of ₹${amountPaise / 100.0} exceeds remaining server balance of ₹${serverRemaining / 100.0}."
                    )
                }
                val newPaid = serverTotalPaid + amountPaise
                val newRem = serverTotalPayable - newPaid
                val newStatus = when {
                    newRem == 0L -> "PAID"
                    newPaid > 0L -> "PARTIALLY_PAID"
                    else -> "NOT_PAID"
                }
                tx.update(
                    billRef,
                    mapOf(
                        "totalPaidPaise" to newPaid,
                        "remainingAmountPaise" to newRem,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val payPayload = buildCreateMap("PAYMENT", landlordId, json).toMutableMap()
            payPayload["syncStatus"] = "SYNCED"
            payPayload["paymentStatus"] = "ACCEPTED"
            tx.set(paymentRef, payPayload)

            if (receiptRef != null && rSnap != null && rSnap.exists()) {
                tx.update(
                    receiptRef,
                    mapOf(
                        "status" to "ISSUED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        // Mark local Room payment & receipt as server-accepted
        val localPay = localDb.billingPaymentDao().getPayment(landlordId, paymentId)
        if (localPay != null) {
            localDb.billingPaymentDao().upsertPayment(
                localPay.copy(syncStatus = "SYNCED", paymentStatus = "ACCEPTED")
            )
            val localReceipt = localDb.billingPaymentDao().getReceiptForPayment(landlordId, paymentId)
            if (localReceipt != null) {
                localDb.billingPaymentDao().upsertReceipt(localReceipt.copy(status = "ISSUED"))
            }
        }
    }

    private fun collectionNameFor(entityType: String): String = when (entityType) {
        "DEVICE" -> "devices"
        "PROPERTY" -> "properties"
        "UNIT" -> "units"
        "TENANT" -> "tenants"
        "TENANCY" -> "tenancies"
        "METER" -> "meters"
        "RATE_HISTORY" -> "rateHistory"
        "METER_READING" -> "meterReadings"
        "BILL" -> "bills"
        "BILL_LINE_ITEM" -> "billLineItems"
        "PAYMENT" -> "payments"
        "PAYMENT_ALLOCATION" -> "paymentAllocations"
        "DEPOSIT" -> "deposits"
        "DOCUMENT" -> "documents"
        "RECEIPT" -> "receipts"
        "NOTIFICATION" -> "notifications"
        "AUDIT_LOG" -> "auditLogs"
        "TENANCY_REMINDER" -> "tenancyReminders"
        else -> throw IllegalArgumentException("Unknown sync entity type: $entityType")
    }

    private fun JSONObject.optNonBlank(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private fun buildCreateMap(entityType: String, landlordId: String, j: JSONObject): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>("landlordId" to landlordId)
        when (entityType) {
            "LANDLORD" -> {
                raw["fullName"] = j.optString("fullName", "Landlord").trim().ifBlank { "Landlord" }.take(120)
                raw["email"] = j.optString("email", "").trim().takeIf { it.length >= 3 }?.take(180)
                    ?: "landlord@rentbillbook.app"
                raw["phone"] = j.optNonBlank("phone")?.take(30)
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")?.take(500)
                val lang = j.optString("preferredLanguage", "en")
                raw["preferredLanguage"] = if (lang in setOf("en", "hi", "mr")) lang else "en"
                raw["accountStatus"] = j.optString("accountStatus", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEVICE" -> {
                raw["deviceName"] = j.optString("deviceName", "Android Device").trim().ifBlank { "Android Device" }.take(120)
                raw["platform"] = j.optString("platform", "ANDROID").trim().ifBlank { "ANDROID" }.take(40)
                raw["registeredAt"] = FieldValue.serverTimestamp()
                raw["lastActiveAt"] = FieldValue.serverTimestamp()
                raw["lastSuccessfulSyncAt"] = FieldValue.serverTimestamp()
                raw["status"] = j.optString("status", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PROPERTY" -> {
                raw["propertyName"] = j.getString("propertyName").trim().take(120)
                raw["address"] = j.getString("address").trim().take(300)
                raw["propertyType"] = j.getString("propertyType").trim().take(60)
                raw["totalUnits"] = j.getInt("totalUnits").coerceIn(0, 10000)
                if (j.has("floorCount") && !j.isNull("floorCount")) raw["floorCount"] = j.getInt("floorCount").coerceIn(0, 200)
                raw["photoPath"] = j.optNonBlank("photoPath")?.take(500)
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "UNIT" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitName"] = j.getString("unitName")
                raw["unitType"] = j.getString("unitType")
                raw["floor"] = j.optNonBlank("floor")
                raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                raw["meterApplicable"] = j.getBoolean("meterApplicable")
                raw["meterNumber"] = j.optNonBlank("meterNumber")
                raw["occupancyStatus"] = j.optString("occupancyStatus", "VACANT")
                raw["notes"] = j.optNonBlank("notes")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANT" -> {
                raw["fullName"] = j.getString("fullName")
                raw["mobileNumber"] = j.getString("mobileNumber")
                raw["tenantType"] = j.optString("tenantType", "INDIVIDUAL")
                raw["memberCount"] = j.optInt("memberCount", 1)
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                raw["notes"] = j.optNonBlank("notes")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["moveInDate"] = j.getString("moveInDate")
                raw["moveOutDate"] = j.optNonBlank("moveOutDate")
                raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                raw["initialMeterReading"] = j.getLong("initialMeterReading")
                raw["initialReadingDocumentId"] = j.optNonBlank("initialReadingDocumentId")
                raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["depositReceivedDate"] = j.optNonBlank("depositReceivedDate")
                raw["depositStatus"] = j.optNonBlank("depositStatus")
                    ?: if (j.optLong("depositAmountPaise", 0L) > 0L) "PAID" else "UNPAID"
                raw["tenancyStatus"] = j.optString("tenancyStatus", "ACTIVE")
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "METER" -> {
                raw["unitId"] = j.getString("unitId")
                raw["meterNumber"] = j.getString("meterNumber")
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "RATE_HISTORY" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["rateType"] = j.getString("rateType")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["effectiveFrom"] = j.getString("effectiveFrom")
                raw["effectiveTo"] = j.optNonBlank("effectiveTo")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "METER_READING" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenancyId"] = j.getString("tenancyId")
                raw["previousReading"] = j.getLong("previousReading")
                raw["currentReading"] = j.getLong("currentReading")
                raw["unitsConsumed"] = j.getLong("unitsConsumed")
                raw["ratePaise"] = j.getLong("ratePaise")
                raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                raw["readingDate"] = j.getString("readingDate")
                raw["photoDocumentId"] = j.optNonBlank("photoDocumentId")
                raw["billId"] = j.optNonBlank("billId")
                raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")
                raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")
                raw["correctionStatus"] = j.optString("correctionStatus", "NORMAL")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "BILL" -> {
                raw["billNumber"] = j.getString("billNumber")
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["tenancyId"] = j.getString("tenancyId")
                raw["billingPeriodStart"] = j.getString("billingPeriodStart")
                raw["billingPeriodEnd"] = j.getString("billingPeriodEnd")
                raw["billDate"] = j.getString("billDate")
                raw["rentAmountPaise"] = j.getLong("rentAmountPaise")
                raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                raw["previousOutstandingPaise"] = j.getLong("previousOutstandingPaise")
                raw["totalCurrentChargesPaise"] = j.getLong("totalCurrentChargesPaise")
                raw["totalPayablePaise"] = j.getLong("totalPayablePaise")
                raw["totalPaidPaise"] = j.getLong("totalPaidPaise")
                raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                raw["status"] = j.getString("status")
                raw["calculationSnapshot"] = j.optNonBlank("calculationSnapshot")
                raw["correctionVersion"] = j.optInt("correctionVersion", 1)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "BILL_LINE_ITEM" -> {
                raw["billId"] = j.getString("billId")
                raw["itemType"] = j.getString("itemType")
                raw["description"] = j.getString("description")
                raw["quantity"] = j.getLong("quantity")
                raw["unitRatePaise"] = j.getLong("unitRatePaise")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["referenceId"] = j.optNonBlank("referenceId")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT" -> {
                raw["paymentNumber"] = j.getString("paymentNumber")
                raw["tenantId"] = j.getString("tenantId")
                raw["unitId"] = j.getString("unitId")
                raw["billId"] = j.getString("billId")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["paymentMethod"] = j.getString("paymentMethod")
                raw["paymentDate"] = j.getString("paymentDate")
                raw["recordedAt"] = j.getString("recordedAt")
                raw["transactionReference"] = j.optNonBlank("transactionReference")
                raw["notes"] = j.optNonBlank("notes")
                raw["proofDocumentId"] = j.optNonBlank("proofDocumentId")
                raw["syncStatus"] = j.optString("syncStatus", "SYNCED")
                raw["paymentStatus"] = j.optString("paymentStatus", "ACCEPTED")
                raw["receiptId"] = j.optNonBlank("receiptId")
                raw["idempotencyKey"] = j.getString("idempotencyKey")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT_ALLOCATION" -> {
                raw["paymentId"] = j.getString("paymentId")
                raw["originalBillId"] = j.getString("originalBillId")
                raw["allocatedAmountPaise"] = j.getLong("allocatedAmountPaise")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "DEPOSIT" -> {
                raw["tenancyId"] = j.getString("tenancyId")
                raw["tenantId"] = j.getString("tenantId")
                raw["unitId"] = j.getString("unitId")
                raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["receivedDate"] = j.getString("receivedDate")
                raw["refundAmountPaise"] = j.optLong("refundAmountPaise", 0L)
                raw["refundDate"] = j.optNonBlank("refundDate")
                raw["status"] = j.optString("status", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DOCUMENT" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")?.take(128)
                raw["unitId"] = j.optNonBlank("unitId")?.take(128)
                raw["tenantId"] = j.optNonBlank("tenantId")?.take(128)
                raw["tenancyId"] = j.optNonBlank("tenancyId")?.take(128)
                raw["billId"] = j.optNonBlank("billId")?.take(128)
                raw["paymentId"] = j.optNonBlank("paymentId")?.take(128)
                raw["documentType"] = j.getString("documentType")
                raw["fileName"] = j.getString("fileName").take(200)
                raw["storagePath"] = j.getString("storagePath").take(500)
                raw["mimeType"] = j.getString("mimeType").take(100)
                raw["fileSize"] = j.getLong("fileSize").coerceIn(0L, 10_485_760L)
                raw["uploadStatus"] = j.optString("uploadStatus", "LOCAL_ONLY")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "RECEIPT" -> {
                raw["receiptNumber"] = j.getString("receiptNumber").take(60)
                raw["paymentId"] = j.getString("paymentId")
                raw["tenantId"] = j.getString("tenantId")
                raw["billId"] = j.getString("billId")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["receiptDate"] = j.getString("receiptDate").take(30)
                raw["pdfStoragePath"] = j.optNonBlank("pdfStoragePath")?.take(500)
                raw["status"] = j.optString("status", "ISSUED")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "NOTIFICATION" -> {
                raw["title"] = j.getString("title").take(140)
                raw["message"] = j.getString("message").take(500)
                raw["notificationType"] = j.getString("notificationType")
                raw["relatedEntityId"] = j.optNonBlank("relatedEntityId")?.take(128)
                raw["read"] = j.optBoolean("read", false)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "AUDIT_LOG" -> {
                raw["entityType"] = j.getString("entityType").take(60)
                raw["entityId"] = j.getString("entityId").take(128)
                raw["actionType"] = j.getString("actionType").take(60)
                raw["previousValues"] = j.optNonBlank("previousValues")?.take(4000)
                raw["newValues"] = j.optNonBlank("newValues")?.take(4000)
                raw["performedBy"] = landlordId
                raw["deviceId"] = j.getString("deviceId").take(128)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY_REMINDER" -> {
                raw["tenancyId"] = j.getString("tenancyId")
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["cycleKey"] = j.getString("cycleKey").take(16)
                raw["billingPeriodStart"] = j.getString("billingPeriodStart").take(30)
                raw["billingPeriodEnd"] = j.getString("billingPeriodEnd").take(30)
                raw["dueDate"] = j.getString("dueDate").take(30)
                raw["stage"] = j.optString("stage", "READING_PENDING")
                raw["readingCompleted"] = j.optBoolean("readingCompleted", false)
                raw["billCompleted"] = j.optBoolean("billCompleted", false)
                raw["readingId"] = j.optNonBlank("readingId")
                raw["billId"] = j.optNonBlank("billId")
                raw["lastNotifiedSlotKey"] = j.optNonBlank("lastNotifiedSlotKey")?.take(64)
                raw["lastNotifiedDate"] = j.optNonBlank("lastNotifiedDate")?.take(30)
                raw["dailySentCount"] = j.optInt("dailySentCount", 0).coerceIn(0, 2)
                raw["lastNotifiedDeviceId"] = j.optNonBlank("lastNotifiedDeviceId")?.take(128)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
        }
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    private fun buildUpdateMap(entityType: String, j: JSONObject): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>()
        when (entityType) {
            "LANDLORD" -> {
                raw["fullName"] = j.optNonBlank("fullName")
                raw["phone"] = j.optNonBlank("phone")
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                raw["preferredLanguage"] = j.optNonBlank("preferredLanguage")
                raw["accountStatus"] = j.optNonBlank("accountStatus")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEVICE" -> {
                raw["deviceName"] = j.optNonBlank("deviceName")
                raw["status"] = j.optNonBlank("status")
                raw["lastActiveAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PROPERTY" -> {
                raw["propertyName"] = j.optNonBlank("propertyName")
                raw["address"] = j.optNonBlank("address")
                raw["propertyType"] = j.optNonBlank("propertyType")
                if (j.has("totalUnits")) raw["totalUnits"] = j.getInt("totalUnits")
                if (j.has("floorCount") && !j.isNull("floorCount")) raw["floorCount"] = j.getInt("floorCount")
                raw["photoPath"] = j.optNonBlank("photoPath")
                raw["notes"] = j.optNonBlank("notes")
                if (j.has("active")) raw["active"] = j.getBoolean("active")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "UNIT" -> {
                raw["unitName"] = j.optNonBlank("unitName")
                raw["unitType"] = j.optNonBlank("unitType")
                raw["floor"] = j.optNonBlank("floor")
                if (j.has("monthlyRentPaise")) raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                if (j.has("electricityRatePaise")) raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                if (j.has("meterApplicable")) raw["meterApplicable"] = j.getBoolean("meterApplicable")
                raw["meterNumber"] = j.optNonBlank("meterNumber")
                raw["occupancyStatus"] = j.optNonBlank("occupancyStatus")
                raw["notes"] = j.optNonBlank("notes")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANT" -> {
                raw["fullName"] = j.optNonBlank("fullName")
                raw["mobileNumber"] = j.optNonBlank("mobileNumber")
                raw["tenantType"] = j.optNonBlank("tenantType")
                if (j.has("memberCount")) raw["memberCount"] = j.getInt("memberCount")
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                raw["notes"] = j.optNonBlank("notes")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["moveInDate"] = j.optNonBlank("moveInDate")
                raw["moveOutDate"] = j.optNonBlank("moveOutDate")
                if (j.has("monthlyRentPaise")) raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                if (j.has("electricityRatePaise")) raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                if (j.has("initialMeterReading")) raw["initialMeterReading"] = j.getLong("initialMeterReading")
                if (j.has("depositAmountPaise")) raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                if (j.optBoolean("clearDepositReceivedDate", false)) {
                    raw["depositReceivedDate"] = FieldValue.delete()
                } else {
                    raw["depositReceivedDate"] = j.optNonBlank("depositReceivedDate")
                }
                raw["depositStatus"] = j.optNonBlank("depositStatus")
                raw["tenancyStatus"] = j.optNonBlank("tenancyStatus")
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "METER_READING" -> {
                if (j.optBoolean("clearBillId", false)) {
                    raw["billId"] = FieldValue.delete()
                } else {
                    raw["billId"] = j.optNonBlank("billId")
                }
                raw["photoDocumentId"] = j.optNonBlank("photoDocumentId")
                if (j.optBoolean("isEdit", false)) {
                    if (j.has("previousReading")) raw["previousReading"] = j.getLong("previousReading")
                    if (j.has("currentReading")) raw["currentReading"] = j.getLong("currentReading")
                    if (j.has("unitsConsumed")) raw["unitsConsumed"] = j.getLong("unitsConsumed")
                    if (j.has("ratePaise")) raw["ratePaise"] = j.getLong("ratePaise")
                    if (j.has("electricityAmountPaise")) raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                    raw["readingDate"] = j.optNonBlank("readingDate")
                    raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")
                    raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")
                    raw["correctionStatus"] = j.optNonBlank("correctionStatus")
                }
            }
            "BILL" -> {
                if (j.optBoolean("isCorrection", false)) {
                    raw["rentAmountPaise"] = j.getLong("rentAmountPaise")
                    raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                    raw["previousOutstandingPaise"] = j.getLong("previousOutstandingPaise")
                    raw["totalCurrentChargesPaise"] = j.getLong("totalCurrentChargesPaise")
                    raw["totalPayablePaise"] = j.getLong("totalPayablePaise")
                    raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                    raw["calculationSnapshot"] = j.optNonBlank("calculationSnapshot")
                    raw["correctionVersion"] = j.getInt("correctionVersion")
                } else {
                    raw["totalPaidPaise"] = j.getLong("totalPaidPaise")
                    raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                    raw["status"] = j.getString("status")
                }
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT" -> {
                raw["proofDocumentId"] = j.optNonBlank("proofDocumentId")
                raw["receiptId"] = j.optNonBlank("receiptId")
                raw["syncStatus"] = j.optNonBlank("syncStatus")
                raw["paymentStatus"] = j.optNonBlank("paymentStatus")
                raw["notes"] = j.optNonBlank("notes")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEPOSIT" -> {
                raw["unitId"] = j.optNonBlank("unitId")
                if (j.has("depositAmountPaise")) raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["receivedDate"] = j.optNonBlank("receivedDate")
                if (j.has("refundAmountPaise")) raw["refundAmountPaise"] = j.getLong("refundAmountPaise")
                raw["refundDate"] = j.optNonBlank("refundDate")
                raw["status"] = j.optNonBlank("status")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DOCUMENT" -> {
                raw["uploadStatus"] = j.optNonBlank("uploadStatus")
                raw["storagePath"] = j.optNonBlank("storagePath")?.take(500)
            }
            "RECEIPT" -> {
                raw["pdfStoragePath"] = j.optNonBlank("pdfStoragePath")?.take(500)
                raw["status"] = j.optNonBlank("status")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "NOTIFICATION" -> {
                if (j.has("read")) raw["read"] = j.getBoolean("read")
            }
            "TENANCY_REMINDER" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")?.take(30)
                raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")?.take(30)
                raw["dueDate"] = j.optNonBlank("dueDate")?.take(30)
                raw["stage"] = j.optNonBlank("stage")
                if (j.has("readingCompleted")) raw["readingCompleted"] = j.getBoolean("readingCompleted")
                if (j.has("billCompleted")) raw["billCompleted"] = j.getBoolean("billCompleted")
                raw["readingId"] = j.optNonBlank("readingId")
                raw["billId"] = j.optNonBlank("billId")
                raw["lastNotifiedSlotKey"] = j.optNonBlank("lastNotifiedSlotKey")?.take(64)
                raw["lastNotifiedDate"] = j.optNonBlank("lastNotifiedDate")?.take(30)
                if (j.has("dailySentCount")) raw["dailySentCount"] = j.getInt("dailySentCount").coerceIn(0, 2)
                raw["lastNotifiedDeviceId"] = j.optNonBlank("lastNotifiedDeviceId")?.take(128)
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
        }
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    private fun DocumentSnapshot.tsMillis(field: String): Long =
        getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: System.currentTimeMillis()

    /**
     * Pulls remote Firestore collections for [landlordId] and merges into local Room database
     * so multiple registered devices stay automatically synchronized.
     */
    private suspend fun pullRemoteChanges(landlordId: String) {
        val root = landlordDoc(landlordId)
        try {
            val lSnap = root.get().await()
            if (lSnap.exists()) {
                localDb.landlordDao().upsert(
                    LandlordEntity(
                        landlordId = landlordId,
                        fullName = lSnap.getString("fullName") ?: "Landlord",
                        email = lSnap.getString("email") ?: "",
                        phone = lSnap.getString("phone"),
                        profilePhotoPath = lSnap.getString("profilePhotoPath"),
                        preferredLanguage = lSnap.getString("preferredLanguage") ?: "en",
                        createdAt = lSnap.tsMillis("createdAt"),
                        updatedAt = lSnap.tsMillis("updatedAt"),
                        accountStatus = lSnap.getString("accountStatus") ?: "ACTIVE"
                    )
                )
            }

            root.collection("devices").get().await().documents.forEach { d ->
                localDb.landlordDao().upsertDevice(
                    UserDeviceEntity(
                        deviceId = d.id,
                        landlordId = landlordId,
                        deviceName = d.getString("deviceName") ?: "Android Device",
                        platform = d.getString("platform") ?: "ANDROID",
                        registeredAt = d.tsMillis("registeredAt"),
                        lastActiveAt = d.tsMillis("lastActiveAt"),
                        lastSuccessfulSyncAt = d.tsMillis("lastSuccessfulSyncAt"),
                        status = d.getString("status") ?: "ACTIVE"
                    )
                )
            }

            root.collection("properties").get().await().documents.forEach { d ->
                localDb.propertyUnitDao().upsertProperty(
                    PropertyEntity(
                        propertyId = d.id,
                        landlordId = landlordId,
                        propertyName = d.getString("propertyName") ?: "",
                        address = d.getString("address") ?: "",
                        propertyType = d.getString("propertyType") ?: "Residential Building",
                        totalUnits = (d.getLong("totalUnits") ?: 0L).toInt(),
                        floorCount = d.getLong("floorCount")?.toInt(),
                        photoPath = d.getString("photoPath"),
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt"),
                        isActive = d.getBoolean("active") ?: true
                    )
                )
            }

            root.collection("units").get().await().documents.forEach { d ->
                localDb.propertyUnitDao().upsertUnit(
                    UnitEntity(
                        unitId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitName = d.getString("unitName") ?: "",
                        unitType = d.getString("unitType") ?: "ROOM",
                        floor = d.getString("floor"),
                        monthlyRentPaise = d.getLong("monthlyRentPaise") ?: 0L,
                        electricityRatePaise = d.getLong("electricityRatePaise") ?: 0L,
                        meterApplicable = d.getBoolean("meterApplicable") ?: true,
                        meterNumber = d.getString("meterNumber"),
                        occupancyStatus = d.getString("occupancyStatus") ?: "VACANT",
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            root.collection("tenants").get().await().documents.forEach { d ->
                localDb.tenantTenancyDao().upsertTenant(
                    TenantEntity(
                        tenantId = d.id,
                        landlordId = landlordId,
                        fullName = d.getString("fullName") ?: "",
                        mobileNumber = d.getString("mobileNumber") ?: "",
                        tenantType = d.getString("tenantType") ?: "INDIVIDUAL",
                        memberCount = (d.getLong("memberCount") ?: 1L).toInt(),
                        profilePhotoPath = d.getString("profilePhotoPath"),
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            root.collection("tenancies").get().await().documents.forEach { d ->
                localDb.tenantTenancyDao().upsertTenancy(
                    TenancyEntity(
                        tenancyId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        moveInDate = d.getString("moveInDate") ?: "",
                        moveOutDate = d.getString("moveOutDate"),
                        monthlyRentPaise = d.getLong("monthlyRentPaise") ?: 0L,
                        electricityRatePaise = d.getLong("electricityRatePaise") ?: 0L,
                        initialMeterReading = d.getLong("initialMeterReading") ?: 0L,
                        initialReadingDocumentId = d.getString("initialReadingDocumentId"),
                        depositAmountPaise = d.getLong("depositAmountPaise") ?: 0L,
                        depositReceivedDate = d.getString("depositReceivedDate"),
                        depositStatus = d.getString("depositStatus")
                            ?: if ((d.getLong("depositAmountPaise") ?: 0L) > 0L) "PAID" else "UNPAID",
                        tenancyStatus = d.getString("tenancyStatus") ?: "ACTIVE",
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            root.collection("rateHistory").get().await().documents.forEach { d ->
                localDb.electricityDao().upsertRate(
                    RateHistoryEntity(
                        rateId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId"),
                        rateType = d.getString("rateType") ?: "PROPERTY_DEFAULT",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        effectiveFrom = d.getString("effectiveFrom") ?: "",
                        effectiveTo = d.getString("effectiveTo"),
                        createdAt = d.tsMillis("createdAt")
                    )
                )
            }

            root.collection("meterReadings").get().await().documents.forEach { d ->
                localDb.electricityDao().upsertReading(
                    MeterReadingEntity(
                        readingId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenancyId = d.getString("tenancyId") ?: "",
                        previousReading = d.getLong("previousReading") ?: 0L,
                        currentReading = d.getLong("currentReading") ?: 0L,
                        unitsConsumed = d.getLong("unitsConsumed") ?: 0L,
                        ratePaise = d.getLong("ratePaise") ?: 0L,
                        electricityAmountPaise = d.getLong("electricityAmountPaise") ?: 0L,
                        readingDate = d.getString("readingDate") ?: "",
                        photoDocumentId = d.getString("photoDocumentId"),
                        billId = d.getString("billId"),
                        createdAt = d.tsMillis("createdAt"),
                        correctionStatus = d.getString("correctionStatus") ?: "NORMAL",
                        billingPeriodStart = d.getString("billingPeriodStart"),
                        billingPeriodEnd = d.getString("billingPeriodEnd")
                    )
                )
            }

            root.collection("bills").get().await().documents.forEach { d ->
                localDb.billingPaymentDao().upsertBill(
                    BillEntity(
                        billId = d.id,
                        landlordId = landlordId,
                        billNumber = d.getString("billNumber") ?: "",
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        tenancyId = d.getString("tenancyId") ?: "",
                        billingPeriodStart = d.getString("billingPeriodStart") ?: "",
                        billingPeriodEnd = d.getString("billingPeriodEnd") ?: "",
                        billDate = d.getString("billDate") ?: "",
                        rentAmountPaise = d.getLong("rentAmountPaise") ?: 0L,
                        electricityAmountPaise = d.getLong("electricityAmountPaise") ?: 0L,
                        previousOutstandingPaise = d.getLong("previousOutstandingPaise") ?: 0L,
                        totalCurrentChargesPaise = d.getLong("totalCurrentChargesPaise") ?: 0L,
                        totalPayablePaise = d.getLong("totalPayablePaise") ?: 0L,
                        totalPaidPaise = d.getLong("totalPaidPaise") ?: 0L,
                        remainingAmountPaise = d.getLong("remainingAmountPaise") ?: 0L,
                        status = d.getString("status") ?: "NOT_PAID",
                        calculationSnapshot = d.getString("calculationSnapshot"),
                        correctionVersion = (d.getLong("correctionVersion") ?: 1L).toInt(),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            root.collection("payments").get().await().documents.forEach { d ->
                localDb.billingPaymentDao().upsertPayment(
                    PaymentEntity(
                        paymentId = d.id,
                        landlordId = landlordId,
                        paymentNumber = d.getString("paymentNumber") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        billId = d.getString("billId") ?: "",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        paymentMethod = d.getString("paymentMethod") ?: "CASH",
                        paymentDate = d.getString("paymentDate") ?: "",
                        recordedAt = d.getString("recordedAt") ?: "",
                        transactionReference = d.getString("transactionReference"),
                        notes = d.getString("notes"),
                        proofDocumentId = d.getString("proofDocumentId"),
                        syncStatus = d.getString("syncStatus") ?: "SYNCED",
                        paymentStatus = d.getString("paymentStatus") ?: "ACCEPTED",
                        receiptId = d.getString("receiptId"),
                        idempotencyKey = d.getString("idempotencyKey") ?: d.id,
                        createdAt = d.tsMillis("createdAt")
                    )
                )
            }

            root.collection("paymentAllocations").get().await().documents.forEach { d ->
                localDb.billingPaymentDao().upsertAllocations(
                    listOf(
                        PaymentAllocationEntity(
                            allocationId = d.id,
                            landlordId = landlordId,
                            paymentId = d.getString("paymentId") ?: "",
                            originalBillId = d.getString("originalBillId") ?: "",
                            allocatedAmountPaise = d.getLong("allocatedAmountPaise") ?: 0L,
                            createdAt = d.tsMillis("createdAt")
                        )
                    )
                )
            }

            root.collection("deposits").get().await().documents.forEach { d ->
                localDb.tenantTenancyDao().upsertDeposit(
                    DepositEntity(
                        depositId = d.id,
                        landlordId = landlordId,
                        tenancyId = d.getString("tenancyId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        depositAmountPaise = d.getLong("depositAmountPaise") ?: 0L,
                        receivedDate = d.getString("receivedDate") ?: "",
                        refundAmountPaise = d.getLong("refundAmountPaise") ?: 0L,
                        refundDate = d.getString("refundDate"),
                        status = d.getString("status") ?: "ACTIVE",
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            root.collection("receipts").get().await().documents.forEach { d ->
                localDb.billingPaymentDao().upsertReceipt(
                    ReceiptEntity(
                        receiptId = d.id,
                        landlordId = landlordId,
                        receiptNumber = d.getString("receiptNumber") ?: "",
                        paymentId = d.getString("paymentId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        billId = d.getString("billId") ?: "",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        receiptDate = d.getString("receiptDate") ?: "",
                        pdfStoragePath = d.getString("pdfStoragePath"),
                        status = d.getString("status") ?: "ISSUED"
                    )
                )
            }

            val existingDocsById = localDb.documentNotificationSyncDao().getDocuments(landlordId)
                .associateBy { it.documentId }
            root.collection("documents").get().await().documents.forEach { d ->
                val remotePath = d.getString("storagePath") ?: ""
                val remoteStatus = d.getString("uploadStatus") ?: "UPLOADED"
                val localExisting = existingDocsById[d.id]
                // Never clobber a locally verified cloud upload with a stale remote FAILED/PENDING status,
                // and preserve local storagePath when remote hasn't received a valid cloud path yet.
                val keepLocalUploaded = localExisting != null &&
                    localExisting.uploadStatus == "UPLOADED" &&
                    localExisting.storagePath.startsWith("landlords/$landlordId/") &&
                    (remoteStatus != "UPLOADED" || !remotePath.startsWith("landlords/$landlordId/"))
                val keepLocalPendingPath = localExisting != null &&
                    !remotePath.startsWith("landlords/$landlordId/") &&
                    localExisting.storagePath.isNotBlank()
                val resolvedPath = when {
                    keepLocalUploaded -> localExisting.storagePath
                    keepLocalPendingPath -> localExisting.storagePath
                    else -> remotePath
                }
                val resolvedStatus = when {
                    keepLocalUploaded -> "UPLOADED"
                    keepLocalPendingPath -> localExisting.uploadStatus
                    else -> remoteStatus
                }
                localDb.documentNotificationSyncDao().upsertDocument(
                    DocumentEntity(
                        documentId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId"),
                        unitId = d.getString("unitId"),
                        tenantId = d.getString("tenantId"),
                        tenancyId = d.getString("tenancyId"),
                        billId = d.getString("billId"),
                        paymentId = d.getString("paymentId"),
                        documentType = d.getString("documentType") ?: "OTHER",
                        fileName = d.getString("fileName") ?: "document",
                        storagePath = resolvedPath,
                        mimeType = d.getString("mimeType") ?: "application/octet-stream",
                        fileSize = d.getLong("fileSize") ?: 0L,
                        uploadedAt = d.tsMillis("createdAt"),
                        uploadStatus = resolvedStatus
                    )
                )
            }

            root.collection("notifications").get().await().documents.forEach { d ->
                localDb.documentNotificationSyncDao().upsertNotification(
                    NotificationEntity(
                        notificationId = d.id,
                        landlordId = landlordId,
                        title = d.getString("title") ?: "",
                        message = d.getString("message") ?: "",
                        notificationType = d.getString("notificationType") ?: "BACKUP_SYNC",
                        relatedEntityId = d.getString("relatedEntityId"),
                        isRead = d.getBoolean("read") ?: false,
                        createdAt = d.tsMillis("createdAt")
                    )
                )
            }

            root.collection("tenancyReminders").get().await().documents.forEach { d ->
                val remote = TenancyReminderEntity(
                    reminderId = d.id,
                    landlordId = landlordId,
                    tenancyId = d.getString("tenancyId") ?: "",
                    propertyId = d.getString("propertyId") ?: "",
                    unitId = d.getString("unitId") ?: "",
                    tenantId = d.getString("tenantId") ?: "",
                    cycleKey = d.getString("cycleKey") ?: "",
                    billingPeriodStart = d.getString("billingPeriodStart") ?: "",
                    billingPeriodEnd = d.getString("billingPeriodEnd") ?: "",
                    dueDate = d.getString("dueDate") ?: "",
                    stage = d.getString("stage") ?: "READING_PENDING",
                    readingCompleted = d.getBoolean("readingCompleted") ?: false,
                    billCompleted = d.getBoolean("billCompleted") ?: false,
                    readingId = d.getString("readingId"),
                    billId = d.getString("billId"),
                    lastNotifiedSlotKey = d.getString("lastNotifiedSlotKey"),
                    lastNotifiedDate = d.getString("lastNotifiedDate"),
                    dailySentCount = (d.getLong("dailySentCount") ?: 0L).toInt().coerceIn(0, 2),
                    lastNotifiedDeviceId = d.getString("lastNotifiedDeviceId"),
                    createdAt = d.tsMillis("createdAt"),
                    updatedAt = d.tsMillis("updatedAt")
                )
                val existing = localDb.reminderDao().getReminder(landlordId, remote.reminderId)
                val merged = if (existing == null) {
                    remote
                } else {
                    val readingDone = existing.readingCompleted || remote.readingCompleted
                    val billDone = existing.billCompleted || remote.billCompleted
                    val stage = when {
                        existing.stage == "CANCELLED" || remote.stage == "CANCELLED" -> "CANCELLED"
                        billDone -> "COMPLETED"
                        readingDone -> "BILL_PENDING"
                        else -> "READING_PENDING"
                    }
                    val useRemoteSlot = (remote.lastNotifiedSlotKey ?: "") >= (existing.lastNotifiedSlotKey ?: "")
                    val mergedDate = maxOf(existing.lastNotifiedDate ?: "", remote.lastNotifiedDate ?: "").ifBlank { null }
                    val mergedDailyCount = when {
                        existing.lastNotifiedDate == mergedDate && remote.lastNotifiedDate == mergedDate ->
                            maxOf(existing.dailySentCount, remote.dailySentCount)
                        remote.lastNotifiedDate == mergedDate -> remote.dailySentCount
                        existing.lastNotifiedDate == mergedDate -> existing.dailySentCount
                        else -> 0
                    }.coerceIn(0, 2)
                    remote.copy(
                        stage = stage,
                        readingCompleted = readingDone,
                        billCompleted = billDone,
                        readingId = remote.readingId ?: existing.readingId,
                        billId = remote.billId ?: existing.billId,
                        lastNotifiedSlotKey = if (useRemoteSlot) remote.lastNotifiedSlotKey else existing.lastNotifiedSlotKey,
                        lastNotifiedDate = mergedDate,
                        dailySentCount = mergedDailyCount,
                        lastNotifiedDeviceId = if (useRemoteSlot) remote.lastNotifiedDeviceId else existing.lastNotifiedDeviceId,
                        updatedAt = maxOf(existing.updatedAt, remote.updatedAt)
                    )
                }
                localDb.reminderDao().upsertReminder(merged)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "landlords/$landlordId")
        }
    }

    /**
     * Deletes ONLY the authenticated landlord's business subcollections & Storage files in Firebase,
     * preserving the landlord root document, devices subcollection, and authentication state.
     */
    suspend fun clearAllLandlordBusinessData(landlordId: String): Result<Unit> = syncMutex.withLock {
        clearAllLandlordBusinessDataInternal(landlordId)
    }

    private suspend fun clearAllLandlordBusinessDataInternal(landlordId: String): Result<Unit> {
        var root: com.google.firebase.firestore.DocumentReference? = null
        return try {
            requireLandlordUid(landlordId)
            root = landlordDoc(landlordId)
            val rootSnap = root.get().await()
            val rootExists = rootSnap.exists()
            if (rootExists) {
                root.update(
                    mapOf(
                        "accountStatus" to "CLEARING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val businessCollections = listOf(
                "billLineItems",
                "paymentAllocations",
                "receipts",
                "payments",
                "bills",
                "meterReadings",
                "rateHistory",
                "meters",
                "deposits",
                "tenancyReminders",
                "tenancies",
                "tenants",
                "units",
                "properties",
                "documents",
                "notifications",
                "auditLogs"
            )

            for (collectionName in businessCollections) {
                val snaps = root.collection(collectionName).get().await()
                if (snaps.isEmpty) continue
                for (chunk in snaps.documents.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                }
            }

            storageService?.deleteAllLandlordBusinessFiles(landlordId)
            if (rootExists) {
                root.update(
                    mapOf(
                        "accountStatus" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            runCatching {
                root?.update(
                    mapOf(
                        "accountStatus" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )?.await()
            }
            throw e
        } catch (e: Exception) {
            runCatching {
                root?.update(
                    mapOf(
                        "accountStatus" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )?.await()
            }
            handleFirestoreError(e, OperationType.DELETE, "landlords/$landlordId")
            Result.failure(e)
        }
    }
}
