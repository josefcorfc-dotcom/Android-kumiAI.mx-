package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AuditRecordCategory(val wireValue: String, val label: String) {
    EVIDENCE("EVIDENCE", "Auditoría integral"),
    MULTIVECTOR("MULTIVECTOR", "Multi-Vector"),
    PHASE("PHASE", "Fase"),
    CONTRACT("CONTRACT", "Contrato TP"),
    COHERENCE("COHERENCE", "Aritmética v2.6"),
    GEMINI("GEMINI", "Gemini");

    companion object {
        fun fromWire(value: String): AuditRecordCategory =
            entries.firstOrNull { it.wireValue == value } ?: EVIDENCE
    }
}

@Keep
@IgnoreExtraProperties
data class AuditRecordDto(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = AuditRecordCategory.EVIDENCE.wireValue,
    val summary: String = "",
    val passedCount: Int = 0,
    val totalCount: Int = 1,
    @ServerTimestamp
    val createdAt: Timestamp? = null,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoherenceWorkspaceDto(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val checkedIndices: List<Long> = emptyList(),
    @ServerTimestamp
    val createdAt: Timestamp? = null,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

data class CloudAuditRecord(
    val id: String,
    val title: String,
    val category: AuditRecordCategory,
    val summary: String,
    val passedCount: Int,
    val totalCount: Int,
    val createdAtMillis: Long?
)

sealed interface CloudRecordsUiState {
    data object Loading : CloudRecordsUiState
    data class Success(val records: List<CloudAuditRecord>) : CloudRecordsUiState
    data class Error(val message: String) : CloudRecordsUiState
}
