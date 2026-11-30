package pl.mdinstal.mdha

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** Tło ekranu głównego: wzgórza ze słońcem w dzień i księżycem w nocy. */
class SceneView(context: Context, attributes: AttributeSet?) : View(context, attributes) {
    var night = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Współrzędne dla obrazu 1024×559, rozciągane do rozmiaru widoku
    private val farHill = Path().apply {
        moveTo(0f, 370f)
        cubicTo(160f, 290f, 300f, 300f, 450f, 360f)
        cubicTo(600f, 420f, 760f, 420f, 1024f, 300f)
        lineTo(1024f, 559f)
        lineTo(0f, 559f)
        close()
    }
    private val nearHill = Path().apply {
        moveTo(0f, 430f)
        cubicTo(200f, 370f, 380f, 400f, 560f, 440f)
        cubicTo(740f, 480f, 860f, 430f, 1024f, 390f)
        lineTo(1024f, 559f)
        lineTo(0f, 559f)
        close()
    }
    private val stars = listOf(
        Triple(520f, 60f, 2f), Triple(640f, 150f, 1.5f), Triple(930f, 60f, 1.5f),
        Triple(720f, 48f, 2f), Triple(465f, 190f, 1.5f), Triple(970f, 220f, 2f),
    )

    override fun onDraw(canvas: Canvas) {
        // Dzienne kolory są na tyle ciemne, że biały tekst pozostaje czytelny
        val sky = color(if (night) "#16263F" else "#2D6DAE")
        canvas.drawColor(sky)
        canvas.save()
        // Niebo i wzgórza rozciągamy, słońce i księżyc zostają okrągłe
        val x = width / 1024f
        val y = height / 559f
        val moonX = 830f * x
        val moonY = 120f * y
        val size = minOf(x, y)
        if (night) {
            circle(canvas, moonX, moonY, 46f * size, color("#F4E3B5"))
            circle(canvas, moonX - 18f * size, moonY - 14f * size, 42f * size, sky)
            for ((starX, starY, radius) in stars) {
                circle(canvas, starX * x, starY * y, radius * size, color("#C9D6EE"))
            }
        } else {
            circle(canvas, moonX, moonY, 66f * size, color("#4A82BA"))
            circle(canvas, moonX, moonY, 46f * size, color("#FFD35C"))
        }
        canvas.scale(x, y)
        paint.color = color(if (night) "#1D3354" else "#3B7F57")
        canvas.drawPath(farHill, paint)
        paint.color = color(if (night) "#10203A" else "#24603F")
        canvas.drawPath(nearHill, paint)
        canvas.restore()
    }

    private fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun color(value: String) = Color.parseColor(value)
}
