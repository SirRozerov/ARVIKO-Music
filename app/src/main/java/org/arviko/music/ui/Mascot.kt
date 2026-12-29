package org.arviko.music.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import org.arviko.music.data.Aspecto
import org.arviko.music.player.Pulso
import kotlin.random.Random

// ARVIKO de la familia (mismo cuerpo pixel-art de 32×32 que Shop y Connect, con su «falso 3D» y el pico de estrella).
// Lo propio de Music son sus audífonos blancos con copas azules, que se iluminan al ritmo.
enum class MascotMood(val descripcion: String, val fotogramas: Int, val ms: Long, val vueltas: Int) {
    Dancing("ARVIKO baila al ritmo de la música", 8, 200, 0),
    Singing("ARVIKO canta con su micrófono", 8, 210, 0),
    MicOut("ARVIKO saca el micrófono", 4, 130, 1),
    MicAway("ARVIKO guarda el micrófono", 4, 130, 1),
    Sleeping("ARVIKO duerme: la música está en pausa", 6, 600, 0),
    Loading("ARVIKO prepara el disco", 8, 170, 0),
    Greeting("ARVIKO te saluda", 8, 170, 3),
    Headphones("ARVIKO se pone los audífonos", 8, 190, 2),
    Clapping("ARVIKO aplaude", 6, 140, 3),
    Searching("ARVIKO busca con su lupa", 8, 240, 0),
    Scratching("ARVIKO se rasca la cabeza", 6, 230, 2),
    Yawning("ARVIKO bosteza", 6, 350, 1),
    Switch("ARVIKO enciende el interruptor", 8, 210, 1),
    Wink("ARVIKO te guiña un ojo", 6, 260, 2),
    Laugh("ARVIKO se ríe", 4, 160, 3),
    Jump("ARVIKO da un saltito", 6, 110, 1),
    Celebrate("ARVIKO celebra con confeti", 8, 120, 3),
    Sad("ARVIKO se preocupa: algo salió mal", 6, 380, 3),
    Empty("ARVIKO mira a su alrededor: aquí no hay nada todavía", 8, 320, 2),
    Surprised("ARVIKO se sorprende", 6, 180, 2),
    Popcorn("ARVIKO come palomitas mientras ve el video", 8, 220, 0),
    Clapper("ARVIKO cierra la claqueta: ¡acción!", 6, 170, 1),
}

/** El cuadro en que se queda quieto: los audífonos ya puestos, no a medio poner. */
internal val MascotMood.reposo get() = if (this == MascotMood.Headphones) 5 else 0

fun animationsEnabled(context: android.content.Context) =
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

internal val CUERPO = Color(0xFF2496FF); internal val SOMBRA = Color(0xFF105CC8); internal val LUZ = Color(0xFF78C8FF)
internal val PICO = Color(0xFF1BFBFD); internal val OJO = Color(0xFF01020B); internal val MEJ = Color(0xFFFF8CAA)
internal val BLANCO_M = Color(0xFFEBF0FF); internal val LADO_M = Color(0xFF0E46AA); internal val LADO2 = Color(0xFF093080)
private val METAL = Color(0xFFC8D2E6); internal val COPA = Color(0xFF1050FF); private val ORO_M = Color(0xFFFFC850)
private val AZUL_CLARO = Color(0xFF3D8BFF); private val CIAN = Color(0xFF1BFBFD); private val DISCO = Color(0xFF111A33)
private val ROJO = Color(0xFFFF5A5F); private val MAIZ = Color(0xFFFFE9A8)

@Composable
fun Mascot(mood: MascotMood, size: Dp = 96.dp, modifier: Modifier = Modifier) {
    val quieta = sinAnimaciones()
    var f by remember(mood) { mutableIntStateOf(if (quieta) mood.reposo else 0) }
    var luz by remember { mutableStateOf(false) }
    val golpe = remember { Animatable(1f) }
    LaunchedEffect(mood, quieta) {
        f = if (quieta) mood.reposo else 0
        if (quieta) return@LaunchedEffect
        if (mood == MascotMood.Dancing || mood == MascotMood.Singing) {
            // Baila con los golpes de la música; si no se oye ritmo claro, sigue a su paso de siempre.
            var visto = Pulso.golpes
            var ultimo = SystemClock.uptimeMillis()
            while (true) {
                // Mira el pulso unas 25 veces por segundo, no en cada cuadro: el baile se ve igual y gasta menos.
                delay(40)
                withFrameNanos { }
                val ahora = SystemClock.uptimeMillis()
                val g = Pulso.golpes
                val porGolpe = g != visto && ahora - ultimo > 150
                if (porGolpe || ahora - ultimo > (if (Pulso.hayRitmo()) 700 else mood.ms)) {
                    visto = g; ultimo = ahora
                    f = (f + 1) % mood.fotogramas
                    luz = porGolpe
                    if (porGolpe) { golpe.snapTo(0.92f); golpe.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)) }
                }
            }
        }
        val limite = if (mood.vueltas > 0) mood.vueltas * mood.fotogramas else Int.MAX_VALUE
        var pasos = 0
        // El micrófono se queda en su última postura: volver a la primera sería verlo saltar.
        if (mood == MascotMood.MicOut || mood == MascotMood.MicAway) { while (f < mood.fotogramas - 1) { delay(mood.ms); withFrameNanos { }; f++ }; return@LaunchedEffect }
        while (pasos < limite) {
            delay(mood.ms)
            // Sin cuadros (app en segundo plano, pantalla apagada) la animación espera aquí dormida.
            withFrameNanos { }
            pasos++
            f = pasos % mood.fotogramas
        }
        f = mood.reposo
    }
    val salto = remember { Animatable(if (quieta) 1f else 0.6f) }
    var anterior by remember { mutableStateOf<MascotMood?>(null) }
    LaunchedEffect(mood) {
        val primera = anterior == null
        if (mood == anterior) return@LaunchedEffect
        anterior = mood
        if (quieta) { salto.snapTo(1f); return@LaunchedEffect }
        if (!primera) salto.snapTo(0.75f)
        salto.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    val aspecto = LocalPaleta.current.aspecto
    val imagen = remember(mood, f, luz, aspecto) { fotograma(mood, f, luz, aspecto) }
    Canvas(modifier.size(size).graphicsLayer {
        scaleX = salto.value * (2f - golpe.value)
        scaleY = salto.value * golpe.value
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.9f)
    }.semantics { contentDescription = mood.descripcion }) {
        val alto = this.size.height.toInt() * imagen.height / imagen.width
        drawImage(imagen, dstOffset = IntOffset(0, this.size.height.toInt() - alto), dstSize = IntSize(this.size.width.toInt(), alto), filterQuality = if (imagen.width > 32) FilterQuality.Medium else FilterQuality.None)
    }
}

