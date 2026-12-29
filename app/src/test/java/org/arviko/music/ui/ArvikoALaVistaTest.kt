package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Aspecto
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

    @Test fun enNingunGestoSeLeCortanLosAudifonos() {
        val cortados = sortedSetOf<String>()
        for (a in todos) for (m in MascotMood.entries) for (f in 0 until m.fotogramas) {
            val fuera = pixeles(m, f, false, trajeDe(a), 12).keys.map { (it shr 32).toInt() to it.toInt() }.filter { (x, y) -> x !in 0..31 || y !in (if (trajeDe(a) == null) 0 else -TECHO)..31 }
                // El micrófono entra y sale por debajo del dibujo a propósito.
                .filterNot { (_, y) -> y > 31 && (m == MascotMood.MicOut || m == MascotMood.MicAway) }
            if (fuera.isNotEmpty()) cortados += "$a $m $f: ${fuera.size} $fuera"
        }
        assertTrue(cortados.joinToString("\n"), cortados.isEmpty())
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
            if (trajeDe(cual)?.lapiz == true) continue
            val punto = 3f * 84 / 32
            val x0 = (30 + dondeSePara(cual, 300f, 0f)) * 3; val y0 = 98 * 3f
            var mal = 0; var total = 0
            for ((k, c) in pixeles(MascotMood.Headphones, MascotMood.Headphones.reposo, false, trajeDe(cual))) {
                val x = (k shr 32).toInt(); val y = k.toInt()
                total++
                val visto = b.getPixel((x0 + (x + 0.5f) * punto).toInt(), (y0 + (y + 0.5f) * punto).toInt())
                val debe = android.graphics.Color.valueOf(c.red, c.green, c.blue).toArgb()
                if (listOf(16, 8, 0).any { kotlin.math.abs((visto shr it and 255) - (debe shr it and 255)) > 6 }) mal++
            }
            assertTrue("$cual: $mal de $total puntos de ARVIKO tapados", mal == 0)
        }
    }

    @Test fun gestosEnLosTreceAspectos() {
        val gestos = listOf(MascotMood.Greeting, MascotMood.Dancing, MascotMood.Sleeping, MascotMood.Singing)
        val lado = 32 * 3; val fila = (32 + TECHO) * 3
        val hoja = Bitmap.createBitmap(lado * gestos.sumOf { it.fotogramas / 2 }, fila * todos.size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(hoja)
        todos.forEachIndexed { y, a ->
            c.drawRect(0f, y * fila * 1f, hoja.width * 1f, (y + 1) * fila * 1f, android.graphics.Paint().apply { color = if (a == null) 0xFF101010.toInt() else android.graphics.Color.valueOf(paletaDe(a).fondo.red, paletaDe(a).fondo.green, paletaDe(a).fondo.blue).toArgb() })
            var x = 0
            for (g in gestos) for (f in 0 until g.fotogramas step 2) {
                val b = fotograma(g, f, false, a).asAndroidBitmap(); val alto = lado * b.height / b.width
                c.drawBitmap(b, null, android.graphics.Rect(x, (y + 1) * fila - alto, x + lado, (y + 1) * fila), null); x += lado
            }
        }
        File("build/miniaturas").apply { mkdirs() }.resolve("gestos.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun losAudifonosVanPegadosALaCabezaYNoTapanLasManos() {
        val mal = sortedSetOf<String>()
        val trajes = todos.map { trajeDe(it) }.distinct().filter { it?.sinAudifonos != true }
        for (t in trajes) for (m in MascotMood.entries) for (f in 0 until m.fotogramas) {
            val partes = Parte.entries.associateWith { linkedSetOf<Pair<Int, Int>>() }
            val dueno = HashMap<Pair<Int, Int>, Parte>()
            pixeles(m, f, false, t, 12) { p, x, y -> partes.getValue(p) += x to y; dueno[x to y] = p }
            val copa = partes.getValue(Parte.Copa); val mano = partes.getValue(Parte.Mano); val cuerpo = partes.getValue(Parte.Cuerpo)
            val derecha = cuerpo.maxOf { it.first }; val izquierda = cuerpo.minOf { it.first }
            val libreD = copa.map { it.first }.filter { it > derecha }.min() - derecha - 1
            val libreI = izquierda - copa.map { it.first }.filter { it < izquierda }.max() - 1
            if (libreD != 0 || libreI != 0) mal += "$m $f: columnas vacías $libreI a la izquierda y $libreD a la derecha"
            if (mano.any { dueno[it] != Parte.Mano }) mal += "$m $f: la orejera tapa una mano"
            val arriba = partes.getValue(Parte.Arco).map { it.first }
            if (arriba.min() + arriba.max() != copa.minOf { it.first } + copa.maxOf { it.first }) mal += "$m $f: el arco no va centrado entre las copas"
        }
        assertTrue("${mal.size} fallos\n" + mal.joinToString("\n"), mal.isEmpty())
    }

    @Test fun enReposoLasManosAsomanPorDebajoDeLasOrejeras() {
        for (m in listOf(MascotMood.Sleeping, MascotMood.Empty, MascotMood.Sad)) for (f in 0 until m.fotogramas) {
            val copa = hashSetOf<Pair<Int, Int>>(); val mano = hashSetOf<Pair<Int, Int>>()
            pixeles(m, f, margen = 12) { p, x, y -> if (p == Parte.Copa) copa += x to y; if (p == Parte.Mano) mano += x to y }
            for (derecha in listOf(true, false)) {
                val medio = (copa.minOf { it.first } + copa.maxOf { it.first }) / 2
                val suya = copa.filter { it.first > medio == derecha }; val man = mano.filter { it.first > medio == derecha }
                assertTrue("$m $f", man.minOf { it.second } > suya.maxOf { it.second } + 1)
            }
        }
    }

    @Test fun todasLasPoses() {
        val k = 4; val lado = 32 * k; val fila = (32 + TECHO) * k
        val hoja = Bitmap.createBitmap(lado * 8, fila * MascotMood.entries.size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(hoja).apply { drawColor(0xFF10141D.toInt()) }
        MascotMood.entries.forEachIndexed { y, m -> for (f in 0 until m.fotogramas) c.drawBitmap(fotograma(m, f).asAndroidBitmap(), null, android.graphics.Rect(f * lado, (y + 1) * fila - lado, (f + 1) * lado, (y + 1) * fila), null) }
        File("build/miniaturas").apply { mkdirs() }.resolve("poses.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
