package pl.mdinstal.mdha

import okhttp3.Request
import okhttp3.OkHttpClient
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import pl.mdinstal.mdha.web.ConfigJson
import pl.mdinstal.mdha.web.HttpServer
import pl.mdinstal.mdha.web.PanelBackend
import pl.mdinstal.mdha.web.PanelRouter
import pl.mdinstal.mdha.web.PasswordStore
import pl.mdinstal.mdha.web.WebAuth
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Panel WWW monitora: konfiguracja i diagnostyka z przeglądarki w sieci lokalnej. */
class WebPanel(private val app: App) : PanelBackend {
    private val main = Handler(Looper.getMainLooper())

    val auth = WebAuth(object : PasswordStore {
        override var hash: String
            get() = app.prefs.webPassword
            set(value) {
                app.prefs.webPassword = value
            }
    })

    private val router = PanelRouter(auth, this) { name ->
        app.assets.open("panel/$name").use { it.readBytes() }
    }
    private val server = HttpServer(PORT, AppLog::add, router::handle)

    /** Stan ostatniego sprawdzenia lub pobierania aktualizacji. */
    @Volatile
    private var update = "nie sprawdzano"

    @Volatile
    private var updating = false

    val running: Boolean
        get() = server.listeningPort != 0

    fun start() = server.start()

    fun stop() = server.stop()

    override fun config(): JSONObject = onMain {
        val prefs = app.prefs
        val selection = JSONObject()
        val groups = JSONArray()
        for (group in Group.entries) {
            selection.put(group.key, JSONArray(prefs.selection(group)))
            groups.put(
                JSONObject().put("key", group.key).put("title", group.title)
                    .put("domains", JSONArray(group.domains))
            )
        }
        JSONObject()
            .put("ha_url", prefs.haUrl)
            .apply {
                for (slot in 0 until Doors.COUNT) {
                    val door = prefs.door(slot)
                    val key = ConfigJson.door(slot)
                    put("${key}_name", door.name)
                    put("${key}_host", door.host)
                    put("${key}_user", door.user)
                    put("${key}_number", door.number)
                    put(ConfigJson.chime(slot), Chime.of(door.chime).key)
                    put("${key}_password_set", door.password.isNotEmpty())
                }
            }
            .put("player_name", prefs.playerName)
            .put("ma_address", prefs.maAddress)
            .put("theme", prefs.theme)
            .put("accent", prefs.accent)
            .put("wallpaper_mode", prefs.wallpaperMode)
            .put("wallpaper_scene", prefs.wallpaperScene)
            .put("wallpaper_everywhere", prefs.wallpaperEverywhere)
            .put("has_photo", Wallpaper.hasPhoto(app))
            .put(
                "themes",
                JSONArray(Themes.Base.entries.map { JSONObject().put("key", it.key).put("title", it.title) }),
            )
            .put(
                "accents",
                JSONArray(
                    Themes.Accent.entries.map {
                        JSONObject().put("key", it.key).put("title", it.title)
                            .put("color", String.format("#%06X", it.swatch and 0xFFFFFF))
                    }
                ),
            )
            .put(
                "scenes",
                JSONArray(Scenes.Scene.entries.map { JSONObject().put("key", it.key).put("title", it.title) }),
            )
            .put("plan_mode", prefs.planMode)
            .put("plan_config", prefs.planConfig)
            .put("plan", Plan.info(app) ?: JSONObject.NULL)
            .put("plan_fields", JSONObject(Plan.FIELDS.mapValues { JSONArray(it.value) }))
            .put("ring_volume", prefs.ringVolume)
            .put(
                "ring_sounds",
                JSONArray(Chime.entries.map { JSONObject().put("key", it.key).put("title", it.title) }),
            )
            .put("mic_sensitivity", prefs.micSensitivity)
            .put("sub_stream", prefs.subStream)
            .put("voice_mic", prefs.voiceMic)
            .put("auto_talk", prefs.autoTalk)
            .put("player_enabled", prefs.playerEnabled)
            // Sekretów nie wysyłamy, tylko informację, czy są zapisane
            .put("token_set", prefs.token.isNotEmpty())
            .put("pairing_token", prefs.pairingToken)
            .put("launcher", Launcher.isEnabled(app))
            .put("groups", groups)
            .put("selection", selection)
    }

