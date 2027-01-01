package org.arviko.music.player

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal const val ENTRADA_INTACTA_US = 3_000_000L
private const val SILENCIO_MINIMO_US = 500_000L
private const val UMBRAL_SILENCIO: Short = 128

// El umbral de fábrica (-30 dB) toma las entradas suaves y los fade-in por silencio y los acelera.
private fun filtroDeSilencios() = SilenceSkippingAudioProcessor(
    SILENCIO_MINIMO_US,
    SilenceSkippingAudioProcessor.DEFAULT_SILENCE_RETENTION_RATIO,
    SilenceSkippingAudioProcessor.DEFAULT_MAX_SILENCE_TO_KEEP_DURATION_US,
    SilenceSkippingAudioProcessor.DEFAULT_MIN_VOLUME_TO_KEEP_PERCENTAGE,
    UMBRAL_SILENCIO,
)

/** Los primeros [ENTRADA_INTACTA_US] de cada canción pasan sin tocar; el resto lo decide [filtro]. */
internal class SaltaSilencios(private val filtro: SilenceSkippingAudioProcessor) : AudioProcessor {
    private var formatoPendiente = AudioFormat.NOT_SET
    private var bytesIntactos = 0L
    private var copia = AudioProcessor.EMPTY_BUFFER
    private var salida = AudioProcessor.EMPTY_BUFFER

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        val sale = filtro.configure(inputAudioFormat)
        formatoPendiente = inputAudioFormat
        return sale
    }

    override fun isActive() = filtro.isActive

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining() || salida.hasRemaining()) return
        if (bytesIntactos == 0L) return filtro.queueInput(inputBuffer)
        val cuantos = minOf(bytesIntactos, inputBuffer.remaining().toLong()).toInt()
        if (copia.capacity() < cuantos) copia = ByteBuffer.allocateDirect(cuantos).order(ByteOrder.nativeOrder())
        val fin = inputBuffer.limit()
        inputBuffer.limit(inputBuffer.position() + cuantos)
        copia.clear()
        copia.put(inputBuffer).flip()
        inputBuffer.limit(fin)
        bytesIntactos -= cuantos
        salida = copia
    }

    override fun queueEndOfStream() = filtro.queueEndOfStream()

    override fun getOutput(): ByteBuffer {
        if (!salida.hasRemaining()) return filtro.output
        return salida.also { salida = AudioProcessor.EMPTY_BUFFER }
    }

    override fun isEnded() = !salida.hasRemaining() && filtro.isEnded

    override fun flush() = flush(StreamMetadata.DEFAULT)

    // Media3 llama aquí al empezar cada canción y tras cada salto, con la posición dentro de la canción.
    override fun flush(streamMetadata: StreamMetadata) {
        filtro.flush(streamMetadata)
        salida = AudioProcessor.EMPTY_BUFFER
        val faltan = (ENTRADA_INTACTA_US - streamMetadata.positionOffsetUs.coerceAtLeast(0)).coerceAtLeast(0)
        bytesIntactos = if (formatoPendiente == AudioFormat.NOT_SET) 0 else faltan * formatoPendiente.sampleRate / 1_000_000 * formatoPendiente.bytesPerFrame
    }

    override fun reset() {
        filtro.reset()
        formatoPendiente = AudioFormat.NOT_SET
        bytesIntactos = 0
        copia = AudioProcessor.EMPTY_BUFFER
        salida = AudioProcessor.EMPTY_BUFFER
    }
}

internal class CadenaDeSonido private constructor(
    eq: EqProcessor,
    filtro: SilenceSkippingAudioProcessor,
    sonic: SonicAudioProcessor,
) : AudioProcessorChain by DefaultAudioSink.DefaultAudioProcessorChain(arrayOf(eq), filtro, sonic) {
    constructor(eq: EqProcessor) : this(eq, filtroDeSilencios(), SonicAudioProcessor())

    // La cadena de Media3 solo admite su propio filtro (es una clase final): se conserva su lógica y se cambia lo que toca el audio.
    private val procesadores = arrayOf(eq, SaltaSilencios(filtro), sonic)
    override fun getAudioProcessors(): Array<AudioProcessor> = procesadores
}
