package org.arviko.music.clip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import org.arviko.music.video.aDosCanales
import org.arviko.music.video.codificadorAac
import org.arviko.music.video.entero
import org.arviko.music.video.muestrasDe
import org.arviko.music.video.reduccion
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException

enum class MotivoClip(val texto: String) {
    SinEspacio("No queda espacio en el teléfono para crear el video. Libera un poco y prueba otra vez."),
    SinLeer("Este teléfono no puede leer el sonido de esta canción, así que no se puede hacer el video."),
    SinCodificador("Este teléfono no tiene con qué crear videos. Puedes compartir la foto."),
    SinVideo("Este teléfono no puede leer ese video. Prueba con otro, o con uno grabado en menos calidad."),
    Otro("No se pudo crear el video. Prueba otra vez."),
}

class FalloClip(val motivo: MotivoClip, causa: Throwable? = null) : Exception(motivo.texto, causa)

private const val AVC = MediaFormat.MIMETYPE_VIDEO_AVC
internal const val POR_SEGUNDO = 30
internal const val MIN_TROZO_MS = 5_000L
internal const val MAX_TROZO_MS = 60_000L
private const val ESPERA_US = 5_000L
private const val ATASCO_MS = 15_000L
private const val ESPACIO_MINIMO = 40L * 1024 * 1024
private const val PARTE_DEL_SONIDO = 0.1f
private const val CALIDAD_SONIDO = 128_000

// Medido: el codificador AAC de Android pone delante 2048 muestras de silencio que el MP4 no marca. Sin descontarlas, la voz llega tarde a la letra.
private const val RETRASO_AAC = 2048L

// Los datos en Cuba son caros: con esto 30 segundos de pie quedan en unos 5 MB, y el fondo casi no cambia entre cuadros.
internal const val BITS_POR_PUNTO = 1.25f

internal fun cuadrosDelVideo(duraUs: Long) = (duraUs * POR_SEGUNDO / 1_000_000).toInt().coerceAtLeast(1)
internal fun cuandoVaElCuadro(n: Int) = n * 1_000_000_000L / POR_SEGUNDO

internal class Muestra(val bytes: ByteArray, val us: Long, val banderas: Int)
internal class SonidoListo(val formato: MediaFormat, val muestras: List<Muestra>, val duraUs: Long, val niveles: FloatArray?)

/** El video que va detrás del dibujo. Su sonido no se lee nunca. */
class VideoDetras(val video: VideoDelEdit, val inicioMs: Long, val encuadre: Encuadre)

/**
 * Escribe en [salida] un MP4 (H.264 y AAC) de como mucho [duraMs]. [avance] recibe de 0 a 1 en cada paso: quien llama corta lanzando [CancellationException].
 * [dibujar] recibe el tamaño real, que en un teléfono que no llega a 720 es menor.
 */
