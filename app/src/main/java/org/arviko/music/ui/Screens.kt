package org.arviko.music.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.OrdenPistas
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.arviko.music.data.artistasDe
import org.arviko.music.data.enOrden

@Composable
fun HomeScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val recent by vm.history.collectAsState()
    val often by vm.often.collectAsState()
    val featured by vm.topRecent.collectAsState()
    val added = remember(songs) { songs.sortedByDescending { it.addedAt }.take(25) }
    val mix = remember(songs) { songs.shuffled(java.util.Random(java.time.LocalDate.now().toEpochDay())).take(15) }

    LazyColumn(contentPadding = PaddingValues(bottom = finDeLista())) {
        item {
            Cabecera("ARVIKO Music", subtitulo = plural(songs.size, "canción", "canciones") + " contigo", mascota = true) { BuscarYAjustes(onOpen) }
            FilaDeBotones(listOf("Mezclar todo", "Reproducir"), Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp), hueco = 8.dp) { m ->
                PrimaryButton("Mezclar todo", Ico.Shuffle, m) { if (songs.isNotEmpty()) vm.player.play(songs.shuffled(), 0) }
                SecondaryButton("Reproducir", Ico.Play, m) { if (songs.isNotEmpty()) vm.player.play(songs, 0) }
            }
        }
        item {
            TarjetaVersionNueva()
            TusNumerosCard(vm) { onOpen(Dest.Resumen(it)) }
        }
        if (songs.isEmpty()) item { EmptyState(Ico.Note, "No encontré música en el teléfono. Copia canciones y vuelve a abrir la app.", mood = MascotMood.Searching) }
        else item {
            SectionTitle("Mezclas")
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val mixes = listOf("Mezcla de hoy" to mix, "Recién agregadas" to added, "Las que más pones" to often.take(30), "Tus favoritas" to favorites.take(30))
                items(mixes.filter { it.second.isNotEmpty() }, key = { it.first }) { (name, list) -> TarjetaMezcla(name, list) { vm.player.play(list, 0) } }
            }
        }
        estante("Escuchado recientemente", recent.take(15), vm) { onOpen(Dest.History) }
        if (featured.isNotEmpty()) {
            item { SectionTitle("Destacadas esta semana", onMas = { onOpen(Dest.Resumen(org.arviko.music.data.Periodo.Semana)) }) }
            val lista = featured.take(5).map { it.first }
            items(lista.size, key = { "destacada${lista[it].id}" }) { i -> FilaDestacada(lista, i, plural(featured[i].second, "vez", "veces"), vm) }
        }
        estante("Las que más pones", often.take(15), vm) { onOpen(Dest.MostPlayed) }
        estante("Tus favoritas", favorites.take(15), vm) { onOpen(Dest.Favorites) }
    }
}

@Composable
private fun RowScope.BuscarYAjustes(onOpen: (Dest) -> Unit) {
    BotonCabecera(Ico.Search, "Buscar") { onOpen(Dest.Search) }
    BotonCabecera(Ico.Settings, "Ajustes") { onOpen(Dest.Settings) }
}

