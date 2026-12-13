package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Manages durable app-private local copies of all documents, photos, and restored attachments,
 * streaming large files safely without loading entire payloads into memory.
 */
object AttachmentStorageManager {

    private const val PREFS_NAME = "rbb_attachment_local_index"
    private const val KEY_DOC_PREFIX = "doc_local_"
    private const val KEY_CLOUD_PREFIX = "cloud_local_"
    const val MAX_FILE_BYTES = 10L * 1024L * 1024L
    private const val STREAM_BUFFER_SIZE = 16 * 1024

    data class PersistedLocalAttachment(
        val file: File,
        val fileSizeBytes: Long,
        val sha256Checksum: String,
        val mimeType: String
    )

    fun attachmentsDir(context: Context): File =
        File(context.applicationContext.filesDir, "attachments").apply { mkdirs() }

    fun photosDir(context: Context): File =
        File(context.applicationContext.filesDir, "photos").apply { mkdirs() }

    fun backupsDir(context: Context): File =
        File(context.applicationContext.filesDir, "backups").apply { mkdirs() }

    fun restoreStagingDir(context: Context): File =
        File(context.applicationContext.cacheDir, "restore_staging").apply { mkdirs() }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun indexDocumentLocalFile(context: Context, documentId: String, localFile: File, cloudPath: String? = null) {
        val editor = prefs(context).edit()
            .putString(KEY_DOC_PREFIX + documentId, localFile.absolutePath)
        if (!cloudPath.isNullOrBlank()) {
            editor.putString(KEY_CLOUD_PREFIX + cloudPath, localFile.absolutePath)
        }
        editor.apply()
    }

    fun indexCloudLocalFile(context: Context, cloudPath: String, localFile: File) {
        if (cloudPath.isBlank()) return
        prefs(context).edit().putString(KEY_CLOUD_PREFIX + cloudPath, localFile.absolutePath).apply()
    }

    fun removeDocumentIndex(context: Context, documentId: String, cloudPath: String? = null) {
        val editor = prefs(context).edit()
            .remove(KEY_DOC_PREFIX + documentId)
        if (!cloudPath.isNullOrBlank()) {
            editor.remove(KEY_CLOUD_PREFIX + cloudPath)
        }
        editor.apply()
    }

    fun hasReadableLocalFile(context: Context, doc: DocumentEntity): Boolean =
        findReadableLocalFileForDocument(context, doc) != null

    fun sanitizeFileName(raw: String, fallback: String = "attachment"): String {
        val cleaned = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(120)
        return cleaned.ifBlank { fallback }
    }