fun crearClip(context: Context, cancion: Uri, inicioMs: Long, duraMs: Long, forma: FormaClip, salida: File, dibujar: (Int, Int, Long, FloatArray?) -> DibujoDeVideo, porPunto: Float = BITS_POR_PUNTO, detras: VideoDetras? = null, avance: (Float) -> Unit) {
    var bien = false
    try {
        if (salida.absoluteFile.parentFile!!.usableSpace < ESPACIO_MINIMO) throw FalloClip(MotivoClip.SinEspacio)
        val sonido = try {
            sonidoComoSePueda(listOf({ LectorDeSonido(context, cancion) }, { LectorDeAndroid(context, cancion) })) { fuente -> sonidoDelTrozo(fuente, inicioMs * 1000, duraMs * 1000) { avance(it * PARTE_DEL_SONIDO) } }
        } catch (e: CancellationException) { throw e } catch (e: FalloClip) { throw e } catch (e: Exception) { throw FalloClip(MotivoClip.SinLeer, e) }
        val intentos = intentosDeVideo(forma, porPunto)
        bien = conCadaLector(detras?.let { lectoresDe(context, it) }) { lector -> filmarComoSePueda(intentos, { salida.absoluteFile.parentFile!!.usableSpace < ESPACIO_MINIMO / 4 }) { i ->
            salida.delete()
            filmar(i, i === intentos.last(), sonido, salida, dibujar, detras, lector) { avance(PARTE_DEL_SONIDO + it * (1 - PARTE_DEL_SONIDO)) }
        } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FalloClip) {
        throw e
    } catch (e: Exception) {
        val lleno = (salida.absoluteFile.parentFile?.usableSpace ?: Long.MAX_VALUE) < ESPACIO_MINIMO / 4
        throw FalloClip(if (lleno) MotivoClip.SinEspacio else MotivoClip.Otro, e)
    } finally {
        if (!bien) salida.delete()
    }
}

/** Sube y baja el volumen en las puntas para que el corte no suene como un chasquido. */
internal fun suavizarPuntas(muestras: ShortArray, canales: Int, desdeCuadro: Long, totalCuadros: Long, hz: Int) {
    for (c in 0 until muestras.size / canales) {
        val fuerza = fuerzaDelTrozo(desdeCuadro + c, totalCuadros, hz.toLong())
        if (fuerza < 1f) for (k in 0 until canales) muestras[c * canales + k] = (muestras[c * canales + k] * fuerza).toInt().toShort()
    }
}

internal fun <T> sonidoComoSePueda(fuentes: List<() -> FuenteDeSonido>, sacar: (FuenteDeSonido) -> T): T {
    var ultimo: Exception? = null
    for (abrir in fuentes) {
        try { return abrir().use(sacar) } catch (e: CancellationException) { throw e } catch (e: Exception) { ultimo = e }
    }
    throw ultimo ?: IOException("Sin sonido")
}

// Un decodificador que empieza a mitad de canción saca mal los primeros instantes: se le da un poco de antes y se recorta.
private const val CARRERILLA_US = 200_000L

/** Saca el sonido del trozo, ya recortado al cuadro exacto, y lo da por partes con sus canales y su frecuencia. */
private fun recorrerTrozo(fuente: FuenteDeSonido, inicioUs: Long, duraUs: Long, alEsperar: () -> Unit, parte: (ShortArray, Int, Int) -> Unit) {
    val formato = fuente.formato
    fuente.ir((inicioUs - CARRERILLA_US).coerceAtLeast(0))
    val dec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
    try {
        dec.configure(formato, null, null, 0)
        dec.start()
        val info = MediaCodec.BufferInfo()
        val finUs = inicioUs + duraUs
        var ultimoPaso = System.nanoTime()
        var finLectura = false
        while (true) {
            if (!finLectura) dec.dequeueInputBuffer(0).takeIf { it >= 0 }?.let { i ->
                val m = fuente.leer()
                if (m == null) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finLectura = true }
                else { dec.getInputBuffer(i)!!.put(m.bytes); dec.queueInputBuffer(i, 0, m.bytes.size, m.us.coerceAtLeast(0), 0) }
                ultimoPaso = System.nanoTime()
            }
            val i = dec.dequeueOutputBuffer(info, ESPERA_US)
            alEsperar()
            if (i < 0) {
                if ((System.nanoTime() - ultimoPaso) / 1_000_000 > ATASCO_MS) throw IOException("El conversor de sonido no responde")
                continue
            }
            val desde = info.presentationTimeUs
            if (info.size > 0 && desde < finUs) {
                val f = dec.getOutputFormat(i)
                val hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val crudo = dec.getOutputBuffer(i)!!
                crudo.position(info.offset).limit(info.offset + info.size)
                val todas = muestrasDe(crudo, f.entero(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT))
                val hay = todas.size / canales
                val a = ((inicioUs - desde) * hz / 1_000_000).coerceIn(0, hay.toLong()).toInt()
                val b = ((finUs - desde) * hz / 1_000_000).coerceIn(0, hay.toLong()).toInt()
                if (b > a) parte(if (a == 0 && b == hay) todas else todas.copyOfRange(a * canales, b * canales), canales, hz)
            }
            dec.releaseOutputBuffer(i, false)
            ultimoPaso = System.nanoTime()
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || desde >= finUs) return
        }
    } finally {
        dec.release()
    }
}

