package dev.bplog.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import dev.bplog.app.R
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.UiText

/** The password of the backup to restore (contracts/ui-navigation.md "Restore flow" step 2–3). */
@Composable
fun RestorePasswordDialog(state: RestorePasswordState, onAction: (BackupAction) -> Unit) {
    val error = state.error?.asString()
    AlertDialog(
        onDismissRequest = { onAction(BackupAction.OnRestorePasswordDismiss) },
        // No screenshots, screen recording or recents preview while a password is on screen (T041).
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(stringResource(R.string.restore_password_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.restore_password_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = state.password,
                    onValueChange = { onAction(BackupAction.OnRestorePasswordChange(it)) },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    visualTransformation = if (state.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    trailingIcon = {
                        IconButton(onClick = { onAction(BackupAction.OnToggleRestorePasswordVisible) }) {
                            Icon(
                                if (state.passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(
                                    if (state.passwordVisible) R.string.backup_password_hide else R.string.backup_password_show,
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.Password }
                        .testTag(TestTags.RESTORE_PASSWORD),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(BackupAction.OnRestorePasswordConfirm) },
                modifier = Modifier.testTag(TestTags.RESTORE_PASSWORD_CONFIRM),
            ) { Text(stringResource(R.string.restore_password_button)) }
        },
        dismissButton = {
            TextButton(onClick = { onAction(BackupAction.OnRestorePasswordDismiss) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/**
 * Before anything changes: the backup's date and contents, the replace warning when the phone
 * has data, and the offer to back up the current data first (FR-008, FR-014). The destructive
 * button says what it does in words, not by colour alone.
 */
@Composable
fun RestoreConfirmDialog(state: RestoreConfirmUi, onAction: (BackupAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(BackupAction.OnRestoreCancel) },
        title = { Text(stringResource(R.string.restore_confirm_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.restore_confirm_backup, state.createdAtText), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(
                        R.string.restore_confirm_counts,
                        pluralStringResource(R.plurals.backup_readings, state.backup.readings, state.backup.readings),
                        pluralStringResource(R.plurals.backup_photos, state.backup.photos, state.backup.photos),
                        pluralStringResource(R.plurals.backup_reminders, state.backup.reminders, state.backup.reminders),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.replacesData) {
                    Text(
                        stringResource(
                            R.string.restore_confirm_replaces,
                            pluralStringResource(R.plurals.backup_readings, state.current.readings, state.current.readings),
                            pluralStringResource(R.plurals.backup_reminders, state.current.reminders, state.current.reminders),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = { onAction(BackupAction.OnReplaceClick) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(TestTags.RESTORE_REPLACE),
                ) { Text(stringResource(R.string.restore_confirm_replace)) }
                if (state.replacesData) {
                    OutlinedButton(
                        onClick = { onAction(BackupAction.OnBackUpFirstClick) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(TestTags.RESTORE_BACKUP_FIRST),
                    ) { Text(stringResource(R.string.restore_confirm_backup_first)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { onAction(BackupAction.OnRestoreCancel) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Preview
@Composable
private fun RestoreConfirmDialogPreview() {
    BpLogTheme(dynamicColor = false) {
        RestoreConfirmDialog(
            RestoreConfirmUi("Nov 20, 2026, 7:30 PM", BackupCounts(30, 6, 1), BackupCounts(25, 5, 2)),
            onAction = {},
        )
    }
}

@Preview
@Composable
private fun RestorePasswordDialogPreview() {
    BpLogTheme(dynamicColor = false) {
        RestorePasswordDialog(
            RestorePasswordState(error = UiText.DynamicString("Wrong password. Try again.")),
            onAction = {},
        )
    }
}
