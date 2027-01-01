package org.arviko.music.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.arviko.music.data.Accesorio
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Baile
import org.arviko.music.data.Sitio

/**
 * Un dibujo sobre el cuerpo, en su misma rejilla de 32×32; se mueve con él.
 * [suelto]: se balancea un poco tarde, como un sombrero. [encima]: tapa los audífonos. [atras]: va por detrás del cuerpo.
 */
internal class Prenda(
    val x: Int, val y: Int, val filas: List<String>, val colores: Map<Char, Color>, val sitio: Sitio = Sitio.Cara,
    val suelto: Boolean = false, val sinPico: Boolean = false, val encima: Boolean = false, val atras: Boolean = false,
) {
    /** Tiras del mismo color ya juntas, de cuatro en cuatro números: x, y, ancho y color. */
    val tiras: IntArray = filas.flatMapIndexed { j, fila ->
        val r = ArrayList<Int>(); var i = 0
        while (i < fila.length) {
            var w = 1
            while (i + w < fila.length && fila[i + w] == fila[i]) w++
            colores[fila[i]]?.let { r += listOf(x + i, y + j, w, it.toArgb()) }
            i += w
        }
        r
    }.toIntArray()
}

/**
 * Cómo se viste ARVIKO con cada aspecto. [colores] cambia los suyos de siempre.
 * [audifonosPegados]: la diadema se apoya en la cabeza y casi no se mueve, salvo que la persona le ponga otra cosa en la cabeza.
 */
internal class Traje(
    val colores: Map<Color, Color> = emptyMap(), val copaLuz: Color? = null, val sinPico: Boolean = false, val sinAudifonos: Boolean = false,
    val prendas: List<Prenda> = emptyList(), val lapiz: Boolean = false, val audifonosPegados: Boolean = false,
)

private fun c(v: Long) = Color(v)

private fun colores(cuerpo: Long, sombra: Long, luz: Long, pico: Long, lado: Long, lado2: Long, aro: Long, copa: Long, mejilla: Long, ojo: Long) = mapOf(
    CUERPO to c(cuerpo), SOMBRA to c(sombra), LUZ to c(luz), PICO to c(pico), LADO_M to c(lado), LADO2 to c(lado2), BLANCO_M to c(aro), COPA to c(copa), MEJ to c(mejilla), OJO to c(ojo),
)

private val GAFAS = Prenda(10, 13, listOf("kkkkkkkkkkkkkk", " kwkkk  kwkkk ", " kkkkk  kkkkk ", "  kkk    kkk  "), mapOf('k' to c(0xFF16101F), 'w' to Color.White))
private val CORONA = Prenda(9, 3, listOf(" g    r     g", " gg  ggg   gg", " ggg ggg  ggg", " gggggggggggg", " ghgghgghgghg", " gggggggggggg", " dddddddddddd"), mapOf('g' to c(0xFFFFD65C), 'h' to c(0xFFE0354F), 'r' to c(0xFFE0354F), 'd' to c(0xFFB9791A)), Sitio.Cabeza, sinPico = true)
private val ANTIFAZ = Prenda(9, 13, listOf("rrrrrrrrrrrrrr", "rrwwkrrrrwwkrr", "rrwwkrrrrwwkrr", " rrrrrr rrrrr "), mapOf('r' to c(0xFFE3262E), 'w' to Color.White, 'k' to c(0xFF101010)))
private val OREJAS = Prenda(9, 4, listOf(" r          r ", "rrr        rrr", "rkrr      rrkr", "rkkrr    rrkkr", "rkkrr    rrkkr", "rkkrr    rrkkr", "rrrr      rrrr"), mapOf('r' to c(0xFFFFB3D1), 'k' to c(0xFFFF5C97)), Sitio.Cabeza, sinPico = true)

