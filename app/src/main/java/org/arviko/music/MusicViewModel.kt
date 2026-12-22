package org.arviko.music

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.data.Favorite
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.data.PlaylistItem
import org.arviko.music.data.Song
import org.arviko.music.player.PlayerController

sealed interface EstadoCopia {
    data object Trabajando : EstadoCopia
    data object Guardada : EstadoCopia
    data class Recuperada(val r: org.arviko.music.data.ResultadoCopia) : EstadoCopia
    data class Fallo(val texto: String) : EstadoCopia
}

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    private val library = (app as App).library
    private val dao = library.dao
    val player: PlayerController = (app as App).player

    // Aquí y no en la pantalla: al girar el teléfono la pantalla se crea de nuevo y se cerraba lo que estaba abierto.
    val pila = mutableStateListOf<org.arviko.music.ui.Dest>()
    var reproductorAbierto by mutableStateOf(false)
    var modoCarro by mutableStateOf(false)

    val songs: StateFlow<List<Song>> = library.songs
    val loaded: StateFlow<Boolean> = library.loaded

    private val byId = songs.combine(songs) { a, _ -> a.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val favoriteIds: StateFlow<Set<Long>> = dao.favorites().combine(songs) { ids, _ -> ids.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val favorites = combineSongs(dao.favorites())
    val history = combineSongs(dao.history().map { it.distinct() })
    val mostPlayed = combineSongs(dao.mostPlayed().let { f -> kotlinx.coroutines.flow.flow { f.collect { emit(it.map { p -> p.songId }) } } })

    val often: StateFlow<List<Song>> = dao.mostPlayed()
        .combine(byId) { list, map -> list.filter { it.total >= 10 }.mapNotNull { map[it.songId] } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val plays: StateFlow<List<org.arviko.music.data.Play>> = dao.allPlays().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val automaticas: StateFlow<Map<org.arviko.music.data.ListaAuto, List<Song>>> = songs.combine(plays) { s, p -> org.arviko.music.data.listasAutomaticas(s, p) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val topRecent: StateFlow<List<Pair<Song, Int>>> = dao.mostPlayedSince(System.currentTimeMillis() - 7 * 86_400_000L)
        .combine(byId) { list, map -> list.mapNotNull { p -> map[p.songId]?.let { it to p.total } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = dao.playlists().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlistItems: StateFlow<List<PlaylistItem>> = dao.items().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun combineSongs(ids: kotlinx.coroutines.flow.Flow<List<Long>>): StateFlow<List<Song>> =
        ids.combine(byId) { list, map -> list.mapNotNull { map[it] } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun songsOf(playlistId: Long, items: List<PlaylistItem>, all: Map<Long, Song>): List<Song> =
        items.filter { it.playlistId == playlistId }.sortedBy { it.position }.mapNotNull { all[it.songId] }

    private var mapa: Pair<List<Song>, Map<Long, Song>> = emptyList<Song>() to emptyMap()

    // Se calcula de la lista actual: [byId] se llena un instante después y las pantallas recién abiertas salían vacías.
    fun songMap(): Map<Long, Song> {
        val lista = songs.value
        if (mapa.first !== lista) mapa = lista to lista.associateBy { it.id }
        return mapa.second
    }

    /** También las de Telegram que suenan sin estar guardadas. */
    fun cancion(id: Long?): Song? = id?.let { songMap()[it] ?: org.arviko.music.telegram.SinGuardar.cancion(it) }

    fun refresh() = viewModelScope.launch { runCatching { library.repararFechas(); library.refresh() } }

    suspend fun ficha(song: Song) = org.arviko.music.data.leerFicha(getApplication(), dao, song)

    /** [letra] es null si no se tocó. */
    fun guardarCambios(cambio: org.arviko.music.data.SongEdit, letra: String?) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            dao.putSongEdit(cambio)
            letra?.let { org.arviko.music.data.Letras.guardar(getApplication(), cambio.songId, it) }
            org.arviko.music.data.borrarFotosViejas(getApplication(), cambio.songId, cambio.coverPath)
        }
        trasEditar(cambio.songId)
    }

    fun quitarCambios(songId: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.deleteSongEdit(songId); org.arviko.music.data.borrarFotosViejas(getApplication(), songId, null) }
        trasEditar(songId)
    }

    private suspend fun trasEditar(songId: Long) {
        library.refresh()
        songMap()[songId]?.let(player::actualizar)
    }

    fun toggleFavorite(song: Song) = viewModelScope.launch {
        if (song.id in favoriteIds.value) dao.removeFavorite(song.id) else dao.addFavorite(Favorite(song.id, System.currentTimeMillis()))
    }

    fun createPlaylist(name: String, songs: List<Song> = emptyList()) = viewModelScope.launch { crearLista(name, songs) }

    suspend fun crearLista(nombre: String, canciones: List<Song>): Long {
        val id = dao.insert(PlaylistEntity(name = nombre.trim()))
        if (canciones.isNotEmpty()) dao.appendToPlaylist(id, canciones.map { it.id })
        return id
    }

    val copia = kotlinx.coroutines.flow.MutableStateFlow<EstadoCopia?>(null)
    fun cerrarCopia() { copia.value = null }

    fun guardarCopia(destino: android.net.Uri) = conCopia("No se pudo guardar la copia. Mira si queda espacio y prueba en otra carpeta.") { it.guardar(destino); EstadoCopia.Guardada }
    fun recuperarCopia(origen: android.net.Uri) = conCopia("No se pudo leer ese archivo.") { EstadoCopia.Recuperada(it.recuperar(origen)) }

    private fun conCopia(siFalla: String, hacer: suspend (org.arviko.music.data.Copia) -> EstadoCopia) {
        if (copia.value == EstadoCopia.Trabajando) return
        copia.value = EstadoCopia.Trabajando
        viewModelScope.launch {
            copia.value = try { hacer(org.arviko.music.data.Copia(getApplication(), library)) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: org.arviko.music.data.CopiaNoValida) { EstadoCopia.Fallo(e.message.orEmpty()) }
            catch (e: Exception) { EstadoCopia.Fallo(siFalla) }
        }
    }

    fun addToPlaylist(playlistId: Long, songs: List<Song>) = viewModelScope.launch { dao.appendToPlaylist(playlistId, songs.map { it.id }) }
    fun removeFromPlaylist(playlistId: Long, quitar: Set<org.arviko.music.data.EnLista>) = viewModelScope.launch { dao.removeFromPlaylist(playlistId, quitar) }
    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch { dao.rename(id, name.trim()) }
    fun deletePlaylist(id: Long) = viewModelScope.launch { dao.clearItems(id); dao.deletePlaylist(id) }
    fun clearHistory() = viewModelScope.launch { dao.clearHistory() }
}
