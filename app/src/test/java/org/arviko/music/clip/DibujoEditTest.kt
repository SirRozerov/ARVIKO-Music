package org.arviko.music.clip

import android.graphics.Bitmap
import android.graphics.Canvas
import org.arviko.music.data.LetraApp
import org.arviko.music.data.Linea
import org.arviko.music.data.Song
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class DibujoEditTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val cortas = listOf("Huele a café la mañana", "la lluvia toca el portal", "y en el vapor de la taza", "dibujo un barco de sal").mapIndexed { i, t -> Linea(i * 3_000L, t) }
    private val larga = listOf(Linea(0, "Esta es una línea larguísima que alguien escribió sin partir, con supercalifragilisticoespialidoso y otras muchas palabras que no acaban nunca porque la pegó de una web cualquiera"), Linea(6_000, "supercalifragilisticoespialidosamente"), Linea(9_000, "日本語の歌詞がとても長くて改行もないのでどこかで折り返す"))

    private fun escena(l: List<Linea>, inicio: Long = 0) = EscenaClip("Café con lluvia", "Trío Azotea", null, null, l, inicio, 12_000, 200_000)
    private fun gris() = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF405060.toInt()) }
    private fun pedido(sale: SaleLetra, letra: LetraApp? = null, foto: Boolean = false, oscurecer: Float = 0f) = PedidoEdit(if (foto) FotoDelEdit("a", gris()) else null, Encuadre(2f, 1f, -1f), oscurecer, sale, letra)
    private fun pintar(e: EscenaClip, p: PedidoEdit, forma: FormaClip, t: Float) = Bitmap.createBitmap(forma.ancho / 2, forma.alto / 2, Bitmap.Config.ARGB_8888).also { DibujoEdit(app, e, p, forma, it.width, it.height).pintar(Canvas(it), t) }
    private fun Bitmap.puntos() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    private fun Bitmap.guardar(n: String) = File("build/edit").apply { mkdirs() }.let { d -> File(d, "$n.png").outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun laLetraNuncaTocaLosBordesNiElPie() {
        for (forma in FormaClip.entries) for (sale in SaleLetra.entries) for (letra in listOf(null, LetraApp.Gruesa, LetraApp.Futurista)) {
            for (t in listOf(1_000f, 2_800f, 6_900f, 10_000f)) {
                val b = pintar(escena(larga), pedido(sale, letra), forma, t); val p = b.puntos()
                fun clara(x: Int, y: Int) = p[y * b.width + x].let { (it ushr 24) > 200 && (it and 0xFF) > 200 }
                val bordes = (0 until b.height).filter { y -> (0..3).any { clara(it, y) || clara(b.width - 1 - it, y) } }
                assertTrue("$forma $sale $letra $t borde $bordes", bordes.isEmpty())
                val pie = b.height - (if (forma == FormaClip.Cuadrado) 60 else 80)
                assertTrue("$forma $sale $letra $t pie", (pie - 3..pie).none { y -> (0 until b.width).any { clara(it, y) } })
                val luego = pintar(escena(larga), pedido(sale, letra), forma, t + 100).puntos()
                assertTrue("$forma $sale $letra $t vacía", (10 until pie).any { y -> (0 until b.width).any { x -> clara(x, y) || luego[y * b.width + x].let { (it ushr 24) > 200 && (it and 0xFF) > 200 } } })
                b.guardar("larga-$forma-$sale-${letra ?: "Normal"}-${t.toInt()}")
            }
        }
    }

    @Test fun laFotoLlenaTodoElCuadro() {
        for (sale in SaleLetra.entries) for (t in listOf(0f, 6_000f, 12_000f)) assertTrue(pintar(escena(cortas), pedido(sale, foto = true), FormaClip.Vertical, t).puntos().all { it ushr 24 == 255 })
    }

    @Test fun elPrimerCuadroYaTraeLaLineaQueSonaba() {
        for (sale in SaleLetra.entries) for (inicio in listOf(3_000L, 3_400L)) {
            val b = pintar(escena(cortas, inicio), pedido(sale), FormaClip.Vertical, 0f)
            assertTrue("$sale $inicio", b.puntos().take(b.width * 500).any { (it ushr 24) == 255 && (it and 0xFF) > 250 || sale == SaleLetra.Karaoke && (it ushr 24) > 120 && it and 0xFF > 120 })
        }
    }

    @Test fun enUnSilencioNoQuedaLetraPuestaYOscurecerOscurece() {
        val sola = escena(listOf(Linea(0, "uno")))
        for (sale in listOf(SaleLetra.Suave, SaleLetra.Golpe)) assertTrue(pintar(sola, pedido(sale), FormaClip.Vertical, 11_000f).puntos().take(360 * 500).all { it == 0 })
        fun brillo(o: Float) = pintar(escena(emptyList()), pedido(SaleLetra.Suave, foto = true, oscurecer = o), FormaClip.Vertical, 0f).getPixel(180, 100) and 0xFF
        assertTrue(brillo(0f) > brillo(0.5f) + 20); assertTrue(brillo(0.5f) > brillo(1f) + 20); assertTrue(brillo(1f) > 0)
    }

    @Test fun elRellenoDelKaraokeSigueLasPalabras() {
        val e = escena(cortas); val d = DibujoEdit(app, e, pedido(SaleLetra.Karaoke), FormaClip.Vertical, 360, 640)
        val l = lineasCantadas(cortas)[0]
        assertEquals(0f, d.letrasCantadas(l, 0f), 0f)
        for (p in l.palabras) assertEquals((l.texto.indexOf(p.texto) + p.texto.length).toFloat(), d.letrasCantadas(l, p.hasta - 0.01f), 0.1f)
        assertEquals(l.texto.length.toFloat(), d.letrasCantadas(l, 2_999f), 0f)
        var antes = 0f
        for (t in 0..3_000 step 20) d.letrasCantadas(l, t.toFloat()).let { assertTrue(it >= antes); antes = it }
    }

    @Test fun cambiarAlgoDelEditPideOtroVideo() {
        val s = Song(1, "a", "b", "", 0, 200_000, 0, "/a")
        fun clip(e: PedidoEdit?) = PedidoClip(s, escena(cortas), EstiloClip.Reproductor, FormaClip.Vertical, TemaClip.DePortada, e)
        val a = pedido(SaleLetra.Suave, foto = true)
        assertTrue(clip(a).igualQue(clip(pedido(SaleLetra.Suave, foto = true))))
        for (otro in listOf(null, pedido(SaleLetra.Golpe, foto = true), pedido(SaleLetra.Suave, LetraApp.Pixel, true), pedido(SaleLetra.Suave, foto = true, oscurecer = 0.3f), PedidoEdit(FotoDelEdit("b", gris()), a.encuadre, 0f, a.sale, null))) assertFalse(clip(a).igualQue(clip(otro)))
    }

    @Test fun muestras() {
        for (sale in SaleLetra.entries) for (t in listOf(0f, 3_100f, 3_350f, 4_300f, 5_850f, 9_500f)) pintar(escena(cortas), pedido(sale, LetraApp.entries[sale.ordinal], true, sale.oscuro), FormaClip.Vertical, t).guardar("muestra-$sale-${t.toInt()}")
    }
}
