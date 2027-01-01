package org.arviko.music.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val PASO_NS = 33_333_333L

/**
 * Lo que hay que dormir tras el cuadro [ahora] para dibujar unos 30 por segundo, que se ven igual de seguidos y gastan la mitad.
 * Se apunta a marcas fijas del reloj: si cada animación llevara su propia cuenta, entre dos ya obligarían a pintar los 60.
 */
internal fun hastaElPaso(ahora: Long): Long = ((((ahora + PASO_NS / 2) / PASO_NS + 1) * PASO_NS - ahora) / 1_000_000 - 8).coerceAtLeast(1)

internal suspend fun cuadroAlPaso(antes: Long): Long {
    if (antes > 0) delay(hastaElPaso(antes))
    return withFrameNanos { it }
}

// Mismas animaciones que ARVIKO Connect: todas por graphicsLayer, cortas, y quietas con «teléfono antiguo» o sin animaciones en Android.

@Composable
fun Modifier.aparecer(indice: Int, entrando: Boolean = true): Modifier {
    val entra = remember { entrando }
    if (!entra || sinAnimaciones()) return this
    var hecho by rememberSaveable { mutableStateOf(false) }
    val avance = remember { Animatable(if (hecho) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (hecho) return@LaunchedEffect
        delay(40L * indice.coerceIn(0, 7))
        avance.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        hecho = true
    }
    return graphicsLayer {
        alpha = avance.value
        translationY = (1f - avance.value) * 24f * density
    }
}

/** Solo entra animado lo de la primera pantalla: al bajar deprisa, lo demás saldría en blanco mientras aparece. */
@Composable
internal fun rememberEntrando(lista: ScrollableState, hay: Boolean): Boolean {
    var entrando by remember { mutableStateOf(true) }
    LaunchedEffect(lista, hay) { if (hay) { withTimeoutOrNull(600) { snapshotFlow { lista.isScrollInProgress }.first { it } }; entrando = false } }
    return entrando
}

private const val ESCALA_PULSADO = 0.94f

// Escucha el dedo en la pasada Initial sin consumirlo: el clic sigue siendo del botón y arrastrar una lista no hunde ni vibra.
@Composable
fun Modifier.pulsable(activo: Boolean = true): Modifier {
    if (!activo) return this
    val vista = LocalView.current
    val quieta = sinAnimaciones()
    var pulsado by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (pulsado && !quieta) ESCALA_PULSADO else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "pulsable")
    // La capa va siempre: si aparece o se quita al cambiar «Teléfono lento», Compose no vuelve a pintar el fondo del botón.
    return this.graphicsLayer { scaleX = escala; scaleY = escala }
        .pointerInput(Unit) {
            awaitEachGesture {
                val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pulsado = true
                var valido = true
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Final)
                    val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                    if (c.changedToUpIgnoreConsumed()) { if (valido && !c.isOutOfBounds(size, extendedTouchPadding)) vista.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); break }
                    if ((c.isConsumed && c.positionChangeIgnoreConsumed() != Offset.Zero) || c.isOutOfBounds(size, extendedTouchPadding)) {
                        valido = false; pulsado = false
                    }
                }
                pulsado = false
            }
        }
}

@Composable
fun Modifier.cristalDeColor(forma: Shape, colores: List<Color> = listOf(ArvikoBlue, LocalPaleta.current.acentoBajo), luz: Color = Cyan): Modifier = drawBehind {
    val contorno = forma.createOutline(size, layoutDirection, this)
    drawOutline(contorno, Brush.linearGradient(colores), alpha = 0.95f)
    drawOutline(contorno, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.26f), 0.5f to Color.Transparent))
    drawOutline(contorno, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), luz.copy(alpha = 0.25f), Color.White.copy(alpha = 0.18f))),
        style = Stroke(1.dp.toPx()))
}
