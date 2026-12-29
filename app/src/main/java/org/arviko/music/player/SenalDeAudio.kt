package org.arviko.music.player

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import org.arviko.music.data.Oido
import org.arviko.music.data.comoSeOye
import java.nio.ByteBuffer
import kotlin.math.abs

/** Recuerda cuándo pasó sonido de verdad por última vez: un archivo mudo, o con el sonido quitado, también «se reproduce». */
class SenalDeAudio {
    @Volatile private var ultima = 0L
    @Volatile private var seMide = false

    /** Si el formato no se puede medir se da por bueno: es peor quitarle monedas a quien sí está oyendo. */
    fun alConfigurar(codificacion: Int) { seMide = codificacion == C.ENCODING_PCM_16BIT || codificacion == C.ENCODING_PCM_FLOAT; ultima = reloj() }

    /** Tras una pausa lo último que se oyó queda lejos, y no por eso está mudo. */
    fun alEmpezar() { ultima = reloj() }

    fun mirar(b: ByteBuffer, codificacion: Int, ahora: Long = reloj()) {
        if (suena(b, codificacion)) ultima = ahora
    }

    fun hay(ahora: Long = reloj()) = !seMide || ahora - ultima < CALLADO_MS

    companion object {
        private const val CALLADO_MS = 4_000L
        private const val MINIMO = 0.0015f

        private fun reloj() = System.nanoTime() / 1_000_000

        internal fun suena(b: ByteBuffer, codificacion: Int): Boolean {
            // Con una muestra de cada siete basta, y al ser impar mira todos los canales.
            if (codificacion == C.ENCODING_PCM_16BIT) { for (i in b.position() until b.limit() - 1 step 14) if (abs(b.getShort(i).toInt()) > MINIMO * 32768) return true }
            else if (codificacion == C.ENCODING_PCM_FLOAT) { for (i in b.position() until b.limit() - 3 step 28) if (abs(b.getFloat(i)) > MINIMO) return true }
            return false
        }
    }
}

/** Deja pasar el sonido del video sin tocarlo, solo mira si lo hay. */
internal class MiraElSonido(private val senal: SenalDeAudio) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        senal.alConfigurar(inputAudioFormat.encoding)
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        senal.mirar(inputBuffer, inputAudioFormat.encoding)
        replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
    }
}

internal fun oidoDe(context: Context, p: Player, volumenDeLaApp: Float, haySenal: Boolean): Oido {
    val am = context.getSystemService(AudioManager::class.java)
    return comoSeOye(p.isPlaying, am.getStreamVolume(AudioManager.STREAM_MUSIC), am.isStreamMute(AudioManager.STREAM_MUSIC), volumenDeLaApp, haySenal)
}
