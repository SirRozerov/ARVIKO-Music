package org.arviko.music.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Android no encoge los diálogos al salir el teclado y «Iniciar» o «Guardar» quedaban debajo: con esto y [androidx.compose.foundation.layout.imePadding] se quedan por encima. */
val DialogoConTeclado = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false)

// Todo se decide con el espacio de la ventana en dp (cambia al girar o partir la pantalla) y la letra que eligió la persona, nunca con el modelo del teléfono.

/** Cuánto agranda la letra la persona; por debajo de lo normal cuenta como normal. */
@Composable
fun letraGrande(): Float = LocalDensity.current.fontScale.coerceAtLeast(1f)

/** La letra grande ocupa como si la pantalla fuera más estrecha: 360 dp con letra al doble dan lo mismo que 180. */
@Composable
fun anchoUtil(): Float = LocalConfiguration.current.screenWidthDp / letraGrande()

@Composable
fun estrecha(): Boolean = anchoUtil() < 340f

/** Teléfono acostado o pantalla partida: no caben a la vez cabecera, lista, reproductor y pestañas. */
@Composable
fun ventanaBaja(): Boolean = LocalConfiguration.current.let { it.screenHeightDp < 400 || (it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp) }

@Composable
fun cabeceraEstorba(): Boolean = LocalConfiguration.current.screenHeightDp / letraGrande() < 520f

/** Con el teléfono acostado, los tres botones de Android y el hueco de la cámara quedan a un lado y tapaban los botones de la app. */
@Composable
fun aLosLados(): WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)

/** Hueco al final de las listas para que lo último quede por encima del reproductor pequeño y las pestañas. */
@Composable
fun finDeLista(): Dp = LocalAltoInferior.current + 24.dp

/** Tamaño mínimo que no crece con la letra del sistema: si creciera, encoger el texto no serviría y saldría cortado. */
@Composable
fun minimo(sp: Float): TextUnit = (sp / letraGrande()).sp

/** Encoge la letra solo lo justo para no partir una palabra por la mitad ni pasar de [maxLineas]. */
@Composable
fun TextoQueCabe(
    text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null, textAlign: TextAlign? = null, maxLineas: Int = 2, minEscala: Float = 0.4f,
) {
    BoxWithConstraints(modifier) {
        val medidor = rememberTextMeasurer()
        val ancho = constraints.maxWidth
        val limitado = constraints.hasBoundedWidth
        val base = if (fontWeight != null) style.copy(fontWeight = fontWeight) else style
        // Android 14 no agranda igual todos los tamaños: no se puede calcular la escala de una vez, hay que medir cada prueba.
        fun a(e: Float) = if (e == 1f) base else base.copy(fontSize = base.fontSize * e, lineHeight = base.lineHeight * e, letterSpacing = if (base.letterSpacing.isSp) base.letterSpacing * e else base.letterSpacing)
        val escala = remember(text, base, ancho, limitado, maxLineas, minEscala, LocalDensity.current) {
            if (!limitado || text.isBlank()) 1f else {
                val palabras = text.split(' ', '\n')
                fun cabe(e: Float) = palabras.all { medidor.measure(it, a(e), softWrap = false).size.width <= ancho } &&
                    medidor.measure(text, a(e), constraints = Constraints(maxWidth = ancho)).lineCount <= maxLineas
                var e = 1f
                while (e > minEscala && !cabe(e)) e = (e * 0.94f).coerceAtLeast(minEscala)
                e
            }
        }
        Text(text, color = color, style = a(escala), textAlign = textAlign, maxLines = maxLineas, overflow = TextOverflow.Ellipsis)
    }
}

/** Dos botones en fila si sus textos caben; si no, uno debajo del otro. [marco] es lo que ocupan icono y bordes. */
@Composable
fun FilaDeBotones(textos: List<String>, modifier: Modifier = Modifier, hueco: Dp = 12.dp, marco: Dp = 58.dp, botones: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val medidor = rememberTextMeasurer()
        val estilo = androidx.compose.material3.MaterialTheme.typography.labelLarge
        val mayor = with(LocalDensity.current) { textos.maxOf { medidor.measure(it, estilo, softWrap = false).size.width }.toDp() }
        // Encoger un poco se ve mejor que apilar; más de eso ya no se lee bien.
        if (mayor * 0.8f <= (maxWidth - hueco * (textos.size - 1)) / textos.size - marco) Row(horizontalArrangement = Arrangement.spacedBy(hueco)) { botones(Modifier.weight(1f)) }
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { botones(Modifier.fillMaxWidth()) }
    }
}

/** Dentro de una lista con márgenes, ocupa también esos márgenes: así las cabeceras quedan igual en todas las pantallas. */
fun Modifier.sinMargen(margen: Dp): Modifier = layout { medible, limites ->
    val extra = margen.roundToPx()
    val p = medible.measure(limites.copy(minWidth = limites.maxWidth + extra * 2, maxWidth = limites.maxWidth + extra * 2))
    layout(limites.maxWidth, p.height) { p.place(-extra, 0) }
}

/** En ventanas bajas la cabecera no deja sitio a la lista: al bajar, primero se va la cabecera y después corre la lista. */
@Composable
fun CabeceraQueSeVa(cabecera: @Composable ColumnScope.() -> Unit, lista: @Composable () -> Unit) {
    if (!cabeceraEstorba()) { Column(Modifier.fillMaxSize()) { cabecera(); Box(Modifier.weight(1f)) { lista() } }; return }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alto = maxHeight
        val rueda = rememberScrollState()
        val primeroLaCabecera = remember(rueda) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (available.y < 0) Offset(0f, -rueda.dispatchRawDelta(-available.y)) else Offset.Zero
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rueda).nestedScroll(primeroLaCabecera)) {
            cabecera()
            Box(Modifier.fillMaxWidth().height(alto)) { lista() }
        }
    }
}
