package org.arviko.music.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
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

// Una sola apariencia: negro puro. En pantallas AMOLED el negro son puntos apagados, por eso Black no puede ser «casi negro».
val Black = Color(0xFF000000)
val Card = Color(0xFF0C0F16)
val CardHigh = Color(0xFF121824)
val CardTop = Color(0xFF1D2636)
val Barra = Color(0xFF10151F)
val ArvikoBlue = Color(0xFF0A6CFF)
val ArvikoBlueLight = Color(0xFF3D8BFF)
val ArvikoBlueSoft = Color(0xFF7DB2FF)
val AzulHondo = Color(0xFF071B3B)
val Cyan = Color(0xFF1BFBFD)
val Oro = Color(0xFFFFC850)
val TextMain = Color(0xFFF2F5FF)
val TextSoft = Color(0xFF98A5C4)
val RojoAviso = Color(0xFFFF8A8A)

private val esquema = darkColorScheme(
    primary = ArvikoBlueSoft, onPrimary = Color(0xFF06214F),
    primaryContainer = Color(0xFF0B3C86), onPrimaryContainer = Color(0xFFDCE9FF),
    secondary = Cyan, onSecondary = Color(0xFF00302C),
    secondaryContainer = Color(0xFF0A5BD6), onSecondaryContainer = Color.White,
    tertiary = Oro, onTertiary = Color(0xFF3A2600),
    background = Black, onBackground = TextMain,
    surface = Black, onSurface = TextMain,
    surfaceVariant = CardTop, onSurfaceVariant = TextSoft,
    surfaceContainerLowest = Black, surfaceContainerLow = Color(0xFF07090E),
    surfaceContainer = Card, surfaceContainerHigh = CardHigh, surfaceContainerHighest = CardTop,
    outline = Color(0xFF2C384F), outlineVariant = CardTop,
    error = RojoAviso, onError = Color(0xFF3A0000),
    errorContainer = Color(0xFF4A1620), onErrorContainer = Color(0xFFFFDAD6),
)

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

// Sin Surface el color del texto por defecto es negro y sobre fondo negro no se lee nada.
@Composable
fun ArvikoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquema, typography = remember { tipografia() }, shapes = Formas) {
        Surface(color = Black, contentColor = TextMain, content = content)
    }
}
