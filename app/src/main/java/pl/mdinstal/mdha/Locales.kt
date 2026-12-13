package pl.mdinstal.mdha

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Ustawia język zasobów (układy, napisy z res/values-en) zgodnie z wyborem w ustawieniach. */
object Locales {
    fun saved(context: Context): String =
        if (context.getSharedPreferences("mdha", Context.MODE_PRIVATE).getString("language", "pl") == "en") "en" else "pl"

    fun wrap(base: Context): Context {
        val code = saved(base)
        Lang.code = code
        val locale = if (code == "en") Locale.ENGLISH else Locale("pl", "PL")
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        return base.createConfigurationContext(configuration)
    }
}