@Composable
private fun TarjetaMezcla(nombre: String, lista: List<Song>, alTocar: () -> Unit) {
    val ancho = (186 * letraGrande().coerceAtMost(1.35f)).dp
    Column(Modifier.width(ancho).aparecer(0).pulsable().clickable(remember { MutableInteractionSource() }, null, onClick = alTocar)) {
        Box(Modifier.fillMaxWidth().height(104.dp).clip(FormaFila)) {
            CoverFillDe(lista, 420, Modifier.fillMaxSize())
            Row(
                Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(RoundedCornerShape(7.dp)).background(Black.copy(alpha = 0.72f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ico.Play, null, tint = Color.White, modifier = Modifier.size(9.dp))
                Text(lista.size.toString(), Modifier.padding(start = 5.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(nombre, Modifier.padding(top = 7.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(lista.map { it.artist }.distinct().take(3).joinToString(", ").ifBlank { " " }, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.estante(titulo: String, lista: List<Song>, vm: MusicViewModel, onMas: () -> Unit) {
    if (lista.isEmpty()) return
    item(key = titulo) {
        SectionTitle(titulo, onMas = onMas)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lista.size, key = { "$titulo-${lista[it].id}" }) { i ->
                val s = lista[i]
                Column(Modifier.width(104.dp).aparecer(i).pulsable().clickable(remember { MutableInteractionSource() }, null) { vm.player.play(lista, i) }) {
                    CoverArt(s, 104.dp, RoundedCornerShape(11.dp))
                    Text(s.title, Modifier.padding(top = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp))
                    Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp))
                }
            }
        }
    }
}

@Composable
private fun FilaDestacada(lista: List<Song>, i: Int, veces: String, vm: MusicViewModel) {
    val player by vm.player.state.collectAsState()
    var menu by remember { mutableStateOf(false) }
    val s = lista[i]
    SongRow(
        s, isCurrent = s.id == player.currentId, sonando = player.isPlaying, selecting = false, selected = false, isFavorite = false,
        onClick = { vm.player.play(lista, i) }, onLongClick = { menu = true }, onFavorite = {}, onMore = { menu = true }, modifier = Modifier.aparecer(i), dato = veces,
    )
    if (menu) MenuDeCancion(s, vm, { menu = false })
}

@Composable
fun TracksScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val orden by Settings.ordenPistas.collectAsState()
    val shown = remember(songs, orden) { songs.enOrden(orden) }
    var eligiendo by remember { mutableStateOf(false) }
    SongList(shown, vm, header = {
        Column {
            Cabecera("Pistas", songs.size) { BuscarYAjustes(onOpen) }
            FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Mezclar", Ico.Shuffle, Modifier.heightIn(min = 36.dp)) { if (shown.isNotEmpty()) vm.player.play(shown.shuffled(), 0) }
                    FilledTonalButton({ if (shown.isNotEmpty()) vm.player.play(shown, 0) }, Modifier.size(42.dp, 48.dp).padding(vertical = 6.dp).pulsable(), shape = FormaFila, colors = GrisBoton(), contentPadding = PaddingValues(0.dp)) {
                        Icon(Ico.Play, "Reproducir en orden", modifier = Modifier.size(14.dp))
                    }
                }
                Box {
                    FilledTonalButton({ eligiendo = true }, Modifier.heightIn(min = 36.dp).pulsable(), shape = FormaFila, colors = GrisBoton(), contentPadding = PaddingValues(start = 14.dp, end = 10.dp)) {
                        TextoAjustado(orden.nombre, MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp))
                        Icon(Ico.Down, "Cambiar el orden", modifier = Modifier.padding(start = 6.dp).size(15.dp))
                    }
                    DropdownMenu(eligiendo, { eligiendo = false }, containerColor = CardHigh, shape = FormaCaja) {
                        OrdenPistas.entries.forEach { o ->
                            DropdownMenuItem({ Text(o.nombre, color = if (o == orden) ArvikoBlueSoft else TextMain) }, onClick = { Settings.setOrdenPistas(o); eligiendo = false },
                                trailingIcon = if (o == orden) ({ Icon(Ico.Check, null, tint = ArvikoBlueSoft, modifier = Modifier.size(18.dp)) }) else null)
                        }
                    }
                }
            }
        }
    })
}

@Composable
fun ArtistsScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val artists = remember(songs) { artistasDe(songs) }
    LazyVerticalGrid(
        GridCells.Adaptive((88 * letraGrande().coerceAtMost(1.4f)).dp), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.sinMargen(14.dp)) { Cabecera("Artistas", artists.size) { BuscarYAjustes(onOpen) } } }
        items(artists, key = { it.clave }) { a ->
            Column(
                Modifier.fillMaxWidth().aparecer(0).pulsable().clickable(remember { MutableInteractionSource() }, null) { onOpen(Dest.Artist(a.nombre)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CoverFillDe(a.canciones, 300, Modifier.fillMaxWidth().aspectRatio(1f), CircleShape)
                Text(
                    a.nombre, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp),
                )
            }
        }
    }
}

