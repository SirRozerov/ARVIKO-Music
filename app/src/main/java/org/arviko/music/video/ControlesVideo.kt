package org.arviko.music.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.ui.ArvikoBlue
import org.arviko.music.ui.ArvikoBlueSoft
import org.arviko.music.ui.Ico
import org.arviko.music.ui.MascotMood
import org.arviko.music.ui.MascotTocable
import org.arviko.music.ui.PrimaryButton
import org.arviko.music.ui.RojoAviso
import org.arviko.music.ui.TextSoft
import org.arviko.music.ui.anchoUtil
import org.arviko.music.ui.estrecha
import org.arviko.music.ui.letraGrande
import org.arviko.music.ui.ventanaBaja

data class Opcion(val nombre: String, val elegida: Boolean = false, val cierra: Boolean = true, val peligro: Boolean = false, val elegir: () -> Unit)

data class EstadoVideo(
    val titulo: String = "",
    val sonando: Boolean = false,
    val terminado: Boolean = false,
    val duracion: Long = 0,
    val velocidad: Float = 1f,
    val hayAnterior: Boolean = false,
    val haySiguiente: Boolean = false,
    val bloqueado: Boolean = false,
    val subtitulos: List<Opcion> = emptyList(),
    val sonidos: List<Opcion> = emptyList(),
    val error: String? = null,
    val aviso: String? = null,
    val siguioEn: Long = 0,
    val repetir: Boolean = false,
    val apagarEn: Int = 0,
    val retrasoMs: Long? = null,
    val puedeFlotar: Boolean = false,
    val propio: Boolean = true,
    val fecha: String = "",
    val calidad: String? = null,
    val letra: LetraSubtitulos = LetraSubtitulos.Normal,
    val conIntro: Boolean = false,
    val vertical: Boolean = false,
)

class AccionesVideo(
    val volver: () -> Unit = {},
    val pausar: () -> Unit = {},
    val buscar: (Long) -> Unit = {},
    val saltar: (Long) -> Unit = {},
    val anterior: () -> Unit = {},
    val siguiente: () -> Unit = {},
    val bloquear: (Boolean) -> Unit = {},
    val velocidad: (Float) -> Unit = {},
    val ajuste: () -> Unit = {},
    val girar: () -> Unit = {},
    val completa: (Boolean) -> Unit = {},
    val abrirSubtitulos: () -> Unit = {},
    val desdeElPrincipio: () -> Unit = {},
    val repetir: () -> Unit = {},
    val temporizador: (Int) -> Unit = {},
    val retrasar: (Long?) -> Unit = {},
    val letra: (LetraSubtitulos) -> Unit = {},
    val flotar: () -> Unit = {},
    val compartir: () -> Unit = {},
    val musica: () -> Unit = {},
    val detalles: () -> Unit = {},
    val borrar: () -> Unit = {},
)

internal enum class Panel(val titulo: String) { Velocidad("Velocidad"), Subtitulos("Subtítulos"), Sonido("Pista de sonido"), Mas("Opciones"), Temporizador("Apagar el video en"), Retraso("Retraso de subtítulos"), Letra("Tamaño de los subtítulos") }

enum class LetraSubtitulos(val nombre: String, val escala: Float) { Chica("Pequeño", 0.8f), Normal("Normal", 1f), Grande("Grande", 1.3f), MuyGrande("Muy grande", 1.65f) }

internal val MINUTOS = listOf(15, 30, 45, 60)

internal fun nombreRetraso(ms: Long) = if (ms == 0L) "Sin retraso" else (if (ms > 0) "+" else "−") + "%.1f s".format(java.util.Locale.ROOT, kotlin.math.abs(ms) / 1000f).replace('.', ',')

internal val VELOCIDADES = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

internal fun nombreVelocidad(v: Float) = v.toBigDecimal().stripTrailingZeros().toPlainString().replace('.', ',') + "×"

