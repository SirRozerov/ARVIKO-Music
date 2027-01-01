package org.arviko.music.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.launch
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

@Composable
fun HomeScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val recent by vm.history.collectAsState()
    val often by vm.often.collectAsState()
    val featured by vm.topRecent.collectAsState()
    val added = remember(songs) { songs.sortedByDescending { it.addedAt }.take(25) }
    val mix = remember(songs) { songs.shuffled(java.util.Random(java.time.LocalDate.now().toEpochDay())).take(15) }

    val desplazada = androidx.compose.foundation.lazy.rememberLazyListState()
    val entrando = rememberEntrando(desplazada, songs.isNotEmpty())
    LazyColumn(state = desplazada, contentPadding = PaddingValues(bottom = finDeLista())) {
        item {
            Cabecera("ARVIKO Music", subtitulo = plural(songs.size, "canción", "canciones") + " contigo", mascota = true) { SaldoDeMonedas { onOpen(Dest.Tienda) }; BuscarYAjustes(onOpen) }
            FilaDeArtistas { onOpen(Dest.Artistas) }
            TresBotones(
                listOf(
                    Boton("Mezclar", Ico.Shuffle, principal = true) { if (songs.isNotEmpty()) vm.player.mezclar(songs) },
                    Boton("Reproducir", Ico.Play) { if (songs.isNotEmpty()) vm.player.enOrden(songs) },
                    Boton("Videos", Ico.Video) { onOpen(Dest.Videos) },
                ),
                Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp),
            )
        }
        item {
            TarjetaVersionNueva()
            TarjetaMonedas { onOpen(Dest.Tienda) }
            TusResumenes(vm, { onOpen(Dest.Resumen(org.arviko.music.data.Periodo.Semana)) }) { vm.resumenAbierto = it }
        }
        if (songs.isEmpty()) item { EmptyState(Ico.Note, "No encontré música en el teléfono. Copia canciones y vuelve a abrir la app.", mood = MascotMood.Searching) }
        else item {
            SectionTitle("Mezclas")
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val mixes = listOf("Mezcla de hoy" to mix, "Recién agregadas" to added, "Las que más pones" to often.take(30), "Tus favoritas" to favorites.take(30))
                items(mixes.filter { it.second.isNotEmpty() }, key = { it.first }, contentType = { "mezcla" }) { (name, list) -> TarjetaMezcla(name, list) { vm.player.play(list, 0) } }
            }
        }
        estante("Escuchado recientemente", recent.take(15), vm, entrando) { onOpen(Dest.History) }
        if (featured.isNotEmpty()) {
            item { SectionTitle("Destacadas esta semana", onMas = { onOpen(Dest.Resumen(org.arviko.music.data.Periodo.Semana)) }) }
            val lista = featured.take(5).map { it.first }
            items(lista.size, key = { "destacada${lista[it].id}" }, contentType = { "cancion" }) { i -> FilaDestacada(lista, i, plural(featured[i].second, "vez", "veces"), vm, entrando) }
        }
        estante("Las que más pones", often.take(15), vm, entrando) { onOpen(Dest.MostPlayed) }
        estante("Tus favoritas", favorites.take(15), vm, entrando) { onOpen(Dest.Favorites) }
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
                Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(RoundedCornerShape(7.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ico.Play, null, tint = Color.White, modifier = Modifier.size(9.dp))
                Text(lista.size.toString(), Modifier.padding(start = 5.dp), color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(nombre, Modifier.padding(top = 7.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(remember(lista) { lista.map { it.artist }.distinct().take(3).joinToString(", ").ifBlank { " " } }, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.estante(titulo: String, lista: List<Song>, vm: MusicViewModel, entrando: Boolean, onMas: () -> Unit) {
    if (lista.isEmpty()) return
    item(key = titulo, contentType = "estante") {
        SectionTitle(titulo, onMas = onMas)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lista.size, key = { "$titulo-${lista[it].id}" }, contentType = { "cancion" }) { i ->
                val s = lista[i]
                Column(Modifier.width(104.dp).aparecer(i, entrando).pulsable().clickable(remember { MutableInteractionSource() }, null) { vm.player.play(lista, i) }) {
                    CoverArt(s, 104.dp, RoundedCornerShape(11.dp))
                    Text(s.title, Modifier.padding(top = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp))
                    Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp))
                }
            }
        }
    }
}

@Composable
private fun FilaDestacada(lista: List<Song>, i: Int, veces: String, vm: MusicViewModel, entrando: Boolean) {
    val player by vm.player.state.collectAsState()
    var menu by remember { mutableStateOf(false) }
    val s = lista[i]
    SongRow(
        s, isCurrent = s.id == player.currentId, sonando = player.isPlaying, selecting = false, selected = false, isFavorite = false,
        onClick = { vm.player.play(lista, i) }, onLongClick = { menu = true }, onFavorite = {}, onMore = { menu = true }, modifier = Modifier.aparecer(i, entrando), dato = veces, vuela = true,
    )
    if (menu) MenuDeCancion(s, vm, { menu = false })
}

@Composable
fun TracksScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val orden by Settings.ordenPistas.collectAsState()
    val shown = remember(songs, orden) { org.arviko.music.data.Catalogo.de(songs).enOrden(orden) }
    var eligiendo by remember { mutableStateOf(false) }
    val desplazada = androidx.compose.foundation.lazy.rememberLazyListState()
    val ambito = rememberCoroutineScope()
    val estado by vm.player.state.collectAsState()
    val donde = remember(shown, estado.currentId) { shown.indexOfFirst { it.id == estado.currentId } }
    // La cabecera es la fila 0; se deja una canción por encima para que se vea dónde está.
    val irALaQueSuena: () -> Unit = { ambito.launch { desplazada.animateScrollToItem(donde.coerceAtLeast(0) + if (donde > 0) 0 else 1) } }
    val lejos by remember(donde) { derivedStateOf { donde >= 0 && desplazada.firstVisibleItemIndex > 0 && desplazada.layoutInfo.visibleItemsInfo.none { it.index == donde + 1 } } }
    Box {
    SongList(shown, vm, lista = desplazada, letra = { s -> letraDeOrden(s, orden) }, header = {
        Column {
            Cabecera("Pistas", songs.size) { BuscarYAjustes(onOpen) }
            FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Mezclar", Ico.Shuffle, Modifier.heightIn(min = 36.dp)) { if (shown.isNotEmpty()) vm.player.mezclar(shown) }
                    FilledTonalButton({ if (shown.isNotEmpty()) vm.player.enOrden(shown) }, Modifier.size(42.dp, 48.dp).padding(vertical = 6.dp).pulsable(), shape = FormaFila, colors = GrisBoton(), contentPadding = PaddingValues(0.dp)) {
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
            if (donde >= 0) SecondaryButton("Sonando ahora", Ico.Note, Modifier.padding(start = 12.dp, bottom = 4.dp), irALaQueSuena)
        }
    })
    androidx.compose.animation.AnimatedVisibility(lejos, Modifier.align(Alignment.TopCenter).padding(top = 8.dp), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        PrimaryButton("Sonando ahora", Ico.Note, onClick = irALaQueSuena)
    }
    }
}

private fun letraDeOrden(s: Song, orden: OrdenPistas): String? = when (orden) {
    OrdenPistas.Titulo -> s.title
    OrdenPistas.Artista -> s.artist
    else -> null
}?.trim()?.firstOrNull()?.let { if (it.isLetter()) fold(it.toString()).uppercase() else "#" }

@Composable
fun ArtistsScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit) {
    val songs by vm.songs.collectAsState()
    val artists = remember(songs) { org.arviko.music.data.Catalogo.de(songs).artistas }
    val rejilla = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val entrando = rememberEntrando(rejilla, artists.isNotEmpty())
    LazyVerticalGrid(
        GridCells.Adaptive((88 * letraGrande().coerceAtMost(1.4f)).dp), state = rejilla, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, contentType = "cabecera") { Box(Modifier.sinMargen(14.dp)) { Cabecera("Artistas", artists.size) { BuscarYAjustes(onOpen) } } }
        items(artists, key = { it.clave }, contentType = { "artista" }) { a ->
            Column(
                Modifier.fillMaxWidth().aparecer(0, entrando).pulsable().clickable(remember { MutableInteractionSource() }, null) { onOpen(Dest.Artist(a.nombre)) },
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
    val albumes = remember(allSongs) { org.arviko.music.data.Catalogo.de(allSongs).albumes.size }
    val carpetas = remember(allSongs) { org.arviko.music.data.Catalogo.de(allSongs).carpetas.size }
    val porLista = remember(items, allSongs) { vm.cancionesPorLista(items, vm.songMap()) }
    val ambito = rememberCoroutineScope()
    // Aquí y no en la fila: Android puede cerrar la app mientras se elige, y al volver la fila quizá no esté a la vista para recibir la foto.
    var paraFoto by androidx.compose.runtime.saveable.rememberSaveable { mutableLongStateOf(0L) }
    val elegirFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) vm.ponerFotoDeLista(paraFoto, it) }
    var enPantalla by remember(playlists) { mutableStateOf(playlists) }
    val desplazada = androidx.compose.foundation.lazy.rememberLazyListState()
    val arrastre = rememberArrastre(
        desplazada, esMovible = { k -> enPantalla.any { it.id == k } },
        alPasar = { que, destino, despues ->
            val a = enPantalla.firstOrNull { it.id == que }; val b = enPantalla.firstOrNull { it.id == destino }
            if (a != null && b != null) enPantalla = enPantalla.moverJuntoA(a, b, despues)
        },
        alSoltar = { vm.ordenarListas(enPantalla.map { it.id }) },
    )
    LazyColumn(state = desplazada, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
        if (playlists.isEmpty()) item { EmptyState(Ico.List, mood = MascotMood.Greeting, text = "Aún no tienes listas. Toca + para crear una, o toca los tres puntos de una canción y elige «Añadir a una lista».") }
        items(enPantalla, key = { it.id }, contentType = { "lista" }) { p -> FilaLista(p, porLista[p.id].orEmpty(), vm, filaMovible(arrastre, p.id), Modifier.arrastrar(arrastre, p.id, alMantener = true), { paraFoto = p.id; elegirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { onOpen(Dest.Playlist(p.id)) } }
        if (automaticas.isNotEmpty()) item { SectionTitle("Se hacen solas", Modifier.offset(x = (-8).dp)) }
        items(automaticas.entries.toList(), key = { it.key.name }, contentType = { "automatica" }) { (l, canciones) -> FilaAutomatica(l, canciones, vm, Modifier.animateItem()) { onOpen(Dest.Auto(l)) } }
    }
    if (creating) NameDialog("Nueva lista", "", { creating = false }) { creating = false; ambito.launch { onOpen(Dest.Playlist(vm.crearLista(it, emptyList()))) } }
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
        IconButton({ vm.player.enOrden(canciones) }, Modifier.size(48.dp)) { Icon(Ico.Play, "Reproducir ${lista.nombre}", tint = ArvikoBlueSoft, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun FilaLista(lista: PlaylistEntity, canciones: List<Song>, vm: MusicViewModel, modifier: Modifier, alMantener: Modifier, alElegirFoto: () -> Unit, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renombrando by remember { mutableStateOf(false) }
    var eliminando by remember { mutableStateOf(false) }
    var compartiendo by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clip(FormaFila).background(Card).aparecer(0).pulsable().clickable(onClick = onOpen).then(alMantener).heightIn(min = 62.dp).padding(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Collage(canciones, 48.dp, RoundedCornerShape(11.dp), lista.portada)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(lista.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(plural(canciones.size, "pista", "pistas") + " · " + formatTotal(canciones.sumOf { it.durationMs }), Modifier.padding(top = 1.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        Box {
            IconButton({ menu = true }, Modifier.size(40.dp, 48.dp)) { Icon(Ico.More, "Opciones de la lista", tint = TenueIcono, modifier = Modifier.size(18.dp)) }
            DropdownMenu(menu, { menu = false }, containerColor = CardHigh, shape = FormaCaja) {
                if (canciones.isNotEmpty()) {
                    DropdownMenuItem({ Text("Reproducir") }, onClick = { menu = false; vm.player.enOrden(canciones) })
                    DropdownMenuItem({ Text("Mezclar") }, onClick = { menu = false; vm.player.mezclar(canciones) })
                    DropdownMenuItem({ Text("Compartir") }, onClick = { menu = false; compartiendo = true })
                }
                DropdownMenuItem({ Text("Renombrar") }, onClick = { menu = false; renombrando = true })
                DropdownMenuItem({ Text("Elegir foto") }, onClick = { menu = false; alElegirFoto() })
                if (lista.foto != null) DropdownMenuItem({ Text("Quitar foto") }, onClick = { menu = false; vm.quitarFotoDeLista(lista.id) })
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val rowHeight = maxOf(57.dp, with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp() } + 12.dp)
    val recorrido = remember(player) { player.recorrido }
    val totalMs = remember(player.queueIds) { player.queueIds.sumOf { vm.cancion(it)?.durationMs ?: 0L } }
    // Cada fila es una clave propia, porque la misma canción puede estar varias veces, y su puesto en la cola del reproductor.
    var filas by remember(player.queueIds, recorrido) { val r = org.arviko.music.data.Repeticiones(); mutableStateOf(recorrido.map { claveDe(r.siguiente(player.queueIds[it])) to it }) }
    var guardando by remember { mutableStateOf(false) }
    var movida by remember { mutableStateOf<Int?>(null) }
    val lista = androidx.compose.foundation.lazy.rememberLazyListState((player.puesto - 2).coerceAtLeast(0))
    val arrastre = rememberArrastre(
        lista, esMovible = { k -> filas.any { it.first == k } },
        alPasar = { que, destino, despues ->
            val a = filas.firstOrNull { it.first == que }; val b = filas.firstOrNull { it.first == destino }
            if (a != null && b != null) { movida = a.second; filas = filas.moverJuntoA(a, b, despues) }
        },
        alSoltar = {
            val de = recorrido.indexOf(movida); val a = filas.indexOfFirst { it.second == movida }
            movida = null
            if (de >= 0 && a >= 0 && de != a) vm.player.moveInQueue(de, a)
        },
    )
    CabeceraQueSeVa({
        BackHeader("Cola", onBack = onBack)
        if (player.queueIds.isEmpty()) Text("La cola está vacía. Toca una canción para llenarla, o mantén una pulsada y elige «Añadir al final de la cola».", color = TextSoft, modifier = Modifier.padding(24.dp))
        else Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${player.puesto + 1}/${player.queueIds.size} • ${formatTotal(totalMs)}" + if (player.shuffle) " • Mezcla activada" else "", color = TextSoft)
            FilaDeBotones(listOf("Guardar como lista", "Limpiar"), hueco = 8.dp, marco = 32.dp) { m ->
                SecondaryButton("Guardar como lista", modifier = m) { guardando = true }
                SecondaryButton("Limpiar", modifier = m) { vm.limpiarCola() }
            }
        }
    }) {
        LazyColumn(state = lista, contentPadding = PaddingValues(bottom = finDeLista())) {
            items(filas.size, key = { filas[it].first }, contentType = { "cancion" }) { n ->
                val (clave, i) = filas[n]
                val song = vm.cancion(player.queueIds.getOrNull(i)) ?: return@items
                val sonando = i == player.currentIndex
                Row(
                    filaMovible(arrastre, clave).fillMaxWidth().height(rowHeight).padding(horizontal = 8.dp, vertical = 1.5.dp)
                        .clip(FormaFila)
                        .background(if (arrastre.clave == clave) CardTop else if (sonando) AzulHondo else Card)
                        .clickable { vm.player.skipTo(i) }.padding(start = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArt(song, 42.dp, RoundedCornerShape(9.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (sonando) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.titleSmall)
                        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton({ vm.quitarDeLaCola(i) }) { Icon(Ico.Close, "Quitar de la cola", tint = TenueIcono, modifier = Modifier.size(17.dp)) }
                    Icon(Ico.List, "Arrastrar para mover", tint = TenueIcono, modifier = Modifier.size(44.dp).arrastrar(arrastre, clave).padding(12.dp))
                }
            }
        }
    }
    if (guardando) NameDialog("Guardar como lista", "", { guardando = false }) { nombre ->
        // Las de Telegram sin guardar y las que abrió otra app no siguen en el teléfono después: una lista no puede tenerlas.
        val canciones = recorrido.mapNotNull { vm.cancion(player.queueIds[it]) }.filter { !it.sinGuardar }
        guardando = false
        if (canciones.isNotEmpty()) vm.createPlaylist(nombre, canciones)
        android.widget.Toast.makeText(context, if (canciones.isEmpty()) "En la cola no hay canciones guardadas en el teléfono" else "Guardada en Listas", android.widget.Toast.LENGTH_SHORT).show()
    }
}
