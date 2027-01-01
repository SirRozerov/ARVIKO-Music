package org.arviko.music.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.arviko.music.data.Monedas
import org.arviko.music.data.Song
import java.text.BreakIterator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal val ROJO_AMOR = Color(0xFFFF4D6D)
private val DORADO = Color(0xFFFFC94D)

/** Por dónde va un resorte a los [t] segundos: sale de 0, se pasa de 1 y se queda en 1. */
internal fun resorte(t: Float, fuerza: Float = 16f, freno: Float = .32f): Float =
    if (t <= 0f) 0f else 1f - exp(-freno * fuerza * t) * cos(fuerza * sqrt(1f - freno * freno) * t)

// Dónde está una pieza --------------------------------------------------------

/** Dice dónde está algo en la pantalla solo cuando se le pregunta: apuntarlo a cada paso haría trabajar de más a las listas al desplazar. */
class Paradero { internal var nodo: NodoParadero? = null; fun donde(): Rect? = nodo?.takeIf { it.isAttached }?.sitio() }

internal class NodoParadero(var de: Paradero) : Modifier.Node() {
    override fun onAttach() { de.nodo = this }
    override fun onDetach() { if (de.nodo === this) de.nodo = null }
    fun sitio(): Rect? = runCatching { requireLayoutCoordinates().boundsInRoot() }.getOrNull()?.takeIf { it.width > 0f && it.height > 0f }
}

private data class ElementoParadero(val de: Paradero) : ModifierNodeElement<NodoParadero>() {
    override fun create() = NodoParadero(de)
    override fun update(node: NodoParadero) { if (node.de !== de) { if (node.de.nodo === node) node.de.nodo = null; node.de = de; de.nodo = node } }
}

internal fun Modifier.paradero(de: Paradero): Modifier = this then ElementoParadero(de)

// El título letra a letra -----------------------------------------------------

private const val ENTRE_LETRAS_S = .022f
private const val LETRAS_SUELTAS = 36

/** Dónde empieza y termina cada letra tal como se ve: un emoji o una letra con acento aparte cuentan como una sola. */
internal fun letrasDe(texto: String): List<IntRange> {
    val it = BreakIterator.getCharacterInstance()
    it.setText(texto)
    val r = ArrayList<IntRange>()
    var de = it.first(); var a = it.next()
    while (a != BreakIterator.DONE) { r += de until a; de = a; a = it.next() }
    return r
}

/** Un texto cuyas letras suben una a una al aparecer. Es un solo texto: TalkBack lo lee entero y de una vez. */
@Composable
internal fun TituloPorLetras(texto: String, animar: Boolean, estilo: TextStyle, modifier: Modifier = Modifier) {
    val quieta = sinAnimaciones()
    val va = animar && !quieta
    val letras = remember(texto) { letrasDe(texto) }
    val dura = .24f + ENTRE_LETRAS_S * minOf(letras.size, LETRAS_SUELTAS) + .55f
    val t = remember(texto) { Animatable(if (va) 0f else dura) }
    LaunchedEffect(texto) { if (t.value < dura) t.animateTo(dura, tween((dura * 1000).toInt(), easing = LinearEasing)) }
    var caja by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(texto, modifier.drawWithContent {
        val s = t.value; val l = caja
        if (s >= dura || l == null) { drawContent(); return@drawWithContent }
        val sube = 26.dp.toPx()
        letras.forEachIndexed { i, letra ->
            val suyo = s - .1f - minOf(i, LETRAS_SUELTAS) * ENTRE_LETRAS_S
            if (suyo <= 0f || letra.first >= l.layoutInput.text.length) return@forEachIndexed
            val b = l.getBoundingBox(letra.first)
            val fin = l.getBoundingBox(letra.last)
            val izq = minOf(b.left, fin.left); val der = maxOf(b.right, fin.right)
            withTransform({ translate(0f, sube * (1f - resorte(suyo, 13f, .55f))); clipRect(izq, -size.height, der, size.height * 2) }) {
                drawText(l, alpha = rampa(suyo, 0f, .1f))
            }
        }
    }, style = estilo, maxLines = 1, overflow = TextOverflow.Ellipsis, onTextLayout = { caja = it })
}

