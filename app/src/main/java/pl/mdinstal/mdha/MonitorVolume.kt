package pl.mdinstal.mdha

import io.music_assistant.sendspin.api.VolumeControl
import io.music_assistant.sendspin.api.VolumeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Głośność monitora widziana przez Music Assistant: suwak 0–100 ustawia głośność multimediów
 * Androida. Wyciszenie nie rusza tej głośności, bo tym samym strumieniem gra dzwonek.
 * Działa na wątku głównym.
 */
class MonitorVolume(private val stream: Stream) : VolumeControl {
    /** Głośność multimediów: stopnie od 0 do [max]. */
    interface Stream {
        val max: Int
        var index: Int
    }

    private val state = MutableStateFlow(VolumeLevel(percent(stream.index), muted = false))
    override val level: StateFlow<VolumeLevel> = state
    private var waiting = false

    /** W czasie dzwonka i rozmowy głośność należy do domofonu. */
    var held = false
        set(value) {
            field = value
            if (value) return
            if (waiting) {
                waiting = false
                stream.index = index(state.value.volume)
            }
            refresh()
        }

    override fun setVolume(volume: Int) {
        val wanted = volume.coerceIn(0, 100)
        if (held) waiting = true else stream.index = index(wanted)
        state.value = state.value.copy(volume = wanted)
    }

    override fun setMuted(muted: Boolean) {
        state.value = state.value.copy(muted = muted)
    }

    /** Odczytuje zmiany zrobione na monitorze. */
    fun refresh() {
        if (held) return
        val current = stream.index
        // Monitor ma mało stopni, więc dokładny procent z serwera zostaje, póki pasuje do stopnia.
        // Dzięki temu małe kroki suwaka się sumują i nie odskakują.
        if (current != index(state.value.volume)) state.value = state.value.copy(volume = percent(current))
    }

    // Wartość powyżej zera nie może dać ciszy
    private fun index(percent: Int): Int =
        if (percent <= 0) 0 else (percent * stream.max / 100.0).roundToInt().coerceAtLeast(1)

    private fun percent(index: Int): Int = (index * 100.0 / stream.max.coerceAtLeast(1)).roundToInt()
}
