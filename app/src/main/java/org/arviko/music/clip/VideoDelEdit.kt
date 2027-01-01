package org.arviko.music.clip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import org.arviko.music.video.entero

class VideoNoValido(texto: String) : Exception(texto)

private const val ESPERA_US = 5_000L
private const val ATASCO_MS = 15_000L
private const val MAS_CORTO_MS = 1_000L

private fun MediaExtractor.ponerVideo(): MediaFormat? {
    val i = (0 until trackCount).firstOrNull { getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") } ?: return null
    selectTrack(i)
    return getTrackFormat(i)
}

/** Mira cómo es el video sin copiarlo ni cambiarlo. */
fun leerVideoDelEdit(context: Context, uri: Uri): VideoDelEdit {
    val lector = MediaExtractor()
    try {
        val f = try { lector.setDataSource(context, uri, null); lector.ponerVideo() } catch (e: Exception) { null } ?: throw VideoNoValido("No pude abrir ese video. Prueba con otro.")
        if (decodificadores(f).isEmpty()) throw VideoNoValido(MotivoClip.SinVideo.texto)
        val giro = ((f.entero(MediaFormat.KEY_ROTATION, 0) % 360) + 360) % 360
        // Hay videos con puntos que no son cuadrados: sin esto saldrían aplastados.
        val puntoAncho = f.entero("sar-width", 1).coerceAtLeast(1); val puntoAlto = f.entero("sar-height", 1).coerceAtLeast(1)
        val w = (f.getInteger(MediaFormat.KEY_WIDTH).toLong() * puntoAncho / puntoAlto).toInt(); val h = f.getInteger(MediaFormat.KEY_HEIGHT)
        if (w <= 0 || h <= 0) throw VideoNoValido("No pude abrir ese video. Prueba con otro.")
        val dura = (if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0).takeIf { it > 0 } ?: duracionDe(context, uri) ?: 0
        if (dura < MAS_CORTO_MS) throw VideoNoValido("Ese video es demasiado corto. Prueba con otro.")
        return if (giro % 180 == 0) VideoDelEdit(uri.toString(), w, h, giro, dura) else VideoDelEdit(uri.toString(), h, w, giro, dura)
    } finally {
        lector.release()
    }
}

/** Los que pueden con ese video, con el que elige Android delante. */
internal fun decodificadores(f: MediaFormat): List<String> {
    val mime = f.getString(MediaFormat.KEY_MIME) ?: return emptyList()
    val lista = MediaCodecList(MediaCodecList.ALL_CODECS)
    // Con los cuadros por segundo puestos, algunos teléfonos dicen que no a videos que sí abren.
    val preferido = runCatching { lista.findDecoderForFormat(MediaFormat.createVideoFormat(mime, f.getInteger(MediaFormat.KEY_WIDTH), f.getInteger(MediaFormat.KEY_HEIGHT))) }.getOrNull()
    val todos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { c -> !c.isEncoder && c.supportedTypes.any { it.equals(mime, true) } }.map { it.name }
    return (listOfNotNull(preferido) + todos).distinct()
}

/** Unos cuantos cuadros repartidos por el video, para elegir el trozo mirándolo. */
fun tiraDelVideo(context: Context, v: VideoDelEdit, cuantos: Int, altoPx: Int, sigue: () -> Boolean, sale: (Int, Bitmap) -> Unit) = conCuadros(context, v) { r ->
    for (i in 0 until cuantos) {
        if (!sigue()) return@conCuadros
        cuadro(r, v, v.duraMs * (2 * i + 1) / (2 * cuantos), altoPx)?.let { sale(i, it) }
    }
}

internal fun cuadroDelVideo(context: Context, v: VideoDelEdit, ms: Long, altoPx: Int): Bitmap? { var b: Bitmap? = null; conCuadros(context, v) { b = cuadro(it, v, ms, altoPx) }; return b }

private fun conCuadros(context: Context, v: VideoDelEdit, que: (MediaMetadataRetriever) -> Unit) {
    val r = MediaMetadataRetriever()
    try { r.setDataSource(context, Uri.parse(v.quien)); que(r) } catch (e: Exception) { if (e is CancellationException) throw e } catch (e: OutOfMemoryError) { } finally { runCatching { r.release() } }
}

private fun cuadro(r: MediaMetadataRetriever, v: VideoDelEdit, ms: Long, altoPx: Int): Bitmap? {
    val alto = minOf(altoPx, v.alto).coerceAtLeast(2); val ancho = (alto.toLong() * v.ancho / v.alto).toInt().coerceAtLeast(2)
    if (Build.VERSION.SDK_INT >= 27) return r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, ancho, alto)
    val grande = r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
    return Bitmap.createScaledBitmap(grande, ancho, alto, true).also { if (it !== grande) grande.recycle() }
}

/** Pone cada cuadro del video cuando toca: el último que ya empezó. Así da igual que vaya a 24, a 60 o a velocidad variable. */
internal class SeguidorDeCuadros {
    private var espera: Long? = null
    private var hay = false
    private var fin = false

    /** [siguiente] da el tiempo del cuadro que viene, o nada si se acabó. Falso si no hay ningún cuadro que enseñar. */
    fun hasta(us: Long, siguiente: () -> Long?, poner: (Long) -> Unit): Boolean {
        while (!fin) {
            val e = espera ?: siguiente().also { espera = it }
            if (e == null) { fin = true; break }
            if (hay && e > us) break
            poner(e)
            hay = true
            espera = null
        }
        return hay
    }
}

