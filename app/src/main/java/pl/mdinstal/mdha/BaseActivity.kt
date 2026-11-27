package pl.mdinstal.mdha

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager

/**
 * Skaluje interfejs tak, aby dłuższy bok ekranu miał 1024 dp. Dzięki temu układ wygląda
 * jak na makiecie niezależnie od gęstości ustawionej w systemie monitora.
 */
abstract class BaseActivity : Activity() {
    protected val app get() = application as App

    override fun attachBaseContext(base: Context) {
        val metrics = base.resources.displayMetrics
        val longer = maxOf(metrics.widthPixels, metrics.heightPixels)
        val configuration = Configuration(base.resources.configuration)
        configuration.densityDpi = (longer * 160 / 1024).coerceAtLeast(80)
        configuration.fontScale = 1f
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }
}
