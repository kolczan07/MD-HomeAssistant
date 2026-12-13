package pl.mdinstal.mdha

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Tła ekranu głównego rysowane kodem (bez plików obrazów) oraz zdjęcie użytkownika.
 * Współrzędne scen dotyczą obrazu 1024×559, rozciąganego do rozmiaru widoku; słońce
 * i księżyc zostają okrągłe. Dzienne kolory są na tyle ciemne, że biały tekst jest czytelny.
 */
object Scenes {
    enum class Scene(val key: String, private val polish: String) {
        HILLS("hills", "Wzgórza"),
        MOUNTAINS("mountains", "Góry"),
        FOREST("forest", "Las"),
        CITY("city", "Miasto"),
        LAKE("lake", "Jezioro");

        val title: String get() = Lang.tr(polish)

        companion object {
            fun of(key: String) = entries.firstOrNull { it.key == key } ?: HILLS
        }
    }

    private const val W = 1024f
    private const val H = 559f

    private val STARS = listOf(
        Triple(520f, 60f, 2f), Triple(640f, 150f, 1.5f), Triple(930f, 60f, 1.5f),
        Triple(720f, 48f, 2f), Triple(465f, 190f, 1.5f), Triple(970f, 220f, 2f),
        Triple(300f, 70f, 1.5f), Triple(150f, 140f, 2f), Triple(60f, 50f, 1.5f),
    )

    /** Rysuje zdjęcie, gdy jest podane, a w przeciwnym razie wybraną scenę. */
    fun draw(canvas: Canvas, width: Int, height: Int, scene: Scene, night: Boolean, photo: Bitmap?) {
        if (width <= 0 || height <= 0) return
        if (photo != null) {
            drawPhoto(canvas, width, height, photo)
            return
        }
        val painter = Painter(canvas, width, height, night)
        when (scene) {
            Scene.HILLS -> painter.hills()
            Scene.MOUNTAINS -> painter.mountains()
            Scene.FOREST -> painter.forest()
            Scene.CITY -> painter.city()
            Scene.LAKE -> painter.lake()
        }
    }

    // Zdjęcie wypełnia ekran, a ciemna poświata u góry i na dole utrzymuje czytelność tekstu
    private fun drawPhoto(canvas: Canvas, width: Int, height: Int, photo: Bitmap) {
        val scale = max(width / photo.width.toFloat(), height / photo.height.toFloat())
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate((width - photo.width * scale) / 2, (height - photo.height * scale) / 2)
        }
        canvas.drawBitmap(photo, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        val scrim = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(0x80000000.toInt(), 0x40000000, 0x40000000, 0x99000000.toInt()),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
    }

