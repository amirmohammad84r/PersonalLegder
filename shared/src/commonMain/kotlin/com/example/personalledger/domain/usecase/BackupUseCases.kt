package com.example.personalledger.domain.usecase

import com.example.personalledger.data.ai.AiAssistantPreferences
import com.example.personalledger.data.local.LedgerStore
import com.example.personalledger.data.prefs.DisplayPreferences
import com.example.personalledger.data.prefs.ThemePreferences
import com.example.personalledger.domain.backup.BackupCipher
import com.example.personalledger.domain.backup.BackupException
import com.example.personalledger.domain.backup.BackupFormat
import com.example.personalledger.domain.backup.BackupPayloadDto
import com.example.personalledger.domain.backup.BackupPayloadValidator
import com.example.personalledger.domain.backup.BackupPreferencesDto
import com.example.personalledger.domain.backup.BackupRestoreSummary
import com.example.personalledger.domain.backup.clearPassword
import com.example.personalledger.domain.nowInstant
import com.example.personalledger.domain.todayLocalDate

class CreateEncryptedBackupUseCase(
    private val ledgerStore: LedgerStore,
    private val themePreferences: ThemePreferences,
    private val displayPreferences: DisplayPreferences,
    private val aiAssistantPreferences: AiAssistantPreferences,
    private val cipher: BackupCipher = BackupCipher(),
) {
    /**
     * Builds an encrypted `.plbackup` byte array.
     * Caller owns [password]/[confirm] and should clear them.
     */
    operator fun invoke(password: CharArray, confirm: CharArray): ByteArray {
        cipher.requireMatchingPasswords(password, confirm)
        val payload = BackupPayloadDto(
            createdAtEpochMs = nowInstant().toEpochMilliseconds(),
            ledger = ledgerStore.snapshot.value,
            preferences = BackupPreferencesDto(
                themeMode = themePreferences.read().name,
                language = displayPreferences.readLanguage().name,
                calendar = displayPreferences.readCalendar().name,
                aiHistoryConsent = aiAssistantPreferences.readHistoryConsent(),
            ),
        )
        return cipher.encryptPayload(payload, password)
    }

    fun suggestedFileName(): String {
        val date = todayLocalDate()
        return "kharyar-backup-${date.year}-${date.monthNumber.toString().padStart(2, '0')}-" +
            "${date.dayOfMonth.toString().padStart(2, '0')}.${BackupFormat.FILE_EXTENSION}"
    }
}

/**
 * Decrypts + validates without mutating storage. Returns payload + summary for user confirmation.
 */
class InspectEncryptedBackupUseCase(
    private val cipher: BackupCipher = BackupCipher(),
) {
    operator fun invoke(
        fileBytes: ByteArray,
        password: CharArray,
    ): Pair<BackupPayloadDto, BackupRestoreSummary> {
        val payload = cipher.decryptPayload(fileBytes, password)
        return payload to BackupPayloadValidator.summarize(payload)
    }
}

/**
 * Atomically replaces ledger snapshot and optionally user display prefs.
 * Never touches API keys, AI chat history, or usage quota.
 */
class ApplyEncryptedBackupRestoreUseCase(
    private val ledgerStore: LedgerStore,
    private val themePreferences: ThemePreferences,
    private val displayPreferences: DisplayPreferences,
    private val aiAssistantPreferences: AiAssistantPreferences,
) {
    suspend operator fun invoke(payload: BackupPayloadDto) {
        val validated = BackupPayloadValidator.validateAndMigrate(payload)
        try {
            ledgerStore.replaceAll(validated.ledger)
        } catch (e: Exception) {
            throw BackupException.RestoreFailed(
                e.message ?: "بازیابی دفترکل ناموفق بود؛ دادهٔ فعلی تغییر نکرد",
            )
        }
        // Prefs are best-effort after atomic ledger replace; they are not secrets.
        validated.preferences?.let { prefs ->
            prefs.themeMode?.let { raw ->
                runCatching {
                    themePreferences.write(
                        com.example.personalledger.data.prefs.ThemeMode.valueOf(raw),
                    )
                }
            }
            prefs.language?.let { raw ->
                runCatching {
                    displayPreferences.writeLanguage(
                        com.example.personalledger.data.prefs.AppLanguage.valueOf(raw),
                    )
                }
            }
            prefs.calendar?.let { raw ->
                runCatching {
                    displayPreferences.writeCalendar(
                        com.example.personalledger.domain.calendar.CalendarSystem.valueOf(raw),
                    )
                }
            }
            prefs.aiHistoryConsent?.let { consent ->
                aiAssistantPreferences.writeHistoryConsent(consent)
            }
        }
    }
}

/** Clears password buffers after backup/restore UI flows. */
fun wipePasswords(vararg passwords: CharArray?) {
    passwords.forEach { it?.clearPassword() }
}
