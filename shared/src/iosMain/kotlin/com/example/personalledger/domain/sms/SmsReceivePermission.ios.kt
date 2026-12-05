package com.example.personalledger.domain.sms

import com.example.personalledger.presentation.strings.Strings

actual object SmsReceivePermission {
    actual fun isGranted(): Boolean = false

    actual fun canRequest(): Boolean = false

    actual fun request() {
        // iOS does not allow third-party apps to read the SMS inbox.
    }

    actual fun settingsHint(): String = Strings.smsAutoPermissionHintIos
}
