package pl.mdinstal.mdha

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class IntercomActivity : BaseActivity() {
    override val darkOnly get() = true
    override val usesWallpaper get() = false

    private lateinit var video: DoorVideo
    private val main = Handler(Looper.getMainLooper())
    private val intercomListener = Intercom.Listener { render() }
    private var popup = false
    private var hadCall = false
    private var closing = false
    private var answeredSince = 0L
    private var shownSince = 0L
    private var ringing: Int? = null
    private var focused = -1
    private val cameraListener = Entities.Listener { renderCameras() }
    private val cameraButtons = LinkedHashMap<Source, Button>()

    /** Przycisk na obrazie: wejście albo dodatkowa kamera. */
    private data class Source(val door: Int?, val camera: String?)

    // Wybór tylko obrazu: inna kamera albo drugie wejście oglądane w trakcie rozmowy
    private var viewCamera: String? = null
    private var viewDoor: Int? = null

    private val close = Runnable { finish() }
    private var idleWaiting = false

    // Zapomniany podgląd grałby bez końca i zużywał pamięć oraz procesor monitora
    private val idle = Runnable {
        idleWaiting = false
        if (!busy()) {
            AppLog.add("Podgląd zamknięty po bezczynności")
            finish()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            renderTimer()
            main.postDelayed(this, 1000)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        setContentView(R.layout.activity_intercom)
        video = DoorVideo(
            app,
            findViewById(R.id.video),
            findViewById(R.id.snapshot),
        ) { findViewById<TextView>(R.id.text_video).text = it }
        popup = intent.getBooleanExtra(EXTRA_POPUP, false)

        val intercom = app.intercom
        findViewById<View>(R.id.button_answer).setOnClickListener {
            intercom.answer()
            // Bez zgody na mikrofon rozmowa byłaby jednostronna
            if (!hasMicrophone()) askMicrophone()
        }
        findViewById<View>(R.id.button_open).setOnClickListener { intercom.openDoor() }
        findViewById<View>(R.id.button_end).setOnClickListener {
            when (intercom.phase) {
                Intercom.Phase.RINGING -> intercom.reject()
                Intercom.Phase.MINE -> intercom.hangUp()
                else -> finish()
            }
        }
        findViewById<View>(R.id.button_talk).setOnTouchListener { view, event ->
            // W rozmowie bez przycisku dotknięcie tylko wycisza i włącza mikrofon
            val toggle = app.prefs.autoTalk && intercom.phase == Intercom.Phase.MINE
            if (toggle) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> view.isPressed = true
                    MotionEvent.ACTION_CANCEL -> view.isPressed = false
                    MotionEvent.ACTION_UP -> {
                        view.isPressed = false
                        popup = false
                        main.removeCallbacks(close)
                        when {
                            intercom.talking -> intercom.stopTalk()
                            hasMicrophone() -> intercom.startTalk()
                            else -> askMicrophone()
                        }
                    }
                }
            } else when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    // Kto zaczął mówić, ten korzysta z ekranu: nie zamykamy go sami
                    popup = false
                    main.removeCallbacks(close)
                    if (hasMicrophone()) intercom.startTalk() else askMicrophone()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    intercom.stopTalk()
                }
            }
            true
        }
        HaService.start(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_POPUP, false)) {
            popup = true
            hadCall = false
            closing = false
            main.removeCallbacks(close)
        }
    }

    override fun onStart() {
        super.onStart()
        shownSince = SystemClock.elapsedRealtime()
        app.intercom.addListener(intercomListener)
        app.entities.addListener(cameraListener)
        // Od razu właściwa stacja, bez uruchamiania obrazu dwa razy
        video.show(viewCamera, viewDoor ?: app.intercom.focus)
        video.start()
        main.post(tick)
        // Po powrocie na ekran rozmowa bez przycisku znów włącza mikrofon
        app.intercom.startHandsFree()
        render()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        app.intercom.startHandsFree()
    }

    override fun onStop() {
        app.intercom.removeListener(intercomListener)
        app.entities.removeListener(cameraListener)
        app.intercom.stopTalk()
        video.stop()
        main.removeCallbacks(tick)
        main.removeCallbacks(close)
        stopIdle()
        closing = false
        ringing = null
        // Następne otwarcie z ekranu głównego zaczyna od pierwszego wejścia
        if (!busy()) {
            viewCamera = null
            viewDoor = null
            app.intercom.select(app.intercom.present.first())
        }
        super.onStop()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        // Dotknięcie liczy czas bezczynności od nowa
        stopIdle()
        watchIdle()
    }

    private fun busy(): Boolean {
        val phase = app.intercom.phase
        return phase == Intercom.Phase.RINGING || phase == Intercom.Phase.MINE ||
            app.intercom.talking
    }

    private fun watchIdle() {
        if (busy()) {
            stopIdle()
        } else if (!idleWaiting) {
            idleWaiting = true
            main.postDelayed(idle, IDLE_CLOSE_MS)
        }
    }

    private fun stopIdle() {
        main.removeCallbacks(idle)
        idleWaiting = false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Wyjście przyciskiem Wstecz kończy własną rozmowę
        if (app.intercom.phase == Intercom.Phase.MINE) app.intercom.hangUp()
        finish()
    }

    private fun render() {
        val intercom = app.intercom
        val phase = intercom.phase
        val title = findViewById<TextView>(R.id.text_title)
        val answer = findViewById<View>(R.id.button_answer)
        val talk = findViewById<View>(R.id.button_talk)
        val end = findViewById<View>(R.id.button_end)
        val notice = findViewById<TextView>(R.id.text_notice)

        // Nowy dzwonek i zmiana wejścia zawsze pokazują obraz właściwej stacji
        val door = intercom.focus
        val nowRinging = if (phase == Intercom.Phase.RINGING) door else null
        if (door != focused || (nowRinging != null && nowRinging != ringing)) {
            viewCamera = null
            viewDoor = null
        }
        focused = door
        ringing = nowRinging
        renderCameras()
        val name = intercom.name(door)
        findViewById<TextView>(R.id.text_open).text = openLabel(name)

        title.text = when {
            phase == Intercom.Phase.RINGING -> "Dzwoni: $name"
            phase == Intercom.Phase.MINE -> "Rozmowa: $name"
            phase == Intercom.Phase.ELSEWHERE -> Lang.tr("%s: odebrane na innym urządzeniu", name)
            intercom.problem.isNotEmpty() -> intercom.problem
            !intercom.ready -> Lang.tr("Brak połączenia z HA")
            video.camera != null -> Lang.tr("Podgląd kamery")
            video.door != door -> Lang.tr("Podgląd: %s", intercom.name(video.door))
            hadCall -> Lang.tr("Połączenie zakończone: %s", name)
            else -> Lang.tr("Podgląd: %s", name)
        }
        show(answer, phase == Intercom.Phase.RINGING)
        val canTalk = intercom.ready && (phase == Intercom.Phase.MINE ||
            (phase == Intercom.Phase.IDLE && intercom.hasSpeaker))
        // Nie wyłączamy przycisku w trakcie mówienia, bo zgubiłby puszczenie palca
        enable(talk, canTalk || intercom.talking)
        findViewById<TextView>(R.id.text_talk).text = when {
            app.prefs.autoTalk && phase == Intercom.Phase.MINE -> when {
                !intercom.talking -> Lang.tr("Włącz mikrofon")
                intercom.speaking -> Lang.tr("Mówisz… (wycisz)")
                else -> Lang.tr("Słuchasz (wycisz)")
            }
            intercom.talking -> Lang.tr("Mówisz…")
            else -> Lang.tr("Przytrzymaj i mów")
        }
        enable(findViewById(R.id.button_open), intercom.ready)
        findViewById<TextView>(R.id.text_end).text = when (phase) {
            Intercom.Phase.RINGING -> Lang.tr("Odrzuć")
            Intercom.Phase.MINE -> Lang.tr("Rozłącz")
            else -> "Zamknij"
        }
        // Czerwony tylko wtedy, gdy przycisk kończy połączenie
        val ends = phase == Intercom.Phase.RINGING || phase == Intercom.Phase.MINE
        end.setBackgroundResource(if (ends) R.drawable.bg_red else R.drawable.bg_secondary)
        notice.text = intercom.notice
        show(notice, intercom.notice.isNotEmpty())

        if (phase == Intercom.Phase.MINE) {
            if (answeredSince == 0L) answeredSince = SystemClock.elapsedRealtime()
        } else {
            answeredSince = 0L
        }

        // Ekran, który sam wyskoczył, sam też znika po zakończeniu
        if (phase == Intercom.Phase.RINGING || phase == Intercom.Phase.MINE) {
            hadCall = true
            closing = false
            main.removeCallbacks(close)
        } else if (popup && !closing) {
            closing = true
            main.postDelayed(close, 5000)
        }
        watchIdle()
        renderTimer()
    }

    /** Przyciski na obrazie: drugie wejście i kamery zaznaczone w ustawieniach. */
    private fun renderCameras() {
        val intercom = app.intercom
        val selected = app.prefs.selection(Group.CAMERAS)
        if (viewCamera != null && viewCamera !in selected) viewCamera = null
        val doors = intercom.present
        video.show(viewCamera, viewDoor ?: intercom.focus)
        val sources = if (doors.size < 2 && selected.isEmpty()) {
            emptyList()
        } else {
            doors.map { Source(it, null) } + selected.map { Source(null, it) }
        }
        show(findViewById(R.id.camera_scroll), sources.isNotEmpty())
        val row = findViewById<LinearLayout>(R.id.cameras)
        // Przyciski tworzymy tylko po zmianie listy, żeby dotknięcie nie ginęło
        if (cameraButtons.keys.toList() != sources) {
            row.removeAllViews()
            cameraButtons.clear()
            for (source in sources) {
                val button = layoutInflater.inflate(R.layout.item_camera, row, false) as Button
                button.setOnClickListener { choose(source) }
                row.addView(button)
                cameraButtons[source] = button
            }
        }
        for ((source, button) in cameraButtons) {
            val entrance = source.door
            val active = if (entrance == null) source.camera == video.camera
            else video.camera == null && entrance == video.door
            // Dzwoniące wejście, na które akurat nie patrzymy, ma być widoczne
            val calling = entrance != null && entrance != intercom.focus &&
                intercom.isRinging(entrance)
            button.text = when {
                entrance == null -> app.entities[source.camera!!]?.name ?: source.camera
                calling -> "Dzwoni: ${intercom.name(entrance)}"
                else -> intercom.name(entrance)
            }
            button.setBackgroundResource(
                when {
                    calling -> R.drawable.bg_green
                    active -> R.drawable.bg_orange
                    else -> R.drawable.bg_card
                }
            )
            button.setTextColor(
                when {
                    calling -> getColor(R.color.on_green)
                    active -> themed(R.attr.mdOnAccent)
                    else -> themed(R.attr.mdText)
                }
            )
        }
    }

    private fun choose(source: Source) {
        // Kto przełącza kamery, ten korzysta z ekranu: nie zamykamy go sami
        popup = false
        main.removeCallbacks(close)
        val intercom = app.intercom
        val entrance = source.door
        viewCamera = source.camera
        if (entrance != null) {
            val engaged = intercom.inCall || intercom.phase == Intercom.Phase.RINGING
            if (engaged && entrance != intercom.focus && !intercom.isRinging(entrance)) {
                // W trakcie rozmowy lub dzwonka drugie wejście można tylko podejrzeć
                viewDoor = entrance
            } else {
                viewDoor = null
                focused = entrance
                intercom.select(entrance)
            }
        }
        render()
    }

    private fun renderTimer() {
        val from = if (answeredSince > 0) answeredSince else shownSince
        val seconds = (SystemClock.elapsedRealtime() - from) / 1000
        findViewById<TextView>(R.id.text_timer).text =
            "%02d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun show(view: View, visible: Boolean) {
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun enable(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else 0.4f
    }

    private fun hasMicrophone() =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askMicrophone() {
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    companion object {
        private const val EXTRA_POPUP = "popup"
        private const val IDLE_CLOSE_MS = 2 * 60 * 1000L

        fun intent(context: Context, popup: Boolean): Intent =
            Intent(context, IntercomActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_POPUP, popup)
    }

    /** Podpis przycisku otwierania; angielskie nazwy domyślne też dostają krótką formę. */
    private fun openLabel(name: String): String {
        val key = when (name.trim().lowercase()) {
            "door" -> "drzwi"
            "gate" -> "furtka"
            else -> name
        }
        val label = Doors.openLabel(key)
        return if (label.startsWith("Otwórz: ")) Lang.tr("Otwórz: %s", name.trim()) else Lang.tr(label)
    }
}
