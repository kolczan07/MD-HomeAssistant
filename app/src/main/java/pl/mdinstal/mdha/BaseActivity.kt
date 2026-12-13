package pl.mdinstal.mdha

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import java.util.Calendar

/**
 * Skaluje interfejs tak, aby dłuższy bok ekranu miał 1024 dp. Dzięki temu układ wygląda
 * jak na makiecie niezależnie od gęstości ustawionej w systemie monitora.
 */
abstract class BaseActivity : Activity() {
    protected val app get() = application as App

    /** true: ekran ma zawsze ciemny motyw, bo leży na obrazie z kamery. */
    protected open val darkOnly: Boolean get() = false

    /** false: ekran sam rysuje tło albo leży na obrazie z kamery. */
    protected open val usesWallpaper: Boolean get() = true

    override fun attachBaseContext(base: Context) {
        val metrics = base.resources.displayMetrics
        val longer = maxOf(metrics.widthPixels, metrics.heightPixels)
        val localized = Locales.wrap(base)
        val configuration = Configuration(localized.resources.configuration)
        configuration.densityDpi = (longer * 160 / 1024).coerceAtLeast(80)
        configuration.fontScale = 1f
        super.attachBaseContext(localized.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Motyw musi być ustawiony przed utworzeniem widoków
        Themes.apply(this, app.prefs, darkOnly)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        look = lookStamp()
        if (usesWallpaper && app.prefs.wallpaperEverywhere) {
            val prefs = app.prefs
            val photo = if (prefs.wallpaperMode == "photo") Wallpaper.photo(this) else null
            val night = HomeInfo.isNight(
                app.entities[Entities.SUN]?.state,
                Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            )
            // Kolor tła motywu pod tapetą zostawia widoczne tylko ślady obrazu
            val dim = (themed(R.attr.mdBg) and 0x00FFFFFF) or 0xCC000000.toInt()
            window.setBackgroundDrawable(
                WallpaperDrawable(Scenes.Scene.of(prefs.wallpaperScene), photo, night, dim)
            )
        }
    }

    private var look = ""

    /** Wszystko, co zmienia wygląd ekranów; po zmianie ekrany budują się od nowa. */
    private fun lookStamp(): String {
        val prefs = app.prefs
        return listOf(
            prefs.language, prefs.theme, prefs.accent, prefs.wallpaperEverywhere, prefs.wallpaperMode,
            prefs.wallpaperScene, Wallpaper.file(this).lastModified(),
        ).joinToString("|")
    }

    /** Odświeża ekran, jeśli motyw albo tapeta zmieniły się, gdy był schowany. Zwraca true, gdy tak. */
    protected fun recreateIfLookChanged(): Boolean {
        if (lookStamp() == look) return false
        recreate()
        return true
    }

    override fun onStart() {
        super.onStart()
        recreateIfLookChanged()
    }

    /** Kolor z bieżącego motywu, np. `themed(R.attr.mdText)`. */
    protected fun themed(attr: Int): Int = Themes.color(this, attr)
}
