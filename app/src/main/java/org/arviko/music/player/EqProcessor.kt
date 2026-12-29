package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Eq {
    val FREQS = intArrayOf(60, 250, 1000, 4000, 12000)
    val LABELS = listOf("Graves", "Bajos medios", "Medios", "Presencia", "Brillo")
    const val MAX_DB = 12f

    class Preset(val name: String, val gains: FloatArray)

    val PRESETS = listOf(
        Preset("Normal", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
        Preset("Graves", floatArrayOf(6f, 3f, 0f, 0f, 0f)),
        Preset("Voz", floatArrayOf(-3f, -1f, 3f, 3f, 0f)),
        Preset("Pop", floatArrayOf(-1f, 2f, 3f, 1f, 0f)),
        Preset("Rock", floatArrayOf(4f, 1f, -2f, 2f, 4f)),
        Preset("Electrónica", floatArrayOf(5f, 2f, 0f, 2f, 4f)),
        Preset("Clásica", floatArrayOf(2f, 0f, 0f, 1f, 3f)),
        Preset("Agudos", floatArrayOf(0f, 0f, 0f, 3f, 6f)),
    )
    val CUSTOM = PRESETS.size

    fun gains(preset: Int, custom: List<Float>): FloatArray =
        if (preset == CUSTOM) FloatArray(FREQS.size) { custom.getOrElse(it) { 0f } } else PRESETS.getOrElse(preset) { PRESETS[0] }.gains
}

class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    fun run(x: Double, s: DoubleArray, i: Int): Double {
        val y = b0 * x + b1 * s[i] + b2 * s[i + 1] - a1 * s[i + 2] - a2 * s[i + 3]
        s[i + 1] = s[i]; s[i] = x
        s[i + 3] = s[i + 2]; s[i + 2] = y
        return y
    }

    fun gainDb(f: Double, fs: Double): Double {
        val w = 2 * Math.PI * f / fs
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        val nr = b0 + b1 * c1 + b2 * c2; val ni = -(b1 * s1 + b2 * s2)
        val dr = 1 + a1 * c1 + a2 * c2; val di = -(a1 * s1 + a2 * s2)
        return 10 * kotlin.math.log10((nr * nr + ni * ni) / (dr * dr + di * di))
    }

    companion object {
        private fun norm(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) = Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

        fun peak(f: Double, fs: Double, db: Double, q: Double): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * Math.PI * f / fs; val al = sin(w) / (2 * q); val c = cos(w)
            return norm(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
        }

        fun lowShelf(f: Double, fs: Double, db: Double): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * Math.PI * f / fs; val c = cos(w); val k = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            return norm(a * ((a + 1) - (a - 1) * c + k), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - k), (a + 1) + (a - 1) * c + k, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - k)
        }

        fun highShelf(f: Double, fs: Double, db: Double): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * Math.PI * f / fs; val c = cos(w); val k = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            return norm(a * ((a + 1) + (a - 1) * c + k), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - k), (a + 1) - (a - 1) * c + k, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - k)
        }

        // Filtros K de la norma ITU BS.1770 (los que usa LUFS), con las fórmulas de libebur128 para cualquier frecuencia de muestreo.
        fun kShelf(fs: Double): Biquad {
            val k = tan(Math.PI * 1681.974450955533 / fs); val q = 0.7071752369554196
            val vh = 10.0.pow(3.999843853973347 / 20); val vb = vh.pow(0.4996667741545416)
            return norm(vh + vb * k / q + k * k, 2 * (k * k - vh), vh - vb * k / q + k * k, 1 + k / q + k * k, 2 * (k * k - 1), 1 - k / q + k * k)
        }

        fun kHighPass(fs: Double): Biquad {
            val k = tan(Math.PI * 38.13547087602444 / fs); val q = 0.5003270373238773
            val a0 = 1 + k / q + k * k
            return Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }
    }
}

/** Con [marcaPulso] en falso no mueve a ARVIKO ni la portada: es para la canción que se despide durante una mezcla. */
class EqProcessor(val marcaPulso: Boolean = true) : BaseAudioProcessor() {
    val senal = SenalDeAudio()
    @Volatile var gainsDb: FloatArray = FloatArray(Eq.FREQS.size)
    private var applied: FloatArray? = null
    private var filters: Array<Biquad> = emptyArray()
    private var state = DoubleArray(0)
    private var preamp = 1.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        senal.alConfigurar(inputAudioFormat.encoding)
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) return AudioFormat.NOT_SET
        applied = null
        return inputAudioFormat
    }

    private fun rebuild(g: FloatArray) {
        val fs = inputAudioFormat.sampleRate.toDouble()
        val list = ArrayList<Biquad>()
        Eq.FREQS.forEachIndexed { i, f ->
            val db = g.getOrElse(i) { 0f }.toDouble().coerceIn(-Eq.MAX_DB.toDouble(), Eq.MAX_DB.toDouble())
            if (abs(db) < 0.05 || (if (i == Eq.FREQS.lastIndex) f / 1.5 else f.toDouble()) >= fs * 0.45) return@forEachIndexed
            list += when (i) {
                // Un estante llega a la mitad de su ganancia en su frecuencia; se corre para que la banda que dice "60 Hz" suba de verdad ahí.
                0 -> Biquad.lowShelf(f * 2.0, fs, db)
                Eq.FREQS.lastIndex -> Biquad.highShelf(f / 1.5, fs, db)
                else -> Biquad.peak(f.toDouble(), fs, db, 0.9)
            }
        }
        // Si se pierde el estado al cambiar de modo suena un clic; solo se reinicia si cambia el número de filtros.
        val size = list.size * 4 * inputAudioFormat.channelCount
        if (state.size != size) state = DoubleArray(size)
        filters = list.toTypedArray()
        // Subir bandas sin bajar el total satura. Las bandas se suman entre sí, así que se mide la curva completa y se resta su punto más alto.
        val top = (0..60).maxOfOrNull { k -> val f = 20.0 * 1000.0.pow(k / 60.0); if (f >= fs / 2) 0.0 else list.sumOf { it.gainDb(f, fs) } } ?: 0.0
        preamp = 10.0.pow(-max(0.0, top) / 20.0)
        applied = g
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 a veces llama con un búfer vacío que es el mismo objeto que nuestra salida vacía; copiarlo en sí mismo revienta.
        if (!inputBuffer.hasRemaining()) return
        val g = gainsDb
        if (applied !== g) rebuild(g)
        senal.mirar(inputBuffer, inputAudioFormat.encoding)
        if (marcaPulso) Pulso.medir(inputBuffer, inputAudioFormat.encoding, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        val out = replaceOutputBuffer(inputBuffer.remaining())
        if (filters.isEmpty()) {
            out.put(inputBuffer).flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        val bands = filters.size
        var ch = 0
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            while (inputBuffer.remaining() >= 2) {
                var x = inputBuffer.short / 32768.0 * preamp
                for (b in 0 until bands) x = filters[b].run(x, state, (ch * bands + b) * 4)
                out.putShort((x * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
                if (++ch == channels) ch = 0
            }
        } else {
            while (inputBuffer.remaining() >= 4) {
                var x = inputBuffer.float * preamp
                for (b in 0 until bands) x = filters[b].run(x, state, (ch * bands + b) * 4)
                out.putFloat(x.coerceIn(-1.0, 1.0).toFloat())
                if (++ch == channels) ch = 0
            }
        }
        out.flip()
    }

    override fun onFlush() { state.fill(0.0); if (marcaPulso) Pulso.reiniciar() }

    override fun onReset() { applied = null; filters = emptyArray(); state = DoubleArray(0) }
}
