package dev.bplog.app.ui.about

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bplog.app.R
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.ui.AppViewModelFactory
import dev.bplog.app.ui.components.CategoryChip
import dev.bplog.app.ui.components.ConfirmDialog
import dev.bplog.app.ui.theme.BpLogTheme
import dev.bplog.app.ui.util.ObserveAsEvents
import kotlinx.coroutines.launch

/**
 * ESH 2023 category table, "not a diagnosis" text, home-reading threshold, privacy note and
 * "Delete all data" with two confirmations (spec FR-010, FR-011; contracts/ui-navigation.md).
 */
@Composable
fun AboutRoot(
    onBack: () -> Unit,
    onDataDeleted: () -> Unit,
    viewModel: AboutViewModel = viewModel(factory = AppViewModelFactory.Default),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            AboutEvent.DataDeleted -> onDataDeleted()
            is AboutEvent.ShowError -> scope.launch { snackbarHostState.showSnackbar(event.message.asString(context)) }
        }
    }
    AboutScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = { action ->
            when (action) {
                AboutAction.OnBackClick -> onBack()
                else -> viewModel.onAction(action)
            }
        },
    )
}

private data class CategoryRow(val category: BpCategory, val rangeRes: Int)

private val categoryRows = listOf(
    CategoryRow(BpCategory.Optimal, R.string.about_range_optimal),
    CategoryRow(BpCategory.Normal, R.string.about_range_normal),
    CategoryRow(BpCategory.HighNormal, R.string.about_range_high_normal),
    CategoryRow(BpCategory.Grade1, R.string.about_range_grade_1),
    CategoryRow(BpCategory.Grade2, R.string.about_range_grade_2),
    CategoryRow(BpCategory.Grade3, R.string.about_range_grade_3),
    CategoryRow(BpCategory.IsolatedSystolic(1), R.string.about_range_isolated_systolic),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    state: AboutState,
    onAction: (AboutAction) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { onAction(AboutAction.OnBackClick) }) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading(stringResource(R.string.about_categories_heading))
            Body(stringResource(R.string.about_categories_intro))
            categoryRows.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CategoryChip(row.category)
                    Body(stringResource(row.rangeRes))
                }
            }
            Body(stringResource(R.string.about_higher_band))
            Body(stringResource(R.string.about_home_threshold))
            Body(stringResource(R.string.about_not_a_diagnosis))

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Heading(stringResource(R.string.about_data_heading))
            Body(stringResource(R.string.about_data_body))
            OutlinedButton(
                onClick = { onAction(AboutAction.OnDeleteAllClick) },
                enabled = !state.isDeleting,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.delete_all_data)) }
        }
    }

    when (state.deleteAllStep) {
        DeleteAllStep.NONE -> Unit
        DeleteAllStep.FIRST -> ConfirmDialog(
            title = stringResource(R.string.delete_all_confirm1_title),
            message = stringResource(R.string.delete_all_confirm1_message),
            confirmLabel = stringResource(R.string.action_continue),
            onConfirm = { onAction(AboutAction.OnContinueClick) },
            onDismiss = { onAction(AboutAction.OnDialogDismiss) },
        )
        DeleteAllStep.FINAL -> ConfirmDialog(
            title = stringResource(R.string.delete_all_confirm2_title),
            message = stringResource(R.string.delete_all_confirm2_message),
            confirmLabel = stringResource(R.string.delete_all_confirm2_action),
            onConfirm = { onAction(AboutAction.OnConfirmDeleteAllClick) },
            onDismiss = { onAction(AboutAction.OnDialogDismiss) },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Body(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium)
}

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun AboutScreenPreview() {
    BpLogTheme(dynamicColor = false) {
        AboutScreen(state = AboutState(), onAction = {})
    }
}