internal fun escenaDelReproductor(sonando: Boolean, terminado: Boolean, conError: Boolean): MascotMood = when {
    conError -> MascotMood.Sad
    terminado -> MascotMood.Clapping
    sonando -> MascotMood.Popcorn
    else -> MascotMood.Sleeping
}

private val SOBRE_IMAGEN = Color.Black.copy(alpha = 0.55f)
private val ARRIBA_OSCURO = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))
private val ABAJO_OSCURO = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))

@Composable
private fun BoxScope.BarraDeArriba(e: EstadoVideo, a: AccionesVideo, onPanel: (Panel?) -> Unit) = Row(
    Modifier.align(Alignment.TopCenter).fillMaxWidth().background(ARRIBA_OSCURO).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    BotonVideo(Ico.Back, "Volver", onClick = a.volver)
    Text(e.titulo, Modifier.weight(1f).padding(horizontal = 4.dp), color = Color.White, maxLines = if (ventanaBaja() || anchoUtil() < 250f) 1 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    BotonVideo(Ico.Candado, "Bloquear toques") { a.bloquear(true) }
    if (e.puedeFlotar) BotonVideo(Ico.Flotante, "Ventana flotante", onClick = a.flotar)
    BotonVideo(Ico.MenuDots, "Más opciones") { onPanel(Panel.Mas) }
}

/** Botones encima del video, acostado o a pantalla completa. [usando] avisa de que la persona está en ello para no esconderlos. */
@Composable
internal fun ControlesEncima(e: EstadoVideo, posicion: () -> Long, a: AccionesVideo, onPanel: (Panel?) -> Unit, usando: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // En pantallas muy bajas, encima de la barra taparía el +10.
        val introAbajo = maxHeight < 380.dp
        BarraDeArriba(e, a, onPanel)
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(if (anchoUtil() < 420f) 6.dp else 22.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonesDeMarcha(e, a, usando, sobreImagen = true)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ABAJO_OSCURO).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 20.dp)) {
            if (e.conIntro && !introAbajo) BotonIntro(Modifier.align(Alignment.End)) { a.saltar(INTRO_MS); usando() }
            LineaConTiempos(e, posicion, a, usando, tiemposDebajo = false)
            FilaDeHerramientas(e, a, onPanel) {
                BotonVideo(Ico.SalirCompleta, "Salir de pantalla completa") { a.completa(false); usando() }
                BotonRepetir(e, a, usando)
                if (e.conIntro && introAbajo) BotonIntro(Modifier) { a.saltar(INTRO_MS); usando() }
            }
        }
    }
}

/** Un reel no lleva botones: TalkBack hace lo mismo con acciones sobre la imagen. */
internal fun Modifier.accionesDelReel(e: EstadoVideo, a: AccionesVideo, activas: Boolean, abrirMenu: () -> Unit): Modifier = if (!activas) this else semantics {
    contentDescription = "Reel: ${e.titulo}"
    stateDescription = if (e.sonando) "Reproduciendo" else "En pausa"
    if (e.error == null) onClick(if (e.sonando) "Pausar" else "Reproducir") { a.pausar(); true }
    onLongClick("Abrir las opciones") { abrirMenu(); true }
    customActions = listOfNotNull(
        if (e.haySiguiente) CustomAccessibilityAction("Video siguiente") { a.siguiente(); true } else null,
        if (e.hayAnterior) CustomAccessibilityAction("Video anterior") { a.anterior(); true } else null,
        CustomAccessibilityAction("Adelantar 10 segundos") { a.saltar(10_000); true },
        CustomAccessibilityAction("Atrasar 10 segundos") { a.saltar(-10_000); true },
        CustomAccessibilityAction("Volver") { a.volver(); true },
    )
}

/** Sin esto, un reel en pausa parecía trabado. No es un botón: el toque lo recibe la imagen. */
@Composable
internal fun BoxScope.MarcaDePausa() = Icon(Ico.Play, null, Modifier.align(Alignment.Center).size(64.dp), tint = Color.White.copy(alpha = 0.55f))

