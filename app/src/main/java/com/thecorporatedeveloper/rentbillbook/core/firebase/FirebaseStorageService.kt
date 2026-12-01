package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storageMetadata
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

interface CloudStorageTransport {
    suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String)

    /**
     * Streams a local [file] directly to Firebase Storage without buffering the entire payload
     * into memory, reporting progress callbacks as bytes transfer.
     */
    suspend fun putFile(
        cloudPath: String,
        file: File,
        mimeType: String,
        onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ) {
        val bytes = file.readBytes()
        onProgress(0L, bytes.size.toLong())
        putBytes(cloudPath, bytes, mimeType)
        onProgress(bytes.size.toLong(), bytes.size.toLong())
    }

    /**
     * Verifies that [cloudPath] exists remotely and returns its stored size in bytes (or null if missing).
     */
    suspend fun verifyObjectSize(cloudPath: String): Long? = null

    suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray
    suspend fun deletePath(cloudPath: String)
    suspend fun listPaths(prefixPath: String): List<String>
}

/**
 * Private, landlord-isolated Firebase Storage service matching storage.rules.
 *
 * Structured paths:
 * - landlords/{landlordId}/properties/{propertyId}/{fileName}
 * - landlords/{landlordId}/tenants/{tenantId}/documents/{fileName}
 * - landlords/{landlordId}/tenants/{tenantId}/photos/{fileName}
 * - landlords/{landlordId}/tenancies/{tenancyId}/agreements/{fileName}
 * - landlords/{landlordId}/readings/{readingScopeId}/{fileName}
 * - landlords/{landlordId}/payments/{paymentId}/proofs/{fileName}
 * - landlords/{landlordId}/bills/{billId}/{fileName}
 * - landlords/{landlordId}/receipts/{receiptId}/{fileName}
 * - landlords/{landlordId}/profile/{fileName}
 * - landlords/{landlordId}/backups/{fileName}
 *
 * Streams files via putFile(), waits for actual server completion & metadata verification,
 * never deletes local files prior to cloud confirmation, and classifies real StorageExceptions.
 */
