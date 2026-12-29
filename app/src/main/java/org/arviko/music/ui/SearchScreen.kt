package org.arviko.music.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song
import java.text.Normalizer

internal fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

@Composable
fun SearchScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    val q = fold(query.trim())
    val tracks = remember(q, songs) { if (q.isEmpty()) emptyList() else songs.filter { fold(it.title).contains(q) || fold(it.artist).contains(q) || fold(it.album).contains(q) } }
    val artists = remember(q, songs) { if (q.isEmpty()) emptyList() else org.arviko.music.data.artistasDe(songs).map { it.nombre }.filter { fold(it).contains(q) } }
    val albums = remember(q, songs) { if (q.isEmpty()) emptyList() else org.arviko.music.data.albumesDe(songs).filter { fold(it.nombre).contains(q) } }
    val playlists by vm.playlists.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val listas = remember(q, playlists) { if (q.isEmpty()) emptyList() else playlists.filter { fold(it.name).contains(q) } }
    val porLista = remember(items, songs) { vm.cancionesPorLista(items, vm.songMap()) }
    val favoritas by vm.favoriteIds.collectAsState()
    val estado by vm.player.state.collectAsState()
    var menu by remember { mutableStateOf<Song?>(null) }
    var showAllTracks by remember { mutableStateOf(false) }

    CabeceraQueSeVa({
        BackHeader("Buscar", onBack = onBack)
        CampoTexto(
            query, { query = it; showAllTracks = false }, if (anchoUtil() < 200f) "Buscar" else if (anchoUtil() < 330f) "Buscar música" else "Canciones, artistas, álbumes, listas",
            Modifier.fillMaxWidth().padding(horizontal = 14.dp), Ico.Search, alFinal = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Ico.Close, "Borrar", tint = TextSoft, modifier = Modifier.size(18.dp)) } },
        )
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Todo", "Pistas", "Artistas", "Álbumes", "Listas").forEachIndexed { i, l -> Pill(l, filter == i) { filter = i } }
        }
    }) {
        if (q.isEmpty()) Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = finDeLista())) { EmptyState(Ico.Search, "Escribe para buscar en tu música.", mood = MascotMood.Searching) }
        else if (tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && listas.isEmpty()) PantallaVacia(Ico.Search, "No encontré nada para «$query».")
        else LazyColumn(contentPadding = PaddingValues(bottom = finDeLista())) {
            if (filter == 0 || filter == 4) if (listas.isNotEmpty()) {
                item { SectionTitle("Listas") }
                items(if (filter == 0) listas.take(4) else listas, key = { "l${it.id}" }) { l -> ResultRow(Ico.List, l.name, plural(porLista[l.id].orEmpty().size, "pista", "pistas")) { onOpen(Dest.Playlist(l.id)) } }
            }
            if (filter == 0 || filter == 2) if (artists.isNotEmpty()) {
                item { SectionTitle("Artistas") }
                items(if (filter == 0) artists.take(4) else artists, key = { "a$it" }) { a -> ResultRow(Ico.Person, a, "Artista") { onOpen(Dest.Artist(a)) } }
            }
            if (filter == 0 || filter == 3) if (albums.isNotEmpty()) {
                item { SectionTitle("Álbumes") }
                items(if (filter == 0) albums.take(4) else albums, key = { "b${it.clave}" }) { a -> ResultRow(Ico.Gallery, a.nombre, "Álbum · ${a.artista}") { onOpen(Dest.Album(a.nombre, a.ids)) } }
            }
            if (filter == 0 || filter == 1) if (tracks.isNotEmpty()) {
                item { SectionTitle("Pistas") }
                val shown = if (filter == 0 && !showAllTracks) tracks.take(8) else tracks
                items(shown, key = { "t${it.id}" }, contentType = { "cancion" }) { s ->
                    SongRow(
                        s, isCurrent = s.id == estado.currentId, sonando = estado.isPlaying, selecting = false, selected = false, isFavorite = s.id in favoritas,
                        onClick = { vm.player.play(tracks, tracks.indexOf(s)) }, onLongClick = { menu = s }, onFavorite = { vm.toggleFavorite(s) }, onMore = { menu = s },
                    )
                }
                if (filter == 0 && tracks.size > 8 && !showAllTracks) item { TextButton({ showAllTracks = true }, Modifier.padding(start = 8.dp)) { Text("Ver todo (${tracks.size})") } }
            }
        }
    }
    menu?.let { MenuDeCancion(it, vm, { menu = null }) }
}

@Composable
private fun ResultRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.5.dp).clip(FormaFila).background(Card).aparecer(0).pulsable().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = ArvikoBlueSoft, modifier = Modifier.size(19.dp))
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