@Composable
private fun MandosDelReel(e: EstadoVideo, posicion: () -> Long, a: AccionesVideo, onPanel: (Panel?) -> Unit) = Column(Modifier.padding(horizontal = 18.dp)) {
    LineaConTiempos(e, posicion, a, {}, tiemposDebajo = !ventanaBaja())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { BotonesDeMarcha(e, a, {}, sobreImagen = false, conPausa = false) }
    FilaDeHerramientas(e, a, onPanel) { BotonVideo(Ico.Candado, "Bloquear toques") { a.bloquear(true) } }
}

/** Lo que dura casi cualquier intro de serie. Va aparte del +10 para no tocarlo por error. */
internal const val INTRO_MS = 85_000L

@Composable
internal fun BotonIntro(modifier: Modifier, onClick: () -> Unit) = Box(modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "Adelantar 85 segundos" }, contentAlignment = Alignment.Center) {
    Text("+85 s", Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xD9141922)).border(0.8.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 7.dp), color = Color.White, fontSize = fijo(14f), fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** Al acabar un capítulo. En la ventanita solo cabe la cuenta. */
@Composable
internal fun SiguienteCapitulo(titulo: String, faltan: Int, chico: Boolean, verYa: () -> Unit, cancelar: () -> Unit) {
    if (chico) return Text("Siguiente en $faltan", Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.75f)).padding(horizontal = 10.dp, vertical = 5.dp), color = Color.White, fontSize = fijo(13f), maxLines = 1)
    Column(
        Modifier.padding(12.dp).widthIn(max = 380.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF2141922)).pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Siguiente capítulo en $faltan", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        Text(titulo, Modifier.padding(vertical = 4.dp), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.TextButton(cancelar) { Text("Cancelar", color = Color.White, maxLines = 1) }
            PrimaryButton("Ver ya", Ico.Play, onClick = verYa)
        }
    }
}

/** Lo único que se ve encima de un vertical. */
@Composable
internal fun BoxScope.LineaFina(duracion: Long, posicion: () -> Long) {
    val azul = ArvikoBlue
    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)) {
        drawRect(Color.White.copy(alpha = 0.35f))
        drawRect(azul, size = size.copy(width = size.width * (posicion().toFloat() / duracion.coerceAtLeast(1)).coerceIn(0f, 1f)))
    }
}

/** Lo que va sobre la imagen con el teléfono de pie: solo cerrar y pantalla completa. */
@Composable
internal fun BoxScope.EsquinasDelVideo(a: AccionesVideo) = Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(ARRIBA_OSCURO).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    BotonVideo(Ico.Down, "Cerrar el video", onClick = a.volver)
    BotonVideo(Ico.Completa, "Pantalla completa") { a.completa(true) }
}

