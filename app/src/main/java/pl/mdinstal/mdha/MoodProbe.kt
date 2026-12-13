package pl.mdinstal.mdha

import android.content.Context
import android.content.Intent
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
}
