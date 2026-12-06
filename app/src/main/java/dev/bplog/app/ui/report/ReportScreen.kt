package dev.bplog.app.ui.report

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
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
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.components.PastDatePickerDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val PDF_MIME_TYPE = "application/pdf"

/**
 * The PDF report (specs/004-pdf-report user story 1). Holds the ViewModel and talks to the
 * system screens: "save as" (Storage Access Framework) and the share sheet. [ReportScreen] only
 * renders.
 */
@Composable
fun ReportRoot(
    onBack: () -> Unit,
    viewModel: ReportViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_MIME_TYPE)) { uri ->
        viewModel.onAction(ReportAction.OnSaveLocationChosen(uri?.toString()))
    }
    val shareTitle = stringResource(R.string.report_share_title)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ReportEvent.ChooseSaveLocation -> saveLauncher.launch(event.fileName)
            is ReportEvent.Share -> context.startShareSheet(event.uri, shareTitle)
            is ReportEvent.ShowMessage -> scope.launch { snackbarHostState.showSnackbar(event.message.asString(context)) }
        }
    }

    ReportScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                ReportAction.OnBackClick -> onBack()
                else -> viewModel.onAction(action)
            }
        },
    )
}

/** Opens the system share sheet; the chosen app gets read access to this one file only. */
private fun Context.startShareSheet(uri: String, title: String) {
    val fileUri = uri.toUri()
    val send = Intent(Intent.ACTION_SEND).apply {
        type = PDF_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, fileUri)
        clipData = ClipData.newRawUri(null, fileUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, title))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    state: ReportState,
    onAction: (ReportAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.report_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ReportAction.OnBackClick) }) {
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
            Text(stringResource(R.string.report_intro), style = MaterialTheme.typography.bodyLarge)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(stringResource(R.string.export_from), state.fromText) { onAction(ReportAction.OnFromClick) }
                DateField(stringResource(R.string.export_to), state.toText) { onAction(ReportAction.OnToClick) }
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
                    text = if (state.readingCount > 0) state.countText.asString() else stringResource(R.string.report_nothing),
                    style = MaterialTheme.typography.titleMedium,
                    // Announced when the range changes.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Text(
                text = stringResource(R.string.report_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = { onAction(ReportAction.OnSaveClick) },
                enabled = state.canCreate,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(TestTags.REPORT_SAVE),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Text(stringResource(R.string.report_save), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = { onAction(ReportAction.OnShareClick) },
                enabled = state.canCreate,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(TestTags.REPORT_SHARE),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.report_share), modifier = Modifier.padding(start = 8.dp))
            }

            state.progress?.let { progress -> ProgressSection(progress, onCancel = { onAction(ReportAction.OnCancelClick) }) }
        }
    }

    val today = remember { LocalDate.now() }
    if (state.showFromPicker) {
        PastDatePickerDialog(
            initial = state.from,
            today = today,
            onConfirm = { onAction(ReportAction.OnFromPicked(it)) },
            onDismiss = { onAction(ReportAction.OnPickerDismiss) },
        )
    }
    if (state.showToPicker) {
        PastDatePickerDialog(
            initial = state.to,
            today = today,
            onConfirm = { onAction(ReportAction.OnToPicked(it)) },
            onDismiss = { onAction(ReportAction.OnPickerDismiss) },
        )
    }
}

/** "Creating report… page n of m", announced politely, with a Cancel button. */
@Composable
private fun ProgressSection(progress: ReportProgress, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val text = if (progress.of > 0) {
            stringResource(R.string.report_progress, progress.page, progress.of)
        } else {
            stringResource(R.string.report_progress_start)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (progress.of > 0) {
            LinearProgressIndicator(
                progress = { progress.page.toFloat() / progress.of },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.report_cancel))
        }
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
private fun ReportScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        ReportScreen(
            state = ReportState(
                from = LocalDate.of(2026, 3, 2),
                to = LocalDate.of(2026, 11, 28),
                readingCount = 24,
                isLoading = false,
                progress = ReportProgress(3, 7),
            ),
            onAction = {},
        )
    }
}
