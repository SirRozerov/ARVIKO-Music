package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Color
import org.arviko.music.data.Accesorio
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Baile
import org.arviko.music.data.Sitio
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class GatitoTest {
    private val fondo = 0xFF00FF00.toInt()
    private val u = 16
    private val lienzo = Bitmap.createBitmap(42 * u, 42 * u, Bitmap.Config.ARGB_8888)

    private fun pintar(p: PintorArviko, m: MascotMood, q: Float, b: Baile = Baile.Normal): Bitmap {
        lienzo.eraseColor(fondo)
        val c = Canvas(lienzo); c.scale(u.toFloat(), u.toFloat()); c.translate(5f, 8f)
        p.pintar(c, m, q, b)
        return lienzo
    }

    private fun esBlanco(p: Int) = android.graphics.Color.red(p) > 245 && android.graphics.Color.green(p) > 245 && android.graphics.Color.blue(p) > 245
    private fun esPiel(p: Int) = android.graphics.Color.red(p) > 230 && android.graphics.Color.green(p) in 150..235 && android.graphics.Color.blue(p) in 180..245

    /** Baja por el centro de la cabeza desde la diadema: después del blanco tiene que venir la piel, sin fondo en medio. */
    private fun hayHueco(b: Bitmap, x: Int): Boolean {
        var y = 0
        while (y < b.height && !(esBlanco(b.getPixel(x, y)) && (0 until u / 2).all { esBlanco(b.getPixel(x, y + it)) })) y++
        if (y == b.height) return true
        while (esBlanco(b.getPixel(x, y))) y++
        return !(1..3).any { esPiel(b.getPixel(x, y + it)) } || (0..3).any { b.getPixel(x, y + it) == fondo }
    }

    @Test fun laDiademaNuncaSeDespegaDeLaCabeza() {
        val p = PintorArviko().apply { vestir(trajeDe(Aspecto.Gatito)) }
        val conHueco = ArrayList<String>()
        // En las demás escenas las zetas, el confeti o los focos cruzan esa columna y engañan a la medida.
        val escenas = listOf(MascotMood.Greeting, MascotMood.Sleeping, MascotMood.Sad, MascotMood.Yawning, MascotMood.Jump, MascotMood.Headphones, MascotMood.Laugh, MascotMood.Dancing)
        for (m in escenas) for (i in 0..40) {
            val b = pintar(p, m, i / 41f)
            var izq = -1; var der = -1
            for (y in 0 until b.height) for (x in 0 until b.width) if (b.getPixel(x, y) == 0xFF4A1230.toInt()) { if (izq < 0 || x < izq) izq = x; if (x > der) der = x }
            if (izq >= 0 && hayHueco(b, (izq + der) / 2)) conHueco += "$m ${i / 41f}"
        }
        assertEquals(emptyList<String>(), conHueco)
    }

    @Test fun conOtraCosaEnLaCabezaVuelvenLosAudifonosDeSiempre() {
        val gorra = PRENDAS.getValue(Accesorio.Gorra)
        val sinPegar = trajeDe(Aspecto.Gatito)!!.let { Traje(it.colores, it.copaLuz, it.sinPico, it.sinAudifonos, it.prendas) }
        val a = pintar(PintorArviko().apply { vestir(trajeDe(Aspecto.Gatito), listOf(gorra)) }, MascotMood.Greeting, .3f).copy(Bitmap.Config.ARGB_8888, false)
        val b = pintar(PintorArviko().apply { vestir(sinPegar, listOf(gorra)) }, MascotMood.Greeting, .3f)
        assertTrue(a.sameAs(b))
    }

    @Test fun losSombrerosDelTrajeSeApoyanEnLaCabezaSinTaparLosOjos() {
        for (a in Aspecto.entries) for (e in trajeDe(a)?.prendas.orEmpty().filter { it.sitio == Sitio.Cabeza }) {
            val ultima = e.y + e.filas.indexOfLast { it.isNotBlank() }
            assertTrue("$a acaba en $ultima", ultima in 9..10)
        }
    }
}
