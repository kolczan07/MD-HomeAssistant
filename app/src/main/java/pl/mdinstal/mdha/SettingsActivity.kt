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
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class SettingsActivity : BaseActivity() {
    private val main = Handler(Looper.getMainLooper())
    private var server: ConfigServer? = null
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
        load()
        findViewById<TextView>(R.id.text_update).text =
            "Wersja ${packageManager.getPackageInfo(packageName, 0).versionName}"
        click(R.id.button_back) { finish() }
        click(R.id.button_save) {
            save()
            toast("Zapisano, łączę z Home Assistant")
        }
        click(R.id.button_phone) { configureFromPhone() }
        click(R.id.button_test) {
            save()
            HaService.testRing(this)
            toast("Dzwonek za 10 s. Wróć teraz na ekran startowy monitora.")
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
    }

    override fun onStart() {
        super.onStart()
        main.post(refresh)
    }

    override fun onStop() {
        main.removeCallbacks(refresh)
        super.onStop()
    }

    override fun onDestroy() {
        server?.stop()
        super.onDestroy()
    }

    private fun load() {
        val prefs = app.prefs
        field(R.id.edit_url).setText(prefs.haUrl)
        // Zapisanych sekretów nie pokazujemy; puste pole zostawia je bez zmian
        field(R.id.edit_token).setText("")
        field(R.id.edit_token).hint = if (prefs.token.isEmpty()) "brak" else "zapisany"
        field(R.id.edit_door_host).setText(prefs.doorHost)
        field(R.id.edit_door_user).setText(prefs.doorUser)
        field(R.id.edit_door_password).setText("")
        field(R.id.edit_door_password).hint =
            if (prefs.doorPassword.isEmpty()) "brak" else "zapisane"
        field(R.id.edit_door_number).setText(prefs.doorNumber.toString())
        findViewById<CheckBox>(R.id.check_sub_stream).isChecked = prefs.subStream
        findViewById<CheckBox>(R.id.check_voice_mic).isChecked = prefs.voiceMic
        findViewById<SeekBar>(R.id.seek_volume).progress = prefs.ringVolume
        findViewById<CheckBox>(R.id.check_auto_talk).isChecked = prefs.autoTalk
        findViewById<SeekBar>(R.id.seek_sensitivity).progress = prefs.micSensitivity
        findViewById<CheckBox>(R.id.check_player).isChecked = prefs.playerEnabled
        field(R.id.edit_player_name).setText(prefs.playerName)
        field(R.id.edit_ma_address).setText(prefs.maAddress)
    }

    private fun save() {
        val prefs = app.prefs
        prefs.haUrl = value(R.id.edit_url)
        if (value(R.id.edit_token).isNotBlank()) prefs.token = value(R.id.edit_token)
        prefs.doorHost = value(R.id.edit_door_host)
        prefs.doorUser = value(R.id.edit_door_user)
        if (value(R.id.edit_door_password).isNotEmpty()) {
            prefs.doorPassword = value(R.id.edit_door_password)
        }
        prefs.doorNumber = value(R.id.edit_door_number).toIntOrNull() ?: 1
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
            "Kodu jeszcze nie ma. Włącz „Monitor jako głośnik”, naciśnij „Zapisz” i poczekaj, " +
                "aż stan pokaże połączenie."
        } else {
            "1. W Music Assistant: Ustawienia → Odtwarzacze → ${app.prefs.playerName} → " +
                "konfiguracja (parowanie).\n" +
                "2. Wklej kod. Skopiujesz go na telefonie: „Wpisz ustawienia z telefonu lub " +
                "komputera”, wpisz PIN i naciśnij „Zapisz”.\n\n$token"
        }
        AlertDialog.Builder(this)
            .setTitle("Parowanie z Music Assistant")
            .setMessage(message)
            .setPositiveButton("Zamknij", null)
            .show()
    }

    private fun switchHome() {
        if (Launcher.isEnabled(this)) {
            Launcher.setEnabled(this, false)
            toast("Przywrócono ekran startowy monitora")
            renderDiagnostics()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("MD Home jako ekran startowy")
            .setMessage(
                "Monitor będzie startował od razu w MD Home. Fabryczny ekran i inne aplikacje " +
                    "otworzysz przyciskiem „Aplikacje”. Wyłączysz to tutaj; po serii awarii " +
                    "wyłączy się samo."
            )
            .setPositiveButton("Włącz") { _, _ ->
                app.prefs.crashTimes = emptyList()
                Launcher.setEnabled(this, true)
                // System potrzebuje chwili, aby zauważyć nowy ekran startowy
                main.postDelayed({ if (!isDestroyed) Launcher.askToBeDefault(this) }, 500)
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    private fun findUpdate(debug: Boolean) {
        val status = findViewById<TextView>(R.id.text_update)
        status.text = if (debug) "Szukam pliku debug…" else "Sprawdzam…"
        val local = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        thread(name = "update-check") {
            val result = runCatching { if (debug) Updater.latestDebug() else Updater.latest() }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val info = result.getOrNull()
                val error = result.exceptionOrNull()
                if (error != null) AppLog.add("Aktualizacja: ${error.message}")
                status.text = when {
                    error != null -> "Nie udało się sprawdzić: ${error.message ?: "brak sieci"}"
                    info == null -> if (debug) "Nie ma wydania debug" else "Nie ma jeszcze żadnego wydania"
                    !debug && !Updater.isNewer(info.version, local) ->
                        "Masz najnowszą wersję ($local)"
                    else -> "Wersja $local"
                }
                if (info != null && (debug || Updater.isNewer(info.version, local))) {
                    if (debug) UpdateDialog.show(this, info, "Wersja debug")
                    else UpdateDialog.show(this, info)
                }
            }
        }
    }

    private fun configureFromPhone() {
        val address = ConfigServer.localAddress()
        val config = ConfigServer({ app.prefs.pairingToken }) { fields ->
            main.post {
                val prefs = app.prefs
                fields["ha_url"]?.let { prefs.haUrl = it }
                fields["token"]?.let { prefs.token = it }
                fields["door_host"]?.let { prefs.doorHost = it }
                fields["door_user"]?.let { prefs.doorUser = it }
                fields["door_password"]?.let { prefs.doorPassword = it }
                fields["ma_address"]?.let { prefs.maAddress = it }
                AppLog.add("Ustawienia zapisane z przeglądarki")
                app.reconnect()
                load()
                toast("Zapisano ustawienia z przeglądarki")
            }
        }
        if (address == null || !config.start()) {
            toast("Nie można uruchomić. Sprawdź sieć monitora.")
            return
        }
        server = config
        AlertDialog.Builder(this)
            .setTitle("Konfiguracja z telefonu lub komputera")
            .setMessage(
                "Będąc w tej samej sieci, otwórz w przeglądarce:\n\n$address\n\n" +
                    "PIN: ${config.pin}\n\nPo zapisaniu zamknij to okno."
            )
            .setPositiveButton("Zamknij", null)
            .setOnDismissListener {
                config.stop()
                server = null
            }
            .show()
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
            toast("Monitor nie ma tego ekranu w ustawieniach")
        }
    }

    private fun renderDiagnostics() {
        val microphone = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val ha = when (app.ha.status) {
            HaClient.Status.ONLINE -> "połączono"
            HaClient.Status.CONNECTING -> "łączenie"
            HaClient.Status.OFFLINE -> "brak połączenia"
            HaClient.Status.AUTH_FAILED -> "zły token"
            HaClient.Status.OFF -> "wyłączone"
        }
        val intercom = app.intercom
        val door = when {
            intercom.problem.isNotEmpty() -> intercom.problem
            !intercom.ready -> "oczekiwanie"
            intercom.registered -> "furtka zarejestrowana"
            else -> "furtka niezarejestrowana"
        }
        val home = Launcher.isEnabled(this)
        findViewById<Button>(R.id.button_home).text =
            if (home) "Przywróć ekran startowy monitora" else "Ustaw MD Home jako ekran startowy"
        findViewById<TextView>(R.id.text_player_status).text =
            "Głośnik: ${app.localPlayer.status}"
        val crash = app.prefs.lastCrash
        findViewById<TextView>(R.id.text_diagnostics).text = buildString {
            appendLine("Wersja $version · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}")
            appendLine("Procesor: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Home Assistant: $ha")
            appendLine("Domofon: $door")
            appendLine("Mikrofon: ${if (microphone) "zgoda jest" else "brak zgody"}")
            val overlay = Settings.canDrawOverlays(this@SettingsActivity)
            appendLine("Wyświetlanie nad innymi: ${if (overlay) "zgoda jest" else "brak zgody"}")
            appendLine("Ekran startowy systemu: ${Launcher.currentHome(this@SettingsActivity)}")
            appendLine()
            appendLine("Pamięć (najnowsze na górze, najwięcej od startu: ${app.memory.highest} MB):")
            app.memory.lines.asReversed().take(25).forEach { appendLine(it) }
            appendLine()
            appendLine("Dziennik:")
            appendLine(AppLog.dump())
            if (crash.isNotEmpty()) {
                appendLine()
                appendLine("Ostatnia awaria:")
                append(crash)
            }
        }
    }

    private fun field(id: Int) = findViewById<EditText>(id)

    private fun value(id: Int) = field(id).text.toString()

    private fun click(id: Int, action: () -> Unit) {
        findViewById<Button>(id).setOnClickListener { action() }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
