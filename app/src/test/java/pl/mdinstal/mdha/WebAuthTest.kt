package pl.mdinstal.mdha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.mdinstal.mdha.web.PasswordStore
import pl.mdinstal.mdha.web.WebAuth

class WebAuthTest {
    private class Memory : PasswordStore {
        override var hash = ""
    }

    private var now = 1_000_000L
    private val store = Memory()
    private val auth = WebAuth(store, { now }, iterations = 10)

    private fun session(result: WebAuth.Result) = (result as WebAuth.Result.Ok).session

    @Test
    fun passwordIsChosenOnce() {
        val session = session(auth.setup("tajnehaslo"))
        assertTrue(auth.valid(session))
        assertFalse(auth.open)
        assertFalse(store.hash.contains("tajnehaslo"))
        // Drugi raz nie da się podmienić hasła bez znajomości starego
        assertTrue(auth.setup("innehaslo1") is WebAuth.Result.Error)
        assertTrue(auth.setup("") is WebAuth.Result.Error)
        assertTrue(auth.change("zlehaslo!", "") is WebAuth.Result.Error)
    }

    @Test
    fun panelCanWorkWithoutPassword() {
        assertFalse(auth.valid(null))
        assertTrue(auth.setup("") is WebAuth.Result.Ok)
        assertTrue(auth.open && auth.configured)
        assertTrue(auth.valid(null))
        // Można później włączyć hasło i znowu je zdjąć
        session(auth.change("", "tajnehaslo"))
        assertFalse(auth.valid(null))
        assertTrue(auth.change("tajnehaslo", "") is WebAuth.Result.Ok)
        assertTrue(auth.valid(null))
    }

    @Test
    fun shortPasswordIsRejected() {
        assertNotNull(auth.setFromMonitor("krotkie"))
        assertFalse(auth.configured)
        assertNull(auth.setFromMonitor("wystarczy"))
        assertTrue(auth.login("wystarczy") is WebAuth.Result.Ok)
    }

    @Test
    fun guessingIsSlowedDown() {
        auth.setFromMonitor("tajnehaslo")
        repeat(5) { auth.login("zlehaslo!") }
        assertTrue(auth.login("tajnehaslo") is WebAuth.Result.Error)
        now += 61_000
        assertTrue(auth.login("tajnehaslo") is WebAuth.Result.Ok)
    }

    @Test
    fun sessionsEnd() {
        auth.setFromMonitor("tajnehaslo")
        val first = session(auth.login("tajnehaslo"))
        val second = session(auth.change("tajnehaslo", "nowehaslo1"))
        assertFalse(auth.valid(first))
        assertTrue(auth.valid(second))
        now += 13 * 3600 * 1000L
        assertFalse(auth.valid(second))
        val third = session(auth.login("nowehaslo1"))
        auth.setFromMonitor("zmonitora1")
        assertFalse(auth.valid(third))
    }
}
