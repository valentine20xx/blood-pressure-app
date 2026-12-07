package dev.bplog.app.domain

/**
 * When the splash screen hides (feature 005, research S6, data-model.md "SplashPolicy").
 *
 * All times are milliseconds on one monotonic clock. The splash stays at least
 * [MIN_VISIBLE_MS] and until the first screen is ready, keeps the app name on screen at least
 * [NAME_MIN_VISIBLE_MS] once it appears, starts to fade out no later than
 * [HIDE_DEADLINE_MS] after the origin, and the [FADE_OUT_MS] fade ends by 2 s.
 */
object SplashPolicy {
    const val MIN_VISIBLE_MS = 1_000L
    const val HIDE_DEADLINE_MS = 1_750L
    const val FADE_OUT_MS = 250L
    const val NAME_FADE_IN_MS = 150L
    const val NAME_MIN_VISIBLE_MS = 500L
    const val PROCESS_ORIGIN_WINDOW_MS = 1_750L

    /**
     * The moment the user first saw a splash. On a cold start the system splash appears when the
     * process starts, before the activity exists, so that is the origin; otherwise (the app
     * reopened while its process lived on, or a process started long before, e.g. by a test or a
     * broadcast) it is the activity's creation.
     */
    fun origin(firstActivityInProcess: Boolean, processStartMs: Long, activityCreatedMs: Long): Long {
        val sinceProcessStart = activityCreatedMs - processStartMs
        return if (firstActivityInProcess && sinceProcessStart in 0..PROCESS_ORIGIN_WINDOW_MS) {
            processStartMs
        } else {
            activityCreatedMs
        }
    }

    /**
     * When the splash starts to fade out. [readyAtMs] is null while the first screen is loading,
     * [nameShownAtMs] while the overlay with the name has not appeared yet. The system splash shows
     * only the mark, and on a slow start it can use up most of the minimum, so the name gets its
     * own minimum (within the deadline).
     */
    fun hideAt(originMs: Long, readyAtMs: Long?, nameShownAtMs: Long?): Long {
        val earliest = maxOf(
            originMs + MIN_VISIBLE_MS,
            readyAtMs ?: Long.MAX_VALUE,
            nameShownAtMs?.plus(NAME_MIN_VISIBLE_MS) ?: Long.MAX_VALUE,
        )
        return minOf(earliest, originMs + HIDE_DEADLINE_MS)
    }
}
