package com.example.personalledger

import androidx.compose.ui.window.ComposeUIViewController
import com.example.personalledger.data.local.PlatformFileStore
import com.example.personalledger.data.secure.IosSecureCredentialStore
import com.example.personalledger.di.AppContainer
import com.example.personalledger.domain.sms.LedgerRuntime

private val iosContainer: AppContainer by lazy {
    AppContainer(
        fileStore = PlatformFileStore(),
        secureCredentialStore = IosSecureCredentialStore(),
    ).also { LedgerRuntime.attach(it) }
}

fun MainViewController() = ComposeUIViewController {
    App(iosContainer)
}

fun sharedAppContainer(): AppContainer = iosContainer
