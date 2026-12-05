package com.example.personalledger.presentation.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.personalledger.data.prefs.AppLanguage
import com.example.personalledger.data.prefs.ThemeMode
import com.example.personalledger.domain.backup.BackupRestoreSummary
import com.example.personalledger.domain.calendar.CalendarSystem
import com.example.personalledger.domain.sms.SmsReceivePermission
import com.example.personalledger.presentation.components.LedgerCard
import com.example.personalledger.presentation.components.LedgerTextField
import com.example.personalledger.presentation.components.LoadingBox
import com.example.personalledger.presentation.components.ScreenHeader
import com.example.personalledger.presentation.components.ScreenPadding
import com.example.personalledger.presentation.strings.Strings

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenCategories: () -> Unit,
    onOpenAccounts: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.backupMessage, state.backupError) {
        val msg = state.backupMessage ?: state.backupError ?: return@LaunchedEffect
        if (state.backupDialog == BackupDialogKind.None) {
            snackbar.showSnackbar(msg)
            viewModel.clearBackupMessage()
        }
    }

    if (state.loading) {
        LoadingBox()
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
    ) {
        ScreenHeader(title = Strings.settings)
        Spacer(Modifier.height(8.dp))

        SettingsSectionTitle(Strings.management)
        LedgerCard {
            SettingsNavRow(
                title = Strings.categories,
                icon = { Icon(Icons.Default.Star, contentDescription = null) },
                onClick = onOpenCategories,
            )
            Spacer(Modifier.height(4.dp))
            SettingsNavRow(
                title = Strings.accounts,
                icon = { Icon(Icons.Default.Person, contentDescription = null) },
                onClick = onOpenAccounts,
            )
        }

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.backupSection)
        LedgerCard {
            OutlinedButton(
                onClick = viewModel::openExportBackup,
                enabled = !state.backupBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(Strings.backupExport)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = viewModel::openImportBackup,
                enabled = !state.backupBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(Strings.backupRestore)
            }
            if (state.backupBusy && state.backupDialog == BackupDialogKind.None) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(Strings.backupWorking, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.appearance)
        LedgerCard {
            Text(Strings.theme, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            ThemeOption(Strings.themeSystem, state.themeMode == ThemeMode.SYSTEM) {
                viewModel.setTheme(ThemeMode.SYSTEM)
            }
            ThemeOption(Strings.themeLight, state.themeMode == ThemeMode.LIGHT) {
                viewModel.setTheme(ThemeMode.LIGHT)
            }
            ThemeOption(Strings.themeDark, state.themeMode == ThemeMode.DARK) {
                viewModel.setTheme(ThemeMode.DARK)
            }
        }

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.language)
        LedgerCard {
            state.supportedLanguages.forEach { language ->
                ThemeOption(
                    label = languageLabel(language),
                    selected = state.language == language,
                    onClick = { viewModel.setLanguage(language) },
                )
            }
            Text(
                text = Strings.languageOnlyPersianHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.calendar)
        LedgerCard {
            ThemeOption(
                Strings.calendarJalali,
                state.calendar == CalendarSystem.JALALI,
            ) { viewModel.setCalendar(CalendarSystem.JALALI) }
            ThemeOption(
                Strings.calendarGregorian,
                state.calendar == CalendarSystem.GREGORIAN,
            ) { viewModel.setCalendar(CalendarSystem.GREGORIAN) }
        }

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.smsAutoSection)
        SmsAutoSettingsCard()

        Spacer(Modifier.height(16.dp))
        SettingsSectionTitle(Strings.aiPrivacySection)
        LedgerCard {
            Text(Strings.aiHistoryConsentTitle, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            ThemeOption(
                Strings.aiHistoryConsentOn,
                state.aiHistoryConsent,
            ) { viewModel.setAiHistoryConsent(true) }
            ThemeOption(
                Strings.aiHistoryConsentOff,
                !state.aiHistoryConsent,
            ) { viewModel.setAiHistoryConsent(false) }
            Text(
                text = Strings.aiHistoryConsentHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        SnackbarHost(snackbar)
        Spacer(Modifier.height(24.dp))
    }

    when (state.backupDialog) {
        BackupDialogKind.ExportPassword -> BackupPasswordDialog(
            title = Strings.backupExport,
            showConfirm = true,
            password = state.backupPassword,
            passwordConfirm = state.backupPasswordConfirm,
            busy = state.backupBusy,
            error = state.backupError,
            onPasswordChange = viewModel::onBackupPasswordChange,
            onConfirmChange = viewModel::onBackupPasswordConfirmChange,
            onDismiss = viewModel::dismissBackupDialog,
            onConfirm = viewModel::confirmExportPassword,
        )
        BackupDialogKind.ImportPassword -> BackupPasswordDialog(
            title = Strings.backupRestore,
            showConfirm = false,
            password = state.backupPassword,
            passwordConfirm = "",
            busy = state.backupBusy,
            error = state.backupError,
            onPasswordChange = viewModel::onBackupPasswordChange,
            onConfirmChange = {},
            onDismiss = viewModel::dismissBackupDialog,
            onConfirm = viewModel::confirmImportPassword,
        )
        BackupDialogKind.RestoreConfirm -> RestoreConfirmDialog(
            summary = state.pendingRestoreSummary,
            busy = state.backupBusy,
            error = state.backupError,
            onDismiss = viewModel::dismissBackupDialog,
            onConfirm = viewModel::confirmRestoreReplace,
        )
        BackupDialogKind.None -> Unit
    }
}

@Composable
private fun BackupPasswordDialog(
    title: String,
    showConfirm: Boolean,
    password: String,
    passwordConfirm: String,
    busy: Boolean,
    error: String?,
    onPasswordChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                Text(
                    text = Strings.backupPasswordHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                LedgerTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = Strings.backupPassword,
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (showConfirm) {
                    Spacer(Modifier.height(10.dp))
                    LedgerTextField(
                        value = passwordConfirm,
                        onValueChange = onConfirmChange,
                        label = Strings.backupPasswordConfirm,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Text(Strings.backupWorking)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(Strings.backupContinue)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(Strings.backupCancel)
            }
        },
    )
}

@Composable
private fun RestoreConfirmDialog(
    summary: BackupRestoreSummary?,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(Strings.backupSummaryTitle) },
        text = {
            Column {
                Text(
                    text = Strings.backupReplaceWarning,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                if (summary != null) {
                    Text("${Strings.accounts}: ${summary.accountCount}")
                    Text("${Strings.categories}: ${summary.categoryCount}")
                    Text("${Strings.transactions}: ${summary.transactionCount}")
                    Text("${Strings.goals}: ${summary.goalCount}")
                    if (summary.earliestDateEpochDays != null && summary.latestDateEpochDays != null) {
                        Text(
                            "بازهٔ تاریخ (epoch day): ${summary.earliestDateEpochDays} … ${summary.latestDateEpochDays}",
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Text(Strings.backupWorking)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(Strings.backupConfirmRestore)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(Strings.backupCancel)
            }
        },
    )
}

@Composable
private fun SmsAutoSettingsCard() {
    var granted by remember { mutableStateOf(SmsReceivePermission.isGranted()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = SmsReceivePermission.isGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LedgerCard {
        Text(Strings.smsAutoPermissionTitle, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            text = SmsReceivePermission.settingsHint(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (SmsReceivePermission.canRequest()) {
            if (granted) {
                Text(
                    text = Strings.smsAutoPermissionGranted,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                OutlinedButton(
                    onClick = {
                        SmsReceivePermission.request()
                        granted = SmsReceivePermission.isGranted()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(Strings.smsAutoGrantPermission)
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun ThemeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
    }
}

private fun languageLabel(language: AppLanguage): String = when (language) {
    AppLanguage.FA -> Strings.languagePersian
}
