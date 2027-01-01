package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.carpetaDe
import org.arviko.music.data.enOrdenDeDisco
import org.arviko.music.data.nombreDeCarpeta

@Composable
fun AlbumsScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    val albums = remember(songs) { org.arviko.music.data.Catalogo.de(songs).albumes }
    Column {
        BackHeader("Álbumes", onBack = onBack)
        val rejilla = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        val entrando = rememberEntrando(rejilla, albums.isNotEmpty())
        LazyVerticalGrid(GridCells.Adaptive(minOf(112 * letraGrande(), 190f).dp), state = rejilla, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = finDeLista()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            itemsIndexed(albums, key = { _, a -> a.clave }, contentType = { _, _ -> "album" }) { i, a ->
                val list = a.canciones
                Column(
                    Modifier.clip(FormaCaja).aparecer(i, entrando).pulsable().clickable { onOpen(Dest.Album(a.nombre, a.ids)) },
                ) {
                    Box {
                        CoverFillDe(list, 300, Modifier.fillMaxWidth().aspectRatio(1f), FormaCaja)
                        // Se ve de 32 pero se toca en 48, para no fallar con el dedo.
                        Box(Modifier.align(Alignment.BottomEnd).size(48.dp).clip(CircleShape).clickable { vm.player.enOrden(list.enOrdenDeDisco()) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(32.dp).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f), CircleShape), contentAlignment = Alignment.Center) { Icon(Ico.Play, "Reproducir", tint = Color.White, modifier = Modifier.size(15.dp)) }
                        }
                    }
                    Text(a.nombre, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, top = 8.dp))
                    Text(a.artista, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 2.dp))
                    Text(plural(list.size, "pista", "pistas"), color = TextSoft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
                }
            }
        }
    }
}

@Composable
fun FoldersScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    val folders = remember(songs) { org.arviko.music.data.Catalogo.de(songs).carpetas }
    val ocultar = rememberOcultarCarpeta(vm)
    Column {
        BackHeader("Carpetas", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(folders, key = { it.first }, contentType = { "carpeta" }) { (path, list) ->
                val ruta = carpetaDe(list.first().path)
                Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).pulsable().clickable { onOpen(Dest.Folder(path)) }.padding(start = 7.dp, end = if (ruta == null) 14.dp else 2.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoverArtDe(list, 48.dp, RoundedCornerShape(10.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(path.trimEnd('/').substringAfterLast('/').ifBlank { "Raíz" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(path.ifBlank { "/" }, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(plural(list.size, "pista", "pistas"), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    if (ruta != null) IconButton({ ocultar(ruta) }, Modifier.size(44.dp)) { Icon(Ico.OjoTachado, "Ocultar carpeta ${nombreDeCarpeta(ruta)}", tint = TenueIcono, modifier = Modifier.size(19.dp)) }
                }
            }
        }
    }
}
