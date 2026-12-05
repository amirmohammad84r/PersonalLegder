package com.example.personalledger.domain.usecase

import com.example.personalledger.domain.model.Transaction
import com.example.personalledger.domain.model.TransactionType
import com.example.personalledger.domain.repository.AccountRepository
import com.example.personalledger.domain.repository.CategoryRepository
import com.example.personalledger.domain.repository.TransactionDraft
import com.example.personalledger.domain.sms.FieldConfidence
import com.example.personalledger.domain.sms.SmsAccountMatcher
import com.example.personalledger.domain.sms.SmsMessageKind
import com.example.personalledger.domain.todayLocalDate
import kotlinx.coroutines.flow.first

sealed class AutoSmsIngestResult {
    data class Created(val transaction: Transaction) : AutoSmsIngestResult()
    data object IgnoredNoSenderMatch : AutoSmsIngestResult()
    data object IgnoredNotTransaction : AutoSmsIngestResult()
    data object IgnoredIncomplete : AutoSmsIngestResult()
    data object IgnoredDuplicate : AutoSmsIngestResult()
}

/**
 * Silently creates a ledger transaction when an SMS arrives from a registered account sender.
 * Requires a sender→account match; never invents amounts or categories beyond seeded «سایر».
 */
class AutoIngestBankSmsUseCase(
    private val parseBankSms: ParseBankSmsUseCase,
    private val accountMatcher: SmsAccountMatcher,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val saveTransaction: SaveTransactionUseCase,
    private val findSimilar: FindSimilarTransactionsUseCase,
) {
    suspend operator fun invoke(sender: String, body: String): AutoSmsIngestResult {
        val trimmedBody = body.trim()
        if (trimmedBody.isEmpty() || sender.isBlank()) {
            return AutoSmsIngestResult.IgnoredIncomplete
        }

        val accountList = accounts.observeAll().first()
        val matched = accountMatcher.suggestBySender(sender, accountList)
            ?: return AutoSmsIngestResult.IgnoredNoSenderMatch

        val parsed = parseBankSms(trimmedBody)
        if (parsed.messageKind != SmsMessageKind.TRANSACTION) {
            return AutoSmsIngestResult.IgnoredNotTransaction
        }

        val type = parsed.type.value ?: return AutoSmsIngestResult.IgnoredIncomplete
        if (parsed.type.confidence == FieldConfidence.MISSING ||
            parsed.type.confidence == FieldConfidence.UNCERTAIN
        ) {
            return AutoSmsIngestResult.IgnoredIncomplete
        }

        val amount = parsed.amountRial.value
        if (amount == null || amount <= 0L) {
            return AutoSmsIngestResult.IgnoredIncomplete
        }
        if (parsed.amountRial.confidence == FieldConfidence.MISSING ||
            parsed.amountRial.confidence == FieldConfidence.UNCERTAIN
        ) {
            return AutoSmsIngestResult.IgnoredIncomplete
        }

        val date = parsed.date.value ?: todayLocalDate()
        val duplicates = findSimilar(
            type = type,
            amountRial = amount,
            accountId = matched.account.id,
            date = date,
        )
        if (duplicates.isNotEmpty()) {
            return AutoSmsIngestResult.IgnoredDuplicate
        }

        val categoryId = resolveDefaultCategoryId(type) ?: return AutoSmsIngestResult.IgnoredIncomplete
        val title = parsed.titleSuggestion.value?.trim().orEmpty().ifBlank {
            defaultTitle(type)
        }

        val saved = saveTransaction(
            TransactionDraft(
                type = type,
                amountRial = amount,
                title = title,
                categoryId = categoryId,
                accountId = matched.account.id,
                dateEpochDays = date.toEpochDays().toLong(),
            ),
        )
        return AutoSmsIngestResult.Created(saved)
    }

    private suspend fun resolveDefaultCategoryId(type: TransactionType): String? {
        val all = categories.observeAll().first().filter { it.type == type }
        return all.firstOrNull { it.iconKey == "other" }?.id
            ?: all.firstOrNull { it.name.contains("سایر") }?.id
            ?: all.firstOrNull()?.id
    }

    private fun defaultTitle(type: TransactionType): String =
        when (type) {
            TransactionType.INCOME -> "واریز پیامکی"
            TransactionType.EXPENSE -> "برداشت پیامکی"
        }
}
