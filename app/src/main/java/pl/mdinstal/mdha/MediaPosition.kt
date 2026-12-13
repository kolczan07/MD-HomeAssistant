package pl.mdinstal.mdha

import java.time.OffsetDateTime
import java.util.Locale
import kotlin.math.roundToLong

/** Pozycja utworu w odtwarzaczu: HA podaje ją z chwilą pomiaru, resztę liczymy sami. */
object MediaPosition {
    /** Czas ISO 8601 z HA na milisekundy; null, gdy tekst jest niepoprawny. */
    fun parse(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return try {
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        } catch (error: Exception) {
            null
        }
    }

    /**
     * Bieżąca pozycja w sekundach. [position] i [updatedAt] pochodzą z atrybutów
     * `media_position` i `media_position_updated_at`; w czasie grania pozycja rośnie,
     * a podczas pauzy zostaje taka, jak podano. null: odtwarzacz jej nie zna.
     */
    fun current(
        position: Double?,
        updatedAt: String?,
        duration: Double?,
        playing: Boolean,
        now: Long,
    ): Double? {
        if (position == null) return null
        var value = position
        if (playing) {
            val stamp = parse(updatedAt)
            if (stamp != null && now > stamp) value += (now - stamp) / 1000.0
        }
        if (duration != null && duration > 0) value = value.coerceAtMost(duration)
        return value.coerceAtLeast(0.0)
    }

    /** „3:07” albo „1:02:09”. */
    fun format(seconds: Double): String {
        val total = seconds.coerceAtLeast(0.0).roundToLong()
        val hours = total / 3600
        val minutes = total % 3600 / 60
        val rest = total % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, rest)
        }
    }
}
