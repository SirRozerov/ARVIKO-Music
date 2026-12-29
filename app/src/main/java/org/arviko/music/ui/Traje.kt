package org.arviko.music.ui

import androidx.compose.ui.graphics.Color
import org.arviko.music.data.Aspecto

/** Un dibujo por encima del cuerpo, en la misma rejilla de 32×32; se mueve con él. */
internal class Prenda(val x: Int, val y: Int, val filas: List<String>, val colores: Map<Char, Color>)

/** Cómo se viste ARVIKO con cada aspecto. [colores] cambia los suyos de siempre. */
internal class Traje(
    val colores: Map<Color, Color> = emptyMap(), val copaLuz: Color? = null, val sinPico: Boolean = false, val sinAudifonos: Boolean = false,
    val prenda: Prenda? = null, val lapiz: Boolean = false,
)

private fun c(v: Long) = Color(v)

private fun colores(cuerpo: Long, sombra: Long, luz: Long, pico: Long, lado: Long, lado2: Long, aro: Long, copa: Long, mejilla: Long, ojo: Long) = mapOf(
    CUERPO to c(cuerpo), SOMBRA to c(sombra), LUZ to c(luz), PICO to c(pico), LADO_M to c(lado), LADO2 to c(lado2), BLANCO_M to c(aro), COPA to c(copa), MEJ to c(mejilla), OJO to c(ojo),
)

private val GAFAS = Prenda(10, 13, listOf("kkkkkkkkkkkkkk", " kwkkk  kwkkk ", " kkkkk  kkkkk ", "  kkk    kkk  "), mapOf('k' to c(0xFF16101F), 'w' to Color.White))
private val CORONA = Prenda(9, 3, listOf(" g    r     g", " gg  ggg   gg", " ggg ggg  ggg", " gggggggggggg", " ghgghgghgghg", " gggggggggggg", " dddddddddddd"), mapOf('g' to c(0xFFFFD65C), 'h' to c(0xFFE0354F), 'r' to c(0xFFE0354F), 'd' to c(0xFFB9791A)))
private val ANTIFAZ = Prenda(9, 13, listOf("rrrrrrrrrrrrrr", "rrwwkrrrrwwkrr", "rrwwkrrrrwwkrr", " rrrrrr rrrrr "), mapOf('r' to c(0xFFE3262E), 'w' to Color.White, 'k' to c(0xFF101010)))
private val OREJAS = Prenda(8, 0, listOf("  r         r   ", " rrr       rrr  ", " rkrr     rrkr  ", "rrkkrr   rrkkrr ", "                ", "                ", " rrrrrrrrrrrrr  ", "rrrrrrrrrrrrrrr ", "rrrrrrrrrrrrrrr ", "rrrrrrrrrrrrrrr "), mapOf('r' to c(0xFFFFB3D1), 'k' to c(0xFFFF5C97)))

private val TRAJES: Map<Aspecto, Traje> = mapOf(
    Aspecto.Neon to Traje(mapOf(CUERPO to c(0xFFFF4FBD), SOMBRA to c(0xFFB3128A), LUZ to c(0xFFFFB0E4), LADO_M to c(0xFF7A0E78), LADO2 to c(0xFF4A0A55), PICO to c(0xFF12E6FF), COPA to c(0xFF0E7FC4)), c(0xFF12E6FF)),
    Aspecto.Tribal to Traje(colores(0xFFF3EBDD, 0xFFC9BBA3, 0xFFFFFFFF, 0xFFFF5A1F, 0xFF8C7E68, 0xFF4E4537, 0xFFFF5A1F, 0xFFFF5A1F, 0xFFFF5A1F, 0xFF0A0808), c(0xFFFFD0B8)),
    Aspecto.Gatito to Traje(colores(0xFFFFB3D1, 0xFFF07FAE, 0xFFFFE0EC, 0xFFFF5C97, 0xFFD9588E, 0xFFB03A70, 0xFFFFFFFF, 0xFFFF5C97, 0xFFFF5C97, 0xFF4A1230), c(0xFFFFE0EC), sinPico = true, prenda = OREJAS),
    Aspecto.Malecon to Traje(prenda = GAFAS),
    Aspecto.Consola to Traje(colores(0xFF8BAC0F, 0xFF5C7F0F, 0xFFB7D02A, 0xFFD6E86A, 0xFF306230, 0xFF0F380F, 0xFF0F380F, 0xFF306230, 0xFF306230, 0xFF0F380F), c(0xFFB7D02A)),
    Aspecto.Selva to Traje(colores(0xFF4FBF5B, 0xFF2B8A44, 0xFFA6E88B, 0xFFE6F56A, 0xFF1D6B39, 0xFF0F4727, 0xFFF1F7D8, 0xFFE8B33C, 0xFFFF9E7A, 0xFF06200F), c(0xFFFFF1B8)),
    Aspecto.OroNegro to Traje(colores(0xFFF6BE3B, 0xFFB9791A, 0xFFFFE9A0, 0xFFFFF4CC, 0xFF8F5A10, 0xFF5E3907, 0xFFFFE9A0, 0xFFC98A1E, 0xFFFF9E5E, 0xFF2B1802), sinPico = true, sinAudifonos = true, prenda = CORONA),
    Aspecto.Cuaderno to Traje(lapiz = true),
    Aspecto.Comic to Traje(sinAudifonos = true, prenda = ANTIFAZ),
)

/** Casete, Vinilo y Espacio lo dejan con su azul de siempre. */
internal fun trajeDe(a: Aspecto?): Traje? = a?.let(TRAJES::get)
