package org.arviko.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.clip.EnGaleria
import org.arviko.music.data.Galeria
import org.arviko.music.data.Lapso
import org.arviko.music.data.Recuento
import org.arviko.music.data.Song
import org.arviko.music.data.TipoGaleria
import java.io.File

private const val DURA_IMAGEN_S = 6f
private const val TOQUE_CORTO_MS = 350L
private const val PARTE_DE_VOLVER = 0.33f
private val BotonOscuro = Color(0xE60A0D14)

/** El resumen a pantalla completa. Se queda como estaba al abrirlo aunque entretanto suene música y cambien los números. */
@Composable
fun VisorDeResumen(vm: MusicViewModel, lapso: Lapso, alCerrar: () -> Unit) {
    val context = LocalContext.current
    val r by produceState<Recuento?>(null, lapso) { value = vm.resumenes.first { it != null }?.de(lapso); if (value == null) alCerrar() }
    val portadas by produceState<Map<Long, PortadaPintada>?>(null, r) { value = r?.let { leerPortadasDe(context, it) } }
    Box(Modifier.fillMaxSize().background(Color(CASI_NEGRO))) {
        val listo = r; val fotos = portadas
        if (listo != null && fotos != null) {
            LaunchedEffect(listo) { ResumenesVistos.anotar(context, lapso) }
            ImagenesDelResumen(listo, fotos, { s -> vm.player.play(listOf(s), 0) }, alCerrar)
        }
    }
}

@Composable
internal fun ImagenesDelResumen(r: Recuento, portadas: Map<Long, PortadaPintada>, alPoner: (Song) -> Unit, alCerrar: () -> Unit) {
    val context = LocalContext.current
    val accesorios by org.arviko.music.data.Monedas.accesorios.collectAsState()
    val pintor = remember(r, portadas, accesorios) { PintorResumen(context, r, portadas, accesorios) }
    val imagenes = remember(r) { imagenesDe(r) }
    var puesta by rememberSaveable { mutableIntStateOf(0) }
    val segundo = remember { mutableFloatStateOf(0f) }
    var sujeta by remember { mutableStateOf(false) }
    var compartiendo by rememberSaveable { mutableStateOf(false) }
    val quieta = sinAnimaciones()
    // Con el lector de pantalla cada uno pasa a su ritmo: si avanzara sola, cortaría la lectura a la mitad.
    val conLector = remember { (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true }
    fun ir(a: Int) { puesta = a.coerceIn(0, imagenes.lastIndex); segundo.floatValue = 0f }
    LaunchedEffect(puesta, sujeta, compartiendo) {
        if (sujeta || compartiendo) return@LaunchedEffect
        var antes = -1L
        while (true) {
            val ahora = cuadroAlPaso(antes)
            if (antes > 0) segundo.floatValue += ((ahora - antes) / 1e9f).coerceAtMost(.1f)
            antes = ahora
            if (segundo.floatValue >= DURA_IMAGEN_S && !conLector && puesta < imagenes.lastIndex) { ir(puesta + 1); return@LaunchedEffect }
        }
    }
    BackHandler(onBack = alCerrar)
    val imagen = imagenes[puesta]
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Acostado o en una tableta ancha, la imagen conserva la forma de un teléfono en vez de estirarse.
        val ancho = minOf(maxWidth, maxHeight * 0.66f)
        val aUnLado = (maxWidth - ancho) / 2 > if (conLector) 330.dp else 170.dp
        val densidad = LocalDensity.current
        val arriba = WindowInsets.statusBars.getTop(densidad); val abajo = WindowInsets.navigationBars.getBottom(densidad)
        Box(Modifier.width(ancho).fillMaxHeight().clipToBounds()) {
            val medida = with(densidad) { Size(ancho.toPx(), this@BoxWithConstraints.maxHeight.toPx()) }
            val encaje = remember(medida, arriba, abajo, aUnLado) { encajar(medida.width, medida.height, arriba.toFloat(), abajo.toFloat(), with(densidad) { CABECERA.toPx() }, if (aUnLado) 0f else with(densidad) { PIE_CON_BOTON.toPx() }) }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = textoDe(imagen, r); liveRegion = LiveRegionMode.Polite }
                    .pointerInput(imagenes) {
                        awaitEachGesture {
                            val baja = awaitFirstDown()
                            sujeta = true
                            val sube = waitForUpOrCancellation()
                            sujeta = false
                            if (sube != null && sube.uptimeMillis - baja.uptimeMillis < TOQUE_CORTO_MS) ir(if (sube.position.x < size.width * PARTE_DE_VOLVER) puesta - 1 else puesta + 1)
                        }
                    },
            ) {
                val t = if (quieta) PintorResumen.QUIETA else segundo.floatValue
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save(); c.translate(encaje.x, encaje.y); c.scale(encaje.escala, encaje.escala)
                    pintor.pintar(c, imagen, t, encaje.todo); c.restore()
                }
            }
            val principal = r.canciones.firstOrNull()
            if (imagen == Imagen.Cancion && principal?.enTelefono == true) with(densidad) {
                val s = pintor.sitioDePoner
                Box(Modifier.offset((encaje.x + s.left * encaje.escala).toDp(), (encaje.y + s.top * encaje.escala).toDp()).size((s.width() * encaje.escala).toDp(), (s.height() * encaje.escala).toDp())
                    .clip(CircleShape).clickable(onClickLabel = "Poner la canción") { alPoner(principal.song) }.semantics { contentDescription = "Poner ${principal.song.title}"; role = Role.Button })
            }
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    imagenes.indices.forEach { i ->
                        Box(Modifier.weight(1f).fillMaxHeight().drawBehind {
                            val redondo = CornerRadius(size.height / 2)
                            val lleno = if (i < puesta) 1f else if (i > puesta) 0f else if (conLector) 1f else (segundo.floatValue / DURA_IMAGEN_S).coerceAtMost(1f)
                            drawRoundRect(Color.White.copy(alpha = 0.32f), cornerRadius = redondo)
                            if (lleno > 0f) drawRoundRect(Color.White, Offset.Zero, Size(size.width * lleno, size.height), redondo)
                        })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextoAjustado(r.lapso.titulo, MaterialTheme.typography.titleSmall, Modifier.weight(1f), Color.White)
                    IconButton(alCerrar, Modifier.size(48.dp)) { Icon(Ico.Close, "Cerrar", tint = Color.White, modifier = Modifier.size(21.dp)) }
                }
            }
        }
        Row(Modifier.align(if (aUnLado) Alignment.BottomEnd else Alignment.BottomCenter).then(if (aUnLado) Modifier else Modifier.width(ancho)).navigationBarsPadding().padding(end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (conLector) {
                BotonDelVisor("Anterior", null, puesta > 0) { ir(puesta - 1) }
                BotonDelVisor("Siguiente", null, puesta < imagenes.lastIndex) { ir(puesta + 1) }
            }
            BotonDelVisor("Compartir", Ico.Share) { compartiendo = true }
        }
    }
    if (compartiendo) CompartirResumen(r, pintor, imagenes, if (puesta == 0) Imagen.Todo else imagen) { compartiendo = false }
}

