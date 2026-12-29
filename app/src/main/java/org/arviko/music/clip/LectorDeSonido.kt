package org.arviko.music.clip

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp3.Mp3Extractor
import java.io.Closeable
import java.io.IOException

private const val MAX_MP3_ENTERO = 40L * 1024 * 1024

/**
 * La tabla de saltos de un MP3 es aproximada: tras un salto, el sonido y su minuto no coinciden, y la letra se adelanta o se atrasa.
 * El modo de índice de la biblioteca no lo arregla, porque solo se usa si el archivo no trae ninguna tabla. Aquí se lee desde el principio
 * contando cuadros. Lo que viene de internet y los archivos muy grandes siguen con la tabla: leerlos enteros tardaría.
 */
internal fun lectoresExactos(): ExtractorsFactory = object : ExtractorsFactory {
    private val base = org.arviko.music.telegram.lectoresDeAudio()
    override fun createExtractors(): Array<Extractor> = base.createExtractors()
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).also { l -> if (uri.scheme == "content" || uri.scheme == "file") for (i in l.indices) if (l[i] is Mp3Extractor) l[i] = Mp3Exacto(l[i]) }
}

private class Mp3Exacto(private val dentro: Extractor) : Extractor {
    private var largo = C.LENGTH_UNSET.toLong()

    override fun sniff(input: ExtractorInput) = dentro.sniff(input)

    override fun init(output: ExtractorOutput) = dentro.init(object : ExtractorOutput {
        override fun track(id: Int, type: Int) = output.track(id, type)
        override fun endTracks() = output.endTracks()
        override fun seekMap(seekMap: SeekMap) = output.seekMap(if (largo in 1..MAX_MP3_ENTERO) DesdeElPrincipio(seekMap.durationUs) else seekMap)
    })

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int { largo = input.length; return dentro.read(input, seekPosition) }
    override fun seek(position: Long, timeUs: Long) = dentro.seek(position, timeUs)
    override fun release() = dentro.release()
}

private class DesdeElPrincipio(private val dura: Long) : SeekMap {
    override fun isSeekable() = true
    override fun getDurationUs() = dura
    override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint.START)
}

internal interface FuenteDeSonido : Closeable {
    val formato: MediaFormat
    fun ir(us: Long)
    fun leer(): Muestra?
}

/** Lee la canción con los mismos lectores que la hacen sonar. El de Android calcula distinto los saltos y el video no empezaría donde se oyó. */
internal class LectorDeSonido(context: Context, private val uri: Uri) : FuenteDeSonido {
    private val datos = DefaultDataSource(context, false)
    private val lector: Extractor
    private lateinit var entrada: DefaultExtractorInput
    private val pista = PistaLeida()
    private var mapa: SeekMap? = null
    private var desdeUs = 0L
    private val sitio = PositionHolder()
    override val formato: MediaFormat

