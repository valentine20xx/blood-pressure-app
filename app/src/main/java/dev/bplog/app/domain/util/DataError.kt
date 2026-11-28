package dev.bplog.app.domain.util

/** Errors from data access. The app is offline-only, so there are only local errors. */
sealed interface DataError : Error {
    enum class Local : DataError {
        DISK_FULL,
        NOT_FOUND,
        UNKNOWN,
    }
}
