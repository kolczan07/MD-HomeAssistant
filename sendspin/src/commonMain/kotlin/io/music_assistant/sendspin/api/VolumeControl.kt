package io.music_assistant.sendspin.api

import kotlinx.coroutines.flow.StateFlow

/**
 * The app's output volume. With it the player offers the `volume` and `mute` commands to the
 * server and reports every change of [level]; the app applies both to its own audio output.
 */
public interface VolumeControl {
    public val level: StateFlow<VolumeLevel>

    /** [volume] is 0 to 100. Must not block. */
    public fun setVolume(volume: Int)

    /** Must not block. */
    public fun setMuted(muted: Boolean)
}

public data class VolumeLevel(
    /** 0 to 100. */
    val volume: Int,
    val muted: Boolean,
)