/** Debajo del video, con el teléfono de pie. Los controles no se esconden; solo se deslizan con la lista si no caben. */
@Composable
internal fun PanelDePie(e: EstadoVideo, posicion: () -> Long, a: AccionesVideo, onPanel: (Panel?) -> Unit, cabecera: (@Composable () -> Unit)? = null, buscando: Boolean = false, lista: LazyListScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
        val fijos = maxHeight / letraGrande() >= 430.dp
        // Una para cada forma: al compartirla, pasar de una a otra con el video recién abierto dejaba los controles deslizados fuera.
        val rueda = key(fijos) { rememberLazyListState() }
        LaunchedEffect(e.titulo) { rueda.scrollToItem(0) }
        // Con el teclado abierto no cabían a la vez los botones y lo encontrado.
        val escribiendo = buscando && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        val controles: @Composable () -> Unit = {
            Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (anchoUtil() >= 250f) MascotTocable(escenaDelReproductor(e.sonando, e.terminado, e.error != null), if (estrecha()) 56.dp else 76.dp, Modifier.padding(end = 14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.titulo, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                        val datos = listOfNotNull(e.fecha.ifBlank { null }, e.calidad).joinToString(" · ")
                        if (datos.isNotEmpty()) Text(datos, Modifier.padding(top = 3.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                    BotonVideo(Ico.MenuDots, "Más opciones") { onPanel(Panel.Mas) }
                }
                LineaConTiempos(e, posicion, a, {}, tiemposDebajo = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { BotonesDeMarcha(e, a, {}, sobreImagen = false) }
                FilaDeHerramientas(e, a, onPanel, Modifier.padding(top = 6.dp)) {
                    BotonVideo(Ico.Flotante, "Ventana flotante", activo = e.puedeFlotar, onClick = a.flotar)
                    BotonVideo(Ico.Candado, "Bloquear toques") { a.bloquear(true) }
                }
            }
        }
        if (fijos) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!escribiendo) controles()
            cabecera?.invoke()
            LazyColumn(Modifier.weight(1f).fillMaxWidth().imePadding(), rueda, contentPadding = PaddingValues(bottom = 12.dp), content = lista)
        } else LazyColumn(Modifier.fillMaxSize().imePadding(), rueda, contentPadding = PaddingValues(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!escribiendo) item(key = "controles") { controles() }
            if (cabecera != null) stickyHeader(key = "cabecera") { Box(Modifier.background(Color.Black)) { cabecera() } }
            lista()
        }
    }
}

@Composable
private fun BotonesDeMarcha(e: EstadoVideo, a: AccionesVideo, usando: () -> Unit, sobreImagen: Boolean, conPausa: Boolean = true) {
    val fondo = if (sobreImagen) Modifier.background(SOBRE_IMAGEN, CircleShape) else Modifier
    BotonSalto("−10", "Atrasar 10 segundos", sobreImagen) { a.saltar(-10_000); usando() }
    BotonVideo(Ico.Prev, "Video anterior", fondo, activo = e.hayAnterior) { a.anterior(); usando() }
    if (conPausa) Box(Modifier.size(66.dp).clip(CircleShape).background(ArvikoBlue).clickable { a.pausar(); usando() }, contentAlignment = Alignment.Center) {
        Icon(if (e.sonando) Ico.Pause else Ico.Play, if (e.sonando) "Pausar" else "Reproducir", tint = Color.White, modifier = Modifier.size(26.dp))
    }
    BotonVideo(Ico.Next, "Video siguiente", fondo, activo = e.haySiguiente) { a.siguiente(); usando() }
    BotonSalto("+10", "Adelantar 10 segundos", sobreImagen) { a.saltar(10_000); usando() }
}

@Composable
private fun FilaDeHerramientas(e: EstadoVideo, a: AccionesVideo, onPanel: (Panel?) -> Unit, modifier: Modifier = Modifier, masBotones: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BotonVideo(Ico.Subtitulos, "Subtítulos") { onPanel(Panel.Subtitulos) }
        BotonVideo(Ico.AudioFormat, "Pista de sonido") { onPanel(Panel.Sonido) }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable { onPanel(Panel.Velocidad) }.semantics { contentDescription = "Velocidad" }, contentAlignment = Alignment.Center) {
            Text(nombreVelocidad(e.velocidad), color = if (e.velocidad == 1f) Color.White else ArvikoBlueSoft, fontWeight = FontWeight.SemiBold, fontSize = fijo(14f), maxLines = 1, softWrap = false)
        }
        masBotones()
    }
}

@Composable
private fun BotonRepetir(e: EstadoVideo, a: AccionesVideo, usando: () -> Unit) =
    BotonVideo(Ico.Repeat, if (e.repetir) "Dejar de repetir" else "Repetir este video", tono = if (e.repetir) ArvikoBlueSoft else Color.White) { a.repetir(); usando() }