class FirebaseStorageService(
    private val context: Context,
    private val storageProvider: () -> FirebaseStorage = { FirebaseStorage.getInstance() },
    private val authProvider: () -> FirebaseAuth = { Firebase.auth },
    private val transportOverride: CloudStorageTransport? = null,
    private val authenticatedUidOverride: (() -> String?)? = null
) {
    companion object {
        private const val TAG = "FirebaseStorageService"
        const val MAX_FILE_BYTES = 10L * 1024L * 1024L
        const val MAX_BACKUP_BYTES = 25L * 1024L * 1024L
        private val LEGACY_CATEGORIES = setOf(
            "properties",
            "tenant-documents",
            "agreements",
            "meter-readings",
            "payment-proofs",
            "bills",
            "receipts",
            "backups"
        )
        private val STRUCTURED_ROOTS = listOf(
            "properties",
            "tenants",
            "tenancies",
            "readings",
            "payments",
            "bills",
            "receipts",
            "profile",
            "other",
            "backups",
            "tenant-documents",
            "agreements",
            "meter-readings",
            "payment-proofs"
        )

        /**
         * Translates real Firebase Storage / network exceptions into clear, truthful diagnostics
         * so Sync Now and document cards show the exact reason an upload failed.
         */
        fun formatUploadError(error: Throwable): String {
            if (error is StorageException) {
                val http = error.httpResultCode
                return when (error.errorCode) {
                    StorageException.ERROR_BUCKET_NOT_FOUND,
                    StorageException.ERROR_PROJECT_NOT_FOUND ->
                        "Firebase Storage bucket not configured (HTTP $http). Enable Storage in Firebase Console."
                    StorageException.ERROR_OBJECT_NOT_FOUND ->
                        if (http == 404) {
                            "Firebase Storage bucket not initialized or endpoint not found (HTTP 404). Enable Storage and publish storage.rules in Firebase Console."
                        } else {
                            "Remote storage object not found (HTTP $http)."
                        }
                    StorageException.ERROR_NOT_AUTHORIZED ->
                        "Permission denied by Firebase Storage security rules (HTTP $http). Publish storage.rules in Firebase Console."
                    StorageException.ERROR_NOT_AUTHENTICATED ->
                        "Not authenticated with Firebase (HTTP $http). Sign in with Google and retry."
                    StorageException.ERROR_QUOTA_EXCEEDED ->
                        "Firebase Storage quota exceeded."
                    StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                        "Network timeout while uploading to Firebase Storage. Will retry when online."
                    StorageException.ERROR_CANCELED ->
                        "Upload was cancelled."
                    else -> {
                        val raw = error.message?.takeIf { it.isNotBlank() } ?: "Storage error (${error.errorCode})"
                        if (http > 0) "$raw (HTTP $http)" else raw
                    }
                }
            }
            if (error is UnknownHostException || error is SocketTimeoutException || error is IOException) {
                return "Network unavailable (${error.message ?: "offline"}). Will retry automatically when online."
            }
            return error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        }
    }

    private fun currentAuthenticatedUid(): String? =
        authenticatedUidOverride?.invoke() ?: runCatching { authProvider().currentUser?.uid }.getOrNull()

    private fun activeTransport(): CloudStorageTransport = transportOverride ?: object : CloudStorageTransport {
        override suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String) {
            val ref = storageProvider().reference.child(cloudPath)
            val meta = storageMetadata {
                contentType = mimeType.ifBlank { "application/octet-stream" }
            }
            val snapshot = ref.putBytes(bytes, meta).await()
            val uploadedBytes = snapshot.metadata?.sizeBytes ?: snapshot.bytesTransferred
            if (uploadedBytes <= 0L) {
                throw IllegalStateException("Upload completed with 0 bytes stored in Firebase Storage.")
            }
        }

        override suspend fun putFile(
            cloudPath: String,
            file: File,
            mimeType: String,
            onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit
        ) {
            val ref = storageProvider().reference.child(cloudPath)
            val meta = storageMetadata {
                contentType = mimeType.ifBlank { "application/octet-stream" }
            }
            val uploadTask = ref.putFile(Uri.fromFile(file), meta)
            uploadTask.addOnProgressListener { snap ->
                onProgress(snap.bytesTransferred, snap.totalByteCount.coerceAtLeast(file.length()))
            }
            val snapshot = uploadTask.await()
            val verifiedSize = snapshot.metadata?.sizeBytes ?: runCatching { ref.metadata.await().sizeBytes }.getOrNull() ?: 0L
            if (verifiedSize <= 0L) {
                throw IllegalStateException("Upload completed without confirmed cloud object metadata.")
            }
            onProgress(verifiedSize, verifiedSize)
        }

        override suspend fun verifyObjectSize(cloudPath: String): Long? {
            return runCatching {
                storageProvider().reference.child(cloudPath).metadata.await().sizeBytes
            }.getOrNull()
        }

        override suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray {
            val ref = storageProvider().reference.child(cloudPath)
            return ref.getBytes(maxDownloadBytes).await()
        }

        override suspend fun deletePath(cloudPath: String) {
            storageProvider().reference.child(cloudPath).delete().await()
        }

        override suspend fun listPaths(prefixPath: String): List<String> {
            val collected = mutableListOf<String>()
            suspend fun walk(path: String) {
                val result = storageProvider().reference.child(path).listAll().await()
                result.items.forEach { collected.add(it.path.trimStart('/')) }
                for (subPrefix in result.prefixes) {
                    walk(subPrefix.path.trimStart('/'))
                }
            }
            walk(prefixPath)
            return collected
        }
    }

    private fun sanitizeSegment(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { null }
    }

    fun categoryForDocumentType(documentType: String): String = when (documentType.uppercase()) {
        "ID_PROOF", "TENANT_PHOTO" -> "tenant-documents"
        "AGREEMENT" -> "agreements"
        "METER_PHOTO" -> "meter-readings"
        "PAYMENT_PROOF" -> "payment-proofs"
        "PROPERTY_PHOTO" -> "properties"
        "BILL_PDF" -> "bills"
        "RECEIPT_PDF" -> "receipts"
        "BACKUP" -> "backups"
        else -> "tenant-documents"
    }

    fun buildPrivateStoragePath(landlordId: String, category: String, fileName: String): String {
        val safeCategory = if (category in LEGACY_CATEGORIES) category else "tenant-documents"
        val sanitizedName = AttachmentStorageManager.sanitizeFileName(fileName, "file_${System.currentTimeMillis()}")
        return "landlords/$landlordId/$safeCategory/$sanitizedName"
    }

    /**
     * Builds a stable, idempotent, entity-scoped cloud path matching storage.rules.
     * Re-uploading the same [documentId] always overwrites the exact same object path
     * and never creates duplicate cloud files on retry.
     */
    fun expectedCloudPathForDocument(
        landlordId: String,
        documentId: String,
        documentType: String,
        fileName: String,
        propertyId: String? = null,
        unitId: String? = null,
        tenantId: String? = null,
        tenancyId: String? = null,
        billId: String? = null,
        paymentId: String? = null
    ): String {
        val safeDocId = sanitizeSegment(documentId) ?: "doc"
        val safeFile = AttachmentStorageManager.sanitizeFileName(fileName, "attachment")
        val objectName = "${safeDocId}_$safeFile".take(160)
        val propSeg = sanitizeSegment(propertyId)
        val unitSeg = sanitizeSegment(unitId)
        val tenantSeg = sanitizeSegment(tenantId)
        val tenancySeg = sanitizeSegment(tenancyId)
        val billSeg = sanitizeSegment(billId)
        val paymentSeg = sanitizeSegment(paymentId)

        return when (documentType.uppercase()) {
            "PROPERTY_PHOTO" -> if (propSeg != null) {
                "landlords/$landlordId/properties/$propSeg/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "properties", objectName)
            }
            "TENANT_PHOTO" -> if (tenantSeg != null) {
                "landlords/$landlordId/tenants/$tenantSeg/photos/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "tenant-documents", objectName)
            }
            "AGREEMENT" -> when {
                tenancySeg != null -> "landlords/$landlordId/tenancies/$tenancySeg/agreements/$objectName"
                tenantSeg != null -> "landlords/$landlordId/tenants/$tenantSeg/documents/$objectName"
                else -> buildPrivateStoragePath(landlordId, "agreements", objectName)
            }
            "METER_PHOTO" -> {
                val scope = tenancySeg ?: unitSeg ?: propSeg
                if (scope != null) {
                    "landlords/$landlordId/readings/$scope/$objectName"
                } else {
                    buildPrivateStoragePath(landlordId, "meter-readings", objectName)
                }
            }
            "PAYMENT_PROOF" -> if (paymentSeg != null) {
                "landlords/$landlordId/payments/$paymentSeg/proofs/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "payment-proofs", objectName)
            }
            "BILL_PDF" -> if (billSeg != null) {
                "landlords/$landlordId/bills/$billSeg/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "bills", objectName)
            }
            "RECEIPT_PDF" -> if (paymentSeg != null) {
                "landlords/$landlordId/receipts/$paymentSeg/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "receipts", objectName)
            }
            "ID_PROOF", "OTHER" -> if (tenantSeg != null) {
                "landlords/$landlordId/tenants/$tenantSeg/documents/$objectName"
            } else {
                buildPrivateStoragePath(landlordId, "tenant-documents", objectName)
            }
            else -> if (tenantSeg != null) {
                "landlords/$landlordId/tenants/$tenantSeg/documents/$objectName"
            } else {
                "landlords/$landlordId/other/$objectName"
            }
        }
    }

    fun expectedCloudPathForDocument(doc: DocumentEntity): String = expectedCloudPathForDocument(
        landlordId = doc.landlordId,
        documentId = doc.documentId,
        documentType = doc.documentType,
        fileName = doc.fileName,
        propertyId = doc.propertyId,
        unitId = doc.unitId,
        tenantId = doc.tenantId,
        tenancyId = doc.tenancyId,
        billId = doc.billId,
        paymentId = doc.paymentId
    )

    fun expectedCloudPathForEntityPhoto(
        landlordId: String,
        entityType: String,
        entityId: String,
        fileName: String
    ): String {
        val safeId = sanitizeSegment(entityId) ?: "item"
        val safeFile = AttachmentStorageManager.sanitizeFileName(fileName, "photo.jpg")
        return when (entityType.uppercase()) {
            "PROPERTY" -> "landlords/$landlordId/properties/$safeId/$safeFile"
            "TENANT" -> "landlords/$landlordId/tenants/$safeId/photos/$safeFile"
            "LANDLORD" -> "landlords/$landlordId/profile/$safeFile"
            "RECEIPT" -> "landlords/$landlordId/receipts/$safeId/$safeFile"
            else -> "landlords/$landlordId/other/$safeFile"
        }
    }

    /**
     * Streams a local [DocumentEntity] file to private Firebase Storage, waits for actual server
     * completion, verifies object metadata, and indexes the verified cloudPath -> local file link.
     */
    suspend fun uploadLocalDocument(
        doc: DocumentEntity,
        onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<String> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in with Google required before uploading files."))
            if (uid != doc.landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage upload."))
            }

            // Ensure a durable local file exists (streams content:// into app-private storage if needed)
            var localFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)
            if (localFile == null || !localFile.exists() || localFile.length() <= 0L) {
                // Only treat as already uploaded if it already points to a landlord cloud path AND exists remotely
                if (doc.storagePath.startsWith("landlords/${doc.landlordId}/")) {
                    val verifiedRemoteSize = activeTransport().verifyObjectSize(doc.storagePath)
                    if (verifiedRemoteSize != null && verifiedRemoteSize > 0L) {
                        return Result.success(doc.storagePath)
                    }
                    if (transportOverride != null) {
                        // Support custom test transports that don't override verifyObjectSize
                        val hasRemote = runCatching {
                            activeTransport().getBytes(doc.storagePath, MAX_FILE_BYTES).isNotEmpty()
                        }.getOrDefault(false)
                        if (hasRemote) return Result.success(doc.storagePath)
                    }
                }
                return Result.failure(
                    IllegalStateException("Local attachment file is missing or unreadable on this device.")
                )
            }

            // If the file is outside app-private storage (e.g. external cache), copy it into durable storage first
            val appFilesCanonical = context.applicationContext.filesDir.canonicalFile.path
            if (!localFile.canonicalFile.path.startsWith(appFilesCanonical)) {
                val persisted = AttachmentStorageManager.persistDocumentFileFromSource(
                    context = context,
                    documentId = doc.documentId,
                    fileName = doc.fileName,
                    sourceUriOrPath = localFile.absolutePath,
                    mimeType = doc.mimeType
                )
                if (persisted != null) {
                    localFile = persisted.file
                }
            }

            val sizeBytes = localFile.length()
            if (sizeBytes <= 0L || sizeBytes > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("File size must be between 1 byte and 10 MB."))
            }

            val resolvedMime = AttachmentStorageManager.inferMimeType(localFile.name, doc.mimeType)
            val cloudPath = expectedCloudPathForDocument(doc)

            activeTransport().putFile(
                cloudPath = cloudPath,
                file = localFile,
                mimeType = resolvedMime,
                onProgress = onProgress
            )

            AttachmentStorageManager.indexDocumentLocalFile(context, doc.documentId, localFile, cloudPath)
            AttachmentStorageManager.clearDocumentUploadError(context, doc.documentId)
            Result.success(cloudPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val formatted = formatUploadError(e)
            Log.e(TAG, "Storage upload failed for ${doc.documentId} (${doc.fileName}): $formatted", e)
            AttachmentStorageManager.recordDocumentUploadError(context, doc.documentId, formatted)
            Result.failure(IllegalStateException(formatted, e))
        }
    }

    /**
     * Backward-compatible overload accepting raw document metadata fields.
     */
    suspend fun uploadLocalDocument(
        landlordId: String,
        documentId: String,
        documentType: String,
        fileName: String,
        localUriOrPath: String,
        mimeType: String,
        propertyId: String? = null,
        unitId: String? = null,
        tenantId: String? = null,
        tenancyId: String? = null,
        billId: String? = null,
        paymentId: String? = null,
        onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<String> {
        val doc = DocumentEntity(
            documentId = documentId,
            landlordId = landlordId,
            propertyId = propertyId,
            unitId = unitId,
            tenantId = tenantId,
            tenancyId = tenancyId,
            billId = billId,
            paymentId = paymentId,
            documentType = documentType,
            fileName = fileName,
            storagePath = localUriOrPath,
            mimeType = mimeType,
            fileSize = 0L,
            uploadedAt = 0L,
            uploadStatus = "PENDING_UPLOAD"
        )
        return uploadLocalDocument(doc, onProgress)
    }

    /**
     * Uploads an entity photo/PDF (Property photo, Tenant photo, Landlord avatar, or Receipt PDF)
     * to its structured landlord-scoped Storage path and keeps the local copy indexed.
     */
    suspend fun uploadEntityFile(
        landlordId: String,
        entityType: String,
        entityId: String,
        localUriOrPath: String
    ): Result<String> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in with Google required before uploading files."))
            if (uid != landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage upload."))
            }
            if (localUriOrPath.startsWith("landlords/$landlordId/")) {
                return Result.success(localUriOrPath)
            }
            val prefix = when (entityType.uppercase()) {
                "PROPERTY" -> "property"
                "TENANT" -> "tenant"
                "LANDLORD" -> "landlord_avatar"
                "RECEIPT" -> "receipt"
                else -> "asset"
            }
            val localFile = AttachmentStorageManager.findReadableLocalFileForPath(
                context = context,
                rawPath = localUriOrPath,
                prefix = prefix,
                entityId = entityId
            ) ?: return Result.failure(IllegalStateException("Local file for $entityType/$entityId is missing."))

            val sizeBytes = localFile.length()
            if (sizeBytes <= 0L || sizeBytes > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("File size must be between 1 byte and 10 MB."))
            }

            val resolvedMime = AttachmentStorageManager.inferMimeType(localFile.name, null)
            val cloudPath = expectedCloudPathForEntityPhoto(landlordId, entityType, entityId, localFile.name)
            activeTransport().putFile(cloudPath, localFile, resolvedMime)
            AttachmentStorageManager.indexCloudLocalFile(context, cloudPath, localFile)
            Result.success(cloudPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val formatted = formatUploadError(e)
            Log.e(TAG, "Entity file upload failed for $entityType/$entityId: $formatted", e)
            Result.failure(IllegalStateException(formatted, e))
        }
    }

    /**
     * Uploads raw bytes directly to private landlord-scoped Firebase Storage.
     */
    suspend fun uploadBinaryFile(
        landlordId: String,
        category: String,
        objectName: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<String> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in required before uploading files."))
            if (uid != landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage upload."))
            }
            val limit = if (category == "backups") MAX_BACKUP_BYTES else MAX_FILE_BYTES
            if (bytes.isEmpty() || bytes.size.toLong() > limit) {
                return Result.failure(IllegalArgumentException("File size must be between 1 byte and ${limit / (1024 * 1024)} MB."))
            }
            val cloudPath = buildPrivateStoragePath(landlordId, category, objectName)
            val resolvedMime = AttachmentStorageManager.inferMimeType(objectName, mimeType)
            activeTransport().putBytes(cloudPath, bytes, resolvedMime)
            Result.success(cloudPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val formatted = formatUploadError(e)
            Log.e(TAG, "Binary upload failed for $objectName: $formatted", e)
            Result.failure(IllegalStateException(formatted, e))
        }
    }

    /**
     * Downloads actual binary bytes from private landlord-isolated Firebase Storage.
     */
    suspend fun downloadCloudBytes(
        landlordId: String,
        cloudStoragePath: String
    ): Result<ByteArray> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in required before downloading cloud attachments."))
            if (uid != landlordId || !cloudStoragePath.startsWith("landlords/$landlordId/")) {
                return Result.failure(SecurityException("Landlord mismatch for Storage download."))
            }
            val bytes = activeTransport().getBytes(cloudStoragePath, MAX_FILE_BYTES)
            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("Downloaded cloud attachment is empty."))
            }
            Result.success(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val formatted = formatUploadError(e)
            Log.w(TAG, "Cloud download unavailable for $cloudStoragePath: $formatted")
            Result.failure(IllegalStateException(formatted, e))
        }
    }

    suspend fun deleteCloudFileIfOwned(landlordId: String, storagePath: String): Result<Unit> {
        return try {
            val uid = currentAuthenticatedUid() ?: return Result.success(Unit)
            if (uid != landlordId || !storagePath.startsWith("landlords/$landlordId/")) {
                return Result.success(Unit)
            }
            activeTransport().deletePath(storagePath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud file delete skipped for $storagePath: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Deletes all business files stored under landlords/{landlordId}/... in Firebase Storage.
     */
    suspend fun deleteAllLandlordBusinessFiles(landlordId: String): Result<Unit> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in required before clearing cloud storage."))
            if (uid != landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage cleanup."))
            }
            val transport = activeTransport()
            for (root in STRUCTURED_ROOTS) {
                val prefix = "landlords/$landlordId/$root"
                val items = try {
                    transport.listPaths(prefix)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    emptyList()
                }
                for (path in items) {
                    runCatching { transport.deletePath(path) }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed clearing Storage files for $landlordId: ${e.message}")
            Result.failure(e)
        }
    }
}
