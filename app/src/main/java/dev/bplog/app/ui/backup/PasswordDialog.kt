package dev.bplog.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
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
import dev.bplog.app.domain.backup.BackupPasswordError
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.toUiText

/**
 * Password for a new backup (specs/003-data-backup contracts/ui-navigation.md "Back up flow"):
 * the warning text, the password twice with show/hide, and the rule errors under the fields.
 * Content types let password managers offer to save the new password.
 */
@Composable
fun PasswordDialog(
    state: PasswordDialogState,
    onAction: (BackupAction) -> Unit,
) {
    val tooShort = state.errors.filterIsInstance<BackupPasswordError.TooShort>().firstOrNull()?.toUiText()?.asString()
    val differ = state.errors.firstOrNull { it == BackupPasswordError.Differ }?.toUiText()?.asString()
    val transformation = if (state.passwordVisible) VisualTransformation.None else PasswordVisualTransformation()
    AlertDialog(
        onDismissRequest = { onAction(BackupAction.OnPasswordDismiss) },
        // No screenshots, screen recording or recents preview while a password is on screen (T041).
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(stringResource(R.string.backup_password_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.backup_password_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = state.password,
                    onValueChange = { onAction(BackupAction.OnPasswordChange(it)) },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    isError = tooShort != null,
                    supportingText = tooShort?.let { { Text(it) } },
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    trailingIcon = { VisibilityToggle(state.passwordVisible) { onAction(BackupAction.OnTogglePasswordVisible) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.NewPassword }
                        .testTag(TestTags.BACKUP_PASSWORD),
                )
                OutlinedTextField(
                    value = state.repeat,
                    onValueChange = { onAction(BackupAction.OnRepeatChange(it)) },
                    label = { Text(stringResource(R.string.backup_password_repeat_label)) },
                    singleLine = true,
                    isError = differ != null,
                    supportingText = differ?.let { { Text(it) } },
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.NewPassword }
                        .testTag(TestTags.BACKUP_PASSWORD_REPEAT),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(BackupAction.OnPasswordConfirm) },
                modifier = Modifier.testTag(TestTags.BACKUP_PASSWORD_CONFIRM),
            ) { Text(stringResource(R.string.backup_continue)) }
        },
        dismissButton = {
            TextButton(onClick = { onAction(BackupAction.OnPasswordDismiss) }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun VisibilityToggle(visible: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = stringResource(if (visible) R.string.backup_password_hide else R.string.backup_password_show),
        )
    }
}

@Preview
@Composable
private fun PasswordDialogPreview() {
    BpLogTheme(dynamicColor = false) {
        PasswordDialog(
            state = PasswordDialogState(
                purpose = PasswordPurpose.SAVE,
                password = "short",
                repeat = "shorter",
                errors = listOf(BackupPasswordError.TooShort(8), BackupPasswordError.Differ),
            ),
            onAction = {},
        )
    }
}
