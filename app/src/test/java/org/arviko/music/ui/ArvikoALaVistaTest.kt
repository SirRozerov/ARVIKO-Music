package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Baile
import org.arviko.music.data.Song
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w405dp-h896dp-xxhdpi")
class ArvikoALaVistaTest {
    @get:Rule val regla = createComposeRule()
    private val todos = listOf<Aspecto?>(null) + Aspecto.entries

    private val instantes = List(24) { it / 24f }

    /** Dibuja con [m] cuadros de aire alrededor, a [k] puntos por cuadro. */
    private fun pintado(m: MascotMood, q: Float, traje: Traje? = null, aire: Int = 16, k: Int = 3): Bitmap {
        val b = Bitmap.createBitmap((32 + 2 * aire) * k, (32 + 2 * aire) * k, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b).apply { scale(k * 1f, k * 1f); translate(aire * 1f, aire * 1f) }
        PintorArviko().apply { vestir(traje) }.pintar(c, m, q, seguida = m.vueltas == 0)
        return b
    }

    private fun puntos(b: Bitmap): IntArray = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    @Test fun ningunGestoSeSaleDeSuSitio() {
        val fuera = sortedSetOf<String>()
        for (a in todos) for (m in MascotMood.entries) for (q in instantes) {
            val b = pintado(m, q, trajeDe(a), aire = 16, k = 2)
            val p = puntos(b)
            var x0 = 99f; var x1 = -99f; var y0 = 99f; var y1 = -99f
            // Lo casi transparente (luces, brillos que se apagan) no cuenta: nadie lo echa de menos si se corta.
            for (i in p.indices) if (p[i] ushr 24 > 90) { val x = i % b.width / 2f - 16; val y = i / b.width / 2f - 16; x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
            if (x0 < -7 || x1 > 39 || y0 < -13 || y1 > 28.5f) fuera += "$a $m $q: x $x0..$x1, y $y0..$y1"
        }
        assertTrue("${fuera.size}\n" + fuera.joinToString("\n"), fuera.isEmpty())
    }

    @Test fun niArvikoNiLaLetraPisanUnAdorno() {
        for (a in todos) for ((lado, suyo) in listOf(139f to 66f, 200f to 66f, 170f to 88f, 262f to 88f, 300f to 88f, 460f to 88f)) {
            val u = lado / 280f
            val x = dondeSePara(a, lado, 9f)
            // El dibujo de 32×32 lleva aire a los lados: el cuerpo y los audífonos van de la columna 3 a la 29.
            val arviko = Rect(x + suyo * 3 / 32, -suyo * PIES_DE_ARVIKO, x + suyo * 29 / 32, 0f)
            val letra = Rect(x + suyo + 8, -suyo * PIES_DE_ARVIKO, lado, -subidaDeLetra(a, lado) - 0.01f)
            for (o in adornosDeArriba(a)) {
                val adorno = Rect(o.left * u, o.top * u, o.right * u, o.bottom * u)
                if (a == Aspecto.Gatito) assertFalse("$a $lado $suyo: ARVIKO $arviko y $adorno", arviko.overlaps(adorno))
                assertFalse("$a $lado $suyo: la letra $letra y $adorno", letra.overlaps(adorno))
            }
        }
    }

    @Test fun enLasMiniaturasArvikoVaPorDelanteYEntero() {
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val song = Song(-99, "Café con lluvia", "Trío Azotea", "Azotea", 0, 204_000, 0, "")
        val dir = File("build/miniaturas").apply { mkdirs() }
        var a by mutableStateOf<Aspecto?>(null)
        regla.setContent { ArvikoTheme { Box { MuestraDeAspecto(a, listOf(song), false, Modifier.width(360.dp)) } } }
        for (cual in todos) {
            regla.runOnUiThread { a = cual }
            // El fondo de cada aspecto se dibuja aparte y llega un poco después.
            Thread.sleep(400); regla.waitForIdle(); Thread.sleep(100); regla.waitForIdle()
            val b = regla.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$cual.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val lado = 84 * 3
            val x0 = ((30 + dondeSePara(cual, 300f, 0f)) * 3).toInt(); val y0 = 98 * 3
            val suyo = retrato(lado, traje = trajeDe(cual), papel = cual?.let { paletaDe(it).fondo } ?: Color.White)
            var mal = 0; var total = 0
            for (y in 0 until lado step 4) for (x in 0 until lado step 4) {
                val debe = suyo.getPixel(x, y)
                // Los bordes y las sombras se mezclan con el fondo: solo se mira lo macizo.
                if (debe ushr 24 != 255 || listOf(-2, 2).any { d -> x + d in 0 until lado && y + d in 0 until lado && (suyo.getPixel(x + d, y) != debe || suyo.getPixel(x, y + d) != debe) }) continue
                total++
                val visto = b.getPixel(x0 + x, y0 + y)
                if (listOf(16, 8, 0).any { kotlin.math.abs((visto shr it and 255) - (debe shr it and 255)) > 6 }) mal++
            }
            assertTrue("$cual: solo $total puntos", total > 150)
            assertTrue("$cual: $mal de $total puntos de ARVIKO tapados", mal <= total / 50)
        }
    }

    @Test fun gestosEnLosTreceAspectos() {
        val gestos = listOf(MascotMood.Greeting, MascotMood.Dancing, MascotMood.Sleeping, MascotMood.Singing, MascotMood.Congas, MascotMood.Moonwalk)
        hoja("gestos.png", todos.size, gestos.size * 3, 42) { y, x ->
            val a = todos[y]
            Muestra(gestos[x / 3], listOf(.1f, .4f, .8f)[x % 3], trajeDe(a), if (a == null) Color(0xFF101010) else paletaDe(a).fondo)
        }
    }

    private class Muestra(val m: MascotMood, val q: Float, val traje: Traje?, val fondo: Color)

    private fun hoja(nombre: String, filas: Int, columnas: Int, celda: Int, que: (Int, Int) -> Muestra) {
        val k = 3f
        val h = Bitmap.createBitmap((columnas * celda * k).toInt(), (filas * celda * k).toInt(), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(h).apply { scale(k, k) }
        for (y in 0 until filas) for (x in 0 until columnas) {
            val m = que(y, x)
            c.save(); c.translate(x * celda * 1f, y * celda * 1f); c.clipRect(0, 0, celda, celda); c.drawColor(m.fondo.toArgb())
            c.translate((celda - 32) / 2f, celda - 31f)
            PintorArviko().apply { vestir(m.traje, papel = m.fondo) }.pintar(c, m.m, m.q, seguida = m.m.vueltas == 0)
            c.restore()
        }
        File("build/miniaturas").apply { mkdirs() }.resolve(nombre).outputStream().use { h.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun losAudifonosSeVenALosDosLadosEnTodosLosGestos() {
        val rojo = Color(0xFFFF0000)
        val marcado = Traje(mapOf(COPA to rojo), copaLuz = rojo)
        val mal = sortedSetOf<String>()
        for (m in MascotMood.entries) for (q in instantes) {
            val b = pintado(m, q, marcado); val p = puntos(b)
            val xs = p.indices.filter { p[it] == 0xFFFF0000.toInt() }.map { it % b.width }
            if (xs.isEmpty()) { mal += "$m $q: sin audífonos"; continue }
            val medio = (xs.min() + xs.max()) / 2
            val i = xs.count { it < medio }; val d = xs.size - i
            // Buscando, la lupa pasa por delante de una orejera.
            if ((if (m == MascotMood.Searching) i else minOf(i, d)) < xs.size / 5) mal += "$m $q: $i a la izquierda y $d a la derecha"
        }
        assertTrue("${mal.size} fallos\n" + mal.joinToString("\n"), mal.isEmpty())
    }

    @Test fun enReposoLasManosAsomanPorDebajoDeLasOrejeras() {
        val p = Pose()
        for (m in listOf(MascotMood.Sleeping, MascotMood.Empty, MascotMood.Sad)) for (q in instantes) {
            posar(m, Baile.Normal, q, p)
            assertTrue("$m $q", p.izq <= 1f && p.der <= 1f && !p.sinIzq && !p.sinDer)
        }
    }

    @Test fun lasEscenasQueSeRepitenNoDanTironesAlVolverAEmpezar() {
        val a = Pose(); val b = Pose()
        for (m in MascotMood.entries.filter { it.vueltas == 0 }) {
            posar(m, Baile.Normal, .9999f, a); posar(m, Baile.Normal, 0f, b)
            for ((que, x, y) in listOf(Triple("x", a.x, b.x), Triple("y", a.y, b.y), Triple("estira", a.estira * 4, b.estira * 4), Triple("inclina", a.inclina / 5, b.inclina / 5)))
                assertEquals("$m $que", y, x, .35f)
        }
    }

    @Test fun elPasoSigueLosGolpesYSinRitmoVuelveAlSuyo() {
        fun vueltasEn(s: Float, cadaMs: Int?): Float {
            val paso = PasoDeBaile(8, 4000); var vueltas = 0f; var antes = 0f; var falta = 0f
            repeat((s * 30).toInt()) {
                falta += 1000 / 30f
                val sono = cadaMs != null && falta >= cadaMs
                if (sono) falta -= cadaMs!!
                paso.avanzar(1 / 30f, sono, cadaMs != null)
                val v = paso.vuelta; vueltas += if (v < antes) v + 1 - antes else v - antes; antes = v
            }
            return vueltas
        }
        assertEquals(5f, vueltasEn(20f, null), .1f)
        assertEquals("a 150 golpes por minuto", 20 * 2.5f / 8, vueltasEn(20f, 400), .35f)
        assertEquals("a 90 golpes por minuto", 20 * 1.5f / 8, vueltasEn(20f, 667), .35f)
    }

    /** En el reproductor, a su derecha está la frase de la letra y debajo la portada: nada puede salirse de su sitio. */
    @Test fun losBailesCabenEnElSitioDeArviko() {
        val fuera = sortedSetOf<String>()
        for (a in listOf(null, Aspecto.Gatito, Aspecto.OroNegro, Aspecto.Cuaderno, Aspecto.Comic)) for (baile in Baile.entries) for (q in instantes) {
            val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            PintorArviko().apply { vestir(trajeDe(a)) }.pintar(android.graphics.Canvas(b).apply { scale(3f, 3f); translate(16f, 16f) }, MascotMood.Dancing, q, baile)
            val p = puntos(b)
            for (i in p.indices) if (p[i] ushr 24 > 90) { val x = i % 192 / 3f - 16; val y = i / 192 / 3f - 16; if (x < -4f || x > 36.5f || y < -11f || y > 27f) fuera += "$a $baile $q: ${x.toInt()}, ${y.toInt()}" }
        }
        assertTrue(fuera.joinToString("\n"), fuera.isEmpty())
    }

    @Test fun cadaBaileEsDistintoYSeMueve() {
        fun de(b: Baile, q: Float) = puntos(retrato(96, MascotMood.Dancing, q, baile = b)).toList()
        assertEquals(Baile.entries.size, Baile.entries.map { de(it, it.quieto) }.distinct().size)
        for (b in Baile.entries) assertTrue("$b", instantes.map { de(b, it) }.distinct().size > 12)
    }

    @Test fun loDeLaPersonaYElAspectoGananALaRopaDelBaile() {
        fun rojos(suyas: List<Prenda>, a: Aspecto?) = puntos(retrato(320, MascotMood.Dancing, Baile.Rock.quieto, trajeDe(a), suyas, aire = true, baile = Baile.Rock)).count { it == 0xFFE8384F.toInt() }
        assertTrue("con el pelo rojo", rojos(emptyList(), null) > 400)
        assertTrue("con su sombrero", rojos(listOf(PRENDAS.getValue(org.arviko.music.data.Accesorio.Copa)), null) < 60)
        assertTrue("con la corona de Oro negro", rojos(emptyList(), Aspecto.OroNegro) < 60)
    }

    @Test fun todosLosBailes() {
        val b = Bitmap.createBitmap(8 * 150, Baile.entries.size * 150, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b).apply { drawColor(0xFF10141D.toInt()) }
        for (baile in Baile.entries) for (x in 0 until 8) {
            c.save(); c.translate(x * 150f + 22, baile.ordinal * 150f + 38); c.scale(3.3f, 3.3f)
            PintorArviko().pintar(c, MascotMood.Dancing, if (x == 7) baile.quieto else x / 7f, baile); c.restore()
        }
        File("build/miniaturas").mkdirs(); File("build/miniaturas/bailes.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val r = Bitmap.createBitmap(4 * 200, 3 * 200, Bitmap.Config.ARGB_8888); val cr = android.graphics.Canvas(r).apply { drawColor(0xFF10141D.toInt()) }
        org.arviko.music.data.Accesorio.entries.forEachIndexed { i, a -> cr.drawBitmap(retrato(170, traje = null, prendas = listOf(PRENDAS.getValue(a)), aire = true), i % 4 * 200f + 15, i / 4 * 200f, null) }
        File("build/miniaturas/accesorios.png").outputStream().use { r.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun todasLasPoses() = hoja("poses.png", MascotMood.entries.size, 8, 44) { y, x -> Muestra(MascotMood.entries[y], x / 8f, null, Color(0xFF10141D)) }
}