    init {
        try {
            abrir(0)
            lector = lectoresExactos().createExtractors(uri, emptyMap()).firstOrNull { e ->
                try { e.sniff(entrada) } catch (_: java.io.EOFException) { false } finally { entrada.resetPeekPosition() }
            } ?: throw IOException("Formato desconocido")
            var hay = false
            lector.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = if (type == C.TRACK_TYPE_AUDIO && !hay) pista.also { hay = true } else DiscardingTrackOutput()
                override fun endTracks() {}
                override fun seekMap(seekMap: SeekMap) { mapa = seekMap }
            })
            while (pista.formato == null || mapa == null) if (!avanzar()) throw IOException("Sin sonido")
            formato = paraDecodificar(pista.formato!!)
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    /** Lo que dice el archivo que dura, o null si no lo dice. */
    val duraMs: Long? get() = mapa?.durationUs?.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it / 1000 }

    private fun abrir(desde: Long) {
        datos.close()
        val largo = datos.open(DataSpec.Builder().setUri(uri).setPosition(desde).build())
        entrada = DefaultExtractorInput(datos, desde, if (largo == C.LENGTH_UNSET.toLong()) largo else desde + largo)
    }

    private fun avanzar(): Boolean = when (lector.read(entrada, sitio)) {
        Extractor.RESULT_SEEK -> { abrir(sitio.position); true }
        Extractor.RESULT_END_OF_INPUT -> false
        else -> true
    }

    override fun ir(us: Long) {
        val desde = mapa!!.getSeekPoints(us).first.position
        pista.vaciar()
        desdeUs = us
        lector.seek(desde, us)
        abrir(desde)
    }

    override fun leer(): Muestra? {
        while (true) {
            while (pista.listas.isEmpty()) if (!avanzar()) return null
            pista.listas.removeFirst().let { if (it.us >= desdeUs) return it }
        }
    }

    override fun close() { datos.close() }

    // Sin el retardo del codificador: con él, algunos decodificadores recortan el principio de lo que reciben aunque sea la mitad de la canción.
    private fun paraDecodificar(f: Format) = MediaFormat.createAudioFormat(f.sampleMimeType ?: throw IOException("Sin tipo"), f.sampleRate, f.channelCount).apply {
        MediaFormatUtil.setCsdBuffers(this, f.initializationData)
        MediaFormatUtil.maybeSetInteger(this, MediaFormat.KEY_MAX_INPUT_SIZE, f.maxInputSize)
        if (f.sampleMimeType == MimeTypes.AUDIO_RAW) MediaFormatUtil.maybeSetInteger(this, MediaFormat.KEY_PCM_ENCODING, f.pcmEncoding)
    }
}

private class PistaLeida : TrackOutput {
    var formato: Format? = null
        private set
    val listas = ArrayDeque<Muestra>()
    private var guardado = ByteArray(16_384)
    private var usados = 0

    fun vaciar() { listas.clear(); usados = 0 }

    private fun hueco(cuanto: Int) { if (usados + cuanto > guardado.size) guardado = guardado.copyOf(maxOf(guardado.size * 2, usados + cuanto)) }

    override fun format(format: Format) { formato = format }

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
        hueco(length)
        val n = input.read(guardado, usados, length)
        if (n == C.RESULT_END_OF_INPUT) { if (allowEndOfInput) return n else throw java.io.EOFException() }
        usados += n
        return n
    }

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        hueco(length)
        data.readBytes(guardado, usados, length)
        usados += length
    }

    // «offset» son los bytes ya recibidos que son de la muestra siguiente.
    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        val fin = usados - offset
        listas += Muestra(guardado.copyOfRange(fin - size, fin), timeUs, flags)
        guardado.copyInto(guardado, 0, fin, usados)
        usados = offset
    }
}

internal fun duracionDe(context: Context, uri: Uri): Long? = runCatching { LectorDeSonido(context, uri).use { it.duraMs } }.getOrNull()
    ?: runCatching { LectorDeAndroid(context, uri).use { f -> f.formato.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }?.let { it.getLong(MediaFormat.KEY_DURATION) / 1000 } } }.getOrNull()?.takeIf { it > 0 }

/** El de Android, por si el teléfono sabe leer algo que el otro no. */
internal class LectorDeAndroid(context: Context, uri: Uri) : FuenteDeSonido {
    private val lector = MediaExtractor()
    override val formato: MediaFormat

    init {
        try {
            lector.setDataSource(context, uri, null)
            val pista = (0 until lector.trackCount).firstOrNull { lector.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw IOException("Sin sonido")
            lector.selectTrack(pista)
            formato = lector.getTrackFormat(pista)
        } catch (e: Throwable) {
            lector.release()
            throw e
        }
    }

    private var hueco = java.nio.ByteBuffer.allocateDirect(262_144)

    override fun ir(us: Long) = lector.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

    override fun leer(): Muestra? {
        if (android.os.Build.VERSION.SDK_INT >= 28 && lector.sampleSize > hueco.capacity()) hueco = java.nio.ByteBuffer.allocateDirect(lector.sampleSize.toInt())
        hueco.clear()
        val n = lector.readSampleData(hueco, 0)
        if (n < 0) return null
        val us = lector.sampleTime
        lector.advance()
        return Muestra(ByteArray(n).also { hueco.position(0); hueco.get(it) }, us, 0)
    }

    override fun close() = lector.release()
}