// Corazones -------------------------------------------------------------------

private val CORAZON = Path().apply { moveTo(0f, .3f); cubicTo(-.1f, -.35f, -1f, -.3f, -1f, .28f); cubicTo(-1f, .75f, -.35f, 1.05f, 0f, 1.4f); cubicTo(.35f, 1.05f, 1f, .75f, 1f, .28f); cubicTo(1f, -.3f, .1f, -.35f, 0f, .3f); close() }
internal const val DURA_AMOR_S = 1.95f

/** Los corazones que saltan al dar «me gusta», [t] segundos después. */
internal fun DrawScope.corazones(t: Float) {
    if (t <= 0f || t >= DURA_AMOR_S) return
    val u = 1.dp.toPx(); val c = center
    val k = rampa(t, 0f, .5f)
    if (k < 1f) drawCircle(Color(0xFFFF8FA3), (8 + suave(k) * 42) * u, c, 1f - k, Stroke(7 * (1f - k) * u))
    for (i in 0 until 14) {
        val q = rampa(t, .03f + i * .018f, 1.25f + i * .05f)
        if (q <= 0f || q >= 1f) continue
        // El corazón está a la derecha: se abren hacia arriba y a la izquierda para no salirse de la pantalla.
        val a = -PI.toFloat() * (.35f + .65f * i / 13); val v = 60 + (i * 37 % 60)
        val x = cos(a) * v * suave(q) * 1.1f + 8 * sin(q * 9 + i); val y = sin(a) * v * 1.6f * suave(q) - 20 * q + 60 * q * q
        val tam = (5 + i % 4 * 2.2f) * minOf(1f, q * 8) * (1f - rampa(q, .65f, 1f)) * u
        withTransform({ translate(c.x + x * u, c.y + y * u); rotate(40 * sin(q * 6 + i), Offset.Zero); scale(tam, tam, Offset.Zero) }) {
            drawPath(CORAZON, when (i % 4) { 0 -> ROJO_AMOR; 1 -> Color(0xFFFF8FA3); 2 -> DORADO; else -> Color.White })
        }
    }
}

/** Los aros que salen del botón al empezar a sonar. */
internal fun DrawScope.arosDeSonido(t: Float) {
    if (t <= 0f || t >= 1.05f) return
    val u = 1.dp.toPx()
    for (i in 0..2) {
        val k = rampa(t, i * .12f, .8f + i * .12f)
        if (k > 0f && k < 1f) drawCircle(when (i) { 0 -> Color(0xFF5AA6FF); 1 -> Color(0xFF1BFBFD); else -> Color.White }, size.minDimension / 2 + suave(k) * (54 - i * 10) * u, center, 1f - k, Stroke(5 * (1f - k) * u))
    }
}

// La portada vuela al mini reproductor ----------------------------------------

private const val VUELO_S = .62f

@Stable
class VueloDePortada {
    internal class Viaje(val song: Song, val de: Rect, val a: Rect)
    internal var viaje by mutableStateOf<Viaje?>(null)
    /** Segundos desde que se tocó la canción. */
    internal val t = Animatable(9f)

    /** [de]: la portada tocada. [a]: la del mini reproductor; si todavía no está en pantalla no hay adónde volar. */
    fun lanzar(song: Song, de: Rect?, a: Rect?) { if (de != null && a != null) viaje = Viaje(song, de, a) }
    internal fun volando() = viaje != null && t.value < VUELO_S
}

val LocalVuelo = staticCompositionLocalOf { VueloDePortada() }

