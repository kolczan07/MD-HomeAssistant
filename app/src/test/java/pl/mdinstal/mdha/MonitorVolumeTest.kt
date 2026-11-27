package pl.mdinstal.mdha

import io.music_assistant.sendspin.api.AudioSink
import io.music_assistant.sendspin.api.SinkEvent
import io.music_assistant.sendspin.api.SinkFormat
import io.music_assistant.sendspin.api.SinkHandle
import io.music_assistant.sendspin.api.SinkPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MonitorVolumeTest {
    private class FakeStream(override var index: Int, override val max: Int = 15) : MonitorVolume.Stream

    @Test
    fun serverVolumeSetsTheStreamAndIsReportedExactly() {
        val stream = FakeStream(index = 6)
        val volume = MonitorVolume(stream)
        assertEquals(40, volume.level.value.volume)

        volume.setVolume(50)
        assertEquals(8, stream.index)
        volume.refresh()
        assertEquals(50, volume.level.value.volume)

        volume.setVolume(1)
        assertEquals("powyżej zera ma być słychać", 1, stream.index)
        volume.setVolume(0)
        assertEquals(0, stream.index)
        volume.setVolume(100)
        assertEquals(15, stream.index)
    }

    @Test
    fun changesOnTheMonitorAreReported() {
        val stream = FakeStream(index = 6)
        val volume = MonitorVolume(stream)
        stream.index = 9
        volume.refresh()
        assertEquals(60, volume.level.value.volume)
    }

    @Test
    fun theIntercomKeepsTheVolumeUntilTheCallEnds() {
        val stream = FakeStream(index = 3)
        val volume = MonitorVolume(stream)
        volume.held = true
        stream.index = 12 // dzwonek podgłośnił
        volume.refresh()
        assertEquals(20, volume.level.value.volume)

        volume.setVolume(60)
        assertEquals(12, stream.index)
        assertEquals(60, volume.level.value.volume)

        stream.index = 3 // dzwonek przywrócił głośność
        volume.held = false
        assertEquals(9, stream.index)
        assertEquals(60, volume.level.value.volume)
    }

    @Test
    fun muteLeavesTheStreamVolumeAlone() {
        val stream = FakeStream(index = 6)
        val volume = MonitorVolume(stream)
        volume.setMuted(true)
        assertEquals(true, volume.level.value.muted)
        assertEquals(6, stream.index)
    }

    @Test
    fun aMutedSinkWritesSilence() {
        val written = mutableListOf<ByteArray>()
        val handle = object : SinkHandle {
            override fun write(pcm: ByteArray, offset: Int, length: Int): Int {
                written += pcm.copyOfRange(offset, offset + length)
                return length
            }

            override fun pause() = Unit
            override fun resume() = Unit
            override fun flush() = Unit
            override fun position(): SinkPosition? = null
            override fun underrunCount() = 0
            override val latencyMicros: Long? = null
            override val events: Flow<SinkEvent> = emptyFlow()
            override fun close() = Unit
        }
        var muted = false
        val sink = MutableSink(
            object : AudioSink {
                override fun open(format: SinkFormat): SinkHandle = handle
            },
        ) { muted }.open(SinkFormat(48_000, 2, 16))
        val music = byteArrayOf(1, 2, 3, 4, 5, 6)

        assertEquals(4, sink.write(music, 2, 4))
        muted = true
        assertEquals(4, sink.write(music, 2, 4))
        assertArrayEquals(byteArrayOf(3, 4, 5, 6), written[0])
        assertArrayEquals(ByteArray(4), written[1].copyOf(4))
        assertEquals(4, written[1].size)
    }
}
