package dev.bplog.app.domain.backup

/** A backup password that can't be used (specs/003-data-backup data-model.md "BackupPassword"). */
sealed interface BackupPasswordError {
    data class TooShort(val min: Int) : BackupPasswordError
    data object Differ : BackupPasswordError
}

/** Rules for the password that protects a backup (FR-016): at least 8 characters, entered twice. */
object BackupPasswordRules {
    const val MIN_LENGTH = 8

    fun validate(password: CharArray, repeat: CharArray): List<BackupPasswordError> = buildList {
        if (password.size < MIN_LENGTH) add(BackupPasswordError.TooShort(MIN_LENGTH))
        if (!password.contentEquals(repeat)) add(BackupPasswordError.Differ)
    }
}
