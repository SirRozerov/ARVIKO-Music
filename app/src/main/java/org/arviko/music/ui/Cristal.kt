package org.arviko.music.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import org.arviko.music.data.Settings
import java.util.function.Consumer

// El cristal de ARVIKO Connect, más transparente porque aquí el fondo es negro y lo que da vida son las portadas que pasan por detrás.

@Stable
class FuenteCristal(val capa: GraphicsLayer) {
    // Sin estado: solo lo lee el dibujo del cristal, que ya se repinta cuando se mueve.
    var origen: Offset = Offset.Zero
    var foto: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null
}

val LocalFuenteCristal = staticCompositionLocalOf<FuenteCristal?> { null }

@Composable
fun rememberFuenteCristal(): FuenteCristal {
    val capa = rememberGraphicsLayer()
    return remember(capa) { FuenteCristal(capa) }
}

fun Modifier.comoFuenteDeCristal(fuente: FuenteCristal): Modifier = this
    .onGloballyPositioned { fuente.origen = it.positionInWindow() }
    .drawWithContent {
        // Este «record» es el de DrawScope: con el de la propia capa el contenido se pinta en pantalla y la capa queda vacía.
        fuente.capa.record { this@drawWithContent.drawContent() }
        drawLayer(fuente.capa)
    }

@Composable
fun cristalActivo(): Boolean = Settings.cristal.collectAsState().value

private const val RADIO_DP = 24

/** Con el modo cristal apagado pinta [liso]. En Android 11 o menos, o con «Teléfono lento», el vidrio va casi opaco: sin desenfoque lo de detrás estorbaría al leer. */
@Composable
fun Modifier.cristalO(liso: Color, forma: Shape): Modifier {
    if (!cristalActivo()) return drawBehind { drawOutline(forma.createOutline(size, layoutDirection, this), liso) }
    val fuente = LocalFuenteCristal.current
    val desenfocar = fuente != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !sinAnimaciones()
    val capa = rememberGraphicsLayer()
    var origen by remember { mutableStateOf(Offset.Zero) }
    val p = LocalPaleta.current
    return onGloballyPositioned { origen = it.positionInWindow() }.drawBehind {
        val contorno = forma.createOutline(size, layoutDirection, this)
        if (desenfocar && fuente != null) {
            val radio = RADIO_DP.dp.toPx()
            capa.renderEffect = BlurEffect(radio, radio, TileMode.Clamp)
            capa.record(this, layoutDirection, size.toIntSize()) {
                drawRect(p.fondo)
                fuente.foto?.let { translate(-origen.x, -origen.y) { it() } }
                translate(fuente.origen.x - origen.x, fuente.origen.y - origen.y) { drawLayer(fuente.capa) }
            }
            clipPath(Path().apply { addOutline(contorno) }) { drawLayer(capa) }
        }
        drawOutline(contorno, p.cristal.copy(alpha = if (!desenfocar) 0.97f else 0.60f))
        drawOutline(contorno, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.55f to Color.Transparent))
        drawOutline(contorno, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), p.acentoClaro.copy(alpha = 0.18f), Color.White.copy(alpha = 0.10f))), style = Stroke(1.dp.toPx()))
    }
}

/** Azul ARVIKO de lo que está encendido; en modo cristal lleva brillo arriba y un borde de luz. */
@Composable
fun Modifier.azulO(forma: Shape): Modifier {
    val vidrio = cristalActivo()
    val azul = ArvikoBlue
    return drawBehind {
        val contorno = forma.createOutline(size, layoutDirection, this)
        drawOutline(contorno, if (vidrio) azul.copy(alpha = 0.9f) else azul)
        if (!vidrio) return@drawBehind
        drawOutline(contorno, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.28f), 0.55f to Color.Transparent))
        drawOutline(contorno, Color.White.copy(alpha = 0.35f), style = Stroke(1.dp.toPx()))
    }
}

/** Muchos teléfonos no desenfocan detrás de las ventanas, y los demás dejan de hacerlo con el ahorro de batería: puede cambiar en cualquier momento. */
@Composable
private fun ventanasDesenfocan(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || sinAnimaciones()) return false
    val gestor = LocalContext.current.getSystemService(WindowManager::class.java) ?: return false
    var puede by remember { mutableStateOf(gestor.isCrossWindowBlurEnabled) }
    DisposableEffect(gestor) {
        val oyente = Consumer<Boolean> { puede = it }
        gestor.addCrossWindowBlurEnabledListener(oyente)
        onDispose { gestor.removeCrossWindowBlurEnabledListener(oyente) }
    }
    return puede
}

/** Fondo de hojas y avisos en modo cristal. Sin desenfoque va casi opaco, para que el texto de detrás no se mezcle con el de delante. */
@Composable
private fun tinteDeVentana(): Color = LocalPaleta.current.cristal.copy(alpha = if (ventanasDesenfocan()) 0.80f else 0.97f)

/** Hoja que sube desde abajo, abierta entera: a medio abrir, sus opciones quedaban detrás de los botones de Android. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Hoja(alCerrar: () -> Unit, estado: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), liso: Color = Card, contenido: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        alCerrar, sheetState = estado, containerColor = if (cristalActivo()) tinteDeVentana() else liso.copy(alpha = 1f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), dragHandle = { Tirador() },
    ) {
        DesenfocarDetras()
        VolumenEnVentana()
        val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
        // Android pinta una franja más clara detrás de sus tres botones y la hoja quedaba de dos colores.
        SideEffect { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ventana?.isNavigationBarContrastEnforced = false }
        Column(Modifier.windowInsetsPadding(aLosLados()), content = contenido)
    }
}

/** Misma firma que el AlertDialog de Material, para que todos los avisos de la app cambien juntos con el modo cristal. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = CardHigh,
    properties: DialogProperties = DialogProperties(),
) {
    val vidrio = cristalActivo()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = { Box { VolumenEnVentana(); confirmButton() } }, modifier = modifier,
        dismissButton = dismissButton, icon = icon, title = title,
        text = if (vidrio) ({ DesenfocarDetras(); text?.invoke(); Unit }) else text,
        shape = shape, containerColor = if (vidrio) tinteDeVentana() else containerColor, properties = properties,
    )
}

/** El menú de Material con el volumen de la app. */
@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, containerColor: Color, shape: Shape, content: @Composable ColumnScope.() -> Unit) =
    androidx.compose.material3.DropdownMenu(expanded, onDismissRequest, containerColor = containerColor, shape = shape) { VolumenEnVentana(); content() }

@Composable
private fun DesenfocarDetras() {
    if (!cristalActivo() || !ventanasDesenfocan()) return
    val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        if (ventana != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ventana.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            ventana.attributes = ventana.attributes.apply { blurBehindRadius = 24 }
        }
    }
}
