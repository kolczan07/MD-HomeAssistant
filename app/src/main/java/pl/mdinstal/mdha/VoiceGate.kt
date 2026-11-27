package pl.mdinstal.mdha

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Rozmowa bez przycisku: głos rozstrzyga, w którą stronę idzie dźwięk. Stacja przy furtce
 * i tak przycisza gościa, gdy coś do niej wysyłamy, więc w ciszy wysyłamy same zera.
 * Próg rośnie, gdy gra głośnik monitora, żeby echo gościa nie otwierało mikrofonu.
 * Jedna porcja to 20 ms.
 */
class VoiceGate(sensitivity: Int) {
    /** Najcichszy dźwięk uznawany za mowę (RMS): im większa czułość, tym mniejszy. */
    private val minimum = 2000.0 * 0.075.pow(sensitivity.coerceIn(0, 100) / 100.0)
    private var noise = minimum / 4

    /** Jaka część poziomu głośnika wraca do mikrofonu (z zapasem); zaczynamy ostrożnie. */
    private var coupling = 1.0
    private val far = IntArray(FAR_FRAMES)
    private val delayed = ArrayDeque<ShortArray>()
    private var position = 0
    private var loud = 0
    private var hold = 0

    /** Czy teraz idzie nasz głos do furtki. */
    var open = false
        private set

    var frames = 0
        private set
    var openFrames = 0
        private set
    var peak = 0
        private set

    /**
     * Przyjmuje porcję z mikrofonu i poziom tego, co właśnie gra głośnik. Zwraca porcję
     * do wysłania: opóźnioną o 80 ms (żeby nie ucinać początku słów) albo ciszę.
     */
    fun process(frame: ShortArray, speaker: Int): ShortArray {
        val level = level(frame)
        far[position] = speaker
        position = (position + 1) % far.size
        // Głośnik gra z opóźnieniem, więc liczy się największy poziom z ostatniej chwili
        var played = 0
        for (value in far) played = maxOf(played, value)

        val echo = played * coupling * if (open) DUCK else 1f
        val threshold = maxOf(minimum, noise * 3, echo)
        val speech = level > if (open) threshold * 0.6 else threshold
        loud = if (speech) loud + 1 else 0
        // Przy grającym głośniku wymagamy dłuższego dźwięku
        if (loud >= if (played > QUIET) 4 else 2) {
            open = true
            hold = HOLD_FRAMES
        } else if (open) {
            if (speech) hold = HOLD_FRAMES else if (--hold <= 0) open = false
        }

        // Tło: w dół szybko, w górę powoli, więc stały hałas w końcu przestaje się liczyć
        noise += (level - noise) * if (level < noise) 0.1 else 0.0008
        // Echo mierzymy tylko wtedy, gdy na pewno nikt tu nie mówi
        if (!open && !speech && played > QUIET) {
            val measured = (level * 2.0 / played).coerceIn(0.15, 2.0)
            coupling += (measured - coupling) * if (measured > coupling) 0.2 else 0.005
        }

        frames++
        if (open) openFrames++
        peak = maxOf(peak, level)

        delayed.addLast(frame.copyOf())
        if (delayed.size <= DELAY_FRAMES) return ShortArray(frame.size)
        val earlier = delayed.removeFirst()
        return if (open) earlier else ShortArray(frame.size)
    }

    companion object {
        /** Głośność głośnika monitora, gdy my mówimy. */
        const val DUCK = 0.15f
        private const val DELAY_FRAMES = 4
        private const val FAR_FRAMES = 20
        private const val HOLD_FRAMES = 35
        private const val QUIET = 300

        /** Średnia kwadratowa porcji. */
        fun level(frame: ShortArray): Int {
            if (frame.isEmpty()) return 0
            var sum = 0.0
            for (sample in frame) sum += sample.toDouble() * sample
            return sqrt(sum / frame.size).toInt()
        }
    }
}
