package com.thecorporatedeveloper.rentbillbook.core.firebase

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Lightweight snapshot representation decoupled from Firestore's concrete DocumentSnapshot so
 * production runs 100% real Cloud Firestore while JVM Robolectric tests can verify the exact
 * sync engine deterministically against an in-memory Firestore rules-enforcing store.
 */
data class RemoteDocument(
    val id: String,
    val exists: Boolean,
    val data: Map<String, Any?> = emptyMap()
) {
    fun getString(field: String): String? = data[field] as? String
    fun getLong(field: String): Long? = (data[field] as? Number)?.toLong()
    fun getBoolean(field: String): Boolean? = data[field] as? Boolean
    fun getTimestampMillis(field: String, fallbackMs: Long = System.currentTimeMillis()): Long {
        return when (val v = data[field]) {
            is Timestamp -> v.toDate().time
            is Number -> v.toLong()
            else -> fallbackMs
        }
    }
}

interface RemoteTransaction {
    fun getDoc(collection: String?, docId: String): RemoteDocument
    fun setDoc(collection: String?, docId: String, data: Map<String, Any>)
    fun updateDoc(collection: String?, docId: String, data: Map<String, Any>)
}

interface FirestoreSyncGateway {
    suspend fun getDoc(landlordId: String, collection: String?, docId: String): RemoteDocument
    suspend fun listCollection(landlordId: String, collection: String): List<RemoteDocument>
    suspend fun queryWhereEqual(landlordId: String, collection: String, field: String, value: Any): List<RemoteDocument>
    suspend fun queryWhereIn(landlordId: String, collection: String, field: String, values: List<String>): List<RemoteDocument>
    suspend fun setDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>)
    suspend fun updateDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>)
    suspend fun deleteDoc(landlordId: String, collection: String?, docId: String)
    suspend fun deleteCollectionBatch(landlordId: String, collection: String)
    suspend fun <T> runTransaction(landlordId: String, block: (RemoteTransaction) -> T): T
}

/**
 * Production implementation delegating directly to the provisioned named [FirebaseFirestore] instance.
 */
class RealFirestoreSyncGateway(
    private val dbProvider: () -> FirebaseFirestore
) : FirestoreSyncGateway {
    private val db: FirebaseFirestore by lazy { dbProvider() }

    private fun landlordRef(landlordId: String) =
        db.collection("landlords").document(landlordId)

    private fun docRef(landlordId: String, collection: String?, docId: String) =
        if (collection == null) {
            landlordRef(landlordId)
        } else {
            landlordRef(landlordId).collection(collection).document(docId)
        }

    private fun DocumentSnapshot.toRemoteDocument(): RemoteDocument {
        if (!exists()) return RemoteDocument(id = id, exists = false)
        val raw = data.orEmpty().toMutableMap()
        // Resolve pending server timestamps cleanly with ESTIMATE behavior
        for (tsKey in listOf("createdAt", "updatedAt", "registeredAt", "lastActiveAt", "lastSuccessfulSyncAt")) {
            val ts = getTimestamp(tsKey, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (ts != null) {
                raw[tsKey] = ts
            }
        }
        return RemoteDocument(id = id, exists = true, data = raw)
    }

    override suspend fun getDoc(landlordId: String, collection: String?, docId: String): RemoteDocument {
        return docRef(landlordId, collection, docId).get().await().toRemoteDocument()
    }

    override suspend fun listCollection(landlordId: String, collection: String): List<RemoteDocument> {
        return landlordRef(landlordId).collection(collection).get().await().documents.map { it.toRemoteDocument() }
    }

    override suspend fun queryWhereEqual(
        landlordId: String,
        collection: String,
        field: String,
        value: Any
    ): List<RemoteDocument> {
        return landlordRef(landlordId)
            .collection(collection)
            .whereEqualTo(field, value)
            .get()
            .await()
            .documents
            .map { it.toRemoteDocument() }
    }

    override suspend fun queryWhereIn(
        landlordId: String,
        collection: String,
        field: String,
        values: List<String>
    ): List<RemoteDocument> {
        if (values.isEmpty()) return emptyList()
        val results = mutableListOf<RemoteDocument>()
        // Firestore whereIn supports up to 30 items per query
        for (chunk in values.distinct().chunked(30)) {
            val snaps = landlordRef(landlordId)
                .collection(collection)
                .whereIn(field, chunk)
                .get()
                .await()
            results.addAll(snaps.documents.map { it.toRemoteDocument() })
        }
        return results
    }

    override suspend fun setDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>) {
        docRef(landlordId, collection, docId).set(data).await()
    }

    override suspend fun updateDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>) {
        docRef(landlordId, collection, docId).update(data).await()
    }

    override suspend fun deleteDoc(landlordId: String, collection: String?, docId: String) {
        docRef(landlordId, collection, docId).delete().await()
    }

    override suspend fun deleteCollectionBatch(landlordId: String, collection: String) {
        val snaps = landlordRef(landlordId).collection(collection).get().await()
        if (snaps.isEmpty) return
        for (chunk in snaps.documents.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
        }
    }

    override suspend fun <T> runTransaction(landlordId: String, block: (RemoteTransaction) -> T): T {
        return db.runTransaction { tx ->
            val adapter = object : RemoteTransaction {
                override fun getDoc(collection: String?, docId: String): RemoteDocument {
                    return tx.get(docRef(landlordId, collection, docId)).toRemoteDocument()
                }

                override fun setDoc(collection: String?, docId: String, data: Map<String, Any>) {
                    tx.set(docRef(landlordId, collection, docId), data)
                }

                override fun updateDoc(collection: String?, docId: String, data: Map<String, Any>) {
                    tx.update(docRef(landlordId, collection, docId), data)
                }
            }
            block(adapter)
        }.await()
    }
}
