package org.arviko.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Lapso
import org.arviko.music.data.Periodo
import org.arviko.music.data.Recuento
import org.arviko.music.data.Resumenes
import org.arviko.music.data.SemanaEnCurso
import org.arviko.music.data.Song

/** Qué resúmenes ya se abrieron: los demás llevan «Nuevo» en Inicio. */
internal object ResumenesVistos {
    private const val CUANTOS = 12
    private val _vistos = MutableStateFlow<Set<String>?>(null)
    private fun prefs(context: Context) = context.getSharedPreferences("resumenes", Context.MODE_PRIVATE)

    fun de(context: Context): StateFlow<Set<String>?> {
        if (_vistos.value == null) _vistos.value = prefs(context).getStringSet("vistos", emptySet()).orEmpty().toSet()
        return _vistos
    }

    fun anotar(context: Context, lapso: Lapso) {
        val hay = de(context).value.orEmpty()
        if (lapso.clave in hay) return
        // Solo los de Inicio llevan la marca: los viejos sobran. La fecha va al final de la clave.
        val nuevos = (hay + lapso.clave).sortedByDescending { it.substringAfter('-') }.take(CUANTOS).toSet()
        _vistos.value = nuevos
        prefs(context).edit().putStringSet("vistos", nuevos).apply()
    }
}

private val COLORES = LruCache<String, Int>(40)

@Composable
private fun rememberFondoDe(song: Song?): Color {
    val context = LocalContext.current
    val clave = song?.let { "${it.id}:${it.coverPath}:${it.modifiedAt}" }
    val hondo by produceState(clave?.let(COLORES::get), clave) {
        if (song == null || clave == null) return@produceState
        value = COLORES[clave] ?: withContext(Dispatchers.IO) { PortadaPintada(leerPortada(context, song, 96)).hondo }.also { COLORES.put(clave, it) }
    }
    return Color(hondo ?: CASI_NEGRO)
}

private val Recuento.cara: Song? get() = canciones.firstOrNull()?.song

@Composable
fun TusResumenes(vm: MusicViewModel, alVerNumeros: () -> Unit, alAbrir: (Lapso) -> Unit) {
    val r by vm.resumenes.collectAsState()
    ContenidoTusResumenes(r, alVerNumeros, alAbrir)
}

@Composable
internal fun ContenidoTusResumenes(r: Resumenes?, alVerNumeros: () -> Unit, alAbrir: (Lapso) -> Unit) {
    val vistos by ResumenesVistos.de(LocalContext.current).collectAsState()
    SectionTitle("Tus resúmenes", onMas = alVerNumeros)
    val alto = (158 * letraGrande().coerceAtMost(1.5f)).dp
    when {
        r == null -> Spacer(Modifier.height(alto))
        r.recientes.isEmpty() -> EsperaDelResumen(r.semana, alVerNumeros)
        anchoUtil() < 320f && r.recientes.size > 1 -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.recientes.forEach { TarjetaDeResumen(it, it.lapso.clave !in vistos.orEmpty(), Modifier.width(136.dp).height(alto)) { alAbrir(it.lapso) } }
        }
        else -> Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.recientes.forEach { TarjetaDeResumen(it, it.lapso.clave !in vistos.orEmpty(), Modifier.weight(1f).height(alto)) { alAbrir(it.lapso) } }
        }
    }
}

