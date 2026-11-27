package io.music_assistant.sendspin.fakes

import io.music_assistant.sendspin.api.VolumeControl
import io.music_assistant.sendspin.api.VolumeLevel
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeVolumeControl(volume: Int = 40) : VolumeControl {
    override val level = MutableStateFlow(VolumeLevel(volume, muted = false))

    override fun setVolume(volume: Int) {
        level.value = level.value.copy(volume = volume)
    }

    override fun setMuted(muted: Boolean) {
        level.value = level.value.copy(muted = muted)
    }
}
