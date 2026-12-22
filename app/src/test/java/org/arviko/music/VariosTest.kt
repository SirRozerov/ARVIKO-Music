package org.arviko.music

import org.arviko.music.data.Letras
import org.arviko.music.descargas.BajadaHttp
import org.arviko.music.descargas.RedLocal
import org.arviko.music.descargas.esPermanente
import org.arviko.music.telegram.nombreSeguro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.URL

class VariosTest {
    @Test fun unServidorDeInternetNoSeHacePasarPorUnoDeCasa() {
        listOf("10.1.2.3.evil.com", "192.168.1.1.nip.io", "fdmusica.com", "fe80.com", "192.168.1.999", "8.8.8.8", "172.32.0.1").forEach { assertFalse(it, RedLocal.esDeCasa(it)) }
        listOf("192.168.1.10", "10.0.0.2", "172.16.4.1", "nas", "nas.local", "[fd00::1]", "fe80::1", "127.0.0.1").forEach { assertTrue(it, RedLocal.esDeCasa(it)) }
    }

    @Test fun laClaveNoViajaAOtroServidorNiSinCifrar() {
        fun va(a: String, b: String) = BajadaHttp.mismoServidor(URL(a), URL(b))
        assertTrue(va("http://nas/a", "http://nas:80/b"))
        assertTrue(va("http://nas/a", "https://nas/b"))
        assertFalse(va("https://nas/a", "http://nas/b"))
        assertFalse(va("http://nas:8080/a", "http://nas:9090/b"))
        assertFalse(va("http://nas/a", "http://otro/a"))
    }

    @Test fun letraConVariasMarcasEnLaMismaLinea() {
        val l = Letras.parsear("[ar:Alguien]\n[00:10.00][00:30.5]Estribillo\n[00:20.00]Verso [en vivo]")
        assertEquals(listOf(10_000L to "Estribillo", 20_000L to "Verso [en vivo]", 30_500L to "Estribillo"), l.map { it.ms to it.texto })
    }

    @Test fun elNombreDelArchivoConservaLosPuntosDelTitulo() {
        assertEquals("Mr. Big.mp3", nombreSeguro("", "audio/mpeg", "Mr. Big"))
        assertEquals("tema.FLAC", nombreSeguro("tema.FLAC", "audio/flac", ""))
        assertEquals("a_b.ogg", nombreSeguro("a/b", "audio/ogg", ""))
    }

    @Test fun sinEspacioNoSeInsisteYUnCorteDeRedSi() {
        assertTrue(esPermanente(IOException("write failed: ENOSPC (No space left on device)")))
        assertTrue(esPermanente(IOException("fallo", RuntimeException("ENOSPC"))))
        assertFalse(esPermanente(IOException("La conexión se cortó")))
    }
}
