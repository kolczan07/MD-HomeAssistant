package pl.mdinstal.mdha

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import pl.mdinstal.mdha.web.WebAuth
import kotlin.concurrent.thread

class SettingsActivity : BaseActivity() {
    override val usesWallpaper get() = false

    private val main = Handler(Looper.getMainLooper())
    private var loaded = -1
    private var tab = R.id.tab_connection
    private val chimes = HashMap<Chime, Button>()
    private var chimeDoor = 0

    /** Pola jednego wejścia na stronie „Domofon”. */
    private class DoorFields(
        val name: Int, val host: Int, val number: Int, val user: Int, val password: Int,
        val ringTab: Int,
    )

    private val doorFields = listOf(
        DoorFields(
            R.id.edit_door_name, R.id.edit_door_host, R.id.edit_door_number,
            R.id.edit_door_user, R.id.edit_door_password, R.id.ring_door_1,
        ),
        DoorFields(
            R.id.edit_door2_name, R.id.edit_door2_host, R.id.edit_door2_number,
            R.id.edit_door2_user, R.id.edit_door2_password, R.id.ring_door_2,
        ),
    )
    private val refresh = object : Runnable {
        override fun run() {
            renderDiagnostics()
            main.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bez pełnego ekranu klawiatura nie zasłania pól
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setContentView(R.layout.activity_settings)
        setUpTabs(savedInstanceState?.getInt(STATE_TAB) ?: R.id.tab_connection)
        setUpChimes()
        setUpLook()
        load()
        findViewById<TextView>(R.id.text_update).text =
            Lang.tr("Wersja %s", packageManager.getPackageInfo(packageName, 0).versionName)
        click(R.id.button_back) { finish() }
        click(R.id.button_save) {
            save()
            toast(Lang.tr("Zapisano, łączę z Home Assistant"))
        }
        click(R.id.button_phone) { showWebPanel() }
        click(R.id.button_test) {
            save()
            HaService.testRing(this)
            toast(Lang.tr("Dzwonek za 10 s. Wróć teraz na ekran startowy monitora."))
        }
        click(R.id.button_microphone) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        click(R.id.button_overlay) { openOverlaySettings() }
        click(R.id.button_entities) { startActivity(SelectActivity.intent(this, Group.LIGHTS)) }
        click(R.id.button_home) { switchHome() }
        click(R.id.button_pairing) { showPairing() }
        findViewById<CheckBox>(R.id.check_player).setOnClickListener {
            save()
            // Odtwarzacz działa w usłudze razem z domofonem
            HaService.start(this)
        }
        click(R.id.button_update) { findUpdate(debug = false) }
        click(R.id.button_debug) { findUpdate(debug = true) }
        click(R.id.button_mood_probe) {
            // Wynik pokazuje okno z przewijanym tekstem, bo dziennik w ustawieniach jest krótki
            toast(Lang.tr("Sprawdzam…"))
            thread(name = "mood-probe") {
                val report = runCatching { MoodProbe.run(this) + "\n" + MoodProbe.dig(this) }
                    .getOrElse { "błąd: ${it.javaClass.simpleName}: ${it.message}" }
                AppLog.add("Mood Light: ${report.lines().size} linii")
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    val view = TextView(this).apply {
                        text = report
                        textSize = 11f
                        setTextIsSelectable(true)
                        setPadding(24, 16, 24, 16)
                    }
                    AlertDialog.Builder(this)
                        .setTitle(Lang.tr("Szukaj Mood Light"))
                        .setView(ScrollView(this).apply { addView(view) })
                        .setPositiveButton(Lang.tr("Zamknij"), null)
                        .show()
                }
            }
        }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, tab)
    }

    /** Kategoria po lewej → strona po prawej i to, czy ma pola do zapisania. */
    private val pages = listOf(
        Triple(R.id.tab_connection, R.id.page_connection, true),
        Triple(R.id.tab_door, R.id.page_door, true),
        Triple(R.id.tab_ring, R.id.page_ring, true),
        Triple(R.id.tab_items, R.id.page_items, false),
        Triple(R.id.tab_music, R.id.page_music, true),
        Triple(R.id.tab_look, R.id.page_look, false),
        Triple(R.id.tab_system, R.id.page_system, false),
        Triple(R.id.tab_diagnostics, R.id.page_diagnostics, false),
    )

    private fun setUpTabs(first: Int) {
        for ((button, _, _) in pages) click(button) { select(button) }
        select(first)
    }

    private fun select(next: Int) {
        tab = next
        for ((button, page, savable) in pages) {
            val active = button == next
            mark(findViewById(button), active)
            findViewById<View>(page).visibility = if (active) View.VISIBLE else View.GONE
            if (active) {
                findViewById<View>(R.id.button_save).visibility =
                    if (savable) View.VISIBLE else View.GONE
            }
        }
    }

    private fun mark(button: Button, active: Boolean) {
        button.setBackgroundResource(if (active) R.drawable.bg_orange else R.drawable.bg_secondary)
        button.setTextColor(themed(if (active) R.attr.mdOnAccent else R.attr.mdText))
    }

    private fun setUpChimes() {
        doorFields.forEachIndexed { slot, fields ->
            click(fields.ringTab) {
                chimeDoor = slot
                markChimes()
            }
        }
        val list = findViewById<LinearLayout>(R.id.ring_sounds)
        for (items in Chime.entries.chunked(3)) {
            val row = LinearLayout(this)
            for (chime in items) {
                val button = layoutInflater.inflate(R.layout.item_chime, row, false) as Button
                button.text = chime.title
                button.setOnClickListener { chooseChime(chime) }
                row.addView(button)
                chimes[chime] = button
            }
            list.addView(row)
        }
    }

    private val themeButtons = HashMap<Themes.Base, Button>()
    private val sceneButtons = HashMap<String, Button>()
    private val accentSwatches = HashMap<Themes.Accent, View>()

    // Wygląd zmienia się od razu, bez przycisku „Zapisz”
    private fun setUpLook() {
        // Nazwy języków zostają we własnych językach, żeby dało się je rozpoznać
        val languages = findViewById<LinearLayout>(R.id.look_language)
        for ((code, title) in listOf("pl" to "Polski", "en" to "English")) {
            val button = layoutInflater.inflate(R.layout.item_chime, languages, false) as Button
            button.text = title
            button.setOnClickListener {
                if (app.prefs.language == code) return@setOnClickListener
                app.prefs.language = code
                recreate()
            }
            mark(button, app.prefs.language == code)
            languages.addView(button)
        }
        val themes = findViewById<LinearLayout>(R.id.look_themes)
        for (base in Themes.Base.entries) {
            val button = layoutInflater.inflate(R.layout.item_chime, themes, false) as Button
            button.text = base.title
            button.setOnClickListener {
                if (app.prefs.theme == base.key) return@setOnClickListener
                app.prefs.theme = base.key
                recreate()
            }
            themes.addView(button)
            themeButtons[base] = button
        }
        val accents = findViewById<LinearLayout>(R.id.look_accents)
        val density = resources.displayMetrics.density
        val size = (48 * density).toInt()
        // Paleta w dwóch rzędach; wybrany kolor ma obwódkę
        for (colors in Themes.Accent.entries.chunked(8)) {
            val row = LinearLayout(this)
            row.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            for (accent in colors) {
                val swatch = View(this)
                swatch.layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (12 * density).toInt()
                    bottomMargin = (12 * density).toInt()
                }
                swatch.contentDescription = accent.title
                swatch.setOnClickListener {
                    if (app.prefs.accent == accent.key) return@setOnClickListener
                    app.prefs.accent = accent.key
                    recreate()
                }
                row.addView(swatch)
                accentSwatches[accent] = swatch
            }
            accents.addView(row)
        }
        val scenes = findViewById<LinearLayout>(R.id.look_scenes)
        val choices = Scenes.Scene.entries.map { it.key to it.title } + (PHOTO to Lang.tr("Własne zdjęcie"))
        for (items in choices.chunked(3)) {
            val row = LinearLayout(this)
            for ((key, title) in items) {
                val button = layoutInflater.inflate(R.layout.item_chime, row, false) as Button
                button.text = title
                button.setOnClickListener { chooseWallpaper(key) }
                row.addView(button)
                sceneButtons[key] = button
            }
            scenes.addView(row)
        }
        click(R.id.button_photo_remove) {
            Wallpaper.clear(this)
            if (app.prefs.wallpaperMode == "photo") app.prefs.wallpaperMode = "scene"
            app.settingsChanged()
            markLook()
        }
        findViewById<CheckBox>(R.id.check_wallpaper_everywhere).setOnClickListener {
            app.prefs.wallpaperEverywhere = (it as CheckBox).isChecked
            toast(Lang.tr("Tapeta na pozostałych ekranach pojawi się po ich ponownym otwarciu"))
        }
    }

    private fun chooseWallpaper(key: String) {
        if (key == PHOTO) {
            if (!Wallpaper.hasPhoto(this)) {
                toast(Lang.tr("Zdjęcie wgrasz w panelu WWW, w zakładce „Wygląd”"))
                return
            }
            app.prefs.wallpaperMode = "photo"
        } else {
            app.prefs.wallpaperMode = "scene"
            app.prefs.wallpaperScene = key
        }
        markLook()
    }

    private fun markLook() {
        val prefs = app.prefs
        for ((base, button) in themeButtons) mark(button, base.key == prefs.theme)
        val photo = prefs.wallpaperMode == "photo" && Wallpaper.hasPhoto(this)
        for ((key, button) in sceneButtons) {
            mark(button, if (key == PHOTO) photo else !photo && key == prefs.wallpaperScene)
        }
        for ((accent, swatch) in accentSwatches) {
            swatch.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(accent.swatch)
                if (accent.key == prefs.accent) {
                    setStroke((4 * resources.displayMetrics.density).toInt(), themed(R.attr.mdText))
                }
            }
        }
        val address = WebPanel.addresses()
        findViewById<TextView>(R.id.text_photo_hint).text = when {
            Wallpaper.hasPhoto(this) -> Lang.tr("Własne zdjęcie jest wgrane.")
            address != null -> Lang.tr("Własne zdjęcie wgrasz w panelu WWW, zakładka „Wygląd”: %s", address)
            else -> Lang.tr("Własne zdjęcie wgrasz w panelu WWW (wymaga sieci monitora).")
        }
        findViewById<View>(R.id.button_photo_remove).visibility =
            if (Wallpaper.hasPhoto(this)) View.VISIBLE else View.GONE
        findViewById<CheckBox>(R.id.check_wallpaper_everywhere).isChecked =
            prefs.wallpaperEverywhere
    }

    // Wybór zapisuje się od razu i od razu go słychać
    private fun chooseChime(chime: Chime) {
        app.prefs.door(chimeDoor).chime = chime.key
        markChimes()
        val volume = findViewById<SeekBar>(R.id.seek_volume).progress
        if (!app.intercom.previewRing(chime, volume)) toast(Lang.tr("Odsłuch po zakończeniu rozmowy"))
    }

    private fun markChimes() {
        // Z jedną stacją nie ma czego przełączać
        val single = app.intercom.present.size < 2
        if (single) chimeDoor = app.intercom.present.first()
        findViewById<View>(R.id.ring_doors).visibility = if (single) View.GONE else View.VISIBLE
        doorFields.forEachIndexed { slot, fields ->
            val tab = findViewById<Button>(fields.ringTab)
            tab.text = app.prefs.door(slot).name
            mark(tab, slot == chimeDoor)
        }
        val current = Chime.of(app.prefs.door(chimeDoor).chime)
        for ((chime, button) in chimes) mark(button, chime == current)
    }

    override fun onStart() {
        super.onStart()
        app.onSettingsChanged = { load() }
        // Bez zmian z zewnątrz nie ruszamy pól, żeby nie zgubić niezapisanego tekstu
        if (loaded != app.settingsVersion) load()
        main.post(refresh)
    }

    override fun onStop() {
        main.removeCallbacks(refresh)
        app.onSettingsChanged = null
        super.onStop()
    }

    private fun load() {
        loaded = app.settingsVersion
        val prefs = app.prefs
        field(R.id.edit_url).setText(prefs.haUrl)
        // Zapisanych sekretów nie pokazujemy; puste pole zostawia je bez zmian
        field(R.id.edit_token).setText("")
        field(R.id.edit_token).hint = if (prefs.token.isEmpty()) "brak" else "zapisany"
        doorFields.forEachIndexed { slot, fields ->
            val door = prefs.door(slot)
            field(fields.name).setText(door.name)
            field(fields.host).setText(door.host)
            field(fields.user).setText(door.user)
            field(fields.password).setText("")
            field(fields.password).hint = if (door.password.isEmpty()) "brak" else "zapisane"
            field(fields.number).setText(door.number.toString())
        }
        findViewById<CheckBox>(R.id.check_sub_stream).isChecked = prefs.subStream
        findViewById<CheckBox>(R.id.check_voice_mic).isChecked = prefs.voiceMic
        findViewById<SeekBar>(R.id.seek_volume).progress = prefs.ringVolume
        findViewById<CheckBox>(R.id.check_auto_talk).isChecked = prefs.autoTalk
        findViewById<SeekBar>(R.id.seek_sensitivity).progress = prefs.micSensitivity
        findViewById<CheckBox>(R.id.check_player).isChecked = prefs.playerEnabled
        field(R.id.edit_player_name).setText(prefs.playerName)
        field(R.id.edit_ma_address).setText(prefs.maAddress)
        markChimes()
        markLook()
    }

    private fun save() {
        val prefs = app.prefs
        prefs.haUrl = value(R.id.edit_url)
        if (value(R.id.edit_token).isNotBlank()) prefs.token = value(R.id.edit_token)
        doorFields.forEachIndexed { slot, fields ->
            val door = prefs.door(slot)
            door.name = value(fields.name)
            door.host = value(fields.host)
            door.user = value(fields.user)
            if (value(fields.password).isNotEmpty()) door.password = value(fields.password)
            door.number = value(fields.number).toIntOrNull() ?: 1
        }
        prefs.subStream = findViewById<CheckBox>(R.id.check_sub_stream).isChecked
        prefs.voiceMic = findViewById<CheckBox>(R.id.check_voice_mic).isChecked
        prefs.ringVolume = findViewById<SeekBar>(R.id.seek_volume).progress
        prefs.autoTalk = findViewById<CheckBox>(R.id.check_auto_talk).isChecked
        prefs.micSensitivity = findViewById<SeekBar>(R.id.seek_sensitivity).progress
        prefs.playerEnabled = findViewById<CheckBox>(R.id.check_player).isChecked
        prefs.playerName = value(R.id.edit_player_name)
        prefs.maAddress = value(R.id.edit_ma_address)
        app.reconnect()
        load()
    }

    private fun showPairing() {
        val token = app.prefs.pairingToken
        val message = if (token.isEmpty()) {
            Lang.tr("Kodu jeszcze nie ma. Włącz „Monitor jako głośnik”, naciśnij „Zapisz” i poczekaj, aż stan pokaże połączenie.")
        } else {
            Lang.tr("1. W Music Assistant: Ustawienia → Odtwarzacze → %s → konfiguracja (parowanie).\n", app.prefs.playerName) +
                Lang.tr("2. Wklej kod. Skopiujesz go w panelu WWW, w zakładce „Muzyka”.\n\n%s", token)
        }
        AlertDialog.Builder(this)
            .setTitle(Lang.tr("Parowanie z Music Assistant"))
            .setMessage(message)
            .setPositiveButton(Lang.tr("Zamknij"), null)
            .show()
    }

    private fun switchHome() {
        if (Launcher.isEnabled(this)) {
            Launcher.setEnabled(this, false)
            toast(Lang.tr("Przywrócono ekran startowy monitora"))
            renderDiagnostics()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(Lang.tr("MD Home jako ekran startowy"))
            .setMessage(
                Lang.tr("Monitor będzie startował od razu w MD Home. Fabryczny ekran i inne aplikacje otworzysz przyciskiem „Aplikacje”. Wyłączysz to tutaj; po serii awarii wyłączy się samo.")
            )
            .setPositiveButton(Lang.tr("Włącz")) { _, _ ->
                app.prefs.crashTimes = emptyList()
                Launcher.setEnabled(this, true)
                // System potrzebuje chwili, aby zauważyć nowy ekran startowy
                main.postDelayed({ if (!isDestroyed) Launcher.askToBeDefault(this) }, 500)
            }
            .setNegativeButton(Lang.tr("Anuluj"), null)
            .show()
    }

    private fun findUpdate(debug: Boolean) {
        val status = findViewById<TextView>(R.id.text_update)
        status.text = if (debug) Lang.tr("Szukam pliku debug…") else Lang.tr("Sprawdzam…")
        val local = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        thread(name = "update-check") {
            val result = runCatching { if (debug) Updater.latestDebug() else Updater.latest() }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val info = result.getOrNull()
                val error = result.exceptionOrNull()
                if (error != null) AppLog.add("Aktualizacja: ${error.message}")
                status.text = when {
                    error != null -> Lang.tr("Nie udało się sprawdzić: %s", error.message ?: Lang.tr("brak sieci"))
                    info == null -> Lang.tr(if (debug) "Nie ma wydania debug" else "Nie ma jeszcze żadnego wydania")
                    !debug && !Updater.isNewer(info.version, local) ->
                        Lang.tr("Masz najnowszą wersję (%s)", local)
                    else -> Lang.tr("Wersja %s", local)
                }
                if (info != null && (debug || Updater.isNewer(info.version, local))) {
                    if (debug) UpdateDialog.show(this, info, Lang.tr("Wersja debug"))
                    else UpdateDialog.show(this, info)
                }
            }
        }
    }

    private fun showWebPanel() {
        val address = WebPanel.addresses()
        if (!app.web.start() || address == null) {
            toast(Lang.tr("Nie można uruchomić panelu. Sprawdź sieć monitora."))
            return
        }
        val auth = app.web.auth
        val access = when {
            auth.open -> Lang.tr("Panel działa bez hasła.")
            auth.configured -> Lang.tr("Zaloguj się swoim hasłem.")
            else -> Lang.tr("Ustaw hasło albo wybierz pracę bez hasła, tutaj lub w przeglądarce.")
        }
        val hasPassword = auth.configured && !auth.open
        val dialog = AlertDialog.Builder(this)
            .setTitle(Lang.tr("Panel WWW"))
            .setMessage(Lang.tr("Będąc w tej samej sieci, otwórz w przeglądarce:\n\n%s\n\n%s", address, access))
            .setPositiveButton(Lang.tr(if (hasPassword) "Zmień hasło" else "Ustaw hasło")) { _, _ ->
                askPassword()
            }
            .setNegativeButton(Lang.tr("Zamknij"), null)
        if (!auth.open) {
            dialog.setNeutralButton(Lang.tr("Bez hasła")) { _, _ -> setPassword("") }
        }
        dialog.show()
    }

    private fun askPassword() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = Lang.tr("co najmniej %d znaków", WebAuth.MIN_PASSWORD)
        }
        AlertDialog.Builder(this)
            .setTitle(Lang.tr("Hasło panelu WWW"))
            .setView(input)
            .setPositiveButton(Lang.tr("Zapisz")) { _, _ ->
                val password = input.text.toString()
                // Puste pole nie może po cichu wyłączyć hasła
                if (password.isEmpty()) toast(Lang.tr("Nie wpisano hasła, nic nie zmieniono"))
                else setPassword(password)
            }
            .setNegativeButton(Lang.tr("Anuluj"), null)
            .show()
    }

    private fun setPassword(password: String) {
        // Liczenie skrótu trwa chwilę
        thread(name = "web-password") {
            val error = app.web.auth.setFromMonitor(password)
            val done = Lang.tr(if (password.isEmpty()) "Panel działa bez hasła" else "Hasło zapisane")
            runOnUiThread { toast(error ?: done) }
        }
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
            )
        } catch (error: Exception) {
            AppLog.add("Brak ekranu zgody na nakładkę: ${error.message}")
            toast(Lang.tr("Monitor nie ma tego ekranu w ustawieniach"))
        }
    }

    private fun renderDiagnostics() {
        val microphone = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val ha = when (app.ha.status) {
            HaClient.Status.ONLINE -> Lang.tr("połączono")
            HaClient.Status.CONNECTING -> Lang.tr("łączenie")
            HaClient.Status.OFFLINE -> Lang.tr("brak połączenia")
            HaClient.Status.AUTH_FAILED -> Lang.tr("zły token")
            HaClient.Status.OFF -> Lang.tr("wyłączone")
        }
        val door = app.intercom.statusText()
        val home = Launcher.isEnabled(this)
        findViewById<Button>(R.id.button_home).text =
            Lang.tr(if (home) "Przywróć ekran startowy monitora" else "Ustaw MD Home jako ekran startowy")
        findViewById<TextView>(R.id.text_connection_status).text = Lang.tr("Stan połączenia: %s", ha)
        findViewById<TextView>(R.id.text_door_status).text = Lang.tr("Domofon: %s", door)
        findViewById<TextView>(R.id.text_web_address).text =
            WebPanel.addresses()?.let { Lang.tr("Więcej opcji w przeglądarce: %s", it) } ?: Lang.tr("Brak sieci")
        findViewById<TextView>(R.id.text_player_status).text =
            Lang.tr("Głośnik: %s", app.localPlayer.statusText)
        val crash = app.prefs.lastCrash
        findViewById<TextView>(R.id.text_diagnostics).text = buildString {
            appendLine(Lang.tr("Wersja %s · Android %s · %s", version, Build.VERSION.RELEASE, Build.MODEL))
            appendLine(Lang.tr("Procesor: %s", Build.SUPPORTED_ABIS.joinToString()))
            appendLine("Home Assistant: $ha")
            appendLine(Lang.tr("Domofon: %s", door))
            appendLine(Lang.tr("Mikrofon: %s", Lang.tr(if (microphone) "zgoda jest" else "brak zgody")))
            val overlay = Settings.canDrawOverlays(this@SettingsActivity)
            appendLine(Lang.tr("Wyświetlanie nad innymi: %s", Lang.tr(if (overlay) "zgoda jest" else "brak zgody")))
            appendLine(Lang.tr("Ekran startowy systemu: %s", Launcher.currentHome(this@SettingsActivity)))
            appendLine()
            appendLine(Lang.tr("Pamięć (najnowsze na górze, najwięcej od startu: %d MB):", app.memory.highest))
            app.memory.lines.asReversed().take(25).forEach { appendLine(it) }
            appendLine()
            appendLine(Lang.tr("Dziennik:"))
            appendLine(AppLog.dump())
            if (crash.isNotEmpty()) {
                appendLine()
                appendLine(Lang.tr("Ostatnia awaria:"))
                append(crash)
            }
        }
    }

    private fun field(id: Int) = findViewById<EditText>(id)

    private fun value(id: Int) = field(id).text.toString()

    private fun click(id: Int, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener { action() }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val STATE_TAB = "tab"
        const val PHOTO = "photo"
    }
}