/** Va en el mini reproductor: rebota y lanza un aro cuando le llega la portada. */
internal fun Modifier.recibePortada(vuelo: VueloDePortada, color: Color): Modifier = drawBehind {
    val q = rampa(vuelo.t.value, VUELO_S, VUELO_S + .5f)
    if (vuelo.viaje != null && q > 0f && q < 1f) {
        val fuera = 10.dp.toPx() * suave(q)
        drawRoundRect(color.copy(alpha = .5f * (1f - q)), Offset(-fuera, -fuera), androidx.compose.ui.geometry.Size(size.width + 2 * fuera, size.height + 2 * fuera), androidx.compose.ui.geometry.CornerRadius(16.dp.toPx() + fuera), Stroke(fuera))
    }
}.graphicsLayer {
    val s = vuelo.t.value - VUELO_S
    if (vuelo.viaje != null && s > 0f && s < 1.2f) { val k = resorte(s, 17f, .3f); translationY = 9.dp.toPx() * (1f - k); val e = .965f + .035f * k; scaleX = e; scaleY = e }
}

/** Va por encima de todo. El sonido ya cambió: esto solo lo acompaña y no recoge ningún toque. */
@Composable
internal fun PortadaVolando(vuelo: VueloDePortada) {
    val quieta = sinAnimaciones()
    val v = vuelo.viaje ?: return
    LaunchedEffect(v) {
        if (quieta) { vuelo.viaje = null; return@LaunchedEffect }
        vuelo.t.snapTo(0f)
        vuelo.t.animateTo(1.9f, tween(1900, easing = LinearEasing))
        vuelo.viaje = null
    }
    val lado = with(androidx.compose.ui.platform.LocalDensity.current) { v.de.width.toDp() }
    for (estela in 3 downTo 0) Box(Modifier.graphicsLayer {
        val s = vuelo.t.value
        val k = suave(rampa(rampa(s, .02f, VUELO_S) - estela * .05f, 0f, 1f))
        val arco = sin(k * PI.toFloat())
        val t = lerp(1f, v.a.width / v.de.width, k) * (1f + .75f * arco)
        translationX = lerp(v.de.center.x, v.a.center.x, k) - size.width / 2 + 60.dp.toPx() * arco
        translationY = lerp(v.de.center.y, v.a.center.y, k) - size.height / 2 - 34.dp.toPx() * arco
        scaleX = t; scaleY = t; rotationZ = -12f * sin(k * 2 * PI.toFloat())
        alpha = if (s >= VUELO_S) 0f else if (estela == 0) 1f else .16f
    }.clearAndSetSemantics { }) { CoverArt(v.song, lado, RoundedCornerShape(9.dp)) }
}

// Cambiar de aspecto con un círculo -------------------------------------------

/** Al cambiar de aspecto queda encima una foto del anterior, en la que se abre un círculo desde donde estaba el dedo. */
object Telon {
    internal var foto by mutableStateOf<ImageBitmap?>(null)
    internal var dedo = Offset.Unspecified
    internal var vez by mutableIntStateOf(0)

    /** Hace la foto y después el [cambio]. Si la foto no sale enseguida, cambia sin más. */
    fun cambiar(actividad: Activity?, sinMovimiento: Boolean, cambio: () -> Unit) {
        val ventana = actividad?.window; val v = ventana?.peekDecorView()
        if (sinMovimiento || v == null || v.width == 0 || v.height == 0) { cambio(); return }
        val listo = Handler(Looper.getMainLooper())
        var hecho = false
        fun terminar(b: Bitmap?) { if (hecho) return; hecho = true; if (b != null) { foto = b.asImageBitmap(); vez++ }; cambio() }
        try {
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(ventana, b, { r -> terminar(b.takeIf { r == PixelCopy.SUCCESS }) }, listo)
            listo.postDelayed({ terminar(null) }, 200)
        } catch (_: IllegalArgumentException) { terminar(null) } catch (_: OutOfMemoryError) { terminar(null) }
    }
}

@Composable
internal fun rememberTelon(): (() -> Unit) -> Unit {
    val actividad = androidx.compose.ui.platform.LocalContext.current as? Activity
    val quieta = sinAnimaciones()
    return remember(actividad, quieta) { { cambio -> Telon.cambiar(actividad, quieta, cambio) } }
}

