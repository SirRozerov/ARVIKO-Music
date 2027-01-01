package org.arviko.music.player

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import org.arviko.music.acerca.Enlaces
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class SinDesviosTest {
    private class Web(private val acabaEn: String) : DataSource {
        var cerrada = false
        override fun open(d: DataSpec) = 10L
        override fun read(b: ByteArray, o: Int, l: Int) = -1
        override fun getUri(): Uri = Uri.parse(acabaEn)
        override fun close() { cerrada = true }
        override fun addTransferListener(l: TransferListener) {}
    }
    private val muestra = Enlaces.WEB + "music/muestras/rango.mp3"

    @Test fun laMuestraDeArvikoSeAbre() {
        val w = Web(muestra)
        assertEquals(10L, SinDesvios(w).open(DataSpec(Uri.parse(muestra)))); assertFalse(w.cerrada)
    }

    @Test fun unDesvioAOtroSitioSeCorta() {
        val w = Web("https://otro.example/rango.mp3")
        assertThrows(DataSourceException::class.java) { SinDesvios(w).open(DataSpec(Uri.parse(muestra))) }
        assertTrue(w.cerrada)
    }
}
