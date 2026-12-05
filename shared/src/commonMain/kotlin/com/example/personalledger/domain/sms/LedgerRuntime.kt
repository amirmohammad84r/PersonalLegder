package com.example.personalledger.domain.sms

import com.example.personalledger.di.AppContainer
import com.example.personalledger.domain.usecase.AutoSmsIngestResult
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Process-wide holder so platform SMS entry points (Android receiver, iOS URL) can
 * reach the same [AppContainer] as the UI.
 */
object LedgerRuntime {
    @Volatile
    var container: AppContainer? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ingestMutex = Mutex()

    fun attach(container: AppContainer) {
        this.container = container
    }

    /**
     * Fire-and-forget ingest for platform bridges. Safe to call from receivers.
     */
    fun ingestSmsAsync(sender: String, body: String, onDone: ((AutoSmsIngestResult) -> Unit)? = null) {
        val c = container ?: return
        scope.launch {
            val result = ingestMutex.withLock {
                runCatching {
                    c.initialize()
                    c.autoIngestBankSms(sender, body)
                }.getOrElse { AutoSmsIngestResult.IgnoredIncomplete }
            }
            onDone?.invoke(result)
        }
    }

    suspend fun ingestSms(sender: String, body: String): AutoSmsIngestResult {
        val c = container ?: return AutoSmsIngestResult.IgnoredIncomplete
        return ingestMutex.withLock {
            c.initialize()
            c.autoIngestBankSms(sender, body)
        }
    }
}
