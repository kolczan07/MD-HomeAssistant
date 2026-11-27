package pl.mdinstal.mdha

import android.app.Application
import java.util.Locale

/** Wspólne obiekty aplikacji: ustawienia, połączenie z HA, domofon i stany encji. */
class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var ha: HaClient
        private set
    lateinit var intercom: Intercom
        private set
    lateinit var entities: Entities
        private set
    lateinit var localPlayer: LocalPlayer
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
        entities = Entities(ha, prefs)
        localPlayer = LocalPlayer(this)
    }

    /** Łączy z HA na nowo z aktualnymi ustawieniami. */
    fun reconnect() {
        if (prefs.configured) ha.start(prefs.haUrl, prefs.token) else ha.stop()
        localPlayer.apply()
    }

    // Na monitorze nie ma ADB, więc ostatnią awarię pokazujemy w ustawieniach
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            prefs.lastCrash = error.stackTraceToString().take(4000)
            val now = System.currentTimeMillis()
            val recent = prefs.crashTimes.filter { now - it < 120_000 } + now
            prefs.crashTimes = recent
            // Trzy awarie w dwie minuty: wyłączamy głośnik i oddajemy ekran startowy systemowi
            if (recent.size >= 3) runCatching {
                prefs.disablePlayerNow()
                if (Launcher.isEnabled(this)) Launcher.setEnabled(this, false)
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
