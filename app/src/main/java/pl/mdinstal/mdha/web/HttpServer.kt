package pl.mdinstal.mdha.web

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class Request(
    val method: String,
    val path: String,
    /** Nazwy nagłówków małymi literami. */
    val headers: Map<String, String>,
    val body: String,
    /** Surowe dane żądań wysyłających plik (zdjęcie tapety, plan domu); dla innych puste. */
    val bytes: ByteArray = ByteArray(0),
) {
    fun cookie(name: String): String? = headers["cookie"]?.split(';')
        ?.map { it.trim() }
        ?.firstOrNull { it.startsWith("$name=") }
        ?.substringAfter('=')
}

class Response(
    val status: Int,
    val type: String,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * Bardzo mały serwer HTTP tylko dla sieci lokalnej: kilka wątków, ograniczone rozmiary
 * i czas na żądanie, żeby nie zajmował pamięci monitora.
 */
class HttpServer(
    private val port: Int,
    private val log: (String) -> Unit,
    private val handler: (Request) -> Response,
) {
    @Volatile
    private var server: ServerSocket? = null
    private var workers: ThreadPoolExecutor? = null

    /** Port, na którym serwer słucha; 0, gdy nie działa. */
    val listeningPort: Int
        get() = server?.localPort ?: 0

    @Synchronized
    fun start(): Boolean {
        if (server != null) return true
        val socket = try {
            ServerSocket(port)
        } catch (error: IOException) {
            log("Panel WWW: ${error.message}")
            return false
        }
        val pool = ThreadPoolExecutor(
            THREADS, THREADS, 30, TimeUnit.SECONDS, ArrayBlockingQueue(16)
        )
        pool.allowCoreThreadTimeOut(true)
        server = socket
        workers = pool
        thread(name = "web-panel") {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    try {
                        pool.execute { serve(client) }
                    } catch (error: RejectedExecutionException) {
                        client.close()
                    }
                } catch (error: Exception) {
                    if (!socket.isClosed) {
                        log("Panel WWW: ${error.message}")
                        Thread.sleep(1_000)
                    }
                }
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        server?.close()
        server = null
        workers?.shutdownNow()
        workers = null
    }

    private fun serve(client: Socket) {
        try {
            client.use {
                if (!isLocal(it.inetAddress)) return
                it.soTimeout = READ_TIMEOUT_MS
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
                val request = read(BufferedInputStream(it.getInputStream()), deadline) ?: return
                val response = try {
                    handler(request)
                } catch (error: Exception) {
                    log("Panel WWW: ${request.path}: $error")
                    Response(500, "text/plain; charset=utf-8", "Błąd aplikacji".toByteArray())
                }
                val head = StringBuilder("HTTP/1.1 ${response.status} ${reason(response.status)}\r\n")
                val headers = mapOf(
                    "Content-Type" to response.type,
                    "Content-Length" to response.body.size.toString(),
                    "Cache-Control" to "no-store",
                    "X-Content-Type-Options" to "nosniff",
                    "X-Frame-Options" to "DENY",
                    "Referrer-Policy" to "no-referrer",
                    "Content-Security-Policy" to "default-src 'none'; script-src 'self'; " +
                        "style-src 'self'; img-src 'self'; connect-src 'self'; form-action 'self'; " +
                        "frame-ancestors 'none'; base-uri 'none'",
                    "Connection" to "close",
                ) + response.headers
                headers.forEach { (name, value) -> head.append("$name: $value\r\n") }
                head.append("\r\n")
                val output = it.getOutputStream()
                output.write(head.toString().toByteArray())
                output.write(response.body)
                output.flush()
            }
        } catch (error: IOException) {
            // Przeglądarka zerwała połączenie
        }
    }

    private fun read(input: InputStream, deadline: Long): Request? {
        val first = line(input, deadline)?.split(' ') ?: return null
        if (first.size != 3) return null
        val headers = HashMap<String, String>()
        var count = 0
        while (true) {
            val header = line(input, deadline) ?: return null
            if (header.isEmpty()) break
            if (++count > 60) return null
            headers[header.substringBefore(':').trim().lowercase()] =
                header.substringAfter(':', "").trim()
        }
        val path = first[1].substringBefore('?')
        val upload = first[0] == "POST" && path in UPLOAD_PATHS
        val length = headers["content-length"]?.let { it.toIntOrNull() ?: return null } ?: 0
        if (length < 0 || length > (if (upload) MAX_UPLOAD else MAX_BODY)) return null
        val body = ByteArray(length)
        var done = 0
        while (done < length) {
            if (System.nanoTime() > deadline) return null
            val got = input.read(body, done, length - done)
            if (got < 0) return null
            done += got
        }
        if (upload) return Request(first[0], path, headers, "", body)
        return Request(first[0], path, headers, String(body, Charsets.UTF_8))
    }

    private fun line(input: InputStream, deadline: Long): String? {
        val bytes = ByteArrayOutputStream()
        while (true) {
            if (System.nanoTime() > deadline) return null
            val next = input.read()
            if (next < 0) return null
            if (next == '\n'.code) return bytes.toString("UTF-8").trimEnd('\r')
            if (bytes.size() > 4096) return null
            bytes.write(next)
        }
    }

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        else -> "Error"
    }

    companion object {
        private const val THREADS = 4
        private const val READ_TIMEOUT_MS = 5_000
        const val MAX_BODY = 64 * 1024

        /** Zdjęcie tapety (przeglądarka zmniejsza je przed wysłaniem) i plik planu domu. */
        val UPLOAD_PATHS = setOf("/api/wallpaper", "/api/plan")
        const val MAX_UPLOAD = 3 * 1024 * 1024

        /** Adresy z sieci domowej, samego urządzenia i sieci typu Tailscale (100.64/10). */
        fun isLocal(address: InetAddress): Boolean {
            if (address.isLoopbackAddress || address.isSiteLocalAddress ||
                address.isLinkLocalAddress
            ) return true
            val raw = address.address
            return when (raw.size) {
                4 -> raw[0].toInt() == 100 && (raw[1].toInt() and 0xC0) == 64
                // Adresy lokalne IPv6 (fc00::/7)
                else -> (raw[0].toInt() and 0xFE) == 0xFC
            }
        }
    }
}
