package org.arviko.music.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.arviko.music.data.Letra
import org.arviko.music.data.Letras
import org.arviko.music.data.Linea
import kotlin.math.abs
import kotlin.math.roundToLong

private const val SIN_TOCAR_MS = 10_000L
private const val PARA_REPETIR_MS = 3_000L

/** Un toque cuenta una vez; mantener pulsado repite cada vez más rápido. */
@Composable
internal fun Modifier.tocarOMantener(sePuede: Boolean, alTocar: () -> Unit): Modifier {
    val toque = remember { MutableInteractionSource() }
    val apretado by toque.collectIsPressedAsState()
    val puede by rememberUpdatedState(sePuede)
    val tocar by rememberUpdatedState(alTocar)
    var repitio by remember { mutableStateOf(false) }
    LaunchedEffect(apretado) {
        // Al soltar llega también el toque normal: se espera a que pase para no contarlo de más.
        if (!apretado) { delay(100); repitio = false; return@LaunchedEffect }
        repitio = false
        delay(400)
        var espera = 160L
        while (puede) { repitio = true; tocar(); delay(espera); espera = (espera - 12).coerceAtLeast(60) }
    }
    return clickable(toque, LocalIndication.current, sePuede, role = Role.Button) { if (!repitio) alTocar() }
}

internal fun textoDelAjuste(ms: Long): String {
    if (ms == 0L) return "Sin ajuste"
    val segundos = "%.1f".format(java.util.Locale.ROOT, abs(ms) / 1000.0).replace('.', ',').removeSuffix(",0")
    return if (ms > 0) "$segundos s más tarde" else "$segundos s antes"
}

/** La letra abierta en pantalla con el ajuste que se le está poniendo y la línea que toca cantar. */
internal class AjusteDeLetra(private val context: Context, private val songId: Long, private val letra: Letra) {
    var ms by mutableLongStateOf(letra.ajusteMs)
        private set
    val lineas: List<Linea> by derivedStateOf { Letras.mover(letra.original, ms) }
    var objetivo by mutableIntStateOf(-1)
        private set
    private var guardado = letra.ajusteMs
    private var antes = 0L

    private fun conVozDesde(i: Int) = (i.coerceAtLeast(0)..letra.original.lastIndex).firstOrNull { Letras.tieneVoz(letra.original[it].texto) }

    fun apuntar(posicion: Long) {
        antes = posicion
        objetivo = lineas.indexOfFirst { it.ms > posicion }.takeIf { it >= 0 }?.let(::conVozDesde) ?: letra.original.indexOfLast { Letras.tieneVoz(it.texto) }
    }

    /** La línea espera a que la toquen, aunque la resaltada ya vaya por otra: pasa sola a la siguiente si se deja ir, y se busca de nuevo si la canción vuelve atrás. */
    fun va(posicion: Long) {
        if (posicion < antes - 1_000) return apuntar(posicion)
        antes = posicion
        val l = lineas.getOrNull(objetivo) ?: return
        if (posicion - l.ms > SIN_TOCAR_MS) conVozDesde(objetivo + 1)?.let { objetivo = it }
    }

    /** Elige una línea de la lista y dice a dónde saltar para oírla entrar. */
    fun elegir(i: Int): Long = (lineas[i].ms - PARA_REPETIR_MS).coerceAtLeast(0).also { objetivo = i; antes = it }

    fun laCanta(posicion: Long) {
        val l = letra.original.getOrNull(objetivo) ?: return
        poner(((posicion - l.ms) / 100.0).roundToLong() * 100)
        conVozDesde(objetivo + 1)?.let { objetivo = it }
    }

    fun poner(nuevo: Long) { ms = nuevo.coerceIn(-Letras.MAX_AJUSTE_MS, Letras.MAX_AJUSTE_MS) }

    fun guardar() { val v = ms; if (v != guardado && Letras.ajustar(context, songId, v)) guardado = v }
}

@Composable
internal fun rememberAjuste(context: Context, songId: Long, letra: Letra): AjusteDeLetra {
    val ajuste = remember(songId, letra) { AjusteDeLetra(context, songId, letra) }
    LaunchedEffect(ajuste, ajuste.ms) { delay(300); withContext(Dispatchers.IO) { ajuste.guardar() } }
    DisposableEffect(ajuste) { onDispose { ajuste.guardar() } }
    return ajuste
}

@Composable
internal fun PanelDeAjuste(ajuste: AjusteDeLetra, sonando: Boolean, posicion: () -> Long, alReproducir: () -> Unit, modifier: Modifier, alCerrar: () -> Unit) {
    BackHandler(onBack = alCerrar)
    var alBajar by remember { mutableLongStateOf(-1L) }
    Column(
        modifier.clip(RoundedCornerShape(26.dp)).background(Card).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ajustar la letra", Modifier.weight(1f).semantics { heading() }, color = TextMain, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.clip(FormaBoton).clickable(role = Role.Button, onClick = alCerrar).heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text("Listo", color = ArvikoBlueSoft, style = MaterialTheme.typography.labelLarge) }
        }
        Text("«${ajuste.lineas.getOrNull(ajuste.objetivo)?.texto.orEmpty()}»", Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), color = TextSoft, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ArvikoBlue)
                // Cuenta el instante en que baja el dedo: al levantarlo ya habría pasado una décima.
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); alBajar = posicion() } }
                .clickable(role = Role.Button) { if (sonando) ajuste.laCanta(if (alBajar >= 0) alBajar else posicion()) else alReproducir(); alBajar = -1 }
                .heightIn(min = 62.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(if (sonando) "Toca aquí cuando la cante" else "Reproducir la canción", color = SobreBoton, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Redondo("−", "Letra 0,1 segundos antes", ajuste.ms > -Letras.MAX_AJUSTE_MS) { ajuste.poner(ajuste.ms - 100) }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(textoDelAjuste(ajuste.ms), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = TextMain, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Text("Solo para esta canción", color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
            Redondo("+", "Letra 0,1 segundos más tarde", ajuste.ms < Letras.MAX_AJUSTE_MS) { ajuste.poner(ajuste.ms + 100) }
        }
        // Guarda su sitio aunque no se vea: si el panel creciera al primer toque, el + se iría de debajo del dedo.
        val hay = ajuste.ms != 0L
        Box(Modifier.padding(top = 4.dp).alpha(if (hay) 1f else 0f).then(if (hay) Modifier else Modifier.clearAndSetSemantics { }).clip(FormaBoton).clickable(hay, role = Role.Button) { ajuste.poner(0) }.heightIn(min = 48.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text("Quitar el ajuste", color = TextSoft, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun Redondo(signo: String, dicho: String, sePuede: Boolean, alTocar: () -> Unit) = Box(
    Modifier.size(52.dp).clip(CircleShape).background(CardHigh).tocarOMantener(sePuede, alTocar).semantics { contentDescription = dicho },
    contentAlignment = Alignment.Center,
) { Text(signo, Modifier.clearAndSetSemantics { }, color = if (sePuede) TextoBoton else TextSoft.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.SemiBold) }
