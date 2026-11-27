package pl.mdinstal.mdha

import io.music_assistant.sendspin.api.AudioSink
import io.music_assistant.sendspin.api.SinkFormat
import io.music_assistant.sendspin.api.SinkHandle

/** Wyciszenie z Music Assistant: zamiast muzyki idzie cisza, a odtwarzanie biegnie dalej. */
class MutableSink(private val sink: AudioSink, private val muted: () -> Boolean) : AudioSink {
    override fun open(format: SinkFormat): SinkHandle = Handle(sink.open(format))

    private inner class Handle(private val output: SinkHandle) : SinkHandle by output {
        private var silence = ByteArray(0)

        override fun write(pcm: ByteArray, offset: Int, length: Int): Int {
            if (!muted()) return output.write(pcm, offset, length)
            if (silence.size < length) silence = ByteArray(length)
            return output.write(silence, 0, length)
        }
    }
}
