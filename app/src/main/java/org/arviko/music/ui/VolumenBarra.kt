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

private const val TOPE = 300f

private fun animoPorNivel(nivel: Int) = when {
    nivel == 0 -> MascotMood.Sleeping
    nivel > 100 -> MascotMood.Dancing
    else -> MascotMood.Headphones
}

private val ColorFuerte = Color(0xFFFFC850)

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
        Text("$nivel", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, color = if (fuerte) ColorFuerte else Color.White)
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
            fun nivelEn(y: Float) = Volumen.ajustarPedido((1f - (y / size.height).coerceIn(0f, 1f)) * TOPE)
            detectTapGestures { alMover(nivelEn(it.y)) }
        }.pointerInput(Unit) {
            fun nivelEn(y: Float) = Volumen.ajustarPedido((1f - (y / size.height).coerceIn(0f, 1f)) * TOPE)
            detectVerticalDragGestures { change, _ -> change.consume(); alMover(nivelEn(change.position.y)) }
        }
        // El área táctil es más ancha que la barra para que el dedo acierte fácil.
        Box(Modifier.width(64.dp).height(alto).then(tocable), contentAlignment = Alignment.Center) {
        Box(Modifier.width(22.dp).fillMaxHeight().clip(RoundedCornerShape(50)).background(CardTop), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight((nivel / TOPE).coerceIn(0f, 1f)).clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(if (fuerte) listOf(ColorFuerte, ArvikoBlue) else listOf(Cyan, ArvikoBlue))),
            )
            Box(Modifier.fillMaxWidth().fillMaxHeight(100f / TOPE).wrapContentHeight(Alignment.Top)) { Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.7f))) }
        }
        }
        Spacer(Modifier.height(8.dp))
        Text("$nivel", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = if (fuerte) ColorFuerte else Color.White)
    }
}

@Composable
private fun BarraConMarca(nivel: Int, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(CardTop)) {
        Box(
            Modifier.fillMaxWidth((nivel / TOPE).coerceIn(0f, 1f)).fillMaxHeight()
                .background(Brush.horizontalGradient(if (nivel > 100) listOf(ArvikoBlue, Cyan, ColorFuerte) else listOf(ArvikoBlue, Cyan))),
        )
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(100f))
            Box(Modifier.width(2.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.7f)))
            Spacer(Modifier.weight(200f))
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
            "Desde aquí la música se amplifica hasta 300. Puede sonar distorsionada y, si es muy fuerte, dañar las bocinas o tus oídos. Súbelo poco a poco, sobre todo con audífonos.",
            color = TextSoft, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        FilaDeBotones(listOf("Ahora no", "Entendido"), hueco = 10.dp, marco = 32.dp) { m ->
            SecondaryButton("Ahora no", modifier = m, onClick = alCancelar)
            PrimaryButton("Entendido", modifier = m, onClick = alAceptar)
        }
    }
}

@Composable
fun BarraVolumen(modifier: Modifier = Modifier) {
    val nivel by Volumen.nivel.collectAsState()
    val aviso by Volumen.aviso.collectAsState()
    var visible by remember { mutableStateOf(false) }
    var tocando by remember { mutableStateOf(false) }
    LaunchedEffect(aviso, tocando) {
        if (aviso == 0) return@LaunchedEffect
        visible = true
        if (tocando) return@LaunchedEffect
        delay(1800)
        visible = false
    }
    BoxWithConstraints(modifier.fillMaxSize().systemBarsPadding().padding(end = 14.dp), contentAlignment = Alignment.CenterEnd) {
        val alto = (maxHeight - 180.dp).coerceIn(110.dp, 220.dp)
        AnimatedVisibility(visible, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
            val context = androidx.compose.ui.platform.LocalContext.current
            PanelVolumenVertical(nivel, Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    try { tocando = true; do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }) } finally { tocando = false }
                }
            }, alto, alMover = { Volumen.fijar(context, it) })
        }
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
