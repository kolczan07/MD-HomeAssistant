package pl.mdinstal.mdha

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val RATE = 8000
private const val FRAME = 160 // 20 ms

private fun outputTrack(rate: Int, minBytes: Int): AudioTrack {
    val min = AudioTrack.getMinBufferSize(
        rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
    )
    return AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
        )
        .setBufferSizeInBytes(maxOf(min, minBytes))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
}

/** Odtwarza dźwięk z furtki (8 kHz). Przy zaległościach gubi najstarsze porcje. */
class VoicePlayer {
    @Volatile
    var muted = false

    @Volatile
    private var running = false

    /** Poziom właśnie granej porcji, dla przełączania rozmowy głosem. */
    @Volatile
    var level = 0
        private set

    /** Przyciszenie, gdy po tej stronie ktoś mówi. */
    @Volatile
    var gain = 1f

    @Volatile
    private var generation = 0
    private val queue = LinkedBlockingDeque<ShortArray>()

    fun start() {
        if (running) return
        running = true
        val mine = ++generation
        queue.clear()
        Thread({
            var track: AudioTrack? = null
            try {
                track = outputTrack(RATE, RATE / 5 * 2)
                track.play()
                var applied = 1f
                while (generation == mine) {
                    val chunk = queue.poll(100, TimeUnit.MILLISECONDS)
                    if (chunk == null) {
                        level = 0
                        continue
                    }
                    if (muted) continue
                    if (applied != gain) {
                        applied = gain
                        track.setVolume(applied)
                    }
                    level = VoiceGate.level(chunk)
                    track.write(chunk, 0, chunk.size)
                }
            } catch (error: Exception) {
                AppLog.add("Głośnik: ${error.message}")
            } finally {
                track?.release()
            }
        }, "voice-player").start()
    }

    fun write(samples: ShortArray) {
        if (!running || muted) return
        queue.offer(samples)
        while (queue.size > 8) queue.poll()
    }

    fun stop() {
        running = false
        generation++
        queue.clear()
        level = 0
        gain = 1f
    }
}

/** Mikrofon: porcje po 20 ms w G.711. */
class Microphone {
    @Volatile
    private var running = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(
        aLaw: Boolean,
        voice: Boolean,
        gate: ((ShortArray) -> ShortArray)?,
        onFrame: (ByteArray) -> Unit,
        onError: () -> Unit,
    ) {
        stop()
        running = true
        thread = Thread({
            var record: AudioRecord? = null
            val effects = ArrayList<android.media.audiofx.AudioEffect>()
            try {
                record = open(voice) ?: open(!voice) ?: throw IllegalStateException("brak mikrofonu")
                val session = record.audioSessionId
                if (AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler.create(session)?.also { it.setEnabled(true); effects.add(it) }
                }
                if (NoiseSuppressor.isAvailable()) {
                    NoiseSuppressor.create(session)?.also { it.setEnabled(true); effects.add(it) }
                }
                // Samoczynne wzmocnienie podbijałoby ciszę i myliło przełączanie głosem
                if (gate == null && AutomaticGainControl.isAvailable()) {
                    AutomaticGainControl.create(session)?.also { it.setEnabled(true); effects.add(it) }
                }
                AppLog.add(
                    "Mikrofon: usuwanie echa w systemie: " +
                        if (AcousticEchoCanceler.isAvailable()) "jest" else "brak"
                )
                record.startRecording()
                val buffer = ShortArray(FRAME)
                var filled = 0
                var peak = 0
                while (running) {
                    val read = record.read(buffer, filled, FRAME - filled)
                    if (read < 0) throw IllegalStateException("błąd odczytu $read")
                    filled += read
                    if (filled == FRAME) {
                        for (sample in buffer) peak = maxOf(peak, abs(sample.toInt()))
                        val samples = gate?.invoke(buffer) ?: buffer
                        if (running) onFrame(G711.encode(samples, FRAME, aLaw))
                        filled = 0
                    }
                }
                AppLog.add("Mikrofon: najwyższy poziom ${peak * 100 / 32768}%")
            } catch (error: Exception) {
                AppLog.add("Mikrofon: ${error.message}")
                if (running) onError()
            } finally {
                effects.forEach { it.release() }
                record?.release()
            }
        }, "microphone").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }

    @SuppressLint("MissingPermission")
    private fun open(voice: Boolean): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (min <= 0) return null
        val source = if (voice) MediaRecorder.AudioSource.VOICE_COMMUNICATION
        else MediaRecorder.AudioSource.MIC
        val record = AudioRecord(
            source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(min, FRAME * 2 * 8),
        )
        if (record.state == AudioRecord.STATE_INITIALIZED) return record
        record.release()
        return null
    }
}

/** Odtwarza wybrany dzwonek: w pętli przy dzwonieniu albo raz do odsłuchu. */
class Ringer(private val context: Context) {
    @Volatile
    private var previousVolume: Int? = null
    @Volatile
    private var generation = 0
    @Volatile
    private var previewing = false

    fun start(volume: Int, chime: Chime) = play(volume, chime, loop = true, restore = true)

    /** Jeden przebieg w ustawieniach; prawdziwy dzwonek od razu go przerywa. */
    fun preview(volume: Int, chime: Chime) = play(volume, chime, loop = false, restore = true)

    /** Jeden przebieg w trakcie rozmowy: głośność zostaje do jej końca. */
    fun once(volume: Int, chime: Chime) = play(volume, chime, loop = false, restore = false)

    private fun play(volume: Int, chime: Chime, loop: Boolean, restore: Boolean) {
        val mine = ++generation
        previewing = false
        if (volume <= 0) return
        raiseSystemVolume()
        // Chroni tylko odsłuch; po rozmowie głośność wraca nawet w trakcie sygnału
        previewing = !loop && restore
        Thread({
            var track: AudioTrack? = null
            try {
                val rate = 16000
                val sound = chime.samples(rate)
                track = outputTrack(rate, rate / 5 * 2)
                track.setVolume(volume / 100f)
                track.play()
                // Małe porcje, żeby dzwonek milkł od razu po odebraniu
                var position = 0
                val started = System.currentTimeMillis()
                while (generation == mine && System.currentTimeMillis() - started < 90_000) {
                    val count = minOf(800, sound.size - position)
                    track.write(sound, position, count)
                    position = (position + count) % sound.size
                    if (!loop && position == 0) break
                }
                if (!loop && generation == mine) {
                    track.stop()
                    Thread.sleep(300)
                } else {
                    track.pause()
                    track.flush()
                }
            } catch (error: Exception) {
                AppLog.add("Dzwonek: ${error.message}")
            } finally {
                track?.release()
                if (!loop && generation == mine) {
                    previewing = false
                    if (restore) restoreVolume()
                }
            }
        }, "ringer").start()
    }

    fun stop() {
        previewing = false
        generation++
    }

    /** Po zakończonym dzwonku lub rozmowie wraca głośność sprzed dzwonka. */
    fun restoreVolume() {
        // Odsłuch sam przywróci głośność, gdy skończy grać
        if (previewing) return
        val volume = previousVolume ?: return
        previousVolume = null
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
        } catch (error: Exception) {
            AppLog.add("Głośność: ${error.message}")
        }
    }

    private fun raiseSystemVolume() {
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (current < max / 2) {
                previousVolume = current
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, max * 4 / 5, 0)
            }
        } catch (error: Exception) {
            AppLog.add("Głośność: ${error.message}")
        }
    }
}
