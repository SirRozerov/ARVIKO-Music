package org.arviko.music.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class Library(private val context: Context) {
    val db = MusicDb.create(context)
    val dao = db.dao()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs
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

    suspend fun refresh() {
        _songs.value = withContext(Dispatchers.IO) { conCambios(withTelegramData(Scanner.scan(context), dao.telegramSongs()), dao.songEdits()) }
        _enTelefono.value = withContext(Dispatchers.IO) { Scanner.ids(context) }
        _loaded.value = true
    }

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
