package dev.bplog.app.domain.model

/**
 * The file name of a stored photo of the monitor display (specs/002-reading-photo
 * data-model.md "Reading photo"). Only "<lower-case uuid>.jpg" is accepted, so a value read
 * from the database can never point outside the photo folder (research P4).
 */
@JvmInline
value class PhotoRef(val fileName: String) {
    init {
        require(PATTERN.matches(fileName)) { "Not a photo file name: $fileName" }
    }

    companion object {
        private val PATTERN = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$")

        /** The photo for a stored name, or null when there is none or it is malformed. */
        fun parse(fileName: String?): PhotoRef? =
            fileName?.takeIf { PATTERN.matches(it) }?.let(::PhotoRef)
    }
}