private data class Cuadro(val mood: MascotMood, val f: Int, val luz: Boolean, val aspecto: Aspecto?)
private val fotogramas = HashMap<Cuadro, ImageBitmap>()

private const val TRAZO_LAPIZ = 6

/** En el Cuaderno ARVIKO está dibujado a bolígrafo: solo su contorno y su cara. */
private fun aLapiz(mood: MascotMood, f: Int, luz: Boolean): ImageBitmap {
    val copas = HashSet<Pair<Int, Int>>()
    val px = pixeles(mood, f, luz, anota = { parte, x, y -> if (parte == Parte.Copa) copas += x to y else copas -= x to y })
    val bmp = ImageBitmap(32 * TRAZO_LAPIZ, 32 * TRAZO_LAPIZ)
    val lienzo = androidx.compose.ui.graphics.Canvas(bmp)
    val tinta = Paint().apply { color = Color(0xFF1B3FA8); strokeWidth = 5f; strokeCap = androidx.compose.ui.graphics.StrokeCap.Round; isAntiAlias = true }
    val u = TRAZO_LAPIZ.toFloat()
    fun hay(x: Int, y: Int) = (x.toLong() shl 32 or (y.toLong() and 0xffffffff)) in px
    fun raya(x1: Int, y1: Int, x2: Int, y2: Int) = lienzo.drawLine(Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), tinta)
    for ((k, c) in px) {
        val x = (k shr 32).toInt(); val y = (k and 0xffffffff).toInt()
        val copa = x to y in copas
        fun sigue(x: Int, y: Int) = hay(x, y) && x to y in copas == copa
        if (c == OJO) lienzo.drawRect(x * u, y * u, (x + 1) * u, (y + 1) * u, tinta)
        if (!sigue(x, y - 1)) raya(x, y, x + 1, y)
        if (!sigue(x, y + 1)) raya(x, y + 1, x + 1, y + 1)
        if (!sigue(x - 1, y)) raya(x, y, x, y + 1)
        if (!sigue(x + 1, y)) raya(x + 1, y, x + 1, y + 1)
    }
    return bmp
}

/** Filas de más por arriba: las orejas del gatito se salen del cuadro cuando salta. */
internal const val TECHO = 5

/** Mide 32×32, o [TECHO] filas más de alto si algo asoma por arriba. */
fun fotograma(mood: MascotMood, f: Int, luz: Boolean = false, aspecto: Aspecto? = null): ImageBitmap = synchronized(fotogramas) {
    fotogramas.getOrPut(Cuadro(mood, f, luz, aspecto)) {
        val traje = trajeDe(aspecto)
        if (traje?.lapiz == true) return@getOrPut aLapiz(mood, f, luz)
        val px = pixeles(mood, f, luz, traje, TECHO).filterKeys { val x = (it shr 32).toInt(); x in 0..31 && it.toInt() <= 31 }
        val techo = if (traje != null && px.keys.any { it.toInt() < 0 }) TECHO else 0
        val bmp = ImageBitmap(32, 32 + techo)
        val lienzo = androidx.compose.ui.graphics.Canvas(bmp)
        val pincel = Paint()
        for ((k, c) in px) {
            val x = (k shr 32).toInt(); val y = k.toInt() + techo
            pincel.color = c
            lienzo.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, pincel)
        }
        bmp
    }
}

// Cabeza redonda con rejilla, aro dorado, mango y la mano que lo sujeta.
private val MICROFONO = listOf(
    "  ###        ",
    " #112#       ",
    "#13132#      ",
    "#11313#      ",
    "#23132o#     ",
    " #212oom#    ",
    "  ###omnm#   ",
    "     #mnLLL  ",
    "      #LLcc# ",
    "       Lccs# ",
    "        ssmn#",
    "         #mm#",
    "          ## ",
)
private val COLOR_MICRO = mapOf(
    '#' to Color(0xFF0B1226), '1' to Color(0xFFF2F5FB), '2' to Color(0xFFC3CCDD), '3' to Color(0xFF7E8AA3),
    'o' to ORO_M, 'm' to Color(0xFF46557F), 'n' to Color(0xFF8595BF), 'L' to LUZ, 'c' to CUERPO, 's' to SOMBRA,
)