@Composable
private fun LineaConTiempos(e: EstadoVideo, posicion: () -> Long, a: AccionesVideo, usando: () -> Unit, tiemposDebajo: Boolean) {
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val va = arrastre ?: posicion().toFloat()
    val dura = e.duracion.coerceAtLeast(1).toFloat()
    val linea: @Composable (Modifier) -> Unit = { m ->
        BarraVideo(va, dura, m, { arrastre = it; usando() }) {
            arrastre?.let { a.buscar(it.toLong()) }
            arrastre = null
        }
    }
    val tiempo: @Composable (Long) -> Unit = { Text(tiempoVideo(it), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium, maxLines = 1) }
    if (tiemposDebajo) Column {
        linea(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().offset(y = (-12).dp), horizontalArrangement = Arrangement.SpaceBetween) { tiempo(va.toLong()); tiempo(e.duracion) }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        tiempo(va.toLong())
        linea(Modifier.weight(1f).padding(horizontal = 14.dp))
        tiempo(e.duracion)
    }
}

@Composable
private fun BarraVideo(valor: Float, total: Float, modifier: Modifier, alMover: (Float) -> Unit, alSoltar: () -> Unit) {
    val mover by rememberUpdatedState(alMover)
    val soltar by rememberUpdatedState(alSoltar)
    val parte = (valor / total).coerceIn(0f, 1f)
    // El color de la paleta solo se puede leer fuera del dibujo.
    val lleno = ArvikoBlue
    Canvas(
        modifier.height(48.dp).semantics {
            contentDescription = "Barra del video"
            progressBarRangeInfo = ProgressBarRangeInfo(valor.coerceIn(0f, total), 0f..total)
            setProgress { mover(it); soltar(); true }
        }.pointerInput(total) {
            awaitEachGesture {
                fun llevar(x: Float) = mover((x / size.width).coerceIn(0f, 1f) * total)
                val primero = awaitFirstDown()
                primero.consume()
                llevar(primero.position.x)
                horizontalDrag(primero.id) { llevar(it.position.x); it.consume() }
                soltar()
            }
        },
    ) {
        val y = size.height / 2
        val grueso = 4.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), grueso, StrokeCap.Round)
        drawLine(lleno, Offset(0f, y), Offset(size.width * parte, y), grueso, StrokeCap.Round)
        drawCircle(Color.White, 7.dp.toPx(), Offset(size.width * parte, y))
    }
}

