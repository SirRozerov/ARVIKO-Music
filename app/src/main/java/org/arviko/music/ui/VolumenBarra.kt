package org.arviko.music.ui

import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import org.arviko.music.data.Volumen

private fun animoPorNivel(nivel: Int) = when {
    nivel == 0 -> MascotMood.Sleeping
    nivel > 100 -> MascotMood.Dancing
    else -> MascotMood.Headphones
}

private val ColorFuerte @Composable get() = Oro

// Variante A: píldora arriba, ARVIKO a la izquierda y la barra horizontal.
@Composable
fun PanelVolumenHorizontal(nivel: Int, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(30.dp)
    val fuerte = nivel > 100
    Row(
        modifier.fillMaxWidth().clip(forma)
            .cristalO(CardHigh, forma).then(if (fuerte) Modifier.border(1.dp, ColorFuerte.copy(alpha = 0.8f), forma) else Modifier).padding(start = 8.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(animoPorNivel(nivel), 56.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(if (fuerte) "¡Volumen extra!" else "Volumen", style = MaterialTheme.typography.labelMedium, color = if (fuerte) ColorFuerte else TextSoft)
            Spacer(Modifier.height(6.dp))
            BarraConMarca(nivel, Modifier.fillMaxWidth().height(10.dp))
        }
        Text("$nivel", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, color = if (fuerte) ColorFuerte else Fuerte)
    }
}

// Variante B: tarjeta vertical a un lado, como la de los teléfonos, con ARVIKO arriba.
@Composable
fun PanelVolumenVertical(nivel: Int, modifier: Modifier = Modifier, alto: androidx.compose.ui.unit.Dp = 220.dp, alMover: ((Int) -> Unit)? = null) {
    val forma = RoundedCornerShape(32.dp)
    val fuerte = nivel > 100
    Column(
        modifier.width(76.dp).clip(forma)
            .cristalO(CardHigh, forma).then(if (fuerte) Modifier.border(1.dp, ColorFuerte.copy(alpha = 0.8f), forma) else Modifier).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (alto >= 160.dp) { Mascot(animoPorNivel(nivel), 60.dp); Spacer(Modifier.height(8.dp)) }
        val tocable = if (alMover == null) Modifier else Modifier.pointerInput(Unit) {
            fun nivelEn(y: Float) = Volumen.nivelEnSitio(1f - y / size.height)
            detectTapGestures { alMover(nivelEn(it.y)) }
        }.pointerInput(Unit) {
            fun nivelEn(y: Float) = Volumen.nivelEnSitio(1f - y / size.height)
            detectVerticalDragGestures { change, _ -> change.consume(); alMover(nivelEn(change.position.y)) }
        }
        // El área táctil es más ancha que la barra para que el dedo acierte fácil.
        Box(Modifier.width(64.dp).height(alto).then(tocable), contentAlignment = Alignment.Center) {
        Box(Modifier.width(22.dp).fillMaxHeight().clip(RoundedCornerShape(50)).background(CardTop), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(Volumen.sitio(nivel)).clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(if (fuerte) listOf(ColorFuerte, ArvikoBlue) else listOf(Cyan, ArvikoBlue))),
            )
            Box(Modifier.fillMaxWidth().fillMaxHeight(Volumen.SITIO_DEL_CIEN).wrapContentHeight(Alignment.Top)) { Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.7f))) }
        }
        }
        Spacer(Modifier.height(8.dp))
        Text("$nivel", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = if (fuerte) ColorFuerte else Fuerte)
    }
}

@Composable
private fun BarraConMarca(nivel: Int, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(CardTop)) {
        Box(
            Modifier.fillMaxWidth(Volumen.sitio(nivel)).fillMaxHeight()
                .background(Brush.horizontalGradient(if (nivel > 100) listOf(ArvikoBlue, Cyan, ColorFuerte) else listOf(ArvikoBlue, Cyan))),
        )
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(Volumen.SITIO_DEL_CIEN))
            Box(Modifier.width(2.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.7f)))
            Spacer(Modifier.weight(1 - Volumen.SITIO_DEL_CIEN))
        }
    }
}

