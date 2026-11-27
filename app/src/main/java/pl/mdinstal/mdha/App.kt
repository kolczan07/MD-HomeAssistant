package pl.mdinstal.mdha

import android.app.Application
import java.util.Locale

/** Wspólne obiekty aplikacji: ustawienia, dziennik, połączenie z HA i logika domofonu. */
class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var ha: HaClient
        private set
    lateinit var intercom: Intercom
        private set

    override fun onCreate() {
        super.onCreate()
        // Data i godzina po polsku niezależnie od języka systemu monitora
        Locale.setDefault(Locale("pl", "PL"))
        prefs = Prefs(this)
        installCrashLogger()
        AppLog.add("Start aplikacji")
        ha = HaClient()
        intercom = Intercom(this, ha, prefs)
    }

    /** Łączy z HA na nowo z aktualnymi ustawieniami. */
    fun reconnect() {
        if (prefs.configured) ha.start(prefs.haUrl, prefs.token) else ha.stop()
    }

    // Na monitorze nie ma ADB, więc ostatnią awarię pokazujemy w ustawieniach
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            prefs.lastCrash = error.stackTraceToString().take(4000)
            previous?.uncaughtException(thread, error)
        }
    }
}
