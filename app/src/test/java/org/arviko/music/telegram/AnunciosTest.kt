package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnunciosTest {
    private fun mensaje(contenido: TdApi.MessageContent) = TdApi.SponsoredMessage().apply {
        messageId = 9; title = "Canal amigo"; content = contenido; buttonText = "Ver canal"
        sponsor = TdApi.AdvertisementSponsor().apply { url = "https://t.me/amigo"; info = "Amigo S.A." }; additionalInfo = ""
    }
    private fun texto(t: String) = TdApi.MessageText().apply { text = TdApi.FormattedText(t, arrayOf()) }

    @Test fun seLeeSeVeYSeAbre() = runBlocking {
        val p = PuertoFalso { f -> if (f is TdApi.GetChatSponsoredMessages) TdApi.SponsoredMessages().apply { messages = arrayOf(mensaje(texto("Ven"))) } else TdApi.Ok() }
        val repo = RepoAnuncios(p)
        val a = repo.de(5)!!
        assertEquals(AnuncioTg(5, 9, "Canal amigo", "Ven", "Ver canal", "https://t.me/amigo", "Amigo S.A.", false, null), a)
        repo.visto(a); repo.abierto(a)
        assertEquals(listOf(9L), p.de<TdApi.ViewMessages>().single().messageIds.toList())
        assertEquals(9L, p.de<TdApi.ClickChatSponsoredMessage>().single().messageId)
    }

    @Test fun sinAnunciosOConErrorElCanalSeVeIgual() = runBlocking {
        assertNull(RepoAnuncios(PuertoFalso { TdApi.SponsoredMessages().apply { messages = arrayOf() } }).de(5))
        assertNull(RepoAnuncios(PuertoFalso { error(400, "CHAT_INVALID") }).de(5))
    }

    @Test fun soloLasPaginasDeTelegramSeAbrenSinPreguntar() {
        listOf("https://t.me/x", "https://fragment.com/a", "https://core.telegram.org/x", "tg://resolve?domain=x").forEach { assertTrue(it, esDeTelegram(it)) }
        listOf("https://t.me.malo.com/x", "https://malot.me", "http://t.me/x", "https://ejemplo.com/?t.me", "").forEach { assertFalse(it, esDeTelegram(it)) }
    }
}
