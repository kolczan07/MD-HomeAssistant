package pl.mdinstal.mdha

import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

private const val DOMAIN = "hikvision_virtual_indoor_station"
private const val TEST_ID = "test"

/** Stan domofonu i polecenia do integracji. Działa na wątku głównym. */
class Intercom(private val app: App, private val ha: HaClient, private val prefs: Prefs) {
    enum class Phase { IDLE, RINGING, MINE, ELSEWHERE }

    data class Call(val id: String, val state: String, val endReason: String)

    fun interface Listener {
        fun onIntercom()
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val player = VoicePlayer()
    private val microphone = Microphone()
    private val ringer = Ringer(app)

    /** Wywoływane przy nowym dzwonku i gdy przestaje dzwonić (ustawia je usługa). */
    var onRingStarted: () -> Unit = {}
    var onRingStopped: () -> Unit = {}

    private var entryId: String? = null
    var cameraEntity: String? = null
        private set
    private var stateSubscription: HaClient.Subscription? = null
    private var listenSubscription: HaClient.Subscription? = null
    private var talkSubscription: HaClient.Subscription? = null

    var ready = false
        private set
    var problem = ""
        private set
    var registered = false
        private set
    var hasSpeaker = false
        private set
    var talking = false
        private set

    /** Krótki komunikat dla użytkownika, np. „Furtka otwarta”. */
    var notice = ""
        private set

    private var realCall: Call? = null
    private var testCall: Call? = null
    private var myCallId: String? = null
    private var rungId: String? = null
    private var ringing = false

    private val refresh = Runnable { refreshSubscription() }
    private val rediscover = Runnable { discover() }
    private val clearNotice = Runnable { notice = ""; changed() }
    private val endTest = Runnable { finishTest() }

    val call: Call?
        get() = realCall?.takeIf { it.state != "ended" } ?: testCall ?: realCall

    val phase: Phase
        get() {
            val current = call ?: return Phase.IDLE
            return when (current.state) {
                "ringing" -> Phase.RINGING
                "answered" -> if (current.id == myCallId) Phase.MINE else Phase.ELSEWHERE
                else -> Phase.IDLE
            }
        }

    init {
        ha.addListener { status ->
            if (status == HaClient.Status.ONLINE) discover() else reset()
        }
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun changed() {
        if (phase == Phase.IDLE || phase == Phase.ELSEWHERE) ringer.restoreVolume()
        listeners.forEach { it.onIntercom() }
    }

    private fun say(text: String) {
        notice = text
        main.removeCallbacks(clearNotice)
        main.postDelayed(clearNotice, 5000)
        changed()
    }

    private fun reset() {
        main.removeCallbacks(refresh)
        main.removeCallbacks(rediscover)
        // Po zerwaniu połączenia subskrypcje w HA już nie istnieją
        stateSubscription = null
        listenSubscription = null
        talkSubscription = null
        microphone.stop()
        player.stop()
        talking = false
        ready = false
        problem = ""
        realCall = null
        myCallId = null
        // Po ponownym połączeniu trwający dzwonek ma znów wyskoczyć
        rungId = null
        updateRinging()
        changed()
    }

    /** Szuka integracji po rejestrze encji, żeby nie przepisywać identyfikatorów. */
    private fun discover() {
        main.removeCallbacks(rediscover)
        ha.command(JSONObject().put("type", "config/entity_registry/list")) { reply ->
            val list = reply.result as? JSONArray
            if (!reply.ok || list == null) {
                fail("Nie można odczytać encji z HA: ${reply.error}")
                return@command
            }
            var found: String? = null
            val cameras = ArrayList<Pair<String, String>>()
            for (i in 0 until list.length()) {
                val entity = list.getJSONObject(i)
                if (entity.optString("platform") != DOMAIN) continue
                val entry = entity.optString("config_entry_id")
                if (found == null) found = entry
                val id = entity.optString("entity_id")
                if (entry == found && id.startsWith("camera.") && entity.isNull("disabled_by")) {
                    cameras.add(entity.optString("unique_id") to id)
                }
            }
            if (found == null) {
                fail("W HA nie ma integracji Hikvision Virtual Indoor Station")
                return@command
            }
            entryId = found
            // Główny strumień ma najkrótszy identyfikator
            cameraEntity = cameras.minByOrNull { it.first.length }?.second
            AppLog.add("Domofon: znaleziono integrację, kamera ${cameraEntity ?: "brak"}")
            refreshSubscription()
        }
    }

    private fun fail(text: String) {
        ready = false
        problem = text
        AppLog.add(text)
        changed()
        main.removeCallbacks(rediscover)
        main.postDelayed(rediscover, 20_000)
    }

    // Co jakiś czas subskrybujemy od nowa: po przeładowaniu integracji stara milknie
    private fun refreshSubscription() {
        main.removeCallbacks(refresh)
        val entry = entryId ?: return
        val previous = stateSubscription
        var next: HaClient.Subscription? = null
        next = ha.subscribe(
            JSONObject().put("type", "$DOMAIN/subscribe").put("entry_id", entry),
            onEvent = { snapshot -> apply(snapshot) },
            onReply = { reply ->
                if (reply.ok) {
                    previous?.cancel()
                    stateSubscription = next
                    ready = true
                    problem = ""
                    changed()
                    main.removeCallbacks(refresh)
                    main.postDelayed(refresh, 120_000)
                } else {
                    stateSubscription = null
                    previous?.cancel()
                    fail("Integracja nie odpowiada: ${reply.error}")
                }
            },
        )
    }

    private fun apply(snapshot: JSONObject) {
        registered = snapshot.optBoolean("registered")
        hasSpeaker = snapshot.optBoolean("speaker")
        val data = snapshot.optJSONObject("call")
        val next = data?.let {
            Call(
                it.optString("id"),
                it.optString("state"),
                if (it.isNull("end_reason")) "" else it.optString("end_reason"),
            )
        }
        if (next != realCall) AppLog.add("Domofon: ${next?.state ?: "brak połączenia"}")
        realCall = next
        if (next != null && next.state != "ended") finishTest(notify = false)
        val mine = myCallId
        if (mine != null && mine != TEST_ID &&
            (next == null || next.id != mine || next.state == "ended")
        ) {
            endMyCall()
            say("Rozmowa zakończona")
        }
        updateRinging()
        changed()
    }

    private fun updateRinging() {
        val current = call
        val now = current != null && current.state == "ringing"
        if (now && current != null && current.id != rungId) {
            rungId = current.id
            ringing = true
            notice = ""
            stopTalk()
            ringer.start(prefs.ringVolume)
            onRingStarted()
        } else if (!now && ringing) {
            ringing = false
            ringer.stop()
            onRingStopped()
        }
    }

    fun answer() {
        val current = call ?: return
        if (current.state != "ringing" || current.id == myCallId) return
        stopTalk()
        myCallId = current.id
        if (current.id == TEST_ID) {
            testCall = current.copy(state = "answered")
            updateRinging()
            changed()
            return
        }
        ringer.stop()
        startListening(current.id)
        send("answer", current.id) { ok, error ->
            if (!ok) {
                endMyCall()
                say("Nie udało się odebrać: $error")
            }
        }
        changed()
    }

    fun reject() {
        val current = call ?: return
        if (current.id == TEST_ID) {
            finishTest()
            return
        }
        send("reject", current.id) { ok, error -> if (!ok) say("Nie udało się odrzucić: $error") }
    }

    fun hangUp() {
        val id = myCallId ?: return
        if (id == TEST_ID) {
            finishTest()
            return
        }
        send("hangup", id) { ok, error -> if (!ok) say("Nie udało się rozłączyć: $error") }
    }

    private fun send(action: String, callId: String, done: (Boolean, String) -> Unit) {
        val entry = entryId ?: return done(false, "brak integracji")
        val message = JSONObject()
            .put("type", "$DOMAIN/call")
            .put("entry_id", entry)
            .put("call_id", callId)
            .put("action", action)
        ha.command(message) { done(it.ok, it.error) }
    }

    fun openDoor() {
        val entry = entryId
        if (entry == null || !ready) {
            say("Brak połączenia z domofonem")
            return
        }
        say("Otwieram…")
        val message = JSONObject()
            .put("type", "$DOMAIN/open_door")
            .put("entry_id", entry)
            .put("door", prefs.doorNumber)
        ha.command(message) {
            say(if (it.ok) "Furtka otwarta" else "Nie otwarto: ${it.error}")
        }
    }

    private fun startListening(callId: String) {
        val entry = entryId ?: return
        player.start()
        listenSubscription?.cancel()
        listenSubscription = ha.subscribe(
            JSONObject()
                .put("type", "$DOMAIN/listen")
                .put("entry_id", entry)
                .put("call_id", callId),
            onEvent = { event ->
                val audio = Base64.decode(event.optString("audio"), Base64.DEFAULT)
                player.write(G711.decode(audio, G711.isALaw(event.optString("codec"))))
            },
            onReply = { if (!it.ok) say("Brak dźwięku z furtki: ${it.error}") },
        )
    }

    private fun endMyCall() {
        stopTalk()
        listenSubscription?.cancel()
        listenSubscription = null
        player.stop()
        myCallId = null
    }

    /** Naciśnięcie „Przytrzymaj i mów”. */
    fun startTalk() {
        val entry = entryId
        if (talking || entry == null || !ready) return
        if (myCallId == TEST_ID) {
            say("To tylko test dzwonka")
            return
        }
        talking = true
        talkSubscription = ha.subscribe(
            JSONObject().put("type", "$DOMAIN/talk").put("entry_id", entry),
            onEvent = { event ->
                when (event.optString("type")) {
                    "started" -> {
                        val handler = event.optInt("handler_id")
                        player.muted = true
                        say("Mów teraz")
                        microphone.start(
                            G711.isALaw(event.optString("codec")),
                            prefs.voiceMic,
                            onFrame = { ha.sendBinary(handler, it) },
                            onError = { main.post { stopTalk(); say("Mikrofon nie działa") } },
                        )
                    }
                    "ended" -> {
                        AppLog.add("Mówienie przerwane: ${event.optString("reason")}")
                        stopTalk()
                    }
                }
            },
            onReply = {
                if (!it.ok) {
                    stopTalk()
                    say("Furtka nie przyjmuje dźwięku: ${it.error}")
                }
            },
        )
        if (talkSubscription == null) talking = false
        changed()
    }

    fun stopTalk() {
        if (!talking) return
        talking = false
        microphone.stop()
        talkSubscription?.cancel()
        talkSubscription = null
        player.muted = false
        notice = ""
        changed()
    }

    /** Udawany dzwonek do sprawdzenia, czy ekran wyskakuje. */
    fun simulateRing() {
        if (realCall != null && realCall?.state != "ended") return
        AppLog.add("Test dzwonka")
        rungId = null
        testCall = Call(TEST_ID, "ringing", "")
        main.removeCallbacks(endTest)
        main.postDelayed(endTest, 30_000)
        updateRinging()
        changed()
    }

    private fun finishTest(notify: Boolean = true) {
        if (testCall == null) return
        main.removeCallbacks(endTest)
        testCall = null
        if (myCallId == TEST_ID) myCallId = null
        if (notify) {
            updateRinging()
            changed()
        }
    }
}
