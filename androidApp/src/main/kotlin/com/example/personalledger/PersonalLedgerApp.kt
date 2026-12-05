package com.example.personalledger

import android.app.Application
import com.example.personalledger.data.local.PlatformFileStore
import com.example.personalledger.data.secure.AndroidSecureCredentialStore
import com.example.personalledger.di.AppContainer
import com.example.personalledger.domain.sms.LedgerRuntime

class PersonalLedgerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(
            fileStore = PlatformFileStore(this),
            secureCredentialStore = AndroidSecureCredentialStore(this),
        )
        LedgerRuntime.attach(container)
    }
}
