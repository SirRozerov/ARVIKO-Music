package org.arviko.music.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch
import org.arviko.music.data.Song
import org.arviko.music.data.formatDuration

fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

@Composable
fun HeartButton(on: Boolean, modifier: Modifier = Modifier, lado: Dp = 20.dp, fiesta: Boolean = false, onClick: () -> Unit) {
    val quieta = sinAnimaciones()
    val amor = remember { Animatable(DURA_AMOR_S) }
    val salto = remember { Animatable(1f) }
    var antes by remember { mutableStateOf(on) }
    LaunchedEffect(on) {
        if (on == antes) return@LaunchedEffect
        antes = on
        if (quieta) return@LaunchedEffect
        if (on && fiesta) launch { amor.snapTo(0f); amor.animateTo(DURA_AMOR_S, tween((DURA_AMOR_S * 1000).toInt(), easing = androidx.compose.animation.core.LinearEasing)) }
        salto.snapTo(if (!on) 0.8f else if (fiesta) 0.2f else 0.5f)
        salto.animateTo(1f, spring(dampingRatio = 0.28f, stiffness = 380f))
    }
    IconButton(onClick, if (fiesta) modifier.drawWithContent { drawContent(); corazones(amor.value) } else modifier) {
        Icon(if (on) Ico.Heart else Ico.HeartOutline, if (on) "Quitar de favoritos" else "Añadir a favoritos", tint = if (!on) TenueIcono else if (LocalPaleta.current.aspecto == null) ROJO_AMOR else ArvikoBlueLight, modifier = Modifier.size(lado).graphicsLayer { rotationZ = (salto.value - 1f) * 22f; scaleX = salto.value; scaleY = salto.value })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    sonando: Boolean = true,
    selecting: Boolean,
    selected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavorite: () -> Unit,
    onMore: () -> Unit = {},
    modifier: Modifier = Modifier,
    dato: String? = null,
    asa: (@Composable () -> Unit)? = null,
    vuela: Boolean = false,
) {
    val sitio = remember { Paradero() }
    val vuelo = LocalVuelo.current; val crece = LocalPortadaQueCrece.current
    val alTocar = { if (vuela && !selecting && !isCurrent) vuelo.lanzar(song, sitio.donde(), crece.mini); onClick() }
    val fondo by animateColorAsState(if (selected) ArvikoBlue.copy(alpha = 0.34f) else if (isCurrent) AzulHondo else Card, tween(180), label = "rowBg")
    val justa = anchoUtil() < 300f
    val marcada = selected
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.5.dp).clip(FormaFila).background(fondo).bordeDeFila()
            .pulsable(activo = !selecting)
            .combinedClickable(onClick = alTocar, onLongClick = onLongClick)
            .then(if (selecting) Modifier.semantics { this.selected = marcada } else Modifier)
            .heightIn(min = 54.dp).padding(start = 6.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(selecting, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Box(
                Modifier.padding(start = 4.dp, end = 10.dp).size(22.dp).clip(CircleShape).background(if (selected) ArvikoBlue else CardTop),
                contentAlignment = Alignment.Center,
            ) { if (selected) Icon(Ico.Check, null, tint = SobreBoton, modifier = Modifier.size(15.dp)) }
        }
        CoverArt(song, 42.dp, RoundedCornerShape(9.dp), if (vuela) Modifier.paradero(sitio) else Modifier)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent) { EqBars(sonando); Spacer(Modifier.width(6.dp)) }
                Text(song.title, maxLines = if (justa) 2 else 1, overflow = TextOverflow.Ellipsis, color = if (isCurrent) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                listOf(song.artist, song.album).filter { it.isNotBlank() }.distinct().joinToString(" · "), Modifier.padding(top = 1.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!justa && asa == null) Text(dato ?: formatDuration(song.durationMs), Modifier.padding(start = 8.dp, end = if (selecting) 10.dp else 4.dp), color = if (isCurrent) ArvikoBlueSoft else TextSoft, style = MaterialTheme.typography.bodySmall)
        if (!selecting) {
            if (dato == null) HeartButton(isFavorite, Modifier.size(34.dp, 44.dp), 18.dp, onClick = onFavorite)
            IconButton(onMore, Modifier.size(34.dp, 44.dp)) { Icon(Ico.More, "Más opciones", tint = TenueIcono, modifier = Modifier.size(18.dp)) }
            asa?.invoke()
        }
    }
}

