package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/** Si una canción no se puede leer, la música sigue con la próxima; si no se puede ninguna, se para. */
class SaltaDanadas(private val p: Player, private val avisar: (saltada: MediaItem, codigo: Int, ninguna: Boolean) -> Unit) : Player.Listener {
    private var haciaAtras = false
    private var anterior: String? = null

    init { fallidas.clear() }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        val de = oldPosition.mediaItemIndex
        if (de == newPosition.mediaItemIndex) return
        // Al pulsar «anterior» hay que seguir hacia atrás: si no, una dañada devolvía siempre a la canción de la que se venía.
        haciaAtras = reason == Player.DISCONTINUITY_REASON_SEEK && p.nextMediaItemIndex == de && p.previousMediaItemIndex != de
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        when (reason) {
            Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> fallidas.clear()
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> anterior?.let(fallidas::remove)
        }
        anterior = mediaItem?.mediaId
    }

    override fun onPlayerError(error: PlaybackException) {
        val item = p.currentMediaItem ?: return
        if (!p.playWhenReady || !esIlegible(error.errorCode, item.localConfiguration?.uri?.scheme)) return
        fallidas += item.mediaId
        val ninguna = (0 until p.mediaItemCount).all { p.getMediaItemAt(it).mediaId in fallidas }
        val otra = if (ninguna) C.INDEX_UNSET else listOf(p.previousMediaItemIndex.takeIf { haciaAtras }, p.nextMediaItemIndex, p.previousMediaItemIndex.takeIf { haciaAtras })
            .firstOrNull { it != null && it != C.INDEX_UNSET } ?: C.INDEX_UNSET
        avisar(item, error.errorCode, ninguna)
        // Sin pausa el reproductor sigue «queriendo sonar» y el servicio no se cierra al quitar la app de recientes.
        if (otra == C.INDEX_UNSET) return p.pause()
        p.seekTo(otra, 0)
        p.prepare()
    }

    companion object {
        /** Las que fallaron en la cola actual; «anterior» no debe volver a ellas. Solo se usa en el hilo principal. */
        val fallidas = HashSet<String>()

        fun esIlegible(codigo: Int, esquema: String?): Boolean = when (codigo) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> true
            // Media3 usa estos dos tanto para un archivo cortado como para una red que se cae: solo cuentan si el archivo está en el teléfono.
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED, PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> esquema == "content" || esquema == "file"
            else -> false
        }
    }
}
