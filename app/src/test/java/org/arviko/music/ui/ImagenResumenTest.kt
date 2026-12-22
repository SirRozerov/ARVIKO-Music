package org.arviko.music.ui

import android.graphics.Bitmap
import org.arviko.music.data.Periodo
import org.arviko.music.data.Resumen
import org.arviko.music.data.Song
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ImagenResumenTest {
    private fun cancion(id: Long, titulo: String, artista: String) = Song(id, titulo, artista, "B", 1, 200_000)
    private val muchas = listOf(
        cancion(1, "La canción", "Al2 El Aldeano & Dj Figu - Producciones Real 70 (La Habana)"), cancion(2, "Un título bastante largo que antes salía cortado", "Silvio"),
        cancion(3, "Un título larguísimo que no cabe de ninguna manera en una sola línea aunque se encoja la letra todo lo permitido (en vivo)", "Varios artistas"),
        cancion(4, "Sí", "X"), cancion(5, "Normal", "Los Van Van"),
    )
    private val datos = mapOf(
        "semana-cero" to (Periodo.Semana to Resumen(0, 0, emptyList(), emptyList(), 0, null)),
        "semana-uno" to (Periodo.Semana to Resumen(1, 1, muchas.take(1).map { it to 1 }, listOf("AL2 \"El Aldeano\"" to 1), 1, 9)),
        "mes-muchos" to (Periodo.Mes to Resumen(1234, 4321, muchas.map { it to 99 }, listOf(muchas[0].artist to 99), 30, 23)),
        "anio-muchos" to (Periodo.Anio to Resumen(98765, 525_600, muchas.map { it to 12345 }, listOf("AL2 \"El Aldeano\"" to 99), 365, 0)),
    )

    private fun lisa(color: Int) = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    private val portadas = listOf(lisa(0xFFB3372F.toInt()), null, lisa(0xFF2F6B45.toInt()))

    @Test fun imagenDeUnaCancion() {
        val dir = File("build/pantallas-resumen").apply { mkdirs() }
        val casos = mapOf(
            "cancion" to Triple(muchas[0], lisa(0xFFB3372F.toInt()), emptyList()),
            "cancion-letra" to Triple(muchas[1], lisa(0xFF808080.toInt()), listOf("Ojalá que las hojas no te toquen", "el cuerpo cuando caigan")),
            "cancion-larga" to Triple(muchas[2], null, List(4) { "Una línea de letra bastante larga que tiene que caber entera $it" }),
        )
        for ((nombre, c) in casos) {
            RuntimeEnvironment.setFontScale(1f)
            val normal = laminaDeCancion(RuntimeEnvironment.getApplication(), c.first, c.second, c.third)
            RuntimeEnvironment.setFontScale(2f)
            assertTrue(nombre, normal.sameAs(laminaDeCancion(RuntimeEnvironment.getApplication(), c.first, c.second, c.third)))
            File(dir, "$nombre.png").outputStream().use { normal.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun igualConLetraGrande(nombre: String, pintar: () -> Bitmap): Bitmap {
        RuntimeEnvironment.setFontScale(1f)
        val normal = pintar()
        RuntimeEnvironment.setFontScale(2f)
        assertTrue(nombre, normal.sameAs(pintar()))
        File(File("build/pantallas-resumen").apply { mkdirs() }, "$nombre.png").outputStream().use { normal.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return normal
    }

    @Test fun imagenDeUnaLista() {
        val app = RuntimeEnvironment.getApplication()
        val larga = (1..40).map { muchas[it % 5].copy(id = it.toLong()) }
        val datos = org.arviko.music.data.ListaCompartida("Para la guagua", larga.map { org.arviko.music.data.CancionDeLista(it.title, it.artist) })
        val (enlace, _) = org.arviko.music.data.EnlaceLista.escribir(org.arviko.music.acerca.Enlaces.LISTA, datos, MAX_QR_LISTA)
        File("build/pantallas-resumen").apply { mkdirs() }.resolve("lista-qr.txt").writeText(enlace)
        igualConLetraGrande("lista-qr") { laminaDeLista(app, "Para la guagua", larga, listOf(lisa(0xFFB3372F.toInt()), lisa(0xFF2F6B45.toInt()), lisa(0xFF808080.toInt()), null), enlace) }
        igualConLetraGrande("lista-sin-qr") { laminaDeLista(app, "Una lista con un nombre bastante largo para el gimnasio", larga, listOf(lisa(0xFFB3372F.toInt())), null) }
        igualConLetraGrande("lista-corta") { laminaDeLista(app, "Dos", muchas.take(2), emptyList(), enlace) }
    }

    @Test fun imagenDeCadaLogro() {
        for (l in org.arviko.music.data.calcularLogros(emptyList(), emptyMap(), 0, 0)) igualConLetraGrande("logro-${l.id}") { laminaDeLogro(RuntimeEnvironment.getApplication(), l) }
    }

    @Test fun todasLasImagenesYLaLetraGrandeNoLasCambia() {
        val dir = File("build/pantallas-resumen").apply { mkdirs() }
        for ((nombre, d) in datos) {
            RuntimeEnvironment.setFontScale(1f)
            val normal = laminaDeNumeros(RuntimeEnvironment.getApplication(), d.first, d.second, portadas)
            RuntimeEnvironment.setFontScale(2f)
            assertTrue(nombre, normal.sameAs(laminaDeNumeros(RuntimeEnvironment.getApplication(), d.first, d.second, portadas)))
            File(dir, "$nombre.png").outputStream().use { normal.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