// El cartelito que sale una sola vez, al intentar subir de 100.
@Composable
fun ContenidoAvisoVolumen(alAceptar: () -> Unit, alCancelar: () -> Unit, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(28.dp)
    Column(modifier.clip(forma).background(CardHigh).border(1.dp, ColorFuerte.copy(alpha = 0.6f), forma).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(MascotMood.Scratching, 84.dp)
        Spacer(Modifier.height(8.dp))
        Text("Volumen por encima de 100", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Desde aquí el sonido se amplifica hasta 300. Puede sonar distorsionado y, si es muy fuerte, dañar las bocinas o tus oídos. Súbelo poco a poco, sobre todo con audífonos.",
            color = TextSoft, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        FilaDeBotones(listOf("Ahora no", "Entendido"), hueco = 10.dp, marco = 32.dp) { m ->
            SecondaryButton("Ahora no", modifier = m, onClick = alCancelar)
            PrimaryButton("Entendido", modifier = m, onClick = alAceptar)
        }
    }
}

// Ventanas abiertas encima de la app, de abajo arriba. La barra sale solo en la última: en las demás quedaría tapada.
private class Ventana(val pantalla: android.app.Activity?)
private val ventanas = mutableStateListOf<Ventana>()

private tailrec fun android.content.Context.pantalla(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.pantalla()
    else -> null
}

// Una hoja que quedó abierta en la lista no debe esconder la barra en el reproductor de video, que es otra pantalla.
@Composable
private fun ventanasDeAqui(): List<Ventana> {
    val aqui = androidx.compose.ui.platform.LocalContext.current.pantalla()
    return ventanas.filter { it.pantalla === aqui }
}

private class EstadoBarra(val transicion: MutableTransitionState<Boolean>, val alTocar: (Boolean) -> Unit)

@Composable
private fun rememberEstadoBarra(leToca: Boolean): EstadoBarra {
    val aviso by Volumen.aviso.collectAsState()
    var visto by remember { mutableIntStateOf(aviso) }
    var tocando by remember { mutableStateOf(false) }
    val estado = remember { EstadoBarra(MutableTransitionState(false)) { tocando = it } }
    // Lo que se cambió dentro de un video ya se vio allí: al volver a la lista la barra salía otra vez sola.
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) { visto = Volumen.aviso.value; onStopOrDispose { } }
    LaunchedEffect(aviso, tocando, leToca) {
        if (!leToca) { visto = aviso; estado.transicion.targetState = false; return@LaunchedEffect }
        if (aviso == visto && !estado.transicion.targetState) return@LaunchedEffect
        visto = aviso
        estado.transicion.targetState = true
        if (tocando) return@LaunchedEffect
        delay(1800)
        estado.transicion.targetState = false
    }
    return estado
}

@Composable
private fun PanelDeVolumen(alto: androidx.compose.ui.unit.Dp, alTocar: (Boolean) -> Unit) {
    val nivel by Volumen.nivel.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    PanelVolumenVertical(nivel, Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            try { alTocar(true); do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }) } finally { alTocar(false) }
        }
    }, alto, alMover = { Volumen.fijar(context, it) })
}

private fun altoDeBarra(hueco: androidx.compose.ui.unit.Dp) = (hueco - 180.dp).coerceIn(110.dp, 220.dp)

@Composable
fun BarraVolumen(modifier: Modifier = Modifier) {
    val estado = rememberEstadoBarra(ventanasDeAqui().isEmpty())
    BoxWithConstraints(modifier.fillMaxSize().systemBarsPadding().padding(end = 14.dp), contentAlignment = Alignment.CenterEnd) {
        val alto = altoDeBarra(maxHeight)
        AnimatedVisibility(estado.transicion, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) { PanelDeVolumen(alto, estado.alTocar) }
    }
}

/**
 * Va dentro de cada aviso, hoja o menú. Son ventanas aparte: los botones de volumen no llegan a la app y Android sacaba su propia barra.
 */
@Composable
fun VolumenEnVentana() {
    val vista = androidx.compose.ui.platform.LocalView.current
    val pantalla = androidx.compose.ui.platform.LocalContext.current.pantalla()
    val yo = remember { Ventana(pantalla) }
    DisposableEffect(vista) {
        val oyente = androidx.core.view.ViewCompat.OnUnhandledKeyEventListenerCompat { v, e -> Volumen.tecla(v.context, e) }
        androidx.core.view.ViewCompat.addOnUnhandledKeyEventListener(vista, oyente)
        ventanas += yo
        onDispose { ventanas -= yo; androidx.core.view.ViewCompat.removeOnUnhandledKeyEventListener(vista, oyente) }
    }
    val estado = rememberEstadoBarra(ventanasDeAqui().lastOrNull() === yo)
    if (!estado.transicion.currentState && !estado.transicion.targetState) return
    val margen = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.roundToPx() }
    val aviso = (vista.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.decorView
    val sitio = remember(margen, aviso) { ALaDerecha(margen, aviso) }
    androidx.compose.ui.window.Popup(sitio) {
        val alto = altoDeBarra(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp)
        AnimatedVisibility(estado.transicion, enter = fadeIn(), exit = fadeOut()) { PanelDeVolumen(alto, estado.alTocar) }
    }
}

// Android cuenta la posición desde la esquina del aviso y no de la pantalla: sin restarla, la barra salía corrida en los avisos pequeños.
private class ALaDerecha(private val margen: Int, private val aviso: android.view.View?) : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val esquina = IntArray(2)
        aviso?.getLocationOnScreen(esquina)
        return IntOffset(windowSize.width - popupContentSize.width - margen - esquina[0], (windowSize.height - popupContentSize.height) / 2 - esquina[1])
    }
}

@Composable
fun AvisoVolumenAlto() {
    val pide by Volumen.pideAviso.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    if (pide) androidx.compose.ui.window.Dialog(onDismissRequest = { Volumen.cerrarAviso() }) {
        val foco = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
        // El cartel es otra ventana: sin quedarse aquí con los botones de volumen, salía encima la barra de Android.
        ContenidoAvisoVolumen(modifier = Modifier.onPreviewKeyEvent { it.key == Key.VolumeUp || it.key == Key.VolumeDown }.focusRequester(foco).focusable(),
            alAceptar = { Volumen.aceptarAviso(context) }, alCancelar = { Volumen.cerrarAviso() })
    }
}