private val ALAS = Prenda(0, 8, listOf(" ww                           ww ", "wwww                         wwww", "wwwww                       wwwww", "wwwww                       wwwww", " wwww                       wwww ", "  www                       www  "), mapOf('w' to Color.White), Sitio.Cuerpo, atras = true)
private val CLAVELES = Prenda(7, 7, listOf("  r  y  r  y  r  ", " ryrywyryrywyryr ", "  rggyggrggyggr  "), mapOf('r' to c(0xFFFF5D8F), 'y' to c(0xFFFFC93C), 'w' to Color.White, 'g' to c(0xFF3E9B5B)), Sitio.Cabeza)
private val PLUMAS = Prenda(7, 1, listOf("  y   r   y   r   ", " yty rtr yty rtr  ", " yyy rrr yyy rrr  ", "  yy  rr yy  rr   ", "   y  rr yy  r    ", "   yy rr yy rr    ", "  tttttttttttttt  ", " tyttyttyttyttytt  ", "  tttttttttttttt  "), mapOf('y' to c(0xFFFFD23F), 'r' to c(0xFFFF5A36), 't' to c(0xFF19C6C0)), Sitio.Cabeza, suelto = true, sinPico = true)
private val SOMBRERO_DE_BRUJA = Prenda(4, -3, listOf("               nn     ", "             nnnn     ", "            nnnn      ", "           nnnnn      ", "          nnnnnnn     ", "         nnnnnnnn     ", "         nnnnnnnnn    ", "        nnnnnnnnnn    ", "        ooooyyoooo    ", "        oooyooyooo    ", "        ooooyyoooo    ", "  nnnnnnnnnnnnnnnnnnn ", " nnnnnnnnnnnnnnnnnnnnn"), mapOf('n' to c(0xFF5B3590), 'o' to c(0xFFFF7A1A), 'y' to c(0xFFFFE27A)), Sitio.Cabeza, suelto = true, sinPico = true)
private val GORRO_NAVIDAD = Prenda(8, 2, listOf("       ww        ", "      wwww       ", "    rrrrrrrr     ", "   rrwrrwrrwrr   ", "  rwrrwrrwrrwrr  ", "  rrrrrrrrrrrrr  ", " wwwwwwwwwwwwwww ", " eweweweweweweww "), mapOf('r' to c(0xFFD7263D), 'w' to Color.White, 'e' to c(0xFFD8E6F5)), Sitio.Cabeza, suelto = true, sinPico = true)
private val BUFANDA_NAVIDAD = Prenda(7, 20, listOf(" rrrrrrrrrrrrrrrr", " rrwwrrrwwrrrwwrr", "           rrr   ", "           rrr   ", "           www   "), mapOf('r' to c(0xFFD7263D), 'w' to Color.White), Sitio.Cuerpo)
private val GORRO_DE_FIESTA = Prenda(8, -1, listOf("          p     ", "         ppp    ", "          c     ", "         ccc    ", "         ggg    ", "        ccccc   ", "        ggggg   ", "       ccccccc  ", "       ggggggg  ", "      ccccccccc ", "     pp pp pp pp"), mapOf('p' to c(0xFFFFD27A), 'c' to c(0xFFFF5F8A), 'g' to c(0xFFFFE9B0)), Sitio.Cabeza, suelto = true, sinPico = true)

private val TRAJES: Map<Aspecto, Traje> = mapOf(
    Aspecto.Enamorados to Traje(colores(0xFFFF5E7B, 0xFFC81F47, 0xFFFFB3C0, 0xFFFFE0B0, 0xFF94102F, 0xFF5E0820, 0xFFFFF1EC, 0xFFFF2E57, 0xFFFFD0D8, 0xFF2A0410), c(0xFFFFE3E0), prendas = listOf(ALAS)),
    Aspecto.ParaMama to Traje(prendas = listOf(CLAVELES)),
    Aspecto.Carnaval to Traje(prendas = listOf(PLUMAS)),
    Aspecto.Brujas to Traje(prendas = listOf(SOMBRERO_DE_BRUJA)),
    Aspecto.Navidad to Traje(prendas = listOf(GORRO_NAVIDAD, BUFANDA_NAVIDAD)),
    Aspecto.Medianoche to Traje(prendas = listOf(GORRO_DE_FIESTA)),
    Aspecto.Neon to Traje(mapOf(CUERPO to c(0xFFFF4FBD), SOMBRA to c(0xFFB3128A), LUZ to c(0xFFFFB0E4), LADO_M to c(0xFF7A0E78), LADO2 to c(0xFF4A0A55), PICO to c(0xFF12E6FF), COPA to c(0xFF0E7FC4)), c(0xFF12E6FF)),
    Aspecto.Tribal to Traje(colores(0xFFF3EBDD, 0xFFC9BBA3, 0xFFFFFFFF, 0xFFFF5A1F, 0xFF8C7E68, 0xFF4E4537, 0xFFFF5A1F, 0xFFFF5A1F, 0xFFFF5A1F, 0xFF0A0808), c(0xFFFFD0B8)),
    Aspecto.Gatito to Traje(colores(0xFFFFB3D1, 0xFFF07FAE, 0xFFFFE0EC, 0xFFFF5C97, 0xFFD9588E, 0xFFB03A70, 0xFFFFFFFF, 0xFFFF5C97, 0xFFFF5C97, 0xFF4A1230), c(0xFFFFE0EC), sinPico = true, prendas = listOf(OREJAS), audifonosPegados = true),
    Aspecto.Malecon to Traje(prendas = listOf(GAFAS)),
    Aspecto.Consola to Traje(colores(0xFF8BAC0F, 0xFF5C7F0F, 0xFFB7D02A, 0xFFD6E86A, 0xFF306230, 0xFF0F380F, 0xFF0F380F, 0xFF306230, 0xFF306230, 0xFF0F380F), c(0xFFB7D02A)),
    Aspecto.Selva to Traje(colores(0xFF4FBF5B, 0xFF2B8A44, 0xFFA6E88B, 0xFFE6F56A, 0xFF1D6B39, 0xFF0F4727, 0xFFF1F7D8, 0xFFE8B33C, 0xFFFF9E7A, 0xFF06200F), c(0xFFFFF1B8)),
    Aspecto.OroNegro to Traje(colores(0xFFF6BE3B, 0xFFB9791A, 0xFFFFE9A0, 0xFFFFF4CC, 0xFF8F5A10, 0xFF5E3907, 0xFFFFE9A0, 0xFFC98A1E, 0xFFFF9E5E, 0xFF2B1802), sinPico = true, sinAudifonos = true, prendas = listOf(CORONA)),
    Aspecto.Cuaderno to Traje(lapiz = true),
    Aspecto.Comic to Traje(sinAudifonos = true, prendas = listOf(ANTIFAZ)),
)

