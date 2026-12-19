package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

interface KumiCloudSyncRepository {
    fun observeAuditRecords(): Flow<List<CloudAuditRecord>>
    fun observeCoherenceChecklist(): Flow<Set<Int>>
    suspend fun saveAuditRecord(
        title: String,
        category: AuditRecordCategory,
        summary: String,
        passedCount: Int,
        totalCount: Int
    ): Result<Unit>
    suspend fun deleteAuditRecord(recordId: String): Result<Unit>
    suspend fun saveCoherenceChecklist(checkedIndices: Set<Int>): Result<Unit>
}

class FirestoreKumiCloudRepository(
    context: Context
) : KumiCloudSyncRepository {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar con Firestore.")

    override fun observeAuditRecords(): Flow<List<CloudAuditRecord>> {
        val uid = requireUserId()
        val path = "users/$uid/audit_records"
        return db.collection("users")
            .document(uid)
            .collection("audit_records")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        AuditRecordDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    CloudAuditRecord(
                        id = dto.id.ifBlank { doc.id },
                        title = dto.title,
                        category = AuditRecordCategory.fromWire(dto.category),
                        summary = dto.summary,
                        passedCount = dto.passedCount,
                        totalCount = dto.totalCount,
                        createdAtMillis = dto.createdAt?.toDate()?.time
                    )
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                throw error
            }
    }

    override fun observeCoherenceChecklist(): Flow<Set<Int>> {
        val uid = requireUserId()
        val path = "users/$uid/workspace/coherence_state"
        return db.collection("users")
            .document(uid)
            .collection("workspace")
            .document("coherence_state")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    emptySet()
                } else {
                    val dto = snapshot.toObject(
                        CoherenceWorkspaceDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    dto?.checkedIndices
                        ?.map { it.toInt() }
                        ?.filter { it in 0..6 }
                        ?.toSet()
                        ?: emptySet()
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, path)
                throw error
            }
    }

    override suspend fun saveAuditRecord(
        title: String,
        category: AuditRecordCategory,
        summary: String,
        passedCount: Int,
        totalCount: Int
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/audit_records"
        val cleanTitle = title.trim().ifBlank { "Snapshot NeuroBIN" }.take(120)
        val cleanSummary = summary.trim().ifBlank { "Resumen verificado sin vectores." }.take(600)
        val safeTotal = totalCount.coerceIn(1, 1000)
        val safePassed = passedCount.coerceIn(0, safeTotal)

        // Never include "id" key in write payload; Firestore document ID lives in @DocumentId
        val payload: Map<String, Any> = mapOf<String, Any?>(
            "userId" to uid,
            "title" to cleanTitle,
            "category" to category.wireValue,
            "summary" to cleanSummary,
            "passedCount" to safePassed,
            "totalCount" to safeTotal,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }

        return try {
            db.collection("users")
                .document(uid)
                .collection("audit_records")
                .add(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAuditRecord(recordId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (recordId.isBlank()) return Result.failure(IllegalArgumentException("ID de registro vacío."))
        val path = "users/$uid/audit_records/$recordId"
        return try {
            db.collection("users")
                .document(uid)
                .collection("audit_records")
                .document(recordId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveCoherenceChecklist(checkedIndices: Set<Int>): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/workspace/coherence_state"
        val sortedIndices = checkedIndices.filter { it in 0..6 }.sorted().take(7)
        val docRef = db.collection("users")
            .document(uid)
            .collection("workspace")
            .document("coherence_state")

        return try {
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "checkedIndices" to sortedIndices,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "checkedIndices" to sortedIndices,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