internal enum class Parte { Cuerpo, Copa, Arco, Mano }

/** Con [margen] devuelve también lo que se saldría del cuadro de 32×32, para comprobar que nada se corta. [anota] cuenta, en orden, de qué parte es cada punto. */
internal fun pixeles(e: MascotMood, f: Int, luz: Boolean = false, traje: Traje? = null, margen: Int = 0, anota: (Parte, Int, Int) -> Unit = { _, _, _ -> }): Map<Long, Color> {
    val px = LinkedHashMap<Long, Color>()
    fun poner(x: Int, y: Int, c: Color) { if (x in -margen..31 + margen && y in -margen..31 + margen) px[x.toLong() shl 32 or (y.toLong() and 0xffffffff)] = c }
    fun put(x: Int, y: Int, c: Color) = poner(x, y, traje?.colores?.get(c) ?: c)
    fun rect(x: Int, y: Int, w: Int, h: Int, c: Color) { for (i in 0 until w) for (j in 0 until h) put(x + i, y + j, c) }

    fun nota(x: Int, y: Int, c: Color) { rect(x + 1, y, 1, 3, c); put(x + 2, y, c); rect(x, y + 2, 2, 2, c) }

    // hy: altura de los audífonos sobre la cabeza (0 puestos; negativo, todavía bajando). ladeo: una copa más baja (dormido).
    fun audifonos(x0: Int, y0: Int, hy: Int, brillo: Boolean, ladeo: Int = 0) {
        val y = y0 + hy
        val arco = listOf(-4 to 0, -4 to -1, -4 to -2, -3 to -3, -2 to -4, -1 to -5) + (0..11).map { it to -6 } +
            listOf(12 to -5, 13 to -4, 14 to -3, 15 to -2, 15 to -1, 15 to 0)
        arco.forEach { (i, j) -> put(x0 + i, y + j + (if (i > 5) ladeo else 0), BLANCO_M); anota(Parte.Arco, x0 + i, y + j) }
        (0..(if (ladeo == 0) 11 else 5)).forEach { put(x0 + it, y - 5, LUZ) }
        for ((cx, dl) in listOf(-5 to 0, 14 to ladeo)) {
            rect(x0 + cx, y + 1 + dl, 3, 7, COPA)
            for (i in 0..2) for (j in 0..6) anota(Parte.Copa, x0 + cx + i, y + 1 + dl + j)
            for (k in 0..4) if (!brillo && traje?.copaLuz != null) poner(x0 + cx + 1, y + 2 + dl + k, traje.copaLuz) else put(x0 + cx + 1, y + 2 + dl + k, if (brillo) BLANCO_M else PICO)
            put(x0 + cx, y + 7 + dl, LADO_M); put(x0 + cx + 2, y + 7 + dl, LADO_M)
        }
    }

    fun cuerpo(dx: Int = 0, dy: Int = 0, ojos: String = "normal", brazoI: Int = 0, brazoD: Int = 0, pies: Int = 0,
               hy: Int = 0, ladeo: Int = 0, sinBrazoD: Boolean = false) {
        val conAudifonos = traje?.sinAudifonos != true
        val x0 = 9 + dx; val y0 = 10 + dy
        val alto = 12
        val frente = ArrayList<Pair<Int, Int>>()
        for (j in 0 until alto) { val r = if (j == 0 || j == alto - 1) 1 else 0; for (i in r until 14 - r) frente += (x0 + i) to (y0 + j) }
        if (traje?.sinPico != true) listOf(1, 3, 5).forEachIndexed { k, w -> for (i in 0 until w) frente += (x0 + 9 - w / 2 + i) to (y0 - 3 + k) }
        val yp = y0 + alto
        for (x in listOf(x0 + 2, x0 + 3, x0 + 5, x0 + 6, x0 + 8, x0 + 9, x0 + 11, x0 + 12)) {
            val larga = ((x - x0) in setOf(2, 3, 11, 12)) != (pies % 2 == 1)
            for (k in 0 until if (larga) 2 else 1) { put(x - 1, yp + k + 1, LADO2); put(x, yp + k, LADO_M) }
        }
        // Con audífonos la mano solo tiene dos sitios: entera por delante de la copa, o por debajo sin tocarla.
        val bIx = if (brazoI >= 3 && conAudifonos) x0 - 4 else x0 - 2
        val bDx = if (brazoD >= 3 && conAudifonos) x0 + 15 else x0 + 14
        fun altura(brazo: Int, baja: Int) = y0 + if (!conAudifonos || brazo >= 3) 6 - brazo else 9 + maxOf(baja, if (brazo < 0) 1 else 0)
        val bIy = altura(brazoI, 0); val bDy = altura(brazoD, ladeo)
        val bI = (0..1).flatMap { i -> (0..2).map { j -> (bIx + i) to (bIy + j) } }
        bI.forEach { (x, y) -> put(x - 1, y + 1, LADO2) }
        frente.forEach { (x, y) -> put(x - 2, y + 1, LADO2) }
        frente.forEach { (x, y) -> put(x - 1, y, LADO_M) }
        frente.forEach { (x, y) -> if (y >= y0) for (i in 0..2) anota(Parte.Cuerpo, x - i, y) }
        frente.forEach { (x, y) ->
            val yy = y - y0
            put(x, y, when {
                yy < -1 -> PICO
                yy < 0 -> CUERPO
                yy >= alto - 2 -> SOMBRA
                yy <= 1 && x - x0 >= 8 -> LUZ
                else -> CUERPO
            })
        }
        if (traje?.sinPico != true) put(x0 + 9, y0 - 4, BLANCO_M)
        val ex = x0 + 3; val ey = y0 + 4
        when (ojos) {
            "cerrados" -> { rect(ex, ey + 1, 3, 1, OJO); rect(ex + 6, ey + 1, 3, 1, OJO) }
            "arriba" -> { rect(ex + 1, ey - 1, 2, 2, OJO); rect(ex + 7, ey - 1, 2, 2, OJO) }
            "mira_izq" -> { rect(ex - 1, ey, 2, 2, OJO); rect(ex + 5, ey, 2, 2, OJO) }
            "mira_der" -> { rect(ex + 1, ey, 2, 2, OJO); rect(ex + 7, ey, 2, 2, OJO) }
            "fiesta" -> {
                for (o in listOf(ex, ex + 6)) { put(o, ey + 1, OJO); put(o + 1, ey, OJO); put(o + 2, ey + 1, OJO) }
                rect(ex + 3, ey + 3, 3, 2, OJO); put(ex + 4, ey + 4, MEJ)
            }
            "come" -> {
                for (o in listOf(ex, ex + 6)) { put(o, ey + 1, OJO); put(o + 1, ey, OJO); put(o + 2, ey + 1, OJO) }
                rect(ex + 3, ey + 3, 3, 2, OJO)
            }
            "canta" -> {
                rect(ex, ey + 1, 3, 1, OJO); rect(ex + 6, ey + 1, 3, 1, OJO)
                rect(ex + 3, ey + 3, 3, 3, OJO); put(ex + 4, ey + 5, MEJ)
            }
            "canta_bajo" -> {
                for (o in listOf(ex, ex + 6)) { put(o, ey + 1, OJO); put(o + 1, ey, OJO); put(o + 2, ey + 1, OJO) }
                rect(ex + 3, ey + 3, 3, 1, OJO)
            }
            "preocupado" -> {
                rect(ex, ey + 1, 2, 2, OJO); rect(ex + 6, ey + 1, 2, 2, OJO)
                put(ex - 1, ey - 1, OJO); put(ex, ey - 2, OJO); put(ex + 7, ey - 2, OJO); put(ex + 8, ey - 1, OJO)
                put(ex + 2, ey + 5, OJO); put(ex + 3, ey + 4, OJO); put(ex + 4, ey + 5, OJO); put(ex + 5, ey + 4, OJO)
            }
            "alegre" -> {
                for (o in listOf(ex, ex + 6)) { put(o, ey + 1, OJO); put(o + 1, ey, OJO); put(o + 2, ey + 1, OJO) }
                put(ex + 3, ey + 3, OJO); put(ex + 4, ey + 4, OJO); put(ex + 5, ey + 4, OJO); put(ex + 6, ey + 3, OJO)
            }
            "sorprendido" -> {
                rect(ex - 1, ey - 1, 3, 3, OJO); rect(ex + 6, ey - 1, 3, 3, OJO); put(ex - 1, ey - 1, BLANCO_M); put(ex + 6, ey - 1, BLANCO_M)
                rect(ex + 3, ey + 3, 3, 3, OJO); put(ex + 4, ey + 4, MEJ)
            }
            "risa" -> {
                for (o in listOf(ex, ex + 6)) { put(o, ey + 1, OJO); put(o + 1, ey, OJO); put(o + 2, ey + 1, OJO) }
                rect(ex + 2, ey + 3, 5, 3, OJO); rect(ex + 3, ey + 5, 3, 1, MEJ)
            }
            "sueno" -> {
                rect(ex, ey + 1, 2, 1, OJO); rect(ex + 6, ey + 1, 2, 1, OJO)
                put(ex, ey, LADO_M); put(ex + 1, ey, LADO_M); put(ex + 6, ey, LADO_M); put(ex + 7, ey, LADO_M)
            }
            "bostezo" -> {
                rect(ex, ey + 1, 3, 1, OJO); rect(ex + 6, ey + 1, 3, 1, OJO)
                rect(ex + 3, ey + 3, 3, 4, OJO); rect(ex + 4, ey + 5, 1, 1, MEJ)
            }
            "guino" -> {
                rect(ex, ey, 2, 2, OJO); rect(ex + 6, ey + 1, 3, 1, OJO)
                put(ex + 3, ey + 3, OJO); put(ex + 4, ey + 4, OJO); put(ex + 5, ey + 4, OJO); put(ex + 6, ey + 3, OJO)
            }
            "duda" -> {
                rect(ex, ey, 2, 2, OJO); rect(ex + 6, ey + 1, 2, 1, OJO)
                put(ex + 5, ey - 2, OJO); put(ex + 6, ey - 2, OJO); put(ex + 7, ey - 1, OJO)
                rect(ex + 3, ey + 4, 3, 1, OJO)
            }
            else -> { rect(ex, ey, 2, 2, OJO); rect(ex + 6, ey, 2, 2, OJO) }
        }
        put(ex - 1, ey + 3, MEJ); put(ex + 9, ey + 3, MEJ)
        // Antes que los audífonos y las manos: lo que lleva puesto va pegado al cuerpo.
        traje?.prenda?.let { p -> p.filas.forEachIndexed { j, fila -> fila.forEachIndexed { i, ch -> p.colores[ch]?.let { poner(p.x + dx + i, p.y + dy + j, it) } } } }
        if (conAudifonos) audifonos(x0, y0, hy, luz, ladeo)
        bI.forEach { (x, y) -> put(x, y, if (brazoI >= 4 && y == bIy) CUERPO else LADO_M); anota(Parte.Mano, x, y) }
        if (!sinBrazoD) for (i in 0..1) for (j in 0..2) { put(bDx + i, bDy + j, when { j == 0 && brazoD >= 4 -> LUZ; i == 0 -> CUERPO; else -> SOMBRA }); anota(Parte.Mano, bDx + i, bDy + j) }
    }

    // [alto]: 0 junto a la boca; más, el micrófono todavía va por debajo.
    fun micro(dx: Int, dy: Int, alto: Int) {
        val x0 = 9 + dx + 9; val y0 = 10 + dy + 7 + alto
        MICROFONO.forEachIndexed { j, fila -> fila.forEachIndexed { i, c -> COLOR_MICRO[c]?.let { put(x0 + i, y0 + j, it) } } }
    }

    fun cuboDePalomitas(x: Int, y: Int) {
        for (i in 0..7) for (j in 0..6) if (j < 4 || i in 1..6) put(x + i, y + j, if (i % 4 < 2) ROJO else BLANCO_M)
        listOf("   . o  ", " ..o... ", ".o..o..o").forEachIndexed { j, fila ->
            fila.forEachIndexed { i, c -> if (c != ' ') put(x + i, y - 3 + j, if (c == 'o') ORO_M else MAIZ) }
        }
    }

    when (e) {
        // Canta: se mece con el golpe, abre y cierra la boca y levanta la otra mano en lo más alto.
        MascotMood.Singing -> {
            val dx = listOf(-2, -2, -1, 0, 0, 0, -1, -2)[f]; val dy = if (f % 2 == 0) 0 else -1
            cuerpo(dx = dx, dy = dy, ojos = if (f % 2 == 0) "canta" else "canta_bajo", brazoI = if (f in 3..5) 5 else 1, sinBrazoD = true, pies = f / 2)
            micro(dx, dy, 0)
            nota(27, 8 - (f % 4) * 2, if (f % 2 == 0) CIAN else AZUL_CLARO)
            if (f >= 4) nota(1, 9 - (f - 4) * 2, AZUL_CLARO)
            if (luz) { put(1, 15, PICO); put(30, 13, PICO) }
        }
        MascotMood.MicOut, MascotMood.MicAway -> {
            val paso = if (e == MascotMood.MicOut) f else 3 - f
            cuerpo(ojos = if (paso == 3) "alegre" else "mira_der", dx = -1, brazoI = 0, sinBrazoD = paso > 0)
            if (paso > 0) micro(-1, 0, (3 - paso) * 3)
            if (paso == 3) { put(25, 14, BLANCO_M); put(26, 12, PICO) }
        }
        // Baile: cuatro pasos distintos (meneo, brazos arriba, robot y canta) que cambian con cada golpe de la música.
        MascotMood.Dancing -> {
            val paso = f / 2
            when (paso) {
                0 -> cuerpo(dx = if (f % 2 == 0) -1 else 1, dy = -(f % 2), ojos = "alegre", brazoI = if (f % 2 == 0) 4 else 1, brazoD = if (f % 2 == 0) 1 else 4, pies = f)
                1 -> cuerpo(dy = if (f % 2 == 0) -2 else 0, ojos = "fiesta", brazoI = 5, brazoD = 5, pies = f)
                2 -> cuerpo(dx = if (f % 2 == 0) 1 else -1, ojos = if (f % 2 == 0) "mira_der" else "mira_izq", brazoI = if (f % 2 == 0) 3 else 0, brazoD = if (f % 2 == 0) 0 else 3, pies = f)
                else -> cuerpo(dy = -1, ojos = "canta", brazoI = 2, brazoD = 5, pies = f)
            }
            nota(2 + (f % 2), 9 - (f % 4), if (f % 2 == 0) CIAN else AZUL_CLARO)
            nota(27 - (f % 2), 7 - ((f + 2) % 4), if (f % 2 == 0) AZUL_CLARO else CIAN)
            if (luz) { put(1, 15, PICO); put(30, 13, PICO) }
        }
        // En pausa: duerme respirando, con un audífono ladeado y las «z» subiendo.
        MascotMood.Sleeping -> {
            cuerpo(dx = -3, dy = if (f % 2 == 0) 1 else 0, ojos = "cerrados", ladeo = 1)
            for (k in 0..1) {
                val y = 10 - ((f + k * 3) % 6) * 2
                if (y >= 0) { val x = 23 + k * 4; rect(x, y, 4, 1, BLANCO_M); put(x + 2, y + 1, BLANCO_M); put(x + 1, y + 2, BLANCO_M); rect(x, y + 3, 4, 1, BLANCO_M) }
            }
        }
        // Cargando: un disco que gira a su lado mientras marca el ritmo con el pie.
        MascotMood.Loading -> {
            cuerpo(dx = -4, ojos = if (f == 7) "cerrados" else "mira_der", brazoD = 2, pies = f / 2)
            val cx = 26; val cy = 19
            for (i in -4..4) for (j in -4..4) if (i * i + j * j <= 18) put(cx + i, cy + j, DISCO)
            for (i in -4..4) for (j in -4..4) if (i * i + j * j in 7..9) put(cx + i, cy + j, LADO2)
            listOf(0 to -4, 3 to -3, 4 to 0, 3 to 3, 0 to 4, -3 to 3, -4 to 0, -3 to -3).forEachIndexed { k, (i, j) ->
                if ((k - f + 8) % 8 < 2) put(cx + i, cy + j, LUZ)
            }
            rect(cx - 1, cy - 1, 2, 2, CIAN); put(cx, cy, OJO)
        }
        // Hola: agita el brazo y sonríe; salen destellos junto a la mano.
        MascotMood.Greeting -> {
            val arriba = f % 2 == 0
            cuerpo(ojos = if (f in 2..5) "alegre" else "normal", brazoD = if (arriba) 6 else 4, brazoI = 0, pies = if (f == 4) 1 else 0)
            if (arriba) { put(26, 8, PICO); put(27, 7, BLANCO_M); put(28, 8, PICO) } else { put(27, 10, PICO) }
        }
        // Se pone los audífonos: bajan desde arriba, encajan y suena la primera nota.
        MascotMood.Headphones -> {
            val hy = listOf(-4, -4, -3, -1, 0, 0, 0, 0)[f]
            cuerpo(ojos = if (f < 4) "arriba" else "fiesta", brazoI = if (f < 4) 5 else 2, brazoD = if (f < 4) 5 else 2, dy = if (f == 4) 1 else 0, hy = hy, pies = if (f >= 5) f else 0)
            if (f >= 4) { nota(28, 10 - (f - 4) * 2, CIAN); nota(0, 12 - (f - 4) * 2, AZUL_CLARO) }
        }
        // Aplaude: las manos chocan delante de la barriga y saltan chispas.
        MascotMood.Clapping -> {
            val junto = f % 2 == 1
            cuerpo(dy = if (junto) -1 else 0, ojos = "alegre", brazoI = 2, brazoD = 2, pies = f)
            val hx1 = if (junto) 13 else 10; val hx2 = if (junto) 15 else 18
            val hy = if (junto) 19 else 20
            rect(hx1, hy, 2, 2, LUZ); put(hx1, hy + 1, LADO_M); rect(hx2, hy, 2, 2, LUZ); put(hx2 + 1, hy + 1, LADO_M)
            if (junto) { put(3, 16, ORO_M); put(2, 14, PICO); put(4, 13, BLANCO_M); put(28, 16, ORO_M); put(29, 14, PICO); put(27, 13, BLANCO_M) }
        }
        // Busca: pasea la lupa de un lado a otro y los ojos la siguen.
        MascotMood.Searching -> {
            val lx = listOf(18, 20, 22, 23, 22, 20, 18, 17)[f]
            cuerpo(dx = -3, ojos = if (lx >= 21) "mira_der" else "normal", brazoD = 3)
            val ly = 13 + (f % 2)
            listOf(1 to 0, 2 to 0, 3 to 0, 0 to 1, 4 to 1, 0 to 2, 4 to 2, 0 to 3, 4 to 3, 1 to 4, 2 to 4, 3 to 4).forEach { (i, j) -> put(lx + i, ly + j, METAL) }
            rect(lx + 1, ly + 1, 3, 3, Color(0xFF4678BE)); put(lx + 2, ly + 2, BLANCO_M)
            for (k in 0..2) { put(lx + 4 + k, ly + 4 + k, ORO_M); put(lx + 5 + k, ly + 4 + k, ORO_M) }
        }
        // Duda: se rasca la cabeza con la mano y asoma un «?».
        MascotMood.Scratching -> {
            cuerpo(dx = -2, ojos = "duda", brazoD = 8 + (f % 2), pies = 0)
            if (f >= 2) { val y = 1 + (f % 2); rect(24, y, 3, 1, AZUL_CLARO); put(26, y + 1, AZUL_CLARO); put(25, y + 2, AZUL_CLARO); put(25, y + 4, AZUL_CLARO) }
        }
        // Bostezo: ojos pesados, se estira con los brazos arriba y suelta una «z».
        MascotMood.Yawning -> {
            val boca = f in 2..3
            cuerpo(dx = -2, dy = if (boca) -1 else 0, ojos = if (boca) "bostezo" else "sueno", brazoI = if (boca) 5 else 0, brazoD = if (boca) 5 else 0)
            if (f >= 4) { val y = 6 - (f - 4); rect(24, y, 3, 1, BLANCO_M); put(25, y + 1, BLANCO_M); rect(24, y + 2, 3, 1, BLANCO_M) }
        }
        // Interruptor: alarga la mano, lo sube y todo se enciende (copas y bombilla).
        MascotMood.Switch -> {
            val encendido = f >= 4
            cuerpo(dx = -4, ojos = if (encendido) "fiesta" else "mira_der", brazoD = if (f in 2..4) 3 else 1)
            rect(24, 14, 5, 8, METAL); rect(25, 15, 3, 6, DISCO)
            rect(25, if (encendido) 15 else 18, 3, 3, if (encendido) CIAN else LADO_M)
            val by = 6
            rect(25, by, 3, 3, if (encendido) ORO_M else LADO2); rect(26, by + 3, 1, 2, METAL)
            if (encendido) { put(24, by - 1, BLANCO_M); put(28, by - 1, BLANCO_M); put(23, by + 1, ORO_M); put(29, by + 1, ORO_M); put(26, by - 2, ORO_M) }
        }
        MascotMood.Wink -> {
            cuerpo(ojos = if (f in 1..3) "guino" else "normal", brazoD = if (f in 1..3) 5 else 1)
            if (f in 1..3) { put(28, 4, PICO); put(29, 3, PICO); put(29, 5, PICO); put(30, 4, PICO) }
        }
        MascotMood.Laugh -> {
            cuerpo(dx = if (f % 2 == 0) 0 else 1, dy = if (f % 2 == 0) 0 else -1, ojos = "risa", brazoI = 4, brazoD = 4, pies = f)
            val d = f % 2
            put(0 + d, 9, PICO); put(1 + d, 8, PICO); put(0 + d, 13, PICO); put(1 + d, 14, PICO)
            put(30 - d, 8, PICO); put(31 - d, 9, PICO); put(30 - d, 14, PICO); put(31 - d, 13, PICO)
        }
        MascotMood.Jump -> {
            val dy = listOf(0, -3, -4, -3, 0, 0)[f]
            cuerpo(dy = dy, ojos = if (f in 1..3) "arriba" else "normal", brazoI = if (f in 1..3) 5 else 2, brazoD = if (f in 1..3) 5 else 2, pies = if (f in 1..3) 1 else 0)
            if (f == 0 || f == 4) { put(8, 25, METAL); put(6, 26, METAL); put(23, 25, METAL); put(25, 26, METAL) }
        }
        MascotMood.Celebrate -> {
            cuerpo(dy = listOf(0, -2, -4, -2, 0, -2, -4, -2)[f], ojos = if (f % 4 == 3) "guino" else "fiesta", brazoI = 5, brazoD = 5, pies = f)
            val colores = listOf(PICO, CIAN, MEJ, AZUL_CLARO, BLANCO_M, ORO_M)
            listOf(0, 2, 29, 31, 1, 30, 3, 28, 0, 31).forEachIndexed { k, x ->
                val y = (k * 5 + f * 3) % 30
                put(x, y, colores[k % colores.size]); if (k % 3 == 0) put(x, y + 1, colores[(k + 1) % colores.size])
            }
        }
        MascotMood.Sad -> {
            cuerpo(dx = listOf(0, -1, 0, 1, 0, 0)[f], dy = 1, ojos = "preocupado", brazoI = -1, brazoD = -1, ladeo = 1)
            val y = 17 + f % 3
            put(10, y, LUZ); if (f % 3 == 2) put(10, y + 1, LUZ)
        }
        MascotMood.Empty -> {
            val ojos = when (f) { 0, 1, 2 -> "mira_der"; 4, 5, 6 -> "mira_izq"; else -> "normal" }
            cuerpo(dx = -4, ojos = ojos, pies = if (f == 3 || f == 7) 1 else 0)
            for (i in 0 until 7) for (j in 0 until 7) {
                val borde = i == 0 || j == 0 || i == 6 || j == 6
                if (borde && (i + j) % 2 == 0) put(24 + i, 18 + j, METAL)
            }
            if (f in 3..6) { nota(26, if (f % 2 == 0) 10 else 11, AZUL_CLARO) }
        }
        MascotMood.Surprised -> {
            cuerpo(dy = listOf(0, -3, -3, -1, 0, 0)[f], ojos = "sorprendido", brazoI = 5, brazoD = 5)
            val r = 1 + f % 3
            for ((cx, cy) in listOf(3 to 6, 28 to 8)) {
                put(cx, cy, BLANCO_M); for (k in 1..r) { put(cx - k, cy, PICO); put(cx + k, cy, PICO); put(cx, cy - k, PICO); put(cx, cy + k, PICO) }
            }
        }
        MascotMood.Popcorn -> {
            val come = f == 3 || f == 4
            cuerpo(dx = -2, dy = if (f == 4) -1 else 0, ojos = if (come) "come" else if (f == 6) "cerrados" else "mira_der", brazoI = 1, brazoD = if (come) 3 else 0, pies = if (f == 7) 1 else 0)
            cuboDePalomitas(20, 19)
            if (f in 1..2) { put(21 + f, 13 - f, MAIZ); put(22 + f, 13 - f, ORO_M) }
            if (f == 3) put(18, 17, MAIZ)
        }
        MascotMood.Clapper -> {
            val cerrada = f == 3 || f == 4
            cuerpo(dx = -4, dy = if (f == 3) -1 else 0, ojos = if (cerrada) "alegre" else "mira_der", brazoI = if (cerrada) 4 else 0, brazoD = 2, pies = f / 2)
            rect(20, 17, 11, 8, LADO_M); rect(20, 17, 11, 1, METAL); rect(22, 20, 7, 1, METAL); rect(22, 22, 5, 1, METAL)
            val abertura = listOf(5, 6, 5, 0, 0, 3)[f]
            for (i in 0..10) rect(20 + i, 14 - Math.rint(i * abertura / 10.0).toInt(), 1, 2, if ((i / 2) % 2 == 1) BLANCO_M else AZUL_CLARO)
            if (cerrada) { put(19, 11, PICO); put(24, 10, ORO_M); put(30, 11, PICO) }
        }
    }
    return px
}

