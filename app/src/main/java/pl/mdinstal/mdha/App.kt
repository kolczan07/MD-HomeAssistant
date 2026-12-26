package pl.mdinstal.mdha

import android.app.Application
import android.content.Context
import android.content.ComponentCallbacks2
import kotlin.concurrent.thread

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
    lateinit var memory: MemoryMonitor
        private set
    lateinit var web: WebPanel
        private set

    /** Otwarty ekran ustawień odświeża pola po zmianie z przeglądarki. */
    var onSettingsChanged: (() -> Unit)? = null

    /** Rośnie po każdej zmianie ustawień spoza ekranu ustawień. */
    var settingsVersion = 0
        private set

    /** Ekran główny odświeża tapetę i motyw po zmianie z przeglądarki. */
    var onLookChanged: (() -> Unit)? = null

    fun settingsChanged() {
        settingsVersion++
        onSettingsChanged?.invoke()
        onLookChanged?.invoke()
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(Locales.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        // Język interfejsu wybiera się w ustawieniach, nie zależy od języka systemu monitora
        prefs = Prefs(this)
        installCrashLogger()
        AppLog.add("Start aplikacji")
        memory = MemoryMonitor(this, prefs).also { it.start() }
        ha = HaClient()
        intercom = Intercom(this, ha, prefs)
        entities = Entities(ha, prefs) {
            if (Plan.active(this, prefs)) Plan.entities(prefs.planConfig) else emptySet()
        }
        localPlayer = LocalPlayer(this)
        web = WebPanel(this)
        // Pobrany APK po instalacji tylko zajmuje miejsce, a monitor limituje pamięć aplikacji
        thread(name = "cleanup") { Updater.cleanUp(this) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Samo schowanie ekranu nie oznacza braku pamięci
        if (level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) memory.systemWarning(level)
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
