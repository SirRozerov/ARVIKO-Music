package org.arviko.music.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import org.arviko.music.data.Aspecto
import org.arviko.music.data.LetraApp
import org.arviko.music.data.Monedas
import org.arviko.music.data.OndaApp
import androidx.compose.ui.text.font.FontSynthesis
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

/** Lo elegido en la tienda; vacío deja lo del aspecto. */
internal val LocalLetra = staticCompositionLocalOf<LetraApp?> { null }
internal val LocalOnda = staticCompositionLocalOf<OndaApp?> { null }

private val LetraApp.escala get() = when (this) { LetraApp.Pixel -> 1.04f; LetraApp.Maquina -> .96f; LetraApp.Manuscrita -> .95f; LetraApp.Urbana, LetraApp.Gruesa -> .98f; LetraApp.Futurista -> .9f; else -> 1f }
internal val LetraApp.recurso get() = when (this) {
    LetraApp.Redonda -> R.font.titulo_redonda; LetraApp.Elegante -> R.font.titulo_elegante; LetraApp.Maquina -> R.font.titulo_maquina; LetraApp.Pixel -> R.font.titulo_pixel
    LetraApp.Manuscrita -> R.font.titulo_manuscrita; LetraApp.Urbana -> R.font.titulo_urbana; LetraApp.Futurista -> R.font.titulo_futurista; LetraApp.Gruesa -> R.font.titulo_gruesa
}
internal val LetraApp.familia get() = FontFamily(Font(recurso))

/** Los títulos llevan la letra del aspecto. Consola y Cuaderno la llevan en todo: mezcladas con la de siempre se veían a medias. */
internal fun tipografia(a: Aspecto?, elegida: LetraApp?): Typography {
    val t = tipografia()
    val d = a?.diseno
    if (d == null && elegida == null) return t
    val familia = elegida?.familia ?: FontFamily(Font(d!!.letra))
    val delAspecto = d?.takeIf { it.todoConLetra }?.let { FontFamily(Font(it.letra)) }
    val escala = elegida?.escala ?: d!!.escala
    // Estas letras traen un solo grosor: engordarlas a la fuerza las emborrona.
    val negrita = elegida == null && d?.negrita == true
    fun TextStyle.suya() = copy(fontFamily = familia, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal, fontSynthesis = if (negrita) FontSynthesis.Weight else FontSynthesis.None, letterSpacing = 0.sp, fontSize = fontSize * escala)
    // La letra elegida es para los títulos: lo pequeño sigue con la del aspecto o la de siempre.
    fun TextStyle.siTodo() = if (delAspecto != null) copy(fontFamily = delAspecto, fontWeight = FontWeight.Normal, fontSynthesis = FontSynthesis.None, letterSpacing = 0.sp, fontSize = fontSize * d!!.escala) else this
    return t.copy(
        displayLarge = t.displayLarge.suya(), displayMedium = t.displayMedium.suya(), displaySmall = t.displaySmall.suya(),
        headlineLarge = t.headlineLarge.suya(), headlineMedium = t.headlineMedium.suya(), headlineSmall = t.headlineSmall.suya(), titleLarge = t.titleLarge.suya(),
        titleMedium = t.titleMedium.siTodo(), titleSmall = t.titleSmall.siTodo(), bodyLarge = t.bodyLarge.siTodo(), bodyMedium = t.bodyMedium.siTodo(), bodySmall = t.bodySmall.siTodo(),
        labelLarge = t.labelLarge.siTodo(), labelMedium = t.labelMedium.siTodo(), labelSmall = t.labelSmall.siTodo(),
    )
}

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

// Cada fila pregunta esto cuatro o cinco veces: se averigua una sola vez arriba y las filas solo lo leen.
private val LocalQuieta = staticCompositionLocalOf<Boolean?> { null }
private val LocalLigeras = staticCompositionLocalOf<Boolean?> { null }

@Composable
fun sinAnimaciones(): Boolean = LocalQuieta.current ?: averiguaQuieta()

@Composable
internal fun portadasLigeras(): Boolean = LocalLigeras.current ?: org.arviko.music.data.Settings.lowCovers.collectAsState().value

@Composable
private fun averiguaQuieta(): Boolean {
    val contexto = LocalContext.current
    var sistema by remember(contexto) { androidx.compose.runtime.mutableStateOf(!animationsEnabled(contexto)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(contexto) { sistema = !animationsEnabled(contexto); onPauseOrDispose { } }
    val viejo by org.arviko.music.data.Settings.oldPhone.collectAsState()
    return sistema || viejo
}

@Composable
fun ArvikoTheme(paleta: Paleta = paletaElegida(), content: @Composable () -> Unit) {
    // Sin Surface el color del texto por defecto es negro y sobre fondo negro no se lee nada.
    val letra by Monedas.letraALaVista.collectAsState(Monedas.letra.value)
    val onda by Monedas.ondaALaVista.collectAsState(Monedas.onda.value)
    CompositionLocalProvider(LocalLetra provides letra, LocalOnda provides onda, LocalQuieta provides averiguaQuieta(), LocalLigeras provides org.arviko.music.data.Settings.lowCovers.collectAsState().value) { ConPaleta(paleta) { Surface(color = Black, contentColor = TextMain, content = content) } }
}

@Composable
fun ConPaleta(paleta: Paleta, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPaleta provides paleta, LocalContentColor provides paleta.texto) {
        MaterialTheme(colorScheme = remember(paleta) { esquemaDe(paleta) }, typography = LocalLetra.current.let { l -> remember(paleta.aspecto, l) { tipografia(paleta.aspecto, l) } }, shapes = Formas, content = content)
    }
}

@Composable
fun SiempreNegro(activo: Boolean = true, content: @Composable () -> Unit) {
    val acento = acentoElegido()
    ConPaleta(if (activo) remember(acento) { paletaDe(Fondo.Negro, acento) } else LocalPaleta.current, content)
}

/** Los iconos de la hora y la batería siguen al fondo de la app y no al modo claro u oscuro del teléfono. */
@Composable
fun BarrasDelSistema(ventana: android.view.Window?, claro: Boolean = LocalPaleta.current.claro) {
    val vista = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        if (ventana != null) androidx.core.view.WindowInsetsControllerCompat(ventana, vista).run { isAppearanceLightStatusBars = claro; isAppearanceLightNavigationBars = claro }
    }
}
