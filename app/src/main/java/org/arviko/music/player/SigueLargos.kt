package org.arviko.music.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/** Un audio largo sigue por donde se quedó la última vez, aunque entre medias hayan sonado otras cosas. */
class SigueLargos(
    private val player: Player,
    private val posiciones: Posiciones,
    private val activo: () -> Boolean,
    private val alSeguir: (Long) -> Unit,
) : Player.Listener {
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // La cola recuperada ya trae su posición, y repetir una canción es empezarla otra vez.
        if (!activo() || mediaItem == null || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || player.currentPosition > 1_000) return
        val donde = posiciones.de(mediaItem.mediaId, mediaItem.mediaMetadata.durationMs ?: return)
        if (donde > 0) { player.seekTo(donde); alSeguir(donde) }
    }

    override fun onPositionDiscontinuity(antes: Player.PositionInfo, ahora: Player.PositionInfo, reason: Int) {
        val mismo = antes.mediaItemIndex == ahora.mediaItemIndex && antes.mediaItem?.mediaId == ahora.mediaItem?.mediaId
        if (mismo && reason != Player.DISCONTINUITY_REASON_REMOVE) return
        antes.mediaItem?.let { anotar(it, antes.positionMs) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) anotarAhora() }

    fun anotarAhora() { player.currentMediaItem?.let { anotar(it, player.currentPosition) } }

    private fun anotar(item: MediaItem, posicionMs: Long) {
        if (activo()) posiciones.anotar(item.mediaId, posicionMs, item.mediaMetadata.durationMs ?: return)
    }
}
