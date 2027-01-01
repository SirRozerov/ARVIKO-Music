package org.arviko.music.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import org.arviko.music.data.Catalogo
import org.arviko.music.data.Periodo
import org.arviko.music.data.Resumen
import org.arviko.music.data.calcularResumen
import org.arviko.music.data.claveDeArtista

@Composable
private fun rememberResumen(vm: MusicViewModel, periodo: Periodo): Resumen {
    val plays by vm.plays.collectAsState()
    val songs by vm.songs.collectAsState()
    return remember(plays, songs, periodo) { calcularResumen(plays, vm.songMap(), periodo) }
}

internal fun horaTexto(h: Int?) = if (h == null) "—" else "%d:00".format(h)

@Composable
private fun Dato(valor: String, texto: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        TextoAjustado(valor, MaterialTheme.typography.titleLarge)
        TextoQueCabe(texto, MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp), color = TextSoft, maxLineas = 2)
    }
}

@Composable
fun ResumenScreen(vm: MusicViewModel, inicial: Periodo, onLogros: () -> Unit, onAnteriores: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var periodo by remember { mutableStateOf(inicial) }
    val r = rememberResumen(vm, periodo)
    val songs by vm.songs.collectAsState()
    val caras = remember(songs, r.artistas) { val claves = r.artistas.take(5).mapTo(HashSet()) { claveDeArtista(it.first) }; Catalogo.de(songs).artistas.filter { it.clave in claves }.associate { it.clave to it.canciones } }
    Column {
        BackHeader("Tus números", onBack = onBack)
        val desplazada = rememberLazyListState()
        val entrando = rememberEntrando(desplazada, r.reproducciones > 0)
        LazyColumn(state = desplazada, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Periodo.entries.forEach { p -> Pill(p.etiqueta, p == periodo) { periodo = p } }
                }
            }
            item { SettingsRow(Ico.Clock, "Resúmenes anteriores", "Tus semanas, meses y años en imágenes", onAnteriores) }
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
                    Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).aparecer(i, entrando).heightIn(min = 54.dp).padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            Row(Modifier.fillMaxWidth().clip(FormaFila).background(Card).heightIn(min = 54.dp).padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CoverArtDe(caras[claveDeArtista(a)].orEmpty(), 42.dp, CircleShape)
                                Text(a, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
