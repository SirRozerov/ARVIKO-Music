package org.arviko.music.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import org.arviko.music.data.Accesorio
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.arviko.music.data.Baile
import org.arviko.music.player.Pulso
import kotlin.random.Random

// ARVIKO de la familia (el mismo cuerpo de Shop y Connect, con su «falso 3D» y el pico de estrella).
// Lo propio de Music son sus audífonos blancos con copas azules, que se iluminan al ritmo.
/**
 * [duraMs]: lo que tarda una vuelta. [vueltas]: cuántas da antes de pararse; 0, no para. [golpes]: los de música que caben en una vuelta; 0, no sigue el ritmo.
 * [quieto]: el momento que se ve si las animaciones están apagadas. [fin]: el momento en que se queda al terminar.
 */
enum class MascotMood(val descripcion: String, val duraMs: Int, val vueltas: Int, internal val quieto: Float = 0f, internal val fin: Float = quieto, internal val golpes: Int = 0) {
    Dancing("ARVIKO baila al ritmo de la música", 4000, 0, .05f, golpes = 8),
    Singing("ARVIKO canta con su micrófono", 3000, 0, .6f, golpes = 4),
    MicOut("ARVIKO saca el micrófono", 560, 1, .999f),
    MicAway("ARVIKO guarda el micrófono", 560, 1, .999f),
    Sleeping("ARVIKO duerme: la música está en pausa", 4800, 0, .1f),
    Loading("ARVIKO prepara el disco", 2800, 0),
    Greeting("ARVIKO te saluda", 3200, 1, .375f),
    Headphones("ARVIKO se pone los audífonos", 2600, 1, .8f),
    Clapping("ARVIKO aplaude", 900, 3, .25f),
    Searching("ARVIKO busca con su lupa", 4200, 0, .3f),
    Scratching("ARVIKO se rasca la cabeza", 1500, 2, .5f),
    Yawning("ARVIKO bosteza", 2200, 1, .5f, 0f),
    Switch("ARVIKO enciende el interruptor", 1900, 1, .999f),
    Wink("ARVIKO te guiña un ojo", 1600, 1, .45f, 0f),
    Laugh("ARVIKO se ríe", 640, 3, .125f),
    Jump("ARVIKO da un saltito", 760, 1, .47f, 0f),
    Celebrate("ARVIKO celebra con confeti", 2400, 1, .235f, .01f),
    Sad("ARVIKO se preocupa: algo salió mal", 2300, 3, .1f),
    Empty("ARVIKO mira a su alrededor: aquí no hay nada todavía", 2600, 2, .2f, 0f),
    Surprised("ARVIKO se sorprende", 1100, 2, .62f),
    Popcorn("ARVIKO come palomitas mientras ve el video", 2600, 0, .3f),
    Clapper("ARVIKO cierra la claqueta: ¡acción!", 1100, 1, .999f),
    Congas("ARVIKO toca las tumbadoras", 2400, 0, .02f, golpes = 4),
    Dj("ARVIKO pincha discos", 3200, 0, .65f, golpes = 8),
    Moonwalk("ARVIKO hace el paso lunar", 3600, 0, .3f, golpes = 8),
    Love("A ARVIKO también le gusta", 1800, 1, .2f, .01f),
}

fun animationsEnabled(context: android.content.Context) =
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

internal val CUERPO = Color(0xFF2496FF); internal val SOMBRA = Color(0xFF105CC8); internal val LUZ = Color(0xFF78C8FF)
internal val PICO = Color(0xFF1BFBFD); internal val OJO = Color(0xFF01020B); internal val MEJ = Color(0xFFFF8CAA)
internal val BLANCO_M = Color(0xFFEBF0FF); internal val LADO_M = Color(0xFF0E46AA); internal val LADO2 = Color(0xFF093080)
internal val COPA = Color(0xFF1050FF)

private const val CAMBIA_DE_ESCENA_S = .22f

/** Lleva el baile al paso de la música: cada golpe que se oye empuja la vuelta para que su golpe más cercano caiga ahí. Sin ritmo claro sigue a su paso. */
internal class PasoDeBaile(private val golpes: Int, duraMs: Int) {
    private val suyo = golpes * 1000f / duraMs
    private var meta = suyo
    private var ritmo = suyo
    private var fase = 0f
    private var corregir = 0f
    private var desdeElGolpe = 0f

    val vuelta get() = parte(fase / golpes)