@Composable
private fun TarjetaDeResumen(r: Recuento, nuevo: Boolean, modifier: Modifier, alTocar: () -> Unit) {
    val fondo = rememberFondoDe(r.cara)
    Box(modifier.aparecer(0).pulsable().clip(FormaCaja).background(fondo).clickable(onClickLabel = "Ver el resumen", onClick = alTocar)) {
        CoverFill(r.cara, 420, Modifier.fillMaxWidth().fillMaxHeight(0.76f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.28f to fondo.copy(alpha = 0f), 0.72f to fondo)))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 11.dp, end = 8.dp, bottom = 11.dp)) {
            TextoAjustado(r.lapso.titulo, MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = Color.White, fontWeight = FontWeight.Bold)
            TextoAjustado(if (r.minutos == 1L) "1 minuto" else "${conPuntos(r.minutos)} minutos", MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.82f))
        }
        if (nuevo) Text("Nuevo", Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(9.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 2.dp),
            color = Color(0xFF0A4FC4), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun EsperaDelResumen(s: SemanaEnCurso, alTocar: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).pulsable().clickable(onClickLabel = "Ver tus números", onClick = alTocar).padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(MascotMood.Headphones, 62.dp, Modifier.clearAndSetSemantics { })
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            TextoQueCabe(if (s.minutos > 0) "Tu semana sale el lunes" else "Aquí saldrá tu semana", MaterialTheme.typography.titleSmall)
            TextoQueCabe(if (s.minutos > 0) "Llevas ${if (s.minutos == 1L) "1 minuto" else "${conPuntos(s.minutos)} minutos"}" else "Escucha música y el lunes tendrás tu resumen", MaterialTheme.typography.bodySmall, Modifier.padding(top = 2.dp), color = TextSoft, maxLineas = 3)
            Row(Modifier.padding(top = 9.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                s.dias.forEach { Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (it) ArvikoBlue else CardTop)) }
            }
        }
    }
}

@Composable
fun ResumenesAnterioresScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val r by vm.resumenes.collectAsState()
    Column {
        BackHeader("Resúmenes anteriores", onBack = onBack)
        val todos = r ?: return@Column
        if (todos.completos.isEmpty() && todos.enCurso.isEmpty()) return@Column PantallaVacia(Ico.Clock, "Aquí se guardan tus resúmenes de cada semana, mes y año. El primero sale el lunes.", MascotMood.Headphones)
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for ((periodo, nombre) in listOf(Periodo.Anio to "Años", Periodo.Mes to "Meses", Periodo.Semana to "Semanas")) {
                val corre = todos.enCurso.filter { it.lapso.periodo == periodo }
                val hechos = todos.completos.filter { it.lapso.periodo == periodo }
                if (corre.isEmpty() && hechos.isEmpty()) continue
                item(key = nombre) { SectionTitle(nombre, Modifier.offset(x = (-8).dp)) }
                items(corre + hechos, key = { it.lapso.clave }) { uno ->
                    val completo = uno.lapso.sale <= todos.hoy
                    FilaDeResumen(uno, uno.lapso.enLista(todos.hoy), if (completo) (if (uno.minutos == 1L) "1 minuto" else "${conPuntos(uno.minutos)} minutos") else uno.lapso.cuandoSale()) { vm.resumenAbierto = uno.lapso }
                }
            }
        }
    }
}

@Composable
private fun FilaDeResumen(r: Recuento, titulo: String, detalle: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(FormaFila).background(Card).pulsable().clickable(onClickLabel = "Ver el resumen", onClick = alTocar).heightIn(min = 54.dp).padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(r.cara, 42.dp, RoundedCornerShape(9.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall)
            Text(detalle, color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Ico.Play, null, tint = TenueIcono, modifier = Modifier.size(13.dp))
    }
}

private const val PORTADA_GRANDE = 720
private const val PORTADA_CHICA = 360

/** Lee de una vez todas las portadas que salen en el resumen; las de la canción y el artista principales, grandes. */
internal suspend fun leerPortadasDe(context: Context, r: Recuento): Map<Long, PortadaPintada> = withContext(Dispatchers.IO) {
    val grandes = listOfNotNull(r.canciones.getOrNull(0)?.song, r.canciones.getOrNull(1)?.song, r.artistas.firstOrNull()?.masPuesta).mapTo(HashSet()) { it.id }
    (r.canciones.map { it.song } + r.artistas.map { it.masPuesta }).distinctBy { it.id }.associate { s ->
        val b = leerPortada(context, s, if (s.id in grandes) PORTADA_GRANDE else PORTADA_CHICA)
        // Las del sistema pueden venir en memoria gráfica, y esas no se dejan pintar en la imagen que se comparte.
        s.id to PortadaPintada(b?.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) })
    }
}
