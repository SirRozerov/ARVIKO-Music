package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import kotlin.math.sqrt

// El pulso de lo que suena, para que ARVIKO baile y la portada vibre al ritmo.
// Media3 prepara el sonido hasta medio segundo antes de que se oiga y a veces a tirones: por eso cada medida se guarda con el momento
// de la canción al que pertenece, y la interfaz lee la del momento que se está oyendo. Escribe solo el hilo de audio; sin bloqueos.
object Pulso {
    private const val GUARDADAS = 256
    private const val CALLADO_US = 400_000L
    private const val ENTRE_GOLPES_US = 260_000L
    private const val RITMO_US = 1_500_000L

    private val cuando = LongArray(GUARDADAS)
    private val niveles = FloatArray(GUARDADAS)
    private val golpesGraves = FloatArray(GUARDADAS)
    private val golpesAgudos = FloatArray(GUARDADAS)
    private val cuentas = IntArray(GUARDADAS)
    private val ultimosGolpes = LongArray(GUARDADAS)
    @Volatile private var escritas = 0
    @Volatile private var desde = 0

    // El reproductor solo dice por dónde va unas cuatro veces por segundo: entre una y otra se sigue con el reloj.
    @Volatile private var adelanto = 0L
    @Volatile private var posicionVista = 0L

    private var siguienteUs = 0L
    private var ventanaUs = 0L
    private var suma = 0.0
    private var sumaAguda = 0.0
    private var muestras = 0
    private var nivelSuave = 0f
    private var cuenta = 0
    private var ultimoGolpe = Long.MIN_VALUE / 2
    private var media = 0.0
    private var bajo = 0.0
    private var mediaAguda = 0.0

    private fun posicion() = adelanto + System.nanoTime() / 1000

    /** Dónde está guardado lo que se oye ahora; -1 si no se oye nada. */
    private fun ahora(): Int {
        val hay = escritas
        if (hay == desde || (System.nanoTime() - posicionVista) / 1000 > CALLADO_US) return -1
        val pos = posicion()
        for (i in hay - 1 downTo maxOf(desde, hay - GUARDADAS + 8)) {
            val k = i % GUARDADAS
            if (cuando[k] <= pos) return if (pos - cuando[k] > CALLADO_US) -1 else k
        }
        return -1
    }

    fun nivel(): Float = ahora().let { if (it < 0) 0f else niveles[it] }

    /** Cuánto sobresalen ahora los graves y los agudos sobre lo que venía sonando, de 0 a 1: así se nota igual en una canción fuerte que en una suave. */
    fun graves(): Float = ahora().let { if (it < 0) 0f else golpesGraves[it] }
    fun agudos(): Float = ahora().let { if (it < 0) 0f else golpesAgudos[it] }

    /** Cuántos golpes se han oído; solo sirve para ver si cambió. */
    val golpes: Int get() = ahora().let { if (it < 0) 0 else cuentas[it] }
    fun hayRitmo(): Boolean = ahora().let { it >= 0 && posicion() - ultimosGolpes[it] < RITMO_US }

    private fun sobresale(ahora: Double, media: Double) = if (ahora < 0.004) 0f else ((ahora / media.coerceAtLeast(1e-6) - 0.95) / 0.75).toFloat().coerceIn(0f, 1f)

    internal fun seOye(us: Long) { val t = System.nanoTime(); adelanto = us - t / 1000; posicionVista = t }

    internal fun llega(us: Long) { siguienteUs = us }

    internal fun reiniciar() {
        desde = escritas
        suma = 0.0; sumaAguda = 0.0; muestras = 0
        nivelSuave = 0f; media = 0.0; bajo = 0.0; mediaAguda = 0.0
        ultimoGolpe = Long.MIN_VALUE / 2
    }

    internal fun medir(buf: ByteBuffer, encoding: Int, canales: Int, hz: Int) {
        val fin = buf.limit()
        val paso = if (encoding == C.ENCODING_PCM_16BIT) 2 else 4
        val salto = paso * canales.coerceAtLeast(1)
        val ventana = (hz * 1024L / 44_100).toInt().coerceAtLeast(64)
        var i = buf.position()
        var leidas = 0L
        while (i + paso <= fin) {
            if (muestras == 0) ventanaUs = siguienteUs + leidas * 1_000_000 / hz
            val x = if (paso == 2) buf.getShort(i) / 32768.0 else buf.getFloat(i).toDouble()
            // Paso bajo de un polo (~300 Hz a 44,1 kHz): el bombo es lo que marca el baile.
            bajo += (x - bajo) * 0.04
            suma += bajo * bajo
            sumaAguda += (x - bajo) * (x - bajo)
            leidas++
            i += salto
            if (++muestras == ventana) anotar()
        }
        siguienteUs += leidas * 1_000_000 / hz
    }

    private fun anotar() {
        val energia = sqrt(suma / muestras)
        val aguda = sqrt(sumaAguda / muestras)
        suma = 0.0; sumaAguda = 0.0; muestras = 0
        media = if (media == 0.0) energia else media * 0.94 + energia * 0.06
        mediaAguda = if (mediaAguda == 0.0) aguda else mediaAguda * 0.94 + aguda * 0.06
        nivelSuave = nivelSuave * 0.6f + (energia * 5).toFloat().coerceIn(0f, 1f) * 0.4f
        if (energia > media * 1.35 && energia > 0.01 && ventanaUs - ultimoGolpe > ENTRE_GOLPES_US) { ultimoGolpe = ventanaUs; cuenta++ }
        val k = escritas % GUARDADAS
        cuando[k] = ventanaUs
        niveles[k] = nivelSuave
        golpesGraves[k] = sobresale(energia, media)
        golpesAgudos[k] = sobresale(aguda, mediaAguda)
        cuentas[k] = cuenta
        ultimosGolpes[k] = ultimoGolpe
        escritas++
    }
}

/** Le cuenta a [Pulso] a qué momento de la canción pertenece cada trozo de sonido y qué momento se está oyendo. */
internal class SalidaConPulso(salida: AudioSink) : ForwardingAudioSink(salida) {
    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        Pulso.llega(presentationTimeUs)
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also { if (it != AudioSink.CURRENT_POSITION_NOT_SET) Pulso.seOye(it) }
}
