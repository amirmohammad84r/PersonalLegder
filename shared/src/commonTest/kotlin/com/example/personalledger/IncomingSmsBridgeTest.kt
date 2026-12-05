package com.example.personalledger

import com.example.personalledger.sms.IncomingSmsBridge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IncomingSmsBridgeTest {
    @Test
    fun parsesKharyarDeepLink() {
        val parsed = IncomingSmsBridge.parseKharyarSmsUrl(
            "kharyar://sms?sender=30003305&body=%D9%88%D8%A7%D8%B1%DB%8C%D8%B2+1000",
        )
        assertEquals("30003305", parsed?.first)
        assertEquals("واریز 1000", parsed?.second)
    }

    @Test
    fun rejectsNonKharyarUrls() {
        assertNull(IncomingSmsBridge.parseKharyarSmsUrl("https://example.com"))
        assertNull(IncomingSmsBridge.parseKharyarSmsUrl("kharyar://sms"))
    }
}