internal fun Modifier.recuerdaElDedo(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.firstOrNull { it.changedToDown() }?.let { Telon.dedo = it.position } } }
}

@Composable
internal fun TelonDeAspecto() {
    val foto = Telon.foto ?: return
    val k = remember(Telon.vez) { Animatable(0f) }
    LaunchedEffect(Telon.vez) {
        k.animateTo(1f, tween(950, easing = LinearEasing))
        Telon.foto = null
    }
    val color = ArvikoBlueLight; val claro = Fuerte
    val hueco = remember { Path() }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val c = if (Telon.dedo.isValid()) Telon.dedo else center
        val r = suave(k.value) * hypot(maxOf(c.x, size.width - c.x), maxOf(c.y, size.height - c.y))
        hueco.rewind(); hueco.addOval(Rect(c, r))
        clipPath(hueco, androidx.compose.ui.graphics.ClipOp.Difference) { drawImage(foto) }
        val u = 1.dp.toPx()
        drawCircle(color, r, c, .4f, Stroke(18 * u)); drawCircle(claro, r, c, .85f, Stroke(4 * u))
        for (i in 0 until 36) { val a = i * .1745f + i % 3; val q = r + ((i * 17) % 30 - 8) * u; drawCircle(if (i % 3 == 1) claro else color, (1.5f + i % 3 * 1.2f) * u, Offset(c.x + cos(a) * q, c.y + sin(a) * q), 1f - k.value * .6f) }
    }
}

private fun Offset.isValid() = this != Offset.Unspecified

// Monedas ganadas -------------------------------------------------------------

private const val CADA_MONEDAS = 10
private const val MONEDAS_LLEGAN_S = .95f
private const val MONEDAS_SE_VAN_S = 2.75f
private const val MONEDAS_FIN_S = 3.1f

/** Cuántas monedas celebrar al pasar de [antes] a [ahora]; 0 si no toca. Una copia restaurada suma muchas de golpe y eso no se celebra. */
internal fun monedasPorCelebrar(antes: Long, ahora: Long): Int =
    if (ahora <= antes || ahora - antes > 2 || antes / CADA_MONEDAS == ahora / CADA_MONEDAS) 0 else CADA_MONEDAS

@Stable
class FiestaDeMonedas {
    internal val t = Animatable(MONEDAS_FIN_S)
    var saldo by mutableIntStateOf(0); internal set
    var activa by mutableStateOf(false); internal set
    val arviko = Paradero()
}

@Composable
internal fun rememberFiestaDeMonedas(): FiestaDeMonedas {
    val f = remember { FiestaDeMonedas() }
    val quieta = sinAnimaciones()
    LaunchedEffect(quieta) {
        if (quieta) return@LaunchedEffect
        var antes = Monedas.ganadas()
        Monedas.cuenta.collect { c ->
            val ahora = Monedas.ganadas()
            if (monedasPorCelebrar(antes, ahora) > 0) launch {
                f.saldo = c.saldo; f.activa = true
                try { f.t.snapTo(0f); f.t.animateTo(MONEDAS_FIN_S, tween((MONEDAS_FIN_S * 1000).toInt(), easing = LinearEasing)) } finally { f.activa = false }
            }
            antes = ahora
        }
    }
    return f
}

