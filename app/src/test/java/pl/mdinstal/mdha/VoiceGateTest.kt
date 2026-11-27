package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceGateTest {
    private fun frame(level: Int) = ShortArray(160) { (if (it % 2 == 0) level else -level).toShort() }

    private fun VoiceGate.feed(count: Int, mic: Int, speaker: Int = 0) =
        (1..count).map { process(frame(mic), speaker) }

    @Test
    fun silenceStaysClosedAndSendsZeros() {
        val gate = VoiceGate(50)
        val sent = gate.feed(100, mic = 60)
        assertFalse(gate.open)
        assertTrue(sent.all { part -> part.all { it.toInt() == 0 } })
    }

    @Test
    fun speechOpensWithoutLosingItsBeginning() {
        val gate = VoiceGate(50)
        gate.feed(50, mic = 60)
        val sent = gate.feed(10, mic = 3000)
        assertTrue(gate.open)
        // Od piątej porcji wychodzi mowa od samego początku
        assertEquals(3000, VoiceGate.level(sent[4]))
        gate.feed(30, mic = 60)
        assertTrue("krótka pauza nie przełącza", gate.open)
        gate.feed(20, mic = 60)
        assertFalse(gate.open)
    }

    @Test
    fun echoOfTheVisitorDoesNotOpenButSpeakingOverItDoes() {
        val gate = VoiceGate(50)
        repeat(300) {
            gate.process(frame(800), 3000)
            assertFalse("echo otworzyło mikrofon", gate.open)
        }
        gate.feed(10, mic = 3500, speaker = 3000)
        assertTrue(gate.open)
    }

    @Test
    fun constantNoiseIsIgnoredAfterAWhile() {
        val gate = VoiceGate(50)
        gate.feed(1500, mic = 900)
        assertFalse(gate.open)
    }
}
