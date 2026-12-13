package pl.mdinstal.mdha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import java.io.File
import kotlin.math.max

/** Zdjęcie użytkownika jako tapeta: zapis na monitorze i odczyt z pamięci podręcznej. */
object Wallpaper {
    private const val FILE = "wallpaper.jpg"

    /** Dłuższy bok zapisanego zdjęcia; więcej monitor i tak nie pokaże. */
    private const val MAX_SIDE = 1280
    private const val MAX_PIXELS = 60_000_000L

    private var cached: Bitmap? = null
    private var cachedStamp = 0L

    fun file(context: Context) = File(context.filesDir, FILE)

    fun hasPhoto(context: Context) = file(context).isFile

    @Synchronized
    fun photo(context: Context): Bitmap? {
        val file = file(context)
        if (!file.isFile) {
            cached = null
            return null
        }
        val stamp = file.lastModified() xor file.length()
        if (cached != null && cachedStamp == stamp) return cached
        cached = try {
            BitmapFactory.decodeFile(file.path)
        } catch (error: OutOfMemoryError) {
            null
        }
        cachedStamp = stamp
        return cached
    }

    /** Odczytane bajty zapisanego zdjęcia dla panelu WWW; null, gdy go nie ma. */
    fun bytes(context: Context): ByteArray? = file(context).takeIf { it.isFile }?.readBytes()

    /**
     * Zapisuje przesłane zdjęcie: sprawdza, że to obraz, zmniejsza do [MAX_SIDE] i zapisuje
     * jako JPEG. Zwraca opis błędu albo null.
     */
    @Synchronized
    fun save(context: Context, data: ByteArray): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return "To nie jest obraz"
        if (bounds.outWidth.toLong() * bounds.outHeight > MAX_PIXELS) return Lang.tr("Obraz jest za duży")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = try {
            BitmapFactory.decodeByteArray(
                data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample },
            )
        } catch (error: OutOfMemoryError) {
            null
        } ?: return Lang.tr("Nie można odczytać obrazu")
        val longer = max(decoded.width, decoded.height)
        val scaled = if (longer > MAX_SIDE) {
            val ratio = MAX_SIDE / longer.toFloat()
            Bitmap.createScaledBitmap(
                decoded, (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1), true,
            ).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        val target = file(context)
        val temporary = File(target.parentFile, "$FILE.tmp")
        try {
            temporary.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (!temporary.renameTo(target)) {
                target.delete()
                if (!temporary.renameTo(target)) return Lang.tr("Nie można zapisać zdjęcia")
            }
        } finally {
            temporary.delete()
            scaled.recycle()
        }
        cached = null
        return null
    }

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
        cached = null
    }
}

/**
 * Tło okna innych ekranów: scena albo zdjęcie pod półprzezroczystą warstwą koloru tła motywu,
 * dzięki której tekst zostaje czytelny. Obraz rysuje się raz do bitmapy.
 */
class WallpaperDrawable(
    private val scene: Scenes.Scene,
    private val photo: Bitmap?,
    private val night: Boolean,
    /** Kolor warstwy przyciemniającej wraz z przezroczystością. */
    private val dim: Int,
) : Drawable() {
    private var cache: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas) {
        val area = bounds
        if (area.isEmpty) return
        var bitmap = cache
        if (bitmap == null || bitmap.width != area.width() || bitmap.height != area.height()) {
            bitmap = Bitmap.createBitmap(area.width(), area.height(), Bitmap.Config.ARGB_8888)
            val layer = Canvas(bitmap)
            Scenes.draw(layer, area.width(), area.height(), scene, night, photo)
            layer.drawColor(dim)
            cache = bitmap
        }
        canvas.drawBitmap(bitmap, area.left.toFloat(), area.top.toFloat(), paint)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
