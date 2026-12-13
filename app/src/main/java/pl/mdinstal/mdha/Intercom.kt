package pl.mdinstal.mdha

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

private const val DOMAIN = "hikvision_virtual_indoor_station"
private const val TEST_ID = "test"
private const val TEST_SLOT = 0

/** Stan domofonu i polecenia do integracji. Działa na wątku głównym. */
class Intercom(private val app: App, private val ha: HaClient, private val prefs: Prefs) {
    enum class Phase { IDLE, RINGING, MINE, ELSEWHERE }

    data class Call(val id: String, val state: String, val endReason: String)

    fun interface Listener {
        fun onIntercom()
    }

    /** Jedno wejście: stacja bramowa podłączona przez integrację. */
    private class Station(val slot: Int) {
        var entry = ""
        var camera: String? = null
        var ready = false
        var problem = ""
        var registered = false
        var hasSpeaker = false
        var call: Call? = null
        var subscription: HaClient.Subscription? = null
        var refresh: Runnable? = null
    }

    /** Rozmowa wskazana razem z wejściem, bo identyfikatory dwóch stacji są niezależne. */
    private data class Ref(val slot: Int, val id: String)

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val player = VoicePlayer()
    private val microphone = Microphone()
    private val ringer = Ringer(app)

    /** Wywoływane przy nowym dzwonku i gdy przestaje dzwonić (ustawia je usługa). */
    var onRingStarted: () -> Unit = {}
    var onRingStopped: () -> Unit = {}

    private val stations = List(Doors.COUNT) { Station(it) }
    private var listenSubscription: HaClient.Subscription? = null
    private var talkSubscription: HaClient.Subscription? = null

    /** Błąd dotyczący całej integracji, np. brak jej w HA. */
    private var failure = ""

    var talking = false
        private set

    /** Rozmowa bez przycisku trwa, a [speaking] mówi, w którą stronę idzie teraz dźwięk. */
    var handsFree = false
        private set
    var speaking = false
        private set
    private var gate: VoiceGate? = null

    /** Krótki komunikat dla użytkownika, np. „Otwarto: Furtka”. */
    var notice = ""
        private set

    private var testCall: Call? = null
    private var mine: Ref? = null
    private var chosen = 0

    /** Dzwoniące rozmowy w kolejności nadejścia. */
    private val waiting = ArrayList<Ref>()

    /** Rozmowa, dla której gra teraz dzwonek. */
    private var loud: Ref? = null

    private val rediscover = Runnable { discover() }
    private val clearNotice = Runnable { notice = ""; changed() }
    private val endTest = Runnable { finishTest() }

    /** Wejścia, które są w Home Assistancie; zawsze co najmniej jedno. */
    val present: List<Int>
        get() = stations.filter { it.entry.isNotEmpty() }.map { it.slot }.ifEmpty { listOf(0) }

    /** Wejście, którego dotyczą stan i polecenia poniżej. */
    val focus: Int
        get() = Doors.focus(mine?.slot, waiting.map { it.slot }, chosen, present)

    val ready: Boolean get() = stations[focus].ready
    val problem: String get() = failure.ifEmpty { stations[focus].problem }
    val hasSpeaker: Boolean get() = stations[focus].hasSpeaker

    /** Trwa rozmowa prowadzona z tego monitora. */
    val inCall: Boolean get() = mine != null

    /** Nazwa wejścia, które zadzwoniło ostatnio. */
    val caller: String get() = name(waiting.lastOrNull()?.slot ?: focus)

    fun name(slot: Int): String = prefs.door(slot).name

    fun camera(slot: Int): String? = stations[slot].camera

    fun isRinging(slot: Int): Boolean = waiting.any { it.slot == slot }

    private fun callOf(slot: Int): Call? {
        val real = stations[slot].call
        return real?.takeIf { it.state != "ended" }
            ?: testCall?.takeIf { slot == TEST_SLOT }
            ?: real
    }

