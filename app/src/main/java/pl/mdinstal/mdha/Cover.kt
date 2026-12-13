package pl.mdinstal.mdha

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/** Okładka odtwarzanego utworu: obraz, rozmyte tło i kolor wyciągnięty z okładki. */
object Cover {
    class Art(
        val image: Bitmap,
        /** Bardzo mała, wygładzona wersja do rozciągnięcia na całe tło. */
        val backdrop: Bitmap,
        /** Wyrazisty kolor okładki; null, gdy jest szara. */
        val accent: Int?,
    )

    private val http = OkHttpClient()

    @Volatile
    private var last: Pair<String, Art>? = null

    /** Zwraca zapamiętaną okładkę tego adresu, jeśli już jest. */
    fun cached(path: String): Art? = last?.takeIf { it.first == path }?.second

    /**
     * Pobiera okładkę. [path]: adres względny (przez HA) albo pełny. [done] dostaje wynik na
     * wątku sieci, a null, gdy się nie udało; ekran sam przełącza się na wątek główny.
     */
    fun load(app: App, path: String, done: (Art?) -> Unit) {
        cached(path)?.let { done(it); return }
        val url = if (path.startsWith("/")) app.prefs.haUrl + path else path
        val call = try {
            http.newCall(Request.Builder().url(url).build())
        } catch (error: IllegalArgumentException) {
            done(null)
            return
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = done(null)

            override fun onResponse(call: Call, response: Response) {
                val art = try {
                    response.use { if (it.isSuccessful) it.body?.bytes() else null }?.let { decode(it) }
                } catch (error: IOException) {
                    null
                } catch (error: OutOfMemoryError) {
                    null
                }
                if (art != null) last = path to art
                done(art)
            }
        })
    }

    private fun decode(bytes: ByteArray): Art? {
        // Duże okładki zmniejszamy, monitor ma mało pamięci
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (options.outWidth / (sample * 2) >= 480) sample *= 2
        val image = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        // Dwa zmniejszenia z wygładzaniem dają tanie rozmycie bez RenderScriptu
        val medium = Bitmap.createScaledBitmap(image, 48, 48, true)
        val small = Bitmap.createScaledBitmap(medium, 12, 12, true)
        medium.recycle()
        return Art(image, small, vivid(small))
    }

    /** Najbardziej nasycony jasny kolor; szare okładki nie mają koloru. */
    private fun vivid(small: Bitmap): Int? {
        var best: Int? = null
        var bestScore = 0.25f
        val hsv = FloatArray(3)
        for (px in 0 until small.width) {
            for (py in 0 until small.height) {
                Color.colorToHSV(small.getPixel(px, py), hsv)
                if (hsv[2] < 0.35f) continue
                val score = hsv[1] * hsv[2]
                if (score > bestScore) {
                    bestScore = score
                    best = Color.HSVToColor(
                        floatArrayOf(hsv[0], hsv[1].coerceAtMost(0.85f), hsv[2].coerceAtLeast(0.8f))
                    )
                }
            }
        }
        return best
    }
}
