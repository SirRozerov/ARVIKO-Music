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
import org.arviko.music.data.CancionOculta
import org.arviko.music.data.CarpetasOcultas
import org.arviko.music.data.Favorite
import org.arviko.music.data.LoOculto
import org.arviko.music.data.Ocultos
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.data.PlaylistItem
import org.arviko.music.data.Song
import org.arviko.music.data.nombreDeCarpeta
import org.arviko.music.player.PlayerController
import org.arviko.music.player.UltimaCola
import org.arviko.music.player.apuntada
import org.arviko.music.player.apuntar
import org.arviko.music.player.recuperar
import org.arviko.music.widget.WidgetMusic

sealed interface EstadoCopia {
    data object Trabajando : EstadoCopia
    data object Guardada : EstadoCopia
    data class Recuperada(val r: org.arviko.music.data.ResultadoCopia) : EstadoCopia
    data class Fallo(val texto: String) : EstadoCopia
}

class Deshacer(val texto: String, val hacer: () -> Unit)

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    private val library = (app as App).library
    private val dao = library.dao
    val player: PlayerController = (app as App).player

    // Aquí y no en la pantalla: al girar el teléfono la pantalla se crea de nuevo y se cerraba lo que estaba abierto.
    val pila = mutableStateListOf<org.arviko.music.ui.Dest>()
    var reproductorAbierto by mutableStateOf(false)
    var modoCarro by mutableStateOf(false)
    var resumenAbierto by mutableStateOf<org.arviko.music.data.Lapso?>(null)

    val songs: StateFlow<List<Song>> = library.songs
    val loaded: StateFlow<Boolean> = library.loaded

    private val byId = songs.map { a -> a.associateBy { it.id } }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val favoriteIds: StateFlow<Set<Long>> = dao.favorites().combine(songs) { ids, _ -> ids.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val favorites = combineSongs(dao.favorites())
    val history = combineSongs(dao.history().map { it.distinct() })
    val mostPlayed = combineSongs(dao.mostPlayed().let { f -> kotlinx.coroutines.flow.flow { f.collect { emit(it.map { p -> p.songId }) } } })

    val often: StateFlow<List<Song>> = dao.mostPlayed()
        .combine(byId) { list, map -> list.filter { it.total >= 10 }.mapNotNull { map[it.songId] } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val plays: StateFlow<List<org.arviko.music.data.Play>> = dao.allPlays().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val hoy = kotlinx.coroutines.flow.MutableStateFlow(java.time.LocalDate.now())

    /** Null hasta que se sabe qué canciones hay en el teléfono: antes, todas parecerían borradas. */
    val resumenes: StateFlow<org.arviko.music.data.Resumenes?> = combine(dao.allPlays(), library.songs, library.ocultas, library.enTelefono, hoy) { p, s, o, t, dia ->
        if (t == null) null else org.arviko.music.data.calcularResumenes(p, s.associateBy { it.id }, o, t, dia)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val automaticas: StateFlow<Map<org.arviko.music.data.ListaAuto, List<Song>>> = songs.combine(plays) { s, p -> org.arviko.music.data.listasAutomaticas(s, p) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val topRecent: StateFlow<List<Pair<Song, Int>>> = dao.mostPlayedSince(System.currentTimeMillis() - 7 * 86_400_000L)
        .combine(byId) { list, map -> list.mapNotNull { p -> map[p.songId]?.let { it to p.total } } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = dao.playlists().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlistItems: StateFlow<List<PlaylistItem>> = dao.items().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun combineSongs(ids: kotlinx.coroutines.flow.Flow<List<Long>>): StateFlow<List<Song>> =
        ids.combine(byId) { list, map -> list.mapNotNull { map[it] } }
            .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun songsOf(playlistId: Long, items: List<PlaylistItem>, all: Map<Long, Song>): List<Song> =
        items.filter { it.playlistId == playlistId }.sortedBy { it.position }.mapNotNull { all[it.songId] }

    fun cancionesPorLista(items: List<PlaylistItem>, all: Map<Long, Song>): Map<Long, List<Song>> =
        items.groupBy { it.playlistId }.mapValues { (_, suyas) -> suyas.sortedBy { it.position }.mapNotNull { all[it.songId] } }

    private var mapa: Pair<List<Song>, Map<Long, Song>> = emptyList<Song>() to emptyMap()

    // Se calcula de la lista actual: [byId] se llena un instante después y las pantallas recién abiertas salían vacías.
    fun songMap(): Map<Long, Song> {
        val lista = songs.value
        if (mapa.first !== lista) mapa = lista to lista.associateBy { it.id }
        return mapa.second
    }

    /** También las de Telegram que suenan sin estar guardadas y las ocultas que se ponen desde su canal. */
    fun cancion(id: Long?): Song? = id?.let { songMap()[it] ?: library.ocultas.value.firstOrNull { s -> s.id == it } ?: org.arviko.music.data.Abiertas.cancion(it) ?: org.arviko.music.data.Muestras.cancion(it) ?: org.arviko.music.telegram.SinGuardar.cancion(it) }

    private var abriendo: kotlinx.coroutines.Job? = null

    fun abrirAudio(uri: android.net.Uri) {
        abriendo?.cancel()
        abriendo = viewModelScope.launch {
            val s = org.arviko.music.data.Abiertas.abrir(getApplication(), uri, library)
            if (s == null) { android.widget.Toast.makeText(getApplication(), "No pude abrir ese audio.", android.widget.Toast.LENGTH_LONG).show(); return@launch }
            player.play(listOf(s), 0)
            modoCarro = false
            resumenAbierto = null
            reproductorAbierto = true
        }
    }

    fun albumDe(song: Song): org.arviko.music.ui.Dest.Album {
        val a = org.arviko.music.data.albumesDe(songs.value.filter { it.album == song.album }).firstOrNull { song.id in it.ids }
        return org.arviko.music.ui.Dest.Album(a?.nombre ?: song.album.ifBlank { org.arviko.music.data.SIN_ALBUM }, a?.ids ?: setOf(song.id))
    }

    fun refresh() = viewModelScope.launch { hoy.value = java.time.LocalDate.now(); runCatching { library.repararFechas(); library.refresh() } }

    suspend fun ficha(song: Song) = org.arviko.music.data.leerFicha(getApplication(), dao, song)

    /** [letra] es null si no se tocó. */
    fun guardarCambios(cambio: org.arviko.music.data.SongEdit, letra: String?) = viewModelScope.launch {
        val sinAjuste = withContext(Dispatchers.IO) {
            dao.putSongEdit(cambio)
            val perdido = letra?.let { org.arviko.music.data.Letras.guardar(getApplication(), cambio.songId, it) } == true
            org.arviko.music.data.borrarFotosViejas(getApplication(), "${cambio.songId}", cambio.coverPath)
            perdido
        }
        if (sinAjuste) android.widget.Toast.makeText(getApplication(), "La letra cambió: el ajuste vuelve a cero.", android.widget.Toast.LENGTH_LONG).show()
        trasEditar(cambio.songId)
    }

    fun quitarCambios(songId: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.deleteSongEdit(songId); org.arviko.music.data.borrarFotosViejas(getApplication(), "$songId", null) }
        trasEditar(songId)
    }

    private suspend fun trasEditar(songId: Long) {
        library.refresh()
        songMap()[songId]?.let(player::actualizar)
    }

    fun toggleFavorite(song: Song) = viewModelScope.launch {
        if (song.id in favoriteIds.value) dao.removeFavorite(song.id) else dao.addFavorite(Favorite(song.id, System.currentTimeMillis()))
    }

    init { viewModelScope.launch(Dispatchers.IO) { runCatching { org.arviko.music.data.Abiertas.limpiar(getApplication()) } } }

    fun createPlaylist(name: String, songs: List<Song> = emptyList()) = viewModelScope.launch { crearLista(name, songs) }

    suspend fun crearLista(nombre: String, canciones: List<Song>): Long {
        val id = dao.insert(PlaylistEntity(name = nombre.trim()))
        if (canciones.isNotEmpty()) dao.appendToPlaylist(id, canciones.map { it.id })
        return id
    }

    val copia = kotlinx.coroutines.flow.MutableStateFlow<EstadoCopia?>(null)
    fun cerrarCopia() { copia.value = null }

    fun guardarCopia(destino: android.net.Uri) = conCopia("No se pudo guardar la copia. Mira si queda espacio y prueba en otra carpeta.") { it.guardar(destino); EstadoCopia.Guardada }
    fun recuperarCopia(origen: android.net.Uri) = conCopia("No se pudo leer ese archivo.") {
        val antes = library.ocultas.value.mapTo(HashSet()) { s -> s.id }
        val hecho = it.recuperar(origen)
        sacarDeLaCola(library.ocultas.value.map { s -> s.id }.filter { id -> id !in antes }.toSet())
        ponerAlDiaLaUltimaCola()
        EstadoCopia.Recuperada(hecho)
    }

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

    fun addToPlaylist(playlistId: Long, songs: List<Song>) = viewModelScope.launch { dao.ponerDePrimeras(playlistId, songs.map { it.id }) }
    fun removeFromPlaylist(playlistId: Long, quitar: Set<org.arviko.music.data.EnLista>) = viewModelScope.launch {
        val antes = dao.songIds(playlistId)
        dao.removeFromPlaylist(playlistId, quitar)
        deshacer.value = Deshacer(if (quitar.size == 1) "Quitada de la lista" else "${quitar.size} quitadas de la lista") { viewModelScope.launch { dao.ponerCanciones(playlistId, antes) } }
    }

    val deshacer = kotlinx.coroutines.flow.MutableStateFlow<Deshacer?>(null)

    fun quitarDeLaCola(indice: Int) = conColaDeshacible("Quitada de la cola") { player.removeAt(indice) }
    fun limpiarCola() = conColaDeshacible("Cola vacía") { player.clearQueue() }

    private fun conColaDeshacible(texto: String, hacer: () -> Unit) {
        val antes = player.state.value
        val canciones = antes.queueIds.mapNotNull(::cancion)
        val posicion = player.position()
        hacer()
        // Si falta alguna canción los puestos no cuadran: mejor no ofrecer una vuelta atrás que saldría distinta.
        if (canciones.size == antes.queueIds.size && canciones.isNotEmpty()) deshacer.value = Deshacer(texto) { player.restaurar(canciones, antes.currentIndex, posicion, antes.isPlaying, antes.recorrido) }
    }

    fun irA(destino: org.arviko.music.ui.Dest) { reproductorAbierto = false; if (pila.lastOrNull() != destino) pila += destino }

    /** Las que Android está preguntando si borrar. Si se gira el teléfono con la pregunta abierta, su respuesta se pierde. */
    var porBorrar: List<Song> = emptyList()

    fun mirarLoBorrado() {
        val estas = porBorrar.ifEmpty { return }
        viewModelScope.launch {
            val siguen = withContext(Dispatchers.IO) { org.arviko.music.data.Scanner.ids(getApplication()) } ?: return@launch
            val borradas = estas.filter { it.id !in siguen }
            if (borradas.isNotEmpty() && porBorrar === estas) { porBorrar = emptyList(); trasBorrar(borradas) }
        }
    }

    fun trasBorrar(songs: List<Song>) {
        player.quitar(songs.map { it.id })
        viewModelScope.launch { refresh().join(); ponerAlDiaLaUltimaCola() }
    }

    val ocultas: StateFlow<List<Song>> = library.ocultas

    fun ocultar(canciones: List<Song>) {
        val cuales = canciones.filter { !it.sinGuardar }.distinctBy { it.id }.ifEmpty { return }
        val apuntadas = cuales.map(library::paraOcultar) - Ocultos.estado.value.canciones.toSet()
        ocultando(cuales.mapTo(HashSet()) { it.id }, if (cuales.size == 1) "«${cuales[0].title}» oculta. Sigue en tu teléfono" else "${cuales.size} canciones ocultas. Siguen en tu teléfono", { Ocultos.ocultar(apuntadas) }) { Ocultos.mostrar(apuntadas) }
    }

    /** Con todo lo que tenga dentro. */
    fun ocultarCarpeta(ruta: String) {
        val antes = Ocultos.estado.value.carpetas
        if (ruta in antes.enteras) return
        val esta = CarpetasOcultas(setOf(ruta))
        ocultando(songs.value.filter(esta::tapa).mapTo(HashSet()) { it.id }, "Carpeta «${nombreDeCarpeta(ruta)}» oculta. Sigue en tu teléfono", { Ocultos.ocultarCarpeta(ruta) }) {
            Ocultos.mostrarCarpeta(ruta)
            if (ruta in antes.sueltas) Ocultos.poner(Ocultos.estado.value.let { e -> e.copy(carpetas = e.carpetas.copy(sueltas = e.carpetas.sueltas + ruta)) })
        }
    }

    fun mostrar(cancion: CancionOculta) { Ocultos.mostrar(listOf(cancion)); refresh() }
    fun mostrarCarpeta(ruta: String) { Ocultos.mostrarCarpeta(ruta); refresh() }
    fun mostrarTodo() {
        val antes = Ocultos.estado.value
        Ocultos.poner(LoOculto())
        refresh()
        deshacer.value = Deshacer("Todo vuelve a estar a la vista") {
            Ocultos.poner(antes)
            viewModelScope.launch { refresh().join(); sacarDeLaCola(library.ocultas.value.mapTo(HashSet()) { it.id }); ponerAlDiaLaUltimaCola() }
        }
    }

    private fun ocultando(ids: Set<Long>, texto: String, ocultar: () -> Unit, mostrar: () -> Unit) {
        val antes = player.state.value
        val canciones = antes.queueIds.mapNotNull(::cancion)
        val posicion = player.position()
        val ultima = UltimaCola(getApplication()).apuntada()
        val estaba = sacarDeLaCola(ids)
        ocultar()
        deshacer.value = Deshacer(texto) {
            mostrar()
            if (estaba && canciones.size == antes.queueIds.size) devolverALaCola(antes, canciones, posicion, ids)
            viewModelScope.launch {
                refresh().join()
                if (!estaba) UltimaCola(getApplication()).let { c -> if (c.apuntada() != ultima) { c.apuntar(ultima); WidgetMusic.ensenar(getApplication(), cancion(ultima.ids.getOrNull(ultima.indice))) } }
            }
        }
        viewModelScope.launch { refresh().join(); ponerAlDiaLaUltimaCola() }
    }

    private fun sacarDeLaCola(ids: Set<Long>): Boolean = player.state.value.queueIds.any { it in ids }.also { if (it) player.quitar(ids.toList()) }

    // Si la oculta no era la que sonaba, la música pudo avanzar mientras tanto: se devuelve lo demás sin mover lo que suena.
    private fun devolverALaCola(antes: org.arviko.music.player.PlayerState, canciones: List<Song>, posicion: Long, ocultas: Set<Long>) {
        val ahora = player.state.value
        val otra = if (antes.currentId in ocultas || ahora.currentId == antes.currentId) -1 else canciones.indexOfFirst { it.id == ahora.currentId }
        if (otra >= 0) player.restaurar(canciones, otra, player.position(), ahora.isPlaying, antes.recorrido)
        else player.restaurar(canciones, antes.currentIndex, posicion, antes.isPlaying, antes.recorrido)
    }

    private suspend fun ponerAlDiaLaUltimaCola() {
        if (player.state.value.queueIds.isNotEmpty()) return
        val ultima = UltimaCola(getApplication())
        val id = ultima.ids.getOrNull(ultima.indice) ?: return
        if (id in songMap()) return
        val queda = ultima.recuperar(songMap())
        if (queda != null) ultima.guardar(queda.canciones.map { it.id }, queda.indice, queda.posicionMs, queda.orden)
        WidgetMusic.ensenar(getApplication(), queda?.let { it.canciones[it.indice] })
    }

    fun ordenarCanciones(playlistId: Long, orden: List<org.arviko.music.data.EnLista>) = viewModelScope.launch { dao.ordenarCanciones(playlistId, orden) }
    fun ordenarListas(ids: List<Long>) = viewModelScope.launch { dao.ordenarListas(ids) }
    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch { dao.rename(id, name.trim()) }
    fun deletePlaylist(id: Long) = viewModelScope.launch { org.arviko.music.data.borrarLista(getApplication(), dao, id) }
    fun ponerFotoDeLista(id: Long, foto: android.net.Uri) = viewModelScope.launch {
        try { org.arviko.music.data.ponerFotoDeLista(getApplication(), dao, id, foto) }
        catch (e: org.arviko.music.data.FotoNoValida) { android.widget.Toast.makeText(getApplication(), e.message, android.widget.Toast.LENGTH_LONG).show() }
    }
    fun ponerFotoDeFondo(foto: android.net.Uri) = viewModelScope.launch {
        try { org.arviko.music.data.ponerFotoDeFondo(getApplication(), foto) }
        catch (e: org.arviko.music.data.FotoNoValida) { android.widget.Toast.makeText(getApplication(), e.message, android.widget.Toast.LENGTH_LONG).show() }
    }
    fun quitarFotoDeFondo() = viewModelScope.launch { org.arviko.music.data.quitarFotoDeFondo(getApplication()) }
    fun quitarFotoDeLista(id: Long) = viewModelScope.launch { org.arviko.music.data.quitarFotoDeLista(getApplication(), dao, id) }
    fun clearHistory() = viewModelScope.launch { dao.clearHistory() }
}
