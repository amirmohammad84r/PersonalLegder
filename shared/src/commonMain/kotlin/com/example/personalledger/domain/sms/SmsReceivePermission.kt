package com.example.personalledger.domain.sms

/**
 * Platform bridge for SMS inbox access (Android) or guidance (iOS).
 */
expect object SmsReceivePermission {
    fun isGranted(): Boolean
    fun canRequest(): Boolean
    fun request()
    fun settingsHint(): String
}
