package org.arviko.music.data

import kotlinx.coroutines.runBlocking
import org.arviko.music.acerca.Artista
import org.arviko.music.acerca.ArtistasRecomendados
import org.arviko.music.acerca.Enlaces
import org.arviko.music.acerca.Muestra
import org.arviko.music.acerca.Respuesta
import org.arviko.music.ui.ComoSeOye
import org.arviko.music.ui.comoSeOye
import org.arviko.music.ui.hayQueAvisarDeDatos
import org.arviko.music.ui.pesoDeMuestra
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArtistasRecomendadosTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun lista(vararg filas: String) = """{"artistas":[${filas.joinToString(",")}]}"""
    private fun uno(campos: String) = ArtistasRecomendados.interpretar(lista("""{"nombre":"Uno","telegram":"https://t.me/canal_uno",$campos}"""))!!.single()

    @Test fun laListaDeLaAppYLaDeLaWebSonIgualesYValen() {
        val a = app.assets.open("artistas.json").bufferedReader().readText()
        val web = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "lanzamiento/music/artistas.json") }.firstOrNull { it.exists() }
        // La copia pública del código no lleva la carpeta de lanzamiento.
        web?.let { assertEquals(it.readText(), a) }
        val todos = ArtistasRecomendados.interpretar(a)!!
        val s = todos.single { it.nombre.startsWith("Shxn") }
        assertEquals("shxnmusic", s.canal); assertEquals(Enlaces.WEB + "music/artistas/shxn.jpg", s.foto)
        assertEquals("https://youtube.com/@shxn___", s.youtube); assertEquals("https://open.spotify.com/artist/320xKtIsJT3WZlqmsWOARo", s.spotify)
        assertNull(s.instagram); assertEquals(listOf("BYE </3", "Poeta", "cascanueces"), s.muestras.map { it.titulo })
        val u = todos.single { it.nombre == "UNEDUKATED" }
        assertEquals("UNEDUKATED", u.nombre); assertEquals("uneducat3d", u.canal)
        assertEquals("https://youtube.com/@unedukateddd", u.youtube); assertEquals("https://instagram.com/unedukated_", u.instagram)
        assertEquals(Enlaces.WEB + "music/artistas/unedukated.jpg", u.foto)
        assertEquals(listOf("RANGO", "MALDITO", "*****/INSOMNIA"), u.muestras.map { it.titulo })
        if (web != null) for (m in u.muestras + s.muestras) assertEquals(File(web.parentFile, "muestras/" + m.url.substringAfterLast('/')).length(), m.bytes)
    }

    @Test fun soloValenEnlacesDeEsosSitios() {
        for (malo in listOf("http://t.me/canal", "https://t.me.otro.com/canal", "https://otro.com/t.me/canal", "https://t.me/+abcdef", "https://t.me/canal?x=1", "javascript:alert(1)", "intent://t.me/canal"))
            assertNull(malo, ArtistasRecomendados.interpretar(lista("""{"nombre":"Uno","telegram":"$malo"}""")))
        for (malo in listOf("http://youtube.com/@a", "https://youtube.com.otro.com/@a", "https://user@youtube.com/@a", "https://youtube.com:99/@a", "https://otro.com/@a")) assertNull(malo, uno(""""youtube":"$malo"""").youtube)
        for (malo in listOf("http://instagram.com/a", "https://instagram.com/a/b", "https://minstagram.com/a")) assertNull(malo, uno(""""instagram":"$malo"""").instagram)
        assertEquals("https://youtu.be/abc", uno(""""youtube":"https://youtu.be/abc"""").youtube)
        for (malo in listOf("http://open.spotify.com/artist/320xKtIsJT3WZlqmsWOARo", "https://open.spotify.com.otro.com/artist/320xKtIsJT3WZlqmsWOARo", "https://open.spotify.com/artist/corto", "https://open.spotify.com/artist/320xKtIsJT3WZlqmsWOARo?si=1")) assertNull(malo, uno(""""spotify":"$malo"""").spotify)
        assertEquals("https://open.spotify.com/artist/320xKtIsJT3WZlqmsWOARo", uno(""""spotify":"https://open.spotify.com/artist/320xKtIsJT3WZlqmsWOARo"""").spotify)
    }

    @Test fun lasFotosYLasMuestrasSonSoloDeNuestraWeb() {
        for (malo in listOf("https://otro.com/a.jpg", "../a.jpg", "a.svg", "a/b.jpg", "http://" + Enlaces.WEB.substringAfter("//") + "music/artistas/a.jpg")) assertNull(malo, uno(""""foto":"$malo"""").foto)
        val m = uno(""""muestras":[{"titulo":"A","archivo":"a.mp3","bytes":3400000},{"titulo":"B","archivo":"https://otro.com/b.mp3"},{"titulo":"C","archivo":"../c.mp3"},{"titulo":"","archivo":"d.mp3"},{"titulo":"E","archivo":"e.exe"},{"titulo":"F","archivo":"f.m4a"},{"titulo":"G","archivo":"g.mp3"},{"titulo":"H","archivo":"h.mp3"}]""").muestras
        assertEquals(listOf("A", "F", "G"), m.map { it.titulo })
        assertEquals(Enlaces.WEB + "music/muestras/a.mp3", m[0].url)
        assertEquals("3,4 MB", pesoDeMuestra(m[0].bytes)); assertEquals("", pesoDeMuestra(m[1].bytes))
        assertFalse(ArtistasRecomendados.esMuestra("https://otro.com/music/muestras/a.mp3"))
    }

    @Test fun unaFilaMalaNoRompeLasDemas() {
        val l = ArtistasRecomendados.interpretar(lista("""{"nombre":""}""", "7", """{"nombre":"Bien","telegram":"https://t.me/bien"}""", """{"nombre":"bien","telegram":"https://t.me/otro"}"""))!!
        assertEquals(listOf("Bien"), l.map { it.nombre })
        for (roto in listOf(null, "", "<html>", "[]", "{}", """{"artistas":5}""")) assertNull(roto, ArtistasRecomendados.interpretar(roto))
        assertEquals(emptyList<Artista>(), ArtistasRecomendados.interpretar(lista()))
    }

    @Test fun siLaWebFallaSeQuedaLaDeAntes() = runBlocking {
        val buena = lista("""{"nombre":"Uno","telegram":"https://t.me/canal_uno","foto":"uno.jpg"}""")
        val pedidos = ArrayList<String>()
        ArtistasRecomendados.ponerAlDia(app) { url, _, _ -> pedidos += url; Respuesta(200, if (url.endsWith("jpg")) byteArrayOf(1, 2) else buena.toByteArray(), 0) }
        assertEquals("Uno", ArtistasRecomendados.lista.value.single().nombre)
        assertTrue(ArtistasRecomendados.archivoDe(app, ArtistasRecomendados.lista.value.single())!!.exists())
        ArtistasRecomendados.ponerAlDia(app) { _, _, _ -> Respuesta(200, "<html>portal del wifi".toByteArray(), 0) }
        ArtistasRecomendados.ponerAlDia(app) { _, _, _ -> Respuesta(200, null, 0) }
        ArtistasRecomendados.ponerAlDia(app) { _, _, _ -> throw IOException("sin red") }
        ArtistasRecomendados.leer(app)
        assertEquals("Uno", ArtistasRecomendados.lista.value.single().nombre)
        assertEquals(2, pedidos.size)
    }

    @Test fun elOrdenCambiaCadaDiaPeroNoDentroDelDia() {
        val l = (1..9).map { Artista("A$it") }
        assertEquals(ArtistasRecomendados.delDia(l, 5), ArtistasRecomendados.delDia(l, 5))
        assertTrue((1L..5L).map { ArtistasRecomendados.delDia(l, it) }.toSet().size > 1)
    }

    @Test fun losTresCasosDeEscuchar() {
        val a = Artista("Uno", telegram = "https://t.me/uno_canal", youtube = "https://youtube.com/@uno")
        val con = a.copy(muestras = listOf(Muestra("A", "x")))
        assertEquals(ComoSeOye.Canal, comoSeOye(con, true)); assertEquals(ComoSeOye.Canal, comoSeOye(a, true))
        assertEquals(ComoSeOye.Muestras, comoSeOye(con, false)); assertEquals(ComoSeOye.YouTube, comoSeOye(a, false))
        assertEquals(ComoSeOye.Conectar, comoSeOye(a.copy(youtube = null), false)); assertEquals(ComoSeOye.Muestras, comoSeOye(con.copy(telegram = null), true))
        assertEquals(ComoSeOye.Nada, comoSeOye(Artista("Uno"), true))
    }

    @Test fun conSoloWifiLaMuestraPideDatosSalvoSiYaEstaGuardada() {
        assertTrue(hayQueAvisarDeDatos(soloWifi = true, hayWifi = false, aceptados = false) { false })
        assertFalse(hayQueAvisarDeDatos(false, false, false) { false }); assertFalse(hayQueAvisarDeDatos(true, true, false) { false })
        assertFalse(hayQueAvisarDeDatos(true, false, true) { false }); assertFalse(hayQueAvisarDeDatos(true, false, false) { true })
    }

    @Test fun lasMuestrasNoSeConfundenConOtrasCanciones() {
        val url = Enlaces.WEB + "music/muestras/a.mp3"
        val s = Muestras.poner(Muestra("A", url), "Uno", null); val otra = Muestras.poner(Muestra("B", url + "x"), "Uno", null)
        assertEquals(s.id, Muestras.poner(Muestra("A", url), "Uno", null).id); assertNotEquals(s.id, otra.id)
        assertTrue(s.sinGuardar); assertTrue(Muestras.es(s.id)); assertFalse(Abiertas.es(s.id)); assertFalse(Muestras.es(-2)); assertFalse(Muestras.es(-1_000_000_000_000L)); assertFalse(Muestras.es(5))
        assertNull(org.arviko.music.telegram.SinGuardar.audio(s.id)); assertEquals(url, s.uri.toString()); assertFalse(s.fromTelegram)
    }
}
