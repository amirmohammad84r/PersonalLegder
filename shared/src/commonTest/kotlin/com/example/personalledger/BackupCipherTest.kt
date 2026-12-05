package com.example.personalledger

import com.example.personalledger.data.local.AccountDto
import com.example.personalledger.data.local.CategoryDto
import com.example.personalledger.data.local.LedgerSnapshotDto
import com.example.personalledger.data.local.TransactionDto
import com.example.personalledger.domain.CurrencyConfig
import com.example.personalledger.domain.backup.BackupCipher
import com.example.personalledger.domain.backup.BackupEnvelopeCodec
import com.example.personalledger.domain.backup.BackupException
import com.example.personalledger.domain.backup.BackupFormat
import com.example.personalledger.domain.backup.BackupPayloadDto
import com.example.personalledger.domain.backup.BackupPayloadValidator
import com.example.personalledger.domain.backup.BackupPreferencesDto
import com.example.personalledger.domain.backup.clearPassword
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupCipherTest {
    private val cipher = BackupCipher()

    private fun samplePayload(): BackupPayloadDto {
        val ledger = LedgerSnapshotDto(
            version = CurrencyConfig.ledgerSchemaVersion,
            currencyCode = CurrencyConfig.code,
            categories = listOf(
                CategoryDto("c1", "خوراک", "EXPENSE", "food"),
                CategoryDto("c2", "حقوق", "INCOME", "income"),
            ),
            accounts = listOf(
                AccountDto("a1", "نقدی", initialBalanceRial = 10_000),
            ),
            transactions = listOf(
                TransactionDto(
                    id = "t1",
                    type = "EXPENSE",
                    amountRial = 25_000,
                    title = "نان",
                    categoryId = "c1",
                    accountId = "a1",
                    dateEpochDays = 20_000,
                    createdAtEpochMs = 1,
                    updatedAtEpochMs = 1,
                ),
            ),
        )
        return BackupPayloadDto(
            createdAtEpochMs = 1_700_000_000_000,
            ledger = ledger,
            preferences = BackupPreferencesDto(
                themeMode = "DARK",
                language = "FA",
                calendar = "JALALI",
                aiHistoryConsent = false,
            ),
        )
    }

    @Test
    fun roundTrip_preservesAmountsAndDates() {
        val password = "secret-pass".toCharArray()
        try {
            val original = samplePayload()
            val bytes = cipher.encryptPayload(original, password)
            assertTrue(bytes.copyOfRange(0, 8).contentEquals(BackupFormat.MAGIC))
            val restored = cipher.decryptPayload(bytes, password)
            assertEquals(25_000L, restored.ledger.transactions.single().amountRial)
            assertEquals(20_000L, restored.ledger.transactions.single().dateEpochDays)
            assertEquals("نان", restored.ledger.transactions.single().title)
            assertEquals("DARK", restored.preferences?.themeMode)
            assertFalse(
                bytes.decodeToString().contains("نان"),
                "plaintext title must not appear outside ciphertext",
            )
        } finally {
            password.clearPassword()
        }
    }

    @Test
    fun wrongPassword_failsAuthentication() {
        val password = "secret-pass".toCharArray()
        val wrong = "wrong-pass".toCharArray()
        try {
            val bytes = cipher.encryptPayload(samplePayload(), password)
            assertFailsWith<BackupException.AuthenticationFailed> {
                cipher.decryptPayload(bytes, wrong)
            }
        } finally {
            password.clearPassword()
            wrong.clearPassword()
        }
    }

    @Test
    fun tamperedCiphertext_failsAuthentication() {
        val password = "secret-pass".toCharArray()
        try {
            val bytes = cipher.encryptPayload(samplePayload(), password)
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x5A).toByte()
            assertFailsWith<BackupException.AuthenticationFailed> {
                cipher.decryptPayload(bytes, password)
            }
        } finally {
            password.clearPassword()
        }
    }

    @Test
    fun invalidMagic_rejected() {
        val bogus = "not-a-backup-file".encodeToByteArray()
        assertFailsWith<BackupException.InvalidFile> {
            BackupEnvelopeCodec.decode(bogus)
        }
    }

    @Test
    fun futureFormatVersion_rejected() {
        val password = "secret-pass".toCharArray()
        try {
            val bytes = cipher.encryptPayload(samplePayload(), password)
            // formatVersion is at offset 8-9
            bytes[8] = 0
            bytes[9] = 99
            assertFailsWith<BackupException.UnsupportedVersion> {
                BackupEnvelopeCodec.decode(bytes)
            }
        } finally {
            password.clearPassword()
        }
    }

    @Test
    fun weakPassword_rejected() {
        val weak = "123".toCharArray()
        try {
            assertFailsWith<BackupException.WeakPassword> {
                cipher.encryptPayload(samplePayload(), weak)
            }
        } finally {
            weak.clearPassword()
        }
    }

    @Test
    fun mismatchedPasswords_rejected() {
        val a = "secret-pass".toCharArray()
        val b = "secret-pass2".toCharArray()
        try {
            assertFailsWith<BackupException.PasswordMismatch> {
                cipher.requireMatchingPasswords(a, b)
            }
        } finally {
            a.clearPassword()
            b.clearPassword()
        }
    }

    @Test
    fun invalidCategoryRelation_rejected() {
        val bad = samplePayload().let { payload ->
            payload.copy(
                ledger = payload.ledger.copy(
                    transactions = payload.ledger.transactions.map {
                        it.copy(categoryId = "missing")
                    },
                ),
            )
        }
        assertFailsWith<BackupException.ValidationFailed> {
            BackupPayloadValidator.validateAndMigrate(bad)
        }
    }

    @Test
    fun fileTooLarge_rejected() {
        val huge = ByteArray(BackupFormat.MAX_FILE_BYTES + 1)
        BackupFormat.MAGIC.copyInto(huge)
        assertFailsWith<BackupException.FileTooLarge> {
            BackupEnvelopeCodec.decode(huge)
        }
    }

    @Test
    fun payloadDoesNotIncludeAiSecretsBySchema() {
        val json = kotlinx.serialization.json.Json.encodeToString(
            BackupPayloadDto.serializer(),
            samplePayload(),
        )
        assertFalse(json.contains("api", ignoreCase = true))
        assertFalse(json.contains("jasper", ignoreCase = true))
        assertFalse(json.contains("ai_chat_history"))
        assertFalse(json.contains("quota", ignoreCase = true))
    }

    @Test
    fun eachBackup_usesFreshSaltAndNonce() {
        val password = "secret-pass".toCharArray()
        try {
            val a = cipher.encryptPayload(samplePayload(), password)
            val b = cipher.encryptPayload(samplePayload(), password)
            val envA = BackupEnvelopeCodec.decode(a)
            val envB = BackupEnvelopeCodec.decode(b)
            assertFalse(envA.salt.contentEquals(envB.salt))
            assertFalse(envA.nonce.contentEquals(envB.nonce))
            assertFalse(envA.ciphertextAndTag.contentEquals(envB.ciphertextAndTag))
        } finally {
            password.clearPassword()
        }
    }
}