internal const val BARRAS_DEL_TROZO = 60

/** Va midiendo cuánto suena cada parte del trozo para dibujar su onda. */
internal class MedidorDeOnda(private val duraUs: Long) {
    private val energia = DoubleArray(BARRAS_DEL_TROZO)
    private val cuenta = LongArray(BARRAS_DEL_TROZO)
    private var cuadros = 0L

    fun medir(muestras: ShortArray, canales: Int, hz: Int) {
        val total = (duraUs * hz / 1_000_000).coerceAtLeast(1)
        for (c in 0 until muestras.size / canales) {
            val i = ((cuadros + c) * BARRAS_DEL_TROZO / total).toInt().coerceIn(0, BARRAS_DEL_TROZO - 1)
            for (k in 0 until canales) { val v = muestras[c * canales + k] / 32768.0; energia[i] += v * v }
            cuenta[i] += canales.toLong()
        }
        cuadros += muestras.size / canales
    }

    // En una canción grabada fuerte todo suena casi igual de alto: se estira entre lo más bajo y lo más alto del trozo para que la onda se mueva.
    fun niveles(): FloatArray? {
        val m = FloatArray(BARRAS_DEL_TROZO) { if (cuenta[it] > 0) kotlin.math.sqrt(energia[it] / cuenta[it]).toFloat() else 0f }
        val orden = m.sortedArray()
        val tope = orden[(BARRAS_DEL_TROZO * 0.95f).toInt()]
        if (tope <= 0.0005f) return null
        val suelo = minOf(orden[(BARRAS_DEL_TROZO * 0.05f).toInt()], tope * 0.88f)
        return FloatArray(BARRAS_DEL_TROZO) { if (m[it] <= 0.0005f) 0f else 0.12f + 0.88f * ((m[it] - suelo) / (tope - suelo)).coerceIn(0f, 1f) }
    }
}

/** La onda del trozo para la vista previa; la del video sale de su propio sonido con la misma medida. */
fun ondaDelTrozo(context: Context, uri: Uri, inicioMs: Long, duraMs: Long, sigue: () -> Boolean): FloatArray? = sonidoComoSePueda(listOf({ LectorDeSonido(context, uri) }, { LectorDeAndroid(context, uri) })) { fuente ->
    val medidor = MedidorDeOnda(duraMs * 1000)
    recorrerTrozo(fuente, inicioMs * 1000, duraMs * 1000, { if (!sigue()) throw CancellationException() }, medidor::medir)
    medidor.niveles()
}

