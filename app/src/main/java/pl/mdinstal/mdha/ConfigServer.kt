package pl.mdinstal.mdha

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Mała strona do wpisania ustawień z telefonu lub komputera (token HA jest za długi,
 * żeby go przepisywać na monitorze). Działa tylko, gdy okno z PIN-em jest otwarte.
 */
class ConfigServer(
    private val pairingToken: () -> String,
    private val onSave: (Map<String, String>) -> Unit,
) {
    val pin: String = "%06d".format(SecureRandom().nextInt(1_000_000))

    @Volatile
    private var server: ServerSocket? = null
    private var wrongPins = 0

    fun start(): Boolean {
        val socket = try {
            ServerSocket(PORT)
        } catch (error: Exception) {
            AppLog.add("Konfiguracja z telefonu: ${error.message}")
            return false
        }
        server = socket
        thread(name = "config-server") {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { handle(it) }
                } catch (error: Exception) {
                    if (!socket.isClosed) AppLog.add("Konfiguracja: ${error.message}")
                }
            }
        }
        return true
    }

    fun stop() {
        server?.close()
        server = null
    }

    private fun handle(client: Socket) {
        client.soTimeout = 5000
        val input = BufferedInputStream(client.getInputStream())
        val request = readLine(input) ?: return
        var length = 0
        var headers = 0
        while (true) {
            val line = readLine(input) ?: return
            if (line.isEmpty()) break
            if (++headers > 100) return
            if (line.startsWith("content-length:", ignoreCase = true)) {
                length = line.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }
        var message = ""
        // Kod parowania pokazujemy dopiero po podaniu PIN-u
        var token = ""
        if (request.startsWith("POST")) {
            if (length !in 1..8192) return
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val count = input.read(body, read, length - read)
                if (count < 0) return
                read += count
            }
            val fields = String(body).split('&').associate {
                decode(it.substringBefore('=')) to decode(it.substringAfter('=', ""))
            }
            message = when {
                wrongPins >= 5 -> "Za dużo prób. Zamknij okno na monitorze i otwórz ponownie."
                fields["pin"] != pin -> {
                    wrongPins++
                    "Zły PIN."
                }
                else -> {
                    token = pairingToken()
                    val filled = fields.filterValues { it.isNotBlank() }
                    if (filled.size > 1) {
                        onSave(filled)
                        "Zapisano. Można zamknąć stronę."
                    } else {
                        "PIN poprawny."
                    }
                }
            }
        }
        val page = page(message, token).toByteArray()
        val output = client.getOutputStream()
        output.write(
            ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                "Cache-Control: no-store\r\nContent-Length: ${page.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray()
        )
        output.write(page)
        output.flush()
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val next = input.read()
            if (next < 0) return null
            if (next == '\n'.code) return line.toString().trimEnd('\r')
            if (line.length > 4096) return null
            line.append(next.toChar())
        }
    }

    private fun decode(text: String): String = try {
        URLDecoder.decode(text, "UTF-8")
    } catch (error: IllegalArgumentException) {
        ""
    }

    private fun page(message: String, token: String): String {
        fun field(name: String, label: String, type: String = "text") =
            "<label>$label<input name=\"$name\" type=\"$type\" autocomplete=\"off\" " +
                "autocapitalize=\"off\"></label>"
        val pairing = if (token.isEmpty()) "" else
            "<label>Kod parowania głośnika (skopiuj do Music Assistant)" +
                "<textarea rows=\"4\" readonly onclick=\"this.select()\" " +
                "style=\"width:100%\">${token.filter { it.isLetterOrDigit() || it == ':' }}" +
                "</textarea></label>"
        return """<!doctype html><html lang="pl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>MD Home</title>
<style>body{font-family:system-ui,sans-serif;max-width:30em;margin:auto;padding:1em}
label{display:block;margin:.8em 0}input{display:block;width:100%;box-sizing:border-box;
font-size:1em;padding:.5em}button{font-size:1.1em;padding:.6em 1.4em}</style></head><body>
<h2>MD Home: ustawienia monitora</h2><p><b>$message</b></p>
$pairing
<form method="post">
${field("pin", "PIN z ekranu monitora")}
<p>Puste pola zostają bez zmian.</p>
${field("ha_url", "Adres Home Assistant, np. 192.168.1.10:8123")}
${field("token", "Długoterminowy token HA", "password")}
${field("door_host", "IP stacji przy furtce")}
${field("door_user", "Użytkownik stacji (zwykle admin)")}
${field("door_password", "Hasło stacji", "password")}
${field("ma_address", "Adres Music Assistant (gdy inny niż Home Assistant)")}
<button>Zapisz</button></form></body></html>"""
    }

    companion object {
        const val PORT = 8765

        fun localAddress(): String? = try {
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
