package org.arviko.music.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.LruCache
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.arviko.music.player.Biquad
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

// Onda real de la canción: cuántos picos tiene cada tramo. Se calcula una vez y se guarda, porque decodificar cuesta batería.
object Waveform {
    const val BUCKETS = 96
    private val memory = LruCache<Long, FloatArray>(40)

    suspend fun load(context: Context, song: Song): FloatArray? {
        memory.get(song.id)?.let { return it }
        val file = File(context.cacheDir, "wave2/${song.id}.bin")
        return withContext(Dispatchers.Default) {
            val peaks = readPeaks(file) ?: analyze(context, song.id, song.uri, song.durationMs)?.peaks
            peaks?.also { memory.put(song.id, it) }
        }
    }

    // Volumen medido de la canción en LUFS, para igualarla con las demás. Va junto a la onda para decodificar una sola vez.
    suspend fun loudness(context: Context, id: Long, uri: Uri, durationMs: Long): Float? = withContext(Dispatchers.Default) {
        readLoudness(File(context.cacheDir, "wave2/$id.lvl")) ?: analyze(context, id, uri, durationMs)?.loudness
    }

    private class Analysis(val peaks: FloatArray, val loudness: Float?)

    // Decodificar dos canciones a la vez ahoga a un teléfono barato; se hacen en fila.
    private val decoding = Mutex()

    private fun readPeaks(file: File) = runCatching { file.readBytes().takeIf { it.size == BUCKETS } }.getOrNull()
        ?.let { b -> FloatArray(BUCKETS) { (b[it].toInt() and 0xFF) / 255f } }

    private fun readLoudness(file: File) = runCatching { file.readText().toFloat() }.getOrNull()

    private suspend fun analyze(context: Context, id: Long, uri: Uri, durationMs: Long): Analysis? = decoding.withLock {
        val wave = File(context.cacheDir, "wave2/$id.bin")
        val lvl = File(context.cacheDir, "wave2/$id.lvl")
        val peaks = readPeaks(wave)
        val loud = readLoudness(lvl)
        if (peaks != null && loud != null) return@withLock Analysis(peaks, loud)
        compute(context, uri, durationMs)?.also { a ->
            runCatching {
                wave.parentFile?.mkdirs()
                wave.writeBytes(ByteArray(BUCKETS) { (a.peaks[it] * 255).toInt().coerceIn(0, 255).toByte() })
                a.loudness?.let { lvl.writeText(it.toString()) }
            }
        }
    }

    private fun compute(context: Context, uri: Uri, durationMs: Long): Analysis? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else durationMs * 1000
            if (durationUs <= 0) return null
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val energy = DoubleArray(BUCKETS)
            val counts = LongArray(BUCKETS)
            var channels = 2
            var shelf = Biquad.kShelf(44100.0)
            var highPass = Biquad.kHighPass(44100.0)
            var kState = DoubleArray(channels * 8)
            // El decodificador puede entregar otra frecuencia o canales que el archivo (AAC con SBR, por ejemplo); manda lo que sale.
            fun setOutput(f: MediaFormat) {
                if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                val rate = (if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100).toDouble()
                shelf = Biquad.kShelf(rate); highPass = Biquad.kHighPass(rate); kState = DoubleArray(channels * 8)
            }
            setOutput(format)
            val kEnergy = DoubleArray(BUCKETS)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idle = 0
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5000)
                if (o >= 0) {
                    idle = 0
                    val raw = codec.getOutputBuffer(o)
                    if (raw != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        raw.position(info.offset).limit(info.offset + info.size)
                        val pcm = raw.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var sum = 0.0
                        var kSum = 0.0
                        var n = 0L
                        var ch = 0
                        while (pcm.hasRemaining()) {
                            val v = pcm.get() / 32768.0
                            sum += v * v
                            val k = highPass.run(shelf.run(v, kState, ch * 8), kState, ch * 8 + 4)
                            kSum += k * k
                            n++
                            if (++ch == channels) ch = 0
                        }
                        val bucket = (info.presentationTimeUs * BUCKETS / durationUs).toInt().coerceIn(0, BUCKETS - 1)
                        energy[bucket] += sum
                        kEnergy[bucket] += kSum
                        counts[bucket] += n
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    setOutput(codec.outputFormat)
                } else if (o == MediaCodec.INFO_TRY_AGAIN_LATER && ++idle > 400) {
                    return null
                }
            }
            // Con el pico máximo casi todo sale al tope en música masterizada fuerte; la energía (RMS) sí sube y baja con la canción.
            val rms = FloatArray(BUCKETS) { if (counts[it] > 0) sqrt(energy[it] / counts[it]).toFloat() else 0f }
            val top = rms.sortedArray()[(BUCKETS * 0.97f).toInt().coerceAtMost(BUCKETS - 1)]
            if (top <= 0f) return null
            val peaks = FloatArray(BUCKETS) { Math.pow((rms[it] / top).coerceIn(0f, 1f).toDouble(), 1.6).toFloat() }
            return Analysis(peaks, gatedLoudness(kEnergy, counts, channels))
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    // Como LUFS: se ignoran los tramos casi mudos y los que quedan 10 dB por debajo de la media, así un intro silencioso no engaña.
    internal fun gatedLoudness(kEnergy: DoubleArray, counts: LongArray, channels: Int): Float? {
        fun lufs(e: Double, n: Long) = -0.691 + 10 * log10(e / n * channels)
        val blocks = kEnergy.indices.filter { counts[it] > 0 && kEnergy[it] > 0 && lufs(kEnergy[it], counts[it]) > -70 }
        if (blocks.isEmpty()) return null
        val gate = lufs(blocks.sumOf { kEnergy[it] }, blocks.sumOf { counts[it] }) - 10
        val kept = blocks.filter { lufs(kEnergy[it], counts[it]) > gate }.ifEmpty { blocks }
        return lufs(kept.sumOf { kEnergy[it] }, kept.sumOf { counts[it] }).toFloat()
    }
}
