package com.example.personalledger.domain.backup

import com.example.personalledger.data.local.LedgerSnapshotDto
import com.example.personalledger.data.local.migrateToCurrent
import com.example.personalledger.domain.CurrencyConfig
import com.example.personalledger.domain.model.GoalStatus
import com.example.personalledger.domain.model.TransactionType

object BackupPayloadValidator {
    fun validateAndMigrate(payload: BackupPayloadDto): BackupPayloadDto {
        if (payload.payloadVersion > BackupPayloadVersions.CURRENT) {
            throw BackupException.UnsupportedVersion(
                "نسخهٔ محتوای پشتیبان پشتیبانی نمی‌شود",
            )
        }
        if (payload.payloadVersion < BackupPayloadVersions.MIN_SUPPORTED) {
            throw BackupException.UnsupportedVersion(
                "نسخهٔ محتوای پشتیبان خیلی قدیمی است",
            )
        }
        val migratedLedger = try {
            payload.ledger.migrateToCurrent()
        } catch (e: IllegalStateException) {
            throw BackupException.ValidationFailed(
                e.message ?: "دادهٔ دفترکل در پشتیبان قابل مهاجرت نیست",
            )
        } catch (e: IllegalArgumentException) {
            throw BackupException.ValidationFailed(
                e.message ?: "دادهٔ دفترکل در پشتیبان نامعتبر است",
            )
        }
        validateLedger(migratedLedger)
        validatePreferences(payload.preferences)
        return payload.copy(ledger = migratedLedger)
    }

    fun summarize(payload: BackupPayloadDto): BackupRestoreSummary {
        val txs = payload.ledger.transactions
        val dates = txs.map { it.dateEpochDays }
        return BackupRestoreSummary(
            accountCount = payload.ledger.accounts.size,
            categoryCount = payload.ledger.categories.size,
            transactionCount = txs.size,
            goalCount = payload.ledger.goals.size,
            allocationCount = payload.ledger.goalAllocations.size,
            earliestDateEpochDays = dates.minOrNull(),
            latestDateEpochDays = dates.maxOrNull(),
            ledgerSchemaVersion = payload.ledger.version,
            currencyCode = payload.ledger.currencyCode,
            includesPreferences = payload.preferences != null,
        )
    }

    private fun validateLedger(ledger: LedgerSnapshotDto) {
        if (ledger.version != CurrencyConfig.ledgerSchemaVersion) {
            throw BackupException.ValidationFailed("نسخهٔ دفترکل پس از مهاجرت هم‌خوان نیست")
        }
        if (ledger.currencyCode != CurrencyConfig.code) {
            throw BackupException.ValidationFailed("واحد پول پشتیبان پشتیبانی نمی‌شود")
        }
        val categoryIds = ledger.categories.map { it.id }.toSet()
        if (categoryIds.size != ledger.categories.size) {
            throw BackupException.ValidationFailed("شناسهٔ دسته‌بندی تکراری است")
        }
        val accountIds = ledger.accounts.map { it.id }.toSet()
        if (accountIds.size != ledger.accounts.size) {
            throw BackupException.ValidationFailed("شناسهٔ حساب تکراری است")
        }
        val goalIds = ledger.goals.map { it.id }.toSet()
        if (goalIds.size != ledger.goals.size) {
            throw BackupException.ValidationFailed("شناسهٔ هدف تکراری است")
        }
        for (cat in ledger.categories) {
            if (cat.id.isBlank() || cat.name.isBlank()) {
                throw BackupException.ValidationFailed("دسته‌بندی ناقص است")
            }
            runCatching { TransactionType.valueOf(cat.type) }.getOrElse {
                throw BackupException.ValidationFailed("نوع دسته‌بندی نامعتبر است")
            }
        }
        for (acc in ledger.accounts) {
            if (acc.id.isBlank() || acc.name.isBlank()) {
                throw BackupException.ValidationFailed("حساب ناقص است")
            }
        }
        val txIds = HashSet<String>()
        for (tx in ledger.transactions) {
            if (tx.id.isBlank() || !txIds.add(tx.id)) {
                throw BackupException.ValidationFailed("تراکنش نامعتبر یا تکراری است")
            }
            if (tx.title.isBlank()) {
                throw BackupException.ValidationFailed("عنوان تراکنش خالی است")
            }
            if (tx.amountRial <= 0L) {
                throw BackupException.ValidationFailed("مبلغ تراکنش باید مثبت باشد")
            }
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrElse {
                throw BackupException.ValidationFailed("نوع تراکنش نامعتبر است")
            }
            if (tx.categoryId !in categoryIds) {
                throw BackupException.ValidationFailed("تراکنش به دسته‌بندی ناموجود اشاره دارد")
            }
            if (tx.accountId !in accountIds) {
                throw BackupException.ValidationFailed("تراکنش به حساب ناموجود اشاره دارد")
            }
            val cat = ledger.categories.first { it.id == tx.categoryId }
            if (cat.type != type.name) {
                throw BackupException.ValidationFailed("نوع دسته‌بندی با تراکنش هم‌خوان نیست")
            }
        }
        for (goal in ledger.goals) {
            if (goal.id.isBlank() || goal.name.isBlank()) {
                throw BackupException.ValidationFailed("هدف ناقص است")
            }
            if (goal.targetAmountRial <= 0L) {
                throw BackupException.ValidationFailed("مبلغ هدف باید مثبت باشد")
            }
            runCatching { GoalStatus.valueOf(goal.status) }.getOrElse {
                throw BackupException.ValidationFailed("وضعیت هدف نامعتبر است")
            }
        }
        val allocIds = HashSet<String>()
        for (alloc in ledger.goalAllocations) {
            if (alloc.id.isBlank() || !allocIds.add(alloc.id)) {
                throw BackupException.ValidationFailed("اختصاص هدف نامعتبر یا تکراری است")
            }
            if (alloc.goalId !in goalIds) {
                throw BackupException.ValidationFailed("اختصاص به هدف ناموجود اشاره دارد")
            }
            if (alloc.accountId.isNotBlank() && alloc.accountId !in accountIds) {
                throw BackupException.ValidationFailed("اختصاص به حساب ناموجود اشاره دارد")
            }
            if (alloc.amountRial <= 0L) {
                throw BackupException.ValidationFailed("مبلغ اختصاص باید مثبت باشد")
            }
        }
    }

    private fun validatePreferences(prefs: BackupPreferencesDto?) {
        if (prefs == null) return
        prefs.themeMode?.let {
            if (it !in setOf("SYSTEM", "LIGHT", "DARK")) {
                throw BackupException.ValidationFailed("تم ذخیره‌شده نامعتبر است")
            }
        }
        prefs.language?.let {
            if (it != "FA") {
                throw BackupException.ValidationFailed("زبان ذخیره‌شده پشتیبانی نمی‌شود")
            }
        }
        prefs.calendar?.let {
            if (it !in setOf("JALALI", "GREGORIAN")) {
                throw BackupException.ValidationFailed("تقویم ذخیره‌شده نامعتبر است")
            }
        }
    }
}
