package org.arviko.music.clip

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource

internal const val MAS_LENTO = 0.75f

/**
 * La canción para ponerle los tiempos a su letra, aparte del reproductor de la app. Con el de siempre, el fundido, «saltar silencios», repetir
 * o pasar a la siguiente descolocarían las marcas, y la velocidad más lenta se quedaría puesta si algo cierra la pantalla de golpe.
 */
class OidoDeLetra(context: Context, uri: Uri, private val alCortarse: () -> Unit) {
    var suena by mutableStateOf(false)
        private set
    var acabo by mutableStateOf(false)
        private set
    var fallo by mutableStateOf(false)
        private set
    private var listo = false

    private val exo = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            setMediaSource(ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context), lectoresExactos()).createMediaSource(MediaItem.fromUri(uri)))
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { suena = isPlaying }
                override fun onPlaybackStateChanged(playbackState: Int) { acabo = playbackState == Player.STATE_ENDED }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)) alCortarse()
                }
                override fun onPlayerError(error: PlaybackException) { fallo = true }
            })
        }

    fun posicion(): Long = exo.currentPosition
    fun ir(ms: Long) { exo.seekTo(ms) }
    fun lento(si: Boolean) { exo.setPlaybackSpeed(if (si) MAS_LENTO else 1f) }
    fun seguir() { if (!listo) { listo = true; exo.prepare() }; exo.play() }
    fun pausar() { exo.pause() }
    fun soltar() { exo.release() }
}
