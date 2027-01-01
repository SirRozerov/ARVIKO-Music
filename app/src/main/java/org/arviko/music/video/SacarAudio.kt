package org.arviko.music.video

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException

class VideoSinSonido : Exception()

private const val AAC = MediaFormat.MIMETYPE_AUDIO_AAC
private const val HZ_MAXIMOS = 48_000
private const val ESPERA_US = 5_000L
private const val ATASCO_MS = 15_000L

internal fun MediaFormat.entero(clave: String, siFalta: Int) = if (containsKey(clave)) getInteger(clave) else siFalta

/**
 * Escribe en [salida] un M4A con el sonido del video. Si ya viene en AAC se copia tal cual, sin perder calidad; si no, se convierte.
 * [avance] recibe de 0 a 1 en cada trozo: quien llama puede cortar ahí lanzando [CancellationException].
 */
fun sacarAudio(context: Context, video: Uri, salida: File, avance: (Float) -> Unit) {
    val copiado = try {
        conSonido(context, video) { extractor, formato ->
            val directo = formato.getString(MediaFormat.KEY_MIME) == AAC && formato.entero(MediaFormat.KEY_IS_ADTS, 0) == 0
            if (directo) copiar(extractor, formato, salida, avance)
            directo
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: IllegalStateException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
    if (!copiado) conSonido(context, video) { extractor, formato -> convertir(extractor, formato, salida, avance) }
}

private fun <T> conSonido(context: Context, video: Uri, hacer: (MediaExtractor, MediaFormat) -> T): T {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, video, null)
        val pista = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw VideoSinSonido()
        extractor.selectTrack(pista)
        return hacer(extractor, extractor.getTrackFormat(pista))
    } finally {
        extractor.release()
    }
}

private fun duracionUs(formato: MediaFormat) = if (formato.containsKey(MediaFormat.KEY_DURATION)) formato.getLong(MediaFormat.KEY_DURATION) else 0L

private fun parte(us: Long, total: Long) = if (total > 0) (us.toFloat() / total).coerceIn(0f, 1f) else 0f

private fun conMuxer(salida: File, hacer: (MediaMuxer) -> Unit) {
    val muxer = MediaMuxer(salida.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    try {
        hacer(muxer)
        // Aquí se escribe el índice del archivo: si falla (por ejemplo, sin espacio), el M4A no sirve y hay que saberlo.
        muxer.stop()
    } finally {
        runCatching { muxer.release() }
    }
}

private fun copiar(extractor: MediaExtractor, formato: MediaFormat, salida: File, avance: (Float) -> Unit) = conMuxer(salida) { muxer ->
    val pista = muxer.addTrack(formato)
    muxer.start()
    val trozo = ByteBuffer.allocateDirect(formato.entero(MediaFormat.KEY_MAX_INPUT_SIZE, 0).coerceIn(256 * 1024, 4 * 1024 * 1024))
    val info = MediaCodec.BufferInfo()
    val total = duracionUs(formato)
    var primero = -1L
    var ultimo = -1L
    while (true) {
        val cuanto = extractor.readSampleData(trozo, 0)
        if (cuanto < 0) break
        if (primero < 0) primero = extractor.sampleTime
        // El muxer rechaza tiempos repetidos o hacia atrás, que algunos videos traen.
        val cuando = (extractor.sampleTime - primero).coerceAtLeast(ultimo + 1)
        info.set(0, cuanto, cuando, MediaCodec.BUFFER_FLAG_KEY_FRAME)
        muxer.writeSampleData(pista, trozo, info)
        ultimo = cuando
        avance(parte(cuando, total))
        extractor.advance()
    }
    if (ultimo < 0) throw VideoSinSonido()
}

private fun convertir(extractor: MediaExtractor, formato: MediaFormat, salida: File, avance: (Float) -> Unit) = conMuxer(salida) { muxer ->
    val decodificador = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
    var codificador: MediaCodec? = null
    try {
        decodificador.configure(formato, null, null, 0)
        decodificador.start()
        val info = MediaCodec.BufferInfo()
        val total = duracionUs(formato)
        var hz = 0
        var canales = 0
        var hzSalida = 0
        var pista = -1
        var pendiente: ByteBuffer? = null
        var cuadros = 0L
        var finLectura = false
        var finSonido = false
        var finAvisado = false
        var fin = false
        var ultimoPaso = System.nanoTime()

        while (!fin) {
            var movio = false
            if (!finLectura) decodificador.dequeueInputBuffer(0).takeIf { it >= 0 }?.let { i ->
                val cuanto = extractor.readSampleData(decodificador.getInputBuffer(i)!!, 0)
                if (cuanto < 0) {
                    decodificador.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    finLectura = true
                } else {
                    decodificador.queueInputBuffer(i, 0, cuanto, extractor.sampleTime.coerceAtLeast(0), 0)
                    avance(parte(extractor.sampleTime, total))
                    extractor.advance()
                }
                movio = true
            }
            if (pendiente == null && !finSonido) decodificador.dequeueOutputBuffer(info, ESPERA_US).takeIf { it >= 0 }?.let { i ->
                if (info.size > 0) {
                    val f = decodificador.getOutputFormat(i)
                    val suHz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val susCanales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (codificador == null) {
                        hz = suHz
                        canales = susCanales
                        hzSalida = hz / reduccion(hz)
                        codificador = codificadorAac(hzSalida, canales.coerceAtMost(2))
                    } else if (suHz != hz || susCanales.coerceAtMost(2) != canales.coerceAtMost(2)) throw IOException("El sonido cambia de formato a mitad del video")
                    val crudo = decodificador.getOutputBuffer(i)!!
                    crudo.position(info.offset).limit(info.offset + info.size)
                    val muestras = muestrasDe(crudo, f.entero(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT))
                    pendiente = enBytes(aDosCanales(muestras, susCanales, reduccion(hz)))
                }
                decodificador.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finSonido = true
                movio = true
            }
            val aac = codificador
            if (aac == null) {
                if (finSonido) throw VideoSinSonido()
            } else {
                val queda = pendiente
                if (queda != null || (finSonido && !finAvisado)) aac.dequeueInputBuffer(ESPERA_US).takeIf { it >= 0 }?.let { i ->
                    val cuando = cuadros * 1_000_000 / hzSalida
                    if (queda == null) {
                        aac.queueInputBuffer(i, 0, 0, cuando, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        finAvisado = true
                    } else {
                        val hueco = aac.getInputBuffer(i)!!
                        val porCuadro = canales.coerceAtMost(2) * 2
                        val cuanto = minOf(hueco.remaining() / porCuadro * porCuadro, queda.remaining())
                        val tope = queda.limit()
                        queda.limit(queda.position() + cuanto)
                        hueco.put(queda)
                        queda.limit(tope)
                        aac.queueInputBuffer(i, 0, cuanto, cuando, 0)
                        cuadros += cuanto / porCuadro
                        if (!queda.hasRemaining()) pendiente = null
                    }
                    movio = true
                }
                while (!fin) {
                    val i = aac.dequeueOutputBuffer(info, 0)
                    if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        pista = muxer.addTrack(aac.outputFormat)
                        muxer.start()
                    } else if (i >= 0) {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(pista, aac.getOutputBuffer(i)!!, info)
                        aac.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) fin = true
                    } else break
                    movio = true
                }
            }
            val ahora = System.nanoTime()
            if (movio) ultimoPaso = ahora
            else {
                avance(parte(extractor.sampleTime, total))
                if ((ahora - ultimoPaso) / 1_000_000 > ATASCO_MS) throw IOException("El conversor de sonido no responde")
            }
        }
    } finally {
        decodificador.release()
        codificador?.release()
    }
}

