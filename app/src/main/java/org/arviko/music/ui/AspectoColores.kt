package org.arviko.music.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import org.arviko.music.R
import org.arviko.music.data.Aspecto

/** Lo que un aspecto pone a mano; el resto de tonos sale de aquí y se corrige hasta que se lea. */
internal class Diseno(
    val fondo: Long, val card: Long, val texto: Long, val suave: Long, val acento: Long, val sobre: Long, val segundo: Long, val riel: Long, val barra: Long,
    val letra: Int, val claro: Boolean = false, val escala: Float = 1f, val todoConLetra: Boolean = false,
    val cardAlta: Long? = null, val cardTope: Long? = null, val elegida: Long? = null, val negrita: Boolean = false,
)

internal val Aspecto.diseno: Diseno get() = when (this) {
    Aspecto.Neon -> Diseno(0xFF0A0418, 0xFF200B3B, 0xFFFBEFFF, 0xFFB79BDB, 0xFFFF1FA8, 0xFFFFFFFF, 0xFF12E6FF, 0xFF4A2A73, 0xFF1B0A38, R.font.titulo_neon)
    Aspecto.Tribal -> Diseno(0xFF080606, 0xFF171211, 0xFFF6EDE0, 0xFFA89A8A, 0xFFFF5A1F, 0xFF140500, 0xFFFF5A1F, 0xFF3A2D26, 0xFF1C1513, R.font.titulo_tribal, escala = 1.05f)
    Aspecto.Gatito -> Diseno(0xFFFFE4EF, 0xFFFFFFFF, 0xFF5A1D3C, 0xFFA85F84, 0xFFEB4A8B, 0xFFFFFFFF, 0xFFEB4A8B, 0xFFF6B9D2, 0xFFFFFFFF, R.font.titulo_gatito, claro = true, cardAlta = 0xFFFFF1F7, cardTope = 0xFFFFDCE9, elegida = 0xFFFFD6E6)
    Aspecto.Malecon -> Diseno(0xFF241046, 0xFF2C104A, 0xFFFFF4E3, 0xFFF0BFB6, 0xFFFF8A3C, 0xFF2A0B2E, 0xFFFFD36B, 0xFF8A4A72, 0xFF3A1552, R.font.titulo_malecon, escala = 1.05f)
    Aspecto.Consola -> Diseno(0xFF9BBC0F, 0xFF8FB00F, 0xFF0F380F, 0xFF306230, 0xFF0F380F, 0xFFB7D02A, 0xFF0F380F, 0xFF6F8F12, 0xFF8FB00F, R.font.titulo_consola, claro = true, escala = 1.2f, todoConLetra = true, cardAlta = 0xFFA5C51C, cardTope = 0xFFB0CD3A, elegida = 0xFFC3DB5A)
    Aspecto.Casete -> Diseno(0xFF2A1D18, 0xFF3A2A22, 0xFFFBEBCB, 0xFFC9AE8B, 0xFFF2A02B, 0xFF2A1408, 0xFFF2A02B, 0xFF5D4637, 0xFF46332A, R.font.titulo_casete)
    Aspecto.Vinilo -> Diseno(0xFF23140C, 0xFF2A170D, 0xFFF8E9D2, 0xFFCBAA85, 0xFFE2B25B, 0xFF2B1608, 0xFFE2B25B, 0xFF6A4A30, 0xFF3A2214, R.font.titulo_vinilo)
    Aspecto.Espacio -> Diseno(0xFF070B26, 0xFF131A47, 0xFFEEF2FF, 0xFF9EABDF, 0xFFFF8A3C, 0xFF1E0A00, 0xFF8FD6FF, 0xFF36407F, 0xFF141B4A, R.font.titulo_espacio)
    Aspecto.Selva -> Diseno(0xFF0B2E1C, 0xFF0A2B1A, 0xFFF1F9E4, 0xFFA5CDA0, 0xFFF6C445, 0xFF1D2A06, 0xFF8ED45A, 0xFF2B6A43, 0xFF13452B, R.font.titulo_selva, escala = 1.05f)
    Aspecto.OroNegro -> Diseno(0xFF090806, 0xFF15120C, 0xFFFBEFD2, 0xFFB39B6B, 0xFFE3B04B, 0xFF1C1203, 0xFFE3B04B, 0xFF43371F, 0xFF1C1810, R.font.titulo_oro, escala = 0.95f)
    Aspecto.Cuaderno -> Diseno(0xFFFBFAF3, 0xFFFFFFFF, 0xFF1D2F78, 0xFF6374AE, 0xFF1B3FA8, 0xFFFFFFFF, 0xFFD8324A, 0xFFB9C6EA, 0xFFFFF7B8, R.font.titulo_cuaderno, claro = true, escala = 1.1f, todoConLetra = true, cardAlta = 0xFFF1F4FC, cardTope = 0xFFE1E9F8, elegida = 0xFFFFF08A)
    Aspecto.Enamorados -> Diseno(0xFF4A0718, 0xFF680E26, 0xFFFFF1EC, 0xFFF0AEB4, 0xFFFF4D6D, 0xFFFFFFFF, 0xFFFFC98A, 0xFF8A2A42, 0xFF6A0F28, R.font.titulo_enamorados, escala = 1.3f)
    Aspecto.ParaMama -> Diseno(0xFFFFF6EA, 0xFFFFFFFF, 0xFF4B2A35, 0xFF94707A, 0xFFD8456B, 0xFFFFFFFF, 0xFFD8456B, 0xFFE9CFC6, 0xFFFFFFFF, R.font.titulo_mama, claro = true, escala = 1.05f, cardAlta = 0xFFFFF0E6, cardTope = 0xFFFBE2DA, elegida = 0xFFFFDCE2)
    Aspecto.Carnaval -> Diseno(0xFF04263B, 0xFF042E46, 0xFFFFF8E3, 0xFF9CD0D6, 0xFFFF5A36, 0xFFFFFFFF, 0xFFFFD23F, 0xFF1F5A70, 0xFF0A3D55, R.font.titulo_carnaval)
    Aspecto.Brujas -> Diseno(0xFF160A1E, 0xFF22112D, 0xFFF6EEDF, 0xFFB79FC4, 0xFFFF7A1A, 0xFF1E0A00, 0xFF7BE04A, 0xFF47305A, 0xFF26132F, R.font.titulo_brujas, escala = 1.05f)
    Aspecto.Navidad -> Diseno(0xFF062A20, 0xFF083428, 0xFFFFF8EC, 0xFFA7CDB9, 0xFFE8384F, 0xFFFFFFFF, 0xFFFFD98A, 0xFF1F5A47, 0xFF0E4334, R.font.titulo_navidad, escala = 1.08f)
    Aspecto.Medianoche -> Diseno(0xFF060B24, 0xFF0E173F, 0xFFFFF6DF, 0xFFA9B4DE, 0xFFF6C65B, 0xFF1C1203, 0xFFF6C65B, 0xFF33406F, 0xFF111B45, R.font.titulo_medianoche, escala = 1.05f, negrita = true)
    Aspecto.Comic -> Diseno(0xFFFFD21F, 0xFFFFFFFF, 0xFF111111, 0xFF5B5130, 0xFFE3262E, 0xFFFFFFFF, 0xFF0A6CFF, 0xFFE9C98A, 0xFFFFFFFF, R.font.titulo_comic, claro = true, escala = 1.05f, cardAlta = 0xFFFFF7D6, cardTope = 0xFFFFE993, elegida = 0xFFCFE3FF)
}

