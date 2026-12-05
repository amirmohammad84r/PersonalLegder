package com.example.personalledger

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.personalledger.di.AppContainer
import com.example.personalledger.domain.sms.LedgerRuntime
import com.example.personalledger.domain.sms.SmsReceivePermission

class MainActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as PersonalLedgerApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        SmsReceivePermission.bindActivity(this)
        LedgerRuntime.attach(container)
        handleIncomingIntent(intent)
        setContent {
            App(container)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing) {
            SmsReceivePermission.bindActivity(null)
        }
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        IncomingSmsIntents.fromAndroidIntent(intent)?.let { (sender, body) ->
            LedgerRuntime.ingestSmsAsync(sender, body)
        }
    }
}

/** Parses share / deep-link intents that carry bank SMS payloads. */
private object IncomingSmsIntents {
    fun fromAndroidIntent(intent: Intent): Pair<String, String>? {
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") != true) return null
                val body = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (body.isEmpty()) return null
                val sender = intent.getStringExtra("sms_sender")
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    ?: ""
                return sender to body
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return null
                return fromUri(uri)
            }
        }
        return null
    }

    fun fromUri(uri: Uri): Pair<String, String>? {
        if (uri.scheme != "kharyar") return null
        if (uri.host != "sms") return null
        val sender = uri.getQueryParameter("sender").orEmpty()
        val body = uri.getQueryParameter("body").orEmpty()
        if (body.isBlank()) return null
        return sender to body
    }
}
