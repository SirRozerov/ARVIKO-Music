package org.arviko.music.video

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.arviko.music.data.Settings
import org.arviko.music.data.Volumen
import org.arviko.music.ui.ArvikoTheme
import org.arviko.music.ui.MascotMood
import org.arviko.music.ui.pixeles
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun video(id: Long, ancho: Int = 1920, alto: Int = 1080, rotacion: Int = 0, carpeta: String = "DCIM/Camera", nombre: String = "v$id.mp4") =
    Video(id, nombre, 60_000, 1_000 + id, 100 + id, ancho, alto, carpeta, rotacion = rotacion)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DisenoVideosTest {
    @After fun dejar() { Volumen.puedeAmplificar = true; Volumen.quitarExtra() }

    @Test fun esReelLoQueSeVeMasAltoQueAncho() {
        assertTrue(video(1, 1080, 1920).esReel)
        assertFalse(video(1, 1920, 1080).esReel)
        assertTrue("grabado de pie: el archivo va acostado con 90 grados", video(1, 1920, 1080, 90).esReel)
        assertTrue(video(1, 1920, 1080, 270).esReel)
        assertFalse(video(1, 1920, 1080, 180).esReel)
        assertFalse(video(1, 1080, 1920, 90).esReel)
        assertFalse("cuadrado", video(1, 1080, 1080).esReel)
        for ((w, h) in listOf(0 to 0, 0 to 1920, 1080 to 0)) for (r in listOf(0, 90)) assertFalse("sin medidas $w×$h a $r", video(1, w, h, r).esReel)
    }

    @Test fun conPocosVideosOUnaCarpetaVaLaListaYSiNoLasFilas() {
        val seis = (1..6L).map { video(it, carpeta = "c$it") }
        inicioDeVideos(seis, emptyMap()).run { assertEquals(6, lista.size); assertTrue(carpetas.isEmpty() && reels.isEmpty() && seguir.isEmpty()) }
        val unaCarpeta = (1..30L).map { video(it) }
        inicioDeVideos(unaCarpeta, emptyMap()).run { assertEquals(30, lista.size); assertTrue(carpetas.isEmpty()) }
        val variadas = ordenar((1..7L).map { video(it, if (it == 2L) 720 else 1920, 1080, carpeta = if (it % 2 == 0L) "A" else "B") }, Orden.Fecha)
        inicioDeVideos(variadas, emptyMap()).run {
            assertTrue(lista.isEmpty())
            assertEquals(listOf("B", "A"), carpetas.map { it.nombre })
            assertEquals(listOf(7L, 5L, 3L, 1L), carpetas[0].recientes.map { it.id })
            assertEquals(4, carpetas[0].cuantos)
            assertEquals(listOf(2L), reels.map { it.id })
        }
    }

    @Test fun laPortadaEsLoUltimoAMediasYSiNoHayElMasNuevo() {
        val videos = ordenar((1..8L).map { video(it) }, Orden.Nombre)
        assertEquals(8L, inicioDeVideos(videos, emptyMap()).portada!!.id)
        val vistos = mapOf(2L to avance(30_000, 100_000, 5), 3L to avance(30_000, 100_000, 9), 4L to avance(100_000, 100_000, 20))
        val inicio = inicioDeVideos(videos, vistos)
        assertEquals(3L, inicio.portada!!.id)
        assertEquals("la portada no se repite", listOf(2L), inicio.seguir.map { it.id })
        assertNull(inicioDeVideos(emptyList(), emptyMap()).portada)
    }

    @Test fun laPortadaNoEsUnoYaVisto() {
        val videos = (1..8L).map { video(it) }
        val visto = avance(100_000, 100_000)
        assertEquals(6L, inicioDeVideos(videos, mapOf(8L to visto, 7L to visto)).portada!!.id)
        assertEquals("todos vistos", 8L, inicioDeVideos(videos, videos.associate { it.id to visto }).portada!!.id)
    }

    @Test fun lasCarpetasVanPorSuVideoMasRecienteAunqueSeOrdenePorNombre() {
        val videos = (1..9L).map { video(it, carpeta = "c${it % 3}", nombre = "${9 - it}.mp4") }
        for (orden in Orden.entries) {
            val grupos = porCarpeta(ordenar(videos, orden))
            assertEquals(listOf("c0", "c2", "c1"), grupos.map { it.nombre })
            assertEquals(listOf(9L, 6L, 3L), grupos[0].recientes.map { it.id })
        }
    }

    @Test fun elMosaicoNoDejaHuecos() {
        val v = (1..4L).map { video(it) }
        fun reparto(n: Int) = mosaico(v.take(n)).map { c -> c.map { it.id } }
        assertEquals(listOf(listOf(1L)), reparto(1))
        assertEquals(listOf(listOf(1L), listOf(2L)), reparto(2))
        assertEquals(listOf(listOf(1L), listOf(2L, 3L)), reparto(3))
        assertEquals("se lee por filas", listOf(listOf(1L, 3L), listOf(2L, 4L)), reparto(4))
    }

    @Test fun elTituloVaSinLaExtension() {
        assertEquals("Vuelta por La Habana", video(1, nombre = "Vuelta por La Habana.mp4").titulo)
        assertEquals("v1.2", video(1, nombre = "v1.2.MKV").titulo)
        assertEquals("Fiesta 3.5", video(1, nombre = "Fiesta 3.5").titulo)
        assertEquals(".mp4", video(1, nombre = ".mp4").titulo)
    }

    @Test fun elOrdenSeDiceConPalabras() {
        assertEquals("Recientes", nombreDeOrden(Orden.Fecha, false))
        assertEquals("Antiguos", nombreDeOrden(Orden.Fecha, true))
        assertEquals("Tamaño", nombreDeOrden(Orden.Tamano, true))
    }

    @Test fun repartoDeLaPantalla() {
        assertEquals(Forma.DePie, formaDe(vertical = false, 1080, 2400, completa = false, flotante = false))
        assertEquals(Forma.Encima, formaDe(vertical = false, 1080, 2400, completa = true, flotante = false))
        assertEquals(Forma.Encima, formaDe(vertical = false, 2400, 1080, completa = false, flotante = false))
        assertEquals(Forma.Vertical, formaDe(vertical = true, 1080, 2400, completa = false, flotante = false))
        assertEquals(Forma.Encima, formaDe(vertical = true, 2400, 1080, completa = false, flotante = false))
        assertEquals(Forma.Flotante, formaDe(vertical = true, 300, 500, completa = true, flotante = true))
    }

    @Test fun elVerticalSoloSeRecortaUnPoco() {
        assertEquals(Ajuste.Rellenar, ajusteDeReel(1080, 1920, 1080, 2400))
        assertEquals("tres cuartos perdería demasiado", Ajuste.Ajustar, ajusteDeReel(1080, 1440, 1080, 2400))
        assertEquals(Ajuste.Rellenar, ajusteDeReel(0, 0, 1080, 2400))
    }

    @Test fun deslizarEntreReels() {
        fun paso(corrido: Float, rapidez: Float = 0f, anterior: Boolean = true, siguiente: Boolean = true) = pasoAlSoltar(corrido, rapidez, 1000f, anterior, siguiente)
        assertEquals("arriba, el siguiente", 1, paso(-300f))
        assertEquals("abajo, el anterior", -1, paso(300f))
        assertEquals(0, paso(-100f))
        assertEquals("corto pero rápido", 1, paso(-60f, -1500f))
        assertEquals("se arrepintió y volvió", 0, paso(-300f, 1500f))
        assertEquals("en el primero", 0, paso(500f, 3000f, anterior = false))
        assertEquals("en el último", 0, paso(-500f, -3000f, siguiente = false))
        assertEquals(0, pasoAlSoltar(-300f, 0f, 0f, true, true))
    }

    @Test fun enLosExtremosLaImagenApenasCede() {
        assertEquals(-400f, corridoDe(-400f, 1000f, true, true), 0f)
        assertEquals(-1000f, corridoDe(-5000f, 1000f, true, true), 0f)
        assertEquals(60f, corridoDe(900f, 1000f, hayAnterior = false, haySiguiente = true), 0.01f)
        assertEquals(-60f, corridoDe(-900f, 1000f, hayAnterior = true, haySiguiente = false), 0.01f)
    }

    @Test fun losReelsSeRecorrenEnElOrdenDeLaLista() {
        val reels = ordenar(listOf(video(1, 9, 16), video(2), video(3, 16, 9, 90), video(4, 9, 16)), Orden.Fecha).filter { it.esReel }
        assertEquals(listOf(4L, 3L, 1L), reels.map { it.id })
        assertEquals(listOf(1L, 3L, 4L), ordenar(reels, Orden.Fecha, alReves = true).map { it.id })
    }

    @Test fun laPosturaDelTelefono() {
        assertTrue(yaEstaAsi(90, true)); assertTrue(yaEstaAsi(270, true)); assertFalse(yaEstaAsi(0, true))
        assertTrue(yaEstaAsi(350, false)); assertTrue(yaEstaAsi(5, false)); assertFalse(yaEstaAsi(90, false))
        assertFalse("sobre la mesa", yaEstaAsi(-1, false))
    }

    @Test fun escenaDeArvikoEnCadaEstado() {
        assertEquals(MascotMood.Popcorn, escenaDelReproductor(sonando = true, terminado = false, conError = false))
        assertEquals(MascotMood.Sleeping, escenaDelReproductor(sonando = false, terminado = false, conError = false))
        assertEquals(MascotMood.Clapping, escenaDelReproductor(sonando = false, terminado = true, conError = false))
        assertEquals(MascotMood.Sad, escenaDelReproductor(sonando = true, terminado = false, conError = true))
        assertEquals(MascotMood.Clapper, escenaDeLaLista(conClaqueta = true, sinAnimaciones = false))
        assertEquals(MascotMood.Popcorn, escenaDeLaLista(conClaqueta = false, sinAnimaciones = false))
        assertEquals("quieta desde el principio", MascotMood.Popcorn, escenaDeLaLista(conClaqueta = true, sinAnimaciones = true))
    }

    @Test fun lasEscenasNuevasSonLasDelDibujo() {
        val lineas = javaClass.classLoader!!.getResource("arviko-video-fotogramas.txt")!!.readText().trim().lines()
        assertEquals(MascotMood.Popcorn.fotogramas + MascotMood.Clapper.fotogramas, lineas.size)
        lineas.forEach { l ->
            val partes = l.split(' ')
            val esperado = partes.drop(2).associate { p -> p.split(',').let { (x, y, c) -> (x.toInt() to y.toInt()) to c } }
            val dibujado = pixeles(MascotMood.valueOf(partes[0]), partes[1].toInt()).entries
                .associate { (k, c) -> ((k shr 32).toInt() to (k and 0xffffffff).toInt()) to "%06X".format(c.toArgb() and 0xffffff) }
            assertEquals("${partes[0]} ${partes[1]}", esperado, dibujado)
        }
    }

    @Test fun conElDedoNoSeCruzaDeCienDeUnaVez() {
        assertEquals(100, nivelAlDeslizar(1f, 60))
        assertEquals(300, nivelAlDeslizar(1f, 100))
        assertEquals(200, nivelAlDeslizar(Volumen.sitio(200), 100))
        assertEquals(50, nivelAlDeslizar(Volumen.sitio(50), 300))
    }

    @Test fun laGananciaEsLaDeLaMusica() {
        assertEquals(0, gananciaPara(100))
        assertEquals(0, gananciaPara(40))
        assertEquals(602, gananciaPara(200))
        assertEquals(954, gananciaPara(300))
    }

    @Test fun volumenPorEncimaDeCienEnUnVideo() {
        val app = RuntimeEnvironment.getApplication()
        Settings.init(app)
        Settings.setVolumenAvisoAceptado(true)
        Volumen.fijar(app, 200)
        assertEquals(200, Volumen.extra.value)
        assertEquals(200, Volumen.nivel.value)
        Realce.alSalir(100)
        assertEquals("la música no hereda la del video", 100, Volumen.extra.value)

        Volumen.fijar(app, 100)
        Realce.alSalir(300)
        assertEquals("bajarlo en el video no lo vuelve a subir al salir", 100, Volumen.extra.value)

        Volumen.fijar(app, 200)
        Volumen.noSePuedeAmplificar()
        assertEquals(100, Volumen.nivel.value)
        Volumen.fijar(app, 300)
        assertEquals("sin amplificador nunca enseña más de 100", 100, Volumen.nivel.value)
        assertEquals(100, Volumen.extra.value)
        assertFalse(Volumen.pideAviso.value)
        Realce.alSalir(100)
        Volumen.fijar(app, 200)
        assertEquals("la música sí puede", 200, Volumen.nivel.value)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h780dp-xhdpi")
class ListaNuevaTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val videos = (1..9L).map { video(it, if (it <= 3) 1080 else 1920, if (it <= 3) 1920 else 1080, carpeta = if (it % 2 == 0L) "DCIM/Camera" else "Movies/WhatsApp") }
    private val vista by lazy { VistaVideos(app) }

    @Before fun preparar() { Settings.init(app); app.getSharedPreferences("videos_vista", 0).edit().clear().commit() }

    private fun poner(lista: List<Video> = videos, a: AccionesLista = AccionesLista()) =
        regla.setContent { ArvikoTheme { ListaDeVideos(vista, AccesoVideos.Todo, lista, emptyMap(), a) } }

    @Test fun borrarSeVeCompletoConLetraGrande() {
        RuntimeEnvironment.setFontScale(1.6f)
        vista.seleccion = setOf(1L, 2L)
        poner()
        val raiz = regla.onRoot().getUnclippedBoundsInRoot()
        for (n in listOf("Compartir", "Música", "Visto", "No visto", "Borrar", "Seleccionar todo")) {
            val b = regla.onNodeWithText(n).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$n se sale: $b", b.left >= raiz.left && b.right <= raiz.right)
        }
        RuntimeEnvironment.setFontScale(1f)
    }

    @Test fun seleccionarTodoDentroDeUnaCarpetaNoSaleDeElla() {
        vista.carpeta = "DCIM/Camera"
        vista.seleccion = setOf(2L)
        poner()
        regla.onNodeWithText("Seleccionar todo").performClick()
        assertEquals(setOf(2L, 4L, 6L, 8L), vista.seleccion)
        assertEquals("DCIM/Camera", vista.carpeta)
    }

    @Test fun reelsAbreSoloLosReels() {
        var abiertos = emptyList<Long>() to -1
        poner(a = AccionesLista(abrir = { l, i, _ -> abiertos = l.map { it.id } to i }))
        regla.onAllNodesWithText("Reels").onFirst().performClick()
        regla.onNodeWithText("3 videos").assertIsDisplayed()
        regla.onNodeWithContentDescription("v2").performClick()
        assertEquals(listOf(3L, 2L, 1L) to 1, abiertos)
    }

    @Test fun losReelsPorCarpetaNoSalenDeEllaYSeRecuerda() {
        var abiertos = emptyList<Long>() to -1
        poner(a = AccionesLista(abrir = { l, i, _ -> abiertos = l.map { it.id } to i }))
        regla.onAllNodesWithText("Reels").onFirst().performClick()
        regla.onNodeWithContentDescription("Reels por carpetas").performClick()
        regla.onNodeWithContentDescription("Camera, 1 reel").assertIsDisplayed()
        regla.onNodeWithContentDescription("WhatsApp, 2 reels").performClick()
        regla.onNodeWithContentDescription("v2").assertDoesNotExist()
        regla.onNodeWithContentDescription("v1").performClick()
        assertEquals(listOf(3L, 1L) to 1, abiertos)
        assertTrue("no se recordó", VistaVideos(app).reelsPorCarpeta)
        regla.onNodeWithContentDescription("Volver").performClick()
        regla.onNodeWithContentDescription("Todos los reels juntos").performClick()
        regla.onNodeWithContentDescription("v2").performClick()
        assertEquals(listOf(3L, 2L, 1L) to 1, abiertos)
        assertFalse(VistaVideos(app).reelsPorCarpeta)
    }

    @Test fun seleccionarTodoEnReelsPorCarpetasEnsenaLoElegido() {
        vista.seccion = Seccion.Reels
        vista.reelsPorCarpeta = true
        poner()
        regla.onNodeWithContentDescription("Ordenar y elegir").performClick()
        regla.onNodeWithText("Por nombre").assertDoesNotExist()
        regla.onNodeWithText("Seleccionar todo").performClick()
        assertEquals(setOf(1L, 2L, 3L), vista.seleccion)
        assertFalse(vista.reelsPorCarpeta)
    }

    @Test fun losReelsVanDelMasNuevoAlMasViejoAunqueLosVideosVayanPorNombre() {
        vista.orden = Orden.Nombre
        vista.alReves = true
        val abiertos = ArrayList<List<Long>>()
        poner(a = AccionesLista(abrir = { l, _, _ -> abiertos += l.map { it.id } }))
        regla.onAllNodesWithText("Reels").onFirst().performClick()
        regla.onNodeWithText("Recientes").assertIsDisplayed()
        regla.onNodeWithContentDescription("v2").performClick()
        regla.onNodeWithContentDescription("Buscar videos").performClick()
        regla.onNodeWithContentDescription("Ordenar y elegir").performClick()
        regla.onNodeWithText("Seleccionar todo").assertIsDisplayed()
        regla.onNodeWithText("Por nombre").assertDoesNotExist()
        assertEquals(listOf(listOf(3L, 2L, 1L)), abiertos)
    }

    @Test fun laPortadaAbreSuCarpeta() {
        var abiertos = emptyList<Long>() to true
        poner(a = AccionesLista(abrir = { l, i, deCero -> assertEquals(9L, l[i].id); abiertos = l.map { it.id } to deCero }))
        regla.onNodeWithText("Ver").performClick()
        assertEquals(listOf(9L, 7L, 5L, 3L, 1L) to false, abiertos)
    }

    @Test fun elCuadroDiceLoQueTieneYAbreSuCarpeta() {
        poner()
        regla.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText("Todos"))).performScrollToNode(hasContentDescription("Camera, 4 videos"))
        regla.onNodeWithContentDescription("Camera, 4 videos").performClick()
        assertEquals("DCIM/Camera", vista.carpeta)
    }

    @Test fun loBuscadoAbreConSuCarpetaEntera() {
        var abiertos = emptyList<Long>() to -1L
        vista.busqueda = "v4"
        poner(a = AccionesLista(abrir = { l, i, _ -> abiertos = l.map { it.id } to l[i].id }))
        regla.onAllNodesWithText("v4").onLast().performClick()
        assertEquals(listOf(8L, 6L, 4L, 2L) to 4L, abiertos)
    }

    @Test fun mantenerPulsadaUnaTarjetaLaSelecciona() {
        poner()
        regla.onAllNodesWithContentDescription("v3").onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(setOf(3L), vista.seleccion)
        regla.onNodeWithText("1 seleccionado").assertIsDisplayed()
    }

    @Test fun sinReelsLoExplica() {
        poner(videos.filterNot { it.esReel })
        regla.onNodeWithText("Reels").performClick()
        regla.onNodeWithText("Todavía no hay reels").assertIsDisplayed()
    }

    @Test fun laSeccionSeRecuerdaYLaVistaViejaPorCarpetasTambien() {
        vista.seccion = Seccion.Reels
        assertEquals(Seccion.Reels, VistaVideos(app).seccion)
        app.getSharedPreferences("videos_vista", 0).edit().clear().putBoolean("carpetas", true).commit()
        assertEquals(Seccion.Carpetas, VistaVideos(app).seccion)
    }
}

