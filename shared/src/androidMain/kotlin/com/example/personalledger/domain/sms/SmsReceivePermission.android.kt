package com.example.personalledger.domain.sms

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.personalledger.presentation.strings.Strings

actual object SmsReceivePermission {
    @Volatile
    private var activity: Activity? = null

    fun bindActivity(activity: Activity?) {
        this.activity = activity
    }

    actual fun isGranted(): Boolean {
        val ctx = activity ?: return false
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED
    }

    actual fun canRequest(): Boolean = activity != null

    actual fun request() {
        val act = activity ?: return
        ActivityCompat.requestPermissions(
            act,
            arrayOf(Manifest.permission.RECEIVE_SMS),
            REQUEST_CODE,
        )
    }

    actual fun settingsHint(): String = Strings.smsAutoPermissionHintAndroid

    const val REQUEST_CODE = 4101
}
