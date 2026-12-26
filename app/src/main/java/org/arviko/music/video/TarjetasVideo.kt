package org.arviko.music.video

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.ui.*
import org.arviko.music.ui.DropdownMenu
import kotlin.math.roundToInt

private val FormaTarjeta = RoundedCornerShape(12.dp)
// Una grabación de pantalla oscura se funde con el fondo negro: este filo dice dónde acaba.
@Composable
private fun Modifier.filo(forma: RoundedCornerShape) = border(0.8.dp, TextMain.copy(alpha = 0.16f), forma)

private val SobreFoto = Color(0xE6141922)

/** «24 dic» si es de este año; si no, con el año. Vacía si el video no tiene fecha. */
internal fun fechaCorta(seg: Long, ahoraMs: Long = System.currentTimeMillis()): String {
    if (seg <= 0) return ""
    val es = java.util.Locale("es")
    val anio = java.text.SimpleDateFormat("yyyy", es)
    val fecha = java.util.Date(seg * 1000)
    val deEste = anio.format(fecha) == anio.format(java.util.Date(ahoraMs))
    return java.text.SimpleDateFormat(if (deEste) "d MMM" else "d MMM yyyy", es).format(fecha)
}

@Composable
private fun BoxScope.DuracionYAvance(v: Video, avance: Avance?) {
    if (v.duracionMs > 0) Text(
        tiempoVideo(v.duracionMs), Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 5.dp, vertical = 1.dp),
        color = Color.White, fontSize = fijo(10.5f), lineHeight = fijo(14f), maxLines = 1,
    )
    LineaDeAvance(avance)
}

@Composable
private fun BoxScope.LineaDeAvance(avance: Avance?) {
    val visto = avance?.visto ?: 0f
    if (visto > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.35f))) {
        Box(Modifier.fillMaxWidth(visto).fillMaxHeight().background(ArvikoBlue))
    }
}

@Composable
private fun BoxScope.Foto(v: Video, medida: MedidaDeFoto = MedidaDeFoto.Normal) {
    val foto = miniatura(v, medida)
    if (foto != null) Image(foto.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    else if (medida != MedidaDeFoto.Grande) Icon(Ico.Video, null, tint = ArvikoBlueLight, modifier = Modifier.align(Alignment.Center).size(26.dp))
}

@Composable
private fun Miniatura(v: Video, avance: Avance?, modifier: Modifier) {
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(CardHigh).filo(RoundedCornerShape(9.dp))) {
        Foto(v)
        DuracionYAvance(v, avance)
    }
}

@Composable
private fun BoxScope.MarcaDeElegido(elegido: Boolean) {
    if (elegido) Box(Modifier.matchParentSize().background(ArvikoBlue.copy(alpha = 0.32f)).border(2.dp, ArvikoBlue, FormaTarjeta))
    Box(
        Modifier.align(Alignment.TopStart).padding(7.dp).size(22.dp).clip(CircleShape).background(if (elegido) ArvikoBlue else Color.Black.copy(alpha = 0.55f)).border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (elegido) Icon(Ico.Check, "Elegido", tint = Color.White, modifier = Modifier.size(14.dp)) }
}

/** [elegido] es null fuera de la selección múltiple. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TarjetaVideo(v: Video, avance: Avance?, elegido: Boolean?, modifier: Modifier, alTocar: () -> Unit, alMantener: () -> Unit) {
    Box(
        modifier.clip(FormaTarjeta).background(CardHigh).filo(FormaTarjeta).combinedClickable(onLongClickLabel = "Seleccionar", onClick = alTocar, onLongClick = alMantener)
            .semantics(mergeDescendants = true) { contentDescription = v.titulo },
    ) {
        Foto(v)
        DuracionYAvance(v, avance)
        if (elegido != null) MarcaDeElegido(elegido)
    }
}

// Todas las tarjetas de una fila miden lo mismo de alto: con reels y videos anchos mezclados quedaban huecos negros debajo.
internal fun altoDeFila(videos: List<Video>): Dp = when {
    videos.none { it.esReel } -> 112.dp
    videos.all { it.esReel } -> 200.dp
    else -> 156.dp
}

@Composable
internal fun FilaDeTarjetas(videos: List<Video>, avances: Map<Long, Avance>, elegidoDe: (Video) -> Boolean?, alTocar: (Video) -> Unit, alMantener: (Video) -> Unit) {
    val alto = remember(videos) { altoDeFila(videos) }
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items(videos, key = { it.id }) { v ->
            TarjetaVideo(v, avances[v.id], elegidoDe(v), Modifier.height(alto).aspectRatio(if (v.esReel) 0.63f else 16f / 9f), { alTocar(v) }, { alMantener(v) })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PortadaVideo(v: Video, avance: Avance?, elegido: Boolean?, alVer: () -> Unit, alEmpezar: () -> Unit, alMantener: () -> Unit) {
    val pantalla = LocalConfiguration.current
    val alto = minOf(pantalla.screenWidthDp * 0.58f, pantalla.screenHeightDp * 0.5f).dp
    val aMedias = avance?.aMedias == true
    Box(
        Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().heightIn(min = alto).clip(RoundedCornerShape(18.dp)).background(CardHigh).filo(RoundedCornerShape(18.dp))
            .combinedClickable(onLongClickLabel = "Seleccionar", onClick = alVer, onLongClick = alMantener),
        contentAlignment = Alignment.BottomStart,
    ) {
        Foto(v, MedidaDeFoto.Grande)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 14.dp)) {
            Text(v.titulo, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            if (elegido == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (aMedias) "Seguir en ${tiempoVideo(avance.posicion)}" else "Ver", Ico.Play, onClick = alVer)
                if (aMedias) Button(
                    alEmpezar, Modifier.pulsable(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = SobreFoto, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) { TextoDeBoton("Desde el inicio") }
            }
        }
        LineaDeAvance(avance?.takeIf { !it.terminado })
        if (elegido != null) MarcaDeElegido(elegido)
    }
}

/** Cómo se reparten las fotos de un cuadro, por columnas: con menos de cuatro, las que hay ocupan todo el sitio. */
internal fun mosaico(videos: List<Video>): List<List<Video>> = when (videos.size) {
    0 -> emptyList()
    1, 2 -> videos.map { listOf(it) }
    3 -> listOf(videos.take(1), videos.drop(1))
    else -> listOf(listOf(videos[0], videos[2]), listOf(videos[1], videos[3]))
}