private fun sonidoDelTrozo(fuente: FuenteDeSonido, inicioUs: Long, duraUs: Long, avance: (Float) -> Unit): SonidoListo {
    var codificador: MediaCodec? = null
    val medidor = MedidorDeOnda(duraUs)
    try {
        val info = MediaCodec.BufferInfo()
        val listas = ArrayList<Muestra>()
        var salidaAac: MediaFormat? = null
        var hz = 0
        var canales = 0
        var hzSalida = 0
        var cuadros = 0L
        var total = 0L
        var ultimoPaso = System.nanoTime()
        fun paso() { ultimoPaso = System.nanoTime() }
        fun vigilar() { if ((System.nanoTime() - ultimoPaso) / 1_000_000 > ATASCO_MS) throw IOException("El conversor de sonido no responde") }

        fun recoger(aac: MediaCodec): Boolean {
            while (true) {
                val i = aac.dequeueOutputBuffer(info, 0)
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) salidaAac = aac.outputFormat
                else if (i >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val b = aac.getOutputBuffer(i)!!.apply { position(info.offset); limit(info.offset + info.size) }
                        listas += Muestra(ByteArray(info.size).also(b::get), info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    }
                    aac.releaseOutputBuffer(i, false)
                    paso()
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                } else return false
            }
        }

        fun meter(aac: MediaCodec, muestras: ShortArray?) {
            val datos = muestras?.let { m -> ByteBuffer.allocate(m.size * 2).order(ByteOrder.nativeOrder()).also { it.asShortBuffer().put(m) } }
            var pendiente = true
            while (pendiente) {
                recoger(aac)
                val i = aac.dequeueInputBuffer(ESPERA_US)
                if (i < 0) { avance(0.99f.coerceAtMost(cuadros.toFloat() / total.coerceAtLeast(1))); vigilar(); continue }
                val cuando = cuadros * 1_000_000 / hzSalida
                if (datos == null) { aac.queueInputBuffer(i, 0, 0, cuando, MediaCodec.BUFFER_FLAG_END_OF_STREAM); pendiente = false; continue }
                val hueco = aac.getInputBuffer(i)!!
                val porCuadro = canales * 2
                val cuanto = minOf(hueco.remaining() / porCuadro * porCuadro, datos.remaining())
                datos.limit(datos.position() + cuanto)
                hueco.put(datos)
                datos.limit(datos.capacity())
                aac.queueInputBuffer(i, 0, cuanto, cuando, 0)
                cuadros += cuanto / porCuadro
                paso()
                pendiente = datos.hasRemaining()
            }
        }

        val hzFuente = fuente.formato.entero(MediaFormat.KEY_SAMPLE_RATE, 44_100)
        val adelantoUs = RETRASO_AAC * 1_000_000 / (hzFuente / reduccion(hzFuente))
        recorrerTrozo(fuente, inicioUs + adelantoUs, duraUs, { avance((cuadros.toFloat() / total.coerceAtLeast(1)).coerceAtMost(0.99f)) }) { todas, susCanales, suHz ->
            paso()
            val aac = codificador ?: run {
                hz = suHz
                canales = susCanales.coerceAtMost(2)
                hzSalida = hz / reduccion(hz)
                total = duraUs * hzSalida / 1_000_000
                codificadorAac(hzSalida, canales, if (canales == 1) 80_000 else CALIDAD_SONIDO).also { codificador = it }
            }
            if (suHz != hz || susCanales.coerceAtMost(2) != canales) throw IOException("El sonido cambia de formato a mitad del trozo")
            medidor.medir(todas, susCanales, suHz)
            val justas = aDosCanales(todas, susCanales, reduccion(hz))
            suavizarPuntas(justas, canales, cuadros, total, hzSalida)
            meter(aac, justas)
        }
        val aac = codificador ?: throw IOException("El trozo no tiene sonido")
        meter(aac, null)
        while (!recoger(aac)) { vigilar(); Thread.sleep(2) }
        return SonidoListo(salidaAac ?: throw IOException("Sin formato de sonido"), listas, cuadros * 1_000_000 / hzSalida, medidor.niveles())
    } finally {
        codificador?.release()
    }
}

// Los codificadores piden medidas múltiplos de 16; muchos teléfonos baratos no pasan de 480 de ancho con el video de pie.
internal fun tamanos(forma: FormaClip) = listOf(forma.ancho to forma.alto, if (forma == FormaClip.Cuadrado) 480 to 480 else 480 to 848)

/** [parejo]: gasta siempre los mismos datos. Si no, Android 12 y posteriores suben por su cuenta los que se piden y el video pesa el doble. */
internal class IntentoClip(val codec: String, val ancho: Int, val alto: Int, val bits: Int, val parejo: Boolean = false)

// Medido: los videos salen entre un 7 y un 17 % por encima de lo que se le pide al codificador.
private const val DE_MAS = 1.12