@Composable
fun ListsScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val playlists by vm.playlists.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val top by vm.mostPlayed.collectAsState()
    val player by vm.player.state.collectAsState()
    val allSongs by vm.songs.collectAsState()
    var mas by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var abriendo by remember { mutableStateOf(false) }
    val automaticas by vm.automaticas.collectAsState()
    val albumes = remember(allSongs) { allSongs.map { it.album }.distinct().size }
    val carpetas = remember(allSongs) { allSongs.map { it.path.substringBeforeLast('/', "") }.distinct().size }
    LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item {
            Box(Modifier.sinMargen(8.dp)) {
                Cabecera("Listas", playlists.size) {
                    Box {
                        BotonCabecera(Ico.Plus, "Crear o importar una lista") { mas = true }
                        DropdownMenu(mas, { mas = false }, containerColor = CardHigh, shape = FormaCaja) {
                            DropdownMenuItem({ Text("Nueva lista") }, leadingIcon = { Icon(Ico.Plus, null, tint = ArvikoBlueSoft, modifier = Modifier.size(19.dp)) }, onClick = { mas = false; creating = true })
                            DropdownMenuItem({ Text("Importar listas de este teléfono") }, leadingIcon = { Icon(Ico.Folder, null, tint = ArvikoBlueSoft, modifier = Modifier.size(19.dp)) }, onClick = { mas = false; onOpen(Dest.Import) })
                            if (org.arviko.music.acerca.Enlaces.publicada) DropdownMenuItem({ Text("Abrir lista compartida") }, leadingIcon = { Icon(Ico.Share, null, tint = ArvikoBlueSoft, modifier = Modifier.size(19.dp)) }, onClick = { mas = false; abriendo = true })
                        }
                    }
                    BuscarYAjustes(onOpen)
                }
            }
        }
        item {
            val fichas: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Ficha(Ico.Heart, "Favoritos", favorites.size, ArvikoBlueLight, m) { onOpen(Dest.Favorites) } },
                { m -> Ficha(Ico.Flame, "Más reproducido", top.size, Cyan, m) { onOpen(Dest.MostPlayed) } },
                { m -> Ficha(Ico.Clock, "Historial", history.size, ArvikoBlueSoft, m) { onOpen(Dest.History) } },
                { m -> Ficha(Ico.Queue, "Colas", player.queueIds.size, ArvikoBlueSoft, m) { onOpen(Dest.Queue) } },
                { m -> Ficha(Ico.Gallery, "Álbumes", albumes, ArvikoBlueSoft, m) { onOpen(Dest.Albums) } },
                { m -> Ficha(Ico.Folder, "Carpetas", carpetas, ArvikoBlueSoft, m) { onOpen(Dest.Folders) } },
            )
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                fichas.chunked(if (anchoUtil() < 300f) 1 else 2).forEach { par -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { par.forEach { it(Modifier.weight(1f)) } } }
            }
        }
        item { SectionTitle("Tus listas", Modifier.offset(x = (-8).dp)) }
        if (playlists.isEmpty()) item { EmptyState(Ico.List, mood = MascotMood.Greeting, text = "Aún no tienes listas. Toca + para crear una, o mantén pulsada una canción y elige «A una lista».") }
        items(playlists, key = { it.id }) { p -> FilaLista(p, vm.songsOf(p.id, items, vm.songMap()), vm, Modifier.animateItem()) { onOpen(Dest.Playlist(p.id)) } }
        if (automaticas.isNotEmpty()) item { SectionTitle("Se hacen solas", Modifier.offset(x = (-8).dp)) }
        items(automaticas.entries.toList(), key = { it.key.name }) { (l, canciones) -> FilaAutomatica(l, canciones, vm, Modifier.animateItem()) { onOpen(Dest.Auto(l)) } }
    }
    if (creating) NameDialog("Nueva lista", "", { creating = false }) { vm.createPlaylist(it); creating = false }
    if (abriendo) AbrirListaDialogo({ abriendo = false }) { abriendo = false; onOpen(Dest.ListaRecibida(it)) }
}