    fun avanzar(s: Float, sono: Boolean, hayRitmo: Boolean) {
        desdeElGolpe += s
        if (sono) {
            if (desdeElGolpe in .2f..2f) {
                var veces = 1f / desdeElGolpe
                while (veces < LENTO) veces *= 2
                while (veces > RAPIDO) veces /= 2
                meta = mezcla(meta, veces, .35f)
            }
            desdeElGolpe = 0f
            corregir = (Math.round(fase) - fase) * .5f
        }
        if (!hayRitmo) meta = suyo
        ritmo += (meta - ritmo) * minOf(1f, s * 3)
        val empuje = corregir * minOf(1f, s * 8)
        corregir -= empuje
        // Nunca hacia atrás: se vería como un tirón.
        fase += maxOf(0f, ritmo * s + empuje)
        if (fase > golpes * 64) fase -= golpes * 64
    }

    private companion object { const val LENTO = 1.35f; const val RAPIDO = 2.9f }
}

private class Vista(@JvmField var mood: MascotMood, @JvmField var q: Float) { @JvmField var baile = Baile.Normal; @JvmField var llega = 1f; @JvmField var estrenada = false }

/** Falso mientras otra pantalla tapa del todo lo de debajo: ARVIKO no gasta batería donde nadie lo mira. */
val LocalSeVeArviko = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

@Composable
fun Mascot(mood: MascotMood, size: Dp = 96.dp, modifier: Modifier = Modifier, baile: Baile = Baile.Normal, prendas: Set<Accesorio>? = null) {
    val quieta = sinAnimaciones()
    val paleta = LocalPaleta.current
    val puestos by org.arviko.music.data.Monedas.accesoriosALaVista.collectAsState(org.arviko.music.data.Monedas.accesorios.value)
    val lleva = prendas ?: puestos
    val pintor = remember(paleta.aspecto, paleta.fondo, lleva) { PintorArviko().apply { vestir(trajeDe(paleta.aspecto), lleva.map(PRENDAS::getValue), paleta.fondo) } }
    val conBaile = mood == MascotMood.Dancing
    val quieto = if (conBaile) baile.quieto else mood.quieto
    val vista = remember { Vista(mood, quieto) }
    // Solo se lee al dibujar: cada cuadro repinta a ARVIKO sin recomponer nada.
    var cuadro by remember { mutableIntStateOf(0) }
    var aLaVista by remember { mutableStateOf(true) }
    val destapado = LocalSeVeArviko.current
    LaunchedEffect(mood, baile, quieta, pintor, destapado) {
        if (vista.estrenada && !quieta && (vista.mood != mood || vista.baile != baile)) { pintor.cambiarDeEscena(); vista.llega = 0f }
        vista.mood = mood; vista.baile = baile; vista.estrenada = true
        if (quieta) { vista.q = quieto; vista.llega = 1f; cuadro++; return@LaunchedEffect }
        val paso = if (mood.golpes > 0) PasoDeBaile(mood.golpes, if (conBaile) baile.duraMs else mood.duraMs) else null
        var visto = Pulso.golpes
        var antes = -1L
        var pasado = 0f
        var acabada = false
        vista.q = 0f
        while (true) {
            if (!aLaVista || !destapado.value) { snapshotFlow { aLaVista && destapado.value }.first { it }; antes = -1L }
            // Sin cuadros (app en segundo plano, pantalla apagada) la animación espera aquí dormida.
            val ahora = withFrameNanos { it }
            val s = if (antes < 0) 0f else ((ahora - antes) / 1e9f).coerceAtMost(.1f)
            antes = ahora
            pasado += s
            vista.llega = minOf(1f, vista.llega + s / CAMBIA_DE_ESCENA_S)
            if (acabada) { if (vista.llega >= 1f) { cuadro++; return@LaunchedEffect } }
            else if (paso != null) {
                val g = Pulso.golpes
                paso.avanzar(s, g != visto, Pulso.hayRitmo()); visto = g
                vista.q = paso.vuelta
            } else {
                val vueltas = pasado * 1000f / mood.duraMs
                if (mood.vueltas > 0 && vueltas >= mood.vueltas) {
                    acabada = true
                    if (mood.fin < .99f) { pintor.cambiarDeEscena(); vista.llega = 0f }
                    vista.q = mood.fin
                } else vista.q = parte(vueltas)
            }
            cuadro++
            delay(hastaElPaso(ahora))
        }
    }
    val salto = remember { Animatable(if (quieta) 1f else 0.6f) }
    var anterior by remember { mutableStateOf<MascotMood?>(null) }
    LaunchedEffect(mood) {
        val primera = anterior == null
        if (mood == anterior) return@LaunchedEffect
        anterior = mood
        if (quieta) { salto.snapTo(1f); return@LaunchedEffect }
        if (!primera) salto.snapTo(0.9f)
        salto.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Canvas(modifier.size(size).onVisibilityChanged(minFractionVisible = .01f) { aLaVista = it }.graphicsLayer {
        scaleX = salto.value; scaleY = salto.value
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.77f)
    }.semantics { contentDescription = if (conBaile) baile.descripcion else mood.descripcion }) {
        cuadro
        drawIntoCanvas {
            val c = it.nativeCanvas
            c.save()
            val u = this.size.width / LADO_DE_ARVIKO
            c.scale(u, u)
            pintor.pintar(c, vista.mood, vista.q, vista.baile, vista.llega, vista.mood.vueltas == 0)
            c.restore()
        }
    }
}

