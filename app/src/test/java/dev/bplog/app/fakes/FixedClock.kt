package dev.bplog.app.fakes

import java.time.Instant
import java.time.ZoneId

/** A settable clock and zone for tests. */
class FixedClock(
    var now: Instant = Instant.parse("2026-11-28T08:30:00Z"),
    var zone: ZoneId = ZoneId.of("Europe/Berlin"),
) {
    val clock: () -> Instant = { now }
    val zoneProvider: () -> ZoneId = { zone }
}