@Composable
fun SelectionBar(
    count: Int,
    onSelectAll: () -> Unit,
    onAddToList: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val acciones: @Composable () -> Unit = {
        val gris = ButtonDefaults.filledTonalButtonColors(containerColor = CardTop, contentColor = TextoBoton)
        Button(onAddToList, shape = FormaBoton, colors = ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = SobreBoton), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("A una lista") }
        FilledTonalButton(onPlayNext, shape = FormaBoton, colors = gris, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Sigue") }
        FilledTonalButton(onAddToQueue, shape = FormaBoton, colors = gris, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("A la cola") }
        FilledTonalButton(onSend, shape = FormaBoton, colors = gris, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Enviar") }
    }
    val quitar: @Composable () -> Unit = {
        if (onRemove != null) TextButton(onRemove) { Text("Quitar de la lista", color = RojoAviso) }
        TextButton(onHide) { Text("Ocultar") }
        TextButton(onDelete) { Text("Borrar del teléfono", color = RojoAviso) }
    }
    if (ventanaBaja()) {
        Row(modifier.fillMaxWidth().cristalO(CardHigh, FormaCaja).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$count", color = TextMain, fontWeight = FontWeight.SemiBold)
                acciones(); TextButton(onSelectAll) { Text("Todas") }; quitar()
            }
            IconButton(onCancel) { Icon(Ico.Close, "Cancelar", tint = TextSoft) }
        }
        return
    }
    Column(modifier.fillMaxWidth().cristalO(CardHigh, FormaCaja).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoQueCabe(plural(count, "seleccionada", "seleccionadas"), MaterialTheme.typography.titleSmall, Modifier.weight(1f), TextMain, FontWeight.SemiBold)
            TextButton(onSelectAll) { Text("Todas") }
            IconButton(onCancel) { Icon(Ico.Close, "Cancelar", tint = TextSoft) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { acciones() }
        FlowRow { quitar() }
    }
}

@Composable
fun BotonCabecera(icono: ImageVector, nombre: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp)) { Icon(icono, nombre, tint = IconoClaro, modifier = Modifier.size(21.dp)) }

/** Título de cada pestaña: nombre grande, cuántas cosas hay y los botones a la derecha. */
@Composable
fun Cabecera(titulo: String, cuenta: Int? = null, subtitulo: String? = null, mascota: Boolean = false, acciones: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (mascota) 12.dp else 18.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mascota && !estrecha()) MascotTocable(MascotMood.Greeting, 44.dp, Modifier.padding(end = 8.dp))
        Column(Modifier.weight(1f)) {
            Row {
                // En pantallas estrechas «ARVIKO Music» se cortaba en «ARVIKO…»: mejor encoger la letra.
                // La cursiva de Enamorados en mayúsculas seguidas no deja leer el nombre de la app.
                val estilo = if (mascota && LocalPaleta.current.aspecto == org.arviko.music.data.Aspecto.Enamorados && LocalLetra.current == null) MaterialTheme.typography.titleLarge.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                else if (subtitulo != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall
                TextoAjustado(titulo, estilo, Modifier.weight(1f, fill = false).alignByBaseline())
                if (cuenta != null) Text("$cuenta", Modifier.padding(start = 8.dp).alignByBaseline(), color = TextSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
            }
            if (subtitulo != null) TextoQueCabe(subtitulo, MaterialTheme.typography.bodySmall, color = TextSoft)
        }
        acciones()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, onMas: (() -> Unit)? = null) =
    Row(
        modifier.fillMaxWidth().then(if (onMas != null) Modifier.clickable(onClick = onMas) else Modifier).padding(start = 16.dp, end = 14.dp, top = 20.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextoQueCabe(text, MaterialTheme.typography.titleMedium, Modifier.weight(1f))
        if (onMas != null) Icon(Ico.ArrowRight, "Ver todo", tint = TextSoft, modifier = Modifier.size(17.dp))
    }

@Composable
fun BackHeader(title: String, acciones: @Composable RowScope.() -> Unit = {}, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack, Modifier.size(48.dp)) { Icon(Ico.Back, "Volver", modifier = Modifier.size(20.dp)) }
        TextoQueCabe(title, MaterialTheme.typography.headlineSmall, Modifier.weight(1f).padding(start = 2.dp, end = 12.dp), maxLineas = if (estrecha()) 2 else 1)
        acciones()
    }
}

