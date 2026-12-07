package dev.bplog.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.bplog.app.R
import dev.bplog.app.ui.about.AboutRoot
import dev.bplog.app.ui.backup.BackupRoot
import dev.bplog.app.ui.camera.CapturePhotoRoot
import dev.bplog.app.ui.entry.EditReadingRoot
import dev.bplog.app.ui.export.ExportRoot
import dev.bplog.app.ui.report.ReportRoot
import dev.bplog.app.ui.history.HistoryRoot
import dev.bplog.app.ui.reminders.RemindersRoot
import dev.bplog.app.ui.summary.SummaryRoot
import kotlin.reflect.KClass

private const val KEY_READING_SAVED = "reading_saved"
private const val KEY_DELETE_READING_ID = "delete_reading_id"

/** File name of a photo the camera screen hands back to the edit form (research P11). */
private const val KEY_CAPTURED_PHOTO = "captured_photo"

/** A bottom-bar destination (contracts/ui-navigation.md). */
private data class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val label: Int,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(HistoryRoute, HistoryRoute::class, R.string.nav_history, Icons.Filled.History),
    TopLevelDestination(SummaryRoute, SummaryRoute::class, R.string.nav_summary, Icons.AutoMirrored.Filled.ShowChart),
    TopLevelDestination(RemindersRoute, RemindersRoute::class, R.string.nav_reminders, Icons.Filled.Notifications),
)

private fun NavDestination?.isTopLevel(): Boolean =
    this != null && topLevelDestinations.any { d -> hierarchy.any { it.hasRoute(d.routeClass) } }

/**
 * App navigation. History is the start destination; the bottom bar shows on top-level screens.
 * When [openAddReading] is true (a reminder notification was tapped), the add-reading form opens
 * on top of History, so Back leads to History (contracts/ui-navigation.md "Reminder entry point").
 * [onFirstContentReady] is called when the first screen shows its content, so the splash can
 * end (feature 005, research S7); it may be called more than once.
 */
@Composable
fun BpLogNavHost(
    openAddReading: Boolean = false,
    onOpenAddReadingHandled: () -> Unit = {},
    onFirstContentReady: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        // Each screen's own Scaffold handles the system bars; this one only adds the bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentDestination.isTopLevel()) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(stringResource(destination.label)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HistoryRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<HistoryRoute> { entry ->
                val handle = entry.savedStateHandle
                val saved by handle.getStateFlow(KEY_READING_SAVED, false).collectAsStateWithLifecycle()
                val deleteId by handle.getStateFlow<Long?>(KEY_DELETE_READING_ID, null).collectAsStateWithLifecycle()
                HistoryRoot(
                    onAddReading = dropUnlessResumed {
                        navController.navigate(EditReadingRoute()) { launchSingleTop = true }
                    },
                    // dropUnlessResumed takes no argument, so the same guard is written out here.
                    onEditReading = { id ->
                        if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            navController.navigate(EditReadingRoute(id)) { launchSingleTop = true }
                        }
                    },
                    onOpenAbout = dropUnlessResumed {
                        navController.navigate(AboutRoute) { launchSingleTop = true }
                    },
                    onOpenExport = dropUnlessResumed {
                        navController.navigate(ExportRoute) { launchSingleTop = true }
                    },
                    onOpenBackup = dropUnlessResumed {
                        navController.navigate(BackupRoute) { launchSingleTop = true }
                    },
                    onOpenReport = dropUnlessResumed {
                        navController.navigate(ReportRoute) { launchSingleTop = true }
                    },
                    showSavedMessage = saved,
                    onSavedMessageShown = { handle[KEY_READING_SAVED] = false },
                    pendingDeleteId = deleteId,
                    onPendingDeleteHandled = { handle[KEY_DELETE_READING_ID] = null },
                    onContentReady = onFirstContentReady,
                )
            }
            composable<SummaryRoute> {
                SummaryRoot(
                    onOpenExport = dropUnlessResumed {
                        navController.navigate(ExportRoute) { launchSingleTop = true }
                    },
                )
            }
            composable<RemindersRoute> {
                RemindersRoot()
            }
            composable<BackupRoute> {
                BackupRoot(onBack = dropUnlessResumed { navController.popBackStack() })
            }
            composable<ExportRoute> {
                ExportRoot(onBack = dropUnlessResumed { navController.popBackStack() })
            }
            composable<ReportRoute> {
                ReportRoot(onBack = dropUnlessResumed { navController.popBackStack() })
            }
            composable<EditReadingRoute> { entry ->
                val captured by entry.savedStateHandle.getStateFlow<String?>(KEY_CAPTURED_PHOTO, null)
                    .collectAsStateWithLifecycle()
                EditReadingRoot(
                    onSaved = {
                        navController.previousBackStackEntry?.savedStateHandle?.set(KEY_READING_SAVED, true)
                        navController.popBackStack()
                    },
                    onBack = dropUnlessResumed { navController.popBackStack() },
                    onDeleteRequested = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(KEY_DELETE_READING_ID, id)
                        navController.popBackStack()
                    },
                    // Not dropUnlessResumed: a permission result can arrive before the form is resumed.
                    onTakePhoto = { navController.navigate(CapturePhotoRoute) { launchSingleTop = true } },
                    capturedPhoto = captured,
                    onCapturedPhotoHandled = { entry.savedStateHandle[KEY_CAPTURED_PHOTO] = null },
                    onContentReady = onFirstContentReady,
                )
            }
            composable<CapturePhotoRoute> {
                CapturePhotoRoot(
                    onCaptured = { photo ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(KEY_CAPTURED_PHOTO, photo.fileName)
                        navController.popBackStack()
                    },
                    onClose = dropUnlessResumed { navController.popBackStack() },
                )
            }
            composable<AboutRoute> {
                AboutRoot(
                    onBack = dropUnlessResumed { navController.popBackStack() },
                    onDataDeleted = { navController.popBackStack(HistoryRoute, inclusive = false) },
                )
            }
        }

        LaunchedEffect(openAddReading) {
            if (openAddReading) {
                navController.navigate(EditReadingRoute()) {
                    popUpTo(HistoryRoute)
                    launchSingleTop = true
                }
                onOpenAddReadingHandled()
            }
        }
    }
}
