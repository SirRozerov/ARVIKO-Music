package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.google.common.collect.ImmutableList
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
}