internal fun paletaDe(a: Aspecto): Paleta {
    val d = a.diseno
    val fondo = Color(d.fondo); val card = Color(d.card); val texto = Color(d.texto); val sobre = Color(d.sobre)
    val alta = d.cardAlta?.let { Color(it) } ?: lerp(card, texto, 0.06f)
    val tope = d.cardTope?.let { Color(it) } ?: lerp(card, texto, 0.13f)
    val elegida = d.elegida?.let { Color(it) } ?: lerp(card, Color(d.acento), 0.2f)
    val debajo = listOf(fondo, card, alta, tope, elegida, Color(d.barra))
    fun seLee(c: Color, minimo: Float) = debajo.fold(c) { hecho, f -> hecho.legibleSobre(f, minimo) }
    val acento = Color(d.acento).legibleSobre(sobre, 4.5f)
    val suave = seLee(Color(d.suave), 4.6f)
    val oro = seLee(Color(0xFFFFC850), 3.2f)
    val avisoFondo = lerp(card, Color(0xFFFFC850), if (d.claro) 0.35f else 0.18f)
    return Paleta(
        fondo = fondo, card = card, cardHigh = alta, cardTop = tope, barra = Color(d.barra),
        campo = alta, campoEnDialogo = tope, formulario = fondo, riel = Color(d.riel), tirador = Color(d.riel), borde = Color(d.riel), cristal = card,
        acento = acento, acentoClaro = seLee(Color(if (d.claro) d.acento else d.segundo), 3.2f), acentoSuave = seLee(Color(if (d.claro) d.acento else d.segundo), 4.6f),
        acentoHondo = elegida, acentoBajo = lerp(acento, if (contraste(sobre, Color.White) < contraste(sobre, Color.Black)) Color.Black else Color.White, 0.12f), segundo = seLee(Color(d.segundo), 3.2f),
        texto = texto, textoSuave = suave, textoVacio = suave, textoBoton = texto, fuerte = texto, icono = texto, iconoTenue = suave,
        oro = oro, rojo = seLee(if (d.claro) Color(0xFFC62828) else Color(0xFFFF8A8A), 4.6f), avisoFondo = avisoFondo, avisoTexto = texto.legibleSobre(avisoFondo, 4.6f),
        contenedor = elegida, sobreAcento = fondo, sobreContenedor = texto,
        claro = d.claro, sobreBoton = sobre.legibleSobre(acento, 4.5f), aspecto = a,
    )
}

