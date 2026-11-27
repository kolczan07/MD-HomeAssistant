package pl.mdinstal.mdha

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Sterowanie odtwarzaczami Music Assistant przez Home Assistanta. */
class MusicActivity : EntityScreen() {
    private data class LibraryItem(val name: String, val uri: String, val type: String) {
        override fun toString() = name
    }

    private val http = OkHttpClient()
    private val players = LinkedHashMap<String, Button>()
    private var library: String? = null
    private var artwork = ""
    private var tracking = false
    private var request = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_music)
        setUpHeader("Muzyka", Group.MUSIC)
        click(R.id.button_previous) { send("media_previous_track") }
        click(R.id.button_play) { send("media_play_pause") }
        click(R.id.button_next) { send("media_next_track") }
        click(R.id.button_quieter) { changeVolume(-5) }
        click(R.id.button_louder) { changeVolume(5) }
        click(R.id.button_playlists) { toggleLibrary("playlist") }
        click(R.id.button_radio) { toggleLibrary("radio") }
        findViewById<SeekBar>(R.id.seek_music).setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) text(R.id.text_volume, "$progress%")
                }

                override fun onStartTrackingTouch(bar: SeekBar) {
                    tracking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    tracking = false
                    setVolume(bar.progress)
                }
            }
        )
        findViewById<ListView>(R.id.list_library).apply {
            emptyView = null
            setOnItemClickListener { parent, _, position, _ ->
                play(parent.getItemAtPosition(position) as LibraryItem)
            }
        }
    }

    private fun current(): String? {
        val ids = app.prefs.selection(Group.MUSIC)
        return app.prefs.currentPlayer.takeIf { it in ids } ?: ids.firstOrNull()
    }

    override fun render() {
        renderConnection()
        renderPlayers()
        val library = this.library
        show(R.id.panel_library, library != null)
        show(R.id.panel_playing, library == null)
        highlight(R.id.button_playlists, library == "playlist")
        highlight(R.id.button_radio, library == "radio")
        renderPlaying()
    }

    private fun renderPlayers() {
        val ids = app.prefs.selection(Group.MUSIC)
        val column = findViewById<LinearLayout>(R.id.players)
        // Przyciski tworzymy tylko po zmianie listy, żeby dotknięcie nie ginęło
        if (players.keys.toList() != ids) {
            column.removeAllViews()
            players.clear()
            for (id in ids) {
                val button = layoutInflater.inflate(R.layout.item_tab, column, false) as Button
                button.setOnClickListener {
                    app.prefs.currentPlayer = id
                    render()
                }
                column.addView(button)
                players[id] = button
            }
        }
        val active = current()
        for ((id, button) in players) {
            button.text = app.entities[id]?.name ?: id
            val selected = id == active
            button.setBackgroundResource(if (selected) R.drawable.bg_blue else R.drawable.bg_card)
            button.setTextColor(getColor(if (selected) R.color.on_blue else R.color.text))
        }
    }

    private fun renderPlaying() {
        val id = current()
        val entity = id?.let { app.entities[it] }
        val usable = entity != null && entity.available
        val playing = entity?.state == "playing"
        val title = entity?.text("media_title")
        text(
            R.id.text_track,
            when {
                id == null -> "Dotknij „Wybierz” i zaznacz odtwarzacz"
                !usable -> "Odtwarzacz niedostępny"
                title != null -> title
                else -> "Nic nie gra"
            },
        )
        text(R.id.text_artist, if (usable) entity?.text("media_artist") ?: "" else "")
        text(R.id.button_play, if (playing) "Pauza" else "Graj")
        val features = entity?.number("supported_features")?.toInt() ?: 0
        enable(R.id.button_previous, usable && features and 16 != 0)
        enable(R.id.button_next, usable && features and 32 != 0)
        enable(R.id.button_play, usable)
        val volume = if (entity != null && isThisMonitor(entity)) {
            systemVolume()
        } else {
            entity?.number("volume_level")?.let { (it * 100).roundToInt() }
        }
        for (view in intArrayOf(R.id.button_quieter, R.id.button_louder, R.id.seek_music)) {
            enable(view, usable && volume != null)
        }
        if (!tracking) {
            findViewById<SeekBar>(R.id.seek_music).progress = volume ?: 0
            text(R.id.text_volume, volume?.let { "$it%" } ?: "—")
        }
        loadArtwork(if (usable) entity?.text("entity_picture") ?: "" else "")
    }

    private fun send(service: String, data: JSONObject = JSONObject()) {
        val id = current() ?: return
        app.entities.service("media_player", service, id, data)
    }

    // Własny głośnik nie ma głośności w Music Assistant, reguluje się ją na monitorze
    private fun isThisMonitor(entity: Entity): Boolean =
        app.prefs.playerEnabled && entity.name.equals(app.prefs.playerName, ignoreCase = true)

    private fun audio() = getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun systemVolume(): Int {
        val max = audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return (audio().getStreamVolume(AudioManager.STREAM_MUSIC) * 100.0 / max).roundToInt()
    }

    private fun setVolume(percent: Int) {
        val entity = current()?.let { app.entities[it] }
        if (entity != null && isThisMonitor(entity)) {
            val max = audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val level = (percent.coerceIn(0, 100) * max / 100.0).roundToInt()
            audio().setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
            renderPlaying()
            return
        }
        send("volume_set", JSONObject().put("volume_level", percent.coerceIn(0, 100) / 100.0))
    }

    private fun changeVolume(step: Int) {
        val bar = findViewById<SeekBar>(R.id.seek_music)
        val entity = current()?.let { app.entities[it] }
        // Głośność monitora ma niewiele stopni, więc przesuwamy o cały stopień
        val size = if (entity != null && isThisMonitor(entity)) {
            val max = audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (step > 0) ceil(100.0 / max).toInt() else -ceil(100.0 / max).toInt()
        } else {
            step
        }
        val next = (bar.progress + size).coerceIn(0, 100)
        // Od razu przesuwamy suwak, żeby kolejne dotknięcie liczyło od nowej wartości
        bar.progress = next
        text(R.id.text_volume, "$next%")
        setVolume(next)
    }

    private fun toggleLibrary(type: String) {
        library = if (library == type) null else type
        render()
        library?.let { loadLibrary(it) }
    }

    private fun loadLibrary(type: String) {
        val mine = ++request
        val list = findViewById<ListView>(R.id.list_library)
        list.adapter = null
        message("Pobieram listę…")
        app.ha.command(JSONObject().put("type", "config/entity_registry/list")) { registry ->
            if (mine != request) return@command
            val entities = registry.result as? JSONArray
            val entry = entities?.let { all ->
                (0 until all.length()).map { all.getJSONObject(it) }
                    .firstOrNull { it.optString("platform") == "music_assistant" }
                    ?.optString("config_entry_id")
            }
            if (entry == null) {
                message(
                    if (registry.ok) "W HA nie ma integracji Music Assistant"
                    else registry.error
                )
                return@command
            }
            val call = JSONObject()
                .put("type", "call_service")
                .put("domain", "music_assistant")
                .put("service", "get_library")
                .put("return_response", true)
                .put(
                    "service_data",
                    JSONObject().put("config_entry_id", entry).put("media_type", type)
                        .put("limit", 500),
                )
            app.ha.command(call) { reply ->
                if (mine != request) return@command
                val items = (reply.result as? JSONObject)
                    ?.optJSONObject("response")?.optJSONArray("items")
                if (!reply.ok || items == null) {
                    message("Nie można pobrać listy: ${reply.error}")
                    return@command
                }
                val rows = (0 until items.length()).map {
                    val item = items.getJSONObject(it)
                    LibraryItem(item.optString("name"), item.optString("uri"), type)
                }
                list.adapter = ArrayAdapter(this, R.layout.item_library, rows)
                message(if (rows.isEmpty()) "Biblioteka jest pusta" else "")
            }
        }
    }

    private fun play(item: LibraryItem) {
        val id = current()
        if (id == null) {
            Toast.makeText(this, "Najpierw wybierz odtwarzacz", Toast.LENGTH_LONG).show()
            return
        }
        app.entities.service(
            "music_assistant", "play_media", id,
            JSONObject().put("media_id", item.uri).put("media_type", item.type)
                .put("enqueue", "replace"),
        )
        library = null
        render()
    }

    private fun loadArtwork(path: String) {
        if (path == artwork) return
        artwork = path
        val image = findViewById<ImageView>(R.id.image_cover)
        image.setImageResource(R.drawable.ic_music)
        if (path.isEmpty()) return
        // Okładka bywa adresem względnym (przez HA) albo pełnym (z serwera Music Assistant)
        val url = if (path.startsWith("/")) app.prefs.haUrl + path else path
        val call = try {
            http.newCall(Request.Builder().url(url).build())
        } catch (error: IllegalArgumentException) {
            return
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit

            override fun onResponse(call: Call, response: Response) {
                val bitmap = try {
                    response.use { if (it.isSuccessful) it.body?.bytes() else null }?.let { bytes ->
                        // Duże okładki zmniejszamy, monitor ma mało pamięci
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        var sample = 1
                        while (options.outWidth / (sample * 2) >= 360) sample *= 2
                        BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.size,
                            BitmapFactory.Options().apply { inSampleSize = sample },
                        )
                    }
                } catch (error: IOException) {
                    null
                } ?: return
                runOnUiThread { if (path == artwork) image.setImageBitmap(bitmap) }
            }
        })
    }

    private fun message(value: String) {
        text(R.id.text_library, value)
        show(R.id.text_library, value.isNotEmpty())
    }

    private fun click(id: Int, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener { action() }
    }

    private fun text(id: Int, value: String) {
        findViewById<TextView>(id).text = value
    }

    private fun show(id: Int, visible: Boolean) {
        findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun enable(id: Int, enabled: Boolean) {
        findViewById<View>(id).apply {
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.4f
        }
    }

    private fun highlight(id: Int, active: Boolean) {
        findViewById<Button>(id).apply {
            setBackgroundResource(if (active) R.drawable.bg_secondary else R.drawable.bg_card)
        }
    }
}
