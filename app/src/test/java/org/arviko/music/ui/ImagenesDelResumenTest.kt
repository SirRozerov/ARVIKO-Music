package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import org.arviko.music.data.ArtistaOido
import org.arviko.music.data.Barra
import org.arviko.music.data.CancionOida
import org.arviko.music.data.Lapso
import org.arviko.music.data.Periodo
import org.arviko.music.data.Recuento
import org.arviko.music.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

internal object ResumenDePrueba {
    private val canciones = listOf("Malecón a las seis" to "Marea Lenta", "Café con lluvia" to "Trío Azotea", "Satélite de barrio" to "Radio Tejado", "Domingo sin reloj" to "Los del Balcón", "Bicicleta azul" to "Nube Bajita")
        .mapIndexed { i, (t, a) -> Song(i + 1L, t, a, "", 1, 200_000) }
    private val veces = listOf(96, 88, 71, 64, 59)
    private val anio = listOf(38, 44, 52, 47, 60, 71, 100, 86, 58, 63, 55, 74)

    fun portadas() = listOf(0xFF1C80A6 to 0xFF0B3546, 0xFFBC384B to 0xFF4A1B2E, 0xFF1460C4 to 0xFF06204C, 0xFFDB8A2C to 0xFF7A2F14, 0xFF2A55B8 to 0xFF0C1E50).mapIndexed { i, (a, b) ->
        val m = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888); val c = Canvas(m); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 600f, a.toInt(), b.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 600f, 600f, p); p.shader = null
        p.color = 0xFFFFE0B0.toInt(); c.drawCircle(300f + i * 25, 250f, 110f, p); p.color = b.toInt(); c.drawRect(0f, 420f, 600f, 600f, p)
        i + 1L to PortadaPintada(m)
    }.toMap()

    fun de(p: Periodo): Recuento {
        val lapso = Lapso.de(p, LocalDate.of(2027, 3, 24))
        val barras = when (p) { Periodo.Anio -> "EFMAMJJASOND".mapIndexed { i, l -> Barra("$l", anio[i] * 60_000L) }; Periodo.Semana -> "LMXJVSD".mapIndexed { i, l -> Barra("$l", listOf(40, 62, 35, 58, 100, 88, 70)[i] * 60_000L) }; Periodo.Mes -> List(31) { Barra(if (it % 7 == 0) "${it + 1}" else "", (it * 37 % 90) * 60_000L) } }
        val minutos = when (p) { Periodo.Semana -> 412L; Periodo.Mes -> 1720L; Periodo.Anio -> 16_840L }
        return Recuento(lapso, if (p == Periodo.Anio) 5120 else 125, minutos, canciones.mapIndexed { i, s -> CancionOida(s, veces[i], i != 2) },
            listOf(1, 0, 2, 3, 4).mapIndexed { i, c -> ArtistaOido(canciones[c].artist, listOf(412, 388, 290, 251, 233)[i], 1350L - i * 200, canciones[c]) }, barras, 21, 200, 23)
    }

    fun rara(p: Periodo): Recuento {
        val larga = Song(1, "Un título larguísimo que no cabe de ninguna manera en una sola línea aunque se encoja la letra (en vivo desde La Habana)", "Al2 El Aldeano & Dj Figu - Producciones Real 70 (La Habana)", "", 1, 200_000)
        return de(p).copy(minutos = 525_600, reproducciones = 1_234_567, horaFavorita = 9, racha = 1, diasConMusica = 4, canciones = listOf(CancionOida(larga, 12_345, false), CancionOida(larga.copy(id = 2, title = "Supercalifragilisticoespialidoso"), 1, true)),
            artistas = listOf(ArtistaOido(larga.artist, 12_345, 99_999, larga), ArtistaOido("X", 1, 0, larga)))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ImagenesDelResumenTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun guardar(nombre: String, b: Bitmap) = File(File("build/resumenes").apply { mkdirs() }, "$nombre.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun pantalla(p: PintorResumen, i: Imagen, t: Float = PintorResumen.QUIETA): Bitmap {
        val b = Bitmap.createBitmap(540, 1110, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.scale(1.5f, 1.5f)
        p.pintar(c, i, t, RectF(0f, 0f, 360f, 740f)); return b
    }

    @Test fun todasLasImagenes() {
        for (p in Periodo.entries) {
            val r = ResumenDePrueba.de(p); val pintor = PintorResumen(app, r, ResumenDePrueba.portadas(), emptySet())
            imagenesDe(r).forEachIndexed { n, i -> guardar("${p.name}-$n-${i.name}", pantalla(pintor, i)); assertTrue(textoDe(i, r).isNotBlank()) }
            val raro = ResumenDePrueba.rara(p); val otro = PintorResumen(app, raro, emptyMap(), emptySet())
            imagenesDe(raro).forEachIndexed { n, i -> guardar("raro-${p.name}-$n-${i.name}", pantalla(otro, i)) }
        }
    }

    @Test fun cuantasImagenesLlevaCadaUno() {
        assertEquals(listOf(5, 7, 9), Periodo.entries.map { imagenesDe(ResumenDePrueba.de(it)).size })
        val poco = ResumenDePrueba.de(Periodo.Anio).let { it.copy(minutos = 0, canciones = it.canciones.take(1), artistas = emptyList()) }
        assertEquals(listOf(Imagen.Portada, Imagen.Reproducciones, Imagen.Cancion, Imagen.Hora, Imagen.Todo), imagenesDe(poco))
    }

    @Test fun laImagenParaMandarMideLoQuePideUnEstadoYLaLetraGrandeNoLaCambia() {
        val r = ResumenDePrueba.de(Periodo.Anio)
        for (i in imagenesDe(r)) {
            RuntimeEnvironment.setFontScale(1f)
            val normal = PintorResumen.imagen(PintorResumen(app, r, ResumenDePrueba.portadas(), emptySet()), i, 360)
            RuntimeEnvironment.setFontScale(2f)
            assertTrue(i.name, normal.sameAs(PintorResumen.imagen(PintorResumen(app, r, ResumenDePrueba.portadas(), emptySet()), i, 360)))
            guardar("mandar-${i.name}", normal)
        }
        assertEquals(1080 to 1920, PintorResumen.imagen(PintorResumen(app, r, emptyMap(), emptySet()), Imagen.Todo).let { it.width to it.height })
    }

    @Test fun laEntradaSeMueveYAcabaQuieta() {
        val r = ResumenDePrueba.de(Periodo.Anio); val p = PintorResumen(app, r, ResumenDePrueba.portadas(), emptySet())
        for (i in imagenesDe(r)) if (i != Imagen.Todo) assertFalse(i.name, pantalla(p, i, .1f).sameAs(pantalla(p, i, 2f)))
    }

    @Test fun nadaEscritoQuedaBajoLasBarrasDelTelefono() {
        for ((ancho, alto) in listOf(360f to 640f, 360f to 800f, 320f to 480f, 411f to 891f, 240f to 360f)) {
            val e = encajar(ancho, alto, 24f, 48f, 50f, 62f)
            assertTrue("$ancho x $alto: el título tapa", e.y + 88f * e.escala >= 24f + 50f - 0.5f)
            assertTrue("$ancho x $alto: «Compartir» tapa", e.y + 672f * e.escala <= alto - 48f - 62f + 0.5f)
            assertTrue(e.todo.left <= 0f && e.x + e.todo.right * e.escala >= ancho - 0.5f)
        }
    }
}
