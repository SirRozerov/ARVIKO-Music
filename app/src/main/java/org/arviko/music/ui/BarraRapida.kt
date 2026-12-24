package org.arviko.music.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val MINIMO_DE_FILAS = 60

/** Barra del borde derecho para recorrer de un tirón una lista larga. Solo existe mientras la lista se mueve: así no tapa los botones de cada fila. */
@Composable
fun BoxScope.BarraRapida(lista: LazyListState, filas: Int, letra: (Int) -> String? = { null }) {
    if (filas < MINIMO_DE_FILAS) return
    var agarrada by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(lista.isScrollInProgress, agarrada) {
        if (lista.isScrollInProgress || agarrada) visible = true else { delay(1200); visible = false }
    }
    val alfa by animateFloatAsState(if (visible) 1f else 0f, tween(if (sinAnimaciones()) 0 else 180), label = "barra")
    if (!visible && alfa == 0f) return
    val destinos = remember { Channel<Int>(Channel.CONFLATED) }
    LaunchedEffect(lista) { for (i in destinos) lista.scrollToItem(i) }
    BoxWithConstraints(Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = 8.dp, bottom = LocalAltoInferior.current + 8.dp).graphicsLayer { alpha = alfa }) {
        val recorrido = with(androidx.compose.ui.platform.LocalDensity.current) { (maxHeight - 52.dp).toPx().coerceAtLeast(1f) }
        var dedo by remember { mutableFloatStateOf(0f) }
        val avance by remember(filas) { derivedStateOf { val i = lista.layoutInfo; (lista.firstVisibleItemIndex.toFloat() / (i.totalItemsCount - i.visibleItemsInfo.size).coerceAtLeast(1)).coerceIn(0f, 1f) } }
        val y = { if (agarrada) dedo else avance * recorrido }
        if (agarrada) letra(lista.firstVisibleItemIndex.coerceIn(0, filas - 1))?.let {
            Box(Modifier.offset { IntOffset(-64.dp.roundToPx(), y().roundToInt()) }.size(52.dp).background(ArvikoBlue, CircleShape), contentAlignment = Alignment.Center) {
                Text(it, color = Color.White, style = MaterialTheme.typography.headlineSmall)
            }
        }
        Box(
            Modifier.offset { IntOffset(0, y().roundToInt()) }.size(28.dp, 52.dp).pointerInput(filas, recorrido) {
                detectVerticalDragGestures(onDragStart = { dedo = avance * recorrido; agarrada = true }, onDragEnd = { agarrada = false }, onDragCancel = { agarrada = false }) { c, dy ->
                    c.consume()
                    dedo = (dedo + dy).coerceIn(0f, recorrido)
                    destinos.trySend((dedo / recorrido * filas).roundToInt())
                }
            },
            contentAlignment = Alignment.CenterEnd,
        ) { Box(Modifier.padding(end = 4.dp).size(if (agarrada) 8.dp else 5.dp, 48.dp).background(ArvikoBlueLight, CircleShape)) }
    }
}
