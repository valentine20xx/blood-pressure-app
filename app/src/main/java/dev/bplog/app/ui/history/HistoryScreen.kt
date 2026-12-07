package dev.bplog.app.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.BpLogApplication
import dev.bplog.app.R
import dev.bplog.app.debug.DebugTools
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.TestTags
import dev.bplog.app.ui.components.CategoryChip
import dev.bplog.app.ui.components.ConfirmDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import dev.bplog.app.ui.util.UiText
import kotlinx.coroutines.launch

/**
 * Start screen: readings newest first, with edit, delete and undo (contracts/ui-navigation.md).
 * Holds the ViewModel, shows snackbars and navigates; [HistoryScreen] only renders.
 */
@Composable
fun HistoryRoot(
    onAddReading: () -> Unit,
    onEditReading: (Long) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onOpenReport: () -> Unit = {},
    showSavedMessage: Boolean,
    onSavedMessageShown: () -> Unit,
    /** Id of a reading deleted from the edit screen, to delete here with "Undo"; null if none. */
    pendingDeleteId: Long?,
    onPendingDeleteHandled: () -> Unit,
    /** Called once the readings or the empty message are shown (feature 005, research S7). */
    onContentReady: () -> Unit = {},
    viewModel: HistoryViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) onContentReady()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Results handed back by the edit screen through the back stack.
    val savedMessage = stringResource(R.string.reading_saved)
    LaunchedEffect(showSavedMessage) {
        if (showSavedMessage) {
            onSavedMessageShown()
            // Launched outside this effect so clearing the flag doesn't cancel the snackbar.
            scope.launch { snackbarHostState.showSnackbar(savedMessage) }
        }
    }
    LaunchedEffect(pendingDeleteId) {
        if (pendingDeleteId != null) {
            onPendingDeleteHandled()
            viewModel.onAction(HistoryAction.DeleteReading(pendingDeleteId))
        }
    }

    val deletedMessage = stringResource(R.string.reading_deleted)
    val undoLabel = stringResource(R.string.action_undo)
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is HistoryEvent.ReadingDeleted -> scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = deletedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long,
                )
                viewModel.onAction(
                    if (result == SnackbarResult.ActionPerformed) {
                        HistoryAction.OnUndoClick(event.id)
                    } else {
                        HistoryAction.OnUndoTimeout(event.id)
                    },
                )
            }
        }
    }

    HistoryScreen(
        state = state,
        snackbarHostState = snackbarHostState,
//        debugItems = DebugTools.items.map { it.label },
        onAction = { action ->
            when (action) {
                HistoryAction.OnAddClick -> onAddReading()
                is HistoryAction.OnReadingClick -> onEditReading(action.id)
                HistoryAction.OnAboutClick -> onOpenAbout()
                HistoryAction.OnExportClick -> onOpenExport()
                HistoryAction.OnBackupClick -> onOpenBackup()
                HistoryAction.OnReportClick -> onOpenReport()
                is HistoryAction.OnDebugItemClick -> {
                    val container = (context.applicationContext as BpLogApplication).container
                    scope.launch { DebugTools.items[action.index].run(container) }
                }
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryState,
    onAction: (HistoryAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Labels of debug-build menu items; always empty in release builds. */
    debugItems: List<String> = emptyList(),
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title), modifier = Modifier.semantics { heading() }) },
                actions = {
                    IconButton(onClick = { onAction(HistoryAction.OnMenuClick) }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = state.isMenuOpen, onDismissRequest = { onAction(HistoryAction.OnMenuDismiss) }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_title)) },
                            onClick = { onAction(HistoryAction.OnExportClick) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_menu)) },
                            onClick = { onAction(HistoryAction.OnReportClick) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_menu)) },
                            onClick = { onAction(HistoryAction.OnBackupClick) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.about_title)) },
                            onClick = { onAction(HistoryAction.OnAboutClick) },
                        )
                        debugItems.forEachIndexed { index, label ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { onAction(HistoryAction.OnDebugItemClick(index)) },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAction(HistoryAction.OnAddClick) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_reading)) },
                modifier = Modifier.testTag(TestTags.ADD_READING),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            state.isLoading -> Unit
            state.isEmpty -> EmptyHistory(Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .testTag(TestTags.HISTORY_LIST),
                // Room under the FAB so the last row stays reachable.
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item(key = "disclaimer") { DisclaimerHeader(onLearnMore = { onAction(HistoryAction.OnAboutClick) }) }
                items(state.items, key = { it.id }) { item ->
                    ReadingRow(
                        item = item,
                        onClick = { onAction(HistoryAction.OnReadingClick(item.id)) },
                        onDelete = { onAction(HistoryAction.OnDeleteClick(item.id)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (state.confirmDeleteId != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_reading_confirm_title),
            message = stringResource(R.string.delete_reading_confirm_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { onAction(HistoryAction.OnDeleteConfirm) },
            onDismiss = { onAction(HistoryAction.OnDeleteDismiss) },
        )
    }
}

@Composable
private fun DisclaimerHeader(onLearnMore: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.category_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onLearnMore) { Text(stringResource(R.string.learn_more)) }
    }
}

@Composable
private fun ReadingRow(item: HistoryItemUi, onClick: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TestTags.HISTORY_ROW),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.edit_reading_action), onClick = onClick)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.dateLabel.asString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReadingValues(item)
            item.pulse?.let { pulse ->
                Text(text = stringResource(R.string.reading_pulse, pulse), style = MaterialTheme.typography.bodyLarge)
            }
            item.category?.let { CategoryChip(it) }
            if (item.hasPhoto) PhotoLabel()
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .padding(end = 4.dp)
                .testTag(TestTags.DELETE_READING),
        ) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.delete_reading_from, item.dateText),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The values area (contracts/ui-navigation.md "History", feature 002): "128/82 mmHg", a partial
 * "128/– mmHg", and "Values not entered" in text whenever a value is missing (FR-012).
 */
