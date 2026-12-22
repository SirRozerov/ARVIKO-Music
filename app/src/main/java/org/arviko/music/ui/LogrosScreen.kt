package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Logro
import org.arviko.music.data.MemoriaLogros
import org.arviko.music.data.calcularLogros

/** null mientras se cuentan: con cero reproducciones de mentira parecería que se perdieron. */
@Composable
internal fun rememberLogros(vm: MusicViewModel): List<Logro>? {
    val context = LocalContext.current
    val plays by vm.plays.collectAsState()
    val songs by vm.songs.collectAsState()
    val favoritas by vm.favoriteIds.collectAsState()
    val listas by vm.playlists.collectAsState()
    return produceState<List<Logro>?>(null, plays, songs, favoritas, listas) {
        value = withContext(Dispatchers.Default) { MemoriaLogros(context).conservar(calcularLogros(plays, songs.associateBy { it.id }, favoritas.size, listas.size)) }
    }.value
}

@Composable
fun FilaLogros(vm: MusicViewModel, onOpen: () -> Unit) {
    val context = LocalContext.current
    val logros = rememberLogros(vm) ?: return
    val nuevos = remember(logros) { MemoriaLogros(context).nuevos(logros).size }
    SettingsRow(Ico.Star, "Logros", "${logros.count { it.hecho }} de ${logros.size}" + if (nuevos > 0) " · " + plural(nuevos, "nuevo", "nuevos") else "", onOpen)
}

@Composable
fun LogrosScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    val logros = rememberLogros(vm)
    // Se guardan los nuevos antes de marcarlos vistos: si no, la etiqueta desaparecería nada más abrir.
    var nuevos by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(logros) {
        if (logros == null) return@LaunchedEffect
        val memoria = MemoriaLogros(context)
        nuevos = nuevos.orEmpty() + memoria.nuevos(logros).map { it.id }
        memoria.marcarVistos(logros)
    }
    Column {
        BackHeader("Logros", onBack)
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val todos = logros.orEmpty()
            val (hechos, faltan) = todos.partition { it.hecho }
            if (hechos.isNotEmpty()) item { SectionTitle("Conseguidos · ${hechos.size}", Modifier.offset(x = (-8).dp)) }
            items(hechos, key = { it.id }) { l ->
                FilaLogro(l, l.id in nuevos.orEmpty()) { ambito.launch { withContext(Dispatchers.IO) { compartirLamina(context, laminaDeLogro(context, l), "logro") } } }
            }
            if (faltan.isNotEmpty()) item { SectionTitle("Por conseguir · ${faltan.size}", Modifier.offset(x = (-8).dp)) }
            items(faltan.sortedByDescending { it.lleva.toDouble() / it.meta }, key = { it.id }) { l -> FilaLogro(l, false, null) }
        }
    }
}

@Composable
private fun FilaLogro(l: Logro, nuevo: Boolean, alCompartir: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(FormaFila).background(if (nuevo) AzulHondo else Card).heightIn(min = 62.dp).padding(start = 12.dp, end = if (alCompartir != null) 2.dp else 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (anchoUtil() >= 220f) Box(Modifier.padding(end = 12.dp).size(38.dp).clip(CircleShape).background(if (l.hecho) ArvikoBlue else CardTop), contentAlignment = Alignment.Center) {
            Icon(Ico.Star, null, tint = if (l.hecho) Color.White else TenueIcono, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f)) {
            TextoQueCabe(l.titulo, MaterialTheme.typography.titleSmall, maxLineas = 2)
            TextoQueCabe(if (nuevo) "Nuevo · ${l.dicho}" else if (l.hecho) l.dicho else l.explica, MaterialTheme.typography.bodySmall, color = if (nuevo) ArvikoBlueSoft else TextSoft, maxLineas = 3)
            if (!l.hecho) {
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF28303F))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((l.lleva.toFloat() / l.meta).coerceIn(0f, 1f)).background(ArvikoBlueLight))
                }
                Text("${l.lleva} de ${l.meta}", Modifier.padding(top = 3.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (alCompartir != null) IconButton(alCompartir, Modifier.size(48.dp)) { Icon(Ico.Share, "Compartir «${l.titulo}»", tint = ArvikoBlueSoft, modifier = Modifier.size(20.dp)) }
    }
}
