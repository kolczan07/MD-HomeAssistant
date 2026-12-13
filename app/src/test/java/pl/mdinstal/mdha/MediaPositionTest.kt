package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MediaPositionTest {
    private val stamp = "2026-12-13T12:00:00+00:00"
    private val start = MediaPosition.parse(stamp)!!

    @Test
    fun formatsMinutesAndHours() {
        assertEquals("0:00", MediaPosition.format(0.0))
        assertEquals("3:07", MediaPosition.format(187.0))
        assertEquals("1:02:09", MediaPosition.format(3729.0))
        assertEquals("0:00", MediaPosition.format(-5.0))
    }

    @Test
    fun pausedKeepsReportedPosition() {
        val value = MediaPosition.current(30.0, stamp, 200.0, playing = false, now = start + 60_000)
        assertEquals(30.0, value!!, 0.001)
    }

    @Test
    fun playingAdvancesFromTheMeasurement() {
        val value = MediaPosition.current(30.0, stamp, 200.0, playing = true, now = start + 10_000)
        assertEquals(40.0, value!!, 0.001)
    }

    @Test
    fun neverPassesTheEndOfTheTrack() {
        val value = MediaPosition.current(190.0, stamp, 200.0, playing = true, now = start + 60_000)
        assertEquals(200.0, value!!, 0.001)
    }

    @Test
    fun clockSkewDoesNotRewind() {
        val value = MediaPosition.current(30.0, stamp, 200.0, playing = true, now = start - 5_000)
        assertEquals(30.0, value!!, 0.001)
    }

    @Test
    fun unknownPositionStaysUnknown() {
        assertNull(MediaPosition.current(null, stamp, 200.0, playing = true, now = start))
    }

    @Test
    fun missingOrBrokenTimestampKeepsPosition() {
        assertEquals(12.0, MediaPosition.current(12.0, null, null, true, start)!!, 0.001)
        assertEquals(12.0, MediaPosition.current(12.0, "wczoraj", null, true, start)!!, 0.001)
        assertNull(MediaPosition.parse("wczoraj"))
    }

    @Test
    fun parsesMicrosecondsFromHomeAssistant() {
        assertNotNull(MediaPosition.parse("2026-12-13T12:00:00.123456+00:00"))
    }
}
