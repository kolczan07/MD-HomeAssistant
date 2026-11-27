package pl.mdinstal.mdha

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : BaseActivity() {
    private val haListener = HaClient.Listener { render() }
    private val intercomListener = Intercom.Listener { render() }
    private val entityListener = Entities.Listener { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.tile_intercom).setOnClickListener {
            startActivity(IntercomActivity.intent(this, popup = false))
        }
        findViewById<View>(R.id.button_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.tile_lights).setOnClickListener {
            startActivity(Intent(this, LightsActivity::class.java))
        }
        findViewById<View>(R.id.tile_heating).setOnClickListener {
            startActivity(Intent(this, HeatingActivity::class.java))
        }
        findViewById<View>(R.id.tile_music).setOnClickListener {
            startActivity(Intent(this, MusicActivity::class.java))
        }
        findViewById<View>(R.id.button_apps).setOnClickListener {
            startActivity(Intent(this, AppsActivity::class.java))
        }
        HaService.start(this)
        if (!app.prefs.configured) startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onStart() {
        super.onStart()
        app.ha.addListener(haListener)
        app.intercom.addListener(intercomListener)
        app.entities.addListener(entityListener)
        render()
        checkForUpdate()
    }

    override fun onStop() {
        app.ha.removeListener(haListener)
        app.intercom.removeListener(intercomListener)
        app.entities.removeListener(entityListener)
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Z ekranu startowego nie ma dokąd wracać
        if (!Launcher.isEnabled(this)) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // Automatyczne sprawdzenie wydań, najwyżej raz na 6 godzin
    private fun checkForUpdate() {
        val prefs = app.prefs
        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheck < 6 * 3600 * 1000L) return
        prefs.lastUpdateCheck = now
        thread(name = "update-check") {
            val info = runCatching { Updater.latest() }.getOrNull() ?: return@thread
            val local = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
            if (!Updater.isNewer(info.version, local)) return@thread
            runOnUiThread { if (!isDestroyed && !isFinishing) UpdateDialog.show(this, info) }
        }
    }

    private fun render() {
        val status = when (app.ha.status) {
            HaClient.Status.ONLINE -> "połączono"
            HaClient.Status.CONNECTING -> "łączenie…"
            HaClient.Status.OFFLINE -> "brak połączenia"
            HaClient.Status.AUTH_FAILED -> "zły token"
            HaClient.Status.OFF -> "nieskonfigurowany"
        }
        findViewById<TextView>(R.id.text_status).text = "HA: $status"
        val intercom = app.intercom
        findViewById<TextView>(R.id.text_intercom).text = when {
            app.ha.status != HaClient.Status.ONLINE -> "Podgląd, rozmowa, furtka"
            intercom.problem.isNotEmpty() -> intercom.problem
            intercom.ready && !intercom.registered -> "Furtka nie łączy się z HA"
            else -> "Podgląd, rozmowa, furtka"
        }
        findViewById<TextView>(R.id.text_lights).text = lightsSummary()
        findViewById<TextView>(R.id.text_heating).text = heatingSummary()
        findViewById<TextView>(R.id.text_music).text = musicSummary()
    }

    private fun lightsSummary(): String {
        val ids = app.prefs.selection(Group.LIGHTS) + app.prefs.selection(Group.SWITCHES)
        if (ids.isEmpty()) return "Dotknij, aby wybrać"
        val known = ids.distinct().mapNotNull { app.entities[it] }
        if (known.isEmpty()) return "Brak danych"
        val on = known.count { it.isOn }
        return if (on == 0) "Wszystko wyłączone" else "Włączone: $on"
    }

    private fun musicSummary(): String {
        val ids = app.prefs.selection(Group.MUSIC)
        if (ids.isEmpty()) return "Dotknij, aby wybrać odtwarzacz"
        val playing = ids.mapNotNull { app.entities[it] }.firstOrNull { it.state == "playing" }
            ?: return "Nic nie gra"
        return listOfNotNull(playing.name, playing.text("media_title")).joinToString(" · ")
    }

    private fun heatingSummary(): String {
        val water = app.prefs.selection(Group.WATER)
        val heating = app.prefs.selection(Group.HEATING)
        if (water.isEmpty() && heating.isEmpty()) return "Dotknij, aby wybrać"
        // Temperatura bieżąca: z termostatu, a bez niego z czujnika
        fun first(ids: List<String>): String? {
            val known = ids.mapNotNull { app.entities[it] }
            return known.filter { it.isThermostat }.firstNotNullOfOrNull { it.reading() }
                ?: known.filter { it.text("device_class") == "temperature" }
                    .firstNotNullOfOrNull { it.reading() }
        }
        return listOfNotNull(
            first(water)?.let { "Woda $it" },
            first(heating)?.let { "Dom $it" },
        ).joinToString(" · ").ifEmpty { "Brak danych" }
    }
}
