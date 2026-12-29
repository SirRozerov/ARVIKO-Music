package org.arviko.music.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song
import org.arviko.music.data.enOrden

/** Todas las canciones para marcar las que entran en la lista; las que ya están dentro salen marcadas y no se tocan. */
@Composable
fun AnadirCancionesScreen(vm: MusicViewModel, listaId: Long, onBack: () -> Unit) {
    val todas by vm.songs.collectAsState()
    val listas by vm.playlists.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val orden by org.arviko.music.data.Settings.ordenPistas.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val nombre = listas.firstOrNull { it.id == listaId }?.name.orEmpty()
    val dentro = remember(items, listaId) { items.filter { it.playlistId == listaId }.map { it.songId }.toSet() }
    var elegidas by remember { mutableStateOf(emptyList<Song>()) }
    val ids = remember(elegidas) { elegidas.map { it.id }.toSet() }
    var busca by remember { mutableStateOf("") }
    val conTexto = remember(todas, orden) { todas.enOrden(orden).map { it to fold("${it.title} ${it.artist} ${it.album}") } }
    val q = fold(busca.trim())
    val vistas = remember(conTexto, q) { conTexto.filter { q in it.second }.map { it.first } }

    CabeceraQueSeVa({
        BackHeader(if (nombre.isBlank()) "Añadir canciones" else "Añadir a «$nombre»", onBack = onBack)
        CampoTexto(
            busca, { busca = it }, if (anchoUtil() < 330f) "Buscar" else "Buscar canción o artista", Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp), Ico.Search,
            alFinal = { if (busca.isNotEmpty()) IconButton({ busca = "" }) { Icon(Ico.Close, "Borrar", tint = TextSoft, modifier = Modifier.size(18.dp)) } },
        )
    }) {
        Box(Modifier.fillMaxSize()) {
            if (vistas.isEmpty()) PantallaVacia(Ico.Search, if (q.isEmpty()) "No hay canciones en el teléfono." else "No encontré nada para «$busca».")
            else LazyColumn(contentPadding = PaddingValues(bottom = finDeLista() + 72.dp)) {
                items(vistas.size, key = { vistas[it].id }) { i ->
                    val s = vistas[i]
                    val ya = s.id in dentro
                    val alternar = { if (!ya) elegidas = if (s.id in ids) elegidas.filter { it.id != s.id } else elegidas + s }
                    SongRow(
                        s, isCurrent = false, selecting = true, selected = ya || s.id in ids, isFavorite = false,
                        onClick = alternar, onLongClick = alternar, onFavorite = {}, dato = if (ya) "Ya está" else null,
                        modifier = if (ya) Modifier.alpha(0.5f) else Modifier,
                    )
                }
            }
            if (elegidas.isNotEmpty()) PrimaryButton(
                "Añadir ${plural(elegidas.size, "canción", "canciones")}", Ico.Plus,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = LocalAltoInferior.current + 8.dp).heightIn(min = 50.dp),
            ) {
                vm.addToPlaylist(listaId, elegidas)
                avisarAnadidas(context, elegidas.size, nombre)
                onBack()
            }
        }
    }
}