/** ARVIKO sin moverse, con lo que se le diga y nada más: para enseñar cómo le queda algo. */
@Composable
internal fun ArvikoQuieto(size: Dp, prendas: Set<Accesorio>, modifier: Modifier = Modifier) {
    val paleta = LocalPaleta.current
    val pintor = remember(paleta.aspecto, paleta.fondo, prendas) { PintorArviko().apply { vestir(trajeDe(paleta.aspecto), prendas.map(PRENDAS::getValue), paleta.fondo) } }
    Canvas(modifier.size(size)) { drawIntoCanvas { val c = it.nativeCanvas; c.save(); val u = this.size.width / LADO_DE_ARVIKO; c.scale(u, u); pintor.pintar(c, MascotMood.Greeting, 0f); c.restore() } }
}

internal val FRASES_ARVIKO = listOf(
    "¡Hola! Soy ARVIKO", "¡Dale música!", "¡Qué buena rola!", "Aquí estoy, pendiente",
    "¿Qué escuchamos hoy?", "¡Sube el volumen!", "Tu música, tu ritmo", "¡Pa'lante!",
    "Me encantan tus listas", "¡Wepa!", "Sin internet también suena", "¡Asere, qué bolá!",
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

    fun tocar(ahoraMs: Long, ademas: List<String> = emptyList()): Pair<MascotMood, String>? {
        seguidos = if (ahoraMs - ultimoToque <= SEGUIDOS_MS) seguidos + 1 else 1
        ultimoToque = ahoraMs
        if (ahoraMs - ultimaReaccion < ESPERA_ENTRE_REACCIONES_MS) return null
        ultimaReaccion = ahoraMs
        if (seguidos >= TOQUES_COSQUILLAS) { seguidos = 0; escena = MascotMood.Laugh; frase = FRASE_COSQUILLAS; return MascotMood.Laugh to FRASE_COSQUILLAS }
        val e = otraDistinta(REACCIONES, escena, azar).also { escena = it }
        val f = otraDistinta(FRASES_ARVIKO + ademas, frase, azar).also { frase = it }
        return e to f
    }
}

/** Algo que ARVIKO dice sin que lo toquen, sin dejar lo que está haciendo. [vez] distingue dos avisos con el mismo texto. */
class Dicho(val texto: String, val duraMs: Long, val vez: Long = SystemClock.uptimeMillis())

/** El globo va siempre encima de ARVIKO, tenga las líneas que tenga, y nunca se sale de la pantalla. */
private object EncimaDeArviko : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) = IntOffset(
        (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
        (anchorBounds.top - popupContentSize.height).coerceAtLeast(0),
    )
}

// Tocarlo nunca cambia de pantalla ni toca la música: solo reacciona con una escena y una frase en su globo.
@Composable
fun MascotTocable(
    base: MascotMood, size: Dp = 96.dp, modifier: Modifier = Modifier, reaccionar: Boolean = true, baile: Baile = Baile.Normal,
    dice: Dicho? = null, frasesAlTocar: () -> List<String> = { emptyList() }, alDecir: (String) -> Unit = {}, alMantener: (() -> Unit)? = null,
) {
    val toques = remember { ToquesArviko() }
    var escena by remember { mutableStateOf<MascotMood?>(null) }
    var frase by remember { mutableStateOf<String?>(null) }
    var vez by remember { mutableIntStateOf(0) }
    LaunchedEffect(vez) {
        if (vez == 0) return@LaunchedEffect
        delay(DURA_GLOBO_MS)
        escena = null; frase = null
    }
    var solo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(dice) {
        solo = dice?.texto
        if (dice != null) { delay(dice.duraMs); solo = null }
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
    val tocable = if (reaccionar) Modifier.combinedClickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = "Saludar a ARVIKO", onLongClickLabel = alMantener?.let { "Elegir cómo baila ARVIKO" }, onLongClick = alMantener) {
        toques.tocar(SystemClock.uptimeMillis(), frasesAlTocar())?.let { (e, f) -> escena = e; frase = f; vez++; alDecir(f) }
    } else Modifier
    Box(modifier.then(tocable)) {
        Mascot(if (reaccionar) escena ?: gesto ?: base else base, size, baile = baile)
        val texto = frase ?: solo
        if (reaccionar && texto != null) {
            Popup(EncimaDeArviko, properties = PopupProperties(focusable = false)) {
                Text(texto, style = MaterialTheme.typography.labelLarge, color = SobreBoton,
                    modifier = Modifier.widthIn(max = 220.dp)
                        .cristalDeColor(RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}