@Composable
private fun BotonDelVisor(texto: String, icono: androidx.compose.ui.graphics.vector.ImageVector?, activo: Boolean = true, alTocar: () -> Unit) {
    Row(
        Modifier.alpha(if (activo) 1f else 0.4f).clip(CircleShape).background(BotonOscuro).clickable(activo, role = Role.Button, onClick = alTocar).heightIn(min = 44.dp).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) Icon(icono, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(texto, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

internal class Encaje(val x: Float, val y: Float, val escala: Float, val todo: RectF)

private const val BARRA_DE_ESTADO_DEL_BOCETO = 24f
private const val PRIMER_RENGLON = 88f
private const val ULTIMO_RENGLON = 672f
private val CABECERA = 50.dp
private val PIE_CON_BOTON = 62.dp

/**
 * Coloca el lienzo de los bocetos entre la barra de estado y los botones de Android.
 * El título y «Compartir» no encogen con el lienzo: en pantallas bajas hay que dejarles sitio para que no tapen lo escrito.
 */
internal fun encajar(ancho: Float, alto: Float, arriba: Float, abajo: Float, cabecera: Float, pie: Float): Encaje {
    val libre = alto - arriba - abajo
    val util = ALTO_RESUMEN - BARRA_DE_ESTADO_DEL_BOCETO
    val e = minOf(ancho / ANCHO_RESUMEN, libre / util, (libre - cabecera - pie) / (ULTIMO_RENGLON - PRIMER_RENGLON))
    val x = (ancho - ANCHO_RESUMEN * e) / 2
    val centrado = arriba - BARRA_DE_ESTADO_DEL_BOCETO * e + (libre - util * e) / 2
    val y = centrado.coerceAtMost(alto - abajo - pie - ULTIMO_RENGLON * e).coerceAtLeast(arriba + cabecera - PRIMER_RENGLON * e)
    return Encaje(x, y, e, RectF(-x / e, -y / e, (ancho - x) / e, (alto - y) / e))
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CompartirResumen(r: Recuento, pintor: PintorResumen, imagenes: List<Imagen>, inicial: Imagen, alCerrar: () -> Unit) = Hoja(alCerrar, liso = FondoFormulario) { ContenidoCompartirResumen(r, pintor, imagenes, inicial) }

@Composable
internal fun ContenidoCompartirResumen(r: Recuento, pintor: PintorResumen, imagenes: List<Imagen>, inicial: Imagen) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    // Va de primera la que resume todo, que es la que más se manda.
    val orden = remember(imagenes) { imagenes.sortedBy { it != Imagen.Todo } }
    var elegida by rememberSaveable { mutableStateOf(inicial) }
    val miniaturas by produceState(emptyMap<Imagen, Bitmap>(), pintor) { orden.forEach { i -> val b = dibujar(pintor, i, 200); value = value + (i to b) } }
    val grande by produceState<Bitmap?>(null, pintor, elegida) { value = dibujar(pintor, elegida, 720) }
    var ocupado by remember { mutableStateOf(false) }
    var guardada by remember(elegida) { mutableStateOf(EnGaleria.No) }
    var todas by remember { mutableStateOf(EnGaleria.No) }
    fun guardar(cuales: List<Imagen>, poner: (EnGaleria) -> Unit) {
        if (ocupado) return
        ocupado = true; poner(EnGaleria.Guardando)
        ambito.launch {
            val bien = runCatching { cuales.forEach { guardarEnGaleria(context, pintor, it, r.lapso.titulo) } }.isSuccess
            ocupado = false; poner(if (bien) EnGaleria.Si else EnGaleria.No)
            Toast.makeText(context, if (!bien) "No se pudo guardar. Mira si queda espacio." else if (cuales.size == 1) "Imagen guardada en tu galería" else "${cuales.size} imágenes guardadas en tu galería", Toast.LENGTH_LONG).show()
        }
    }
    val guardarUna = guardaEnGaleria { if (guardada == EnGaleria.No) guardar(listOf(elegida)) { guardada = it } }
    val guardarTodas = guardaEnGaleria { if (todas == EnGaleria.No) guardar(imagenes) { todas = it } }
    val alto = (LocalConfiguration.current.screenHeightDp * 0.4f).dp.coerceIn(150.dp, 420.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()) {
        Text("Compartir resumen", style = MaterialTheme.typography.titleLarge)
        Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.height(alto).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(Card)) {
                (grande ?: miniaturas[elegida])?.let { b -> Image(remember(b) { b.asImageBitmap() }, "Así se verá: ${textoDe(elegida, r)}", Modifier.fillMaxSize()) }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            orden.forEachIndexed { n, i ->
                val esta = i == elegida
                Box(
                    Modifier.size(54.dp, 96.dp).then(if (esta) Modifier.border(2.5.dp, ArvikoBlueLight, RoundedCornerShape(11.dp)) else Modifier).padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Card)
                        .selectable(esta, role = Role.RadioButton) { elegida = i }.semantics { contentDescription = "Imagen ${n + 1}: ${textoDe(i, r)}" },
                ) { miniaturas[i]?.let { b -> Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize().alpha(if (esta) 1f else 0.6f)) } }
            }
        }
        PrimaryButton("Compartir esta imagen", Ico.Share, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            if (!ocupado) { ocupado = true; ambito.launch { try { val b = dibujar(pintor, elegida, 1080); withContext(Dispatchers.IO) { compartirLamina(context, b, "resumen") } } finally { ocupado = false } } }
        }
        SecondaryButton(textoDeGaleria(guardada), if (guardada == EnGaleria.Si) Ico.Check else Ico.Download, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp), guardarUna)
        SecondaryButton(
            when (todas) { EnGaleria.No -> "Guardar las ${imagenes.size} imágenes"; else -> textoDeGaleria(todas) }, if (todas == EnGaleria.Si) Ico.Check else Ico.Download,
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp).heightIn(min = 48.dp), guardarTodas,
        )
    }
}

// Un solo pintor guarda su lienzo y sus textos: dos imágenes a la vez se mezclarían.
private val UNA_A_UNA = Dispatchers.Default.limitedParallelism(1)

private suspend fun dibujar(pintor: PintorResumen, i: Imagen, ancho: Int): Bitmap = withContext(UNA_A_UNA) { PintorResumen.imagen(pintor, i, ancho) }

private suspend fun guardarEnGaleria(context: Context, pintor: PintorResumen, i: Imagen, titulo: String) {
    val b = dibujar(pintor, i, 1080)
    withContext(Dispatchers.IO) {
        val temporal = File(File(context.cacheDir, "compartir").apply { mkdirs() }, "resumen-galeria.png")
        try { temporal.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; Galeria.guardar(context, temporal, "$titulo ${i.ordinal + 1}", TipoGaleria.Foto) } finally { temporal.delete() }
    }
}
