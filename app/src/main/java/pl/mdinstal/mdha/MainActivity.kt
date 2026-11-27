package pl.mdinstal.mdha

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast

class MainActivity : BaseActivity() {
    private val haListener = HaClient.Listener { render() }
    private val intercomListener = Intercom.Listener { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.tile_intercom).setOnClickListener {
            startActivity(IntercomActivity.intent(this, popup = false))
        }
        findViewById<View>(R.id.button_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        for (id in intArrayOf(R.id.tile_lights, R.id.tile_heating, R.id.tile_music)) {
            findViewById<View>(id).setOnClickListener {
                Toast.makeText(this, "Dojdzie w kolejnym etapie", Toast.LENGTH_SHORT).show()
            }
        }
        HaService.start(this)
        if (!app.prefs.configured) startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onStart() {
        super.onStart()
        app.ha.addListener(haListener)
        app.intercom.addListener(intercomListener)
        render()
    }

    override fun onStop() {
        app.ha.removeListener(haListener)
        app.intercom.removeListener(intercomListener)
        super.onStop()
    }

    private fun render() {
        val status = when (app.ha.status) {
            HaClient.Status.ONLINE -> "połączono"
            HaClient.Status.CONNECTING -> "łączenie…"
            HaClient.Status.OFFLINE -> "brak połączenia"
            HaClient.Status.AUTH_FAILED -> "zły token"
            HaClient.Status.OFF -> "nieskonfigurowany"
        }
        findViewById<TextView>(R.id.text_status).text = "Home Assistant: $status"
        val intercom = app.intercom
        findViewById<TextView>(R.id.text_intercom).text = when {
            app.ha.status != HaClient.Status.ONLINE -> "Podgląd, rozmowa, furtka"
            intercom.problem.isNotEmpty() -> intercom.problem
            intercom.ready && !intercom.registered -> "Furtka nie łączy się z HA"
            else -> "Podgląd, rozmowa, furtka"
        }
    }
}
