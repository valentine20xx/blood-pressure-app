package dev.bplog.app.ui.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.components.PastDatePickerDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val CSV_MIME_TYPE = "text/csv"

/**
 * Export readings to CSV (user story 4). Holds the ViewModel and talks to the system screens:
 * "save as" (Storage Access Framework) and the share sheet. [ExportScreen] only renders.
 */
@Composable
fun ExportRoot(
    onBack: () -> Unit,
    viewModel: ExportViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) { uri ->
        viewModel.onAction(ExportAction.OnSaveLocationChosen(uri?.toString()))
    }
    val shareTitle = stringResource(R.string.export_share_title)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ExportEvent.ChooseSaveLocation -> saveLauncher.launch(event.fileName)
            is ExportEvent.Share -> context.startShareSheet(event.uri, shareTitle)
            is ExportEvent.ShowMessage -> scope.launch { snackbarHostState.showSnackbar(event.message.asString(context)) }
        }
    }

    ExportScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                ExportAction.OnBackClick -> onBack()
                else -> viewModel.onAction(action)
            }
        },
    )
}

/** Opens the system share sheet; the chosen app gets read access to this one file only. */
private fun Context.startShareSheet(uri: String, title: String) {
    val fileUri = uri.toUri()
    val send = Intent(Intent.ACTION_SEND).apply {
        type = CSV_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, fileUri)
        clipData = ClipData.newRawUri(null, fileUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, title))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(
    state: ExportState,
    onAction: (ExportAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ExportAction.OnBackClick) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.export_intro), style = MaterialTheme.typography.bodyLarge)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(stringResource(R.string.export_from), state.fromText) { onAction(ExportAction.OnFromClick) }
                DateField(stringResource(R.string.export_to), state.toText) { onAction(ExportAction.OnToClick) }
            }

            val rangeError = state.rangeError?.asString()
            if (rangeError != null) {
                Text(
                    text = rangeError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { error(rangeError) },
                )
            } else if (!state.isLoading) {
                Text(
                    text = state.countText.asString(),
                    style = MaterialTheme.typography.titleMedium,
                    // Announced when the range changes.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Text(
                    text = stringResource(R.string.export_file_name, state.fileName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = { onAction(ExportAction.OnSaveClick) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Text(stringResource(R.string.export_save), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = { onAction(ExportAction.OnShareClick) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.export_share), modifier = Modifier.padding(start = 8.dp))
            }

            Text(
                text = stringResource(R.string.export_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val today = remember { LocalDate.now() }
    if (state.showFromPicker) {
        PastDatePickerDialog(
            initial = state.from,
            today = today,
            onConfirm = { onAction(ExportAction.OnFromPicked(it)) },
            onDismiss = { onAction(ExportAction.OnPickerDismiss) },
        )
    }
    if (state.showToPicker) {
        PastDatePickerDialog(
            initial = state.to,
            today = today,
            onConfirm = { onAction(ExportAction.OnToPicked(it)) },
            onDismiss = { onAction(ExportAction.OnPickerDismiss) },
        )
    }
}

@Composable
private fun DateField(label: String, value: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        // The button says which date it is, not just the value.
        val description = stringResource(R.string.label_value, label, value)
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = description },
        ) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null)
            Text(value, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExportScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        ExportScreen(
            state = ExportState(
                from = LocalDate.of(2026, 10, 29),
                to = LocalDate.of(2026, 11, 28),
                readingCount = 24,
                isLoading = false,
            ),
            onAction = {},
        )
    }
}
