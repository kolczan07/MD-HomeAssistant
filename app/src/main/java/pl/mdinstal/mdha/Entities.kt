package pl.mdinstal.mdha

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** Stany wybranych encji na żywo i polecenia do nich. Działa na wątku głównym. */
class Entities(
    private val ha: HaClient,
    private val prefs: Prefs,
    /** Encje potrzebne planowi domu; puste, gdy plan jest wyłączony. */
    private val planned: () -> Set<String> = { emptySet() },
) {
    fun interface Listener {
        fun onEntities()
    }

    companion object {
        const val SUN = "sun.sun"
    }

    private class Pending(var value: Double) {
        var send: Runnable? = null
        var expire: Runnable? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val states = HashMap<String, Entity>()
    private val pending = HashMap<String, Pending>()
    private var subscription: HaClient.Subscription? = null
    private var subscribed: Set<String> = emptySet()

    /** Pokazanie błędu użytkownikowi (ustawia aktywny ekran). */
    var onError: ((String) -> Unit)? = null

    init {
        ha.addListener { status ->
            if (status == HaClient.Status.ONLINE) {
                subscribe()
            } else {
                subscription = null
                states.clear()
                changed()
            }
        }
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    operator fun get(id: String): Entity? = states[id]

    /** Po zmianie wyboru w ustawieniach. */
    fun selectionChanged() {
        if (selected() == subscribed && subscription != null) {
            changed()
        } else {
            subscribe()
        }
    }

    /** Wybrane w ustawieniach, użyte na planie oraz słońce, od którego zależy tło ekranu głównego. */
    private fun selected(): Set<String> =
        Group.entries.flatMap { prefs.selection(it) }.toSet() + planned() + SUN

    private fun subscribe() {
        subscription?.cancel()
        subscription = null
        states.clear()
        subscribed = selected()
        subscription = ha.subscribe(
            JSONObject()
                .put("type", "subscribe_entities")
                .put("entity_ids", org.json.JSONArray(subscribed.toList())),
            onEvent = { event ->
                Entity.apply(states, event)
                settle()
                changed()
            },
            onReply = {
                if (!it.ok) {
                    AppLog.add("Encje: ${it.error}")
                    onError?.invoke(Lang.tr("Nie można odczytać stanów: %s", it.error))
                }
            },
        )
        changed()
    }

    private fun changed() {
        listeners.forEach { it.onEntities() }
    }

    fun toggle(entity: Entity) {
        if (!entity.available) return
        call(entity.domain, if (entity.isOn) "turn_off" else "turn_on", entity.id)
    }

    fun setBrightness(id: String, percent: Int) {
        call("light", "turn_on", id, JSONObject().put("brightness_pct", percent.coerceIn(1, 100)))
    }

    fun setMode(entity: Entity, mode: String) {
        if (entity.domain == "climate") {
            call("climate", "set_hvac_mode", entity.id, JSONObject().put("hvac_mode", mode))
        } else {
            call("water_heater", "set_operation_mode", entity.id, JSONObject().put("operation_mode", mode))
        }
    }

    /** Wartość zadana do pokazania: właśnie ustawiana albo z HA. */
    fun target(entity: Entity): Double? {
        val setpoint = entity.setpoint() ?: return null
        return pending[entity.id]?.value ?: setpoint.value
    }

    /** Przyciski − i +. Kilka szybkich dotknięć wysyłamy jako jedną zmianę. */
    fun adjust(id: String, direction: Int) {
        val entity = states[id] ?: return
        val setpoint = entity.setpoint() ?: return
        val item = pending.getOrPut(id) { Pending(setpoint.value) }
        item.value = setpoint.moved(item.value, direction)
        item.send?.let { main.removeCallbacks(it) }
        item.expire?.let { main.removeCallbacks(it) }
        val send = Runnable { sendTarget(id, item) }
        item.send = send
        main.postDelayed(send, 800)
        changed()
    }

    private fun sendTarget(id: String, item: Pending) {
        item.send = null
        val entity = states[id]
        if (entity == null) {
            pending.remove(id)
            onError?.invoke(Lang.tr("Brak połączenia, nie ustawiono wartości"))
            changed()
            return
        }
        val key = if (entity.isNumber) "value" else "temperature"
        val service = if (entity.isNumber) "set_value" else "set_temperature"
        // Gdy urządzenie nie potwierdzi, po chwili wracamy do wartości z HA
        val expire = Runnable {
            if (pending[id] === item) {
                pending.remove(id)
                changed()
            }
        }
        item.expire = expire
        main.postDelayed(expire, 10_000)
        call(entity.domain, service, id, JSONObject().put(key, item.value)) { ok ->
            if (!ok && pending[id] === item && item.send == null) {
                pending.remove(id)
                changed()
            }
        }
    }

    private fun settle() {
        val iterator = pending.entries.iterator()
        while (iterator.hasNext()) {
            val (id, item) = iterator.next()
            val actual = states[id]?.setpoint()?.value ?: continue
            if (item.send == null && abs(actual - item.value) < 0.001) {
                item.expire?.let { main.removeCallbacks(it) }
                iterator.remove()
            }
        }
    }

    /** Dowolna usługa HA dla encji, np. sterowanie odtwarzaczem. */
    fun service(domain: String, service: String, id: String, data: JSONObject = JSONObject()) =
        call(domain, service, id, data)

    private fun call(
        domain: String,
        service: String,
        id: String,
        data: JSONObject = JSONObject(),
        done: (Boolean) -> Unit = {},
    ) {
        val message = JSONObject()
            .put("type", "call_service")
            .put("domain", domain)
            .put("service", service)
            .put("service_data", data)
            .put("target", JSONObject().put("entity_id", id))
        ha.command(message) { reply ->
            if (!reply.ok) {
                AppLog.add("$domain.$service $id: ${reply.error}")
                onError?.invoke(Lang.tr("Nie udało się: %s", reply.error))
            }
            done(reply.ok)
        }
    }
}
