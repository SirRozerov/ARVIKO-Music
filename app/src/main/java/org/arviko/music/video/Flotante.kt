package org.arviko.music.video

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

private val MODOS_DE_LLAMADA = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)

// WhatsApp y parecidas pueden timbrar sin poner el teléfono en modo llamada; se nota en lo que está sonando.
private val SONIDOS_DE_LLAMADA = setOf(AudioAttributes.USAGE_NOTIFICATION_RINGTONE, AudioAttributes.USAGE_VOICE_COMMUNICATION)

/** Timbre, llamada telefónica o por internet. Ninguna de las dos pistas necesita permisos. */
internal fun hayLlamada(modo: Int, sonando: Collection<Int>): Boolean = modo in MODOS_DE_LLAMADA || sonando.any { it in SONIDOS_DE_LLAMADA }

internal fun hayLlamada(audio: AudioManager): Boolean =
    runCatching { hayLlamada(audio.mode, audio.activePlaybackConfigurations.map { it.audioAttributes.usage }) }.getOrDefault(false)

/** Solo la pantalla normal cede el sonido a otras apps: en la ventanita se ve el video mientras se juega. */
internal fun cedeElSonido(enFlotante: Boolean): Boolean = !enFlotante

internal enum class AnteLlamada { Nada, Pausar, Seguir }

/** Qué hacer con el video de la ventanita cuando empieza o acaba una llamada. */
internal class PausaPorLlamada {
    private var habia = false
    var pendiente = false
        private set

    fun revisar(hay: Boolean, sonando: Boolean): AnteLlamada {
        val cambio = hay != habia
        habia = hay
        return when {
            cambio && hay && sonando -> { pendiente = true; AnteLlamada.Pausar }
            !hay && pendiente -> { pendiente = false; AnteLlamada.Seguir }
            else -> AnteLlamada.Nada
        }
    }

    /** La persona tocó reproducir o quitó los audífonos: lo que siga ya no depende de la llamada. */
    fun olvidar() { pendiente = false }
}

/**
 * Los decodificadores «OMX.google» pierden el giro del video si se les cambia la superficie ya en marcha, y lo grabado
 * de pie salía tumbado y estirado. Con ellos se crea otro decodificador en vez de cambiarla.
 */
internal fun pierdeElGiro(decodificador: String): Boolean = decodificador.startsWith("OMX.google.")

@OptIn(UnstableApi::class)
internal class DibujantesDeVideo(context: Context, private val senal: org.arviko.music.player.SenalDeAudio) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink =
        androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(org.arviko.music.player.MiraElSonido(senal))).build()

    override fun buildVideoRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        eventHandler: Handler, eventListener: VideoRendererEventListener, allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
    ) {
        out.add(
            object : MediaCodecVideoRenderer(
                context, codecAdapterFactory, mediaCodecSelector, allowedVideoJoiningTimeMs, enableDecoderFallback, eventHandler, eventListener, MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
            ) {
                override fun codecNeedsSetOutputSurfaceWorkaround(name: String) = pierdeElGiro(name) || super.codecNeedsSetOutputSurfaceWorkaround(name)
            },
        )
    }
}
