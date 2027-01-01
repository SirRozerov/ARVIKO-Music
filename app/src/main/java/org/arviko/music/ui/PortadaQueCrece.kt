package org.arviko.music.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** La portada del mini reproductor viaja y crece hasta la del reproductor grande, y al cerrar vuelve a su sitio. Todo pasa al dibujar, sin recolocar la pantalla. */
@Stable
class PortadaQueCrece {
    var mini by mutableStateOf<Rect?>(null)
    /** 0 cerrado, 1 abierto del todo; null si el reproductor no está en pantalla. */
    var avance by mutableStateOf<State<Float>?>(null)

    val puede: Boolean get() = mini != null
    internal fun p(): Float = avance?.value ?: 1f
}

val LocalPortadaQueCrece = compositionLocalOf { PortadaQueCrece() }

internal val RADIO_MINI = 10.dp

/** Va en la portada pequeña: dice dónde está y la esconde mientras la grande viaja, para que no se vean dos. */
fun Modifier.salidaDePortada(): Modifier = composed {
    val c = LocalPortadaQueCrece.current
    DisposableEffect(c) { onDispose { c.mini = null } }
    onGloballyPositioned { c.mini = it.boundsInRoot().takeIf { r -> r.width > 0f && r.height > 0f } }
        .graphicsLayer { alpha = if (c.mini != null && (c.avance?.value ?: 0f) > 0f) 0f else 1f }
}

fun Modifier.llegadaDePortada(): Modifier = composed {
    val c = LocalPortadaQueCrece.current
    var aqui by remember { mutableStateOf<Rect?>(null) }
    onGloballyPositioned { aqui = it.boundsInRoot() }.graphicsLayer {
        val p = c.p(); val de = c.mini; val a = aqui
        // Al llegar se pasa un poco y vuelve: por eso aquí el avance puede ser mayor que 1.
        if (p == 1f) return@graphicsLayer
        if (de == null || a == null || size.width <= 0f) { alpha = if (de == null) p else 0f; return@graphicsLayer }
        transformOrigin = TransformOrigin(0f, 0f)
        val k = lerp(de.width / size.width, 1f, p)
        scaleX = k; scaleY = k
        translationX = lerp(de.left - a.left, 0f, p); translationY = lerp(de.top - a.top, 0f, p)
    }
}

/** Mantiene la esquina redonda del mismo tamaño aparente durante el viaje. */
fun Modifier.esquinaDePortada(radio: Dp): Modifier = composed {
    val c = LocalPortadaQueCrece.current
    graphicsLayer {
        val p = c.p(); val de = c.mini
        if (p >= 1f || de == null || size.width <= 0f) return@graphicsLayer
        clip = true
        shape = RoundedCornerShape(lerp(RADIO_MINI.toPx(), radio.toPx(), p) / lerp(de.width / size.width, 1f, p))
    }
}

/** Lo que acompaña a la portada; con más [orden], entra más tarde. El [fondo] se cierra antes de que salga la letra: juntos se leían dos pantallas a la vez. */
fun Modifier.apareceConPortada(sube: Dp = 0.dp, fondo: Boolean = false, orden: Int = 0): Modifier = composed {
    val c = LocalPortadaQueCrece.current
    graphicsLayer { val p = c.p(); alpha = (if (fondo) p * 1.7f else (p - 0.3f - 0.1f * orden) / 0.3f).coerceIn(0f, 1f); translationY = (1f - p).coerceAtLeast(0f) * sube.toPx() * (1f + 0.5f * orden) }
}
