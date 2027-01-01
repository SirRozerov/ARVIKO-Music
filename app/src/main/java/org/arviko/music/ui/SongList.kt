package org.arviko.music.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import org.arviko.music.MusicViewModel
import org.arviko.music.data.EnLista
import org.arviko.music.data.Repeticiones
import org.arviko.music.data.Song

@Composable
fun SongList(
    songs: List<Song>,
    vm: MusicViewModel,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    empty: String = "No hay canciones aquí todavía.",
    onRemove: ((Set<EnLista>) -> Unit)? = null,
    onReorder: ((List<EnLista>) -> Unit)? = null,
    lista: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    letra: (Song) -> String? = { null },
) {
    val player by vm.player.state.collectAsState()
    val favorites by vm.favoriteIds.collectAsState()
    var selected by remember { mutableStateOf(setOf<EnLista>()) }
    var picking by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf<List<Song>?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var menuSong by remember { mutableStateOf<Pair<Song, EnLista>?>(null) }
    val selecting = selected.isNotEmpty()
    if (selecting) BackHandler { selected = emptySet() }
    // Una lista puede tener la misma canción dos veces; con la clave repetida Compose cierra la app al desplazar.
    var filas by remember(songs) { val r = Repeticiones(); mutableStateOf(songs.map { r.siguiente(it.id) to it }) }
    val chosen = if (selecting) filas.filter { it.first in selected }.map { it.second } else emptyList()
    val arrastre = rememberArrastre(
        lista, esMovible = { k -> filas.any { claveDe(it.first) == k } },
        alPasar = { que, destino, despues ->
            val a = filas.firstOrNull { claveDe(it.first) == que }; val b = filas.firstOrNull { claveDe(it.first) == destino }
            if (a != null && b != null) filas = filas.moverJuntoA(a, b, despues)
        },
        alSoltar = { onReorder?.invoke(filas.map { it.first }) },
    )

    val entrando = rememberEntrando(lista, filas.isNotEmpty())

    Box(modifier.fillMaxSize()) {
        LazyColumn(state = lista, contentPadding = PaddingValues(bottom = finDeLista() + if (selecting) 220.dp else 0.dp)) {
            if (header != null) item(contentType = "cabecera") { header() }
            if (songs.isEmpty()) item { EmptyState(Ico.Note, empty) }
            items(filas.size, key = { claveDe(filas[it].first) }, contentType = { "cancion" }) { index ->
                val (sitio, song) = filas[index]
                val clave = claveDe(sitio)
                SongRow(
                    song = song,
                    isCurrent = song.id == player.currentId,
                    sonando = player.isPlaying,
                    selecting = selecting,
                    selected = sitio in selected,
                    isFavorite = song.id in favorites,
                    onClick = {
                        if (selecting) selected = if (sitio in selected) selected - sitio else selected + sitio
                        else vm.player.play(filas.map { it.second }, index)
                    },
                    onLongClick = { selected = selected + sitio },
                    onFavorite = { vm.toggleFavorite(song) },
                    onMore = { menuSong = song to sitio },
                    modifier = if (onReorder == null) Modifier.animateItem(fadeInSpec = null).aparecer(index, entrando) else filaMovible(arrastre, clave),
                    vuela = true,
                    asa = if (onReorder == null || filas.size < 2) null else ({
                        Icon(Ico.List, "Arrastrar para mover", tint = TenueIcono, modifier = Modifier.size(38.dp, 44.dp).arrastrar(arrastre, clave).padding(horizontal = 10.dp, vertical = 13.dp))
                    }),
                )
            }
        }
        BarraRapida(lista, filas.size) { i -> filas.getOrNull(if (header == null) i else (i - 1).coerceAtLeast(0))?.let { letra(it.second) } }
        AnimatedVisibility(selecting, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { selected = filas.map { it.first }.toSet() },
                onAddToList = { picking = true },
                onPlayNext = { vm.player.playNext(chosen); selected = emptySet() },
                onAddToQueue = { vm.player.addToQueue(chosen); selected = emptySet() },
                onCancel = { selected = emptySet() },
                onSend = { if (enviarCanciones(context, chosen.distinctBy { it.id })) selected = emptySet() },
                onDelete = { borrando = chosen.distinctBy { it.id } },
                onHide = { vm.ocultar(chosen); selected = emptySet() },
                onRemove = onRemove?.let { remove -> { remove(selected); selected = emptySet() } },
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = LocalAltoInferior.current),
            )
        }
    }
    menuSong?.let { (s, sitio) ->
        MenuDeCancion(s, vm, onDismiss = { menuSong = null }, onSelect = { selected = selected + sitio }, onRemove = onRemove?.let { remove -> { remove(setOf(sitio)) } })
    }
    borrando?.let { cuales -> rememberBorrar(cuales, vm, { borrando = null }) { borrando = null; selected = emptySet() }.Aviso() }
    if (picking) PlaylistPicker(vm, filas.toMap().let { porSitio -> selected.mapNotNull(porSitio::get) }, onDismiss = { picking = false }) { selected = emptySet(); picking = false }
}

