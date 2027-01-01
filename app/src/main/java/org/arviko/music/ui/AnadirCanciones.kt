package org.arviko.music.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song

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
    var ids by rememberSaveable { mutableStateOf(longArrayOf()) }
    val marcadas = remember(ids) { ids.toSet() }
    val elegidas = remember(ids, todas) { val porId = todas.associateBy { it.id }; ids.toList().mapNotNull { porId[it] } }
    var busca by rememberSaveable { mutableStateOf("") }
    val q = fold(busca.trim())
    val vistas = remember(todas, orden, q) { org.arviko.music.data.Catalogo.de(todas).enOrden(orden, q) }
    val porMarcar = remember(vistas, dentro) { vistas.map { it.id }.filter { it !in dentro } }
    val todasMarcadas = remember(porMarcar, marcadas) { marcadas.containsAll(porMarcar) }

    CabeceraQueSeVa({
        BackHeader(if (nombre.isBlank()) "Añadir canciones" else "Añadir a «$nombre»", onBack = onBack)
        CampoTexto(
            busca, { busca = it }, if (anchoUtil() < 330f) "Buscar" else "Buscar canción o artista", Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp), Ico.Search,
            alFinal = { if (busca.isNotEmpty()) IconButton({ busca = "" }) { Icon(Ico.Close, "Borrar", tint = TextSoft, modifier = Modifier.size(18.dp)) } },
        )
        if (q.isNotEmpty() && porMarcar.size > 1) TextButton(
            {
                val deLaBusqueda = porMarcar.toSet()
                ids = if (todasMarcadas) ids.filter { it !in deLaBusqueda }.toLongArray() else ids + porMarcar.filter { it !in marcadas }
            },
            Modifier.padding(start = 8.dp),
        ) { Text(if (todasMarcadas) "Quitar la selección" else "Seleccionar todas (${porMarcar.size})") }
    }) {
        Box(Modifier.fillMaxSize()) {
            if (vistas.isEmpty()) PantallaVacia(Ico.Search, if (q.isEmpty()) "No hay canciones en el teléfono." else "No encontré nada para «$busca».")
            else LazyColumn(contentPadding = PaddingValues(bottom = finDeLista() + 72.dp)) {
                items(vistas.size, key = { vistas[it].id }, contentType = { "cancion" }) { i ->
                    val s = vistas[i]
                    val ya = s.id in dentro
                    val alternar = { if (!ya) ids = if (s.id in marcadas) ids.filter { it != s.id }.toLongArray() else ids + s.id }
                    SongRow(
                        s, isCurrent = false, selecting = true, selected = ya || s.id in marcadas, isFavorite = false,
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
