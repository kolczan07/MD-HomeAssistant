package pl.mdinstal.mdha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View

/** Tło ekranu głównego: wybrana scena (dzień i noc) albo zdjęcie użytkownika. */
class SceneView(context: Context, attributes: AttributeSet?) : View(context, attributes) {
    var night = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private var scene = Scenes.Scene.HILLS
    private var photo: Bitmap? = null

    /** Zmiana sceny albo zdjęcia; bez zmiany nic nie rysuje się na nowo. */
    fun setLook(scene: Scenes.Scene, photo: Bitmap?) {
        if (this.scene == scene && this.photo === photo) return
        this.scene = scene
        this.photo = photo
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        Scenes.draw(canvas, width, height, scene, night, photo)
    }
}