class VentanitaTest {
    private val juego = listOf(android.media.AudioAttributes.USAGE_GAME, android.media.AudioAttributes.USAGE_MEDIA)

    @Test fun soloLaPantallaNormalCedeElSonido() {
        assertFalse(cedeElSonido(enFlotante = true))
        assertTrue(cedeElSonido(enFlotante = false))
    }

    @Test fun unJuegoNoEsUnaLlamada() {
        assertFalse(hayLlamada(android.media.AudioManager.MODE_NORMAL, juego))
        assertFalse(hayLlamada(android.media.AudioManager.MODE_NORMAL, listOf(android.media.AudioAttributes.USAGE_NOTIFICATION)))
        for (modo in listOf(android.media.AudioManager.MODE_RINGTONE, android.media.AudioManager.MODE_IN_CALL, android.media.AudioManager.MODE_IN_COMMUNICATION)) assertTrue(hayLlamada(modo, juego))
        assertTrue("timbre por internet", hayLlamada(android.media.AudioManager.MODE_NORMAL, juego + android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE))
    }

    @Test fun laLlamadaPausaYAlAcabarSigue() {
        val p = PausaPorLlamada()
        assertEquals(AnteLlamada.Nada, p.revisar(hay = false, sonando = true))
        assertEquals(AnteLlamada.Pausar, p.revisar(hay = true, sonando = true))
        assertEquals("sigue la llamada", AnteLlamada.Nada, p.revisar(hay = true, sonando = false))
        assertEquals(AnteLlamada.Seguir, p.revisar(hay = false, sonando = false))
        assertEquals(AnteLlamada.Nada, p.revisar(hay = false, sonando = true))
    }

    @Test fun siLoPausoLaPersonaNoSigueSolo() {
        val p = PausaPorLlamada()
        assertEquals(AnteLlamada.Nada, p.revisar(hay = true, sonando = false))
        assertEquals(AnteLlamada.Nada, p.revisar(hay = false, sonando = false))
    }

    @Test fun loQueHagaLaPersonaDuranteLaLlamadaManda() {
        val p = PausaPorLlamada()
        p.revisar(hay = true, sonando = true)
        p.olvidar()
        assertEquals("no se lo vuelve a pausar", AnteLlamada.Nada, p.revisar(hay = true, sonando = true))
        assertEquals(AnteLlamada.Nada, p.revisar(hay = false, sonando = false))
    }

    @Test fun soloLosDecodificadoresViejosCambianDeCamino() {
        assertTrue(pierdeElGiro("OMX.google.h264.decoder"))
        assertFalse(pierdeElGiro("c2.android.avc.decoder"))
        assertFalse(pierdeElGiro("c2.qti.avc.decoder"))
    }
}