@Composable
private fun FilaAutomatica(lista: org.arviko.music.data.ListaAuto, canciones: List<Song>, vm: MusicViewModel, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(FormaFila).background(Card).aparecer(0).pulsable().clickable(onClick = onOpen).heightIn(min = 62.dp).padding(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Collage(canciones, 48.dp, RoundedCornerShape(11.dp), null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            TextoQueCabe(lista.nombre, MaterialTheme.typography.titleSmall)
            TextoQueCabe("${plural(canciones.size, "pista", "pistas")} · ${lista.explica}", MaterialTheme.typography.bodySmall, Modifier.padding(top = 1.dp), color = TextSoft, maxLineas = 4)
        }
        IconButton({ vm.player.play(canciones, 0) }, Modifier.size(48.dp)) { Icon(Ico.Play, "Reproducir ${lista.nombre}", tint = ArvikoBlueSoft, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun FilaLista(lista: PlaylistEntity, canciones: List<Song>, vm: MusicViewModel, modifier: Modifier, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renombrando by remember { mutableStateOf(false) }
    var eliminando by remember { mutableStateOf(false) }
    var compartiendo by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clip(FormaFila).background(Card).aparecer(0).pulsable().clickable(onClick = onOpen).heightIn(min = 62.dp).padding(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Collage(canciones, 48.dp, RoundedCornerShape(11.dp), lista.coverPath)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(lista.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(plural(canciones.size, "pista", "pistas") + " · " + formatTotal(canciones.sumOf { it.durationMs }), Modifier.padding(top = 1.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        Box {
            IconButton({ menu = true }, Modifier.size(40.dp, 48.dp)) { Icon(Ico.More, "Opciones de la lista", tint = TenueIcono, modifier = Modifier.size(18.dp)) }
            DropdownMenu(menu, { menu = false }, containerColor = CardHigh, shape = FormaCaja) {
                if (canciones.isNotEmpty()) {
                    DropdownMenuItem({ Text("Reproducir") }, onClick = { menu = false; vm.player.play(canciones, 0) })
                    DropdownMenuItem({ Text("Mezclar") }, onClick = { menu = false; vm.player.play(canciones.shuffled(), 0) })
                    DropdownMenuItem({ Text("Compartir") }, onClick = { menu = false; compartiendo = true })
                }
                DropdownMenuItem({ Text("Renombrar") }, onClick = { menu = false; renombrando = true })
                DropdownMenuItem({ Text("Eliminar", color = RojoAviso) }, onClick = { menu = false; eliminando = true })
            }
        }
    }
    if (renombrando) NameDialog("Renombrar lista", lista.name, { renombrando = false }) { vm.renamePlaylist(lista.id, it); renombrando = false }
    if (compartiendo) CompartirListaHoja(lista.name, canciones) { compartiendo = false }
    if (eliminando) EliminarLista(lista.name, { eliminando = false }) { vm.deletePlaylist(lista.id); eliminando = false }
}

@Composable
fun EliminarLista(nombre: String, onDismiss: () -> Unit, onOk: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("¿Eliminar «$nombre»?") },
    text = { Text("Las canciones siguen en tu teléfono; solo se borra la lista.") },
    confirmButton = { TextButton(onOk) { Text("Eliminar", color = RojoAviso) } },
    dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
)

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.imePadding(), properties = DialogoConTeclado,
        containerColor = CardHigh,
        title = { Text(title) },
        // Sin desplazamiento, en una ventana muy baja el campo aplastado se volvía a medir sin parar y la app se quedaba clavada.
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { CampoTexto(name, { name = it }, "Nombre", Modifier.fillMaxWidth(), fondo = CampoEnDialogo) } },
        confirmButton = { TextButton({ onOk(name) }, enabled = name.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun QueueScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val player by vm.player.state.collectAsState()
    val rowHeight = maxOf(57.dp, with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp() } + 12.dp)
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { rowHeight.toPx() }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val totalMs = player.queueIds.sumOf { vm.cancion(it)?.durationMs ?: 0L }
    CabeceraQueSeVa({
        BackHeader("Cola", onBack)
        if (player.queueIds.isEmpty()) Text("La cola está vacía. Toca una canción para llenarla, o mantén una pulsada y elige «Añadir al final de la cola».", color = TextSoft, modifier = Modifier.padding(24.dp))
        else Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${player.currentIndex + 1}/${player.queueIds.size} • ${formatTotal(totalMs)}", color = TextSoft, modifier = Modifier.weight(1f))
            SecondaryButton("Limpiar") { vm.player.clearQueue() }
        }
    }) {
        val lista = androidx.compose.foundation.lazy.rememberLazyListState((player.currentIndex - 2).coerceAtLeast(0))
        LazyColumn(state = lista, contentPadding = PaddingValues(bottom = finDeLista())) {
            items(player.queueIds.size, key = { "$it-${player.queueIds.getOrNull(it)}" }) { i ->
                val song = vm.cancion(player.queueIds[i]) ?: return@items
                val active = dragging == i
                Row(
                    Modifier.fillMaxWidth().height(rowHeight).padding(horizontal = 8.dp, vertical = 1.5.dp)
                        .graphicsLayer { translationY = if (active) dragY else 0f }
                        .clip(FormaFila)
                        .background(if (active) CardTop else if (i == player.currentIndex) AzulHondo else Card)
                        .clickable { vm.player.skipTo(i) }.padding(start = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArt(song, 42.dp, RoundedCornerShape(9.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (i == player.currentIndex) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.titleSmall)
                        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton({ vm.player.removeAt(i) }) { Icon(Ico.Close, "Quitar de la cola", tint = TenueIcono, modifier = Modifier.size(17.dp)) }
                    Icon(
                        Ico.List, "Arrastrar para mover", tint = TenueIcono,
                        modifier = Modifier.size(44.dp).pointerInput(i) {
                            detectDragGestures(
                                onDragStart = { dragging = i; dragY = 0f },
                                onDragEnd = {
                                    val to = (i + (dragY / rowPx).roundToInt()).coerceIn(0, (player.queueIds.size - 1).coerceAtLeast(0))
                                    if (to != i) vm.player.moveInQueue(i, to)
                                    dragging = -1; dragY = 0f
                                },
                                onDragCancel = { dragging = -1; dragY = 0f },
                                onDrag = { change, amount -> change.consume(); dragY += amount.y },
                            )
                        }.padding(12.dp),
                    )
                }
            }
        }
    }
}
