package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class SoundTest {
    private val rate = 44100

    private fun sine(freq: Double, amp: Double, seconds: Double = 1.0): ShortArray {
        val n = (rate * seconds).toInt()
        return ShortArray(n * 2) { i -> (sin(2 * PI * freq * (i / 2) / rate) * amp * 32767).toInt().toShort() }
    }

    private fun run(eq: EqProcessor, input: ShortArray): ShortArray {
        eq.configure(AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        eq.flush()
        val buf = ByteBuffer.allocateDirect(input.size * 2).order(ByteOrder.nativeOrder())
        input.forEach { buf.putShort(it) }
        buf.flip()
        eq.queueInput(buf)
        val out = eq.output.order(ByteOrder.nativeOrder())
        return ShortArray(out.remaining() / 2) { out.short }
    }

    private fun rmsDb(s: ShortArray): Double {
        val tail = s.copyOfRange(s.size / 2, s.size)
        return 20 * log10(sqrt(tail.sumOf { (it / 32768.0) * (it / 32768.0) } / tail.size))
    }

    private fun gainAt(gains: FloatArray, freq: Double): Double {
        val eq = EqProcessor().apply { gainsDb = gains }
        val input = sine(freq, 0.25)
        return rmsDb(run(eq, input)) - rmsDb(input)
    }

    @Test fun emptyInputDoesNotCrash() {
        for (g in listOf(FloatArray(5), floatArrayOf(3f, 0f, 0f, 0f, 0f))) {
            val eq = EqProcessor().apply { gainsDb = g }
            eq.configure(AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
            eq.flush()
            eq.queueInput(androidx.media3.common.audio.AudioProcessor.EMPTY_BUFFER)
            eq.output
        }
    }

    @Test fun flatLeavesSoundUntouched() {
        val input = sine(440.0, 0.5, 0.1)
        val eq = EqProcessor().apply { gainsDb = FloatArray(5) }
        assert(run(eq, input).contentEquals(input))
    }

    @Test fun boostedBandRisesAndOthersDropByHeadroom() {
        val g = floatArrayOf(0f, 0f, 6f, 0f, 0f)
        assertEquals(0.0, gainAt(g, 1000.0), 0.3)
        assertEquals(-6.0, gainAt(g, 60.0), 0.5)
        assertEquals(-6.0, gainAt(g, 12000.0), 0.5)
    }

    @Test fun cutBandDrops() {
        assertEquals(-6.0, gainAt(floatArrayOf(0f, 0f, -6f, 0f, 0f), 1000.0), 0.3)
    }

    @Test fun bassPresetFavoursBass() {
        val g = Eq.PRESETS.first { it.name == "Graves" }.gains
        val bass = gainAt(g, 50.0)
        val treble = gainAt(g, 8000.0)
        assert(bass - treble > 5) { "graves $bass agudos $treble" }
    }

    @Test fun kWeightingMatchesStandardAt1kHz() {
        val shelf = Biquad.kShelf(48000.0)
        val hp = Biquad.kHighPass(48000.0)
        val st = DoubleArray(8)
        var inE = 0.0; var outE = 0.0
        for (i in 0 until 48000) {
            val x = sin(2 * PI * 997 * i / 48000.0)
            val y = hp.run(shelf.run(x, st, 0), st, 4)
            if (i > 24000) { inE += x * x; outE += y * y }
        }
        assertEquals(0.691, 10 * log10(outE / inE), 0.05)
    }

    @Test fun replayGainTagsAreRead() {
        assertEquals(-7.5f, SoundEngine.replayGainDb(Metadata(TextInformationFrame("TXXX", "REPLAYGAIN_TRACK_GAIN", "-7.50 dB")))!!, 0.01f)
        assertEquals(2.1f, SoundEngine.replayGainDb(Metadata(VorbisComment("replaygain_track_gain", "+2,1 dB")))!!, 0.01f)
        assertEquals(-5f + 5f, SoundEngine.replayGainDb(Metadata(VorbisComment("R128_TRACK_GAIN", "-1280")))!!, 0.01f)
        assertNull(SoundEngine.replayGainDb(Metadata(VorbisComment("ARTIST", "x"))))
    }

    @Test fun normalizationOnlyLowers() {
        assertEquals(1f, SoundEngine.dbToGain(4f), 0f)
        assertEquals(0.5f, SoundEngine.dbToGain(-6.02f), 0.01f)
    }
}
