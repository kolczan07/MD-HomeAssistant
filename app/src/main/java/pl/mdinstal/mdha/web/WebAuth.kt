package pl.mdinstal.mdha.web

import pl.mdinstal.mdha.Lang
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Miejsce na skrót hasła panelu (w aplikacji: ustawienia). */
interface PasswordStore {
    var hash: String
}

/**
 * Dostęp do panelu WWW i sesje przeglądarek. Właściciel wybiera raz: jedno hasło albo panel
 * bez hasła. Wybór robi się na monitorze albo przy pierwszym wejściu z przeglądarki.
 */
class WebAuth(
    private val store: PasswordStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val iterations: Int = 60_000,
) {
    sealed class Result {
        /** [session] jest puste, gdy panel działa bez hasła. */
        class Ok(val session: String) : Result()
        class Error(val message: String) : Result()
    }

    private val random = SecureRandom()

    /** Skrót identyfikatora sesji → czas ostatniego użycia. */
    private val sessions = HashMap<String, Long>()
    private var failures = 0
    private var lockedUntil = 0L

    /** Czy wybrano już hasło albo pracę bez hasła. */
    val configured: Boolean
        get() = store.hash.isNotEmpty()

    /** Panel celowo działa bez hasła. */
    val open: Boolean
        get() = store.hash == OPEN

    /** Pierwszy wybór z przeglądarki. Puste hasło oznacza panel bez hasła. */
    @Synchronized
    fun setup(password: String): Result {
        if (configured) return Result.Error("Wybór już zrobiono. Odśwież stronę.")
        return replace(password)
    }

    @Synchronized
    fun login(password: String): Result {
        if (open) return Result.Ok("")
        if (!configured) return Result.Error("Najpierw ustaw hasło.")
        locked()?.let { return it }
        if (!matches(password)) {
            failed()
            return Result.Error("Złe hasło.")
        }
        failures = 0
        return Result.Ok(newSession())
    }

    /** Zmiana lub usunięcie hasła z przeglądarki; wylogowuje wszystkie inne sesje. */
    @Synchronized
    fun change(old: String, password: String): Result {
        if (!open) {
            locked()?.let { return it }
            if (!matches(old)) {
                failed()
                return Result.Error("Złe obecne hasło.")
            }
        }
        return replace(password)
    }

    /** Ustawienie lub usunięcie hasła na monitorze. Zwraca opis błędu albo null. */
    @Synchronized
    fun setFromMonitor(password: String): String? =
        (replace(password) as? Result.Error)?.message

    private fun replace(password: String): Result {
        if (password.isEmpty()) {
            store.hash = OPEN
            forget()
            return Result.Ok("")
        }
        weak(password)?.let { return Result.Error(it) }
        val salt = bytes(16)
        store.hash = "$iterations:${hex(salt)}:${hex(derive(password, salt, iterations))}"
        forget()
        return Result.Ok(newSession())
    }

    private fun forget() {
        sessions.clear()
        failures = 0
        lockedUntil = 0
    }

    @Synchronized
    fun valid(session: String?): Boolean {
        if (open) return true
        if (session.isNullOrEmpty() || !configured) return false
        val key = digest(session)
        val used = sessions[key] ?: return false
        if (clock() - used > SESSION_IDLE_MS) {
            sessions.remove(key)
            return false
        }
        sessions[key] = clock()
        return true
    }

    @Synchronized
    fun logout(session: String?) {
        if (session != null) sessions.remove(digest(session))
    }

    private fun newSession(): String {
        val session = hex(bytes(32))
        while (sessions.size >= MAX_SESSIONS) {
            sessions.remove(sessions.minByOrNull { it.value }!!.key)
        }
        sessions[digest(session)] = clock()
        return session
    }

    private fun locked(): Result.Error? {
        val left = lockedUntil - clock()
        return if (left > 0) {
            Result.Error(Lang.tr("Za dużo prób. Spróbuj za %d s.", (left + 999) / 1000))
        } else {
            null
        }
    }

    /** Po każdej serii pomyłek blokada, za każdym razem dłuższa. */
    private fun failed() {
        failures++
        if (failures % TRIES != 0) return
        lockedUntil = clock() + (60_000L * (failures / TRIES)).coerceAtMost(15 * 60_000L)
    }

    private fun weak(password: String): String? = when {
        password.length < MIN_PASSWORD -> Lang.tr("Hasło musi mieć co najmniej %d znaków.", MIN_PASSWORD)
        password.length > 128 -> "Hasło jest za długie."
        else -> null
    }

    private fun matches(password: String): Boolean {
        val parts = store.hash.split(':')
        if (parts.size != 3 || password.length > 128) return false
        val count = parts[0].toIntOrNull() ?: return false
        return same(hex(derive(password, unhex(parts[1]), count)), parts[2])
    }

    private fun derive(password: String, salt: ByteArray, count: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, count, 256))
            .encoded

    private fun bytes(count: Int) = ByteArray(count).also { random.nextBytes(it) }

    private fun digest(text: String) =
        hex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray()))

    private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun hex(data: ByteArray) = data.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun unhex(text: String) =
        ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    companion object {
        const val MIN_PASSWORD = 8
        /** Zapis „bez hasła”; skrót hasła ma zawsze dwukropki. */
        private const val OPEN = "none"
        private const val TRIES = 5
        private const val MAX_SESSIONS = 8
        private const val SESSION_IDLE_MS = 12 * 3600 * 1000L
    }
}