internal fun claveDe(e: EnLista) = "${e.songId}#${e.vez}"

@Composable
fun PlaylistPicker(vm: MusicViewModel, songs: List<Song>, onDismiss: () -> Unit, onDone: () -> Unit) {
    val lists by vm.playlists.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var newName by remember { mutableStateOf("") }
    var repetidas by remember { mutableStateOf<Pair<org.arviko.music.data.PlaylistEntity, List<Song>>?>(null) }
    fun anadir(l: org.arviko.music.data.PlaylistEntity, cuales: List<Song>) {
        vm.addToPlaylist(l.id, cuales)
        avisarAnadidas(context, cuales.size, l.name)
        onDone()
    }
    repetidas?.let { (l, nuevas) ->
        AvisoYaEstan(l.name, songs, nuevas, { repetidas = null }, { anadir(l, nuevas) }) { anadir(l, songs) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.imePadding(), properties = DialogoConTeclado,
        containerColor = CardHigh,
        confirmButton = { TextButton(onDismiss) { Text("Cancelar") } },
        title = { Text("Añadir ${songs.size} a una lista") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                lists.forEach { l ->
                    TextButton(onClick = {
                        val nuevas = lasQueNoEstan(songs, l.id, items)
                        if (nuevas.size == songs.size) anadir(l, songs) else repetidas = l to nuevas
                    }, modifier = Modifier.fillMaxWidth()) { Text(l.name) }
                }
                CampoTexto(newName, { newName = it }, "Nueva lista", Modifier.fillMaxWidth(), fondo = CampoEnDialogo)
                TextButton(
                    onClick = { vm.createPlaylist(newName, songs); avisarAnadidas(context, songs.size, newName.trim()); onDone() },
                    enabled = newName.isNotBlank(),
                ) { Text("Crear y añadir") }
            }
        },
    )
}

internal fun lasQueNoEstan(songs: List<Song>, lista: Long, items: List<org.arviko.music.data.PlaylistItem>): List<Song> {
    val estan = items.filter { it.playlistId == lista }.map { it.songId }.toSet()
    return songs.filter { it.id !in estan }
}

internal fun avisarAnadidas(context: android.content.Context, cuantas: Int, lista: String) =
    android.widget.Toast.makeText(context, "${plural(cuantas, "canción añadida", "canciones añadidas")} a «$lista»", android.widget.Toast.LENGTH_SHORT).show()

@Composable
internal fun AvisoYaEstan(lista: String, songs: List<Song>, nuevas: List<Song>, onDismiss: () -> Unit, soloNuevas: () -> Unit, todas: () -> Unit) {
    val ya = songs.size - nuevas.size
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardHigh,
        title = { Text(if (ya == 1) "Ya está en la lista" else "Ya están en la lista") },
        text = {
            Text(
                if (songs.size == 1) "«${songs[0].title}» ya está en «$lista»."
                else if (nuevas.isEmpty()) "Las ${songs.size} canciones ya están en «$lista»."
                else "$ya de las ${songs.size} canciones ya ${if (ya == 1) "está" else "están"} en «$lista».",
            )
        },
        confirmButton = { if (nuevas.isNotEmpty()) TextButton(soloNuevas) { Text("Solo las nuevas") } else TextButton(onDismiss) { Text("No añadir") } },
        dismissButton = { TextButton(todas) { Text(if (nuevas.isEmpty()) "Añadir otra vez" else "Añadir todas") } },
    )
}

