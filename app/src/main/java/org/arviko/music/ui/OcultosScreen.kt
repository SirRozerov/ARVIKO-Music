package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.CarpetasOcultas
import org.arviko.music.data.LoOculto
import org.arviko.music.data.Ocultos
import org.arviko.music.data.OpcionDeCarpeta
import org.arviko.music.data.alfabetico
import org.arviko.music.data.carpetaDe
import org.arviko.music.data.nombreDeCarpeta
import org.arviko.music.data.opcionesDeOcultar

internal fun resumenDeOcultos(o: LoOculto): String {
    val partes = listOfNotNull(
        o.canciones.size.takeIf { it > 0 }?.let { plural(it, "canción", "canciones") },
        o.carpetas.todas.size.takeIf { it > 0 }?.let { plural(it, "carpeta", "carpetas") },
    )
    return if (partes.isEmpty()) "No has ocultado nada" else partes.joinToString(" y ") + ". Siguen en tu teléfono; aquí las vuelves a mostrar"
}

@Composable
fun OcultosScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val oculto by Ocultos.estado.collectAsState()
    val ocultas by vm.ocultas.collectAsState()
    val porId = remember(ocultas) { ocultas.associateBy { it.id } }
    val canciones = remember(oculto, porId) { oculto.canciones.map { it to porId[it.id] }.alfabetico { (o, s) -> s?.title ?: o.titulo } }
    val porCarpeta = remember(oculto, ocultas) { oculto.carpetas.todas.associateWith { c -> val esta = if (c in oculto.carpetas.enteras) CarpetasOcultas(setOf(c)) else CarpetasOcultas(sueltas = setOf(c)); ocultas.count(esta::tapa) } }
    Column {
        BackHeader("Ocultos", onBack = onBack)
        if (oculto.vacio) { PantallaVacia(Ico.OjoTachado, "No has ocultado nada. En los tres puntos de una canción está «Ocultar canción», y en Carpetas puedes ocultar una carpeta entera."); return }
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Column(Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nada de esto se ha borrado: los archivos siguen en tu teléfono y conservan su sitio en tus listas.", color = TextSoft, style = MaterialTheme.typography.bodyMedium)
                    SecondaryButton("Mostrar todo", Ico.Ojo) { vm.mostrarTodo() }
                }
            }
            if (oculto.carpetas.todas.isNotEmpty()) item { SectionTitle("Carpetas", Modifier.offset(x = (-8).dp)) }
            items(oculto.carpetas.todas, key = { "c$it" }) { ruta ->
                val madre = oculto.carpetas.madreDe(ruta)
                val detalle = if (madre != null) "También dentro de «$madre», que está oculta" else if (ruta in oculto.carpetas.enteras) "Con sus subcarpetas" else "Sin sus subcarpetas"
                FilaOculta(nombreDeCarpeta(ruta), "$ruta · ${plural(porCarpeta[ruta] ?: 0, "pista", "pistas")} · $detalle", { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(Ico.Folder, null, tint = ArvikoBlueSoft, modifier = Modifier.size(22.dp)) } }) { vm.mostrarCarpeta(ruta) }
            }
            if (canciones.isNotEmpty()) item { SectionTitle("Canciones", Modifier.offset(x = (-8).dp)) }
            items(canciones, key = { (o, _) -> "${o.id}|${o.ruta}" }) { (o, s) ->
                val enOculta = carpetaDe(o.ruta)?.takeIf(oculto.carpetas::oculta)
                val detalle = if (enOculta != null) " · También está oculta su carpeta" else if (s == null) " · No la encuentro ahora en el teléfono" else ""
                FilaOculta(s?.title ?: o.titulo, (s?.artist ?: o.artista) + detalle, { CoverArt(s, 44.dp, RoundedCornerShape(10.dp)) }) { vm.mostrar(o) }
            }
        }
    }
}

@Composable
private fun FilaOculta(titulo: String, detalle: String, dibujo: @Composable () -> Unit, alMostrar: () -> Unit) {
    val botonDebajo = LocalDensity.current.fontScale > 1.5f
    Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).heightIn(min = 56.dp).padding(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        dibujo()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(detalle, color = TextSoft, style = MaterialTheme.typography.bodySmall)
            if (botonDebajo) TextButton(alMostrar, contentPadding = PaddingValues(0.dp)) { Text("Mostrar", color = ArvikoBlueSoft) }
        }
        if (!botonDebajo) TextButton(alMostrar) { Text("Mostrar", color = ArvikoBlueSoft) }
    }
}

/** Oculta la carpeta al momento; si las de más arriba esconderían algo más, pregunta cuál. */
@Composable
fun rememberOcultarCarpeta(vm: MusicViewModel, alTerminar: () -> Unit = {}): (String) -> Unit {
    var opciones by remember { mutableStateOf<List<OpcionDeCarpeta>>(emptyList()) }
    fun ocultar(ruta: String) { opciones = emptyList(); vm.ocultarCarpeta(ruta); alTerminar() }
    if (opciones.isNotEmpty()) AlertDialog(
        onDismissRequest = { opciones = emptyList() }, containerColor = CardHigh,
        title = { Text("¿Qué carpeta oculto?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Se oculta con todo lo que tiene dentro. No se borra nada.", Modifier.padding(bottom = 6.dp), color = TextSoft)
                opciones.forEach { o ->
                    Column(Modifier.fillMaxWidth().clip(FormaFila).background(CardTop).clickable { ocultar(o.ruta) }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(nombreDeCarpeta(o.ruta), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(plural(o.canciones, "pista", "pistas") + if (o.carpetas > 1) " en ${o.carpetas} carpetas" else "", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton({ opciones = emptyList() }) { Text("Cancelar") } },
    )
    return { ruta -> opcionesDeOcultar(ruta, vm.songs.value).let { if (it.size > 1) opciones = it else ocultar(ruta) } }
}
