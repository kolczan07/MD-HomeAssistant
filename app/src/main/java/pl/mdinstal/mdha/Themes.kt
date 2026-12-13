package pl.mdinstal.mdha

import android.app.Activity
import android.content.Context
import android.util.TypedValue

/** Motywy kolorystyczne i kolory akcentu wybierane w ustawieniach wyglądu. */
object Themes {
    enum class Base(val key: String, private val polish: String, val style: Int) {
        NAVY("navy", "Granat", R.style.AppTheme),
        AMOLED("amoled", "AMOLED", R.style.ThemeAmoled),
        LIGHT("light", "Jasny", R.style.ThemeLight);

        val title: String get() = Lang.tr(polish)

        companion object {
            fun of(key: String) = entries.firstOrNull { it.key == key } ?: NAVY
        }
    }

    enum class Accent(val key: String, private val polish: String, val style: Int, val swatch: Int) {
        ORANGE("orange", "Pomarańcz", R.style.AccentOrange, 0xFFFFB648.toInt()),
        YELLOW("yellow", "Żółć", R.style.AccentYellow, 0xFFFFE066.toInt()),
        LIME("lime", "Limonka", R.style.AccentLime, 0xFFB5E655.toInt()),
        GREEN("green", "Zieleń", R.style.AccentGreen, 0xFF5FD08A.toInt()),
        MINT("mint", "Mięta", R.style.AccentMint, 0xFF7FE5C8.toInt()),
        TEAL("teal", "Morski", R.style.AccentTeal, 0xFF3CC4C4.toInt()),
        CYAN("cyan", "Cyjan", R.style.AccentCyan, 0xFF5FD6F5.toInt()),
        BLUE("blue", "Błękit", R.style.AccentBlue, 0xFF6EC6FF.toInt()),
        INDIGO("indigo", "Indygo", R.style.AccentIndigo, 0xFF8C9EFF.toInt()),
        PURPLE("purple", "Fiolet", R.style.AccentPurple, 0xFFB79CFF.toInt()),
        MAGENTA("magenta", "Magenta", R.style.AccentMagenta, 0xFFE58CFF.toInt()),
        PINK("pink", "Róż", R.style.AccentPink, 0xFFFF7A9C.toInt()),
        RED("red", "Czerwień", R.style.AccentRed, 0xFFFF6B6B.toInt()),
        CORAL("coral", "Koral", R.style.AccentCoral, 0xFFFF9A76.toInt()),
        SAND("sand", "Piasek", R.style.AccentSand, 0xFFE6C9A0.toInt()),
        SILVER("silver", "Srebro", R.style.AccentSilver, 0xFFD5DBE5.toInt());

        val title: String get() = Lang.tr(polish)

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
