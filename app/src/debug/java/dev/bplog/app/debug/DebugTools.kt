package dev.bplog.app.debug

import dev.bplog.app.AppContainer
import dev.bplog.app.data.db.ReadingEntity
import java.time.Duration
import java.time.ZoneId
import kotlin.random.Random

/** Debug-build tools: sample data for manual testing (quickstart.md) and performance checks. */
object DebugTools {

    val items: List<DebugItem> = listOf(
        DebugItem("Seed sample data (20 readings)") { seed(it, count = 20, spanDays = 60) },
        DebugItem("Seed 10,000 readings") { seed(it, count = 10_000, spanDays = 5_000) },
    )

    /**
     * Inserts [count] plausible readings spread evenly over the last [spanDays] days, with a fixed
     * random seed so runs are repeatable. Values stay inside the validation ranges.
     */
    suspend fun seed(container: AppContainer, count: Int, spanDays: Long) {
        val random = Random(42)
        val now = container.clock()
        val zone = ZoneId.systemDefault().id
        val step = Duration.ofDays(spanDays).toMillis() / count
        val readings = (0 until count).map { i ->
            val at = now.toEpochMilli() - (count - i) * step
            val systolic = random.nextInt(105, 165)
            val diastolic = (systolic - random.nextInt(35, 55)).coerceIn(60, 105)
            ReadingEntity(
                systolic = systolic,
                diastolic = diastolic,
                pulse = if (random.nextInt(4) == 0) null else random.nextInt(55, 95),
                measuredAt = at,
                zoneId = zone,
                arm = listOf(null, "LEFT", "RIGHT").random(random),
                position = listOf(null, "SITTING", "STANDING", "LYING").random(random),
                note = if (random.nextInt(10) == 0) "sample note" else null,
                createdAt = at,
                updatedAt = at,
            )
        }
        container.database.readingDao().insertAll(readings)
    }
}