    val call: Call?
        get() = callOf(focus)

    val phase: Phase
        get() {
            val slot = focus
            val current = callOf(slot) ?: return Phase.IDLE
            return when (current.state) {
                "ringing" -> Phase.RINGING
                "answered" ->
                    if (Ref(slot, current.id) == mine) Phase.MINE else Phase.ELSEWHERE
                else -> Phase.IDLE
            }
        }

    /** Ostrzeżenie na ekran główny; null, gdy wszystko działa. */
    fun warning(): String? {
        if (failure.isNotEmpty()) return failure
        for (station in present.map { stations[it] }) {
            if (station.problem.isNotEmpty()) return "${name(station.slot)}: ${station.problem}"
            if (station.ready && !station.registered) {
                return "Brak rejestracji w HA: ${name(station.slot)}"
            }
        }
        return null
    }

    /** Stan wszystkich wejść do ustawień i diagnostyki. */
    fun statusText(): String = failure.ifEmpty {
        present.map { stations[it] }.joinToString(" · ") {
            val state = when {
                it.problem.isNotEmpty() -> it.problem
                !it.ready -> Lang.tr("oczekiwanie")
                it.registered -> Lang.tr("zarejestrowane")
                else -> Lang.tr("stacja niezarejestrowana")
            }
            "${name(it.slot)}: $state"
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
        main.removeCallbacks(rediscover)
        // Po zerwaniu połączenia subskrypcje w HA już nie istnieją
        for (station in stations) {
            station.refresh?.let { main.removeCallbacks(it) }
            station.subscription = null
            station.ready = false
            station.problem = ""
            station.call = null
        }
        listenSubscription = null
        talkSubscription = null
        microphone.stop()
        player.stop()
        talking = false
        handsFree = false
        speaking = false
        gate = null
        failure = ""
        mine = null
        // Po ponownym połączeniu trwający dzwonek ma znów wyskoczyć
        updateRinging()
        changed()
    }

    /** Szuka integracji po rejestrze encji, żeby nie przepisywać identyfikatorów. */
    private fun discover() {
        main.removeCallbacks(rediscover)
        ha.command(JSONObject().put("type", "config/entity_registry/list")) { reply ->
            val list = reply.result as? JSONArray
            if (!reply.ok || list == null) {
                fail(Lang.tr("Nie można odczytać encji z HA: %s", reply.error))
                return@command
            }
            // Wpis integracji (jedna stacja) → jego kamery
            val found = LinkedHashMap<String, MutableList<Pair<String, String>>>()
            for (i in 0 until list.length()) {
                val entity = list.getJSONObject(i)
                if (entity.optString("platform") != DOMAIN) continue
                val cameras = found.getOrPut(entity.optString("config_entry_id")) { ArrayList() }
                val id = entity.optString("entity_id")
                if (id.startsWith("camera.") && entity.isNull("disabled_by")) {
                    cameras.add(entity.optString("unique_id") to id)
                }
            }
            if (found.isEmpty()) {
                fail("W HA nie ma integracji Hikvision Virtual Indoor Station")
                return@command
            }
            failure = ""
            val bound = Doors.bind(stations.map { prefs.door(it.slot).entry }, found.keys.toList())
            for (station in stations) {
                val saved = bound[station.slot]
                prefs.door(station.slot).entry = saved
                val entry = if (saved in found) saved else ""
                if (entry != station.entry) forget(station)
                station.entry = entry
                // Główny strumień ma najkrótszy identyfikator
                station.camera = found[entry]?.minByOrNull { it.first.length }?.second
                if (entry.isNotEmpty()) {
                    AppLog.add(
                        "Domofon: ${name(station.slot)}, kamera ${station.camera ?: "brak"}"
                    )
                    refresh(station)
                }
            }
            if (found.size > Doors.COUNT) AppLog.add("Domofon: obsługiwane są dwie stacje")
            updateRinging()
            changed()
        }
    }

    private fun forget(station: Station) {
        if (mine?.slot == station.slot) endMyCall()
        station.refresh?.let { main.removeCallbacks(it) }
        station.subscription?.cancel()
        station.subscription = null
        station.ready = false
        station.problem = ""
        station.registered = false
        station.hasSpeaker = false
        station.call = null
    }

    private fun fail(text: String) {
        for (station in stations) station.ready = false
        failure = text
        AppLog.add(text)
        changed()
        retry()
    }

    private fun retry() {
        main.removeCallbacks(rediscover)
        main.postDelayed(rediscover, 20_000)
    }

    // Co jakiś czas subskrybujemy od nowa: po przeładowaniu integracji stara milknie
    private fun refresh(station: Station) {
        station.refresh?.let { main.removeCallbacks(it) }
        val entry = station.entry
        if (entry.isEmpty()) return
        val previous = station.subscription
        var next: HaClient.Subscription? = null
        next = ha.subscribe(
            JSONObject().put("type", "$DOMAIN/subscribe").put("entry_id", entry),
            onEvent = { snapshot -> if (station.entry == entry) apply(station, snapshot) },
            onReply = { reply ->
                if (reply.ok) {
                    previous?.cancel()
                    station.subscription = next
                    station.ready = true
                    station.problem = ""
                    changed()
                    station.refresh?.let { main.removeCallbacks(it) }
                    val again = Runnable { refresh(station) }
                    station.refresh = again
                    main.postDelayed(again, 120_000)
                } else {
                    station.subscription = null
                    previous?.cancel()
                    station.ready = false
                    station.problem = "Integracja nie odpowiada: ${reply.error}"
                    AppLog.add("${name(station.slot)}: ${station.problem}")
                    changed()
                    retry()
                }
            },
        )
    }

    private fun apply(station: Station, snapshot: JSONObject) {
        station.registered = snapshot.optBoolean("registered")
        station.hasSpeaker = snapshot.optBoolean("speaker")
        val data = snapshot.optJSONObject("call")
        val next = data?.let {
            Call(
                it.optString("id"),
                it.optString("state"),
                if (it.isNull("end_reason")) "" else it.optString("end_reason"),
            )
        }
        if (next != station.call) {
            AppLog.add("Domofon ${name(station.slot)}: ${next?.state ?: "brak połączenia"}")
        }
        station.call = next
        if (next != null && next.state != "ended") finishTest(notify = false)
        val own = mine
        if (own != null && own.slot == station.slot && own.id != TEST_ID &&
            (next == null || next.id != own.id || next.state == "ended")
        ) {
            endMyCall()
            say(Lang.tr("Rozmowa zakończona"))
        }
        updateRinging()
        changed()
    }

    private fun updateRinging() {
        val now = stations.mapNotNull { station ->
            callOf(station.slot)?.takeIf { it.state == "ringing" }
                ?.let { Ref(station.slot, it.id) }
        }
        val rang = waiting.isNotEmpty()
        waiting.retainAll(now)
        val new = now.filter { it !in waiting }
        waiting.addAll(new)
        val own = mine
        // Po dzwonku ekran zostaje przy wejściu, które dzwoniło
        if (own == null && waiting.isNotEmpty()) chosen = focus
        val next = if (own == null) waiting.firstOrNull { it.slot == chosen } else null
        if (next != loud) {
            loud = next
            if (next != null) {
                notice = ""
                stopTalk()
                ringer.start(prefs.ringVolume, chime(next.slot))
            } else {
                ringer.stop()
            }
        }
        if (new.isNotEmpty()) {
            // W trakcie rozmowy drugie wejście odzywa się raz i nie przerywa rozmowy
            val other = new.firstOrNull { own != null && it.slot != own.slot }
            if (other != null) {
                ringer.once(prefs.ringVolume, chime(other.slot))
                say(Lang.tr("Dzwoni: %s. Dotknij nazwy, aby przejść", name(other.slot)))
            }
            onRingStarted()
        } else if (rang && waiting.isEmpty()) {
            onRingStopped()
        }
    }

    private fun chime(slot: Int) = Chime.of(prefs.door(slot).chime)

    /** Wybór wejścia na ekranie. W trakcie rozmowy można przejść tylko do dzwoniącego. */
    fun select(slot: Int) {
        val own = mine
        if (own != null) {
            if (slot == own.slot || !isRinging(slot)) return
            chosen = slot
            // Przejście do drugiego wejścia kończy trwającą rozmowę
            if (own.id == TEST_ID) {
                finishTest()
                return
            }
            hangUp()
            endMyCall()
        } else {
            if (slot != focus) stopTalk()
            chosen = slot
        }
        updateRinging()
        changed()
    }

    /** Odsłuch dzwonka; podczas dzwonienia i rozmowy nic nie gra. */
    fun previewRing(chime: Chime, volume: Int = prefs.ringVolume): Boolean {
        if (phase != Phase.IDLE || inCall) return false
        ringer.preview(volume, chime)
        return true
    }

    fun answer() {
        val slot = focus
        val current = callOf(slot) ?: return
        val ref = Ref(slot, current.id)
        if (current.state != "ringing" || ref == mine) return
        stopTalk()
        mine = ref
        chosen = slot
        if (current.id == TEST_ID) {
            testCall = current.copy(state = "answered")
            updateRinging()
            changed()
            return
        }
        loud = null
        ringer.stop()
        startListening(ref)
        send("answer", ref) { ok, error ->
            if (!ok) {
                endMyCall()
                // Dzwonek, którego nie udało się odebrać, nie gra od nowa
                if (ref in waiting) loud = ref
                say(Lang.tr("Nie udało się odebrać: %s", error))
            } else if (mine == ref) {
                startHandsFree()
            }
        }
        changed()
    }

    fun reject() {
        val slot = focus
        val current = callOf(slot) ?: return
        if (current.id == TEST_ID) {
            finishTest()
            return
        }
        send("reject", Ref(slot, current.id)) { ok, error ->
            if (!ok) say(Lang.tr("Nie udało się odrzucić: %s", error))
        }
    }

    fun hangUp() {
        val own = mine ?: return
        if (own.id == TEST_ID) {
            finishTest()
            return
        }
        send("hangup", own) { ok, error -> if (!ok) say(Lang.tr("Nie udało się rozłączyć: %s", error)) }
    }

    private fun send(action: String, ref: Ref, done: (Boolean, String) -> Unit) {
        val entry = stations[ref.slot].entry
        if (entry.isEmpty()) return done(false, "brak integracji")
        val message = JSONObject()
            .put("type", "$DOMAIN/call")
            .put("entry_id", entry)
            .put("call_id", ref.id)
            .put("action", action)
        ha.command(message) { done(it.ok, it.error) }
    }

    fun openDoor() {
        val slot = focus
        val station = stations[slot]
        if (station.entry.isEmpty() || !station.ready) {
            say(Lang.tr("Brak połączenia z domofonem"))
            return
        }
        val name = name(slot)
        say("Otwieram: $name…")
        val message = JSONObject()
            .put("type", "$DOMAIN/open_door")
            .put("entry_id", station.entry)
            .put("door", prefs.door(slot).number)
        ha.command(message) {
            say(if (it.ok) "Otwarto: $name" else "Nie otwarto ($name): ${it.error}")
        }
    }

    private fun startListening(ref: Ref) {
        val entry = stations[ref.slot].entry
        if (entry.isEmpty()) return
        player.start()
        listenSubscription?.cancel()
        listenSubscription = ha.subscribe(
            JSONObject()
                .put("type", "$DOMAIN/listen")
                .put("entry_id", entry)
                .put("call_id", ref.id),
            onEvent = { event ->
                val audio = Base64.decode(event.optString("audio"), Base64.DEFAULT)
                player.write(G711.decode(audio, G711.isALaw(event.optString("codec"))))
            },
            onReply = { if (!it.ok) say(Lang.tr("Brak dźwięku z wejścia: %s", it.error)) },
        )
    }

    private fun endMyCall() {
        stopTalk()
        listenSubscription?.cancel()
        listenSubscription = null
        player.stop()
        mine = null
    }

    /** Włącza mikrofon sam, gdy wybrano rozmowę bez przycisku i jest na niego zgoda. */
    fun startHandsFree() {
        val allowed = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val real = mine != null && mine?.id != TEST_ID
        if (prefs.autoTalk && allowed && real && !talking) startTalk()
    }

    /** Włączenie mikrofonu: przycisk „Przytrzymaj i mów” albo rozmowa bez przycisku. */
    fun startTalk() {
        val entry = stations[focus].entry
        if (talking || entry.isEmpty() || !ready) return
        if (mine?.id == TEST_ID) {
            say("To tylko test dzwonka")
            return
        }
        talking = true
        // Po własnym identyfikatorze: stan „odebrane” może dojść z HA chwilę później
        val auto = prefs.autoTalk && mine != null
        handsFree = auto
        talkSubscription = ha.subscribe(
            JSONObject().put("type", "$DOMAIN/talk").put("entry_id", entry),
            onEvent = { event ->
                when (event.optString("type")) {
                    "started" -> {
                        val handler = event.optInt("handler_id")
                        val next = if (auto) VoiceGate(prefs.micSensitivity) else null
                        gate = next
                        player.muted = !auto
                        say(Lang.tr(if (auto) "Możesz mówić" else "Mów teraz"))
                        microphone.start(
                            G711.isALaw(event.optString("codec")),
                            prefs.voiceMic,
                            gate = next?.let { { frame: ShortArray -> switchByVoice(it, frame) } },
                            onFrame = { ha.sendBinary(handler, it) },
                            onError = { main.post { stopTalk(); say(Lang.tr("Mikrofon nie działa")) } },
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
                    say(Lang.tr("Wejście nie przyjmuje dźwięku: %s", it.error))
                }
            },
        )
        if (talkSubscription == null) talking = false
        changed()
    }

    // Działa na wątku mikrofonu
    private fun switchByVoice(gate: VoiceGate, frame: ShortArray): ShortArray {
        val before = gate.open
        val samples = gate.process(frame, player.level)
        val now = gate.open
        if (now != before) {
            player.gain = if (now) VoiceGate.DUCK else 1f
            main.post {
                if (this.gate === gate) {
                    speaking = now
                    changed()
                }
            }
        }
        return samples
    }

    fun stopTalk() {
        if (!talking) return
        talking = false
        microphone.stop()
        gate?.let {
            // Do strojenia czułości na prawdziwym monitorze
            val share = if (it.frames == 0) 0 else it.openFrames * 100 / it.frames
            AppLog.add("Rozmowa: mikrofon otwarty $share% czasu, najgłośniej ${it.peak}")
        }
        gate = null
        handsFree = false
        speaking = false
        player.gain = 1f
        talkSubscription?.cancel()
        talkSubscription = null
        player.muted = false
        notice = ""
        changed()
    }

    /** Udawany dzwonek do sprawdzenia, czy ekran wyskakuje. */
    fun simulateRing() {
        if (stations.any { it.call != null && it.call?.state != "ended" }) return
        AppLog.add("Test dzwonka")
        waiting.removeAll { it.id == TEST_ID }
        loud = loud?.takeIf { it.id != TEST_ID }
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
        if (mine?.id == TEST_ID) mine = null
        if (notify) {
            updateRinging()
            changed()
        }
    }
}
