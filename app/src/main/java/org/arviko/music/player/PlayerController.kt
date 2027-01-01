package org.arviko.music.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.arviko.music.data.Song

data class PlayerState(
    val currentId: Long? = null,
    val isPlaying: Boolean = false,
    val queueIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val durationMs: Long = 0,
    val audioInfo: String = "",
    val error: String? = null,
    private val orden: List<Int> = emptyList(),
    val cargando: Boolean = false,
) {
    /** Puestos de [queueIds] en el orden en que van a sonar. */
    val recorrido: List<Int> get() = if (orden.size == queueIds.size) orden else queueIds.indices.toList()
    /** En qué lugar del recorrido va la que suena, desde 0. */
    val puesto: Int get() = recorrido.indexOf(currentIndex)
}

class PlayerController(private val context: Context) {
    private var controller: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private var conectando = false
    private fun vacio() = PlayerState(repeat = org.arviko.music.widget.WidgetMusic.repetirGuardado(context))
    private val _state = MutableStateFlow(vacio())
    val state: StateFlow<PlayerState> = _state

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val stopRunnable = Runnable { controller?.pause(); apartada = false; alDormir?.invoke(); clearSleep() }
    private var tracksLeft = 0
    private val _sleep = MutableStateFlow<String?>(null)
    val sleep: StateFlow<String?> = _sleep

    // La pausa tarda un momento en llegar al reproductor: si el volumen volviera ya, se oiría un golpe justo al dormirse.
    private val devolverVolumen = Runnable { Dormir.plan.value = null }
    private fun clearSleep() { handler.removeCallbacks(stopRunnable); tracksLeft = 0; _sleep.value = null; handler.removeCallbacks(devolverVolumen); handler.postDelayed(devolverVolumen, 900) }
    private fun planear(plan: PlanDeSueno?) { handler.removeCallbacks(devolverVolumen); Dormir.plan.value = plan }
    fun cancelSleep() { clearSleep(); planear(null) }
    fun sleepInMinutes(min: Int) { clearSleep(); planear(PlanDeSueno.ALaHora(android.os.SystemClock.elapsedRealtime() + min * 60_000L, min * 60_000L)); handler.postDelayed(stopRunnable, min * 60_000L); _sleep.value = "hasta las " + java.text.SimpleDateFormat("H:mm", java.util.Locale.ROOT).format(java.util.Date(System.currentTimeMillis() + min * 60_000L)) }
    fun sleepAfterTracks(n: Int) { clearSleep(); planear(PlanDeSueno.AlAcabarLaCancion.takeIf { n == 1 }); tracksLeft = n; _sleep.value = textoPistas(n) }

    private fun textoPistas(n: Int) = if (n == 1) "al terminar esta pista" else "quedan $n pistas"

    init { conectar() }

