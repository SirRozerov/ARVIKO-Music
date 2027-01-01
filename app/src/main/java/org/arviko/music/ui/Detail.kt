package org.arviko.music.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.arviko.music.data.enOrdenDeDisco
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song
import org.arviko.music.data.claveDeArtista

sealed interface Dest {
    data class Artist(val name: String) : Dest
    data class Playlist(val id: Long) : Dest
    data class AnadirALista(val id: Long) : Dest
    data object Favorites : Dest
    data object History : Dest
    data object MostPlayed : Dest
    data object Queue : Dest
    data object Settings : Dest
    data object Sound : Dest
    data object Import : Dest
    data object Albums : Dest
    data object Search : Dest
    data object Telegram : Dest
    data object Artistas : Dest
    data class VerArtista(val artista: org.arviko.music.acerca.Artista) : Dest
    data class TelegramChat(val chatId: Long, val titulo: String) : Dest
    data object Folders : Dest
    data object Repetidas : Dest
    data object Ocultos : Dest
    data object Compartir : Dest
    data object Apariencia : Dest
    data object Tienda : Dest
    data object Regalos : Dest
    data class VerPremio(val premio: org.arviko.music.data.Premio) : Dest
    data object Actualizaciones : Dest
    data class Resumen(val periodo: org.arviko.music.data.Periodo) : Dest
    data class Album(val name: String, val ids: Set<Long>) : Dest
    data class Folder(val path: String) : Dest
    data class Auto(val lista: org.arviko.music.data.ListaAuto) : Dest
    data object Logros : Dest
    data object ResumenesAnteriores : Dest
    data object Licencias : Dest
    data object Videos : Dest
    data class ListaRecibida(val lista: org.arviko.music.data.ListaCompartida) : Dest
}

