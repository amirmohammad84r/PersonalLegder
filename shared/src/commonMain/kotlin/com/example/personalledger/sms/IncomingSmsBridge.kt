package com.example.personalledger.sms

import com.example.personalledger.domain.sms.LedgerRuntime

/**
 * Cross-platform entry for SMS payloads (iOS URL scheme / share).
 * Exported to the iOS Shared framework.
 */
object IncomingSmsBridge {
    fun ingest(sender: String?, body: String?) {
        val text = body?.trim().orEmpty()
        if (text.isEmpty()) return
        LedgerRuntime.ingestSmsAsync(sender = sender.orEmpty(), body = text)
    }

    /**
     * Parses `kharyar://sms?sender=...&body=...` style URLs.
     */
    fun ingestUrl(url: String?) {
        if (url.isNullOrBlank()) return
        val parsed = parseKharyarSmsUrl(url) ?: return
        ingest(parsed.first, parsed.second)
    }

    fun parseKharyarSmsUrl(url: String): Pair<String, String>? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("kharyar://sms", ignoreCase = true)) return null
        val query = trimmed.substringAfter('?', missingDelimiterValue = "")
        if (query.isEmpty()) return null
        val params = query.split('&').associate { part ->
            val key = part.substringBefore('=').urlDecode()
            val value = part.substringAfter('=', missingDelimiterValue = "").urlDecode()
            key to value
        }
        val body = params["body"].orEmpty()
        if (body.isBlank()) return null
        return params["sender"].orEmpty() to body
    }

    private fun String.urlDecode(): String {
        // UTF-8 percent-decoding for Shortcuts / share deep links.
        val input = replace('+', ' ')
        val bytes = ArrayList<Byte>(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '%' && i + 2 < input.length) {
                val hex = input.substring(i + 1, i + 3)
                val parsed = hex.toIntOrNull(16)
                if (parsed != null) {
                    bytes.add(parsed.toByte())
                    i += 3
                    continue
                }
            }
            bytes.add(ch.code.toByte())
            i += 1
        }
        return bytes.toByteArray().decodeToString()
    }
}
