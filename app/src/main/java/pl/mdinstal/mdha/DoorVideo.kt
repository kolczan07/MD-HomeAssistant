package pl.mdinstal.mdha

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
 * Obraz z furtki: RTSP prosto ze stacji (LibVLC), a gdy nie jest ustawiony albo nie działa,
 * odświeżane zdjęcia z kamery przez Home Assistant.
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

    fun start() {
        if (active) return
        active = true
        session++
        if (app.prefs.doorHost.isEmpty()) startSnapshots(session) else startStream(session)
    }

    fun stop() {
        active = false
        session++
        releasePlayer()
    }

    private fun startStream(mine: Int) {
        val prefs = app.prefs
        try {
            videoLayout.visibility = View.VISIBLE
            snapshotView.visibility = View.GONE
            onMessage("Łączenie z kamerą…")
            val library = LibVLC(app, arrayListOf("--rtsp-tcp", "--no-audio"))
            vlc = library
            val mediaPlayer = MediaPlayer(library)
            player = mediaPlayer
            mediaPlayer.attachViews(videoLayout, null, false, false)
            val channel = if (prefs.subStream) 102 else 101
            val media = Media(
                library, Uri.parse("rtsp://${prefs.doorHost}:554/Streaming/Channels/$channel")
            )
            // Hasło jako opcja, więc znaki typu „@” nie psują adresu
            media.addOption(":rtsp-user=${prefs.doorUser}")
            media.addOption(":rtsp-pwd=${prefs.doorPassword}")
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
        videoLayout.visibility = View.GONE
        snapshotView.visibility = View.VISIBLE
        snapshotView.setImageDrawable(null)
        onMessage("Pobieram obraz z HA…")
        nextSnapshot(mine)
    }

    private fun nextSnapshot(mine: Int) {
        if (mine != session) return
        val camera = app.intercom.cameraEntity
        if (camera == null || !app.prefs.configured) {
            onMessage("Brak kamery")
            main.postDelayed({ nextSnapshot(mine) }, 2000)
            return
        }
        val request = try {
            Request.Builder()
                .url("${app.prefs.haUrl}/api/camera_proxy/$camera")
                .header("Authorization", "Bearer ${app.prefs.token}")
                .build()
        } catch (error: IllegalArgumentException) {
            onMessage("Błędny adres HA")
            return
        }
        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = later("Brak obrazu", 2000)

            override fun onResponse(call: Call, response: Response) {
                val bitmap = try {
                    response.use {
                        if (!it.isSuccessful) null
                        else it.body?.bytes()?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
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
                        main.postDelayed({ nextSnapshot(mine) }, 500)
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
}