/** Lo que pesará más o menos, para decirlo antes de crearlo. */
fun pesoAproximado(forma: FormaClip, duraMs: Long, porPunto: Float = BITS_POR_PUNTO): Long = ((bitsDeVideo(forma.ancho, forma.alto, porPunto) + CALIDAD_SONIDO) / 8 * duraMs / 1000).let { (it * DE_MAS).toLong() }

internal fun bitsDeVideo(ancho: Int, alto: Int, porPunto: Float = BITS_POR_PUNTO) = (ancho * alto * porPunto).toInt().coerceAtLeast(500_000)

private fun intentosDeVideo(forma: FormaClip, porPunto: Float): List<IntentoClip> {
    val todos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { c -> c.isEncoder && c.supportedTypes.any { it.equals(AVC, true) } }
    return tamanos(forma).flatMap { (ancho, alto) ->
        todos.filter { c ->
            runCatching { c.getCapabilitiesForType(AVC).run { videoCapabilities?.isSizeSupported(ancho, alto) == true && MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in colorFormats } }.getOrDefault(false)
        }.flatMap { c ->
            // Se intenta sin preguntar: hay codificadores que dicen que no saben y sí saben. El que falla cae al otro modo.
            listOf(true, false).filter { !it || android.os.Build.VERSION.SDK_INT >= 31 }.map { IntentoClip(c.name, ancho, alto, bitsDeVideo(ancho, alto, porPunto), it) }
        }
    }
}

private typealias AbrirVideo = (Int, () -> Unit) -> CuadrosDeVideo

private fun lectoresDe(context: Context, v: VideoDetras): List<AbrirVideo> {
    val uri = Uri.parse(v.video.quien)
    val lector = MediaExtractor()
    val nombres = try {
        lector.setDataSource(context, uri, null)
        (0 until lector.trackCount).map(lector::getTrackFormat).firstOrNull { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }?.let(::decodificadores).orEmpty()
    } catch (e: Exception) { throw FalloClip(MotivoClip.SinVideo, e) } finally { lector.release() }
    return nombres.map { n -> { textura, alEsperar -> CuadrosDeVideo(context, uri, n, textura, v.inicioMs * 1000, alEsperar) } }
}

/** Si un lector de video del teléfono falla, aunque sea a la mitad, se prueba con el siguiente. Sin video detrás se filma una vez. */
internal fun <T> conCadaLector(lectores: List<T>?, filmar: (T?) -> Boolean): Boolean {
    if (lectores == null) return filmar(null)
    var ultimo: Exception? = null
    for (l in lectores) try { return filmar(l) } catch (e: FalloDeFuente) { ultimo = e }
    throw FalloClip(MotivoClip.SinVideo, ultimo)
}

/** Hay teléfonos que dicen que pueden con un tamaño y fallan al empezar o a la mitad: se sigue con el intento siguiente, más pequeño, sin molestar a la persona. */
internal fun filmarComoSePueda(intentos: List<IntentoClip>, sinEspacio: () -> Boolean, filmar: (IntentoClip) -> Unit): Boolean {
    var ultimo: Exception? = null
    for (i in intentos) {
        try {
            filmar(i)
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: FalloDeFuente) {
            throw e
        } catch (e: Exception) {
            if (sinEspacio()) throw FalloClip(MotivoClip.SinEspacio, e)
            ultimo = e
        }
    }
    throw FalloClip(if (ultimo == null) MotivoClip.SinCodificador else MotivoClip.Otro, ultimo)
}

