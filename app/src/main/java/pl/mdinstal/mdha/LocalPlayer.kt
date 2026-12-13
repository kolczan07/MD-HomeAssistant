package pl.mdinstal.mdha

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.music_assistant.sendspin.SendspinPlayer
import io.music_assistant.sendspin.android.AndroidDecoderFactory
import io.music_assistant.sendspin.android.AudioTrackSink
import io.music_assistant.sendspin.android.ElapsedRealtimeClock
import io.music_assistant.sendspin.android.SharedPreferencesSendspinKeyStore
import io.music_assistant.sendspin.android.connectivityOnline
import io.music_assistant.sendspin.android.sendspinAudioDispatcher
import io.music_assistant.sendspin.api.AudioCodec
import io.music_assistant.sendspin.api.DeviceInfo
import io.music_assistant.sendspin.api.Endpoint
import io.music_assistant.sendspin.api.FailureCause
import io.music_assistant.sendspin.api.LocalPlayerConfig
import io.music_assistant.sendspin.api.PlayerState
import io.music_assistant.sendspin.api.SendspinDeps
import io.music_assistant.sendspin.api.SendspinPlayer as Player
import io.music_assistant.sendspin.api.WireVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Monitor jako głośnik Music Assistant (protokół Sendspin, biblioteka od twórców MA).
 * Na czas dzwonka i rozmowy muzyka milknie. Działa na wątku głównym.
 */
class LocalPlayer(private val app: App) {
    private val scope = MainScope()
    private val config = MutableStateFlow<LocalPlayerConfig?>(null)
    private var player: Player? = null
    private var watcher: Job? = null
    private var held = false
    private val volume by lazy { MonitorVolume(AndroidVolume(app)) }
    private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    /** Stan w języku interfejsu; [status] zostaje po polsku. */
    val statusText: String
        get() = when {
            status.startsWith("połączony z ") -> Lang.tr("połączony z %s", status.removePrefix("połączony z "))
            status.startsWith("błąd: ") -> Lang.tr("błąd: %s", status.removePrefix("błąd: "))
            else -> Lang.tr(status)
        }

    /** Opis stanu do pokazania w ustawieniach. */
    var status = "wyłączony"
        private set

    init {
        app.intercom.addListener {
            val phase = app.intercom.phase
            held = phase == Intercom.Phase.RINGING || phase == Intercom.Phase.MINE
            player?.hold(held)
            if (player != null) volume.held = held
        }
    }

    /** Włącza, wyłącza albo przestawia odtwarzacz zgodnie z ustawieniami. */
    fun apply() {
        watcher?.cancel()
        watcher = null
        val server = MusicServer.parse(app.prefs.maAddress, app.prefs.haUrl)
        if (!app.prefs.playerEnabled || server == null) {
            config.value = null
            status = if (app.prefs.playerEnabled) "brak adresu Music Assistant" else "wyłączony"
            return
        }
        watcher = scope.launch {
            try {
                create()
                // Głośność zmienioną na monitorze zgłaszamy do Music Assistant
                launch {
                    while (true) {
                        volume.refresh()
                        delay(1_000)
                    }
                }
                watch(server)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                // Kłopot z odtwarzaczem nie może zabrać domofonu
                status = "błąd: ${error.message}"
                AppLog.add("Głośnik: $error")
            }
        }
    }

    fun stop() {
        watcher?.cancel()
        watcher = null
        config.value = null
        status = "wyłączony"
    }

    private fun create() {
        if (player != null) return
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
        volume.held = held
        val deps = SendspinDeps(
            sink = MutableSink(AudioTrackSink(app, ElapsedRealtimeClock)) { volume.level.value.muted },
            decoders = AndroidDecoderFactory(),
            keyStore = SharedPreferencesSendspinKeyStore(app),
            httpClient = HttpClient(OkHttp),
            online = connectivityOnline(app, scope),
            // Kod parowania zapamiętujemy; użytkownik wkleja go w Music Assistant
            approvePairing = { token -> app.prefs.pairingToken = token },
            audioDispatcher = sendspinAudioDispatcher(),
            deviceInfo = DeviceInfo("MD Home", "MD-INSTAL", version),
            clock = ElapsedRealtimeClock,
            volume = volume,
        )
        player = SendspinPlayer(config, deps, scope).also { it.hold(held) }
    }

    /** Pilnuje połączenia: po aktualizacji MA zmienia odmianę protokołu, po błędzie ponawia. */
    private suspend fun watch(server: MusicServer) {
        var asked = 0L
        var logged = ""
        while (true) {
            val state = player?.state?.value
            val now = System.currentTimeMillis()
            if (config.value == null || now - asked > 60_000) {
                asked = now
                val wire = withContext(Dispatchers.IO) { askWire(server) }
                if (wire != null) {
                    config.value = LocalPlayerConfig(
                        endpoint = Endpoint.WebSocket(server.playerUrl, wire),
                        deviceName = app.prefs.playerName,
                        codecPreference = listOf(AudioCodec.FLAC, AudioCodec.OPUS, AudioCodec.PCM),
                        bufferSeconds = 5,
                        userDelayMs = 0,
                    )
                }
            }
            status = if (config.value == null) {
                "Music Assistant nie odpowiada pod ${server.host}:${server.webPort}"
            } else {
                describe(player?.state?.value)
            }
            if (status != logged) {
                logged = status
                AppLog.add("Głośnik: $status")
            }
            if (state is PlayerState.Failed) {
                // Biblioteka rezygnuje do zmiany konfiguracji, więc po chwili zaczynamy od nowa
                delay(30_000)
                config.value = null
            }
            delay(if (config.value == null) 10_000 else 2_000)
        }
    }

    private fun askWire(server: MusicServer): WireVersion? = try {
        http.newCall(Request.Builder().url(server.infoUrl).build()).execute().use { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body == null) null
            else when (MusicServer.newWire(JSONObject(body))) {
                true -> WireVersion.SPEC_1_0
                false -> WireVersion.LEGACY_9
                null -> null
            }
        }
    } catch (error: Exception) {
        null
    }

    private fun describe(state: PlayerState?): String = when (state) {
        null, PlayerState.Disabled -> "uruchamianie"
        is PlayerState.Connecting -> "łączenie"
        is PlayerState.Connected -> "połączony z ${state.serverName}"
        is PlayerState.Reconnecting -> "ponawianie połączenia"
        is PlayerState.Failed -> when (state.cause) {
            FailureCause.Unauthorized, FailureCause.Unpaired -> "wymaga parowania w Music Assistant"
            FailureCause.IncompatibleProtocol -> "niezgodna wersja Music Assistant"
            FailureCause.ServerRejected -> "serwer odrzucił połączenie"
            FailureCause.SetupFailed -> "nie udało się uruchomić na tym monitorze"
        }
    }
}
