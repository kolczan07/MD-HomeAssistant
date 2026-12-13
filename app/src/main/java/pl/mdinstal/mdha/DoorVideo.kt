package pl.mdinstal.mdha

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Obraz na ekranie domofonu. Wejście: RTSP prosto ze stacji (LibVLC), a gdy nie jest ustawiony
 * albo nie działa, odświeżane zdjęcia przez Home Assistant. Inne kamery: zdjęcia przez HA.
 */
class DoorVideo(
    private val app: App,
    private val videoLayout: VLCVideoLayout,
    private val snapshotView: ImageView,
    private val onMessage: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
    private var vlc: LibVLC? = null
    private var player: MediaPlayer? = null
    private var session = 0
    private var active = false

    /** Encja kamery wybrana zamiast wejścia; null to kamera stacji [door]. */
    var camera: String? = null
        private set

    /** Wejście, którego obraz pokazujemy, gdy nie wybrano innej kamery. */
    var door = 0
        private set

    fun start() {
        if (active) return
        active = true
        session++
        if (camera != null || app.prefs.door(door).host.isEmpty()) {
            startSnapshots(session)
        } else {
            startStream(session)
        }
    }

    fun stop() {
        active = false
        session++
        http.dispatcher.cancelAll()
        releasePlayer()
        app.memory.video = ""
    }

    /** Zmienia tylko obraz; rozmowa i dźwięk idą niezależnie. */
    fun show(entity: String?, entrance: Int) {
        // Przy wybranej kamerze zmiana wejścia nie przerywa obrazu
        if (entity == camera && (entity != null || entrance == door)) {
            door = entrance
            return
        }
        val running = active
        if (running) stop()
        camera = entity
        door = entrance
        if (running) start()
    }

    private fun startStream(mine: Int) {
        val prefs = app.prefs
        val station = prefs.door(door)
        try {
            videoLayout.visibility = View.VISIBLE
            snapshotView.visibility = View.GONE
            onMessage(Lang.tr("Łączenie z kamerą…"))
            val library = LibVLC(app, arrayListOf("--rtsp-tcp", "--no-audio"))
            vlc = library
            val mediaPlayer = MediaPlayer(library)
            player = mediaPlayer
            mediaPlayer.attachViews(videoLayout, null, false, false)
            val channel = if (prefs.subStream) 102 else 101
            val media = Media(
                library, Uri.parse("rtsp://${station.host}:554/Streaming/Channels/$channel")
            )
            // Hasło jako opcja, więc znaki typu „@” nie psują adresu
            media.addOption(":rtsp-user=${station.user}")
            media.addOption(":rtsp-pwd=${station.password}")
            media.addOption(":network-caching=300")
            media.addOption(":no-audio")
            media.setHWDecoderEnabled(true, false)
            mediaPlayer.media = media
            media.release()
            var pictureSeen = false
            // Zły adres potrafi nie zgłosić błędu, więc po 12 s przełączamy się sami
            main.postDelayed({
                if (mine == session && player === mediaPlayer && !pictureSeen) fallBack(mine)
            }, 12_000)
            mediaPlayer.setEventListener(MediaPlayer.EventListener { event ->
                main.post {
                    if (mine != session) return@post
                    when (event.type) {
                        MediaPlayer.Event.Vout -> if (event.voutCount > 0) {
                            pictureSeen = true
                            onMessage("")
                        }
                        MediaPlayer.Event.EncounteredError, MediaPlayer.Event.EndReached ->
                            if (player === mediaPlayer) fallBack(mine)
                    }
                }
            })
            mediaPlayer.play()
            app.memory.video = "obraz RTSP"
            AppLog.add("Kamera: RTSP, kanał $channel")
        } catch (error: Throwable) {
            // Throwable: także brak biblioteki natywnej dla procesora monitora
            AppLog.add("Kamera: ${error.message}")
            releasePlayer()
            startSnapshots(mine)
        }
    }

    private fun fallBack(mine: Int) {
        AppLog.add("Kamera: strumień RTSP nie działa, przełączam na zdjęcia")
        releasePlayer()
        startSnapshots(mine)
    }

    private fun releasePlayer() {
        player?.let {
            it.setEventListener(null as MediaPlayer.EventListener?)
            it.stop()
            it.detachViews()
            it.release()
        }
        player = null
        vlc?.release()
        vlc = null
    }

    private fun startSnapshots(mine: Int) {
        app.memory.video = "obraz ze zdjęć"
        videoLayout.visibility = View.GONE
        snapshotView.visibility = View.VISIBLE
        snapshotView.setImageDrawable(null)
        onMessage("Pobieram obraz z HA…")
        nextSnapshot(mine)
    }

    private fun nextSnapshot(mine: Int) {
        if (mine != session) return
        val entity = camera ?: app.intercom.camera(door)
        if (entity == null || !app.prefs.configured) {
            onMessage("Brak kamery")
            main.postDelayed({ nextSnapshot(mine) }, 2000)
            return
        }
        val request = try {
            Request.Builder()
                // HA, jeśli potrafi, zmniejsza zdjęcie przed wysłaniem
                .url("${app.prefs.haUrl}/api/camera_proxy/$entity?width=$WIDTH&height=$HEIGHT")
                .header("Authorization", "Bearer ${app.prefs.token}")
                .build()
        } catch (error: IllegalArgumentException) {
            onMessage(Lang.tr("Błędny adres HA"))
            return
        }
        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = later("Brak obrazu", 2000)

            override fun onResponse(call: Call, response: Response) {
                val bitmap = try {
                    response.use {
                        if (!it.isSuccessful) null
                        else it.body?.bytes()?.let { bytes -> decode(bytes) }
                    }
                } catch (error: IOException) {
                    null
                }
                if (bitmap == null) {
                    later("Brak obrazu (${response.code})", 2000)
                } else {
                    main.post {
                        if (mine != session) return@post
                        snapshotView.setImageBitmap(bitmap)
                        onMessage("")
                        // Wybrana kamera: następne zdjęcie prawie od razu, żeby obraz był płynniejszy
                        main.postDelayed({ nextSnapshot(mine) }, if (camera == null) 500L else 100L)
                    }
                }
            }

            private fun later(text: String, delay: Long) {
                main.post {
                    if (mine != session) return@post
                    onMessage(text)
                    main.postDelayed({ nextSnapshot(mine) }, delay)
                }
            }
        })
    }

    // Zdjęcia z kamer bywają wielomegapikselowe, a monitor ma mało pamięci
    private fun decode(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (options.outWidth / (sample * 2) >= WIDTH) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                // Połowa pamięci na piksel, a na zdjęciu z kamery różnicy prawie nie widać
                inPreferredConfig = Bitmap.Config.RGB_565
            },
        )
    }

    private companion object {
        const val WIDTH = 800
        const val HEIGHT = 450
    }
}
