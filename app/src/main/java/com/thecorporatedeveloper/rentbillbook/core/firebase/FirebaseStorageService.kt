package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storageMetadata
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.File

interface CloudStorageTransport {
    suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String)
    suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray
    suspend fun deletePath(cloudPath: String)
    suspend fun listPaths(prefixPath: String): List<String>
}

/**
 * Private, landlord-isolated Firebase Storage service matching storage.rules:
 * Path convention: landlords/{landlordId}/{category}/{fileName}
 * Never exposes public unauthenticated URLs and never reports upload success
 * until Firebase confirms the binary transfer.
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
        private val ALLOWED_CATEGORIES = setOf(
            "properties",
            "tenant-documents",
            "agreements",
            "meter-readings",
            "payment-proofs",
            "bills",
            "receipts",
            "backups"
        )
    }

    private fun currentAuthenticatedUid(): String? =
        authenticatedUidOverride?.invoke() ?: runCatching { authProvider().currentUser?.uid }.getOrNull()

    private fun activeTransport(): CloudStorageTransport = transportOverride ?: object : CloudStorageTransport {
        override suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String) {
            val ref = storageProvider().reference.child(cloudPath)
            val meta = storageMetadata {
                contentType = mimeType.ifBlank { "application/octet-stream" }
            }
            ref.putBytes(bytes, meta).await()
        }

        override suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray {
            val ref = storageProvider().reference.child(cloudPath)
            return ref.getBytes(maxDownloadBytes).await()
        }

        override suspend fun deletePath(cloudPath: String) {
            storageProvider().reference.child(cloudPath).delete().await()
        }

        override suspend fun listPaths(prefixPath: String): List<String> {
            val result = storageProvider().reference.child(prefixPath).listAll().await()
            return result.items.map { it.path.trimStart('/') }
        }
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
        val safeCategory = if (category in ALLOWED_CATEGORIES) category else "tenant-documents"
        val sanitizedName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(120)
            .ifBlank { "file_${System.currentTimeMillis()}" }
        return "landlords/$landlordId/$safeCategory/$sanitizedName"
    }

    fun expectedCloudPathForDocument(
        landlordId: String,
        documentId: String,
        documentType: String,
        fileName: String
    ): String {
        val category = categoryForDocumentType(documentType)
        return buildPrivateStoragePath(landlordId, category, "${documentId}_$fileName")
    }

    /**
     * Uploads a local document binary to private Firebase Storage.
     * Resolves real bytes from durable local storage (or content:// URI), never treats a content:// URI
     * itself as a backed-up file, and only returns success after Firebase confirms upload.
     */
    suspend fun uploadLocalDocument(
        landlordId: String,
        documentId: String,
        documentType: String,
        fileName: String,
        localUriOrPath: String,
        mimeType: String
    ): Result<String> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in required before uploading files."))
            if (uid != landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage upload."))
            }

            val dummyDoc = DocumentEntity(
                documentId = documentId,
                landlordId = landlordId,
                documentType = documentType,
                fileName = fileName,
                storagePath = localUriOrPath,
                mimeType = mimeType,
                fileSize = 0L,
                uploadedAt = 0L,
                uploadStatus = "LOCAL_ONLY"
            )
            val resolvedLocalFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, dummyDoc)
            val bytes = resolvedLocalFile?.takeIf { it.exists() && it.length() > 0L }?.readBytes()
                ?: AttachmentStorageManager.readBytesFromLocalUriOrPath(context, localUriOrPath)

            if (bytes == null) {
                // Only skip if already uploaded to Firebase AND no local file override exists
                if (localUriOrPath.startsWith("landlords/$landlordId/")) {
                    return Result.success(localUriOrPath)
                }
                return Result.failure(IllegalStateException("Local file is missing or unreadable on this device."))
            }

            if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("File size must be between 1 byte and 10 MB."))
            }

            // Ensure a durable local copy exists before upload and never delete it on failure
            AttachmentStorageManager.persistDocumentBytes(
                context = context,
                documentId = documentId,
                fileName = fileName,
                bytes = bytes,
                mimeType = mimeType
            )

            val cloudPath = expectedCloudPathForDocument(landlordId, documentId, documentType, fileName)
            val resolvedMime = AttachmentStorageManager.inferMimeType(fileName, mimeType)
            activeTransport().putBytes(cloudPath, bytes, resolvedMime)
            AttachmentStorageManager.findReadableLocalFileForDocument(
                context,
                dummyDoc.copy(storagePath = cloudPath)
            )?.let { cachedFile ->
                AttachmentStorageManager.indexDocumentLocalFile(context, documentId, cachedFile, cloudPath)
            }
            Result.success(cloudPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Storage upload deferred/failed for $documentId: ${e.message}")
            Result.failure(e)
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
            if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("File size must be between 1 byte and 10 MB."))
            }
            val cloudPath = buildPrivateStoragePath(landlordId, category, objectName)
            val resolvedMime = AttachmentStorageManager.inferMimeType(objectName, mimeType)
            activeTransport().putBytes(cloudPath, bytes, resolvedMime)
            Result.success(cloudPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Binary upload failed for $objectName: ${e.message}")
            Result.failure(e)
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
            Log.w(TAG, "Cloud download unavailable for $cloudStoragePath: ${e.message}")
            Result.failure(e)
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
     * Deletes all business files stored under landlords/{landlordId}/{category}/... in Firebase Storage.
     */
    suspend fun deleteAllLandlordBusinessFiles(landlordId: String): Result<Unit> {
        return try {
            val uid = currentAuthenticatedUid()
                ?: return Result.failure(IllegalStateException("Sign in required before clearing cloud storage."))
            if (uid != landlordId) {
                return Result.failure(SecurityException("Landlord mismatch for Storage cleanup."))
            }
            val transport = activeTransport()
            for (category in ALLOWED_CATEGORIES) {
                val catPrefix = "landlords/$landlordId/$category"
                val items = try {
                    transport.listPaths(catPrefix)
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