internal fun codificadorAac(hz: Int, canales: Int, calidad: Int = if (canales == 1) 96_000 else 192_000): MediaCodec {
    val formato = MediaFormat.createAudioFormat(AAC, hz, canales).apply {
        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        setInteger(MediaFormat.KEY_BIT_RATE, calidad)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
    }
    val codificador = MediaCodec.createEncoderByType(AAC)
    try {
        codificador.configure(formato, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codificador.start()
    } catch (e: Exception) {
        codificador.release()
        throw e
    }
    return codificador
}

// El codificador AAC de Android no pasa de 48 000 Hz; los videos de estudio traen 96 000.
internal fun reduccion(hz: Int): Int = ((hz + HZ_MAXIMOS - 1) / HZ_MAXIMOS).coerceAtLeast(1)

internal fun muestrasDe(crudo: ByteBuffer, codificacion: Int): ShortArray {
    val b = crudo.slice().order(ByteOrder.nativeOrder())
    return when (codificacion) {
        AudioFormat.ENCODING_PCM_16BIT -> b.asShortBuffer().let { s -> ShortArray(s.remaining()).also(s::get) }
        AudioFormat.ENCODING_PCM_FLOAT -> b.asFloatBuffer().let { f -> ShortArray(f.remaining()) { aCorto(f.get(it) * 32767f) } }
        else -> throw IOException("Tipo de sonido no soportado: $codificacion")
    }
}

private fun aCorto(v: Float): Short = v.coerceIn(-32768f, 32767f).toInt().toShort()

private fun enBytes(muestras: ShortArray): ByteBuffer =
    ByteBuffer.allocate(muestras.size * 2).order(ByteOrder.nativeOrder()).also { it.asShortBuffer().put(muestras) }

/** Baja el sonido envolvente a dos canales (orden de Android: izquierdo, derecho, centro, graves, traseros…) y junta cada [reducir] cuadros en uno. */
internal fun aDosCanales(muestras: ShortArray, canales: Int, reducir: Int): ShortArray {
    if (canales <= 2 && reducir == 1) return muestras
    val salen = canales.coerceAtMost(2)
    val cuadros = muestras.size / canales / reducir
    val resultado = ShortArray(cuadros * salen)
    // Con 3 o 5 canales no hay graves y los traseros van justo detrás del centro; con 4 no hay centro.
    val envolvente = canales == 3 || canales == 5 || canales == 6 || canales == 8
    val traseros = if (canales >= 6) 4 else 3
    for (c in 0 until cuadros) for (lado in 0 until salen) {
        var suma = 0f
        for (r in 0 until reducir) {
            val i = (c * reducir + r) * canales
            suma += if (canales == 4) 0.6f * (muestras[i + lado] + 0.7f * muestras[i + 2 + lado])
            else if (!envolvente) muestras[i + lado].toFloat()
            else 0.6f * (muestras[i + lado] + 0.7f * muestras[i + 2] + (traseros + lado until canales step 2).sumOf { 0.7 * muestras[i + it] }.toFloat())
        }
        resultado[c * salen + lado] = aCorto(suma / reducir)
    }
    return resultado
}
