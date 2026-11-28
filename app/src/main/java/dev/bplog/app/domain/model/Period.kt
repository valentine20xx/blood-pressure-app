package dev.bplog.app.domain.model

import java.time.Duration

/** Summary periods (data-model.md "Period"). "Last N days" means measuredAt ≥ now − N × 24 h. */
enum class Period(val length: Duration?) {
    LAST_7_DAYS(Duration.ofDays(7)),
    LAST_30_DAYS(Duration.ofDays(30)),
    LAST_90_DAYS(Duration.ofDays(90)),
    ALL_TIME(null),
}