/** Las opciones de una canción en una hoja que sube desde abajo; se cierra sola al elegir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuDeCancion(song: Song, vm: MusicViewModel, onDismiss: () -> Unit, onSelect: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val favoritas by vm.favoriteIds.collectAsState()
    val favorite = song.id in favoritas
    var eligiendoLista by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf(false) }
    val borrar = rememberBorrar(listOf(song), vm, {}, onDismiss)
    if (borrar.activo) { borrar.Aviso(); return }
    if (editando) { EditarCancion(song, vm, onDismiss) { editando = false }; return }
    if (eligiendoLista) { PlaylistPicker(vm, listOf(song), { eligiendoLista = false }) { onDismiss() }; return }
    Hoja(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(song, 48.dp, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(song.artist, color = TextSoft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
            @Composable fun opcion(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, cerrar: Boolean = true, action: () -> Unit) =
                Row(Modifier.fillMaxWidth().clickable { action(); if (cerrar) onDismiss() }.heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = ArvikoBlueSoft, modifier = Modifier.size(20.dp))
                    Text(text, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            opcion(Ico.PlayNext, "Reproducir a continuación") { vm.player.playNext(listOf(song)) }
            opcion(Ico.Queue, "Añadir al final de la cola") { vm.player.addToQueue(listOf(song)) }
            opcion(Ico.Plus, "Añadir a una lista", cerrar = false) { eligiendoLista = true }
            opcion(if (favorite) Ico.Heart else Ico.HeartOutline, if (favorite) "Quitar de favoritos" else "Añadir a favoritos") { vm.toggleFavorite(song) }
            opcion(Ico.Person, "Ir al artista") { vm.irA(Dest.Artist(song.artist)) }
            opcion(Ico.Gallery, "Ir al álbum") { vm.irA(vm.albumDe(song)) }
            opcion(Ico.Share, "Enviar la canción") { enviarCancion(context, song) }
            opcion(Ico.Palette, "Editar canción", cerrar = false) { editando = true }
            if (onSelect != null) opcion(Ico.Check, "Seleccionar varias", action = onSelect)
            if (!song.fromTelegram) opcion(Ico.Note, "Usar como tono de llamada") { android.widget.Toast.makeText(context, ponerTono(context, song), android.widget.Toast.LENGTH_LONG).show() }
            if (onRemove != null) opcion(Ico.Close, "Quitar de la lista", action = onRemove)
            if (!song.sinGuardar) opcion(Ico.OjoTachado, "Ocultar canción") { vm.ocultar(listOf(song)) }
            opcion(Ico.Close, "Borrar del teléfono", cerrar = false) { borrar.preguntar() }
        }
    }
}

@Composable
fun Tirador() = Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(34.dp, 4.dp).background(LocalPaleta.current.tirador, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))

// Cambiar el tono del teléfono exige un permiso especial que se da en una pantalla del sistema.
private fun ponerTono(context: android.content.Context, song: Song): String {
    if (!android.provider.Settings.System.canWrite(context)) {
        return runCatching {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            "Dale permiso a ARVIKO Music y vuelve a elegir «Usar como tono»"
        }.getOrDefault("Este teléfono no deja cambiar el tono desde aquí")
    }
    return runCatching {
        android.media.RingtoneManager.setActualDefaultRingtoneUri(context, android.media.RingtoneManager.TYPE_RINGTONE, song.uri)
        "Listo: «${song.title}» es tu tono de llamada"
    }.getOrDefault("No se pudo cambiar el tono")
}
