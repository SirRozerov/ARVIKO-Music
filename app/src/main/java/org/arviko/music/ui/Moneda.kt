package org.arviko.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Cada letra es un cuadro de color; el punto, transparente. */
internal val COLORES_MONEDA = mapOf(
    'A' to 0xFFB8690A, 'B' to 0xFFFFC93C, 'C' to 0xFFFFEFA6, 'D' to 0xFFE8971A, 'E' to 0xFFF7B733, 'F' to 0xFF7E4304,
    'G' to 0xFFEBF0FF, 'H' to 0xFF78C8FF, 'I' to 0xFF0E46AA, 'J' to 0xFF1BFBFD, 'K' to 0xFF2496FF, 'L' to 0xFF1050FF,
    'M' to 0xFF093080, 'N' to 0xFF01020B, 'O' to 0xFFFF8CAA, 'P' to 0xFF105CC8, 'Q' to 0xFFFFFFFF,
)

internal val MONEDA_GRANDE = listOf(
    "............................................",
    "............................................",
    "............................................",
    ".................AABBBBBCCC.................",
    "..............AABBBBBBBBCCCCCC..............",
    "............AABBBBBDDDDDDDDCCCCC............",
    "..........AABBBBDDDEEEEEEEEDDDCCCC..........",
    "........FAABBBDDEEEEEEEEEEEEEEDDCCC.........",
    ".......FAABBBDDEEEEEEEEEEEEEEEEDDCCC........",
    "......FAABBBDEEEEEEEEEEEEEEEEEEEEDCCC.......",
    ".....FAABBBDEEEEEEEEEEEEEEEEEEEEEEDCCC......",
    "....FFAABBDEEEEEEGGGGGGGGGGGGEEEEEEDCC......",
    "....FAABBDDEEEEEGHHHHHHHHHHHHGEEEEEDDCC.....",
    "...FFAABBDEEEEEGEEEEEEEEEEGEEEGEEEEEDCC.....",
    "...FAABBDEEEEEGEEEEEEEEEEIJEEEEGEEEEEDCC....",
    "..FFAABBDEEEEGEEEEEEEEEEIJJJEEEEGEEEEDBB....",
    "..FFAABBDEEEEGEEEEEEEEEIKKKKKEEEGEEEEDBB....",
    "..FAABBDEEEEEGEEEIKKKKKKKHHHHHEEGEEEEEDBB...",
    ".FFAABBDEEEELLLEIKKKKKKKKHHHHHHLLLEEEEDBB...",
    ".FFAABBDEEEELJLMIKKKKKKKKKKKKKKLJLEEEEDBB...",
    ".FFAABBDEEEELJLMIKKKKKKKKKKKKKKLJLEEEEDBB...",
    ".FFAABBCEEEELJLMIKKKNNKKKKNNKKKLJLEEEECBB...",
    ".FFAABBCEEEELJLMIKKKNNKKKKNNKKKLJLEEEECBB...",
    ".FFAABBCEEEELLLMIKKKKKKKKKKKKKKLLLEEEECBB...",
    ".FFAABBCEEEEEEEMIKKOKKKNKKNKKOKEEEEEEECBB...",
    ".FFFAABBCEEEEEEMIKKKKKKKNNKKKKKEEEEEECBB....",
    "..FFAABBCEEEEEEMIKKKKKKKKKKKKKKEEEEEECBB....",
    "..FFAABBCEEEEEEMIPPPPPPPPPPPPPPEEEEEECBB....",
    "..FFFAABBCEEEEEMMIPPPPPPPPPPPPEEEEEECBB.....",
    "...FFAABBCCEEEEEMMMMMMMMMMMMIIEEEEECCBB.....",
    "...FFFAABBCEEEEEEEMMIMMEMMEMMIEEEEECBB......",
    "....FFAABBBCEEEEEEMMEEEEEEEMMEEEEECBBB......",
    "....FFFAABDDCEEEEEEEEEEEEEEEEEEEECBBB.......",
    ".....FFFAADDDCCEEEEEEEEEEEEEEEECCBBB........",
    "......FFFAADDDCCEEEEEEEEEEEEEECCBBB.........",
    ".......FFFAADDDDCCCEEEEEEEECCCBBBB..........",
    "........FFFFAADDDDDCCCCCCCCDDDDB............",
    "..........FFFFAADDDDDDDDDDDDDD..............",
    "............FFFFFAADDDDDDDD.................",
    "...............FFFFFFFFF....................",
    "............................................",
    "............................................",
    "............................................",
    "............................................",
)

internal val MONEDA_PEQUENA = listOf(
    ".................",
    "....ABBBBBCCC....",
    "...ABBQQQQQQCC...",
    "..ABBQEEEEEEQCC..",
    ".FABQEEEEEJEEQC..",
    ".ABBLKKKKHHHHLCC.",
    "FABELKNKKKKNKLEC.",
    "FABELKNKKKKNKLEB.",
    "FABELKKKNNKKKLEB.",
    "FABBEKKKKKKKKEBB.",
    "FFABEPPPPPPPPEB..",
    ".FABBEEEEEEEEBB..",
    ".FFABBEEEEEEBB...",
    "..FFABBBBBBBB....",
    "...FFFFFFFF......",
    ".................",
    ".................",
)

private fun gris(c: Color): Color { val v = 0.16f + 0.62f * (0.299f * c.red + 0.587f * c.green + 0.114f * c.blue); return Color(v, v, (v * 1.05f).coerceAtMost(1f)) }

private fun acunar(filas: List<String>, enPausa: Boolean): ImageBitmap {
    val n = filas.size
    val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    filas.forEachIndexed { y, fila -> fila.forEachIndexed { x, l ->
        COLORES_MONEDA[l]?.let { v -> val c = Color(v).let { if (enPausa) gris(it) else it }; b.setPixel(x, y, android.graphics.Color.rgb((c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt())) }
    } }
    return b.asImageBitmap()
}

private val hechas = HashMap<Pair<Boolean, Boolean>, ImageBitmap>()
private fun moneda(grande: Boolean, enPausa: Boolean) = hechas.getOrPut(grande to enPausa) { acunar(if (grande) MONEDA_GRANDE else MONEDA_PEQUENA, enPausa) }

/** Píxeles de pantalla por cuadro. Siempre un número entero: con medidas a medias unos cuadros salen más anchos que otros. */
internal fun pixelesPorCuadro(ladoPx: Float, cuadros: Int): Int {
    val justo = ladoPx / cuadros
    val cerca = justo.roundToInt()
    return (if (cerca > justo * 1.2f) justo.toInt() else cerca).coerceAtLeast(1)
}

/** La moneda de ARVIKO. En gris cuando no se están ganando. Mide lo más parecido a [lado] que deja los cuadros iguales. */
@Composable
fun Moneda(lado: Dp, modifier: Modifier = Modifier, enPausa: Boolean = false) {
    val dibujo = moneda(lado >= 40.dp, enPausa)
    val densidad = LocalDensity.current
    val px = with(densidad) { pixelesPorCuadro(lado.toPx(), dibujo.width) * dibujo.width }
    Canvas(modifier.size(with(densidad) { px.toDp() })) { drawImage(dibujo, dstSize = IntSize(px, px), filterQuality = FilterQuality.None) }
}
