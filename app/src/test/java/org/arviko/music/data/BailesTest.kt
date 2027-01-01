package org.arviko.music.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class BailesTest {
    private fun cancion(artista: String, titulo: String = "Tema", id: Long = 7) = Song(id, titulo, artista, "Disco", 1, 200_000)

    @Test fun laEtiquetaDiceElBaile() {
        val casos = mapOf(
            Baile.Rap to listOf("Rap", "HIP-HOP", "Hip Hop/Rap", "Trap Latino", "drill", "(7)", "15", "(15)Rap", "Pop; Hip-Hop"),
            Baile.Reggaeton to listOf("Reggaetón", "REGGAETON", "Reparto", "Cubatón", "Urbano latino", "Dembow", "Latin/Reggaeton"),
            Baile.Electronica to listOf("Electrónica", "House", "Techno", "EDM", "Trance", "Dance", "(18)", "Drum & Bass", "Pop, Dance"),
            Baile.Rock to listOf("Rock", "Heavy Metal", "Punk", "Grunge", "Alternativo", "Rock & Roll", "17", "(17)", "(9)Metal", "Pop/Rock"),
            Baile.Balada to listOf("Balada", "Bolero", "Romántica", "Baladas", "(116)"),
            Baile.Salsa to listOf("Salsa", "Son", "Son cubano", "Timba", "Merengue", "Bachata", "Cumbia", "143"),
            Baile.Normal to listOf("", "Pop", "K-Pop", "(13)", "13", "Desconocido", "Personal", "Songs", "Jazz", "(255)", "999", "Clásica", "Rapsodia"),
        )
        for ((b, etiquetas) in casos) for (e in etiquetas) assertEquals("«$e»", b, baileDeGenero(e))
        assertEquals(Baile.Normal, baileDeGenero(null))
    }

    @Test fun mandaLaCancionLuegoElArtistaYLuegoLaEtiqueta() {
        val s = cancion("Maxxo* & Otro")
        assertEquals(Baile.Rock, queBaile(s, BailesElegidos(), "Rock"))
        assertEquals(Baile.Rap, queBaile(s, BailesElegidos(artistas = mapOf("maxxo" to "Rap")), "Rock"))
        assertEquals(Baile.Salsa, queBaile(s, BailesElegidos(mapOf(7L to "Salsa"), mapOf("maxxo" to "Rap")), "Rock"))
        assertEquals("automática solo para esta", Baile.Rock, queBaile(s, BailesElegidos(mapOf(7L to AUTOMATICO), mapOf("maxxo" to "Rap")), "Rock"))
        assertEquals("«Normal» también se puede elegir", Baile.Normal, queBaile(s, BailesElegidos(mapOf(7L to "Normal")), "Rock"))
        assertEquals("un nombre de otra versión no rompe nada", Baile.Rock, queBaile(s, BailesElegidos(mapOf(7L to "Tango")), "Rock"))
    }

    @Test fun lasEleccionesSeGuardanYLaCopiaNoPisaLoDeAqui() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Bailes.init(app)
        val s = cancion("Aranda"); val sola = cancion("Artista desconocido", id = 9)
        Bailes.elegir(s, Baile.Rock, soloEsta = false); Bailes.elegir(sola, Baile.Rap, soloEsta = false)
        Bailes.init(app)
        assertEquals(mapOf("aranda" to "Rock"), Bailes.elegidos.value.artistas)
        assertEquals("sin artista, solo la canción", mapOf(9L to "Rap"), Bailes.elegidos.value.canciones)
        Bailes.sumar(mapOf(9L to "Salsa", 10L to "Balada", 11L to "Cualquiera"), mapOf("aranda" to "Rap", "maxxo" to "Rap"))
        assertEquals(mapOf(9L to "Rap", 10L to "Balada"), Bailes.elegidos.value.canciones)
        assertEquals(mapOf("aranda" to "Rock", "maxxo" to "Rap"), Bailes.elegidos.value.artistas)
        Bailes.elegir(s, null, soloEsta = false)
        Bailes.init(app)
        assertFalse("aranda" in Bailes.elegidos.value.artistas)
        assertTrue(Bailes.tocaEnsenarElAviso()); assertFalse(Bailes.tocaEnsenarElAviso())
    }

    @Test fun elBaileDeUnaCancionSinGuardarNoSobreviveALaSesion() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.getSharedPreferences("bailes", 0).edit().clear().putString("cancion.-3", "Rock").commit()
        Bailes.init(app)
        assertTrue("lo que quedó guardado antes tampoco vale", Bailes.elegidos.value.canciones.isEmpty())
        val deTelegram = cancion("Aranda", id = -2)
        Bailes.elegir(deTelegram, Baile.Salsa, soloEsta = true)
        assertEquals(mapOf(-2L to "Salsa"), Bailes.elegidos.value.canciones)
        Bailes.init(app)
        assertTrue(Bailes.elegidos.value.canciones.isEmpty())
    }

    @Test fun losBailesVanEnLaCopia() {
        val d = DatosCopia(listOf(CancionCopia("/a.mp3", "A", "B", 1)), emptyList(), emptyList(), emptyList(), emptyList(), null, mapOf(0 to "Rock", 5 to "Rap"), mapOf("maxxo" to "Rap"))
        val leida = FormatoCopia.leer(FormatoCopia.escribir(d))
        assertEquals("la que no existe se descarta", mapOf(0 to "Rock"), leida.bailes)
        assertEquals(mapOf("maxxo" to "Rap"), leida.bailesDeArtistas)
        assertTrue("una copia de antes se lee igual", FormatoCopia.leer(FormatoCopia.escribir(d.copy(bailes = emptyMap(), bailesDeArtistas = emptyMap()))).bailes.isEmpty())
    }

    private fun quienes(s: Song) = frasesDe(s).map { it.nombres.first() }

    @Test fun reconoceAlArtistaPorSuNombreEntero() {
        for (a in listOf("Maxxo", "MAXXO", "Maxxo*", " maxxo ", "Máxxo", "Maxxo* & Otro", "Otro feat. Maxxo", "Otro, Maxxo x Otro", "Otro ft Maxxo*", "Otro/Maxxo", "Otro y Maxxo")) assertEquals("«$a»", listOf("Maxxo"), quienes(cancion(a)))
        for (a in listOf("Maxxon", "DJ Maxxoide", "Max", "DJ Maxxo", "", "Artista desconocido")) assertTrue("«$a»", quienes(cancion(a)).isEmpty())
        assertEquals(listOf("Maxxo"), quienes(cancion("Otro", "Tema (feat. Maxxo)")))
        assertEquals(listOf("Maxxo"), quienes(cancion("Artista desconocido", "Maxxo - Tema")))
        assertEquals(listOf("Chezca Zana"), quienes(cancion("checa zana"))); assertEquals(listOf("Chezca Zana"), quienes(cancion("Chezca Zana")))
        assertEquals(listOf("TIGUEREKE"), quienes(cancion("Unedukated"))); assertEquals(listOf("TIGUEREKE"), quienes(cancion("UNEDUCATED ft Leryko Smbll"))); assertEquals(listOf("TIGUEREKE"), quienes(cancion("Uneducated"))); assertEquals(listOf("TIGUEREKE"), quienes(cancion("TIGUEREKE x UNEDUKATED")))
        assertEquals(listOf("Aranda", "Maxxo"), quienes(cancion("Maxxo, Aranda")))
        for (x in listOf("Shxn", "Shxn 𖤐", "Shxn𖤐", "SHXN", "𖤐 shxn 𖤐", "Otro feat. Shxn 𖤐", "Shxn 𖤐 x Otro")) assertEquals("«$x»", listOf("Shxn"), quienes(cancion(x)))
    }

    @Test fun diceUnaCadaDiezMinutosYNoRepiteLaUltima() {
        val d = DiceDeArtistas(Random(4)); val s = cancion("Unedukated")
        var antes = ""; val dichas = HashSet<String>()
        for (i in 0 until 60) {
            val t = i * DESCANSO_DE_FRASE_MS
            val f = d.alSonar(s, t)!!
            assertNotEquals(antes, f); antes = f; dichas += f
            assertNull("tiene que descansar", d.alSonar(s, t + DESCANSO_DE_FRASE_MS - 1))
            assertFalse(f in d.alTocar(s))
        }
        assertEquals(setOf("El Ghostemane de Cuba", "MANZANEO MANZANEO MANZANEO", "*****/Insomnia", "Sálvame", "Siempre mentí"), dichas)
        assertNull(d.alSonar(cancion("Nadie"), 0))
        assertNotNull("los dos juntos: sale uno", DiceDeArtistas().alSonar(cancion("Maxxo & Aranda"), 0))
    }
}