@Composable
private fun ReadingValues(item: HistoryItemUi) {
    val systolic = item.systolic
    val diastolic = item.diastolic
    val (text, description) = when {
        systolic != null && diastolic != null ->
            stringResource(R.string.reading_values, systolic, diastolic) to
                stringResource(R.string.reading_values_description, systolic, diastolic)
        systolic != null ->
            stringResource(R.string.reading_systolic_only, systolic) to
                stringResource(R.string.reading_systolic_only_description, systolic)
        diastolic != null ->
            stringResource(R.string.reading_diastolic_only, diastolic) to
                stringResource(R.string.reading_diastolic_only_description, diastolic)
        else -> null to null
    }
    if (text != null && description != null) {
        Text(
            text = text,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
    if (!item.hasValues) {
        Text(
            text = stringResource(R.string.values_not_entered),
            style = if (text == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Camera icon plus the word "Photo", so the photo is not shown by an icon alone. */
@Composable
private fun PhotoLabel() {
    val description = stringResource(R.string.reading_has_photo_description)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Icon(
            Icons.Outlined.PhotoCamera,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.photo_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(R.string.history_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.history_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HistoryScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        HistoryScreen(
            state = HistoryState(
                items = listOf(
                    previewItem(5, "Nov 30, 2026, 9:10 PM", null, null, null, null, hasPhoto = true),
                    previewItem(4, "Nov 30, 2026, 7:30 AM", 131, null, null, null, hasPhoto = true),
                    previewItem(3, "Nov 28, 2026, 7:42 AM", 118, 76, 64, BpCategory.Optimal),
                    previewItem(2, "Nov 27, 2026, 9:05 PM", 142, 88, 72, BpCategory.IsolatedSystolic(1)),
                    previewItem(1, "Nov 27, 2026, 7:30 AM", 128, 82, null, BpCategory.Normal),
                ),
                isLoading = false,
            ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HistoryScreenEmptyPreview() {
    BpLogTheme(dynamicColor = false) {
        HistoryScreen(state = HistoryState(isLoading = false), onAction = {})
    }
}

private fun previewItem(
    id: Long,
    date: String,
    s: Int?,
    d: Int?,
    pulse: Int?,
    category: BpCategory?,
    hasPhoto: Boolean = false,
) = HistoryItemUi(id, date, UiText.DynamicString(date), s, d, pulse, category, recordedInOtherZone = false, hasPhoto = hasPhoto)
