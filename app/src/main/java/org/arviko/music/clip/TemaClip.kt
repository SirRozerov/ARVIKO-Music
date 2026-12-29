package org.arviko.music.clip

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.arviko.music.data.Monedas
import org.arviko.music.ui.Paleta
import org.arviko.music.ui.paletaDe
import org.arviko.music.ui.legibleSobre

/** Los colores del video. Con [fondo] vacío, el fondo sale de la portada de la canción. */
class TemaClip(val fondo: Pair<Int, Int>?, val texto: Int, val suave: Int, val barra: Int, val riel: Int) {
    fun igualQue(o: TemaClip) = fondo == o.fondo && texto == o.texto && suave == o.suave && barra == o.barra && riel == o.riel

    companion object {
        val DePortada = TemaClip(null, 0xFFFFFFFF.toInt(), 0xFFE3E9F8.toInt(), 0xFFFFFFFF.toInt(), 0x47FFFFFF)

        /** El del aspecto que la persona tiene puesto y es suyo: uno que solo está probando no sale en lo que comparte. */
        fun deLaApp(): TemaClip = Monedas.aspecto.value?.let { de(paletaDe(it)) } ?: DePortada

        fun de(p: Paleta): TemaClip {
            val fondos = listOf(p.fondo, p.cardTop)
            fun legible(c: Color, minimo: Float) = fondos.fold(c) { hecho, f -> hecho.legibleSobre(f, minimo) }.toArgb()
            return TemaClip(p.fondo.toArgb() to p.cardTop.toArgb(), legible(p.texto, 7f), legible(p.textoSuave, 4.6f), legible(p.acento, 3f), p.texto.copy(alpha = 0.24f).toArgb())
        }
    }
}
