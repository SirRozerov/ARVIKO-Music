package org.arviko.music.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.arviko.music.data.ColorPrincipal
import org.arviko.music.data.Fondo
import org.junit.Assert.*
import org.junit.Test

class PaletaTest {
    private val deFondoDePantalla = listOf(Color.White, Color.Black, Color.Yellow, Color(0xFF101010), Color(0xFFB8F0C8), Color(0xFF3B0A2A), Color(0xFF808080))

    private fun revisar(p: Paleta, cual: String) {
        fun lee(que: String, letra: Color, sobre: Color, minimo: Float) = contraste(letra, sobre).let { assertTrue("$cual: $que tiene $it y necesita $minimo", it >= minimo) }
        for ((n, f) in listOf("fondo" to p.fondo, "fila" to p.card, "ventana" to p.cardHigh)) {
            lee("texto sobre $n", p.texto, f, 7f)
            lee("texto suave sobre $n", p.textoSuave, f, 4.5f)
            lee("color del texto marcado sobre $n", p.acentoSuave, f, 4.5f)
            lee("aviso rojo sobre $n", p.rojo, f, 4.5f)
            lee("icono tenue sobre $n", p.iconoTenue, f, 3f)
            lee("segundo color sobre $n", p.segundo, f, 3f)
        }
        lee("canción que suena", p.acentoSuave, p.acentoHondo, 4.5f)
        lee("texto suave en la canción que suena", p.textoSuave, p.acentoHondo, 4f)
        lee("letra blanca sobre el botón", Color.White, p.acento, 3f)
        lee("pista del campo vacío", p.textoVacio, p.campo, 4f)
        lee("botón gris", p.textoBoton, p.cardTop, 7f)
        lee("aviso", p.avisoTexto, p.avisoFondo, 7f)
        lee("botón sobre el fondo", p.acento, p.fondo, 2.7f)
    }

    @Test fun todosLosColoresSeLeenEnLosDosFondos() {
        for (f in Fondo.entries) for (c in ColorPrincipal.entries) revisar(paletaDe(f, c.color), "${f.nombre} con ${c.nombre}")
    }

    @Test fun cualquierFondoDePantallaDaUnColorQueSeLee() {
        for (f in Fondo.entries) for (c in deFondoDePantalla) revisar(paletaDe(f, c), "${f.nombre} con $c")
    }

    @Test fun deFabricaEsNegroPuroConAzulArviko() {
        val p = paletaDe(Fondo.Negro, ColorPrincipal.Azul.color)
        assertEquals(Color(0xFF000000), p.fondo); assertEquals(Color(0xFF0A6CFF), p.acento)
    }

    @Test fun laAppNoTieneModoClaro() {
        for (f in Fondo.entries) for (c in ColorPrincipal.entries.map { it.color } + deFondoDePantalla) paletaDe(f, c).let { p ->
            for (sitio in listOf(p.fondo, p.card, p.cardHigh, p.cardTop, p.barra, p.campo, p.campoEnDialogo, p.formulario, p.cristal)) assertTrue("${f.nombre}: $sitio es claro", sitio.luminance() < 0.05f)
        }
    }

    @Test fun hayDiezColoresDistintos() = assertEquals(10, ColorPrincipal.entries.map { it.color }.distinct().size)
}
