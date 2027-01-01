package org.arviko.music.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class Library(private val context: Context) {
    val db = MusicDb.create(context)
    val dao = db.dao()

    private val porDetras = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs
    private val _ocultas = MutableStateFlow<List<Song>>(emptyList())
    /** Siguen en el teléfono y en sus listas, pero la persona no quiere verlas. */
    val ocultas: StateFlow<List<Song>> = _ocultas
    // Con los nombres del archivo: los que escribió la persona o los de Telegram no sirven para reconocer una oculta si Android le cambia el número.
    @Volatile private var deFabrica: Map<Long, Song> = emptyMap()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    suspend fun repararFechas() {
        val encendido = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()
        val instalada = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        // Solo hay certeza de la fecha si el teléfono no se ha reiniciado desde que se instaló la app; si no, se deja sin fecha y cuenta en los totales.
        if (encendido <= instalada) dao.repararFechas(encendido)
    }

    private val _enTelefono = MutableStateFlow<Set<Long>?>(null)
    /** Ids de todos los audios que siguen en el teléfono, también los que la biblioteca oculta; null si aún no se sabe. */
    val enTelefono: StateFlow<Set<Long>?> = _enTelefono

    private val turno = Mutex()

    /** Por turnos: si dos lecturas se cruzan, la que empezó antes podría acabar después y dejar la lista vieja. */
    suspend fun refresh() = turno.withLock {
        val (ocultas, aLaVista) = withContext(Dispatchers.IO) {
            val leidas = Scanner.scan(context)
            deFabrica = leidas.associateBy { it.id }
            val oculto = Ocultos.estado.value
            val halladas = encontrarOcultas(oculto.canciones, leidas).also(Ocultos::ponerAlDia)
            val sueltas = halladas.values.mapTo(HashSet()) { it.id }
            conCambios(withTelegramData(leidas, dao.telegramSongs()), dao.songEdits()).partition { it.id in sueltas || oculto.carpetas.tapa(it) }
        }
        _ocultas.value = ocultas
        _songs.value = aLaVista
        _enTelefono.value = withContext(Dispatchers.IO) { Scanner.ids(context) }
        _loaded.value = true
        withContext(Dispatchers.IO) { runCatching { dao.ponerNombresAlDia(aLaVista.associateBy { it.id }, ocultas.mapTo(HashSet()) { it.id }) } }
        porDetras.launch { Catalogo.de(_songs.value).preparar(Settings.ordenPistas.value) }
        Unit
    }

    fun reproduccion(songId: Long, playedAt: Long, listenedMs: Long): Play {
        val s = _songs.value.firstOrNull { it.id == songId }
        return Play(songId = songId, playedAt = playedAt, listenedMs = listenedMs, titulo = s?.title.orEmpty(), artista = s?.artist.orEmpty())
    }

    fun paraOcultar(s: Song) = CancionOculta(deFabrica[s.id] ?: s)

    companion object {
        /** Lo que la persona escribió manda sobre lo del archivo y lo de Telegram. Sin título o sin artista se queda el de antes. */
        fun conCambios(songs: List<Song>, cambios: List<SongEdit>): List<Song> {
            if (cambios.isEmpty()) return songs
            val porCancion = cambios.associateBy { it.songId }
            return songs.map { s ->
                val c = porCancion[s.id] ?: return@map s
                s.copy(title = c.title.ifBlank { s.title }, artist = c.artist.ifBlank { s.artist }, album = c.album, coverPath = c.coverPath ?: s.coverPath,
                    pista = c.track.trim().toIntOrNull()?.let { s.pista / 1000 * 1000 + it } ?: s.pista)
            }
        }

        // El escáner solo ve MediaStore; el título, artista y portada de Telegram viven en Room y se superponen aquí.
        fun withTelegramData(scanned: List<Song>, origin: List<TelegramSong>): List<Song> {
            if (origin.isEmpty()) return scanned
            val bySong = origin.associateBy { it.songId }
            return scanned.map { s ->
                val o = bySong[s.id] ?: return@map s
                s.copy(
                    title = o.title.ifBlank { s.title },
                    artist = o.artist.ifBlank { s.artist },
                    coverPath = o.coverPath,
                    fromTelegram = true,
                )
            }
        }
    }
}
