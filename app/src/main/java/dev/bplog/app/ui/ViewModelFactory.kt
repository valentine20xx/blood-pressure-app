package dev.bplog.app.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import dev.bplog.app.AppContainer
import dev.bplog.app.BpLogApplication
import dev.bplog.app.ui.about.AboutViewModel
import dev.bplog.app.ui.backup.BackupViewModel
import dev.bplog.app.ui.camera.CapturePhotoViewModel
import dev.bplog.app.ui.entry.EditReadingViewModel
import dev.bplog.app.ui.export.ExportViewModel
import dev.bplog.app.ui.history.HistoryViewModel
import dev.bplog.app.ui.navigation.EditReadingRoute
import dev.bplog.app.ui.reminders.RemindersViewModel
import dev.bplog.app.ui.report.ReportViewModel
import dev.bplog.app.ui.report.reportLabels
import dev.bplog.app.ui.summary.SummaryViewModel

/** The app's dependency container, reachable from ViewModel creation extras. */
fun CreationExtras.appContainer(): AppContainer =
    (this[APPLICATION_KEY] as BpLogApplication).container

/** Creates every ViewModel from the hand-wired [AppContainer] (research R2). */
object AppViewModelFactory {
    val Default = viewModelFactory {
        initializer {
            val c = appContainer()
            HistoryViewModel(c.readingDataSource, c.zone, c.photoStore)
        }
        initializer {
            val c = appContainer()
            val handle = createSavedStateHandle()
            val route = handle.toRoute<EditReadingRoute>()
            EditReadingViewModel(handle, route.readingId, c.readingDataSource, c.clock, c.zone, c.photoStore, c.appScope)
        }
        initializer {
            val c = appContainer()
            SummaryViewModel(c.readingDataSource, c.clock, c.zone)
        }
        initializer {
            CapturePhotoViewModel(appContainer().photoStore)
        }
        initializer {
            val c = appContainer()
            BackupViewModel(c.backupRepository, c.clock, c.zone)
        }
        initializer {
            AboutViewModel(appContainer().dataWiper)
        }
        initializer {
            val c = appContainer()
            RemindersViewModel(c.reminderDataSource, c.reminderScheduler)
        }
        initializer {
            val c = appContainer()
            ExportViewModel(c.readingDataSource, c.exportFileStore, c.clock, c.zone)
        }
        initializer {
            val c = appContainer()
            val app = this[APPLICATION_KEY]!!
            ReportViewModel(c.readingDataSource, c.reportExporter, { reportLabels(app) }, c.clock, c.zone)
        }
    }
}
