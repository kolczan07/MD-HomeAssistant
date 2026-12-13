package pl.mdinstal.mdha

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Klasyczne dzwonki generowane w aplikacji, więc nie zależą od dźwięków systemu. */
enum class Chime(val key: String, private val polish: String) {
    DING_DONG("ding_dong", "Ding-dong"),
    WESTMINSTER("westminster", "Westminster"),
    TRIPLE("triple", "Trzy tony"),
    GONG("gong", "Gong"),
    MECHANICAL("mechanical", "Mechaniczny"),
    PHONE("phone", "Telefon");

    val title: String get() = Lang.tr(polish)

    /** Jeden przebieg razem z przerwą na końcu; dzwonek powtarza go w pętli. */
    fun samples(rate: Int): ShortArray = when (this) {
        DING_DONG -> Sound(rate, 2.2).apply {
            tone(784.0, 0.0, 0.8)
            tone(622.0, 0.5, 1.1)
        }
        WESTMINSTER -> Sound(rate, 3.8).apply {
            tone(659.3, 0.0, 0.9)
            tone(523.3, 0.5, 0.9)
            tone(587.3, 1.0, 0.9)
            tone(392.0, 1.5, 1.6, decay = 2.5)
        }
        TRIPLE -> Sound(rate, 2.6).apply {
            tone(523.3, 0.0, 0.8, level = 15000)
            tone(659.3, 0.35, 0.8, level = 15000)
            tone(784.0, 0.7, 1.3, level = 15000)
        }
        GONG -> Sound(rate, 3.4).apply {
            // Niezharmonizowane składowe dają metaliczne brzmienie
            tone(
                262.0, 0.0, 2.9, decay = 1.5, level = 13000,
                partials = listOf(1.0 to 1.0, 2.0 to 0.6, 2.76 to 0.4, 5.4 to 0.2),
            )
        }
        MECHANICAL -> Sound(rate, 2.4).apply {
            // Młoteczek uderza w czaszę ponad dwadzieścia razy na sekundę
            for (hit in 0 until 30) {
                tone(
                    1760.0, hit * 0.045, 0.12, decay = 25.0, level = 11000,
                    partials = listOf(1.0 to 1.0, 1.5 to 0.7, 2.67 to 0.3),
                )
            }
        }
        PHONE -> Sound(rate, 3.0).apply {
            for (burst in listOf(0.0, 0.6)) {
                // Naprzemienne dwa tony, jak w starym aparacie
                for (step in 0 until 16) {
                    tone(
                        if (step % 2 == 0) 880.0 else 1109.0, burst + step * 0.025, 0.025,
                        decay = 0.0, level = 13000,
                    )
                }
            }
        }
    }.samples

    private class Sound(private val rate: Int, seconds: Double) {
        val samples = ShortArray((rate * seconds).toInt())

        fun tone(
            frequency: Double,
            from: Double,
            length: Double,
            decay: Double = 3.5,
            level: Int = 18000,
            partials: List<Pair<Double, Double>> = listOf(1.0 to 1.0, 2.0 to 0.3),
        ) {
            val first = (from * rate).toInt()
            for (i in 0 until (length * rate).toInt()) {
                val index = first + i
                if (index >= samples.size) break
                val t = i.toDouble() / rate
                // Krótkie narastanie i wyciszenie, żeby nie było trzasków
                val envelope = minOf(1.0, t * 200, (length - t) * 200) * exp(-decay * t)
                var wave = 0.0
                for ((multiple, amplitude) in partials) {
                    wave += amplitude * sin(2 * PI * frequency * multiple * t)
                }
                val value = samples[index] + (wave * envelope * level).toInt()
                samples[index] = value.coerceIn(-32768, 32767).toShort()
            }
        }
    }

    companion object {
        fun of(key: String): Chime = entries.firstOrNull { it.key == key } ?: DING_DONG
    }
}