internal val FRASES_ARVIKO = listOf(
    "¡Hola! Soy ARVIKO", "¡Dale música!", "¡Qué buena rola!", "Aquí estoy, pendiente",
    "¿Qué escuchamos hoy?", "¡Sube el volumen!", "Tu música, tu ritmo", "¡Pa'lante!",
    "Me encantan tus listas", "¡Wepa!", "Sin internet también suena", "¡Asere, qué volá!",
    "¡Esa canción me pone a bailar!", "Mis audífonos están listos", "¡Un temazo, mi socio!", "¿Otra vueltecita?",
)
internal const val FRASE_COSQUILLAS = "¡Me haces cosquillas!"
private val TRANQUILAS = setOf(MascotMood.Greeting, MascotMood.Empty)
private val GESTOS = listOf(MascotMood.Wink, MascotMood.Jump, MascotMood.Headphones, MascotMood.Yawning)
private const val DURA_GESTO_MS = 2_200L

internal val REACCIONES = listOf(
    MascotMood.Greeting, MascotMood.Jump, MascotMood.Laugh, MascotMood.Wink, MascotMood.Surprised,
    MascotMood.Clapping, MascotMood.Scratching, MascotMood.Switch, MascotMood.Headphones,
)
private const val ESPERA_ENTRE_REACCIONES_MS = 900L
private const val TOQUES_COSQUILLAS = 5
private const val SEGUIDOS_MS = 2_000L
private const val DURA_GLOBO_MS = 2_200L