@Composable
internal fun CuadroCarpeta(g: GrupoDeVideos, modifier: Modifier, deReels: Boolean = false, alTocar: () -> Unit) {
    val cuantos = if (deReels) plural(g.cuantos, "reel", "reels") else plural(g.cuantos, "video", "videos")
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Card).clickable(onClickLabel = "Abrir la carpeta", onClick = alTocar)
            .semantics(mergeDescendants = true) { contentDescription = "${g.nombre}, $cuantos" }.padding(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().aspectRatio(1.55f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            mosaico(g.recientes).forEach { columna ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    columna.forEach { v ->
                        val sola = g.recientes.size == 1
                        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(CardHigh).filo(RoundedCornerShape(7.dp))) { Foto(v, if (sola) MedidaDeFoto.Normal else MedidaDeFoto.Cuadro) }
                    }
                }
            }
        }
        Text(g.nombre, Modifier.padding(start = 5.dp, end = 5.dp, top = 9.dp).clearAndSetSemantics { }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(cuantos, Modifier.padding(start = 5.dp, end = 5.dp, top = 1.dp, bottom = 4.dp).clearAndSetSemantics { }, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

/** [elegido] es null fuera de la selección múltiple. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FilaVideo(v: Video, avance: Avance?, elegido: Boolean?, opciones: List<Opcion>, alTocar: () -> Unit, alMantener: (() -> Unit)?) {
    val fecha = remember(v.fechaSeg) { fechaCorta(v.fechaSeg) }
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(FormaFila).background(if (elegido == true) CardHigh else Card)
            .combinedClickable(onClick = alTocar, onLongClick = alMantener).padding(start = 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Miniatura(v, avance, Modifier.width(if (estrecha()) 96.dp else 112.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(v.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(listOf(fecha, tamanoLegible(v.tamano)).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 2.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
            val estado = when {
                avance == null || avance.visto == 0f -> null
                avance.terminado -> "Visto"
                else -> "Vas por ${tiempoVideo(avance.posicion)}"
            }
            if (estado != null) Text(estado, color = ArvikoBlueSoft, style = MaterialTheme.typography.bodySmall)
        }
        if (elegido != null) Checkbox(elegido, { alTocar() }, Modifier.padding(end = 8.dp))
        else Box {
            IconButton({ menu = true }, Modifier.size(40.dp, 48.dp)) { Icon(Ico.More, "Opciones del video", tint = TenueIcono, modifier = Modifier.size(18.dp)) }
            DropdownMenu(menu, { menu = false }, containerColor = CardHigh, shape = FormaCaja) {
                opciones.forEach { o -> DropdownMenuItem({ Text(o.nombre, color = if (o.peligro) RojoAviso else Color.Unspecified) }, onClick = { menu = false; o.elegir() }) }
            }
        }
    }
}

// Al deslizar rápido entre cientos de videos, cada fila pedía su foto a la vez y ocupaba todos los hilos de lectura.
private val fotos = Dispatchers.IO.limitedParallelism(4)

private val miniaturas = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

internal enum class MedidaDeFoto { Cuadro, Normal, Grande }

private fun claveDeFoto(v: Video, medida: MedidaDeFoto) = "${v.clave}|$medida"

internal fun olvidarMiniatura(v: Video) = MedidaDeFoto.entries.forEach { miniaturas.remove(claveDeFoto(v, it)) }

private const val ANCHO_DE_REEL = 320

private fun leerMiniatura(context: Context, v: Video, pedida: MedidaDeFoto): Bitmap? {
    if (Build.VERSION.SDK_INT < 29) {
        @Suppress("DEPRECATION")
        return MediaStore.Video.Thumbnails.getThumbnail(context.contentResolver, v.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
    }
    // Hasta 512 × 384 Android da la foto pequeña, que en un video de pie se queda en 216 de ancho y se ve borrosa.
    val grande = pedida == MedidaDeFoto.Grande
    val medida = if (grande) Size(960, 640) else if (pedida == MedidaDeFoto.Cuadro) Size(256, 256) else if (v.esReel) Size(360, 640) else Size(480, 270)
    val foto = context.contentResolver.loadThumbnail(v.uri, medida, null)
    if (grande || !v.esReel || foto.width <= ANCHO_DE_REEL) return foto
    return Bitmap.createScaledBitmap(foto, ANCHO_DE_REEL, (foto.height * ANCHO_DE_REEL.toFloat() / foto.width).roundToInt(), true)
}

@Composable
internal fun miniatura(v: Video, medida: MedidaDeFoto = MedidaDeFoto.Normal): Bitmap? {
    val context = LocalContext.current
    val clave = claveDeFoto(v, medida)
    var foto by remember(clave) { mutableStateOf(miniaturas.get(clave)) }
    LaunchedEffect(clave) {
        if (foto == null) foto = withContext(fotos) { runCatching { leerMiniatura(context, v, medida) }.getOrNull()?.also { miniaturas.put(clave, it) } }
    }
    return foto
}
