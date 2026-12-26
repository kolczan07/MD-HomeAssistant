package pl.mdinstal.mdha

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Plan domu z pliku użytkownika w WebView. Skrypt planu nie ma dostępu do sieci ani do tokenu; światłami
 * steruje przez [Host]. WebView istnieje tylko, gdy ekran jest widoczny, bo zajmuje dużo pamięci.
 */
class PlanActivity : EntityScreen() {
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var started = false
    private var ready = false
    private var sent = ""
    private var ids: Set<String> = emptySet()
    private var lights: Set<String> = emptySet()
    private var screens: Set<String> = emptySet()

    /** Adres obrazu na ekranie TV → `data:`; pusty tekst: pobieranie trwa albo się nie udało. */
    private val pictures = LinkedHashMap<String, String>()

    private val push = Runnable { sendStates() }

    // Nieużywany plan zamyka się sam, żeby nie trzymać pamięci monitora
    private val idle = Runnable { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_plan)
        setUpHeader(Lang.tr("Plan domu"))
        findViewById<View>(R.id.button_list).setOnClickListener {
            startActivity(Intent(this, LightsActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing) return
        open()
        restartIdle()
    }

    override fun onStop() {
        main.removeCallbacks(idle)
        close()
        super.onStop()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        restartIdle()
        return super.dispatchTouchEvent(event)
    }

    private fun restartIdle() {
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
    }

    override fun render() {
        renderConnection()
        // Kilka zmian naraz wysyłamy razem
        main.removeCallbacks(push)
        if (ready) main.postDelayed(push, 60)
    }

    private fun message(text: String?) {
        findViewById<TextView>(R.id.text_plan).apply {
            this.text = text.orEmpty()
            visibility = if (text == null) View.GONE else View.VISIBLE
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun open() {
        close()
        val info = Plan.info(this)
        if (info == null) {
            message(Lang.tr("Nie ma pliku planu. Wgraj go w panelu WWW, zakładka „Plan domu”."))
            return
        }
        message(Lang.tr("Wczytuję plan…"))
        val config = app.prefs.planConfig
        ids = Plan.entities(config) + Entities.SUN
        lights = Plan.entities(config, "light")
        screens = Plan.entities(config, "tv")
        val view = try {
            WebView(this)
        } catch (error: Exception) {
            // Urządzenie bez WebView albo w trakcie jego aktualizacji
            AppLog.add("Plan: brak WebView: ${error.message}")
            message(Lang.tr("Na tym urządzeniu nie działa WebView, więc plan nie może się wyświetlić."))
            return
        }
        web = view
        view.setBackgroundColor(BACKGROUND)
        view.settings.apply {
            javaScriptEnabled = true
            // Układ strony liczy się dla szerokości 1024 niezależnie od gęstości ekranu
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            textZoom = 100
            cacheMode = WebSettings.LOAD_NO_CACHE
            allowFileAccess = false
            allowContentAccess = false
        }
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        view.addJavascriptInterface(Host(view), "MdHost")
        view.webViewClient = client(info.getString("tag"), config)
        findViewById<FrameLayout>(R.id.plan_host).addView(
            view, 0,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        view.loadUrl(ORIGIN)
    }

    private fun close() {
        main.removeCallbacks(push)
        started = false
        ready = false
        sent = ""
        val view = web ?: return
        web = null
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private fun client(tag: String, rooms: JSONObject) = object : WebViewClient() {
        // Wątek WebView; każdy adres spoza planu kończy się pustą odpowiedzią 404
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
            when (request.url.toString()) {
                ORIGIN -> reply("text/html", assets.open("plan/index.html"))
                "${ORIGIN}card.js" -> try {
                    reply("text/javascript", Plan.file(this@PlanActivity).inputStream())
                } catch (error: java.io.IOException) {
                    missing()
                }
                else -> missing()
            }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun onPageFinished(view: WebView, url: String) {
            if (view !== web || started) return
            started = true
            val config = JSONObject(rooms.toString()).put("title", Lang.tr("Dom"))
                .put("mode", "auto").put("show_list", true).put("fill", true)
            view.evaluateJavascript("MdPlan.start(${JSONObject.quote(tag)}, $config)", null)
        }

        // Bez tego awaria procesu WebView (np. brak pamięci) zamknęłaby całą aplikację
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            AppLog.add("Plan: WebView zamknięty przez system (awaria: ${detail.didCrash()})")
            if (view === web) {
                close()
                message(Lang.tr("System zamknął plan, prawdopodobnie zabrakło pamięci. Spróbuj planu 2D."))
            }
            return true
        }
    }

    private fun reply(type: String, stream: InputStream) =
        WebResourceResponse(type, "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), stream)

    private fun missing() = WebResourceResponse(
        "text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0))
    )

    private fun sendStates() {
        val view = web ?: return
        if (!ready) return
        val list = JSONArray()
        for (id in ids) {
            val entity = app.entities[id] ?: continue
            list.put(
                JSONObject().put("entity_id", id).put("state", entity.state)
                    .put("attributes", if (id in screens) withPicture(entity) else entity.attributes)
            )
        }
        val text = list.toString()
        if (text == sent) return
        sent = text
        view.evaluateJavascript("MdPlan.states($text)", null)
    }

    /** Skrypt planu nie ma sieci, więc okładkę gry lub logo kanału dostaje jako gotowe dane. */
    private fun withPicture(entity: Entity): JSONObject {
        val path = entity.text("entity_picture_local") ?: entity.text("entity_picture")
        val attributes = JSONObject(entity.attributes.toString())
        attributes.remove("entity_picture_local")
        attributes.remove("entity_picture")
        if (path == null) return attributes
        val known = pictures[path]
        if (known == null) loadPicture(path) else if (known.isNotEmpty()) attributes.put("entity_picture", known)
        return attributes
    }

    private fun loadPicture(path: String) {
        while (pictures.size >= MAX_PICTURES) pictures.remove(pictures.keys.first())
        pictures[path] = ""
        // Wynik przychodzi na wątku sieci
        Cover.load(app, path) { art ->
            val data = art?.let { encode(it.image) } ?: return@load
            main.post {
                if (!pictures.containsKey(path)) return@post
                pictures[path] = data
                render()
            }
        }
    }

    private fun encode(image: Bitmap): String {
        val bytes = ByteArrayOutputStream()
        // PNG zachowuje przezroczyste tło logo kanału
        image.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }

    /** Jedyne funkcje dostępne dla strony planu. Wywoływane z wątku WebView. */
    private inner class Host(private val owner: WebView) {
        private fun onMain(block: () -> Unit) = main.post { if (owner === web) block() }

        @JavascriptInterface
        fun ready() {
            onMain {
                ready = true
                message(null)
                sendStates()
            }
        }

        @JavascriptInterface
        fun failed(reason: String) {
            onMain {
                AppLog.add("Plan: $reason")
                message(Lang.tr("Nie można pokazać planu: %s", reason))
            }
        }

        @JavascriptInterface
        fun call(domain: String, service: String, data: String) {
            onMain {
                val command = try {
                    Plan.command(domain, service, JSONObject(data), lights)
                } catch (error: JSONException) {
                    null
                }
                if (command == null) {
                    AppLog.add("Plan: odrzucone polecenie $domain.$service")
                } else {
                    for (id in command.ids) {
                        app.entities.service(command.domain, command.service, id, command.data)
                    }
                }
            }
        }
    }

    companion object {
        // Domena .invalid nigdy nie istnieje w sieci; pliki podaje aplikacja
        private const val ORIGIN = "https://plan.invalid/"
        private const val MAX_PICTURES = 6
        private const val IDLE_MS = 5 * 60_000L
        private const val BACKGROUND = 0xFF10161E.toInt()
    }
}