internal fun <T> otraDistinta(lista: List<T>, anterior: T?, azar: Random = Random.Default): T =
    lista.filter { it != anterior }.ifEmpty { lista }.random(azar)

internal class ToquesArviko(private val azar: Random = Random.Default) {
    private var ultimaReaccion = -ESPERA_ENTRE_REACCIONES_MS
    private var ultimoToque = Long.MIN_VALUE / 2
    private var seguidos = 0
    private var escena: MascotMood? = null
    private var frase: String? = null

    fun tocar(ahoraMs: Long): Pair<MascotMood, String>? {
        seguidos = if (ahoraMs - ultimoToque <= SEGUIDOS_MS) seguidos + 1 else 1
        ultimoToque = ahoraMs
        if (ahoraMs - ultimaReaccion < ESPERA_ENTRE_REACCIONES_MS) return null
        ultimaReaccion = ahoraMs
        if (seguidos >= TOQUES_COSQUILLAS) { seguidos = 0; escena = MascotMood.Laugh; frase = FRASE_COSQUILLAS; return MascotMood.Laugh to FRASE_COSQUILLAS }
        val e = otraDistinta(REACCIONES, escena, azar).also { escena = it }
        val f = otraDistinta(FRASES_ARVIKO, frase, azar).also { frase = it }
        return e to f
    }
}