@Composable
fun DetailScreen(dest: Dest, vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val top by vm.mostPlayed.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val automaticas by vm.automaticas.collectAsState()
    var compartiendo by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val playlist = (dest as? Dest.Playlist)?.let { d -> playlists.firstOrNull { it.id == d.id } }
    val title = when (dest) {
        is Dest.Artist -> dest.name
        is Dest.Playlist -> playlist?.name ?: "Lista"
        Dest.Favorites -> "Favoritos"
        Dest.History -> "Historial"
        Dest.MostPlayed -> "Más reproducido"
        is Dest.Album -> dest.name
        is Dest.Auto -> dest.lista.nombre
        is Dest.Folder -> dest.path.trimEnd('/').substringAfterLast('/')
        else -> ""
    }
    val list: List<Song> = remember(dest, songs, items, favorites, history, top, automaticas) { when (dest) {
        is Dest.Artist -> claveDeArtista(dest.name).let { k -> org.arviko.music.data.Catalogo.de(songs).artistas.firstOrNull { it.clave == k }?.canciones.orEmpty() }
        is Dest.Playlist -> vm.songsOf(dest.id, items, vm.songMap())
        Dest.Favorites -> favorites
        Dest.History -> history
        Dest.MostPlayed -> top
        is Dest.Auto -> automaticas[dest.lista].orEmpty()
        is Dest.Album -> org.arviko.music.data.Catalogo.de(songs).albumes.filter { it.nombre == dest.name }.maxByOrNull { a -> dest.ids.count { it in a.ids } }?.takeIf { a -> dest.ids.any { it in a.ids } }?.canciones.orEmpty().enOrdenDeDisco()
        is Dest.Folder -> songs.filter { it.path.substringBeforeLast('/', "") + "/" == dest.path || it.path.substringBeforeLast('/', "") == dest.path.trimEnd('/') }
        else -> emptyList()
    } }
    val carpeta = if (dest is Dest.Folder) list.firstOrNull()?.let { org.arviko.music.data.carpetaDe(it.path) } else null
    val ocultarCarpeta = rememberOcultarCarpeta(vm, onBack)
    val lado = if (anchoUtil() < 280f) 64.dp else 92.dp
    val cabecera: @Composable () -> Unit = {
        Column {
            BackHeader("", onBack = onBack)
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (dest is Dest.Artist) CoverArtDe(list, lado, androidx.compose.foundation.shape.CircleShape)
                else Collage(list, lado, androidx.compose.foundation.shape.RoundedCornerShape(16.dp), playlist?.portada)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(plural(list.size, "pista", "pistas") + " · " + formatTotal(list.sumOf { it.durationMs }), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
                    if (dest is Dest.Auto) Text(dest.lista.explica, Modifier.padding(top = 2.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (list.isNotEmpty()) PrimaryButton("Reproducir", Ico.Play) { vm.player.enOrden(list) }
                if (list.isNotEmpty()) SecondaryButton("Mezclar", Ico.Shuffle) { vm.player.mezclar(list) }
                if (dest is Dest.Playlist) {
                    if (list.isEmpty()) PrimaryButton("Añadir canciones", Ico.Plus) { onOpen(Dest.AnadirALista(dest.id)) }
                    else SecondaryButton("Añadir canciones", Ico.Plus) { onOpen(Dest.AnadirALista(dest.id)) }
                }
                if (carpeta != null) TextButton({ ocultarCarpeta(carpeta) }) { Text("Ocultar carpeta") }
                if (dest is Dest.History && list.isNotEmpty()) TextButton({ borrando = true }) { Text("Borrar") }
                if (list.isNotEmpty() && (dest is Dest.Playlist || dest is Dest.Favorites || dest is Dest.Auto)) TextButton({ compartiendo = true }) { Text("Compartir") }
                if (list.isNotEmpty() && dest is Dest.Auto) TextButton({ guardando = true }) { Text("Guardar como lista") }
                if (dest is Dest.Playlist) {
                    TextButton({ renaming = true }) { Text("Renombrar") }
                    TextButton({ deleting = true }) { Text("Eliminar") }
                }
            }
        }
    }
    val dentro = cabeceraEstorba()
    Column {
        if (!dentro) cabecera()
        SongList(
            list, vm, header = if (dentro) cabecera else null,
            empty = if (dest is Dest.Playlist) "Esta lista está vacía. Toca «Añadir canciones» para llenarla." else "No hay canciones aquí todavía.",
            onReorder = (dest as? Dest.Playlist)?.let { d -> { orden -> vm.ordenarCanciones(d.id, orden) } },
            onRemove = (dest as? Dest.Playlist)?.let { d -> { quitar -> vm.removeFromPlaylist(d.id, quitar) } },
        )
    }
    if (compartiendo) CompartirListaHoja(title, list) { compartiendo = false }
    val avisos = androidx.compose.ui.platform.LocalContext.current
    if (guardando) NameDialog("Guardar como lista", title, { guardando = false }) { vm.createPlaylist(it, list); guardando = false; android.widget.Toast.makeText(avisos, "Guardada en Listas", android.widget.Toast.LENGTH_SHORT).show() }
    if (borrando) AlertDialog(
        containerColor = CardHigh,
        onDismissRequest = { borrando = false },
        title = { Text("¿Borrar el historial?") },
        text = { Text("También se vacían «Más reproducido», «Tus números» y tus resúmenes. No se puede deshacer. Tus canciones no se tocan.") },
        confirmButton = { TextButton({ vm.clearHistory(); borrando = false }) { Text("Borrar") } },
        dismissButton = { TextButton({ borrando = false }) { Text("Cancelar") } },
    )
    if (renaming && playlist != null) NameDialog("Renombrar lista", playlist.name, { renaming = false }) { vm.renamePlaylist(playlist.id, it); renaming = false }
    if (deleting && playlist != null) EliminarLista(playlist.name, { deleting = false }) { vm.deletePlaylist(playlist.id); deleting = false; onBack() }
}
