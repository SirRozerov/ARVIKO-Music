package org.arviko.music.ui

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.arviko.music.data.ColorPrincipal
import org.arviko.music.data.Fondo
import org.arviko.music.data.Settings

@Immutable
data class Paleta(
    val clara: Boolean,
    val fondo: Color, val card: Color, val cardHigh: Color, val cardTop: Color, val barra: Color,
    val campo: Color, val campoEnDialogo: Color, val formulario: Color, val riel: Color, val tirador: Color, val borde: Color, val cristal: Color,
    val acento: Color, val acentoClaro: Color, val acentoSuave: Color, val acentoHondo: Color, val acentoBajo: Color, val segundo: Color,
    val texto: Color, val textoSuave: Color, val textoVacio: Color, val textoBoton: Color, val fuerte: Color, val icono: Color, val iconoTenue: Color,
    val oro: Color, val rojo: Color, val avisoFondo: Color, val avisoTexto: Color,
    val contenedor: Color, val sobreAcento: Color, val sobreContenedor: Color,
)

internal fun contraste(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

private fun Color.hasta(meta: Color, sobre: Color, minimo: Float): Color {
    var c = this
    repeat(24) { if (contraste(c, sobre) >= minimo) return c; c = lerp(c, meta, 0.08f) }
    return c
}

/** Un fondo de pantalla puede dar un color casi blanco o casi negro: se corrige hasta que se vea sobre negro y aguante letra blanca. */
internal fun acentoUsable(c: Color): Color = c.copy(alpha = 1f).hasta(Color.White, Color.Black, 3.2f).hasta(Color.Black, Color.White, 3.2f)

private val AZUL = ColorPrincipal.Azul.color

private val NEGRO = Paleta(
    clara = false,
    // En pantallas AMOLED el negro son puntos apagados, por eso no puede ser «casi negro».
    fondo = Color(0xFF000000), card = Color(0xFF0C0F16), cardHigh = Color(0xFF121824), cardTop = Color(0xFF1D2636), barra = Color(0xFF10151F),
    campo = Color(0xFF141A26), campoEnDialogo = Color(0xFF222B3D), formulario = Color(0xFF0A0D14), riel = Color(0xFF28303F), tirador = Color(0xFF39435A), borde = Color(0xFF2C384F), cristal = Color(0xFF0B1220),
    acento = AZUL, acentoClaro = Color(0xFF3D8BFF), acentoSuave = Color(0xFF7DB2FF), acentoHondo = Color(0xFF071B3B), acentoBajo = Color(0xFF0A5BD6), segundo = Color(0xFF1BFBFD),
    texto = Color(0xFFF2F5FF), textoSuave = Color(0xFF98A5C4), textoVacio = Color(0xFF7F8DB0), textoBoton = Color(0xFFDCE5FA), fuerte = Color.White, icono = Color(0xFFC9D3EC), iconoTenue = Color(0xFF8593B5),
    oro = Color(0xFFFFC850), rojo = Color(0xFFFF8A8A), avisoFondo = Color(0xFF3A2A06), avisoTexto = Color(0xFFFFD27A),
    contenedor = Color(0xFF0B3C86), sobreAcento = Color(0xFF06214F), sobreContenedor = Color(0xFFDCE9FF),
)

private val OSCURO = NEGRO.copy(
    fondo = Color(0xFF10141D), card = Color(0xFF181E2A), cardHigh = Color(0xFF1F2736), cardTop = Color(0xFF2B364A), barra = Color(0xFF1C2331),
    campo = Color(0xFF212A3A), campoEnDialogo = Color(0xFF2D384D), formulario = Color(0xFF141924), riel = Color(0xFF364156), tirador = Color(0xFF4A566F), borde = Color(0xFF3A475F), cristal = Color(0xFF151C2A),
    acentoHondo = Color(0xFF14305C), textoSuave = Color(0xFFA5B1CD), iconoTenue = Color(0xFF93A0C0), textoVacio = Color(0xFF8E9BBC),
)

private val CLARO = Paleta(
    clara = true,
    fondo = Color(0xFFF3F6FC), card = Color(0xFFFFFFFF), cardHigh = Color(0xFFFFFFFF), cardTop = Color(0xFFDDE5F2), barra = Color(0xFFFFFFFF),
    campo = Color(0xFFE6ECF6), campoEnDialogo = Color(0xFFE9EEF7), formulario = Color(0xFFF3F6FC), riel = Color(0xFFCDD7E8), tirador = Color(0xFFB4C0D5), borde = Color(0xFFBECADD), cristal = Color(0xFFF3F6FC),
    acento = AZUL, acentoClaro = AZUL, acentoSuave = Color(0xFF0A5BD6), acentoHondo = Color(0xFFDCE9FF), acentoBajo = Color(0xFF0A5BD6), segundo = Color(0xFF007C8F),
    texto = Color(0xFF111827), textoSuave = Color(0xFF56627C), textoVacio = Color(0xFF66728D), textoBoton = Color(0xFF26334D), fuerte = Color(0xFF111827), icono = Color(0xFF3A4761), iconoTenue = Color(0xFF6B7894),
    oro = Color(0xFF8F6200), rojo = Color(0xFFC42B2B), avisoFondo = Color(0xFFFFF0C9), avisoTexto = Color(0xFF634400),
    contenedor = Color(0xFFDCE9FF), sobreAcento = Color.White, sobreContenedor = Color(0xFF06214F),
)

internal fun paletaDe(fondo: Fondo, principal: Color): Paleta {
    val base = when (fondo) { Fondo.Negro -> NEGRO; Fondo.Oscuro -> OSCURO; Fondo.Claro -> CLARO }
    // El azul ARVIKO lleva sus tonos puestos a mano; los demás se calculan.
    if (principal == AZUL) return base
    val a = acentoUsable(principal)
    val bajo = lerp(a, Color.Black, 0.16f)
    if (base.clara) {
        val hondo = lerp(Color.White, a, 0.16f)
        val suave = a.hasta(Color.Black, hondo, 4.6f)
        return base.copy(acento = a, acentoClaro = a, acentoSuave = suave, acentoHondo = hondo, acentoBajo = bajo, segundo = suave, contenedor = hondo, sobreContenedor = lerp(a, Color.Black, 0.65f))
    }
    val hondo = lerp(base.fondo, a, 0.24f)
    val suave = lerp(a, Color.White, 0.42f).hasta(Color.White, hondo, 5.5f)
    return base.copy(
        acento = a, acentoClaro = lerp(a, Color.White, 0.2f), acentoSuave = suave, acentoHondo = hondo, acentoBajo = bajo, segundo = lerp(a, Color.White, 0.62f),
        contenedor = lerp(Color.Black, a, 0.5f), sobreAcento = lerp(a, Color.Black, 0.72f), sobreContenedor = lerp(a, Color.White, 0.85f),
    )
}

internal fun esquemaDe(p: Paleta): ColorScheme = (if (p.clara) lightColorScheme() else darkColorScheme()).copy(
    primary = p.acentoSuave, onPrimary = p.sobreAcento, primaryContainer = p.contenedor, onPrimaryContainer = p.sobreContenedor,
    secondary = p.segundo, onSecondary = if (p.clara) Color.White else Color(0xFF00302C), secondaryContainer = p.acentoBajo, onSecondaryContainer = Color.White,
    tertiary = p.oro, onTertiary = if (p.clara) Color.White else Color(0xFF3A2600),
    background = p.fondo, onBackground = p.texto, surface = p.fondo, onSurface = p.texto, surfaceVariant = p.cardTop, onSurfaceVariant = p.textoSuave, surfaceTint = p.acentoSuave,
    surfaceContainerLowest = p.fondo, surfaceContainerLow = lerp(p.fondo, p.card, 0.6f), surfaceContainer = p.card, surfaceContainerHigh = p.cardHigh, surfaceContainerHighest = p.cardTop,
    outline = p.borde, outlineVariant = p.cardTop,
    error = p.rojo, onError = if (p.clara) Color.White else Color(0xFF3A0000),
    errorContainer = if (p.clara) Color(0xFFFFDAD6) else Color(0xFF4A1620), onErrorContainer = if (p.clara) Color(0xFF410002) else Color(0xFFFFDAD6),
)

/** Android da los colores del fondo desde la 8.1; en la 8.0 no hay de dónde tomarlos. */
val hayColorDeFondo: Boolean get() = Build.VERSION.SDK_INT >= 27

internal fun colorDelFondoDePantalla(context: Context): Color? = runCatching {
    when {
        Build.VERSION.SDK_INT >= 31 -> Color(context.getColor(android.R.color.system_accent1_500))
        Build.VERSION.SDK_INT >= 27 -> WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.let { Color(it.toArgb()) }
        else -> null
    }
}.getOrNull()

val LocalPaleta = staticCompositionLocalOf { NEGRO }

@Composable
internal fun acentoElegido(): Color {
    val deFondo by Settings.acentoDelFondo.collectAsState()
    val visto by Settings.acentoVisto.collectAsState()
    val principal by Settings.colorPrincipal.collectAsState()
    return visto?.takeIf { deFondo }?.let { Color(it) } ?: principal.color
}

@Composable
internal fun paletaElegida(): Paleta {
    val fondo by Settings.fondo.collectAsState()
    val acento = acentoElegido()
    return remember(fondo, acento) { paletaDe(fondo, acento) }
}

val Black: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondo
val Card: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.card
val CardHigh: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.cardHigh
val CardTop: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.cardTop
val Barra: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.barra
val FondoCampo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.campo
val CampoEnDialogo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.campoEnDialogo
val FondoFormulario: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.formulario
val Riel: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.riel
val ArvikoBlue: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.acento
val ArvikoBlueLight: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.acentoClaro
val ArvikoBlueSoft: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.acentoSuave
val AzulHondo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.acentoHondo
val Cyan: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.segundo
val Oro: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.oro
val TextMain: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto
val TextSoft: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoSuave
val TextoVacio: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoVacio
val TextoBoton: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoBoton
/** Blanco sobre oscuro, casi negro sobre claro. Encima del color principal va siempre Color.White. */
val Fuerte: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.fuerte
val IconoClaro: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.icono
val TenueIcono: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.iconoTenue
val RojoAviso: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.rojo
