package org.arviko.music.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicaUiTest {
    private fun audio(id: Long, bytes: Long, chat: Long = 1) = AudioTg(chat, id, "T$id", "A", 100, "$id.mp3", "audio/mpeg", bytes, id.toInt(), null, null, 0)

    @Test fun cuentaAtras() {
        assertEquals("0 s", textoEspera(-3))
        assertEquals("45 s", textoEspera(45))
        assertEquals("1 min 05 s", textoEspera(65))
        assertEquals("2 h 03 min", textoEspera(2 * 3600 + 3 * 60 + 40))
        assertEquals(3, segundosRestantes(10_000, 7_001))
        assertEquals(0, segundosRestantes(10_000, 12_000))
    }

    @Test fun errorDeEsperaTraeSegundos() {
        val u = errorParaMostrar(ErrorTelegram(420, "FLOOD_WAIT_300"))
        assertEquals(300, u.segundosEspera)
        assertEquals(null, errorParaMostrar(ErrorTelegram(400, "PHONE_CODE_INVALID")).segundosEspera)
    }

    @Test fun mensajesDeError() {
        assertTrue(errorParaMostrar(ErrorTelegram(400, "PHONE_NUMBER_INVALID")).texto.contains("número"))
        assertEquals("El código no es correcto.", errorParaMostrar(ErrorTelegram(400, "PHONE_CODE_INVALID")).texto)
        assertEquals("La clave no es correcta.", errorParaMostrar(ErrorTelegram(400, "PASSWORD_HASH_INVALID")).texto)
        assertTrue(errorParaMostrar(java.io.IOException("x")).texto.contains("internet"))
    }

    @Test fun soloCulpaAlInternetCuandoEsElInternet() {
        for (e in listOf(ErrorTelegram(400, "Chat not found"), ErrorTelegram(401, "Unauthorized"), ErrorTelegram(500, "Internal"), ErrorTelegram(400, "MSG_ID_INVALID")))
            assertFalse(e.message, "internet" in errorParaMostrar(e).texto)
        assertEquals(4, listOf(400 to "Chat not found", 401 to "Unauthorized", 500 to "Internal", 400 to "MSG_ID_INVALID").map { (c, m) -> errorParaMostrar(ErrorTelegram(c, m)).texto }.distinct().size)
        assertTrue("internet" in errorParaMostrar(ErrorTelegram(0, "La descarga no terminó")).texto)
    }

    @Test fun tamanos() {
        assertEquals("1 KB", bytesLegibles(10))
        assertEquals("500 KB", bytesLegibles(500 * 1024L))
        assertEquals("4,0 MB", bytesLegibles(4 * 1024 * 1024L))
        assertEquals("1,50 GB", bytesLegibles(1536L * 1024 * 1024))
    }

    @Test fun totalDeLoElegido() {
        val l = listOf(audio(1, 2 * 1048576L), audio(2, 3 * 1048576L))
        assertEquals(5 * 1048576L, tamanoTotal(l))
        assertEquals("≈ 5,0 MB", textoTamanoTotal(l))
        assertEquals("≈ 5,0 MB o más", textoTamanoTotal(l + audio(3, 0)))
        assertEquals("≈ 1 KB", textoTamanoTotal(emptyList()))
    }

    @Test fun buscadorIgnoraMayusculasYAcentos() {
        val chats = listOf("Música Cubana", "Salsa Hits", "Reparto").mapIndexed { i, t -> ChatTg(i.toLong(), t, TipoChat.CANAL, null, null) }
        assertEquals(3, filtrarChats(chats, "  ").size)
        assertEquals(listOf("Música Cubana"), filtrarChats(chats, "musica").map { it.titulo })
        assertEquals(listOf("Salsa Hits"), filtrarChats(chats, "HITS").map { it.titulo })
        assertTrue(filtrarChats(chats, "zzz").isEmpty())
    }

    @Test fun inicial() {
        assertEquals("M", inicialDe("  música"))
        assertEquals("5", inicialDe("🎵 5 estrellas"))
        assertEquals("#", inicialDe("🎵"))
    }

    @Test fun soloSeEligeLoQueFalta() {
        val a = listOf(audio(1, 1), audio(2, 1), audio(3, 1, chat = 9))
        val ya = setOf(ClaveAudio(1, 2), ClaveAudio(2, 3))
        assertEquals(listOf(1L, 3L), elegiblesParaBajar(a, ya).map { it.mensajeId })
    }

    @Test fun avisoDeDatosSoloSinWifiYSinConfirmar() {
        assertEquals(AntesDeBajar.BAJAR, antesDeBajar(hayWifi = true, datosConfirmados = false))
        assertEquals(AntesDeBajar.PEDIR_CONFIRMACION_DATOS, antesDeBajar(hayWifi = false, datosConfirmados = false))
        assertEquals(AntesDeBajar.BAJAR, antesDeBajar(hayWifi = false, datosConfirmados = true))
    }

    @Test fun permisoDeEscrituraSoloEnAndroid8y9() {
        assertFalse(hacePermisoDeEscritura(25, false))
        assertTrue(hacePermisoDeEscritura(26, false))
        assertTrue(hacePermisoDeEscritura(28, false))
        assertFalse(hacePermisoDeEscritura(28, true))
        assertFalse(hacePermisoDeEscritura(29, false))
    }

    @Test fun telefonos() {
        assertEquals("+5355512345", normalizarTelefono("+53 555-12345"))
        assertEquals("+5355512345", normalizarTelefono("(53) 55512345"))
        assertNull(normalizarTelefono("12345"))
        assertNull(normalizarTelefono("abc 5355512345"))
        assertNull(normalizarTelefono(""))
    }
}
