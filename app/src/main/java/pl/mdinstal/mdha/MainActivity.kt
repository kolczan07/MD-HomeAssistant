package pl.mdinstal.mdha

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : BaseActivity() {
    override val usesWallpaper get() = false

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
            val plan = app.prefs.planMode == Plan.LIGHTS && Plan.active(this, app.prefs)
            startActivity(Intent(this, if (plan) PlanActivity::class.java else LightsActivity::class.java))
        }
        findViewById<View>(R.id.tile_plan).setOnClickListener {
            startActivity(Intent(this, PlanActivity::class.java))
        }
        findViewById<View>(R.id.tile_heating).setOnClickListener {
            startActivity(Intent(this, HeatingActivity::class.java))
        }
        findViewById<View>(R.id.tile_music).setOnClickListener {
            startActivity(Intent(this, MusicActivity::class.java))
        }
        findViewById<View>(R.id.mini_player).setOnClickListener {
            startActivity(Intent(this, MusicActivity::class.java))
        }
        findViewById<View>(R.id.button_mini_previous).setOnClickListener { mini("media_previous_track") }
        findViewById<View>(R.id.button_mini_play).setOnClickListener { mini("media_play_pause") }
        findViewById<View>(R.id.button_mini_next).setOnClickListener { mini("media_next_track") }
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
        app.onLookChanged = { render() }
        main.post(tick)
        checkForUpdate()
    }

    override fun onStop() {
        main.removeCallbacks(tick)
        app.onLookChanged = null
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
        if (recreateIfLookChanged()) return
        val (status, dot) = when (app.ha.status) {
            HaClient.Status.ONLINE -> Lang.tr("Połączono") to R.color.online
            HaClient.Status.CONNECTING -> Lang.tr("Łączenie…") to R.color.yellow
            HaClient.Status.OFFLINE -> Lang.tr("Brak połączenia") to R.color.red
            HaClient.Status.AUTH_FAILED -> Lang.tr("Zły token") to R.color.red
            HaClient.Status.OFF -> "Nieskonfigurowany" to R.color.red
        }
        text(R.id.text_status, status)
        findViewById<View>(R.id.dot_status).backgroundTintList =
            ColorStateList.valueOf(getColor(dot))
        text(
            R.id.text_problem,
            if (app.ha.status == HaClient.Status.ONLINE) app.intercom.warning() else null,
        )
        val scene = findViewById<SceneView>(R.id.scene)
        scene.night = HomeInfo.isNight(
            app.entities[Entities.SUN]?.state,
            Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        )
        val prefs = app.prefs
        scene.setLook(
            Scenes.Scene.of(prefs.wallpaperScene),
            if (prefs.wallpaperMode == "photo") Wallpaper.photo(this) else null,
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
        renderMini()
        findViewById<View>(R.id.tile_plan).visibility =
            if (prefs.planMode == Plan.TILE && Plan.active(this, prefs)) View.VISIBLE else View.GONE
        val on = (known(Group.LIGHTS) + known(Group.SWITCHES)).distinctBy { it.id }.count { it.isOn }
        text(R.id.text_lights, if (on == 0) Lang.tr("Światła") else Lang.tr("Światła (%d)", on))
    }

    private fun known(group: Group): List<Entity> =
        app.prefs.selection(group).mapNotNull { app.entities[it] }

    /** Odtwarzacz w mini-odtwarzaczu: ten, który gra, a przy pauzie wybrany ostatnio. */
    private fun miniPlayer(): Entity? {
        val players = known(Group.MUSIC)
        players.firstOrNull { it.state == "playing" }?.let { return it }
        val last = app.prefs.currentPlayer
        return (players.firstOrNull { it.id == last } ?: players.firstOrNull())
            ?.takeIf { it.state == "paused" }
    }

    private var miniCover = ""

    private fun renderMini() {
        val player = miniPlayer()
        val bar = findViewById<View>(R.id.mini_player)
        bar.visibility = if (player == null) View.GONE else View.VISIBLE
        if (player == null) {
            miniCover = ""
            return
        }
        val title = player.text("media_title")
        text(R.id.text_mini_title, title ?: player.name)
        text(R.id.text_mini_artist, if (title == null) "" else
            listOfNotNull(player.text("media_artist"), player.name).joinToString(" · "))
        findViewById<ImageButton>(R.id.button_mini_play).apply {
            val playing = player.state == "playing"
            setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            contentDescription = if (playing) "Pauza" else "Graj"
        }
        val features = player.number("supported_features")?.toInt() ?: 0
        for ((id, bit) in listOf(R.id.button_mini_previous to 16, R.id.button_mini_next to 32)) {
            findViewById<View>(id).apply {
                isEnabled = features and bit != 0
                alpha = if (isEnabled) 1f else 0.35f
            }
        }
        val path = player.text("entity_picture").orEmpty()
        if (path == miniCover) return
        miniCover = path
        val image = findViewById<ImageView>(R.id.image_mini_cover)
        image.setImageResource(R.drawable.ic_music)
        if (path.isEmpty()) return
        Cover.load(app, path) { art ->
            if (art == null) return@load
            runOnUiThread {
                if (!isDestroyed && path == miniCover) image.setImageBitmap(art.image)
            }
        }
    }

    private fun mini(service: String) {
        val player = miniPlayer() ?: return
        app.entities.service("media_player", service, player.id, org.json.JSONObject())
    }

    /** null: pole znika. */
    private fun text(id: Int, value: String?) {
        val view = findViewById<TextView>(id)
        view.text = value.orEmpty()
        view.visibility = if (value == null) View.GONE else View.VISIBLE
    }
}