    /** Si Android cerró el servicio de música, los botones quedaban muertos hasta reiniciar la app: se vuelve a conectar al usarlos. */
    fun conectar() {
        if (controller != null || conectando) return
        conectando = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(object : MediaController.Listener {
            override fun onDisconnected(c: MediaController) {
                controller = null
                clearSleep()
                _state.value = vacio()
            }
        }).buildAsync()
        future.addListener({
            conectando = false
            val c = try { future.get() } catch (e: Exception) {
                pending.clear()
                _state.value = _state.value.copy(error = "No se pudo conectar el reproductor")
                return@addListener
            }
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && c.playWhenReady) apartada = false
                    publish(c, events = events)
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) { played.clear() }
                    else if (goingBack) goingBack = false
                    else if (lastIndex >= 0 && lastId !in SaltaDanadas.fallidas) { played.addLast(lastIndex); if (played.size > 200) played.removeFirst() }
                    val saltada = lastId in SaltaDanadas.fallidas
                    lastIndex = c.currentMediaItemIndex
                    lastId = mediaItem?.mediaId
                    if (tracksLeft > 0 && !saltada && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                        tracksLeft--
                        if (tracksLeft == 0) { c.pause(); clearSleep() } else { _sleep.value = textoPistas(tracksLeft); if (tracksLeft == 1) planear(PlanDeSueno.AlAcabarLaCancion) }
                    }
                }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (tracksLeft == 1 && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) clearSleep() }
                override fun onPlaybackStateChanged(playbackState: Int) { if (tracksLeft > 0 && playbackState == Player.STATE_ENDED) clearSleep() }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) = publish(c, motivoDeError(error.errorCode))
            })
            controller = c
            publish(c)
            pending.forEach { it(c) }
            pending.clear()
        }, MoreExecutors.directExecutor())
    }

    private fun audioInfo(c: MediaController): String {
        val format = c.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } } ?: return ""
        val codec = format.sampleMimeType?.substringAfter('/')?.uppercase()?.replace("MPEG", "MP3")
        val kbps = format.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
        val khz = format.sampleRate.takeIf { it > 0 }?.let { "%.1f kHz".format(it / 1000.0).replace('.', ',') }
        return listOfNotNull(codec, kbps, khz).joinToString(" · ")
    }

    // Con colas de miles de canciones, rehacer la lista en cada evento traba los teléfonos lentos; solo se rehace si la cola cambió.
    private var ids: List<Long> = emptyList()
    private var orden: List<Int> = emptyList()
    private var info = ""

    private fun publish(c: MediaController, error: String? = null, events: Player.Events? = null) {
        if (events == null || events.contains(Player.EVENT_TIMELINE_CHANGED)) ids = List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId.toLongOrNull() ?: -1L }
        if (events == null || events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) orden = recorridoDe(c)
        if (events == null || events.containsAny(Player.EVENT_TRACKS_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) info = audioInfo(c)
        _state.value = PlayerState(
            currentId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = org.arviko.music.widget.WidgetMusic.suena(c),
            queueIds = ids,
            currentIndex = c.currentMediaItemIndex,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            durationMs = c.duration.coerceAtLeast(0),
            audioInfo = info,
            error = error ?: _state.value.error.takeIf { c.playerError != null },
            orden = orden,
            cargando = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady,
        )
    }

    private fun run(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else { pending += block; conectar() }
    }

    fun position(): Long = controller?.currentPosition ?: 0

    fun play(songs: List<Song>, startIndex: Int) = run { c ->
        if (songs.isEmpty()) return@run
        val primera = startIndex.coerceIn(0, songs.lastIndex)
        PlaybackService.pedirRecorridoDeCola(songs.map { it.id.toString() }, null)
        c.setMediaItems(songs.map(::item), primera, 0)
        c.prepare()
        c.play()
    }

    fun mezclar(songs: List<Song>) = run { c ->
        if (songs.isEmpty()) return@run
        c.shuffleModeEnabled = true
        play(songs, songs.indices.random())
    }

    fun enOrden(songs: List<Song>) = run { c ->
        if (songs.isEmpty()) return@run
        c.shuffleModeEnabled = false
        play(songs, 0)
    }

    /** Sigue con la última cola, o con la de al lado si hay [salto]; solo si ya no queda ninguna de sus canciones se toca [otras]. */
    fun reanudar(otras: List<Song>, salto: Int = 0) = run { PlaybackService.reanudar(salto) { play(otras, 0) } }

    fun preparar(otras: List<Song>) = run { c ->
        PlaybackService.preparar {
            if (otras.isEmpty()) return@preparar
            c.pause()
            c.setMediaItems(otras.map(::item), 0, 0)
            c.prepare()
        }
    }

    fun playNext(songs: List<Song>) = run { c ->
        val at = if (c.mediaItemCount == 0) 0 else c.currentMediaItemIndex + 1
        meter(c, at, songs, c.currentMediaItemIndex.takeIf { c.mediaItemCount > 0 })
        if (c.mediaItemCount == songs.size) { c.prepare(); c.play() }
    }

    fun addToQueue(songs: List<Song>) = run { c ->
        meter(c, c.mediaItemCount, songs, null)
        if (c.mediaItemCount == songs.size) { c.prepare(); c.play() }
    }

    // Con la mezcla puesta, Media3 metería cada canción nueva en un puesto al azar.
    private fun meter(c: MediaController, en: Int, songs: List<Song>, detrasDe: Int?) {
        val antes = idsDe(c)
        if (c.shuffleModeEnabled) PlaybackService.pedirRecorrido(antes.take(en) + songs.map { it.id.toString() } + antes.drop(en), meterEnRecorrido(recorridoDe(c), en, songs.size, detrasDe))
        c.addMediaItems(en, songs.map(::item))
    }

    private fun idsDe(c: MediaController) = List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId }

    /** Cambia el nombre y la foto de una canción que ya está en la cola, sin cortar lo que suena. */
    fun actualizar(s: Song) = run { c ->
        for (i in 0 until c.mediaItemCount) if (c.getMediaItemAt(i).mediaId == s.id.toString()) c.replaceMediaItem(i, item(s))
    }

    // Al mover o quitar canciones cambian las posiciones guardadas en [played]; se olvidan para no volver a otra canción.
    fun removeAt(index: Int) = run { if (index in 0 until it.mediaItemCount) { played.clear(); it.removeMediaItem(index) } }
    /** [from] y [to] son lugares del recorrido: con la mezcla puesta se mueve lo que va a sonar y no el orden de la lista. */
    fun moveInQueue(from: Int, to: Int) = run { c ->
        if (from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount) return@run
        played.clear()
        if (c.shuffleModeEnabled) PlaybackService.pedirRecorrido(idsDe(c), moverEnRecorrido(recorridoDe(c), from, to)) else c.moveMediaItem(from, to)
    }
    fun skipTo(index: Int) = run { if (index in 0 until it.mediaItemCount) { it.seekTo(index, 0); Util.handlePlayButtonAction(it) } }
    /** Al cerrar la sesión de Telegram sus canciones ya no se pueden leer. */
    fun quitarSinGuardar() = run { c -> played.clear(); for (i in c.mediaItemCount - 1 downTo 0) if (c.getMediaItemAt(i).mediaId.toLongOrNull()?.let { it < 0 && !org.arviko.music.data.Abiertas.es(it) && !org.arviko.music.data.Muestras.es(it) } == true) c.removeMediaItem(i) }
    fun clearQueue() = run { it.clearMediaItems() }
    fun quitar(ids: List<Long>) = run { c ->
        val fuera = ids.mapTo(HashSet()) { it.toString() }
        val queda = idsDe(c).map { it !in fuera }
        val orden = recorridoDe(c)
        val actual = c.currentMediaItemIndex
        // Media3 se para si la que suena es la última de la lista, aunque con la mezcla o la repetición quedaran otras por sonar.
        proximaQueQueda(orden, actual) { queda[it] }?.takeIf { it != actual }?.let { sigue ->
            if (orden.indexOf(sigue) < orden.indexOf(actual) && c.repeatMode == Player.REPEAT_MODE_OFF) c.pause()
            c.seekTo(sigue, 0)
        }
        var hasta = queda.size
        while (hasta > 0) {
            var desde = hasta
            while (desde > 0 && !queda[desde - 1]) desde--
            if (desde < hasta) c.removeMediaItems(desde, hasta)
            hasta = if (desde < hasta) desde else hasta - 1
        }
        played.clear()
        lastIndex = c.currentMediaItemIndex
    }
    fun restaurar(songs: List<Song>, indice: Int, posicionMs: Long, sonando: Boolean, recorrido: List<Int>) = run { c ->
        val ids = songs.map { it.id.toString() }
        val orden = recorrido.takeIf { c.shuffleModeEnabled }
        // Con la misma canción sonando solo se devuelve lo que falta alrededor, sin cortar el sonido.
        val actual = c.currentMediaItem?.mediaId
        if (actual != null && actual == songs.getOrNull(indice)?.id?.toString()) {
            played.clear()
            PlaybackService.pedirRecorrido(ids, orden)
            if (idsDe(c) == ids) return@run
            val aqui = c.currentMediaItemIndex
            if (aqui + 1 < c.mediaItemCount) c.removeMediaItems(aqui + 1, c.mediaItemCount)
            if (aqui > 0) c.removeMediaItems(0, aqui)
            c.addMediaItems(songs.drop(indice + 1).map(::item))
            c.addMediaItems(0, songs.take(indice).map(::item))
            return@run
        }
        PlaybackService.pedirRecorridoDeCola(ids, orden)
        c.setMediaItems(songs.map(::item), indice.coerceIn(0, songs.lastIndex), posicionMs)
        c.prepare()
        if (sonando) c.play()
    }
    fun togglePlay() = run { Util.handlePlayPauseButtonAction(it) }
    fun pause() = run { it.pause() }
    fun next() = run { it.seekToNextMediaItem() }

    /** La música sonaba y espera callada a que termine otra cosa de la app, como elegir el trozo de un video. */
    var apartada = false
        private set
    /** Avisa a eso otro de que llegó la hora de dormir. */
    var alDormir: (() -> Unit)? = null
    fun apartar() = run { if (org.arviko.music.widget.WidgetMusic.suena(it)) { apartada = true; it.pause() } }
    fun devolver() = run { if (apartada) { apartada = false; it.play() } }
    fun olvidarApartada() { apartada = false }

    // Con la mezcla activada, «anterior» de Media3 salta a una canción al azar; se vuelve a la última que sonó de verdad.
    private val played = ArrayDeque<Int>()
    private var lastIndex = -1
    private var lastId: String? = null
    private var goingBack = false

    /** La que volvería a sonar al ir atrás; nula si no hay ninguna apuntada y toca la de antes en la cola. */
    fun laDeAntes(): Long? = played.lastOrNull()?.let { _state.value.queueIds.getOrNull(it) }
    /** Con [siempre] va a la de antes aunque la actual lleve rato sonando. */
    fun previous(siempre: Boolean = false) = run { c ->
        if (!siempre && c.currentPosition > 3000) { c.seekTo(0); return@run }
        val back = played.removeLastOrNull()
        if (back != null && back in 0 until c.mediaItemCount) { goingBack = true; c.seekTo(back, 0) }
        else c.seekToPreviousMediaItem()
    }
    fun seekTo(ms: Long) = run { it.seekTo(ms) }
    fun toggleShuffle() = run { c ->
        if (!c.shuffleModeEnabled && c.mediaItemCount > 0) PlaybackService.pedirRecorrido(idsDe(c), mezclarDesde(c.mediaItemCount, c.currentMediaItemIndex))
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }
    fun cycleRepeat() = run {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun item(s: Song) = itemDe(s)
}

internal const val NO_DISPONIBLE_AHORA = "Esta canción no está disponible ahora"

// Media3 da los códigos en inglés («ERROR_CODE_IO_FILE_NOT_FOUND»); aquí se dicen en palabras.
internal fun motivoDeError(codigo: Int): String = when (codigo) {
    org.arviko.music.telegram.ArchivosDeEscucha.SIN_WIFI -> "Se fue el Wi-Fi. Toca la canción en su canal para seguir con datos"
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Sin internet. Cuando vuelva, toca reproducir"
    // Solo las canciones de muestra se piden a una web.
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> NO_DISPONIBLE_AHORA
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "No encuentro el archivo. ¿Lo borraste o moviste?"
    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "No tengo permiso para abrir esta canción"
    androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "El archivo está dañado o incompleto"
    androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
    androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "Este teléfono no puede leer ese formato"
    androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> "El sonido del teléfono está ocupado. Prueba otra vez"
    else -> "No se pudo reproducir esta canción"
}
