package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.arviko.music.data.Library
import org.arviko.music.data.Song
import org.arviko.music.data.TelegramSong
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SesionYUtilTest {
    @Test fun estadosDeAutenticacion() {
        assertEquals(EstadoSesion.PideTelefono, estadoDe(TdApi.AuthorizationStateWaitPhoneNumber()))
        val code = TdApi.AuthorizationStateWaitCode(TdApi.AuthenticationCodeInfo().apply { phoneNumber = "5355" })
        assertEquals(EstadoSesion.PideCodigo("5355"), estadoDe(code))
        assertEquals(EstadoSesion.PideClave2fa("mi pista"), estadoDe(TdApi.AuthorizationStateWaitPassword("mi pista", false, false, "")))
        assertEquals(EstadoSesion.EsperaQr("tg://login?token=x"), estadoDe(TdApi.AuthorizationStateWaitOtherDeviceConfirmation("tg://login?token=x")))
        assertEquals(EstadoSesion.Lista, estadoDe(TdApi.AuthorizationStateReady()))
        assertEquals(EstadoSesion.Cerrando, estadoDe(TdApi.AuthorizationStateLoggingOut()))
        assertTrue(estadoDe(TdApi.AuthorizationStateWaitEmailAddress()) is EstadoSesion.NoSoportado)
    }

    @Test fun leeLaEsperaDeFloodWait() {
        assertEquals(37, segundosDeEspera("FLOOD_WAIT_37"))
        assertEquals(5, segundosDeEspera("Too Many Requests: retry after 5"))
        assertNull(segundosDeEspera("PHONE_CODE_INVALID"))
        assertEquals(3600, ErrorTelegram(420, "FLOOD_WAIT_3600").segundosEspera)
    }

    @Test fun esperaLargaSeDevuelveYCortaSeReintenta() = runBlocking {
        val largo = PuertoFalso { error(420, "FLOOD_WAIT_3600") }
        try { largo.enviarRespetandoEspera(TdApi.GetMe()); fail() } catch (e: ErrorTelegram) { assertEquals(3600, e.segundosEspera) }
        assertEquals(1, largo.enviados.size)

        var n = 0
        val corto = PuertoFalso { if (n++ == 0) error(429, "Too Many Requests: retry after 0") else TdApi.Ok() }
        corto.enviarRespetandoEspera(TdApi.LogOut())
        assertEquals(2, corto.enviados.size)
    }

    @Test fun errorQueNoEsEsperaNoSeReintenta() = runBlocking {
        val p = PuertoFalso { error(400, "PHONE_CODE_INVALID") }
        try { p.enviarRespetandoEspera(TdApi.LogOut()); fail() } catch (e: ErrorTelegram) { assertEquals(400, e.codigo) }
        assertEquals(1, p.enviados.size)
    }

    @Test fun redLibreEsWifiOCableSinMedida() {
        assertTrue(esRedLibre(wifi = true, ethernet = false, medida = false))
        assertTrue(esRedLibre(wifi = false, ethernet = true, medida = false))
        assertFalse(esRedLibre(wifi = true, ethernet = false, medida = true))
        assertFalse(esRedLibre(wifi = false, ethernet = false, medida = false))
    }

    @Test fun nombresDeArchivoSeguros() {
        assertEquals("Tema.mp3", nombreSeguro("Tema.mp3", "audio/mpeg", "Tema"))
        assertEquals("a_b.m4a", nombreSeguro("a/b.m4a", "audio/mp4", "x"))
        assertEquals("Sin ext.ogg", nombreSeguro("Sin ext", "audio/ogg", "x"))
        assertEquals("Titulo.mp3", nombreSeguro("", "", "Titulo"))
    }

    @Test fun listaDeCanalSinRepetidosYEnOrden() {
        fun fila(msg: Long, song: Long) = TelegramSong(9, msg, song, "t", "a", 1000, null, 0)
        assertEquals(listOf(11L, 12L, 10L), idsParaLista(listOf(fila(3, 10), fila(1, 11), fila(2, 12), fila(4, 11))))
    }

    @Test fun cancionesDeTelegramLlevanSusDatosYPortada() {
        val escaneadas = listOf(Song(1, "x", "y", "", 0, 1000), Song(2, "Otra", "Z", "", 0, 1000))
        val origen = listOf(TelegramSong(9, 5, 1, "Título real", "Artista real", 1000, "/f/p.jpg", 0))
        val r = Library.withTelegramData(escaneadas, origen)
        assertEquals("Título real", r[0].title)
        assertEquals("/f/p.jpg", r[0].coverPath)
        assertTrue(r[0].fromTelegram)
        assertEquals("Otra", r[1].title)
        assertFalse(r[1].fromTelegram)
    }
}