/** En el reproductor el dibujo de fondo va más vivo, así que lo secundario se acerca al color del texto principal. */
internal fun Paleta.paraReproductor(): Paleta = if (aspecto == null) this else copy(textoSuave = lerp(textoSuave, texto, 0.75f), iconoTenue = lerp(iconoTenue, texto, 0.75f))

private fun hoja(a: Int, b: Int) = RoundedCornerShape(a.dp, b.dp, a.dp, b.dp)

internal fun formaDeFila(a: Aspecto?): Shape = when (a) {
    null, Aspecto.Neon -> RoundedCornerShape(12.dp)
    Aspecto.Tribal -> CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
    Aspecto.Gatito -> RoundedCornerShape(22.dp)
    Aspecto.Malecon, Aspecto.Enamorados, Aspecto.ParaMama -> RoundedCornerShape(16.dp)
    Aspecto.Carnaval, Aspecto.Navidad, Aspecto.Medianoche -> RoundedCornerShape(14.dp)
    Aspecto.Brujas -> RoundedCornerShape(12.dp)
    Aspecto.Consola -> RectangleShape
    Aspecto.Casete -> RoundedCornerShape(8.dp)
    Aspecto.Vinilo -> RoundedCornerShape(10.dp)
    Aspecto.Espacio -> RoundedCornerShape(18.dp)
    Aspecto.Selva -> hoja(20, 6)
    Aspecto.OroNegro -> RoundedCornerShape(2.dp)
    Aspecto.Cuaderno -> RoundedCornerShape(14.dp, 9.dp, 16.dp, 8.dp)
    Aspecto.Comic -> RoundedCornerShape(4.dp)
}

internal fun formaDeBoton(a: Aspecto?): Shape = when (a) {
    Aspecto.Gatito, Aspecto.Malecon, Aspecto.Vinilo, Aspecto.Espacio, Aspecto.Enamorados, Aspecto.ParaMama, Aspecto.Navidad, Aspecto.Medianoche -> RoundedCornerShape(24.dp)
    Aspecto.Selva -> hoja(18, 6)
    else -> formaDeFila(a)
}

val FormaCaja: Shape @Composable @ReadOnlyComposable get() = LocalPaleta.current.aspecto.let { if (it == null) RoundedCornerShape(14.dp) else formaDeFila(it) }
val FormaFila: Shape @Composable @ReadOnlyComposable get() = formaDeFila(LocalPaleta.current.aspecto)
val FormaBoton: Shape @Composable @ReadOnlyComposable get() = formaDeBoton(LocalPaleta.current.aspecto)

// La portada va dentro de la ventanita del casete y en el centro del disco: se recorta ahí en vez de encogerla.
private val VentanaDelCasete = GenericShape { s, _ -> addRoundRect(RoundRect(Rect(s.width * 0.05f, s.height * 0.211f, s.width * 0.95f, s.height * 0.654f), CornerRadius(s.width * 0.028f))) }
private val CentroDelDisco = GenericShape { s, _ -> addOval(Rect(s.width * 0.25f, s.height * 0.25f, s.width * 0.75f, s.height * 0.75f)) }

internal fun formaDePortada(a: Aspecto): Shape = when (a) {
    Aspecto.Neon -> RoundedCornerShape(14.dp)
    Aspecto.Tribal -> CutCornerShape(topStartPercent = 12, bottomEndPercent = 12)
    Aspecto.Gatito -> RoundedCornerShape(12)
    Aspecto.Malecon -> RoundedCornerShape(8, 8, 28, 8)
    Aspecto.Consola, Aspecto.OroNegro, Aspecto.Cuaderno -> RectangleShape
    Aspecto.Casete -> VentanaDelCasete
    Aspecto.Vinilo -> CentroDelDisco
    Aspecto.Enamorados -> FormaCorazon
    Aspecto.ParaMama -> DentroDelSello
    Aspecto.Carnaval -> EntreFarolas
    Aspecto.Brujas, Aspecto.Navidad -> RoundedCornerShape(5)
    Aspecto.Medianoche -> DentroDelReloj
    Aspecto.Espacio -> RoundedCornerShape(50)
    Aspecto.Selva -> RoundedCornerShape(15, 3, 15, 3)
    Aspecto.Comic -> RoundedCornerShape(4.dp)
}
