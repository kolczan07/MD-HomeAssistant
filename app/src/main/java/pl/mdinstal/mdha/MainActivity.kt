package pl.mdinstal.mdha

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : BaseActivity() {
    private val haListener = HaClient.Listener { render() }
    private val intercomListener = Intercom.Listener { render() }
    private val entityListener = Entities.Listener { render() }
    private val main = Handler(Looper.getMainLooper())

    // Bez słońca z HA tło dzień/noc zmienia się według zegara
    private val tick = object : Runnable {
        override fun run() {
            render()
            main.postDelayed(this, 60_000)
        }
    }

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
        main.post(tick)
        checkForUpdate()
    }

    override fun onStop() {
        main.removeCallbacks(tick)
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
        val (status, dot) = when (app.ha.status) {
            HaClient.Status.ONLINE -> "Połączono" to R.color.online
            HaClient.Status.CONNECTING -> "Łączenie…" to R.color.yellow
            HaClient.Status.OFFLINE -> "Brak połączenia" to R.color.red
            HaClient.Status.AUTH_FAILED -> "Zły token" to R.color.red
            HaClient.Status.OFF -> "Nieskonfigurowany" to R.color.red
        }
        text(R.id.text_status, status)
        findViewById<View>(R.id.dot_status).backgroundTintList =
            ColorStateList.valueOf(getColor(dot))
        val intercom = app.intercom
        text(
            R.id.text_problem,
            when {
                app.ha.status != HaClient.Status.ONLINE -> null
                intercom.problem.isNotEmpty() -> intercom.problem
                intercom.ready && !intercom.registered -> "Furtka nie łączy się z HA"
                else -> null
            },
        )
        findViewById<SceneView>(R.id.scene).night = HomeInfo.isNight(
            app.entities[Entities.SUN]?.state,
            Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        )
        val outside = HomeInfo.outside(known(Group.OUTSIDE))
        val inside = HomeInfo.temperature(known(Group.HEATING))
        val water = HomeInfo.temperature(known(Group.WATER))
        text(R.id.text_outside, outside?.let { "Na dworze ${HomeInfo.short(it)}" })
        text(R.id.text_inside, inside?.let { "W domu ${HomeInfo.short(it)}" })
        text(R.id.text_water, water?.let { "Woda ${HomeInfo.short(it)}" })
        val chosen = listOf(Group.OUTSIDE, Group.HEATING, Group.WATER)
            .any { app.prefs.selection(it).isNotEmpty() }
        text(R.id.text_hint, if (chosen) null else "Wybierz odczyty: Ustawienia → Elementy")
        text(R.id.text_now, nowPlaying())
        val on = (known(Group.LIGHTS) + known(Group.SWITCHES)).distinctBy { it.id }.count { it.isOn }
        text(R.id.text_lights, if (on == 0) "Światła" else "Światła ($on)")
    }

    private fun known(group: Group): List<Entity> =
        app.prefs.selection(group).mapNotNull { app.entities[it] }

    private fun nowPlaying(): String? {
        val playing = known(Group.MUSIC).firstOrNull { it.state == "playing" } ?: return null
        return "♪ " + listOfNotNull(playing.name, playing.text("media_title")).joinToString(" · ")
    }

    /** null: pole znika. */
    private fun text(id: Int, value: String?) {
        val view = findViewById<TextView>(id)
        view.text = value.orEmpty()
        view.visibility = if (value == null) View.GONE else View.VISIBLE
    }
}