    override fun save(changes: JSONObject): String? {
        val groups = Group.entries.associate { it.key to it.domains }
        ConfigJson.check(changes, groups)?.let { return it }
        return onMain {
            val prefs = app.prefs
            if (auth.open) {
                val current = HashMap<String, String>()
                current["ha_url"] = prefs.haUrl
                current["token"] = prefs.token
                for (slot in 0 until Doors.COUNT) {
                    current["${ConfigJson.door(slot)}_host"] = prefs.door(slot).host
                    current["${ConfigJson.door(slot)}_password"] = prefs.door(slot).password
                }
                ConfigJson.redirects(changes, current)?.let { return@onMain it }
            }
            fun text(key: String, set: (String) -> Unit) {
                if (changes.has(key)) set(changes.getString(key))
            }
            fun flag(key: String, set: (Boolean) -> Unit) {
                if (changes.has(key)) set(changes.getBoolean(key))
            }
            fun number(key: String, set: (Int) -> Unit) {
                if (changes.has(key)) set(changes.getInt(key))
            }
            val before = connection()
            text("ha_url") { prefs.haUrl = it }
            text("token") { if (it.isNotBlank()) prefs.token = it }
            for (slot in 0 until Doors.COUNT) {
                val door = prefs.door(slot)
                val key = ConfigJson.door(slot)
                text("${key}_name") { door.name = it }
                text("${key}_host") { door.host = it }
                text("${key}_user") { door.user = it }
                text("${key}_password") { if (it.isNotEmpty()) door.password = it }
                number("${key}_number") { door.number = it }
                text(ConfigJson.chime(slot)) { door.chime = it }
            }
            text("theme") { prefs.theme = it }
            text("accent") { prefs.accent = it }
            text("wallpaper_scene") { prefs.wallpaperScene = it }
            // Zdjęcie jako tapeta tylko wtedy, gdy jest wgrane
            text("wallpaper_mode") { prefs.wallpaperMode = if (it == "photo" && !Wallpaper.hasPhoto(app)) "scene" else it }
            flag("wallpaper_everywhere") { prefs.wallpaperEverywhere = it }
            text("plan_mode") { prefs.planMode = it }
            changes.optJSONObject("plan_config")?.let { prefs.planConfig = it }
            text("player_name") { prefs.playerName = it }
            text("ma_address") { prefs.maAddress = it }
            flag("sub_stream") { prefs.subStream = it }
            flag("voice_mic") { prefs.voiceMic = it }
            flag("auto_talk") { prefs.autoTalk = it }
            flag("player_enabled") { prefs.playerEnabled = it }
            number("ring_volume") { prefs.ringVolume = it }
            number("mic_sensitivity") { prefs.micSensitivity = it }
            changes.optJSONObject("selection")?.let { selection ->
                for (group in Group.entries) {
                    val ids = selection.optJSONArray(group.key) ?: continue
                    prefs.setSelection(group, ConfigJson.ids(ids))
                }
            }
            if (listOf("selection", "plan_mode", "plan_config").any { changes.has(it) }) {
                app.entities.selectionChanged()
            }
            // Ponowne łączenie tylko wtedy, gdy zmieniło się coś, co tego wymaga
            if (connection() != before) app.reconnect()
            app.settingsChanged()
            AppLog.add("Ustawienia zapisane z przeglądarki")
            null
        }
    }

    private fun connection(): List<Any> = with(app.prefs) {
        listOf(haUrl, token, playerEnabled, playerName, maAddress) +
            (0 until Doors.COUNT).flatMap {
                with(door(it)) { listOf(host, user, password) }
            }
    }

    override fun entities(): JSONObject {
        // Odpowiedź HA przychodzi na wątku głównym; tu na nią czekamy
        val done = CountDownLatch(1)
        var answer: JSONObject? = null
        main.post {
            app.ha.command(JSONObject().put("type", "get_states")) { reply ->
                val states = reply.result as? JSONArray
                answer = if (!reply.ok || states == null) {
                    JSONObject().put("error", reply.error)
                } else {
                    val list = JSONArray()
                    val wanted = Group.entries.flatMap { it.domains }.toSet() + Plan.FIELDS.values.flatten()
                    for (i in 0 until states.length()) {
                        val state = states.getJSONObject(i)
                        val id = state.optString("entity_id")
                        if (id.substringBefore('.') !in wanted) continue
                        val name = state.optJSONObject("attributes")
                            ?.optString("friendly_name").orEmpty()
                        list.put(JSONObject().put("id", id).put("name", name.ifEmpty { id }))
                    }
                    JSONObject().put("entities", list)
                }
                done.countDown()
            }
        }
        val received = done.await(10, TimeUnit.SECONDS)
        return answer.takeIf { received }
            ?: JSONObject().put("error", "Home Assistant nie odpowiada")
    }

