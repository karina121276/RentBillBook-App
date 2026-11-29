package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import java.io.File
import java.security.MessageDigest

/**
 * Manages durable app-private local copies of all documents, photos, and restored attachments,
 * preventing transient content:// URIs from expiring or silently disappearing before cloud upload
 * or ZIP backup creation.
 */
object AttachmentStorageManager {

    private const val PREFS_NAME = "rbb_attachment_local_index"
    private const val KEY_DOC_PREFIX = "doc_local_"
    private const val KEY_CLOUD_PREFIX = "cloud_local_"
    private const val MAX_FILE_BYTES = 10L * 1024L * 1024L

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
        val editor = prefs(context).edit().remove(KEY_DOC_PREFIX + documentId)
        if (!cloudPath.isNullOrBlank()) {
            editor.remove(KEY_CLOUD_PREFIX + cloudPath)
        }
        editor.apply()
    }

    fun sanitizeFileName(raw: String, fallback: String = "attachment"): String {
        val cleaned = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .take(120)
        return cleaned.ifBlank { fallback }
    }

    fun sanitizeExtension(fileName: String, mimeType: String): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase()
            .replace(Regex("[^a-z0-9]"), "")
        if (fromName.isNotBlank() && fromName.length <= 6) return fromName
        return when (mimeType.lowercase()) {
            "application/pdf" -> "pdf"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> "bin"
        }
    }

    fun inferMimeType(fileName: String, rawMime: String?): String {
        val clean = rawMime?.trim().orEmpty()
        if (clean.isNotBlank() && clean != "application/octet-stream") return clean
        return when {
            fileName.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            fileName.endsWith(".png", ignoreCase = true) -> "image/png"
            fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
            fileName.endsWith(".jpg", ignoreCase = true) ||
                fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            else -> clean.ifBlank { "application/octet-stream" }
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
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
     * Copies any readable local source (file path, file:// URI, or content:// URI)
     * into durable app-private attachments storage so it is never lost when picker grants expire
     * or before cloud upload completes.
     */
    fun persistDocumentFileFromSource(
        context: Context,
        documentId: String,
        fileName: String,
        sourceUriOrPath: String,
        mimeType: String
    ): PersistedLocalAttachment? {
        val bytes = readBytesFromLocalUriOrPath(context, sourceUriOrPath) ?: return null
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) return null

        val safeName = sanitizeFileName(fileName, fallback = documentId)
        val ext = sanitizeExtension(safeName, mimeType)
        val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"
        val destFile = File(attachmentsDir(context), "${documentId}_$finalName")
        destFile.outputStream().use { it.write(bytes) }
        if (!destFile.exists() || destFile.length() <= 0L) return null

        indexDocumentLocalFile(context, documentId, destFile)
        val resolvedMime = inferMimeType(finalName, mimeType)
        return PersistedLocalAttachment(
            file = destFile,
            fileSizeBytes = destFile.length(),
            sha256Checksum = sha256Hex(bytes),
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
     * Copies a photo URI/path for entity avatars or property photos into durable app-private photos storage.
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
        val bytes = readBytesFromLocalUriOrPath(context, sourceUriOrPath) ?: return null
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_FILE_BYTES) return null
        val inferredMime = runCatching {
            val uri = Uri.parse(sourceUriOrPath)
            if (uri.scheme == "content") context.contentResolver.getType(uri) else null
        }.getOrNull() ?: inferMimeType(sourceUriOrPath, null)
        val ext = sanitizeExtension(sourceUriOrPath, inferredMime)
        val dest = File(photosDir(context), "${prefix}_${sanitizeFileName(entityId, "item")}.$ext")
        dest.outputStream().use { it.write(bytes) }
        return dest.takeIf { it.exists() && it.length() > 0L }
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
     * 2) Files matching {documentId}_* inside attachmentsDir
     * 3) doc.storagePath as File / file:// / content:// (and materializing content:// into durable storage)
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

        // Materialize content:// URIs into durable storage so we never depend on transient picker grants.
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
                // Check if it's our own FileProvider URI under photos/ or attachments/
                val seg = uri.lastPathSegment?.substringAfterLast('/')
                if (!seg.isNullOrBlank()) {
                    listOf(
                        File(photosDir(context), seg),
                        File(attachmentsDir(context), seg),
                        File(File(context.applicationContext.filesDir, "documents"), seg),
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
            val direct = resolveDirectLocalFile(context, rawPath)
            if (direct != null && direct.exists() && direct.length() > 0L) {
                return@runCatching direct.readBytes()
            }
            val uri = Uri.parse(rawPath)
            when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                "file" -> uri.path?.let { File(it).takeIf(File::exists)?.readBytes() }
                else -> File(rawPath).takeIf(File::exists)?.readBytes()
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
}