/** El contador que baja arriba, las monedas que vuelan desde ARVIKO y los destellos al llegar. No recoge ningún toque. */
@Composable
internal fun MonedasGanadas(f: FiestaDeMonedas, modifier: Modifier = Modifier) {
    if (!f.activa) return
    val pastilla = remember { Paradero() }
    val aqui = remember { Paradero() }
    Box(modifier.fillMaxSize().paradero(aqui).clearAndSetSemantics { }) {
        val subio by remember { derivedStateOf { (CADA_MONEDAS * suave(rampa(f.t.value, MONEDAS_LLEGAN_S, MONEDAS_LLEGAN_S + .6f))).roundToInt() } }
        Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 7.dp).paradero(pastilla).graphicsLayer {
            val s = f.t.value
            val sale = resorte(s + .01f, 13f, .5f) * (1f - suave(rampa(s, MONEDAS_SE_VAN_S, MONEDAS_FIN_S)))
            val golpe = if (s > MONEDAS_LLEGAN_S) .3f * (1f - resorte(s - MONEDAS_LLEGAN_S, 20f, .26f)) else 0f
            translationY = -60.dp.toPx() * (1f - sale); scaleX = 1f + golpe; scaleY = 1f + golpe
        }.clip(CircleShape).background(Color(0xFF3A2A08)).padding(start = 9.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Moneda(24.dp)
            Text("${(f.saldo - CADA_MONEDAS + subio).coerceAtLeast(0)}", Modifier.padding(start = 7.dp), color = Color(0xFFFFC850), style = MaterialTheme.typography.titleSmall.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, fontFeatureSettings = "tnum"))
        }
        for (m in 0..2) for (estela in 2 downTo 0) Moneda(24.dp, Modifier.graphicsLayer {
            val k = rampa(f.t.value, m * .11f, MONEDAS_LLEGAN_S - .1f + m * .11f)
            val yo = aqui.donde(); val de = f.arviko.donde(); val a = pastilla.donde()
            if (k <= 0f || k >= 1f || yo == null || de == null || a == null) { alpha = 0f; return@graphicsLayer }
            val q = suave(rampa(k - estela * .035f, 0f, 1f)); val arco = sin(PI.toFloat() * q)
            translationX = lerp(de.center.x, a.left + 21.dp.toPx(), q) - yo.left + m * 14.dp.toPx() * arco - size.width / 2
            translationY = lerp(de.top + de.height * .3f, a.top + 18.dp.toPx(), q) - yo.top + (90 + m * 26).dp.toPx() * arco - size.height / 2
            val tam = 1f + .9f * arco; scaleY = tam; scaleX = tam * cos(k * PI.toFloat() * 6 + m)
            alpha = if (estela == 0) 1f else .13f
        })
        Canvas(Modifier.fillMaxSize()) {
            val q = rampa(f.t.value, MONEDAS_LLEGAN_S, MONEDAS_LLEGAN_S + .8f)
            val a = pastilla.donde(); val yo = aqui.donde()
            if (q <= 0f || q >= 1f || a == null || yo == null) return@Canvas
            val u = 1.dp.toPx()
            for (i in 0 until 14) { val g = i * .4488f; drawCircle(if (i % 2 == 0) DORADO else Color(0xFFFFE99A), (2 + i % 3) * (1f - q) * u, Offset(a.center.x - yo.left + cos(g) * (38 + 42 * suave(q)) * u, a.center.y - yo.top + sin(g) * (14 + 38 * suave(q)) * u)) }
        }
    }
}

// La letra que se llena -------------------------------------------------------

/** Lo que tarda en llenarse una línea: hasta la siguiente, salvo que después venga un trozo largo sin voz. */
internal fun duraLaLinea(texto: String, desde: Long, siguiente: Long?): Long {
    val cantada = (texto.length * 130L).coerceIn(1_200, 9_000)
    return if (siguiente == null || siguiente <= desde) cantada else minOf(siguiente - desde, cantada)
}

/** Pinta de [color] la parte ya cantada, renglón a renglón y de izquierda a derecha. [cuanto] solo se lee al dibujar. */
internal fun Modifier.llenar(caja: () -> TextLayoutResult?, color: Color, cuanto: () -> Float): Modifier = drawWithContent {
    drawContent()
    val l = caja(); val k = cuanto()
    if (l == null || k <= 0f) return@drawWithContent
    var total = 0f
    for (i in 0 until l.lineCount) total += l.getLineRight(i) - l.getLineLeft(i)
    var queda = total * k
    for (i in 0 until l.lineCount) {
        if (queda <= 0f) break
        val ancho = l.getLineRight(i) - l.getLineLeft(i); val este = minOf(ancho, queda); queda -= este
        // Un par de pasos suaves en el borde: cortado en seco parecía una máscara.
        for (paso in 0..2) { val x = l.getLineLeft(i) + este + if (este >= ancho) 0f else (paso - 2) * 3.dp.toPx(); clipRect(l.getLineLeft(i) - 4.dp.toPx(), l.getLineTop(i), if (este >= ancho) x + 4.dp.toPx() else x, l.getLineBottom(i)) { drawText(l, color, alpha = if (paso == 0) 1f else .4f) } }
    }
}