    private class Painter(
        val canvas: Canvas,
        val width: Int,
        val height: Int,
        val night: Boolean,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val x = width / W
        val y = height / H
        val size = minOf(x, y)

        fun parse(value: String) = Color.parseColor(value)

        fun pick(dark: String, light: String) = parse(if (night) dark else light)

        fun sky(top: Int, bottom: Int) {
            paint.shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(), top, bottom, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }

        fun circle(cx: Float, cy: Float, radius: Float, color: Int) {
            paint.color = color
            canvas.drawCircle(cx * x, cy * y, radius * size, paint)
        }

        fun fill(path: Path, color: Int) {
            paint.color = color
            canvas.save()
            canvas.scale(x, y)
            canvas.drawPath(path, paint)
            canvas.restore()
        }

        fun rect(left: Float, top: Float, right: Float, bottom: Float, color: Int) {
            paint.color = color
            canvas.drawRect(left * x, top * y, right * x, bottom * y, paint)
        }

        fun stars() {
            if (!night) return
            for ((sx, sy, radius) in STARS) circle(sx, sy, radius, parse("#C9D6EE"))
        }

        /** Słońce w dzień, księżyc w nocy, z miękką poświatą. */
        fun body(cx: Float, cy: Float) {
            if (night) {
                circle(cx, cy, 78f, 0x22F4E3B5)
                circle(cx, cy, 46f, parse("#F4E3B5"))
                circle(cx - 14f, cy + 10f, 7f, 0x22000000)
                circle(cx + 12f, cy - 12f, 5f, 0x22000000)
            } else {
                circle(cx, cy, 86f, 0x22FFE9A8)
                circle(cx, cy, 66f, parse("#4A82BA"))
                circle(cx, cy, 46f, parse("#FFD35C"))
            }
        }

        // Wzgórza: dawny wygląd ekranu głównego
        fun hills() {
            val sky = pick("#16263F", "#2D6DAE")
            canvas.drawColor(sky)
            val moonX = 830f
            val moonY = 120f
            if (night) {
                circle(moonX, moonY, 46f, parse("#F4E3B5"))
                circle(moonX - 18f, moonY - 14f, 42f, sky)
                for ((sx, sy, radius) in STARS.take(6)) circle(sx, sy, radius, parse("#C9D6EE"))
            } else {
                circle(moonX, moonY, 66f, parse("#4A82BA"))
                circle(moonX, moonY, 46f, parse("#FFD35C"))
            }
            val far = Path().apply {
                moveTo(0f, 370f)
                cubicTo(160f, 290f, 300f, 300f, 450f, 360f)
                cubicTo(600f, 420f, 760f, 420f, 1024f, 300f)
                lineTo(1024f, 559f)
                lineTo(0f, 559f)
                close()
            }
            val near = Path().apply {
                moveTo(0f, 430f)
                cubicTo(200f, 370f, 380f, 400f, 560f, 440f)
                cubicTo(740f, 480f, 860f, 430f, 1024f, 390f)
                lineTo(1024f, 559f)
                lineTo(0f, 559f)
                close()
            }
            fill(far, pick("#1D3354", "#3B7F57"))
            fill(near, pick("#10203A", "#24603F"))
        }

        fun mountains() {
            sky(pick("#0B1730", "#1F5C9E"), pick("#1C3558", "#6FA8D8"))
            stars()
            body(830f, 120f)
            val far = Path().apply {
                moveTo(0f, 380f)
                lineTo(120f, 250f); lineTo(210f, 330f); lineTo(330f, 200f); lineTo(470f, 350f)
                lineTo(590f, 260f); lineTo(720f, 360f); lineTo(850f, 230f); lineTo(1024f, 350f)
                lineTo(1024f, 559f); lineTo(0f, 559f)
                close()
            }
            fill(far, pick("#243D63", "#5C86AE"))
            for ((px, py) in listOf(120f to 250f, 330f to 200f, 590f to 260f, 850f to 230f)) {
                val cap = Path().apply {
                    moveTo(px, py)
                    lineTo(px - 34f, py + 50f); lineTo(px - 14f, py + 40f); lineTo(px, py + 58f)
                    lineTo(px + 16f, py + 42f); lineTo(px + 36f, py + 52f)
                    close()
                }
                fill(cap, pick("#7F93B5", "#EAF1F8"))
            }
            val near = Path().apply {
                moveTo(0f, 450f)
                lineTo(180f, 380f); lineTo(330f, 440f); lineTo(520f, 370f); lineTo(700f, 450f)
                lineTo(880f, 390f); lineTo(1024f, 440f)
                lineTo(1024f, 559f); lineTo(0f, 559f)
                close()
            }
            fill(near, pick("#162B4A", "#3E6E8C"))
            val ground = Path().apply {
                moveTo(0f, 500f)
                cubicTo(240f, 450f, 420f, 490f, 600f, 510f)
                cubicTo(780f, 530f, 900f, 490f, 1024f, 470f)
                lineTo(1024f, 559f); lineTo(0f, 559f)
                close()
            }
            fill(ground, pick("#0E1D35", "#2B5A45"))
        }

        private fun pines(baseY: Float, count: Int, treeHeight: Float, treeWidth: Float,
                          color: Int, phase: Float) {
            val step = W / count
            for (i in 0 until count) {
                val cx = (i + 0.5f + 0.35f * sin(i * 1.7f + phase)) * step
                val h = treeHeight * (0.8f + 0.35f * abs(sin(i * 2.3f + phase)))
                for (tier in 0..2) {
                    val apex = baseY - h + tier * h * 0.27f
                    val half = treeWidth * (0.5f + 0.22f * tier)
                    val path = Path().apply {
                        moveTo(cx, apex)
                        lineTo(cx - half, apex + h * 0.45f)
                        lineTo(cx + half, apex + h * 0.45f)
                        close()
                    }
                    fill(path, color)
                }
            }
        }

        fun forest() {
            sky(pick("#0C1A2E", "#2A6AA8"), pick("#1B3A4B", "#8EC3E8"))
            stars()
            body(800f, 110f)
            val hill = Path().apply {
                moveTo(0f, 400f)
                cubicTo(200f, 340f, 420f, 360f, 620f, 390f)
                cubicTo(800f, 415f, 920f, 370f, 1024f, 340f)
                lineTo(1024f, 559f); lineTo(0f, 559f)
                close()
            }
            fill(hill, pick("#1B3A4B", "#4F8B6B"))
            pines(430f, 17, 110f, 30f, pick("#12303A", "#3C7A5A"), 0.5f)
            pines(500f, 12, 150f, 40f, pick("#0A1E27", "#1F5C42"), 2.1f)
            val ground = Path().apply {
                moveTo(0f, 520f)
                cubicTo(300f, 495f, 700f, 505f, 1024f, 485f)
                lineTo(1024f, 559f); lineTo(0f, 559f)
                close()
            }
            fill(ground, pick("#07141B", "#17432F"))
        }

        private fun skyline(random: Random, baseY: Float, minHeight: Int, maxHeight: Int,
                            color: Int, windows: Boolean) {
            var left = -10f
            while (left < W) {
                val w = 50f + random.nextInt(60)
                val h = (minHeight + random.nextInt(maxHeight - minHeight)).toFloat()
                rect(left, baseY - h, left + w, 559f, color)
                if (windows) {
                    var wx = left + 8f
                    while (wx + 8f < left + w - 4f) {
                        var wy = baseY - h + 12f
                        while (wy + 10f < 550f) {
                            val lit = random.nextInt(100) < 38
                            if (night && lit) rect(wx, wy, wx + 8f, wy + 11f, parse("#F2D27A"))
                            else if (!night && lit) rect(wx, wy, wx + 8f, wy + 11f, 0x33BFD8EE)
                            wy += 24f
                        }
                        wx += 18f
                    }
                }
                left += w + 4f + random.nextInt(8)
            }
        }

        fun city() {
            sky(pick("#070E1F", "#3A78B5"), pick("#1C2B4D", "#A9CBE6"))
            stars()
            body(840f, 110f)
            skyline(Random(7), 559f, 150, 300, pick("#14213D", "#6D93B5"), windows = false)
            skyline(Random(11), 559f, 90, 230, pick("#0A1226", "#3A5878"), windows = true)
            rect(0f, 545f, W, 559f, pick("#05080F", "#243B52"))
        }

        fun lake() {
            val horizon = 330f
            sky(pick("#0B1730", "#2B72B8"), pick("#223C63", "#9CC9EA"))
            stars()
            body(780f, 120f)
            val far = Path().apply {
                moveTo(0f, horizon)
                cubicTo(140f, 250f, 260f, 250f, 380f, 300f)
                cubicTo(480f, 340f, 560f, 270f, 700f, 285f)
                cubicTo(840f, 300f, 930f, 250f, 1024f, 290f)
                lineTo(1024f, horizon); close()
            }
            fill(far, pick("#1A3050", "#4F86A8"))
            paint.shader = LinearGradient(
                0f, horizon * y, 0f, height.toFloat(),
                pick("#14284A", "#4E9AC9"), pick("#08142A", "#2B6C9A"), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, horizon * y, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
            // Odbicie słońca albo księżyca na wodzie
            val glow = if (night) 0x55F4E3B5 else 0x66FFE9A8
            for (i in 0..5) {
                val half = 60f - i * 9f
                rect(780f - half, horizon + 14f + i * 26f, 780f + half, horizon + 24f + i * 26f, glow)
            }
            val left = Path().apply {
                moveTo(0f, 470f)
                cubicTo(120f, 440f, 230f, 480f, 330f, 520f)
                lineTo(380f, 559f); lineTo(0f, 559f); close()
            }
            val right = Path().apply {
                moveTo(1024f, 490f)
                cubicTo(920f, 470f, 840f, 510f, 760f, 559f)
                lineTo(1024f, 559f); close()
            }
            fill(left, pick("#07101F", "#1F5238"))
            fill(right, pick("#07101F", "#1F5238"))
        }
    }
}
