package com.example.personalledger.domain.backup

import com.example.personalledger.data.local.LedgerSnapshotDto
import kotlinx.serialization.Serializable

/**
 * Cleartext JSON payload sealed inside the encrypted envelope.
 * Intentionally excludes AI API keys, chat history, quota, and build secrets.
 */
@Serializable
data class BackupPayloadDto(
    /** Payload schema version (independent of ledger schema version). */
    val payloadVersion: Int = BackupPayloadVersions.CURRENT,
    val createdAtEpochMs: Long,
    val ledger: LedgerSnapshotDto,
    val preferences: BackupPreferencesDto? = null,
)

@Serializable
data class BackupPreferencesDto(
    val themeMode: String? = null,
    val language: String? = null,
    val calendar: String? = null,
    val aiHistoryConsent: Boolean? = null,
)

object BackupPayloadVersions {
    const val CURRENT = 1
    const val MIN_SUPPORTED = 1
}

data class BackupRestoreSummary(
    val accountCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val goalCount: Int,
    val allocationCount: Int,
    val earliestDateEpochDays: Long?,
    val latestDateEpochDays: Long?,
    val ledgerSchemaVersion: Int,
    val currencyCode: String,
    val includesPreferences: Boolean,
)
