package com.example.personalledger.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.personalledger.data.ai.AiAssistantPreferences
import com.example.personalledger.data.prefs.AppLanguage
import com.example.personalledger.data.prefs.DisplayPreferences
import com.example.personalledger.data.prefs.ThemeMode
import com.example.personalledger.data.prefs.ThemePreferences
import com.example.personalledger.domain.backup.BackupDocumentPort
import com.example.personalledger.domain.backup.BackupException
import com.example.personalledger.domain.backup.BackupPayloadDto
import com.example.personalledger.domain.backup.BackupRestoreSummary
import com.example.personalledger.domain.backup.clearPassword
import com.example.personalledger.domain.calendar.CalendarSystem
import com.example.personalledger.domain.usecase.ApplyEncryptedBackupRestoreUseCase
import com.example.personalledger.domain.usecase.CreateEncryptedBackupUseCase
import com.example.personalledger.domain.usecase.InspectEncryptedBackupUseCase
import com.example.personalledger.presentation.strings.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupDialogKind {
    None,
    ExportPassword,
    ImportPassword,
    RestoreConfirm,
}

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.FA,
    val calendar: CalendarSystem = CalendarSystem.JALALI,
    val aiHistoryConsent: Boolean = false,
    val supportedLanguages: List<AppLanguage> = listOf(AppLanguage.FA),
    val loading: Boolean = true,
    val backupDialog: BackupDialogKind = BackupDialogKind.None,
    val backupPassword: String = "",
    val backupPasswordConfirm: String = "",
    val backupBusy: Boolean = false,
    val backupError: String? = null,
    val backupMessage: String? = null,
    val pendingRestoreSummary: BackupRestoreSummary? = null,
)

