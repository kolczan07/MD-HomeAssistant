package pl.mdinstal.mdha

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import android.content.pm.PackageManager
import android.provider.Settings
import java.io.File

/**
 * Szuka na monitorze sposobu sterowania podświetleniem Mood Light: diody w /sys/class/leds,
 * ustawień systemowych oraz usług i akcji aplikacji Hikvision. Tylko odczyt, nic nie zmienia.
 */
object MoodProbe {
    private val WORDS = Regex("light|led|mood|ambient|backlight|bright", RegexOption.IGNORE_CASE)

    fun run(context: Context): String = buildString {
        appendLine("== /sys/class/leds ==")
        val leds = File("/sys/class/leds").listFiles()?.sortedBy { it.name }
        if (leds == null) appendLine("brak dostępu albo katalogu")
        else for (led in leds) {
            val brightness = File(led, "brightness")
            val trigger = runCatching { File(led, "trigger").readText().trim().take(80) }.getOrDefault("?")
            val value = runCatching { brightness.readText().trim() }.getOrDefault("?")
            val max = runCatching { File(led, "max_brightness").readText().trim() }.getOrDefault("?")
            appendLine("${led.name}: jasność=$value/$max zapis=${brightness.canWrite()} trigger=$trigger")
        }

        for ((title, table) in listOf(
            "system" to Settings.System.CONTENT_URI,
            "secure" to Settings.Secure.CONTENT_URI,
            "global" to Settings.Global.CONTENT_URI,
        )) {
            appendLine()
            appendLine("== ustawienia $title (light, led, mood, bright) ==")
            runCatching {
                context.contentResolver.query(table, arrayOf("name", "value"), null, null, "name")?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0).orEmpty()
                        if (WORDS.containsMatchIn(name)) appendLine("$name = ${cursor.getString(1)}")
                    }
                }
            }.onFailure { appendLine("błąd: ${it.message}") }
        }

        appendLine()
        appendLine("== pakiety Hikvision i systemowe z light/led/mood ==")
        val packages = context.packageManager.getInstalledPackages(
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS,
        )
        for (info in packages.sortedBy { it.packageName }) {
            val name = info.packageName
            val hik = name.contains("hik", true) || name.contains("ezviz", true)
            if (!hik && !WORDS.containsMatchIn(name)) continue
            appendLine(name)
            for (service in info.services.orEmpty()) appendLine("  usługa ${service.name} eksport=${service.exported}")
            for (receiver in info.receivers.orEmpty()) appendLine("  odbiornik ${receiver.name} eksport=${receiver.exported}")
        }

        appendLine()
        appendLine("== aplikacje startowe (do wywołania intentem) ==")
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (item in context.packageManager.queryIntentActivities(launcher, 0).sortedBy { it.activityInfo.packageName }) {
            appendLine("${item.activityInfo.packageName}/${item.activityInfo.name}")
        }
    }

    private const val HIK = "com.hik.vis.indoor"
    private val INTERESTING = Regex("mood|ambient|light|\\bled\\b|heop|breath|blink", RegexOption.IGNORE_CASE)

    /** Drugi etap: napisy z kodu aplikacji Hikvision oraz opis interfejsu jej usługi HeopService. */
    fun dig(context: Context): String = buildString {
        appendLine("== HeopService: podłączenie ==")
        appendLine(bindDescriptor(context))
        appendLine()
        appendLine("== napisy z kodu $HIK (mood, ambient, light, led, heop) ==")
        runCatching {
            val apk = context.packageManager.getApplicationInfo(HIK, 0).sourceDir
            val found = sortedSetOf<String>()
            ZipFile(apk).use { zip ->
                val buffer = ByteArray(64 * 1024)
                for (entry in zip.entries().asSequence().filter { it.name.endsWith(".dex") }) {
                    val text = StringBuilder()
                    zip.getInputStream(entry).buffered().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            for (i in 0 until read) {
                                val c = buffer[i].toInt() and 0xFF
                                if (c in 0x20..0x7E) {
                                    if (text.length < 120) text.append(c.toChar())
                                } else {
                                    if (text.length >= 6 && INTERESTING.containsMatchIn(text)) found += text.toString()
                                    text.setLength(0)
                                }
                            }
                        }
                    }
                }
            }
            appendLine("znaleziono ${found.size}, pokazuję do 400")
            found.take(400).forEach { appendLine(it) }
        }.onFailure { appendLine("błąd: ${it.message}") }
    }

    private fun bindDescriptor(context: Context): String {
        val latch = CountDownLatch(1)
        var result = "brak odpowiedzi w 4 s"
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                result = "połączono, interfejs: ${runCatching { service.interfaceDescriptor }.getOrNull()}"
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val intent = Intent().setComponent(ComponentName(HIK, "$HIK.service.HeopService"))
        val ok = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
            .getOrElse { return "błąd bindService: ${it.message}" }
        if (!ok) return "bindService odmówił (brak zgody albo usługi)"
        latch.await(4, TimeUnit.SECONDS)
        runCatching { context.unbindService(connection) }
        return result
    }
}
