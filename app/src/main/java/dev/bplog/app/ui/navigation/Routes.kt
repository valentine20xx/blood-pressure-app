package dev.bplog.app.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe routes, contracts/ui-navigation.md "Screens and routes".

@Serializable
data object HistoryRoute

/** [readingId] null means a new reading. */
@Serializable
data class EditReadingRoute(val readingId: Long? = null)

@Serializable
data object SummaryRoute

@Serializable
data object ExportRoute

@Serializable
data object RemindersRoute

@Serializable
data object AboutRoute

/** In-app camera; returns the stored photo to the edit form (specs/002-reading-photo P11). */
@Serializable
data object CapturePhotoRoute

/** Back up & restore (specs/003-data-backup contracts/ui-navigation.md). */
@Serializable
data object BackupRoute

/** PDF report (specs/004-pdf-report contracts/ui-navigation.md). */
@Serializable
data object ReportRoute
