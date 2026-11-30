package pl.mdinstal.mdha

import org.junit.Assert.assertEquals
import org.junit.Test

class DoorsTest {
    @Test
    fun firstStationKeepsItsPlaceWhenSecondAppears() {
        assertEquals(listOf("a", ""), Doors.bind(listOf("", ""), listOf("a")))
        // Kolejność z HA nie zamienia ustawień
        assertEquals(listOf("a", "b"), Doors.bind(listOf("a", ""), listOf("b", "a")))
        assertEquals(listOf("a", "b"), Doors.bind(listOf("a", "b"), listOf("b", "a")))
    }

    @Test
    fun replacedStationTakesTheFreedPlace() {
        // Integracja usunięta i dodana od nowa to nadal to samo wejście
        assertEquals(listOf("c", ""), Doors.bind(listOf("a", ""), listOf("c")))
        assertEquals(listOf("a", "c"), Doors.bind(listOf("a", "b"), listOf("a", "c")))
        // Sama nieobecność nie przesuwa pozostałej stacji
        assertEquals(listOf("a", "b"), Doors.bind(listOf("a", "b"), listOf("b")))
    }

    @Test
    fun extraStationsAreIgnored() {
        assertEquals(listOf("a", "b"), Doors.bind(listOf("", ""), listOf("a", "b", "c")))
    }

    @Test
    fun focusFollowsOwnCallThenRingingThenChoice() {
        assertEquals(0, Doors.focus(0, listOf(1), 1, listOf(0, 1)))
        assertEquals(1, Doors.focus(null, listOf(1), 0, listOf(0, 1)))
        // Dwa dzwonki: pierwszy w kolejce, dopóki nie wybrano drugiego
        assertEquals(1, Doors.focus(null, listOf(1, 0), 5, listOf(0, 1)))
        assertEquals(0, Doors.focus(null, listOf(1, 0), 0, listOf(0, 1)))
        assertEquals(1, Doors.focus(null, emptyList(), 1, listOf(0, 1)))
        assertEquals(0, Doors.focus(null, emptyList(), 1, listOf(0)))
    }

    @Test
    fun openLabelMatchesTheName() {
        assertEquals("Otwórz drzwi", Doors.openLabel("Drzwi"))
        assertEquals("Otwórz furtkę", Doors.openLabel(" furtka "))
        assertEquals("Otwórz bramę", Doors.openLabel("Brama"))
        assertEquals("Otwórz: Garaż", Doors.openLabel("Garaż"))
    }
}
