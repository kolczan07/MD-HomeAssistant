package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryHistoryTest {
    private val minute = 60_000L

    @Test
    fun keepsOnlyTheLatestOfSimilarSamples() {
        val history = MemoryHistory(10)
        history.add("a", 0, 100, "")
        history.add("b", minute, 105, "")
        history.add("c", 2 * minute, 110, "")
        assertEquals(listOf("a", "c"), history.lines())
    }

    @Test
    fun keepsSamplesAfterTimeGrowthOrNewPicture() {
        val history = MemoryHistory(10)
        history.add("start", 0, 100, "")
        history.add("po czasie", 10 * minute, 100, "")
        history.add("wzrost", 11 * minute, 120, "")
        history.add("obraz", 12 * minute, 121, "obraz RTSP")
        history.add("dalej", 13 * minute, 122, "obraz RTSP")
        assertEquals(listOf("start", "po czasie", "wzrost", "obraz", "dalej"), history.lines())
    }

    @Test
    fun eventKeepsTheSampleBeforeIt() {
        val history = MemoryHistory(10)
        history.add("a", 0, 100, "")
        history.add("b", minute, 101, "")
        history.note("zdarzenie")
        history.add("c", 2 * minute, 101, "")
        assertEquals(listOf("a", "b", "zdarzenie", "c"), history.lines())
    }

    @Test
    fun previousRunStaysAndOldestLinesDisappear() {
        val history = MemoryHistory(3)
        history.load(listOf("1", "", "2", "3"))
        history.note("start")
        assertEquals(listOf("2", "3", "start"), history.lines())
        history.add("4", 0, 100, "")
        history.add("5", minute, 100, "")
        assertEquals(listOf("start", "4", "5"), history.lines())
    }
}
