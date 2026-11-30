package dev.bplog.app.debug

import dev.bplog.app.AppContainer
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.graphics.createBitmap
import dev.bplog.app.data.db.ReadingEntity
import dev.bplog.app.domain.model.Reading
import dev.bplog.app.domain.util.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.ZoneId
import kotlin.random.Random

/** Debug-build tools: sample data for manual testing (quickstart.md) and performance checks. */
object DebugTools {

    val items: List<DebugItem> = listOf(
        DebugItem("Seed sample data (20 readings)") {
            seed(it, count = 20, spanDays = 60)
            seedPhotoReadings(it)
        },
        DebugItem("Seed 10,000 readings (1,000 with photos)") {
            seed(it, count = 10_000, spanDays = 5_000, withPhotos = true)
        },
    )

    /**
     * Inserts [count] plausible readings spread evenly over the last [spanDays] days, with a fixed
     * random seed so runs are repeatable. Values stay inside the validation ranges.
     */
    suspend fun seed(container: AppContainer, count: Int, spanDays: Long, withPhotos: Boolean = false) {
        val random = Random(42)
        // Feature 002 SC-005: every 10th reading gets its own small photo; half of those have
        // no values. Stored through the real PhotoStore from one small drawn image.
        val photoSource = if (withPhotos) {
            withContext(Dispatchers.IO) { drawDisplay(container, 128, 82, 70, width = 300, height = 400) }
        } else {
            null
        }
        val now = container.clock()
        val zone = ZoneId.systemDefault().id
        val step = Duration.ofDays(spanDays).toMillis() / count
        val readings = (0 until count).map { i ->
            val at = now.toEpochMilli() - (count - i) * step
            val systolic = random.nextInt(105, 165)
            val diastolic = (systolic - random.nextInt(35, 55)).coerceIn(60, 105)
            val photo = if (photoSource != null && i % 10 == 0) {
                (container.photoStore.import(Uri.fromFile(photoSource).toString()) as? Result.Success)?.data?.photo
            } else {
                null
            }
            val withoutValues = photo != null && (i / 10) % 2 == 0
            ReadingEntity(
                systolic = if (withoutValues) null else systolic,
                diastolic = if (withoutValues) null else diastolic,
                pulse = if (random.nextInt(4) == 0) null else random.nextInt(55, 95),
                measuredAt = at,
                zoneId = zone,
                arm = listOf(null, "LEFT", "RIGHT").random(random),
                position = listOf(null, "SITTING", "STANDING", "LYING").random(random),
                note = if (random.nextInt(10) == 0) "sample note" else null,
                createdAt = at,
                updatedAt = at,
                photoFileName = photo?.fileName,
            )
        }
        photoSource?.delete()
        container.database.readingDao().insertAll(readings)
    }

    /**
     * Feature 002: 3 photo-only readings and 2 complete readings with a photo, from images drawn
     * at run time (a monitor display with digits), stored through the real [PhotoStore] so they
     * are processed exactly like camera photos.
     */
    private suspend fun seedPhotoReadings(container: AppContainer) {
        val now = container.clock()
        val zone = ZoneId.systemDefault()
        val samples = listOf(
            Triple(Duration.ofHours(2), 138 to 87, false),
            Triple(Duration.ofHours(26), 126 to 81, false),
            Triple(Duration.ofHours(50), 142 to 91, false),
            Triple(Duration.ofHours(74), 121 to 78, true),
            Triple(Duration.ofHours(98), 133 to 84, true),
        )
        samples.forEach { (ago, values, typed) ->
            val (systolic, diastolic) = values
            val source = withContext(Dispatchers.IO) { drawDisplay(container, systolic, diastolic, pulse = 68) }
            val imported = container.photoStore.import(Uri.fromFile(source).toString())
            source.delete()
            if (imported !is Result.Success) return@forEach
            val at = now.minus(ago)
            container.readingDataSource.add(
                Reading(
                    systolic = if (typed) systolic else null,
                    diastolic = if (typed) diastolic else null,
                    pulse = if (typed) 68 else null,
                    measuredAt = at, zoneId = zone, arm = null, position = null, note = null,
                    createdAt = at, updatedAt = at, photo = imported.data.photo,
                ),
            )
        }
    }

    /** A grey LCD-like panel with large black digits "SYS / DIA / PUL", written as a JPEG. */
    private fun drawDisplay(
        container: AppContainer,
        systolic: Int,
        diastolic: Int,
        pulse: Int,
        width: Int = 1200,
        height: Int = 1600,
    ): File {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        canvas.scale(width / 1200f, height / 1600f)
        canvas.drawColor(Color.rgb(235, 235, 235))
        val panel = Paint().apply { color = Color.rgb(176, 190, 170) }
        canvas.drawRoundRect(150f, 200f, 1050f, 1400f, 40f, 40f, panel)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 60f }
        val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 300f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.MONOSPACE
        }
        listOf("SYS" to systolic, "DIA" to diastolic, "PUL" to pulse).forEachIndexed { i, (name, value) ->
            val baseline = 520f + i * 360f
            canvas.drawText(name, 200f, baseline - 200f, label)
            canvas.drawText(value.toString(), 1000f, baseline, digits)
        }
        val file = File.createTempFile("debug-display", ".jpg", container.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return file
    }
}