// Una sola línea: si no cabe, la letra se encoge en vez de partir el botón en dos («Mezclar / todo»).
@Composable
fun TextoAjustado(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontWeight: FontWeight? = null, textAlign: androidx.compose.ui.text.style.TextAlign? = null) =
    Text(text, modifier, color = color, style = style, fontWeight = fontWeight, textAlign = textAlign, maxLines = 1, softWrap = false,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = minimo(7f), maxFontSize = style.fontSize))

/** Alto de lo que flota abajo (mini reproductor y pestañas): lo que se pega al borde debe quedar por encima. */
val LocalAltoInferior = compositionLocalOf { 0.dp }

@Composable
internal fun TextoDeBoton(text: String) = if (letraGrande() > 1.15f && ' ' in text) TextoQueCabe(text, MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) else Text(text, maxLines = 1,
    // En em para que encoja con la letra: con un interlineado fijo no cabía en el alto del botón y la letra bajaba hasta el mínimo.
    style = MaterialTheme.typography.labelLarge.copy(lineHeight = 1.25.em),
    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = minimo(8f), maxFontSize = MaterialTheme.typography.labelLarge.fontSize))

@Composable
internal fun GrisBoton() = ButtonDefaults.filledTonalButtonColors(containerColor = CardHigh, contentColor = TextoBoton)

@Composable
fun PrimaryButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick, modifier = modifier.pulsable(), colors = ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = SobreBoton), shape = FormaBoton, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        if (icon != null) { Icon(icon, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)) }
        TextoDeBoton(text)
    }
}

@Composable
fun SecondaryButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick, modifier = modifier.pulsable(), colors = GrisBoton(), shape = FormaBoton, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        if (icon != null) { Icon(icon, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)) }
        TextoDeBoton(text)
    }
}

@Composable
fun Collage(songs: List<Song>, size: Dp, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(10.dp), coverPath: String? = null) {
    val half = size / 2
    val propia = rememberFileBitmap(coverPath, (size.value * androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.density).toInt().coerceAtLeast(64))
    Box(Modifier.size(size).clip(shape).background(CardHigh)) {
        if (propia != null) androidx.compose.foundation.Image(propia.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else if (songs.isEmpty()) Icon(Ico.List, null, tint = ArvikoBlueLight, modifier = Modifier.align(Alignment.Center).size(size / 2))
        else {
            val fotos = rememberPortadas(songs, 4)
            val px = (size.value * androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.density).toInt().coerceAtLeast(64)
            if (fotos?.size == 4) Column { for (r in 0..1) Row { for (col in 0..1) CoverArt(fotos[r * 2 + col], half, RoundedCornerShape(0.dp)) } }
            else if (fotos?.size == 3) Row {
                CoverFill(fotos[0], px, Modifier.size(half, size))
                Column { for (n in 1..2) CoverArt(fotos[n], half, RoundedCornerShape(0.dp)) }
            }
            else if (fotos?.size == 2) Row { fotos.forEach { CoverFill(it, px, Modifier.size(half, size)) } }
            else CoverArt(fotos?.firstOrNull(), size, RoundedCornerShape(0.dp), esperando = fotos == null)
        }
    }
}

fun formatTotal(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier, mood: MascotMood = MascotMood.Sleeping) {
    Column(modifier.fillMaxWidth().padding(horizontal = if (estrecha()) 20.dp else 40.dp, vertical = if (ventanaBaja()) 16.dp else 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MascotTocable(mood, 96.dp)
        Spacer(Modifier.height(14.dp))
        Text(text, color = TextSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** [EmptyState] suelto, fuera de una lista: con la letra grande o el teléfono acostado se puede deslizar. */
@Composable
fun PantallaVacia(icon: ImageVector, text: String, mood: MascotMood = MascotMood.Sleeping) =
    EmptyState(icon, text, Modifier.verticalScroll(rememberScrollState()).padding(bottom = finDeLista()), mood)

@Composable
fun Ficha(icon: ImageVector, title: String, count: Int, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(FormaCaja).background(Card).pulsable().clickable(onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        TextoAjustado(title, MaterialTheme.typography.titleSmall, Modifier.weight(1f).padding(horizontal = 10.dp))
        Text(count.toString(), color = TextSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val fondo by animateColorAsState(if (selected) ArvikoBlue else CardHigh, tween(180), label = "pill")
    Text(
        text, color = if (selected) SobreBoton else TextSoft, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(FormaBoton).background(fondo).pulsable().selectable(selected, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}
