package pl.mdinstal.mdha

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast

/** Wspólna część ekranów z encjami: nagłówek, stan połączenia i odświeżanie. */
abstract class EntityScreen : BaseActivity() {
    private val entityListener = Entities.Listener { render() }
    private val haListener = HaClient.Listener { render() }

    protected abstract fun render()

    protected fun setUpHeader(title: String, group: Group) {
        findViewById<TextView>(R.id.text_screen_title).text = title
        findViewById<android.view.View>(R.id.button_back).setOnClickListener { finish() }
        findViewById<android.view.View>(R.id.button_choose).setOnClickListener {
            startActivity(SelectActivity.intent(this, group))
        }
    }

    protected fun renderConnection() {
        findViewById<TextView>(R.id.text_connection).text =
            if (app.ha.status == HaClient.Status.ONLINE) "" else "Brak połączenia z Home Assistant"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HaService.start(this)
    }

    override fun onStart() {
        super.onStart()
        app.entities.addListener(entityListener)
        app.ha.addListener(haListener)
        app.entities.onError = { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        render()
    }

    override fun onStop() {
        app.entities.removeListener(entityListener)
        app.ha.removeListener(haListener)
        super.onStop()
    }
}
