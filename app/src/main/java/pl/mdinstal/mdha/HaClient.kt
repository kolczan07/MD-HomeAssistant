package pl.mdinstal.mdha

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * Klient WebSocket API Home Assistanta.
 *
 * Wszystkie metody wywołuje się z wątku głównego (poza [sendBinary]);
 * wszystkie wywołania zwrotne też przychodzą na wątku głównym.
 */
class HaClient {
    enum class Status { OFF, CONNECTING, ONLINE, OFFLINE, AUTH_FAILED }

    fun interface Listener {
        fun onHaStatus(status: Status)
    }

    class Reply(val ok: Boolean, val result: Any?, val error: String)

    private class Pending(
        val onReply: ((Reply) -> Unit)?,
        val onEvent: ((JSONObject) -> Unit)?,
    )

    /** Subskrypcja zdarzeń; [cancel] działa także zanim HA ją potwierdzi. */
    inner class Subscription internal constructor(private val socket: WebSocket?, private val id: Int) {
        internal var confirmed = false
        internal var cancelled = false

        fun cancel() {
            if (cancelled) return
            cancelled = true
            if (confirmed) unsubscribe(socket, id)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val pending = HashMap<Int, Pending>()

    @Volatile
    private var socket: WebSocket? = null
    private var url = ""
    private var token = ""
    private var nextId = 1
    private var retryDelay = 1000L
    private val retry = Runnable { connect() }

    var status = Status.OFF
        private set

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun start(url: String, token: String) {
        stop()
        this.url = url
        this.token = token
        retryDelay = 1000L
        connect()
    }

    fun stop() {
        main.removeCallbacks(retry)
        val old = socket
        socket = null
        old?.close(1000, null)
        pending.clear()
        setStatus(Status.OFF)
    }

    private fun connect() {
        main.removeCallbacks(retry)
        setStatus(Status.CONNECTING)
        val request = try {
            Request.Builder()
                .url(url.replaceFirst("http", "ws") + "/api/websocket")
                .build()
        } catch (error: IllegalArgumentException) {
            AppLog.add("HA: błędny adres „$url”")
            setStatus(Status.OFFLINE)
            return
        }
        pending.clear()
        nextId = 1
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                main.post { if (webSocket === socket) handle(webSocket, text) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                main.post { lost(webSocket, "zamknięte ($code)") }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                main.post { lost(webSocket, t.message ?: t.javaClass.simpleName) }
            }
        })
    }

    private fun lost(which: WebSocket, why: String) {
        if (which !== socket) return
        socket = null
        pending.clear()
        if (status == Status.AUTH_FAILED) return
        AppLog.add("HA: brak połączenia: $why")
        setStatus(Status.OFFLINE)
        main.postDelayed(retry, retryDelay)
        retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
    }

    private fun handle(webSocket: WebSocket, text: String) {
        val message = try {
            JSONObject(text)
        } catch (error: Exception) {
            AppLog.add("HA: niezrozumiała wiadomość")
            return
        }
        when (message.optString("type")) {
            "auth_required" -> webSocket.send(
                JSONObject().put("type", "auth").put("access_token", token).toString()
            )
            "auth_ok" -> {
                AppLog.add("HA: połączono (wersja ${message.optString("ha_version")})")
                retryDelay = 1000L
                setStatus(Status.ONLINE)
            }
            "auth_invalid" -> {
                // Nie ponawiamy: HA potrafi zablokować adres po kilku błędnych logowaniach
                AppLog.add("HA: token odrzucony")
                setStatus(Status.AUTH_FAILED)
                socket = null
                webSocket.close(1000, null)
            }
            "result" -> {
                val id = message.optInt("id")
                val entry = pending[id] ?: return
                val ok = message.optBoolean("success")
                if (entry.onEvent == null || !ok) pending.remove(id)
                val error = message.optJSONObject("error")?.optString("message") ?: ""
                entry.onReply?.invoke(Reply(ok, message.opt("result"), error))
            }
            "event" -> {
                val event = message.optJSONObject("event") ?: return
                pending[message.optInt("id")]?.onEvent?.invoke(event)
            }
        }
    }

    /** Pojedyncze polecenie. Bez połączenia od razu zwraca błąd. */
    fun command(message: JSONObject, onReply: ((Reply) -> Unit)? = null) {
        val current = socket
        if (current == null || status != Status.ONLINE) {
            onReply?.invoke(Reply(false, null, Lang.tr("Brak połączenia z Home Assistant")))
            return
        }
        val id = nextId++
        pending[id] = Pending(onReply, null)
        current.send(message.put("id", id).toString())
    }

    fun subscribe(
        message: JSONObject,
        onEvent: (JSONObject) -> Unit,
        onReply: (Reply) -> Unit = {},
    ): Subscription? {
        val current = socket
        if (current == null || status != Status.ONLINE) return null
        val id = nextId++
        val subscription = Subscription(current, id)
        pending[id] = Pending(
            onReply = { reply ->
                if (reply.ok) {
                    subscription.confirmed = true
                    if (subscription.cancelled) unsubscribe(current, id)
                }
                if (!subscription.cancelled) onReply(reply)
            },
            onEvent = { event -> if (!subscription.cancelled) onEvent(event) },
        )
        current.send(message.put("id", id).toString())
        return subscription
    }

    private fun unsubscribe(which: WebSocket?, id: Int) {
        if (which == null || which !== socket) return
        pending.remove(id)
        command(JSONObject().put("type", "unsubscribe_events").put("subscription", id))
    }

    /** Ramka binarna: bajt z numerem odbiorcy i dane. Można wywołać z dowolnego wątku. */
    fun sendBinary(handler: Int, frame: ByteArray): Boolean {
        val message = ByteArray(frame.size + 1)
        message[0] = handler.toByte()
        frame.copyInto(message, 1)
        return socket?.send(message.toByteString()) ?: false
    }

    private fun setStatus(value: Status) {
        if (status == value) return
        status = value
        listeners.forEach { it.onHaStatus(value) }
    }
}
