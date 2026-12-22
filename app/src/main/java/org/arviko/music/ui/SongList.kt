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
) {
    val player by vm.player.state.collectAsState()
    val favorites by vm.favoriteIds.collectAsState()
    var selected by remember { mutableStateOf(setOf<EnLista>()) }
    var picking by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Pair<Song, EnLista>?>(null) }
    val selecting = selected.isNotEmpty()
    if (selecting) BackHandler { selected = emptySet() }
    // Una lista puede tener la misma canción dos veces; con la clave repetida Compose cierra la app al desplazar.
    val sitios = remember(songs) { val r = Repeticiones(); songs.map { r.siguiente(it.id) } }
    val chosen = songs.filterIndexed { i, _ -> sitios[i] in selected }

    Box(modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = finDeLista() + if (selecting) 170.dp else 0.dp)) {
            if (header != null) item { header() }
            if (songs.isEmpty()) item { EmptyState(Ico.Note, empty) }
            items(songs.size, key = { "${sitios[it].songId}#${sitios[it].vez}" }) { index ->
                val song = songs[index]
                val sitio = sitios[index]
                SongRow(
                    song = song,
                    isCurrent = song.id == player.currentId,
                    sonando = player.isPlaying,
                    selecting = selecting,
                    selected = sitio in selected,
                    isFavorite = song.id in favorites,
                    onClick = {
                        if (selecting) selected = if (sitio in selected) selected - sitio else selected + sitio
                        else vm.player.play(songs, index)
                    },
                    onLongClick = { selected = selected + sitio },
                    onFavorite = { vm.toggleFavorite(song) },
                    onMore = { menuSong = song to sitio },
                    modifier = Modifier.animateItem().aparecer(index),
                )
            }
        }
        AnimatedVisibility(selecting, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { selected = sitios.toSet() },
                onAddToList = { picking = true },
                onPlayNext = { vm.player.playNext(chosen); selected = emptySet() },
                onAddToQueue = { vm.player.addToQueue(chosen); selected = emptySet() },
                onCancel = { selected = emptySet() },
                onRemove = onRemove?.let { remove -> { remove(selected); selected = emptySet() } },
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = LocalAltoInferior.current),
            )
        }
    }
    menuSong?.let { (s, sitio) ->
        MenuDeCancion(s, vm, onDismiss = { menuSong = null }, onSelect = { selected = selected + sitio }, onRemove = onRemove?.let { remove -> { remove(setOf(sitio)) } })
    }
    if (picking) PlaylistPicker(vm, chosen, onDismiss = { picking = false }) { selected = emptySet(); picking = false }
}

@Composable
fun PlaylistPicker(vm: MusicViewModel, songs: List<Song>, onDismiss: () -> Unit, onDone: () -> Unit) {
    val lists by vm.playlists.collectAsState()
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.imePadding(), properties = DialogoConTeclado,
        containerColor = CardHigh,
        confirmButton = { TextButton(onDismiss) { Text("Cancelar") } },
        title = { Text("Añadir ${songs.size} a una lista") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                lists.forEach { l ->
                    TextButton(onClick = { vm.addToPlaylist(l.id, songs); onDone() }, modifier = Modifier.fillMaxWidth()) { Text(l.name) }
                }
                CampoTexto(newName, { newName = it }, "Nueva lista", Modifier.fillMaxWidth(), fondo = CampoEnDialogo)
                TextButton(
                    onClick = { vm.createPlaylist(newName, songs); onDone() },
                    enabled = newName.isNotBlank(),
                ) { Text("Crear y añadir") }
            }
        },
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
    if (editando) { EditarCancion(song, vm, onDismiss); return }
    if (eligiendoLista) { PlaylistPicker(vm, listOf(song), onDismiss) { onDismiss() }; return }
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
            opcion(Ico.Palette, "Editar canción", cerrar = false) { editando = true }
            if (onSelect != null) opcion(Ico.Check, "Seleccionar varias", action = onSelect)
            if (!song.fromTelegram) opcion(Ico.Note, "Usar como tono de llamada") { android.widget.Toast.makeText(context, ponerTono(context, song), android.widget.Toast.LENGTH_LONG).show() }
            if (onRemove != null) opcion(Ico.Close, "Quitar de la lista", action = onRemove)
        }
    }
}

@Composable
fun Tirador() = Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(34.dp, 4.dp).background(Color(0xFF39435A), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))

// Cambiar el tono del teléfono exige un permiso especial que se da en una pantalla del sistema.
private fun ponerTono(context: android.content.Context, song: Song): String {
    if (!android.provider.Settings.System.canWrite(context)) {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Dale permiso a ARVIKO Music y vuelve a elegir «Usar como tono»"
    }
    return runCatching {
        android.media.RingtoneManager.setActualDefaultRingtoneUri(context, android.media.RingtoneManager.TYPE_RINGTONE, song.uri)
        "Listo: «${song.title}» es tu tono de llamada"
    }.getOrDefault("No se pudo cambiar el tono")
}
