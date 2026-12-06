package dev.bplog.app.ui.backup

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.domain.backup.BackupCounts
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import dev.bplog.app.ui.util.UiText

private const val BACKUP_MIME_TYPE = "application/octet-stream"

/**
 * Back up & restore (specs/003-data-backup contracts/ui-navigation.md). Owns the system
 * "save as" screen and the share sheet; [BackupScreen] only renders.
 */
@Composable
fun BackupRoot(
    onBack: () -> Unit,
    viewModel: BackupViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.backup_share_title)
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { uri ->
        viewModel.onAction(BackupAction.OnDestinationPicked(uri?.toString()))
    }
    // Any file: providers often don't know the .bplog type, and the header check decides (B7).
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onAction(BackupAction.OnBackupPicked(uri?.toString()))
    }
    // Restored reminders that are on need notifications (FR-012); asked only if missing.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BackupEvent.PickDestination -> saveLauncher.launch(event.fileName)
            is BackupEvent.Share -> {
                val uri = event.uri.toUri()
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = BACKUP_MIME_TYPE
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(null, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, shareTitle))
            }
            BackupEvent.PickBackup -> openLauncher.launch(arrayOf("*/*"))
            BackupEvent.RequestNotificationPermission -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    BackupScreen(
        state = state,
        onAction = { action ->
            when (action) {
                BackupAction.OnBackClick -> onBack()
                else -> viewModel.onAction(action)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(state: BackupState, onAction: (BackupAction) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { onAction(BackupAction.OnBackClick) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BackupCard(state, onAction)
            RestoreCard(enabled = !state.isWorking, onAction = onAction)
            Status(state)
        }
    }

    state.passwordDialog?.let { PasswordDialog(it, onAction) }
    state.restorePassword?.let { RestorePasswordDialog(it, onAction) }
    state.confirm?.let { RestoreConfirmDialog(it, onAction) }
}

@Composable
private fun BackupCard(state: BackupState, onAction: (BackupAction) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.backup_card_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.backup_card_text), style = MaterialTheme.typography.bodyMedium)
            if (state.nothingToBackUp) {
                Text(
                    stringResource(R.string.backup_nothing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = { onAction(BackupAction.OnBackUpClick) },
                enabled = state.canBackUp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(TestTags.BACKUP_SAVE),
            ) { Text(stringResource(R.string.backup_save)) }
            OutlinedButton(
                onClick = { onAction(BackupAction.OnShareClick) },
                enabled = state.canBackUp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(TestTags.BACKUP_SHARE),
            ) { Text(stringResource(R.string.backup_share)) }
        }
    }
}

@Composable
private fun RestoreCard(enabled: Boolean, onAction: (BackupAction) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.restore_card_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.restore_card_text), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { onAction(BackupAction.OnRestoreClick) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(TestTags.RESTORE),
            ) { Text(stringResource(R.string.restore_button)) }
        }
    }
}

/** Progress while working, then the result or the error. Announced politely to screen readers. */
@Composable
private fun Status(state: BackupState) {
    val progress = state.progress
    when {
        progress != null -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            val text = when {
                progress.kind == ProgressKind.CHECK -> stringResource(R.string.restore_checking)
                progress.kind == ProgressKind.RESTORE -> stringResource(R.string.restore_restoring)
                progress.total == 0 -> stringResource(R.string.backup_preparing)
                else -> stringResource(R.string.backup_progress_photos, progress.done, progress.total)
            }
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (progress.total == 0) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(
                    progress = { progress.done.toFloat() / progress.total },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        state.result != null -> Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(state.result.message.asString(), style = MaterialTheme.typography.bodyLarge)
                state.result.missingPhotos?.let { Text(it.asString(), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        state.error != null -> Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                state.error.asString(),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun BackupScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        BackupScreen(
            state = BackupState(
                counts = BackupCounts(25, 5, 2),
                progress = BackupProgress(3, 5),
            ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun BackupScreenResultPreview() {
    BpLogTheme(dynamicColor = false) {
        BackupScreen(
            state = BackupState(
                counts = BackupCounts(25, 5, 2),
                result = BackupResultUi(UiText.DynamicString("Backup saved: 25 readings, 5 photos, 2 reminders"), null),
            ),
            onAction = {},
        )
    }
}
