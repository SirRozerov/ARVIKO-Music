package org.arviko.music.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Periodo
import org.arviko.music.data.Resumen
import org.arviko.music.data.calcularResumen

@Composable
private fun rememberResumen(vm: MusicViewModel, periodo: Periodo): Resumen {
    val plays by vm.plays.collectAsState()
    val songs by vm.songs.collectAsState()
    return remember(plays, songs, periodo) { calcularResumen(plays, vm.songMap(), periodo) }
}

internal fun horaTexto(h: Int?) = if (h == null) "—" else "%d:00".format(h)

@Composable
fun TusNumerosCard(vm: MusicViewModel, onOpen: (Periodo) -> Unit) {
    val r = rememberResumen(vm, Periodo.Semana)
    Row(
        Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).pulsable()
            .clickable(onClickLabel = "Ver tus números") { onOpen(Periodo.Semana) }.heightIn(min = 66.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (r.reproducciones == 0) TextoQueCabe("Escucha música y aquí verás tu semana.", MaterialTheme.typography.bodyMedium, Modifier.weight(1f), color = TextSoft, maxLineas = 3)
        else {
            Dato("${r.minutos}", "min esta semana", Modifier.weight(1.15f))
            Dato("${r.racha}", if (r.racha == 1) "día seguido" else "días seguidos", Modifier.weight(1f))
            Dato(horaTexto(r.horaFavorita), "hora favorita", Modifier.weight(1f))
        }
        Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun Dato(valor: String, texto: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        TextoAjustado(valor, MaterialTheme.typography.titleLarge)
        TextoQueCabe(texto, MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp), color = TextSoft, maxLineas = 2)
    }
}

@Composable
fun ResumenScreen(vm: MusicViewModel, inicial: Periodo, onLogros: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var periodo by remember { mutableStateOf(inicial) }
    val r = rememberResumen(vm, periodo)
    Column {
        BackHeader("Tus números", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Periodo.entries.forEach { p -> Pill(p.etiqueta, p == periodo) { periodo = p } }
                }
            }
            item { FilaLogros(vm, onLogros) }
            if (r.reproducciones == 0) item { EmptyState(Ico.Flame, "Todavía no hay reproducciones en este periodo.", mood = MascotMood.Headphones) }
            else {
                item {
                    FlowRow(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Dato("${r.reproducciones}", if (r.reproducciones == 1) "reproducción" else "reproducciones")
                        Dato("${r.minutos}", if (r.minutos == 1L) "minuto" else "minutos")
                        Dato("${r.racha}", if (r.racha == 1) "día seguido" else "días seguidos")
                        Dato(horaTexto(r.horaFavorita), "hora favorita")
                    }
                }
                item { SectionTitle("Canciones más escuchadas", Modifier.offset(x = (-8).dp)) }
                items(r.canciones.take(10).size) { i ->
                    val (s, n) = r.canciones[i]
                    Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).aparecer(i).heightIn(min = 54.dp).padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = TextSoft, modifier = Modifier.width(26.dp))
                        CoverArt(s, 42.dp, RoundedCornerShape(9.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(plural(n, "vez", "veces"), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
                item { SectionTitle("Tus artistas", Modifier.offset(x = (-8).dp)) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        r.artistas.take(5).forEach { (a, n) ->
                            Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(a, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(plural(n, "vez", "veces"), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                item { PrimaryButton("Compartir imagen", Ico.Share, Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 14.dp).heightIn(min = 48.dp)) { ambito.launch { compartirNumeros(context, periodo, r) } } }
            }
        }
    }
}

private suspend fun compartirNumeros(context: Context, periodo: Periodo, r: Resumen) = withContext(Dispatchers.IO) {
    val portadas = r.canciones.take(3).map { (s, _) -> leerPortada(context, s, 200)?.let { b -> if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false) } }
    compartirLamina(context, laminaDeNumeros(context, periodo, r, portadas), "tus-numeros")
}
