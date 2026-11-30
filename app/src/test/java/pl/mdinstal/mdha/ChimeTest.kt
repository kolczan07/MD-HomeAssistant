package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeTest {
    @Test
    fun everyChimeIsAudibleAndLoopsWithoutClicks() {
        for (chime in Chime.entries) {
            val samples = chime.samples(16000)
            // Od 2 do 5 sekund: tyle trwa jeden przebieg z przerwą
            assertTrue(samples.size in 32000..80000)
            val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue(peak in 8000..32766)
            assertEquals(0, samples.first().toInt())
            assertTrue(kotlin.math.abs(samples.last().toInt()) < 500)
        }
    }

    @Test
    fun keysAreUniqueAndUnknownKeyFallsBack() {
        assertEquals(Chime.entries.size, Chime.entries.map { it.key }.toSet().size)
        for (chime in Chime.entries) assertEquals(chime, Chime.of(chime.key))
        assertEquals(Chime.DING_DONG, Chime.of(""))
        assertEquals(Chime.DING_DONG, Chime.of("nieznany"))
    }
}