class SettingsViewModel(
    private val themePreferences: ThemePreferences,
    private val displayPreferences: DisplayPreferences,
    private val aiAssistantPreferences: AiAssistantPreferences,
    private val createEncryptedBackup: CreateEncryptedBackupUseCase,
    private val inspectEncryptedBackup: InspectEncryptedBackupUseCase,
    private val applyEncryptedBackupRestore: ApplyEncryptedBackupRestoreUseCase,
) : ViewModel() {
    private val backupUi = MutableStateFlow(BackupUi())
    private var pendingRestorePayload: BackupPayloadDto? = null
    private var pendingImportBytes: ByteArray? = null

    private data class BackupUi(
        val dialog: BackupDialogKind = BackupDialogKind.None,
        val password: String = "",
        val passwordConfirm: String = "",
        val busy: Boolean = false,
        val error: String? = null,
        val message: String? = null,
        val summary: BackupRestoreSummary? = null,
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        themePreferences.observe(),
        displayPreferences.observeLanguage(),
        displayPreferences.observeCalendar(),
        aiAssistantPreferences.observeHistoryConsent(),
        backupUi,
    ) { theme, language, calendar, historyConsent, backup ->
        SettingsUiState(
            themeMode = theme,
            language = language,
            calendar = calendar,
            aiHistoryConsent = historyConsent,
            supportedLanguages = listOf(AppLanguage.FA),
            loading = false,
            backupDialog = backup.dialog,
            backupPassword = backup.password,
            backupPasswordConfirm = backup.passwordConfirm,
            backupBusy = backup.busy,
            backupError = backup.error,
            backupMessage = backup.message,
            pendingRestoreSummary = backup.summary,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(
            themeMode = themePreferences.read(),
            language = displayPreferences.readLanguage(),
            calendar = displayPreferences.readCalendar(),
            aiHistoryConsent = aiAssistantPreferences.readHistoryConsent(),
            loading = false,
        ),
    )

    fun setTheme(mode: ThemeMode) {
        themePreferences.write(mode)
    }

    fun setLanguage(language: AppLanguage) {
        if (language !in listOf(AppLanguage.FA)) return
        displayPreferences.writeLanguage(language)
    }

    fun setCalendar(system: CalendarSystem) {
        displayPreferences.writeCalendar(system)
    }

    fun setAiHistoryConsent(enabled: Boolean) {
        aiAssistantPreferences.writeHistoryConsent(enabled)
    }

    fun openExportBackup() {
        clearSensitiveBuffers()
        backupUi.value = BackupUi(dialog = BackupDialogKind.ExportPassword)
    }

    fun openImportBackup() {
        clearSensitiveBuffers()
        viewModelScope.launch {
            backupUi.update { it.copy(busy = true, error = null, message = null) }
            try {
                val bytes = withContext(Dispatchers.Main) {
                    BackupDocumentPort.importBytes()
                }
                pendingImportBytes = bytes
                backupUi.value = BackupUi(dialog = BackupDialogKind.ImportPassword)
            } catch (e: BackupException.Cancelled) {
                backupUi.update { it.copy(busy = false, dialog = BackupDialogKind.None) }
            } catch (e: BackupException) {
                backupUi.update {
                    it.copy(busy = false, dialog = BackupDialogKind.None, error = e.message)
                }
            } catch (_: Exception) {
                backupUi.update {
                    it.copy(
                        busy = false,
                        dialog = BackupDialogKind.None,
                        error = Strings.errorGeneric,
                    )
                }
            }
        }
    }

    fun onBackupPasswordChange(value: String) {
        backupUi.update { it.copy(password = value, error = null) }
    }

    fun onBackupPasswordConfirmChange(value: String) {
        backupUi.update { it.copy(passwordConfirm = value, error = null) }
    }

    fun dismissBackupDialog() {
        clearSensitiveBuffers()
        backupUi.update {
            it.copy(
                dialog = BackupDialogKind.None,
                password = "",
                passwordConfirm = "",
                busy = false,
                error = null,
                summary = null,
            )
        }
    }

    fun clearBackupMessage() {
        backupUi.update { it.copy(message = null, error = null) }
    }

    fun confirmExportPassword() {
        val current = backupUi.value
        if (current.busy) return
        viewModelScope.launch {
            val password = current.password.toCharArray()
            val confirm = current.passwordConfirm.toCharArray()
            backupUi.update { it.copy(busy = true, error = null) }
            try {
                val bytes = withContext(Dispatchers.Default) {
                    createEncryptedBackup(password, confirm)
                }
                val name = createEncryptedBackup.suggestedFileName()
                withContext(Dispatchers.Main) {
                    BackupDocumentPort.exportBytes(name, bytes)
                }
                backupUi.value = BackupUi(message = Strings.backupExportSuccess)
            } catch (e: BackupException.Cancelled) {
                backupUi.update { it.copy(busy = false, dialog = BackupDialogKind.None) }
            } catch (e: BackupException) {
                backupUi.update { it.copy(busy = false, error = e.message) }
            } catch (_: Exception) {
                backupUi.update { it.copy(busy = false, error = Strings.errorGeneric) }
            } finally {
                password.clearPassword()
                confirm.clearPassword()
                if (backupUi.value.dialog == BackupDialogKind.None) {
                    clearSensitiveBuffers()
                }
            }
        }
    }

    fun confirmImportPassword() {
        val current = backupUi.value
        val bytes = pendingImportBytes
        if (current.busy || bytes == null) return
        viewModelScope.launch {
            val password = current.password.toCharArray()
            backupUi.update { it.copy(busy = true, error = null) }
            try {
                val (payload, summary) = withContext(Dispatchers.Default) {
                    inspectEncryptedBackup(bytes, password)
                }
                pendingRestorePayload = payload
                backupUi.update {
                    it.copy(
                        busy = false,
                        dialog = BackupDialogKind.RestoreConfirm,
                        password = "",
                        passwordConfirm = "",
                        summary = summary,
                        error = null,
                    )
                }
            } catch (e: BackupException) {
                backupUi.update { it.copy(busy = false, error = e.message) }
            } catch (_: Exception) {
                backupUi.update { it.copy(busy = false, error = Strings.errorGeneric) }
            } finally {
                password.clearPassword()
            }
        }
    }

    fun confirmRestoreReplace() {
        val payload = pendingRestorePayload ?: return
        if (backupUi.value.busy) return
        viewModelScope.launch {
            backupUi.update { it.copy(busy = true, error = null) }
            try {
                withContext(Dispatchers.Default) {
                    applyEncryptedBackupRestore(payload)
                }
                clearSensitiveBuffers()
                backupUi.value = BackupUi(message = Strings.backupRestoreSuccess)
            } catch (e: BackupException) {
                backupUi.update { it.copy(busy = false, error = e.message) }
            } catch (_: Exception) {
                backupUi.update {
                    it.copy(busy = false, error = "بازیابی ناموفق بود؛ دادهٔ فعلی تغییر نکرد")
                }
            }
        }
    }

    private fun clearSensitiveBuffers() {
        pendingRestorePayload = null
        pendingImportBytes = null
    }

    override fun onCleared() {
        clearSensitiveBuffers()
        super.onCleared()
    }
}
