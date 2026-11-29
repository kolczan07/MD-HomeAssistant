package pl.mdinstal.mdha

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

data class UpdateInfo(val version: String, val url: String, val notes: String, val size: Long)

/** Aktualizacje z GitHub Releases, tak jak w MD-Tools (repo publiczne). */
object Updater {
    private const val API = "https://api.github.com/repos/kolczan07/MD-HomeAssistant/releases"

    /** Najnowsze zwykłe wydanie. Blokujące. null = brak wydania z plikiem APK. */
    fun latest(): UpdateInfo? {
        val body = get("$API/latest") ?: return null
        return releaseAsset(JSONObject(body))
    }

    /** Stałe wydanie „debug”, nadpisywane przy każdym buildzie. Blokujące. */
    fun latestDebug(): UpdateInfo? {
        get("$API/tags/debug")?.let { body -> debugAsset(JSONObject(body))?.let { return it } }
        // Zapasowo: ostatnie wydania, które mają archiwum ZIP
        val list = JSONArray(get("$API?per_page=10") ?: return null)
        for (i in 0 until list.length()) {
            val release = list.getJSONObject(i)
            val info = debugAsset(release)
            if (info != null && info.url.endsWith(".zip", ignoreCase = true)) return info
        }
        return null
    }

    /** Plik APK zwykłego wydania: bez „debug” w nazwie, a gdy takiego brak, pierwszy APK. */
    fun releaseAsset(release: JSONObject): UpdateInfo? {
        val apks = assets(release).filter { it.first.endsWith(".apk", ignoreCase = true) }
        return (apks.firstOrNull { !it.first.contains("debug", ignoreCase = true) }
            ?: apks.firstOrNull())?.second
    }

    /** Archiwum ZIP z APK w środku albo bezpośrednio APK z „debug” w nazwie. */
    fun debugAsset(release: JSONObject): UpdateInfo? {
        val files = assets(release)
        return (files.firstOrNull { it.first.endsWith(".zip", ignoreCase = true) }
            ?: files.firstOrNull {
                it.first.endsWith(".apk", ignoreCase = true) &&
                    it.first.contains("debug", ignoreCase = true)
            })?.second
    }

    private fun assets(release: JSONObject): List<Pair<String, UpdateInfo>> {
        val version = release.optString("tag_name").removePrefix("v").removePrefix("V")
        // Linia „Full Changelog” dopisywana przez GitHub nic nie mówi
        val notes = (if (release.isNull("body")) "" else release.optString("body"))
            .lines()
            .filterNot { it.contains("Full Changelog", ignoreCase = true) }
            .joinToString("\n")
            .trim()
        val list = release.optJSONArray("assets") ?: return emptyList()
        return (0 until list.length()).map {
            val asset = list.getJSONObject(it)
            asset.optString("name") to UpdateInfo(
                version, asset.optString("browser_download_url"), notes, asset.optLong("size")
            )
        }
    }

    /** Porównuje wersje po liczbach: „0.10” jest nowsza od „0.9”. */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(version: String) = version.split('.', '-')
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "MD-Home")
        return connection
    }

    /** null przy 404 (nie ma takiego wydania); inne błędy to wyjątek. */
    private fun get(url: String): String? {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code == 404) return null
            if (code !in 200..299) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun folder(context: Context) = File(context.cacheDir, "updates")

    /** Usuwa pobrane wcześniej pliki aktualizacji. */
    fun cleanUp(context: Context) {
        folder(context).deleteRecursively()
    }

    /** Pobiera plik wydania i zwraca gotowy APK (ZIP rozpakowuje). Blokujące. */
    fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File {
        val folder = folder(context).apply {
            deleteRecursively()
            mkdirs()
        }
        val zipped = info.url.substringBefore('?').endsWith(".zip", ignoreCase = true)
        val file = File(folder, if (zipped) "update.zip" else "update.apk")
        val connection = open(info.url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: info.size
            var done = 0L
            var shown = -1
            connection.inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent)
                        }
                    }
                }
            }
            if (info.size > 0 && done != info.size) throw IOException("pobrano niepełny plik")
        } finally {
            connection.disconnect()
        }
        return if (zipped) extractApk(file) else file
    }

    /** Wyjmuje APK z archiwum. Nazwy z archiwum nie wyznaczają ścieżki zapisu. */
    fun extractApk(zip: File): File {
        val apk = File(zip.parentFile, "update.apk")
        var found = false
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (!found) {
                val entry = input.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                    FileOutputStream(apk).use { input.copyTo(it) }
                    found = true
                }
            }
        }
        zip.delete()
        if (!found) throw IOException("w archiwum nie ma pliku APK")
        return apk
    }

    /**
     * Otwiera ekran zgody na instalowanie z tej aplikacji, jeśli jej brakuje.
     * Zwraca false, gdy użytkownik ma teraz wyrazić zgodę i spróbować ponownie.
     */
    fun ensurePermission(context: Context): Boolean {
        if (context.packageManager.canRequestPackageInstalls()) return true
        return try {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                )
            )
            false
        } catch (error: Exception) {
            // Monitor może nie mieć tego ekranu: próbujemy od razu instalatora
            AppLog.add("Aktualizacja: brak ekranu zgody na instalację")
            true
        }
    }

    /** Uruchamia instalator Androida. Rzuca wyjątek, gdy system go nie udostępnia. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
