package org.arviko.music.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.arviko.music.R
import org.arviko.music.data.Fondo

private val Formas = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@OptIn(ExperimentalTextApi::class)
val Inter = FontFamily(
    listOf(400 to FontWeight.Normal, 500 to FontWeight.Medium, 600 to FontWeight.SemiBold, 700 to FontWeight.Bold, 800 to FontWeight.ExtraBold).map { (w, peso) ->
        Font(R.font.inter, peso, variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)

private fun tipografia(): Typography {
    val t = Typography()
    fun TextStyle.inter(tam: Double, alto: Int, peso: FontWeight, espacio: Double = 0.0) =
        copy(fontFamily = Inter, fontSize = tam.sp, lineHeight = alto.sp, fontWeight = peso, letterSpacing = espacio.sp)
    return t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold),
        displayMedium = t.displayMedium.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold),
        displaySmall = t.displaySmall.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold),
        headlineLarge = t.headlineLarge.inter(26.0, 32, FontWeight.Bold, -0.6),
        headlineMedium = t.headlineMedium.inter(23.0, 29, FontWeight.Bold, -0.5),
        headlineSmall = t.headlineSmall.inter(21.0, 27, FontWeight.Bold, -0.5),
        titleLarge = t.titleLarge.inter(19.0, 25, FontWeight.Bold, -0.4),
        titleMedium = t.titleMedium.inter(15.0, 20, FontWeight.SemiBold, -0.2),
        titleSmall = t.titleSmall.inter(14.5, 19, FontWeight.SemiBold, -0.1),
        bodyLarge = t.bodyLarge.inter(14.5, 20, FontWeight.Normal), bodyMedium = t.bodyMedium.inter(13.0, 18, FontWeight.Normal), bodySmall = t.bodySmall.inter(12.0, 16, FontWeight.Normal),
        labelLarge = t.labelLarge.inter(13.5, 18, FontWeight.SemiBold), labelMedium = t.labelMedium.inter(12.0, 16, FontWeight.Medium),
        labelSmall = t.labelSmall.inter(10.5, 14, FontWeight.Medium),
    )
}

@Composable
fun sinAnimaciones(): Boolean {
    val contexto = LocalContext.current
    val sistema = remember(contexto) { !animationsEnabled(contexto) }
    val viejo by org.arviko.music.data.Settings.oldPhone.collectAsState()
    return sistema || viejo
}

@Composable
fun ArvikoTheme(paleta: Paleta = paletaElegida(), content: @Composable () -> Unit) {
    // Sin Surface el color del texto por defecto es negro y sobre fondo negro no se lee nada.
    ConPaleta(paleta) { Surface(color = Black, contentColor = TextMain, content = content) }
}

/** Cambia los colores de una parte de la pantalla: el reproductor con los colores de la portada es oscuro también en modo claro. */
@Composable
fun ConPaleta(paleta: Paleta, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPaleta provides paleta, LocalContentColor provides paleta.texto) {
        MaterialTheme(colorScheme = remember(paleta) { esquemaDe(paleta) }, typography = remember { tipografia() }, shapes = Formas, content = content)
    }
}

@Composable
fun SiempreOscuro(activo: Boolean = true, content: @Composable () -> Unit) {
    val acento = acentoElegido()
    ConPaleta(if (activo) remember(acento) { paletaDe(Fondo.Negro, acento) } else LocalPaleta.current, content)
}

/** Los iconos de la hora y la batería: oscuros sobre fondo claro y claros sobre oscuro. */
@Composable
fun BarrasDelSistema(claras: Boolean, ventana: android.view.Window?) {
    val vista = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        if (ventana != null) androidx.core.view.WindowInsetsControllerCompat(ventana, vista).run { isAppearanceLightStatusBars = claras; isAppearanceLightNavigationBars = claras }
    }
}
