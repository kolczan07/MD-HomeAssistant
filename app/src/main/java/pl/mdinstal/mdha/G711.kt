package pl.mdinstal.mdha

/** Kodek G.711 (µ-law i A-law), zgodny z koderem integracji Hikvision. */
object G711 {
    private val MU_SEGMENTS = intArrayOf(0x3F, 0x7F, 0xFF, 0x1FF, 0x3FF, 0x7FF, 0xFFF, 0x1FFF)
    private val A_SEGMENTS = intArrayOf(0x1F, 0x3F, 0x7F, 0xFF, 0x1FF, 0x3FF, 0x7FF, 0xFFF)

    fun isALaw(codec: String): Boolean = codec.contains("alaw", ignoreCase = true)

    fun muLaw(sample: Int): Int {
        var value = sample shr 2
        var mask = 0xFF
        if (value < 0) {
            mask = 0x7F
            value = -value
        }
        value = minOf(value, 8159) + 0x21
        for (segment in MU_SEGMENTS.indices) {
            if (value <= MU_SEGMENTS[segment]) {
                return ((segment shl 4) or ((value shr (segment + 1)) and 0x0F)) xor mask
            }
        }
        return 0x7F xor mask
    }

    fun aLaw(sample: Int): Int {
        var value = sample shr 3
        var mask = 0xD5
        if (value < 0) {
            mask = 0x55
            value = -value - 1
        }
        for (segment in A_SEGMENTS.indices) {
            if (value <= A_SEGMENTS[segment]) {
                val step = if (segment < 2) 1 else segment
                return ((segment shl 4) or ((value shr step) and 0x0F)) xor mask
            }
        }
        return 0x7F xor mask
    }

    fun muLawToPcm(code: Int): Int {
        val value = code.inv() and 0xFF
        val magnitude = (((value and 0x0F) shl 3) + 0x84) shl ((value and 0x70) shr 4)
        return if (value and 0x80 != 0) 0x84 - magnitude else magnitude - 0x84
    }

    fun aLawToPcm(code: Int): Int {
        val value = code xor 0x55
        var magnitude = (value and 0x0F) shl 4
        val segment = (value and 0x70) shr 4
        magnitude = when (segment) {
            0 -> magnitude + 8
            1 -> magnitude + 0x108
            else -> (magnitude + 0x108) shl (segment - 1)
        }
        return if (value and 0x80 != 0) magnitude else -magnitude
    }

    fun encode(pcm: ShortArray, count: Int, aLaw: Boolean): ByteArray =
        ByteArray(count) { i ->
            val sample = pcm[i].toInt()
            (if (aLaw) aLaw(sample) else muLaw(sample)).toByte()
        }

    fun decode(data: ByteArray, aLaw: Boolean): ShortArray =
        ShortArray(data.size) { i ->
            val code = data[i].toInt() and 0xFF
            (if (aLaw) aLawToPcm(code) else muLawToPcm(code)).toShort()
        }
}
