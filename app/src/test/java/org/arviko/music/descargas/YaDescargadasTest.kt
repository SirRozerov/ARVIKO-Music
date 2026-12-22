package org.arviko.music.descargas

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YaDescargadasTest {
    private val app = RuntimeEnvironment.getApplication()

    private fun pedido(id: String, nombre: String, origen: Origen = Origen.TELEFONO) = Pedido(id, "Título", "Artista", "http://127.0.0.1:9/x", "audio/mpeg", 10, nombre, origen)

    @Test fun lasBorradasDejanDeSalirTambienLasDeAntes() {
        val almacen = AlmacenPedidos(app)
        almacen.marcarHecha("ia:nuevo/a.mp3", 50); almacen.marcarHecha("ia:nuevo/b.mp3", 51)
        val viejas = setOf("ia:disco/01 Uno.mp3", "ia:disco/02 Dos.mp3", "red:smb://casa/musica/Canci%C3%B3n.mp3", "tel:Otra.mp3|1234", "tel:Ida.mp3|99", "jm:777", "jm:888")
        app.getSharedPreferences("descargas", Context.MODE_PRIVATE).edit().putStringSet("hechas", almacen.hechas() + viejas).commit()
        almacen.guardar(pedido("jm:777", "Libre.mp3"))
        var enCarpeta: Set<String>? = setOf("01 uno.mp3", "canción (1).mp3", "otra.mp3", "libre.mp3", "b.mp3")
        val d = Descargas(app) { enCarpeta }
        d.quitarBorradas(setOf(50L))
        assertEquals(setOf("ia:nuevo/a.mp3", "tel:Otra.mp3|1234", "jm:777"), d.hechas.value)
        enCarpeta = null
        d.quitarBorradas(setOf(50L, 51L))
        assertEquals("si no se puede mirar, no se quita ninguna", 9, d.hechas.value.size)
    }

    @Test fun elNombreTieneQueSerElMismo() {
        val archivos = setOf("canción larga.mp3", "1700000000000-vieja.mp3")
        assertFalse(sigueElArchivo("Canción.mp3", archivos))
        assertFalse(sigueElArchivo("larga.mp3", archivos))
        assertTrue(sigueElArchivo("Vieja.mp3", archivos))
        assertFalse(sigueElArchivo(null, archivos))
    }

    @Test fun losPedidosDeLasFuentesQueSeQuitaronNoSeQuedanColgados() {
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        val viejo = Json.escribir(pedido("jm:1", "1.mp3").aMapa() + ("origen" to "JAMENDO"))
        val prefs = app.getSharedPreferences("descargas", Context.MODE_PRIVATE)
        val almacen = AlmacenPedidos(app)
        almacen.guardar(pedido("tel:2.mp3|9", "2.mp3")); almacen.guardar(pedido("jm:1", "1.mp3"))
        val clave = prefs.all.entries.first { it.value is String && (it.value as String).contains("jm:1") }.key
        prefs.edit().putString(clave, viejo).commit()
        val d = Descargas(app) { null }
        d.quitarDeOrigenesViejos()
        assertEquals(listOf("tel:2.mp3|9"), almacen.ids().toList())
    }
}
