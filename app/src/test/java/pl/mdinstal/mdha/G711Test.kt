package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Test

class G711Test {
    // Wartości wzorcowe z biblioteki aiohikvision, której używa integracja
    private val vectors = listOf(
        Triple(-32768, 0, 42), Triple(-12345, 23, 61), Triple(-1000, 78, 122),
        Triple(-8, 126, 85), Triple(-1, 126, 85), Triple(0, 255, 213),
        Triple(1, 255, 213), Triple(8, 254, 213), Triple(1000, 206, 250),
        Triple(12345, 151, 189), Triple(32767, 128, 170),
    )

    @Test
    fun encodesLikeTheIntegration() {
        for ((sample, mu, a) in vectors) {
            assertEquals("mu $sample", mu, G711.muLaw(sample))
            assertEquals("a $sample", a, G711.aLaw(sample))
        }
    }

    @Test
    fun decodingAndEncodingGivesTheSameCode() {
        for (code in 0..255) {
            assertEquals("a $code", code, G711.aLaw(G711.aLawToPcm(code)))
            // µ-law ma dwa kody zera (0x7F i 0xFF)
            val expected = if (code == 0x7F) 0xFF else code
            assertEquals("mu $code", expected, G711.muLaw(G711.muLawToPcm(code)))
        }
    }

    @Test
    fun addsHttpToBareAddress() {
        assertEquals("http://192.168.1.10:8123", Prefs.normalizeUrl(" 192.168.1.10:8123/ "))
        assertEquals("https://ha.example", Prefs.normalizeUrl("https://ha.example"))
    }
}
