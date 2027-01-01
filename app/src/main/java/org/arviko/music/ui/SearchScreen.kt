package org.arviko.music.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song

internal fun fold(s: String) = org.arviko.music.data.sinTildes(s)

@Composable
fun SearchScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val q = fold(query.trim())
    val hallado = remember(q, songs) { org.arviko.music.data.Catalogo.de(songs).buscar(q) }
    val tracks = hallado.pistas
    val artists = hallado.artistas
    val albums = hallado.albumes
    val playlists by vm.playlists.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val listas = remember(q, playlists) { if (q.isEmpty()) emptyList() else playlists.filter { fold(it.name).contains(q) } }
    val porLista = remember(items, songs) { vm.cancionesPorLista(items, vm.songMap()) }
    val favoritas by vm.favoriteIds.collectAsState()
    val estado by vm.player.state.collectAsState()
    var menu by remember { mutableStateOf<Song?>(null) }
    var showAllTracks by rememberSaveable { mutableStateOf(false) }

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
        else if (listOf(tracks + artists + albums + listas, tracks, artists, albums, listas)[filter].isEmpty()) PantallaVacia(Ico.Search, "No encontré nada para «$query».")
        else LazyColumn(contentPadding = PaddingValues(bottom = finDeLista())) {
            if (filter == 0 || filter == 4) if (listas.isNotEmpty()) {
                item { SectionTitle("Listas") }
                items(if (filter == 0) listas.take(4) else listas, key = { "l${it.id}" }, contentType = { "resultado" }) { l -> ResultRow(l.name, plural(porLista[l.id].orEmpty().size, "pista", "pistas"), { Collage(porLista[l.id].orEmpty(), 40.dp, RoundedCornerShape(9.dp), l.portada) }) { onOpen(Dest.Playlist(l.id)) } }
            }
            if (filter == 0 || filter == 2) if (artists.isNotEmpty()) {
                item { SectionTitle("Artistas") }
                items(if (filter == 0) artists.take(4) else artists, key = { "a${it.clave}" }, contentType = { "resultado" }) { a -> ResultRow(a.nombre, "Artista", { CoverArtDe(a.canciones, 40.dp, CircleShape) }) { onOpen(Dest.Artist(a.nombre)) } }
            }
            if (filter == 0 || filter == 3) if (albums.isNotEmpty()) {
                item { SectionTitle("Álbumes") }
                items(if (filter == 0) albums.take(4) else albums, key = { "b${it.clave}" }, contentType = { "resultado" }) { a -> ResultRow(a.nombre, "Álbum · ${a.artista}", { CoverArtDe(a.canciones, 40.dp, RoundedCornerShape(9.dp)) }) { onOpen(Dest.Album(a.nombre, a.ids)) } }
            }
            if (filter == 0 || filter == 1) if (tracks.isNotEmpty()) {
                item { SectionTitle("Pistas") }
                val shown = if (filter == 0 && !showAllTracks) tracks.take(8) else tracks
                itemsIndexed(shown, key = { _, s -> "t${s.id}" }, contentType = { _, _ -> "cancion" }) { i, s ->
                    SongRow(
                        s, isCurrent = s.id == estado.currentId, sonando = estado.isPlaying, selecting = false, selected = false, isFavorite = s.id in favoritas,
                        onClick = { vm.player.play(tracks, i) }, onLongClick = { menu = s }, onFavorite = { vm.toggleFavorite(s) }, onMore = { menu = s }, vuela = true,
                    )
                }
                if (filter == 0 && tracks.size > 8 && !showAllTracks) item { TextButton({ showAllTracks = true }, Modifier.padding(start = 8.dp)) { Text("Ver todo (${tracks.size})") } }
            }
        }
    }
    menu?.let { MenuDeCancion(it, vm, { menu = null }) }
}

@Composable
private fun ResultRow(title: String, subtitle: String, foto: @Composable () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.5.dp).clip(FormaFila).background(Card).aparecer(0).pulsable().clickable(onClick = onClick).heightIn(min = 54.dp).padding(start = 7.dp, end = 14.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        foto()
        Column(Modifier.padding(start = 13.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