@Composable
internal fun PanelDeOpciones(panel: Panel, e: EstadoVideo, a: AccionesVideo, ajuste: Ajuste?, posicion: () -> Long, onPanel: (Panel?) -> Unit) {
    val cerrar = { onPanel(null) }
    val opciones = when (panel) {
        Panel.Velocidad -> VELOCIDADES.map { v -> Opcion(nombreVelocidad(v), v == e.velocidad) { a.velocidad(v) } }
        Panel.Subtitulos -> e.subtitulos + listOfNotNull(
            Opcion("Abrir un archivo…", false, elegir = a.abrirSubtitulos),
            Opcion("Tamaño: " + e.letra.nombre.lowercase(), cierra = false) { onPanel(Panel.Letra) },
            e.retrasoMs?.let { Opcion("Retraso: " + nombreRetraso(it), false, cierra = false) { onPanel(Panel.Retraso) } },
        )
        Panel.Sonido -> e.sonidos
        Panel.Mas -> listOfNotNull(
            if (e.vertical) null else Opcion("Repetir este video", e.repetir, elegir = a.repetir),
            ajuste?.let { Opcion("Imagen: ${it.nombre.lowercase()}", cierra = false, elegir = a.ajuste) },
            Opcion("Girar la pantalla", elegir = a.girar),
            Opcion(if (e.apagarEn > 0) "Temporizador: ${e.apagarEn} min" else "Temporizador para apagar", false, cierra = false) { onPanel(Panel.Temporizador) },
            if (e.puedeFlotar) Opcion("Ventana flotante", false, elegir = a.flotar) else null,
            if (e.propio) Opcion("Compartir", false, elegir = a.compartir) else null,
            Opcion("Guardar como música", elegir = a.musica),
            if (e.propio) Opcion("Detalles", false, elegir = a.detalles) else null,
            if (e.vertical) Opcion("Salir del video", elegir = a.volver) else null,
            if (e.propio) Opcion("Borrar", false, peligro = true, elegir = a.borrar) else null,
        )
        Panel.Temporizador -> listOf(Opcion("Apagado", e.apagarEn == 0) { a.temporizador(0) }) + MINUTOS.map { m -> Opcion("$m minutos", e.apagarEn == m) { a.temporizador(m) } }
        Panel.Letra -> LetraSubtitulos.entries.map { l -> Opcion(l.nombre, l == e.letra, cierra = false) { a.letra(l) } }
        Panel.Retraso -> listOf(
            Opcion("Más tarde (+0,5 s)", false, cierra = false) { a.retrasar(500) },
            Opcion("Más pronto (−0,5 s)", false, cierra = false) { a.retrasar(-500) },
            Opcion("Quitar el retraso", e.retrasoMs == 0L, cierra = false) { a.retrasar(null) },
        )
    }
    // Con el teléfono acostado, en una sola columna «Borrar» quedaba escondido debajo.
    val porFila = if (opciones.size > 4 && ventanaBaja() && anchoUtil() >= 560f) 2 else 1
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null, onClick = cerrar), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.navigationBarsPadding().padding(8.dp).widthIn(max = if (porFila == 2) 640.dp else 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF141922))
                .clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        ) {
            val delReel = panel == Panel.Mas && e.vertical
            Text(if (panel == Panel.Retraso) "${panel.titulo}: ${nombreRetraso(e.retrasoMs ?: 0)}" else if (delReel) e.titulo else panel.titulo, Modifier.padding(horizontal = 18.dp, vertical = 8.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            if (delReel) MandosDelReel(e, posicion, a, onPanel)
            if (opciones.isEmpty()) Text("Este video no trae otras pistas.", Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = Color.White.copy(alpha = 0.7f))
            opciones.chunked(porFila).forEach { fila -> Row {
                fila.forEach { o -> Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable { o.elegir(); if (o.cierra) cerrar() }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(o.nombre, Modifier.weight(1f), color = if (o.peligro) RojoAviso else if (o.elegida) ArvikoBlueSoft else Color.White)
                    if (o.elegida) Icon(Ico.Check, "Elegida", tint = ArvikoBlueSoft, modifier = Modifier.size(18.dp))
                } }
                if (fila.size < porFila) Spacer(Modifier.weight(1f))
            } }
        }
    }
}

@Composable
internal fun BotonVideo(icono: ImageVector, nombre: String, modifier: Modifier = Modifier, activo: Boolean = true, tono: Color = Color.White, onClick: () -> Unit) {
    IconButton(onClick, modifier.size(48.dp), enabled = activo) {
        Icon(icono, nombre, tint = if (activo) tono else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun BotonSalto(texto: String, nombre: String, sobreImagen: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(if (sobreImagen) SOBRE_IMAGEN else Color.Transparent).clickable(onClick = onClick).semantics { contentDescription = nombre }, contentAlignment = Alignment.Center) {
        Text(texto, color = Color.White, fontSize = fijo(15f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

// Textos dentro de círculos y miniaturas de tamaño fijo: si siguen la letra del teléfono, no caben.
@Composable
internal fun fijo(dp: Float) = with(androidx.compose.ui.platform.LocalDensity.current) { dp.dp.toSp() }

/** Con los toques bloqueados solo queda este botón. */
@Composable
internal fun BotonDesbloquear(onClick: () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Button(onClick, colors = ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = Color.White)) {
            Icon(Ico.Candado, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Desbloquear")
        }
    }
}

/** Avisos que se ven aunque los botones estén escondidos. */
@Composable
internal fun BoxScope.LetreroVideo(texto: String, arriba: Boolean = true) {
    Text(
        texto, Modifier.align(if (arriba) Alignment.TopCenter else Alignment.Center).padding(top = if (arriba) 56.dp else 0.dp, start = 16.dp, end = 16.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 14.dp, vertical = 8.dp),
        color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
    )
}