// Tocarlo nunca cambia de pantalla ni toca la música: solo reacciona con una escena y una frase en su globo.
@Composable
fun MascotTocable(base: MascotMood, size: Dp = 96.dp, modifier: Modifier = Modifier, reaccionar: Boolean = true) {
    val toques = remember { ToquesArviko() }
    var escena by remember { mutableStateOf<MascotMood?>(null) }
    var frase by remember { mutableStateOf<String?>(null) }
    var vez by remember { mutableIntStateOf(0) }
    LaunchedEffect(vez) {
        if (vez == 0) return@LaunchedEffect
        delay(DURA_GLOBO_MS)
        escena = null; frase = null
    }
    var gesto by remember(base) { mutableStateOf<MascotMood?>(null) }
    val quieta = sinAnimaciones()
    LaunchedEffect(base, reaccionar, quieta) {
        gesto = null
        if (!reaccionar || quieta || base !in TRANQUILAS) return@LaunchedEffect
        var ultimo: MascotMood? = null
        while (true) {
            delay(Random.nextLong(7_000, 14_000))
            // Con la app en segundo plano no hay cuadros: espera aquí dormida en vez de gesticular sin que nadie la vea.
            withFrameNanos { }
            gesto = otraDistinta(GESTOS, ultimo).also { ultimo = it }
            delay(DURA_GESTO_MS)
            gesto = null
        }
    }
    val tocable = if (reaccionar) Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = "Saludar a ARVIKO") {
        toques.tocar(SystemClock.uptimeMillis())?.let { (e, f) -> escena = e; frase = f; vez++ }
    } else Modifier
    Box(modifier.then(tocable)) {
        Mascot(if (reaccionar) escena ?: gesto ?: base else base, size)
        val texto = frase
        if (reaccionar && texto != null) {
            val alto = with(LocalDensity.current) { 40.dp.roundToPx() }
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -alto), properties = PopupProperties(focusable = false)) {
                Text(texto, style = MaterialTheme.typography.labelLarge, color = SobreBoton,
                    modifier = Modifier.widthIn(max = 220.dp)
                        .cristalDeColor(RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}