    override fun wallpaperSave(data: ByteArray): String? {
        Wallpaper.save(app, data)?.let { return it }
        return onMain {
            app.prefs.wallpaperMode = "photo"
            app.settingsChanged()
            AppLog.add("Zdjęcie tapety wgrane z przeglądarki")
            null
        }
    }

    override fun wallpaper(): ByteArray? = Wallpaper.bytes(app)

    override fun planSave(data: ByteArray): String? {
        Plan.save(app, data)?.let { return it }
        return onMain {
            app.entities.selectionChanged()
            app.settingsChanged()
            AppLog.add("Plan domu wgrany z przeglądarki")
            null
        }
    }

    private val cameraHttp by lazy { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }

    /** Kamery stacji i wybrane w ustawieniach; tylko te można oglądać w panelu. */
    private fun cameraIds(): List<String> = onMain {
        val ids = mutableListOf<String>()
        for (slot in 0 until Doors.COUNT) app.intercom.camera(slot)?.let { if (it !in ids) ids += it }
        for (id in app.prefs.selection(Group.CAMERAS)) if (id !in ids) ids += id
        ids
    }

    override fun cameras(): List<String> = cameraIds().map { id -> onMain { app.entities[id]?.name } ?: id }

    override fun camera(index: Int): ByteArray? {
        val id = cameraIds().getOrNull(index) ?: return null
        if (!app.prefs.configured) return null
        return try {
            val request = Request.Builder()
                .url("${app.prefs.haUrl}/api/camera_proxy/$id?width=1024&height=576")
                .header("Authorization", "Bearer ${app.prefs.token}")
                .build()
            cameraHttp.newCall(request).execute().use { if (it.isSuccessful) it.body?.bytes() else null }
        } catch (error: Exception) {
            null
        }
    }

    override fun diagnostics(): JSONObject {
        val live = onMain {
            val intercom = app.intercom
            JSONObject()
                .put(
                    "Home Assistant",
                    when (app.ha.status) {
                        HaClient.Status.ONLINE -> Lang.tr("połączono")
                        HaClient.Status.CONNECTING -> Lang.tr("łączenie")
                        HaClient.Status.OFFLINE -> Lang.tr("brak połączenia")
                        HaClient.Status.AUTH_FAILED -> Lang.tr("zły token")
                        HaClient.Status.OFF -> Lang.tr("wyłączone")
                    },
                )
                .put(Lang.tr("Domofon"), intercom.statusText())
                .put(Lang.tr("Głośnik"), app.localPlayer.statusText)
                .put(Lang.tr("Aktualizacja"), Lang.tr(update))
        }
        return Diagnostics.system(app)
            .put("status", live)
            .put("history", JSONArray(app.memory.lines.asReversed()))
            .put("highest", app.memory.highest)
            .put("log", AppLog.dump())
            .put("crash", app.prefs.lastCrash)
    }

    override fun logs(): String {
        val data = diagnostics()
        return buildString {
            for (section in listOf("app", "status", "storage", "memory", "permissions", "screen")) {
                appendLine("== $section ==")
                val values = data.getJSONObject(section)
                for (key in values.keys()) appendLine("$key: ${values.get(key)}")
                appendLine()
            }
            appendLine(Lang.tr("== pamięć (najnowsze na górze) =="))
            app.memory.lines.asReversed().forEach { appendLine(it) }
            appendLine()
            appendLine(Lang.tr("== dziennik =="))
            appendLine(data.getString("log"))
            appendLine()
            appendLine("== ostatnia awaria ==")
            appendLine(data.getString("crash"))
        }
    }

