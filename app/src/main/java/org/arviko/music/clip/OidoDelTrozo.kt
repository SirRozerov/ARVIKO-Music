package org.arviko.music.clip

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import java.nio.ByteBuffer

// Lo justo para que el volumen baje antes de saltar: cortar en seco suena como un chasquido.
private const val ANTES_DE_SALTAR_MS = 45L
private const val ENTRE_SALTOS_MS = 350L

/** El volumen entra y sale en 0,3 segundos, igual en lo que se oye al elegir y en el video. */
internal fun fuerzaDelTrozo(van: Long, total: Long, porSegundo: Long): Float = (minOf(van, total - van).toFloat() / (porSegundo * 3 / 10)).coerceIn(0f, 1f)

/** Cuánto falta para poder saltar: arrastrando sin parar no se queda mudo, salta cada poco. */
internal fun esperaDelSalto(ahora: Long, empezoAMoverse: Long, ultimoSalto: Long): Long = (maxOf(empezoAMoverse + ANTES_DE_SALTAR_MS, ultimoSalto + ENTRE_SALTOS_MS) - ahora).coerceAtLeast(0)

/** Suaviza las puntas dentro del propio sonido. Con el volumen del reproductor llegaría tarde lo que tarda el altavoz y se perdería el principio del trozo. */
internal class PuntasSuaves : BaseAudioProcessor() {
    @Volatile var duraMs = 1L
    private var van = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val hz = inputAudioFormat.sampleRate.toLong(); val canales = inputAudioFormat.channelCount
        val total = duraMs * hz / 1000
        val sale = replaceOutputBuffer(inputBuffer.remaining())
        while (inputBuffer.hasRemaining()) {
            val fuerza = fuerzaDelTrozo(van++, total, hz)
            repeat(canales) { sale.putShort((inputBuffer.getShort() * fuerza).toInt().toShort()) }
        }
        sale.flip()
    }

    // Cada salto vacía lo pendiente y siempre es al principio del trozo.
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) { van = 0 }
}

private class SalidaConPuntas(context: Context, private val puntas: PuntasSuaves) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(puntas)).build()
}

/** Hace sonar en bucle el trozo elegido, aparte del reproductor de la app: ni la cola, ni las estadísticas, ni las monedas se enteran. */
class OidoDelTrozo(context: Context, uri: Uri, private val alCortarse: () -> Unit) {
    var suena by mutableStateOf(false)
        private set
    var fallo by mutableStateOf(false)
        private set

    private var desde = -1L
    private var dura = 1L
    private var empezoAMoverse = -1L
    private var ultimoSalto = -ENTRE_SALTOS_MS
    private var volumen = 0f

    private val fuente = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context), lectoresExactos()).createMediaSource(MediaItem.fromUri(uri))
    private val puntas = PuntasSuaves()
    private val exo = ExoPlayer.Builder(context, SalidaConPuntas(context, puntas))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        // Guarda lo ya oído: así la vuelta al principio del trozo no tiene que leer otra vez el archivo.
        .setLoadControl(DefaultLoadControl.Builder().setBackBuffer(MAX_TROZO_MS.toInt() + 5_000, false).build())
        .build().apply {
            volume = 0f
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { suena = isPlaying }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)) alCortarse()
                }
                override fun onPlayerError(error: PlaybackException) { fallo = true }
            })
        }

    val estaEn: Long get() = desde

    /** Cuánto lleva del trozo. */
    fun posicion(): Long = if (desde < 0 || empezoAMoverse >= 0) 0 else (exo.currentPosition - desde).coerceIn(0, dura)

    fun durar(ms: Long) { dura = ms.coerceAtLeast(1); puntas.duraMs = dura }

    /** Calla y dice cuánto esperar antes de [saltar]. */
    fun prepararSalto(): Long {
        if (desde < 0) return 0
        val ahora = SystemClock.elapsedRealtime()
        if (empezoAMoverse < 0) empezoAMoverse = ahora
        ponerVolumen(0f)
        return esperaDelSalto(ahora, empezoAMoverse, ultimoSalto)
    }

    fun saltar(a: Long) {
        ultimoSalto = SystemClock.elapsedRealtime()
        empezoAMoverse = -1
        if (desde < 0) { exo.setMediaSource(fuente, a); exo.prepare() } else exo.seekTo(a)
        desde = a
        ponerVolumen(1f)
    }

    fun seguir() { exo.play() }
    fun pausar() { exo.pause() }

    /** Se llama muchas veces por segundo mientras suena. */
    fun paso() {
        if (desde < 0 || empezoAMoverse >= 0) return
        val van = exo.currentPosition - desde
        if (van >= dura || exo.playbackState == Player.STATE_ENDED) exo.seekTo(desde)
    }

    private fun ponerVolumen(v: Float) { if (v != volumen) { volumen = v; exo.volume = v } }

    fun soltar() { exo.release() }
}
