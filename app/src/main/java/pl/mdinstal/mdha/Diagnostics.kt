package pl.mdinstal.mdha

import android.Manifest
import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Zbiera dane do diagnostyki w panelu WWW. Bez haseł i tokenów. */
object Diagnostics {
    /** Czyta dyski i właściwości systemu, więc poza wątkiem głównym. */
    fun system(context: Context): JSONObject = JSONObject()
        .put("app", app(context))
        .put("storage", storage(context))
        .put("memory", memory(context))
        .put("permissions", permissions(context))
        .put("screen", screen(context))

    private fun app(context: Context) = JSONObject()
        .put(Lang.tr("Wersja MD Home"), version(context))
        .put("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        .put("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
        .put("Firmware", Build.DISPLAY)
        .put("WebView", webView())
        .put(Lang.tr("Procesor"), Build.SUPPORTED_ABIS.joinToString())
        .put(Lang.tr("Monitor działa od"), duration(SystemClock.elapsedRealtime()))
        .put(Lang.tr("Aplikacja działa od"), duration(SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()))
        .put(Lang.tr("Ekran startowy systemu"), Launcher.currentHome(context))
        .put(Lang.tr("MD Home jako startowy"), Lang.tr(if (Launcher.isEnabled(context)) "włączony" else "wyłączony"))

    /** Od wersji WebView zależy, czy działa plan domu. */
    private fun webView(): String = try {
        WebView.getCurrentWebViewPackage()?.versionName ?: Lang.tr("brak")
    } catch (error: Exception) {
        Lang.tr("brak")
    }

    fun version(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private fun storage(context: Context): JSONObject {
        val info = context.applicationInfo
        val result = JSONObject()
        // Tyle pokazuje system w informacjach o aplikacji
        runCatching {
            val stats = context.getSystemService(StorageStatsManager::class.java)
                .queryStatsForPackage(
                    StorageManager.UUID_DEFAULT, context.packageName, Process.myUserHandle()
                )
            result.put(Lang.tr("Aplikacja"), megabytes(stats.appBytes))
            result.put(Lang.tr("Dane (z cache)"), megabytes(stats.dataBytes))
            result.put(Lang.tr("W tym cache"), megabytes(stats.cacheBytes))
            result.put(Lang.tr("Razem"), megabytes(stats.appBytes + stats.dataBytes))
        }.onFailure { result.put(Lang.tr("Statystyki systemu"), Lang.tr("niedostępne: %s", it.message)) }
        result.put(Lang.tr("Plik APK"), megabytes(File(info.sourceDir).length()))
        result.put(Lang.tr("Biblioteki natywne"), megabytes(size(File(info.nativeLibraryDir))))
        result.put(Lang.tr("Pobrane aktualizacje"), megabytes(size(File(context.cacheDir, "updates"))))
        runCatching {
            val disk = StatFs(context.filesDir.path)
            result.put(
                "Wolne na monitorze",
                "${megabytes(disk.availableBytes)} z ${megabytes(disk.totalBytes)}",
            )
        }
        val root = context.dataDir
        val files = root.walkTopDown().filter { it.isFile }.map { it to it.length() }
            .sortedByDescending { it.second }.take(15).toList()
        result.put("largest", JSONArray(files.map { (file, bytes) ->
            "${megabytes(bytes)}  ${file.relativeTo(root).path}"
        }))
        return result
    }

    private fun memory(context: Context): JSONObject {
        val system = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(system)
        return JSONObject()
            .put(Lang.tr("Wolna pamięć RAM"), Lang.tr("%s z %s", megabytes(system.availMem), megabytes(system.totalMem)))
            .put(Lang.tr("System zgłasza brak pamięci"), Lang.tr(if (system.lowMemory) "tak" else "nie"))
    }

    private fun permissions(context: Context): JSONObject {
        fun yes(value: Boolean) = Lang.tr(if (value) "jest" else "brak")
        return JSONObject()
            .put(
                "Mikrofon",
                yes(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED),
            )
            .put(Lang.tr("Wyświetlanie nad innymi"), yes(Settings.canDrawOverlays(context)))
            .put(Lang.tr("Instalowanie aktualizacji"), yes(context.packageManager.canRequestPackageInstalls()))
    }

    /** Ustawienia, które mogą chować pasek nawigacji. */
    private fun screen(context: Context): JSONObject {
        val resolver = context.contentResolver
        val metrics = context.resources.displayMetrics
        val system = Resources.getSystem()
        fun resource(name: String, type: String): String {
            val id = system.getIdentifier(name, type, "android")
            return when {
                id == 0 -> "brak"
                type == "bool" -> system.getBoolean(id).toString()
                type == "integer" -> system.getInteger(id).toString()
                else -> "${system.getDimensionPixelSize(id)} px"
            }
        }
        fun setting(read: () -> String?) = runCatching { read() ?: "nie ustawione" }
            .getOrElse { Lang.tr("brak dostępu") }
        return JSONObject()
            .put(Lang.tr("Ekran"), "${metrics.widthPixels}×${metrics.heightPixels}, ${metrics.densityDpi} dpi")
            .put("policy_control", setting { Settings.Global.getString(resolver, "policy_control") })
            .put("navigation_mode", setting { Settings.Secure.getString(resolver, "navigation_mode") })
            .put("config_showNavigationBar", resource("config_showNavigationBar", "bool"))
            .put("navigation_bar_height", resource("navigation_bar_height", "dimen"))
            .put("qemu.hw.mainkeys", property("qemu.hw.mainkeys"))
    }

    private fun property(name: String): String = runCatching {
        val process = ProcessBuilder("getprop", name).redirectErrorStream(true).start()
        val value = process.inputStream.bufferedReader().use { it.readText() }.trim()
        value.ifEmpty { "nie ustawione" }
    }.getOrElse { Lang.tr("brak dostępu") }

    fun size(folder: File): Long =
        folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / 1_048_576.0)

    private fun duration(ms: Long): String {
        val minutes = ms / 60_000
        return "${minutes / 1440} d ${minutes / 60 % 24} h ${minutes % 60} min"
    }
}
