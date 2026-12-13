package pl.mdinstal.mdha

import android.app.Activity
import android.content.Context
import android.util.TypedValue

/** Motywy kolorystyczne i kolory akcentu wybierane w ustawieniach wyglądu. */
object Themes {
    enum class Base(val key: String, val title: String, val style: Int) {
        NAVY("navy", "Granat", R.style.AppTheme),
        AMOLED("amoled", "AMOLED", R.style.ThemeAmoled),
        LIGHT("light", "Jasny", R.style.ThemeLight);

        companion object {
            fun of(key: String) = entries.firstOrNull { it.key == key } ?: NAVY
        }
    }

    enum class Accent(val key: String, val title: String, val style: Int, val swatch: Int) {
        ORANGE("orange", "Pomarańcz", R.style.AccentOrange, 0xFFFFB648.toInt()),
        GREEN("green", "Zieleń", R.style.AccentGreen, 0xFF5FD08A.toInt()),
        BLUE("blue", "Błękit", R.style.AccentBlue, 0xFF6EC6FF.toInt()),
        PURPLE("purple", "Fiolet", R.style.AccentPurple, 0xFFB79CFF.toInt()),
        PINK("pink", "Róż", R.style.AccentPink, 0xFFFF7A9C.toInt());

        companion object {
            fun of(key: String) = entries.firstOrNull { it.key == key } ?: ORANGE
        }
    }

    /** Wywoływane na początku onCreate, przed setContentView. */
    fun apply(activity: Activity, prefs: Prefs, darkOnly: Boolean = false) {
        // Ekrany z obrazem z kamery zostają ciemne także przy jasnym motywie
        val base = Base.of(prefs.theme).let { if (darkOnly && it == Base.LIGHT) Base.NAVY else it }
        activity.setTheme(base.style)
        activity.theme.applyStyle(Accent.of(prefs.accent).style, true)
    }

    /** Kolor z motywu ekranu, np. [R.attr.mdText]. */
    fun color(context: Context, attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return value.data
    }
}
