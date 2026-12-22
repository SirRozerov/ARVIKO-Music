package org.arviko.music.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.extractor.mp3.Mp3InfoReplayGain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.arviko.music.data.Settings
import org.arviko.music.data.Waveform
import kotlin.math.abs
import kotlin.math.pow

// Todo lo que cambia el volumen pasa por aquí: igualar canciones, fundidos entre pistas y al pausar.
// Se usa el volumen del reproductor porque va al ritmo de lo que se oye; el ecualizador va unos instantes adelantado.
class SoundEngine(private val context: Context, private val exo: ExoPlayer, private val eq: EqProcessor) : ForwardingPlayer(exo) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val reproductor: Player get() = exo

    private var normalize = true
    private var fadeMs = 0L
    private var fadePause = true

    private var trackGain = 1f
    private var targetGain = 1f
    private var pauseMul = 1f
    private var cameByItself = false
    private val measured = HashMap<Long, Float>()
    private var analysis: Job? = null
    private var prefetch: Job? = null

    private val tick = Runnable { update() }
    private var ramp: Runnable? = null
    private var haciaSilencio = false

    init {
        exo.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                cameByItself = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TRACKS_CHANGED)) resolveGain(events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION))
                if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_TIMELINE_CHANGED)) update()
            }
        })
        scope.launch {
            combine(Settings.eqPreset, Settings.eqCustom) { p, c -> Eq.gains(p, c) }.collect { eq.gainsDb = it }
        }
        scope.launch { Settings.normalize.collect { normalize = it; resolveGain(true) } }
        scope.launch { Settings.fadeSeconds.collect { fadeMs = it * 1000L; update() } }
        scope.launch { Settings.fadePause.collect { fadePause = it } }
        scope.launch { Settings.skipSilence.collect { exo.skipSilenceEnabled = it } }
    }

    // Mientras baja el volumen al pausar, ExoPlayer aún suena: si los botones lo leyeran, un segundo toque rápido pediría otra pausa en vez de seguir.
    private var pausando = false
    private val oyentes = java.util.concurrent.CopyOnWriteArraySet<Player.Listener>()

    override fun addListener(listener: Player.Listener) { super.addListener(listener); oyentes += listener }
    override fun removeListener(listener: Player.Listener) { super.removeListener(listener); oyentes -= listener }
    override fun getPlayWhenReady() = !pausando && super.getPlayWhenReady()
    override fun isPlaying() = !pausando && super.isPlaying()
    override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) play() else pause()

    private fun marcarPausando(si: Boolean) {
        if (pausando == si) return
        pausando = si
        if (!exo.playWhenReady) return
        val eventos = Player.Events(FlagSet.Builder().addAll(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED).build())
        oyentes.forEach {
            it.onPlayWhenReadyChanged(!si, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            it.onIsPlayingChanged(isPlaying)
            it.onEvents(this, eventos)
        }
    }

    override fun play() {
        val wasPaused = !exo.playWhenReady || ramp != null
        cancelRamp()
        if (fadePause && wasPaused) {
            if (!exo.playWhenReady) pauseMul = 0f
            apply()
            super.play()
            rampPause(1f) {}
        } else {
            pauseMul = 1f
            apply()
            super.play()
        }
        marcarPausando(false)
    }

    override fun pause() {
        if (!fadePause || !exo.isPlaying) {
            cancelRamp()
            pauseMul = 1f
            super.pause()
            marcarPausando(false)
            apply()
            return
        }
        if (ramp != null && haciaSilencio) return
        cancelRamp()
        rampPause(0f) {
            super.pause()
            marcarPausando(false)
            pauseMul = 1f
            apply()
        }
        marcarPausando(true)
    }

    fun shutdown() {
        cancelRamp()
        handler.removeCallbacks(tick)
        scope.cancel()
    }

    private fun cancelRamp() {
        ramp?.let(handler::removeCallbacks)
        ramp = null
    }

    private fun rampPause(to: Float, done: () -> Unit) {
        haciaSilencio = to == 0f
        val from = pauseMul
        val start = android.os.SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val t = ((android.os.SystemClock.uptimeMillis() - start) / PAUSE_FADE_MS.toFloat()).coerceIn(0f, 1f)
                pauseMul = from + (to - from) * t
                apply()
                if (t < 1f) handler.postDelayed(this, 16) else { ramp = null; done() }
            }
        }
        ramp = step
        handler.post(step)
    }

    private fun resolveGain(newItem: Boolean) {
        val item = exo.currentMediaItem
        val id = item?.mediaId?.toLongOrNull()
        val tag = replayGainDb(exo.currentTracks)
        val loud = id?.let { measured[it] }
        val target = when {
            !normalize || item == null -> 1f
            tag != null -> dbToGain(tag + (TARGET_LUFS - REPLAYGAIN_LUFS))
            loud != null -> dbToGain(TARGET_LUFS - loud)
            else -> null
        }
        if (target != null) {
            targetGain = target
            if (newItem) trackGain = target
        } else if (newItem) {
            analysis?.cancel()
            analysis = measure(item!!) { resolveGain(false) }
        }
        if (normalize) prefetchNext()
        update()
    }

    private fun prefetchNext() {
        val next = exo.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET } ?: return
        val item = exo.getMediaItemAt(next)
        val id = item.mediaId.toLongOrNull() ?: return
        if (id < 0 || id in measured || prefetch?.isActive == true) return
        prefetch = measure(item) {}
    }

    private fun measure(item: MediaItem, then: () -> Unit): Job? {
        // Medir una de Telegram obligaría a bajarla entera.
        val id = item.mediaId.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val uri = item.localConfiguration?.uri ?: return null
        val durationMs = item.mediaMetadata.durationMs ?: 0L
        return scope.launch {
            val lufs = runCatching { Waveform.loudness(context, id, uri, durationMs) }.getOrNull() ?: return@launch
            measured[id] = lufs
            then()
        }
    }

    // Se recalcula el volumen solo cuando hace falta: muy seguido durante un fundido, y si no, se espera hasta el siguiente.
    private fun update() {
        handler.removeCallbacks(tick)
        if (abs(trackGain - targetGain) > 0.001f) {
            trackGain += (targetGain - trackGain).coerceIn(-GAIN_STEP, GAIN_STEP)
        }
        apply()
        if (!exo.isPlaying) return
        val settling = abs(trackGain - targetGain) > 0.001f
        val pos = exo.currentPosition
        val dur = exo.duration
        val fadeIn = if (fadeMs > 0 && cameByItself) fadeMs / 2 - pos else -1
        val fadeOutStart = if (fadeMs > 0 && dur > 0 && exo.hasNextMediaItem()) dur - fadeMs - pos else Long.MAX_VALUE
        val delay = when {
            settling || fadeIn > 0 || fadeOutStart <= 0 -> 40L
            fadeOutStart < Long.MAX_VALUE -> fadeOutStart.coerceIn(40L, 10_000L)
            else -> return
        }
        handler.postDelayed(tick, delay)
    }

    private fun edgeMul(): Float {
        if (fadeMs <= 0) return 1f
        val pos = exo.currentPosition
        val dur = exo.duration
        var m = 1f
        if (cameByItself && pos < fadeMs / 2) m = minOf(m, pos / (fadeMs / 2f))
        if (dur > 0 && exo.hasNextMediaItem() && dur - pos < fadeMs) m = minOf(m, (dur - pos) / fadeMs.toFloat())
        val x = m.coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    private fun apply() {
        val v = (trackGain * edgeMul() * pauseMul).coerceIn(0f, 1f)
        if (abs(exo.volume - v) > 0.0005f) exo.volume = v
    }

    companion object {
        // -14 LUFS es el nivel que usan las plataformas grandes; las canciones más fuertes bajan, las más suaves se quedan como están.
        const val TARGET_LUFS = -14f
        private const val REPLAYGAIN_LUFS = -18f
        private const val PAUSE_FADE_MS = 220L
        private const val GAIN_STEP = 0.03f

        fun dbToGain(db: Float) = 10f.pow(db.coerceAtMost(0f) / 20f)

        fun replayGainDb(tracks: Tracks): Float? {
            for (group in tracks.groups) {
                if (group.type != androidx.media3.common.C.TRACK_TYPE_AUDIO) continue
                for (i in 0 until group.length) {
                    val meta = group.getTrackFormat(i).metadata ?: continue
                    replayGainDb(meta)?.let { return it }
                }
            }
            return null
        }

        fun replayGainDb(meta: Metadata): Float? {
            var lame: Float? = null
            for (i in 0 until meta.length()) {
                when (val e = meta.get(i)) {
                    is TextInformationFrame -> if (e.description.equals("REPLAYGAIN_TRACK_GAIN", true)) parseDb(e.value)?.let { return it }
                    is VorbisComment -> when {
                        e.key.equals("REPLAYGAIN_TRACK_GAIN", true) -> parseDb(e.value)?.let { return it }
                        // Opus guarda su ganancia en otra escala: 1/256 dB respecto a -23 LUFS.
                        e.key.equals("R128_TRACK_GAIN", true) -> e.value.trim().toIntOrNull()?.let { return it / 256f + (REPLAYGAIN_LUFS + 23f) }
                    }
                    is Mp3InfoReplayGain -> listOfNotNull(e.field1, e.field2).firstOrNull {
                        it.name == Mp3InfoReplayGain.GainField.NAME_RADIO && it.originator != Mp3InfoReplayGain.GainField.ORIGINATOR_UNSET
                    }?.let { lame = it.gain }
                }
            }
            return lame
        }

        fun parseDb(text: String): Float? = text.trim().removeSuffix("dB").removeSuffix("db").trim().replace(',', '.').toFloatOrNull()
    }
}
