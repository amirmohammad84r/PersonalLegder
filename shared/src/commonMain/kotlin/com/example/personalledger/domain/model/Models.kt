package com.example.personalledger.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

enum class TransactionType {
    INCOME,
    EXPENSE,
}

data class Category(
    val id: String,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
)

data class Account(
    val id: String,
    val name: String,
    /** Opening balance in ریال. */
    val initialBalanceRial: Long,
    /**
     * Bank SMS sender / shortcode for this account (e.g. 30003305).
     * When an SMS arrives from this number, the app can auto-create a transaction.
     */
    val smsSenderNumber: String? = null,
)

data class Transaction(
    val id: String,
    val type: TransactionType,
    /** Amount in ریال. */
    val amountRial: Long,
    val title: String,
    val categoryId: String,
    val accountId: String,
    val date: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class AccountBalance(
    val account: Account,
    val balanceRial: Long,
)

data class DashboardSummary(
    /** Balance for selected account, or sum of all accounts when [selectedAccountId] is null. */
    val totalBalanceRial: Long,
    /** Sum of balances for cash-like accounts in the current account filter. */
    val cashBalanceRial: Long,
    /** Sum of balances for non-cash (bank-like) accounts in the current account filter. */
    val bankBalanceRial: Long,
    /** Income in the selected month (account-filtered). */
    val monthIncomeRial: Long,
    /** Expense in the selected month (account-filtered). */
    val monthExpenseRial: Long,
    /** Recent txs in the selected month (account-filtered). */
    val recentTransactions: List<Transaction>,
    val accounts: List<Account>,
    /** Count of all accounts (for «حساب فعال»). */
    val activeAccountCount: Int,
    /** null = همه حساب‌ها */
    val selectedAccountId: String?,
    val monthLabel: String,
)