    fun sanitizeExtension(fileName: String, mimeType: String): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase()
            .replace(Regex("[^a-z0-9]"), "")
        if (fromName.isNotBlank() && fromName.length <= 6) return fromName
        return when (mimeType.lowercase().substringBefore(';').trim()) {
            "application/pdf" -> "pdf"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            "image/bmp" -> "bmp"
            "image/jpeg", "image/jpg" -> "jpg"
            "application/msword" -> "doc"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "text/plain" -> "txt"
            "text/csv" -> "csv"
            "application/zip", "application/x-zip-compressed" -> "zip"
            "application/json" -> "json"
            else -> runCatching {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.lowercase())
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "bin"
        }
    }

    fun inferMimeType(fileName: String, rawMime: String?): String {
        val clean = rawMime?.trim()?.substringBefore(';')?.trim().orEmpty()
        if (clean.isNotBlank() && clean != "application/octet-stream" && clean != "*/*") return clean
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "bmp" -> "image/bmp"
            "jpg", "jpeg" -> "image/jpeg"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "zip" -> "application/zip"
            "json" -> "application/json"
            else -> {
                val mapped = if (ext.isNotBlank()) {
                    runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }.getOrNull()
                } else null
                mapped?.takeIf { it.isNotBlank() } ?: clean.ifBlank { "application/octet-stream" }
            }
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Opens a readable [InputStream] from any local path, file:// URI, or content:// URI
     * without buffering the whole file into memory.
     */
    private fun openLocalInputStream(context: Context, rawPath: String): InputStream? {
        if (rawPath.isBlank() || rawPath.startsWith("landlords/")) return null
        val direct = resolveDirectLocalFile(context, rawPath)
        if (direct != null && direct.exists() && direct.length() > 0L) {
            return runCatching { direct.inputStream() }.getOrNull()
        }
        val uri = runCatching { Uri.parse(rawPath) }.getOrNull() ?: return null
        return runCatching {
            when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.openInputStream(uri)
                "file" -> uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
                else -> File(rawPath).takeIf(File::exists)?.inputStream()
            }
        }.getOrNull()
    }

    /**
     * Streams bytes from [input] into [destFile] atomically (via temp file), computing SHA-256
     * incrementally and aborting cleanly if the stream is empty or exceeds [maxBytes].
     */
    private fun streamCopyWithLimit(
        input: InputStream,
        destFile: File,
        maxBytes: Long = MAX_FILE_BYTES
    ): Pair<Long, String>? {
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        return try {
            FileOutputStream(tmp).use { out ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        tmp.delete()
                        return null
                    }
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                }
                out.flush()
            }
            if (total <= 0L) {
                tmp.delete()
                return null
            }
            if (destFile.exists()) destFile.delete()
            if (!tmp.renameTo(destFile)) {
                tmp.copyTo(destFile, overwrite = true)
                tmp.delete()
            }
            val checksum = digest.digest().joinToString("") { "%02x".format(it) }
            total to checksum
        } catch (_: Exception) {
            tmp.delete()
            null
        }
    }

    /**
     * Streams any readable local source (file path, file:// URI, or content:// URI)
     * into durable app-private attachments storage so it is never lost when picker grants expire
     * or before cloud upload completes, without loading large files into RAM.
     */
    fun persistDocumentFileFromSource(
        context: Context,
        documentId: String,
        fileName: String,
        sourceUriOrPath: String,
        mimeType: String
    ): PersistedLocalAttachment? {
        val resolvedFromResolver = runCatching {
            val uri = Uri.parse(sourceUriOrPath)
            if (uri.scheme == "content") context.contentResolver.getType(uri) else null
        }.getOrNull()
        val effectiveMime = inferMimeType(fileName, resolvedFromResolver ?: mimeType)
        val safeName = sanitizeFileName(fileName, fallback = documentId)
        val ext = sanitizeExtension(safeName, effectiveMime)
        val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"
        val destFile = File(attachmentsDir(context), "${documentId}_$finalName")

        // If source already IS the destination file inside durable storage, verify & reuse without rewriting
        val existingDirect = resolveDirectLocalFile(context, sourceUriOrPath)
        if (existingDirect != null &&
            existingDirect.exists() &&
            existingDirect.length() in 1L..MAX_FILE_BYTES &&
            existingDirect.canonicalFile == destFile.canonicalFile
        ) {
            indexDocumentLocalFile(context, documentId, destFile)
            return PersistedLocalAttachment(
                file = destFile,
                fileSizeBytes = destFile.length(),
                sha256Checksum = sha256Hex(destFile),
                mimeType = inferMimeType(finalName, effectiveMime)
            )
        }

        val copied = openLocalInputStream(context, sourceUriOrPath)?.use { input ->
            streamCopyWithLimit(input, destFile, MAX_FILE_BYTES)
        } ?: return null

        val (sizeBytes, checksum) = copied
        if (!destFile.exists() || destFile.length() <= 0L) return null

        indexDocumentLocalFile(context, documentId, destFile)
        val resolvedMime = inferMimeType(finalName, effectiveMime)
        return PersistedLocalAttachment(
            file = destFile,
            fileSizeBytes = sizeBytes,
            sha256Checksum = checksum,
            mimeType = resolvedMime
        )
    }

    fun persistDocumentBytes(
        context: Context,
        documentId: String,
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        cloudPath: String? = null
    ): PersistedLocalAttachment? {
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) return null
        val safeName = sanitizeFileName(fileName, fallback = documentId)
        val ext = sanitizeExtension(safeName, mimeType)
        val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"
        val destFile = File(attachmentsDir(context), "${documentId}_$finalName")
        destFile.outputStream().use { it.write(bytes) }
        if (!destFile.exists() || destFile.length() <= 0L) return null

        indexDocumentLocalFile(context, documentId, destFile, cloudPath)
        return PersistedLocalAttachment(
            file = destFile,
            fileSizeBytes = destFile.length(),
            sha256Checksum = sha256Hex(bytes),
            mimeType = inferMimeType(finalName, mimeType)
        )
    }

    /**
     * Streams a photo URI/path for entity avatars or property photos into durable app-private photos storage.
     */
    fun persistEntityPhotoFromSource(
        context: Context,
        prefix: String,
        entityId: String,
        sourceUriOrPath: String?
    ): File? {
        if (sourceUriOrPath.isNullOrBlank()) return null
        val existingDirect = resolveDirectLocalFile(context, sourceUriOrPath)
        val appFilesCanonical = context.applicationContext.filesDir.canonicalFile.path
        if (existingDirect != null && existingDirect.exists() && existingDirect.length() > 0L &&
            existingDirect.canonicalFile.path.startsWith(appFilesCanonical)
        ) {
            return existingDirect
        }
        val inferredMime = runCatching {
            val uri = Uri.parse(sourceUriOrPath)
            if (uri.scheme == "content") context.contentResolver.getType(uri) else null
        }.getOrNull() ?: inferMimeType(sourceUriOrPath, null)
        val ext = sanitizeExtension(sourceUriOrPath, inferredMime)
        val dest = File(photosDir(context), "${prefix}_${sanitizeFileName(entityId, "item")}.$ext")
        val copied = openLocalInputStream(context, sourceUriOrPath)?.use { input ->
            streamCopyWithLimit(input, dest, MAX_FILE_BYTES)
        } ?: return null
        return if (copied.first > 0L && dest.exists()) dest else null
    }

    fun persistEntityPhotoBytes(
        context: Context,
        prefix: String,
        entityId: String,
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        cloudPath: String? = null
    ): File? {
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) return null
        val ext = sanitizeExtension(fileName, mimeType)
        val dest = File(photosDir(context), "${prefix}_${sanitizeFileName(entityId, "item")}.$ext")
        dest.outputStream().use { it.write(bytes) }
        if (!dest.exists() || dest.length() <= 0L) return null
        if (!cloudPath.isNullOrBlank()) {
            indexCloudLocalFile(context, cloudPath, dest)
        }
        return dest
    }

    /**
     * Resolves a readable local File for [doc], checking:
     * 1) Indexed durable attachment path
     * 2) Cloud path -> local cache index
     * 3) Files matching {documentId}_* inside attachmentsDir
     * 4) doc.storagePath as File / file:// / content:// (streaming content:// into durable storage)
     */
    fun findReadableLocalFileForDocument(context: Context, doc: DocumentEntity): File? {
        val indexedPath = prefs(context).getString(KEY_DOC_PREFIX + doc.documentId, null)
        if (!indexedPath.isNullOrBlank()) {
            val f = File(indexedPath)
            if (f.exists() && f.length() > 0L) return f
        }

        val cloudIndexedPath = if (doc.storagePath.startsWith("landlords/")) {
            prefs(context).getString(KEY_CLOUD_PREFIX + doc.storagePath, null)
        } else null
        if (!cloudIndexedPath.isNullOrBlank()) {
            val f = File(cloudIndexedPath)
            if (f.exists() && f.length() > 0L) {
                indexDocumentLocalFile(context, doc.documentId, f, doc.storagePath)
                return f
            }
        }

        val matchingPrefix = attachmentsDir(context).listFiles()
            ?.firstOrNull { it.isFile && it.length() > 0L && it.name.startsWith("${doc.documentId}_") }
        if (matchingPrefix != null) {
            indexDocumentLocalFile(
                context,
                doc.documentId,
                matchingPrefix,
                doc.storagePath.takeIf { it.startsWith("landlords/") }
            )
            return matchingPrefix
        }

        val rawPath = doc.storagePath.trim()
        if (rawPath.isBlank() || rawPath.startsWith("landlords/")) return null

        val directFile = resolveDirectLocalFile(context, rawPath)
        if (directFile != null && directFile.exists() && directFile.length() > 0L) {
            return directFile
        }

        // Materialize content:// URIs into durable storage via streaming copy.
        if (rawPath.startsWith("content://")) {
            return persistDocumentFileFromSource(
                context = context,
                documentId = doc.documentId,
                fileName = doc.fileName,
                sourceUriOrPath = rawPath,
                mimeType = doc.mimeType
            )?.file
        }

        return null
    }

    fun findReadableLocalFileForPath(
        context: Context,
        rawPath: String?,
        prefix: String,
        entityId: String
    ): File? {
        if (rawPath.isNullOrBlank()) return null
        val trimmed = rawPath.trim()

        if (trimmed.startsWith("landlords/")) {
            val indexed = prefs(context).getString(KEY_CLOUD_PREFIX + trimmed, null)
            if (!indexed.isNullOrBlank()) {
                val f = File(indexed)
                if (f.exists() && f.length() > 0L) return f
            }
            val safeId = sanitizeFileName(entityId, "item")
            val candidate = photosDir(context).listFiles()
                ?.firstOrNull { it.isFile && it.length() > 0L && it.name.startsWith("${prefix}_${safeId}.") }
            if (candidate != null) {
                indexCloudLocalFile(context, trimmed, candidate)
                return candidate
            }
            return null
        }

        val direct = resolveDirectLocalFile(context, trimmed)
        if (direct != null && direct.exists() && direct.length() > 0L) {
            return direct
        }

        if (trimmed.startsWith("content://")) {
            return persistEntityPhotoFromSource(context, prefix, entityId, trimmed)
        }
        return null
    }

    fun resolveDirectLocalFile(context: Context, rawPath: String): File? {
        if (rawPath.isBlank()) return null
        val uri = runCatching { Uri.parse(rawPath) }.getOrNull()
        return when (uri?.scheme?.lowercase()) {
            "file" -> uri.path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            "content" -> {
                val seg = uri.lastPathSegment?.substringAfterLast('/')
                if (!seg.isNullOrBlank()) {
                    listOf(
                        File(photosDir(context), seg),
                        File(attachmentsDir(context), seg),
                        File(File(context.applicationContext.filesDir, "documents"), seg),
                        File(File(context.applicationContext.filesDir, "pdfs"), seg),
                        File(File(context.applicationContext.cacheDir, "exports"), seg)
                    ).firstOrNull { it.exists() && it.length() > 0L }
                } else null
            }
            null -> File(rawPath).takeIf { it.exists() && it.length() > 0L }
            else -> null
        }
    }

    fun readBytesFromLocalUriOrPath(context: Context, rawPath: String): ByteArray? {
        if (rawPath.isBlank() || rawPath.startsWith("landlords/")) return null
        return runCatching {
            openLocalInputStream(context, rawPath)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(STREAM_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_FILE_BYTES) return@runCatching null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    fun getViewableUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun resolveImageModel(context: Context, doc: DocumentEntity): Any? {
        val local = findReadableLocalFileForDocument(context, doc)
        if (local != null) return local
        val path = doc.storagePath.trim()
        if (path.isBlank() || path.startsWith("landlords/")) return null
        return Uri.parse(path)
    }

    fun resolvePhotoModel(
        context: Context,
        rawPath: String?,
        prefix: String = "",
        entityId: String = ""
    ): Any? {
        if (rawPath.isNullOrBlank()) return null
        val trimmed = rawPath.trim()
        val local = if (prefix.isNotBlank() && entityId.isNotBlank()) {
            findReadableLocalFileForPath(context, trimmed, prefix, entityId)
        } else {
            resolveDirectLocalFile(context, trimmed)
        }
        if (local != null) return local
        if (trimmed.startsWith("landlords/")) return null
        return Uri.parse(trimmed)
    }

    fun resolveOpenUri(context: Context, doc: DocumentEntity): Uri? {
        val local = findReadableLocalFileForDocument(context, doc)
        if (local != null) {
            return runCatching { getViewableUri(context, local) }.getOrNull() ?: Uri.fromFile(local)
        }
        val path = doc.storagePath.trim()
        if (path.isBlank() || path.startsWith("landlords/")) return null
        return Uri.parse(path)
    }

    const val OWNER_PAYMENT_QR_PREFIX = "owner_payment_qr"
    private const val MAX_OWNER_QR_BYTES = 10L * 1024L * 1024L

    data class PersistedQrImage(
        val file: File,
        val fileName: String,
        val mimeType: String,
        val fileSizeBytes: Long,
        val sha256: String
    )

    /**
     * Strictly verifies PNG (`89 50 4E 47`) or JPEG (`FF D8 FF`) binary headers so only
     * genuine PNG/JPG QR images are accepted.
     */
    fun detectPngOrJpegMime(bytes: ByteArray): String? {
        if (bytes.size < 8) return null
        val isPng = bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        if (isPng) return "image/png"
        val isJpeg = bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        if (isJpeg) return "image/jpeg"
        return null
    }

    /**
     * Persists the owner's payment QR image locally in app-private storage (never Firebase Storage).
     * Accepts PNG and JPG/JPEG only, validates image integrity, removes stale QR files for the landlord,
     * and returns durable file metadata including SHA-256 checksum.
     */
    fun persistOwnerPaymentQrFromSource(
        context: Context,
        landlordId: String,
        sourceUriOrPath: String
    ): Result<PersistedQrImage> {
        val rawBytes = readBytesFromLocalUriOrPath(context, sourceUriOrPath)
            ?: return Result.failure(IllegalArgumentException("Unable to read selected QR image."))
        return persistOwnerPaymentQrBytes(
            context = context,
            landlordId = landlordId,
            bytes = rawBytes
        )
    }

    fun persistOwnerPaymentQrBytes(
        context: Context,
        landlordId: String,
        bytes: ByteArray
    ): Result<PersistedQrImage> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected QR image file is empty."))
        }
        if (bytes.size.toLong() > MAX_OWNER_QR_BYTES) {
            return Result.failure(IllegalArgumentException("QR image must be 10 MB or smaller."))
        }
        val detectedMime = detectPngOrJpegMime(bytes)
            ?: return Result.failure(IllegalArgumentException("Only PNG and JPG QR images are supported."))
        val ext = if (detectedMime == "image/png") "png" else "jpg"
        val safeId = sanitizeFileName(landlordId, "owner")
        val targetFileName = "${OWNER_PAYMENT_QR_PREFIX}_${safeId}.$ext"
        val destFile = File(photosDir(context), targetFileName)

        // Remove any previous QR files with a different extension (e.g. replacing .jpg with .png)
        deleteOwnerPaymentQrFiles(context, landlordId, keepFile = destFile)

        return try {
            destFile.outputStream().use { it.write(bytes) }
            if (!destFile.exists() || destFile.length() <= 0L) {
                Result.failure(IllegalStateException("Failed to save QR image locally."))
            } else {
                Result.success(
                    PersistedQrImage(
                        file = destFile,
                        fileName = targetFileName,
                        mimeType = detectedMime,
                        fileSizeBytes = destFile.length(),
                        sha256 = sha256Hex(bytes)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun findOwnerPaymentQrFile(
        context: Context,
        landlordId: String,
        storedPath: String?
    ): File? {
        if (!storedPath.isNullOrBlank()) {
            val direct = resolveDirectLocalFile(context, storedPath.trim())
            if (direct != null && direct.exists() && direct.length() > 0L) {
                return direct
            }
        }
        val safeId = sanitizeFileName(landlordId, "owner")
        return photosDir(context).listFiles()
            ?.firstOrNull {
                it.isFile && it.length() > 0L && it.name.startsWith("${OWNER_PAYMENT_QR_PREFIX}_${safeId}.")
            }
    }

    fun deleteOwnerPaymentQrFiles(
        context: Context,
        landlordId: String,
        explicitPath: String? = null,
        keepFile: File? = null
    ) {
        val keepCanonical = runCatching { keepFile?.canonicalPath }.getOrNull()
        val safeId = sanitizeFileName(landlordId, "owner")
        photosDir(context).listFiles()
            ?.filter { it.isFile && it.name.startsWith("${OWNER_PAYMENT_QR_PREFIX}_${safeId}.") }
            ?.forEach { file ->
                val canon = runCatching { file.canonicalPath }.getOrNull()
                if (keepCanonical == null || canon != keepCanonical) {
                    runCatching { file.delete() }
                }
            }
        if (!explicitPath.isNullOrBlank()) {
            val direct = resolveDirectLocalFile(context, explicitPath.trim())
            if (direct != null && direct.exists()) {
                val canon = runCatching { direct.canonicalPath }.getOrNull()
                val appFilesCanonical = runCatching { context.applicationContext.filesDir.canonicalPath }.getOrNull()
                if (appFilesCanonical != null && canon != null && canon.startsWith(appFilesCanonical) &&
                    (keepCanonical == null || canon != keepCanonical)
                ) {
                    runCatching { direct.delete() }
                }
            }
        }
    }
}