/** Qué punto del video va en cada esquina del cuadro: abajo-izquierda, abajo-derecha, arriba-izquierda y arriba-derecha, con el origen abajo como lo pide GL. [sitio] es donde cae el video ya derecho. */
internal fun esquinasDelVideo(giro: Int, sitio: FloatArray, ancho: Float, alto: Float, zoom: Float): FloatArray {
    val sale = FloatArray(8)
    for ((n, e) in listOf(0f to 1f, 1f to 1f, 0f to 0f, 1f to 0f).withIndex()) {
        val x = ancho / 2 + (e.first - 0.5f) * ancho / zoom; val y = alto / 2 + (e.second - 0.5f) * alto / zoom
        val u = (x - sitio[0]) / (sitio[2] - sitio[0]); val v = (y - sitio[1]) / (sitio[3] - sitio[1])
        val (s, t) = when (giro) { 90 -> v to 1 - u; 180 -> 1 - u to 1 - v; 270 -> 1 - v to u; else -> u to v }
        sale[2 * n] = s; sale[2 * n + 1] = 1 - t
    }
    return sale
}

/** Lo mismo para la vista previa: en qué punto de la pantalla caen tres esquinas del archivo, arriba-izquierda, arriba-derecha y abajo-izquierda. */
internal fun destinoDelVideo(giro: Int, sitio: FloatArray): FloatArray {
    val (izquierda, arriba, derecha, abajo) = sitio
    return when (giro) {
        90 -> floatArrayOf(derecha, arriba, derecha, abajo, izquierda, arriba)
        180 -> floatArrayOf(derecha, abajo, izquierda, abajo, derecha, arriba)
        270 -> floatArrayOf(izquierda, abajo, izquierda, arriba, derecha, abajo)
        else -> floatArrayOf(izquierda, arriba, derecha, arriba, izquierda, abajo)
    }
}

internal class FalloDeFuente(causa: Exception) : IOException(causa.message, causa)

/** Va sacando los cuadros del video a una textura. Se usa y se suelta en el hilo que tiene el lienzo. */
internal class CuadrosDeVideo(context: Context, uri: Uri, codec: String, textura: Int, inicioUs: Long, private val alEsperar: () -> Unit) {
    private val lector = MediaExtractor()
    private var dec: MediaCodec? = null
    private val hilo = HandlerThread("cuadros-del-video").apply { start() }
    private val llegaron = Semaphore(0)
    private val superficie = SurfaceTexture(textura)
    private val salida = Surface(superficie)
    private val seguidor = SeguidorDeCuadros()
    private val info = MediaCodec.BufferInfo()
    private var finLectura = false
    private var finSalida = false
    private var enMano = -1
    val matriz = FloatArray(16)

    init {
        superficie.setOnFrameAvailableListener({ llegaron.release() }, Handler(hilo.looper))
        try {
            intentar {
                lector.setDataSource(context, uri, null)
                val f = lector.ponerVideo() ?: throw IOException("Sin video")
                // El giro lo hace el lienzo: unos teléfonos lo aplicarían aquí y otros no.
                f.setInteger(MediaFormat.KEY_ROTATION, 0)
                if (Build.VERSION.SDK_INT >= 31 && f.entero(MediaFormat.KEY_COLOR_TRANSFER, 0).let { it == MediaFormat.COLOR_TRANSFER_HLG || it == MediaFormat.COLOR_TRANSFER_ST2084 })
                    f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                lector.seekTo(inicioUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                dec = MediaCodec.createByCodecName(codec).also { it.configure(f, salida, null, 0); it.start() }
            }
        } catch (e: Exception) { soltar(); throw e }
    }

    private fun <T> intentar(que: () -> T): T = try { que() } catch (e: CancellationException) { throw e } catch (e: Exception) { throw FalloDeFuente(e) }

    /** Deja en la textura el cuadro que se ve en ese momento del video. */
    fun irA(us: Long) = intentar {
        if (!seguidor.hasta(us, ::siguiente) { poner() }) throw IOException("El video no dio ningún cuadro")
    }

    private fun siguiente(): Long? {
        val d = dec!!
        var ultimoPaso = System.nanoTime()
        while (!finSalida) {
            alEsperar()
            if (!finLectura) d.dequeueInputBuffer(0).takeIf { it >= 0 }?.let { i ->
                val n = lector.readSampleData(d.getInputBuffer(i)!!, 0)
                if (n < 0) { d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finLectura = true }
                else { d.queueInputBuffer(i, 0, n, lector.sampleTime, 0); lector.advance() }
                ultimoPaso = System.nanoTime()
            }
            val i = d.dequeueOutputBuffer(info, ESPERA_US)
            if (i < 0) { if ((System.nanoTime() - ultimoPaso) / 1_000_000 > ATASCO_MS) throw IOException("El video no avanza"); continue }
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finSalida = true
            if (info.size > 0) { enMano = i; return info.presentationTimeUs }
            d.releaseOutputBuffer(i, false)
            ultimoPaso = System.nanoTime()
        }
        return null
    }

    private fun poner() {
        dec!!.releaseOutputBuffer(enMano, true)
        enMano = -1
        var esperado = 0L
        while (!llegaron.tryAcquire(50, TimeUnit.MILLISECONDS)) { alEsperar(); esperado += 50; if (esperado > ATASCO_MS) throw IOException("El cuadro no llega") }
        superficie.updateTexImage()
        superficie.getTransformMatrix(matriz)
    }

    fun soltar() {
        runCatching { dec?.release() }
        runCatching { salida.release() }
        runCatching { superficie.release() }
        runCatching { lector.release() }
        hilo.quitSafely()
    }
}
