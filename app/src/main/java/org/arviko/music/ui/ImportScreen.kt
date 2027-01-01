package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.FoundList
import org.arviko.music.data.MatchResult
import org.arviko.music.data.PlaylistImporter
import org.arviko.music.data.alfabetico

@Composable
fun ImportScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val songs by vm.songs.collectAsState()
    var scanning by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf<List<Pair<FoundList, MatchResult>>>(emptyList()) }
    var chosen by remember { mutableStateOf(setOf<Int>()) }
    var report by remember { mutableStateOf<List<String>?>(null) }
    val existing by vm.playlists.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val conflicts = chosen.count { i -> existing.any { it.name.equals(found[i].first.name, true) } }

    fun runImport(mode: Int) {
        val lines = ArrayList<String>()
        var lists = 0; var total = 0
        chosen.sorted().forEach { i ->
            val (list, result) = found[i]
            val old = existing.filter { it.name.equals(list.name, true) }
            if (old.isNotEmpty() && mode == 2) { lines += "${list.name}: omitida, ya existía"; return@forEach }
            // Reemplazar una lista con canciones por otra vacía sería perderla.
            if (old.isNotEmpty() && mode == 0 && result.songs.isEmpty()) { lines += "${list.name}: se quedó la que tenías, no encontré sus canciones"; return@forEach }
            if (old.isNotEmpty() && mode == 0) old.forEach { vm.deletePlaylist(it.id) }
            vm.createPlaylist(list.name, result.songs)
            lists++; total += result.songs.size
            lines += "${list.name}: ${plural(result.songs.size, "canción", "canciones")}"
            if (result.missing.isNotEmpty()) lines += "   No encontré ${result.missing.size}: " + result.missing.take(5).joinToString(", ") + if (result.missing.size > 5) "…" else ""
        }
        report = listOf("Se importaron ${plural(lists, "lista", "listas")} con ${plural(total, "canción", "canciones")}.") + lines
        asking = false
    }

    LaunchedEffect(Unit) {
        found = withContext(Dispatchers.IO) {
            val all = PlaylistImporter.scan(context).map { it to PlaylistImporter.match(it, songs + vm.ocultas.value) }
            // Una lista del sistema y su archivo .m3u son la misma lista: se deja una sola, con preferencia al archivo.
            val unique = LinkedHashMap<String, Pair<FoundList, MatchResult>>()
            all.sortedBy { if (it.first.source.startsWith("Archivo")) 0 else 1 }.forEach { entry ->
                val key = entry.first.name.trim().lowercase() + "|" + entry.second.songs.map { it.id }.joinToString(",")
                unique.putIfAbsent(key, entry)
            }
            unique.values.toList().alfabetico { it.first.name }
        }
        chosen = found.indices.filter { found[it].second.songs.isNotEmpty() }.toSet()
        scanning = false
    }

    Column {
        BackHeader("Importar listas", onBack = onBack)
        when {
            scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = ArvikoBlueLight)
                    Spacer(Modifier.height(12.dp))
                    Text("Buscando listas en tu teléfono…", color = TextSoft)
                }
            }
            report != null -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Listo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                items(report!!.size) { Text(report!![it], color = if (report!![it].startsWith("   ")) TextSoft else Fuerte) }
                item { PrimaryButton("Terminar", modifier = Modifier.fillMaxWidth(), onClick = onBack) }
            }
            found.isEmpty() -> PantallaVacia(Ico.List, "No encontré listas .m3u, .m3u8 ni listas del sistema en tu teléfono.")
            else -> Box(Modifier.fillMaxSize()) {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text("Encontré ${plural(found.size, "lista", "listas")}. Elige cuáles importar.", color = TextSoft, modifier = Modifier.padding(bottom = 6.dp)) }
                    itemsIndexed(found) { i, (list, result) ->
                        val on = i in chosen
                        Row(
                            Modifier.fillMaxWidth().clip(FormaCaja).background(Card).toggleable(on, role = Role.Checkbox) { chosen = if (on) chosen - i else chosen + i }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) ArvikoBlue else CardTop), contentAlignment = Alignment.Center) {
                                if (on) Icon(Ico.Check, null, tint = SobreBoton, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(list.name, fontWeight = FontWeight.SemiBold)
                                Text("${result.songs.size} de ${plural(list.entries.size, "canción encontrada", "canciones encontradas")} · ${list.source}", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Black).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ chosen = if (chosen.size == found.size) emptySet() else found.indices.toSet() }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (chosen.size == found.size) "Quitar la selección" else "Seleccionar todas")
                    }
                    PrimaryButton(if (chosen.isEmpty()) "Elige al menos una lista" else "Importar ${plural(chosen.size, "lista", "listas")}", Ico.Plus, Modifier.fillMaxWidth()) {
                        if (chosen.isNotEmpty()) { if (conflicts > 0) asking = true else runImport(1) }
                    }
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, containerColor = CardHigh,
        title = { Text("Ya tienes listas con ese nombre") },
        text = { Text("$conflicts de las listas elegidas ya existen. ¿Qué hago con ellas?") },
        confirmButton = { TextButton({ runImport(0) }) { Text("Reemplazar") } },
        dismissButton = { Row { TextButton({ runImport(2) }) { Text("Omitir") }; TextButton({ runImport(1) }) { Text("Mantener ambas") } } },
    )
}
