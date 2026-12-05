package com.example.personalledger.domain.sms

import com.example.personalledger.domain.text.DigitNormalizer

/**
 * Normalizes bank SMS sender addresses (shortcodes / phone numbers) for matching.
 */
object SmsSenderNormalizer {
    fun digits(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return DigitNormalizer.digitsOnly(raw.trim())
    }

    /**
     * True when [incomingSender] refers to the same line as [storedSender].
     * Exact digit match, or one is a suffix of the other (country/prefix variants)
     * when both have at least [MIN_MATCH_DIGITS] digits.
     */
    fun matches(storedSender: String?, incomingSender: String?): Boolean {
        val a = digits(storedSender)
        val b = digits(incomingSender)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (a.length < MIN_MATCH_DIGITS || b.length < MIN_MATCH_DIGITS) return false
        return a.endsWith(b) || b.endsWith(a)
    }

    private const val MIN_MATCH_DIGITS = 4
}
