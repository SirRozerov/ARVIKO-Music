package org.arviko.music.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Mueve [que] junto a [destino]. Repetirlo no cambia nada: el dedo avisa varias veces antes de que la pantalla se recoloque. */
internal fun <T> List<T>.moverJuntoA(que: T, destino: T, despues: Boolean): List<T> {
    if (que == destino || que !in this || destino !in this) return this
    val sin = this - que
    val i = sin.indexOf(destino) + if (despues) 1 else 0
    return sin.subList(0, i) + que + sin.subList(i, sin.size)
}

/** Arrastre de filas de una LazyColumn. Cada fila se reconoce por su clave. */
class Arrastre(val lista: LazyListState) {
    internal var esMovible: (Any) -> Boolean = { false }
    internal var alPasar: (que: Any, destino: Any, despues: Boolean) -> Unit = { _, _, _ -> }
    internal var alSoltar: () -> Unit = {}

    var clave by mutableStateOf<Any?>(null)
        private set
    private var arriba by mutableFloatStateOf(0f)

    private fun fila(k: Any?) = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k }

    internal fun empezar(k: Any) {
        arriba = (fila(k) ?: return).offset.toFloat()
        clave = k
    }

    internal fun mover(dy: Float) { if (clave != null) { arriba += dy; revisar() } }

    internal fun soltar() { if (clave != null) { clave = null; alSoltar() } }

    internal fun desvio(): Float = fila(clave)?.let { arriba - it.offset } ?: 0f

    private fun revisar() {
        val mia = fila(clave) ?: return
        val centro = arriba + mia.size / 2f
        val otra = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key != mia.key && esMovible(it.key) && centro >= it.offset && centro < it.offset + it.size } ?: return
        // La lista se sujeta por la primera fila visible: si es la que se mueve, sin esto la pantalla salta detrás de ella.
        if (minOf(mia.index, otra.index) <= lista.firstVisibleItemIndex) lista.requestScrollToItem(lista.firstVisibleItemIndex, lista.firstVisibleItemScrollOffset)
        alPasar(mia.key, otra.key, otra.index > mia.index)
    }

    internal suspend fun acompanar(margen: Float, tapado: Float, paso: Float) {
        while (clave != null) {
            withFrameNanos { }
            val alto = fila(clave)?.size ?: continue
            val info = lista.layoutInfo
            val falta = when {
                arriba < info.viewportStartOffset + margen -> -paso
                arriba + alto > info.viewportEndOffset - tapado - margen -> paso
                else -> continue
            }
            if (lista.scrollBy(falta) != 0f) revisar()
        }
    }
}

@Composable
fun rememberArrastre(lista: LazyListState, esMovible: (Any) -> Boolean, alPasar: (Any, Any, Boolean) -> Unit, alSoltar: () -> Unit): Arrastre {
    val a = remember(lista) { Arrastre(lista) }
    a.esMovible = esMovible; a.alPasar = alPasar; a.alSoltar = alSoltar
    val tapado = LocalAltoInferior.current
    val densidad = LocalDensity.current
    LaunchedEffect(a, a.clave, tapado) { with(densidad) { a.acompanar(28.dp.toPx(), tapado.toPx(), 9.dp.toPx()) } }
    return a
}

/** La fila que se arrastra va encima y pegada al dedo; las demás se apartan. */
fun LazyItemScope.filaMovible(a: Arrastre, clave: Any): Modifier =
    if (a.clave == clave) Modifier.zIndex(1f).graphicsLayer { translationY = a.desvio(); scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 12.dp.toPx() } else Modifier.animateItem()

/** Con [alMantener] hay que dejar el dedo quieto antes; va después de clickable para que al soltar no cuente como toque. */
fun Modifier.arrastrar(a: Arrastre, clave: Any, alMantener: Boolean = false): Modifier = composed {
    val vibra = LocalHapticFeedback.current
    pointerInput(a, clave, alMantener) {
        val empezar = { vibra.performHapticFeedback(HapticFeedbackType.LongPress); a.empezar(clave) }
        if (alMantener) detectDragGesturesAfterLongPress(onDragStart = { empezar() }, onDragEnd = a::soltar, onDragCancel = a::soltar) { c, d -> c.consume(); a.mover(d.y) }
        else detectDragGestures(onDragStart = { empezar() }, onDragEnd = a::soltar, onDragCancel = a::soltar) { c, d -> c.consume(); a.mover(d.y) }
    }
}
