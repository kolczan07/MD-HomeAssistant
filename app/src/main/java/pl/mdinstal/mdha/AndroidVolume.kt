package pl.mdinstal.mdha

import android.content.Context
import android.media.AudioManager

class AndroidVolume(context: Context) : MonitorVolume.Stream {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override val max: Int
        get() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    override var index: Int
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set(value) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
            } catch (error: SecurityException) {
                // Tryb „Nie przeszkadzać” potrafi blokować zmianę
                AppLog.add("Głośność: ${error.message}")
            }
        }
}