private fun filmar(intento: IntentoClip, ultimo: Boolean, sonido: SonidoListo, salida: File, dibujar: (Int, Int, Long, FloatArray?) -> DibujoDeVideo, detras: VideoDetras?, abrir: AbrirVideo?, avance: (Float) -> Unit) {
    val ancho = intento.ancho
    val alto = intento.alto
    val dibujo = dibujar(ancho, alto, sonido.duraUs / 1000, sonido.niveles)
    val codec = MediaCodec.createByCodecName(intento.codec)
    var muxer: MediaMuxer? = null
    var entrada: Surface? = null
    var gl: LienzoGl? = null
    var cuadros: CuadrosDeVideo? = null
    try {
        codec.configure(MediaFormat.createVideoFormat(AVC, ancho, alto).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, intento.bits)
            setInteger(MediaFormat.KEY_FRAME_RATE, POR_SEGUNDO)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 5)
            if (intento.parejo) setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
        }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val archivo = MediaMuxer(salida.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
        val superficie = codec.createInputSurface().also { entrada = it }
        codec.start()
        val lienzo = LienzoGl(superficie, ancho, alto).also { gl = it }
        val cuadro = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        val c = Canvas(cuadro)
        val info = MediaCodec.BufferInfo()
        var pistaVideo = -1
        var pistaSonido = -1
        var puesta = 0
        val total = cuadrosDelVideo(sonido.duraUs)
        var escritos = 0

        fun ponerSonido(hastaUs: Long) {
            while (puesta < sonido.muestras.size && sonido.muestras[puesta].us <= hastaUs) {
                val m = sonido.muestras[puesta++]
                archivo.writeSampleData(pistaSonido, ByteBuffer.wrap(m.bytes), MediaCodec.BufferInfo().apply { set(0, m.bytes.size, m.us, m.banderas) })
            }
        }

        fun recoger(hastaElFinal: Boolean) {
            var ultimoPaso = System.nanoTime()
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (hastaElFinal) ESPERA_US else 0)
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    pistaVideo = archivo.addTrack(codec.outputFormat)
                    pistaSonido = archivo.addTrack(sonido.formato)
                    archivo.start()
                } else if (i >= 0) {
                    ultimoPaso = System.nanoTime()
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        ponerSonido(info.presentationTimeUs)
                        archivo.writeSampleData(pistaVideo, codec.getOutputBuffer(i)!!, info)
                        escritos++
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                } else {
                    if (!hastaElFinal) return
                    avance(0.99f)
                    if ((System.nanoTime() - ultimoPaso) / 1_000_000 > ATASCO_MS) throw IOException("El codificador de video no responde")
                }
            }
        }

        var hecho = 0f
        val sitio = detras?.let { d -> d.encuadre.dentro().sitio(d.video.ancho, d.video.alto, ancho.toFloat(), alto.toFloat()) }
        val video = abrir?.invoke(lienzo.texturaVideo) { avance(hecho) }?.also { cuadros = it }
        for (n in 0 until total) {
            hecho = n.toFloat() / total * 0.99f
            avance(n.toFloat() / total * 0.99f)
            recoger(false)
            val ms = n * 1000f / POR_SEGUNDO
            if (detras != null) {
                video!!.irA(detras.inicioMs * 1000 + n * 1_000_000L / POR_SEGUNDO)
                lienzo.ponerVideo(esquinasDelVideo(detras.video.giro, sitio!!, ancho.toFloat(), alto.toFloat(), dibujo.zoomDelFondo(ms)), video.matriz)
                cuadro.eraseColor(0)
            }
            dibujo.pintar(c, ms)
            lienzo.mandar(cuadro, cuandoVaElCuadro(n))
        }
        codec.signalEndOfInputStream()
        recoger(true)
        ponerSonido(Long.MAX_VALUE)
        // Un codificador apurado se salta cuadros sin avisar y el video va a tirones: se repite más pequeño.
        if (!ultimo && escritos < total) throw IOException("Faltan ${total - escritos} cuadros de $total")
        // Aquí se escribe el índice del archivo: si falla (por ejemplo, sin espacio), el MP4 no sirve y hay que saberlo.
        archivo.stop()
        avance(1f)
    } finally {
        cuadros?.soltar()
        runCatching { gl?.soltar() }
        runCatching { codec.release() }
        runCatching { entrada?.release() }
        runCatching { muxer?.release() }
    }
}