// Pasar de canción ------------------------------------------------------------

/** Hacia qué lado se fue al pasar del puesto [de] al [a] de una cola de [cuantas]: 1 adelante, -1 atrás. Del último se sigue al primero. */
internal fun ladoDelPase(de: Int, a: Int, cuantas: Int): Int = when {
    de < 0 || a < 0 -> 1
    cuantas > 2 && de == cuantas - 1 && a == 0 -> 1
    cuantas > 2 && de == 0 && a == cuantas - 1 -> -1
    else -> if (a < de) -1 else 1
}

/** La canción que asoma al deslizar hacia el lado [hacia]; nula si por ahí no hay ninguna. */
internal fun vecina(ids: List<Long>, recorrido: List<Int>, puesto: Int, hacia: Int, repiteTodas: Boolean): Long? {
    if (puesto !in recorrido.indices) return null
    val p = puesto + hacia
    val q = if (p in recorrido.indices) p else if (repiteTodas && recorrido.size > 1) Math.floorMod(p, recorrido.size) else return null
    return ids.getOrNull(recorrido[q])
}

private const val PEDIDO_VALE_MS = 1_500L

/** Las dos portadas como tarjetas: la que se va y la que llega, giradas según lo lejos que estén del centro. */
@Stable
internal class PaseDePortada(primera: Long?) {
    var puesta by mutableStateOf(primera)
    var otra by mutableStateOf<Long?>(null)
    var lado by mutableIntStateOf(1)
    /** Cuánto se ha corrido la portada, en anchos: -1 es fuera por la izquierda. */
    val x = Animatable(0f)
    private var pedido = 0
    private var pedidoEn = 0L

    fun pedir(hacia: Int, ahora: Long = SystemClock.uptimeMillis()) { pedido = hacia; pedidoEn = ahora }

    /** El lado que pidió la persona con el dedo o un botón; nulo si no pidió ninguno y hay que deducirlo de la cola. */
    // Caduca porque un botón no siempre cambia de canción: «Anterior» a la mitad solo la reinicia.
    fun tomarPedido(ahora: Long = SystemClock.uptimeMillis()): Int? = pedido.takeIf { it != 0 && ahora - pedidoEn < PEDIDO_VALE_MS }.also { pedido = 0 }

    /** El dedo soltó sin pasar de canción: la vecina que asomaba también se va. */
    suspend fun volver() { x.animateTo(0f, spring(.55f, 420f)); otra = null }

    suspend fun llegar(id: Long?, haciaDonde: Int, quieta: Boolean) {
        if (id == puesta && otra == null) return
        if (quieta || puesta == null || id == null) { puesta = id; otra = null; x.snapTo(0f); return }
        if (id == puesta) { x.animateTo(0f, spring(.7f, 400f)); otra = null; return }
        lado = haciaDonde
        if (x.value * lado > 0f) x.snapTo(0f)
        otra = id
        try { x.animateTo(-lado.toFloat(), spring(.72f, 130f, .002f)) }
        finally { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { puesta = id; otra = null; x.snapTo(0f) } }
    }
}

/** Coloca una tarjeta a [r] anchos del centro. */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.comoTarjeta(r: Float, seVa: Boolean, plana: Boolean) {
    val k = abs(r)
    translationX = r * size.width * 1.1f
    if (!plana) { rotationY = (-52f * r).coerceIn(-70f, 70f); cameraDistance = 14f * density; val e = 1f - .22f * minOf(k, 1.2f); scaleX = e; scaleY = e }
    alpha = if (k >= 1.15f) 0f else if (seVa) 1f - rampa(k, .55f, 1f) else 1f
}