/** Casete, Vinilo y Espacio lo dejan con su azul de siempre. */
internal fun trajeDe(a: Aspecto?): Traje? = a?.let(TRAJES::get)

internal val PRENDAS: Map<Accesorio, Prenda> = mapOf(
    Accesorio.Gorra to Prenda(8, 4, listOf("     rrrrrr     ", "   rrRrrwwwrr   ", "  rRrrrrwrwrrr  ", " rRrrrrrwrrrrrr ", " rrrrrwwwrrrrrr ", " rrrrrrrrrrrrrr ", " ddddddddddddddrrrrr", "                dddd"), mapOf('r' to c(0xFFE8384F), 'R' to c(0xFFFF7A88), 'd' to c(0xFFA81E33), 'w' to c(0xFFFFFFFF)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true),
    Accesorio.Guajiro to Prenda(3, 2, listOf("        aaaaaaaaa         ", "       abababababa        ", "       aaaaaaaaaaa        ", "       ababababaaa        ", "       ttttttttttt        ", "       ttttttttttt        ", "  aaaaaaaaaaaaaaaaaaaaa   ", " abababababababababababa  ", "  ccccccccccccccccccccc   "), mapOf('a' to c(0xFFF3D68A), 'b' to c(0xFFD9B25A), 't' to c(0xFF1C4FB8), 'c' to c(0xFFB58B3A)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true),
    Accesorio.Lana to Prenda(8, 2, listOf("      wwww      ", "     wwwwww     ", "      wwww      ", "    bbybbybb    ", "   bbyybbyybb   ", "  bbybbyybbybb  ", "  bbbbbbbbbbbb  ", " yyyyyyyyyyyyyy ", " yYyYyYyYyYyYyY "), mapOf('b' to c(0xFF1FA58B), 'y' to c(0xFFFFE27A), 'Y' to c(0xFFE9BE45), 'w' to c(0xFFFFFFFF)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true),
    Accesorio.Copa to Prenda(7, 1, listOf("     nnnnnnnnnn     ", "     nmnnnnnnnn     ", "     nmnnnnnnnn     ", "     nmnnnnnnnn     ", "     nmnnnnnnnn     ", "     cccccccccc     ", "     cccccccccc     ", "     nnnnnnnnnn     ", "  nnnnnnnnnnnnnnnn  ", "  kkkkkkkkkkkkkkkk  "), mapOf('n' to c(0xFF2A3358), 'm' to c(0xFF5B6AA6), 'c' to c(0xFF1BD8F0), 'k' to c(0xFF161C36)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true),
    Accesorio.Flor to Prenda(16, 5, listOf("  p p  ", " pPpPp ", "pPpyyPp", " pyyyp ", "pPyyPpp", " ppPpPg", "  p pgg"), mapOf('p' to c(0xFFFF6FA3), 'P' to c(0xFFFFB3CD), 'y' to c(0xFFFFD23F), 'g' to c(0xFF3FAE5A)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true),
    Accesorio.Redondas to Prenda(9, 12, listOf("  oooo  oooo  ", " o   oooo   o ", "oo   o  o   oo", "oo   o  o   oo", " o   o  o   o ", "  ooo    ooo  "), mapOf('o' to c(0xFFFFC94D)), Sitio.Cara),
    Accesorio.TresD to Prenda(8, 12, listOf(" wwwwwwwwwwwwwww", " wrrrrwwwwbbbbw ", " wrRrrwwwwbBbbw ", " wrrrrw  wbbbbw ", " wwwwww  wwwwww "), mapOf('w' to c(0xFFF4F7FF), 'r' to c(0xFFE8384F), 'R' to c(0xFFFF9AA6), 'b' to c(0xFF18B6E8), 'B' to c(0xFFA6ECFF)), Sitio.Cara),
    Accesorio.Corazones to Prenda(9, 12, listOf(" pp pp  pp pp ", " pPppppppPppp ", " ppppp  ppppp ", "  ppp    ppp  ", "   p      p   "), mapOf('p' to c(0xFFFF3D74), 'P' to c(0xFFFFFFFF)), Sitio.Cara),
    Accesorio.Pajarita to Prenda(11, 19, listOf("rr      rr", "rRrr  rrRr", "rrRrddrRrr", "rRrr  rrRr", "rr      rr"), mapOf('r' to c(0xFFE8384F), 'R' to c(0xFFFF8A96), 'd' to c(0xFFA81E33)), Sitio.Cuerpo),
    Accesorio.Bufanda to Prenda(7, 19, listOf(" gggggggggggggggg", " gwwgggwwgggwwggg", "           ggg   ", "           wgw   ", "           ggg   ", "           w w   "), mapOf('g' to c(0xFFF2A02B), 'w' to c(0xFFFFFFFF)), Sitio.Cuerpo),
    Accesorio.Cadena to Prenda(10, 18, listOf("y           ", "yo        oy", "  yo    oy  ", "    yooy    ", "    YYYY    ", "    YooY    ", "    YYYY    "), mapOf('y' to c(0xFFFFD65C), 'o' to c(0xFFC98A1B), 'Y' to c(0xFFFFE99A)), Sitio.Cuerpo),
    Accesorio.Capa to Prenda(0, 9, listOf("      rrrr            rrrr      ", "     rrrrrr          rrrrrr     ", "    rrrrrrrrrrrrrrrrrrrrrrrr    ", "   rrrrrrrrrrrrrrrrrrrrrrrrrr   ", "   rrrrrrrrrrrrrrrrrrrrrrrrrr   ", "  rrrrrrrrrrrrrrrrrrrrrrrrrrrr  ", "  rrRrrrrrrrrrrrrrrrrrrrrrRrrr  ", "  rrRrrrrrrrrrrrrrrrrrrrrrRrrr  ", " rrRRrrrrrrrrrrrrrrrrrrrrrRRrrr ", " rrRrrrrrrrrrrrrrrrrrrrrrrrRrrr ", " rrRrrrrrrrrrrrrrrrrrrrrrrrRrrr ", "rrRRrrrrRrrrrrRrrrrrRrrrrrRRrrrr", "rrRrrrrRRrrrrRRrrrrRRrrrrrrRrrrr", "rrR rrrRR rrrRR rrrRR rrrr Rrrr ", " r   rr    rr    rr    rr   rr  "), mapOf('r' to c(0xFFD9264A), 'R' to c(0xFF96142F)), Sitio.Cuerpo, atras = true),
)

private val LENTES = Prenda(9, 12, listOf("kkkkkkkkkkkkkk", " kwkkk  kwkkk ", " kkkkk  kkkkk ", "  kkk    kkk  "), mapOf('k' to c(0xFF0B0F1E), 'w' to c(0xFF8FB4FF)), Sitio.Cara)
private val PELO_ROJO = Prenda(7, 1, listOf("   r     r       ", "  rr  r  rr  r  ", "  rr rr  rr  rr ", " rrr rrr rrr rr ", " rr  rr rr rr  r", "rrr rrrrrrrrr rr", " rrrrrrrrrrrrrr ", "  rRrrRrrRrrRr  "), mapOf('r' to c(0xFFE8384F), 'R' to c(0xFFA81E33)), Sitio.Cabeza, suelto = true, sinPico = true, encima = true)

/** Lo que se pone para cada baile, si en ese sitio no lleva ya algo de la persona o del aspecto. */
internal val ROPA_DE_BAILE: Array<Array<Prenda>> = Array(Baile.entries.size) {
    when (Baile.entries[it]) {
        Baile.Rap -> arrayOf(PRENDAS.getValue(Accesorio.Gorra), PRENDAS.getValue(Accesorio.Cadena))
        Baile.Reggaeton -> arrayOf(LENTES, PRENDAS.getValue(Accesorio.Cadena))
        Baile.Rock -> arrayOf(PELO_ROJO)
        Baile.Salsa -> arrayOf(PRENDAS.getValue(Accesorio.Guajiro))
        Baile.Normal, Baile.Electronica, Baile.Balada -> emptyArray()
    }
}
/** Lo que llevan los dos del coro del rap. */
internal val ROPA_DEL_CORO = arrayOf(PRENDAS.getValue(Accesorio.Lana), LENTES)
