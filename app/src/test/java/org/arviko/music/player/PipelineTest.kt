package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PipelineTest {
    private fun feed(gains: FloatArray) {
        val eq = EqProcessor().apply { gainsDb = gains }
        val p = AudioProcessingPipeline(ImmutableList.of(eq, SilenceSkippingAudioProcessor(), SonicAudioProcessor()))
        p.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        p.flush()
        var out = 0L
        repeat(50) {
            val b = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder())
            while (b.hasRemaining()) b.putShort((Math.random() * 20000 - 10000).toInt().toShort())
            b.flip()
            while (b.hasRemaining()) { p.queueInput(b); out += p.output.remaining().toLong().also { _ -> } ; p.output.let { it.position(it.limit()) } }
        }
        p.queueEndOfStream()
        while (!p.isEnded) { val o = p.output; out += o.remaining(); o.position(o.limit()) }
        p.configure(AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)); p.flush()
        println("salida $out")
    }

    @Test fun flat() = feed(FloatArray(5))
    @Test fun boosted() = feed(floatArrayOf(6f, 3f, 0f, 0f, 0f))

    private val hz = 44100
    private fun db(d: Double) = 32767 * Math.pow(10.0, d / 20)
    private fun tono(segundos: Int, volumen: (Double) -> Double) = ShortArray(hz * segundos * 2) { i ->
        val t = (i / 2) / hz.toDouble()
        Math.round(volumen(t) * Math.sin(2 * Math.PI * 220 * t)).toInt().toShort()
    }

    private fun pasar(entra: ShortArray, desdeUs: Long = 0, cadena: CadenaDeSonido = CadenaDeSonido(EqProcessor(false))): ShortArray {
        cadena.applySkipSilenceEnabled(true)
        val p = AudioProcessingPipeline(ImmutableList.copyOf(cadena.audioProcessors))
        p.configure(AudioFormat(hz, 2, C.ENCODING_PCM_16BIT))
        p.flush(StreamMetadata(desdeUs))
        val sale = java.io.ByteArrayOutputStream()
        fun recoger() { val o = p.output; val b = ByteArray(o.remaining()); o.get(b); sale.write(b) }
        for (i in entra.indices step 4098) {
            val b = ByteBuffer.allocateDirect(4098 * 2).order(ByteOrder.nativeOrder())
            for (k in i until minOf(i + 4098, entra.size)) b.putShort(entra[k])
            b.flip()
            while (b.hasRemaining()) { p.queueInput(b); recoger() }
        }
        p.queueEndOfStream()
        while (!p.isEnded) recoger()
        val bytes = ByteBuffer.wrap(sale.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
        return ShortArray(bytes.remaining()).also { bytes.get(it) }
    }

    private fun intacta(entra: ShortArray) = org.junit.Assert.assertArrayEquals(entra, pasar(entra))

    @Test fun entradaSuave() = intacta(tono(5) { if (it < 2) db(-35.0) else db(-6.0) })
    @Test fun entradaCasiInaudible() = intacta(tono(5) { if (it < 2) db(-55.0) else db(-6.0) })
    @Test fun subidaLenta() = intacta(tono(8) { if (it < 5) db(-80 + 74 * it / 5) else db(-6.0) })
    @Test fun silencioAlEmpezar() = intacta(tono(6) { if (it < 3) 0.0 else db(-6.0) })
    @Test fun cancionMasCortaQueLaEntrada() = intacta(tono(1) { 0.0 })

    @Test fun silencioLargoDentroSeSalta() {
        val entra = tono(12) { if (it >= 4 && it < 8) 0.0 else db(-6.0) }
        val sale = pasar(entra)
        assertTrue("salen ${sale.size} de ${entra.size}", sale.size < entra.size - hz * 2 * 2)
    }

    @Test fun silencioQueSigueTrasLaEntradaNoHaceClic() {
        val sale = pasar(tono(8) { if (it < 6) db(-55.0) else db(-6.0) })
        val tope = 3 * hz * 2
        val salto = (tope - 2000 until tope + hz step 2).maxOf { Math.abs(sale[it + 2] - sale[it]) }
        assertTrue("salto de $salto", salto <= 6)
    }

    @Test fun saltarAMitadNoProtege() {
        val entra = tono(5) { if (it < 2) 0.0 else db(-6.0) }
        assertTrue(pasar(entra, desdeUs = 60_000_000).size < entra.size)
    }

    @Test fun cadaCancionNuevaVuelveAProteger() {
        val cadena = CadenaDeSonido(EqProcessor(false))
        val entra = tono(5) { if (it < 2) 0.0 else db(-6.0) }
        pasar(entra, desdeUs = 60_000_000, cadena = cadena)
        assertEquals(entra.size, pasar(entra, cadena = cadena).size)
    }
}