    override fun action(name: String): String? = when (name) {
        "reconnect" -> onMain {
            app.reconnect()
            Lang.tr("Łączę ponownie")
        }
        "test_ring" -> onMain {
            HaService.testRing(app)
            "Dzwonek za 10 s"
        }
        "clear_cache" -> if (updating) {
            Lang.tr("Trwa pobieranie aktualizacji, spróbuj później")
        } else {
            val folder = app.cacheDir
            val before = Diagnostics.size(folder)
            folder.listFiles()?.forEach { it.deleteRecursively() }
            val freed = (before - Diagnostics.size(folder)) / 1_048_576
            AppLog.add("Wyczyszczono cache: $freed MB")
            "Zwolniono $freed MB"
        }
        "wallpaper_clear" -> onMain {
            Wallpaper.clear(app)
            if (app.prefs.wallpaperMode == "photo") app.prefs.wallpaperMode = "scene"
            app.settingsChanged()
            Lang.tr("Usunięto zdjęcie")
        }
        "plan_clear" -> onMain {
            Plan.clear(app)
            app.prefs.planMode = Plan.OFF
            app.entities.selectionChanged()
            app.settingsChanged()
            Lang.tr("Usunięto plan")
        }
        "clear_crash" -> {
            app.prefs.lastCrash = ""
            Lang.tr("Usunięto zapis ostatniej awarii")
        }
        "show_app" -> onMain {
            open(Intent(app, MainActivity::class.java))
        }
        "show_factory" -> onMain {
            val other = Launcher.otherHomes(app).firstOrNull()
            if (other == null) "Nie znaleziono innego ekranu startowego" else attempt {
                Launcher.open(app, other, home = true)
            }
        }
        "show_android_settings" -> onMain { open(Intent(Settings.ACTION_SETTINGS)) }
        "launcher_off" -> onMain {
            Launcher.setEnabled(app, false)
            app.settingsChanged()
            Lang.tr("Przywrócono ekran startowy monitora")
        }
        "launcher_on" -> onMain {
            app.prefs.crashTimes = emptyList()
            Launcher.setEnabled(app, true)
            app.settingsChanged()
            Lang.tr("Włączono. Jeśli monitor zapyta, wybierz na nim MD Home.")
        }
        "check_update" -> startUpdate(debug = false, install = false)
        "install_update" -> startUpdate(debug = false, install = true)
        "install_debug" -> startUpdate(debug = true, install = true)
        "restart" -> {
            AppLog.add("Restart z panelu WWW")
            // Budzik uruchomi usługę po zamknięciu procesu; chwila na wysłanie odpowiedzi
            val pending = PendingIntent.getForegroundService(
                app, 3, Intent(app, HaService::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            app.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 3_000, pending
            )
            main.postDelayed({ exitProcess(0) }, 1_000)
            Lang.tr("Restartuję aplikację. Odśwież stronę za chwilę.")
        }
        else -> Chime.entries.firstOrNull { name == "preview_ring_${it.key}" }?.let { chime ->
            onMain {
                if (app.intercom.previewRing(chime)) Lang.tr("Gram na monitorze: %s", chime.title)
                else "Trwa dzwonek lub rozmowa"
            }
        }
    }

    private fun open(intent: Intent): String = attempt {
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun attempt(block: () -> Unit): String = try {
        block()
        // Android bez zgody na nakładkę po cichu blokuje otwieranie ekranów z tła
        Lang.tr(
            if (Settings.canDrawOverlays(app)) "Wysłano na monitor"
            else "Wysłano, ale bez zgody „Wyświetlanie nad innymi” monitor może to zablokować"
        )
    } catch (error: Exception) {
        Lang.tr("Nie udało się: %s", error.message)
    }

    @Synchronized
    private fun startUpdate(debug: Boolean, install: Boolean): String {
        if (updating) return Lang.tr("Aktualizacja już trwa: %s", Lang.tr(update))
        updating = true
        update = "sprawdzam…"
        thread(name = "web-update") {
            try {
                val info = if (debug) Updater.latestDebug() else Updater.latest()
                val local = Diagnostics.version(app)
                when {
                    info == null -> update = "nie ma wydania"
                    !debug && !Updater.isNewer(info.version, local) ->
                        update = Lang.tr("masz najnowszą wersję (%s)", local)
                    !install -> update = Lang.tr("dostępna wersja %s", info.version)
                    else -> {
                        val apk: File = Updater.download(app, info) { update = Lang.tr("pobieranie %d%%", it) }
                        main.post {
                            update = try {
                                Updater.install(app, apk)
                                if (Settings.canDrawOverlays(app)) {
                                    Lang.tr("pobrano, potwierdź instalację na monitorze")
                                } else {
                                    Lang.tr(
                                        "pobrano, ale bez zgody „Wyświetlanie nad innymi” " +
                                            "instalator może się nie otworzyć"
                                    )
                                }
                            } catch (error: Exception) {
                                Lang.tr("instalator: %s", error.message)
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                update = Lang.tr("błąd: %s", error.message)
                AppLog.add("Aktualizacja: ${error.message}")
            } finally {
                updating = false
            }
        }
        return Lang.tr("Rozpoczęto. Postęp widać w diagnostyce.")
    }

    /** Wykonuje na wątku głównym i czeka na wynik. */
    private fun <T> onMain(block: () -> T): T {
        val task = FutureTask(Callable { block() })
        main.post(task)
        return task.get(10, TimeUnit.SECONDS)
    }

    companion object {
        const val PORT = 8765

        fun addresses(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .joinToString(" lub ") { "http://${it.hostAddress}:$PORT" }
                .ifEmpty { null }
        } catch (error: Exception) {
            null
        }
    }
}
