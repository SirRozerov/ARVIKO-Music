package org.arviko.music.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideosTest {
    private val hora = 3_600_000L

    @Test fun sigueDondeSeQuedo() = assertEquals(120_000, avance(120_000, hora).arranque)

    @Test fun losPrimerosSegundosNoCuentan() {
        assertEquals(0, avance(3_000, hora).arranque)
        assertEquals(0f, avance(3_000, hora).visto, 0f)
    }

    @Test fun casiTerminadoEmpiezaDeCeroYSaleEntero() {
        val p = avance(hora - 60_000, hora)
        assertTrue(p.terminado)
        assertEquals(0, p.arranque)
        assertEquals(1f, p.visto, 0f)
    }

    @Test fun enUnVideoCortoElMargenEsChico() {
        assertFalse(avance(50_000, 60_000).terminado)
        assertTrue(avance(58_000, 60_000).terminado)
    }

    @Test fun sinDuracionNoHayNadaQueMarcar() {
        assertFalse(avance(9_000, 0).terminado)
        assertEquals(0f, avance(9_000, 0).visto, 0f)
    }

    @Test fun loGuardadoSigueAhiYNoSeMezclaEntreArchivos() {
        val memoria = Avances(RuntimeEnvironment.getApplication())
        val v = video(7, tamano = 100)
        memoria.guardar(v, 40_000, 600_000)
        assertEquals(40_000, Avances(RuntimeEnvironment.getApplication()).de(v)!!.posicion)
        // Android reutiliza el número de un video borrado: otro archivo no debe heredar su avance.
        assertEquals(null, memoria.de(video(7, tamano = 999)))
    }

    @Test fun asomarseAUnVistoNoLeQuitaLaMarca() {
        val memoria = Avances(RuntimeEnvironment.getApplication())
        val v = video(8)
        memoria.guardar(v, 600_000, 600_000)
        memoria.guardar(v, 2_000, 600_000)
        assertTrue(memoria.de(v)!!.terminado)
        memoria.guardar(v, 40_000, 600_000)
        assertFalse(memoria.de(v)!!.terminado)
    }

    @Test fun subtitulosViejosConservanLosAcentos() {
        val texto = "¿Qué pasó, niño?"
        assertEquals(texto, String(aUtf8(texto.toByteArray(charset("windows-1252")))))
        assertEquals(texto, String(aUtf8(texto.toByteArray())))
    }

    @Test fun permisos() {
        assertEquals(AccesoVideos.Todo, accesoVideos(todos = true, elegidos = true))
        assertEquals(AccesoVideos.Parte, accesoVideos(todos = false, elegidos = true))
        assertEquals(AccesoVideos.Nada, accesoVideos(todos = false, elegidos = false))
    }

    @Test fun tamanos() {
        assertEquals("900 KB", tamanoLegible(900_000))
        assertEquals("12 MB", tamanoLegible(12_400_000))
        assertEquals("1,5 GB", tamanoLegible(1_500_000_000))
    }

    @Test fun duracionLarga() {
        assertEquals("0:09", tiempoVideo(9_000))
        assertEquals("1:02:05", tiempoVideo(3_725_000))
    }

    @Test fun dobleToqueSegunElSitio() {
        assertEquals(Zona.Atras, zonaDe(100f, 1000f))
        assertEquals(Zona.Centro, zonaDe(500f, 1000f))
        assertEquals(Zona.Adelante, zonaDe(900f, 1000f))
    }

    @Test fun deslizarHaciaArribaSube() {
        assertEquals(0.75f, trasDeslizar(0.5f, -200f, 800f), 0.001f)
        assertEquals(1f, trasDeslizar(0.9f, -800f, 800f), 0f)
        assertEquals(0f, trasDeslizar(0.1f, 800f, 800f), 0f)
    }

    @Test fun elCuadroSegunElAjuste() {
        assertEquals(1000 to 562, cuadro(Ajuste.Ajustar, 1920, 1080, 1000, 800))
        assertEquals(1422 to 800, cuadro(Ajuste.Rellenar, 1920, 1080, 1000, 800))
        assertEquals(1000 to 800, cuadro(Ajuste.Estirar, 1920, 1080, 1000, 800))
        assertEquals(1000 to 800, cuadro(Ajuste.Ajustar, 0, 0, 1000, 800))
    }

    private fun video(id: Long, tamano: Long = 1) = Video(id, "v", 1000, 0, tamano, 1920, 1080)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideosFuncionesTest {
    private fun video(id: Long, nombre: String, fecha: Long = 0, tamano: Long = 1, dura: Long = 60_000) = Video(id, nombre, dura, fecha, tamano, 0, 0)
    private val lista = listOf(video(1, "Árbol.mp4", 10, 5, 100), video(2, "boda en Camagüey.mp4", 30, 1, 300), video(3, "Carnaval.mp4", 20, 9, 200))

    @Test fun cadaOrdenSaleComoSeEspera() {
        assertEquals(listOf(2L, 3L, 1L), ordenar(lista, Orden.Fecha).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), ordenar(lista, Orden.Nombre).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), ordenar(lista, Orden.Tamano).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), ordenar(lista, Orden.Duracion).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), ordenar(lista, Orden.Nombre, alReves = true).map { it.id })
    }

    @Test fun buscarSinAcentosNiMayusculas() {
        assertEquals(listOf(2L), filtrar(lista, "camaguey BODA").map { it.id })
        assertEquals(listOf(1L), filtrar(lista, "arbol").map { it.id })
        assertEquals(3, filtrar(lista, "  ").size)
    }

    @Test fun elNombreNuevoConservaLaExtension() {
        assertEquals("Fiesta.mp4", nombreNuevo("v1.mp4", " Fiesta "))
        assertEquals("Fiesta.mp4", nombreNuevo("v1.mp4", "Fiesta.MP4"))
        assertEquals("v1.2.mp4", nombreNuevo("v1.mp4", "v1.2"))
        for (malo in listOf("", "  ", "../x", "a/b", ".oculto", "a:b", "a\nb", "x".repeat(300))) assertEquals(malo, null, nombreNuevo("v1.mp4", malo))
    }

    @Test fun losDeFueraSinTamanoNoCompartenPosicion() {
        fun deFuera(n: Int) = Video(-1, "Video", 0, 0, 0, 0, 0, externa = android.net.Uri.parse("content://otra.app/$n"))
        val memoria = Avances(RuntimeEnvironment.getApplication())
        memoria.guardar(deFuera(1), 40_000, 600_000)
        assertEquals(40_000, memoria.de(deFuera(1))!!.posicion)
        assertEquals(null, memoria.de(deFuera(2)))
    }

    @Test fun seguirViendoSoloLoQueVaAMediasYLoUltimoPrimero() {
        val vistos = mapOf(1L to avance(30_000, 100_000, 5), 2L to avance(300_000, 300_000, 9), 3L to avance(60_000, 200_000, 7))
        assertEquals(listOf(3L, 1L), seguirViendo(lista, vistos).map { it.id })
    }

    @Test fun unReelNoRecuerdaPorDondeIbaPeroSiQueSeVio() {
        val memoria = Avances(RuntimeEnvironment.getApplication())
        val reel = Video(60, "r.mp4", 60_000, 0, 100, 1080, 1920)
        val normal = reel.copy(id = 61, ancho = 1920, alto = 1080)
        for (v in listOf(reel, normal)) memoria.guardar(v, 30_000, 60_000)
        assertEquals(null, memoria.de(reel))
        assertEquals(30_000, memoria.de(normal)!!.arranque)
        memoria.guardar(reel, 60_000, 60_000)
        assertTrue(memoria.de(reel)!!.terminado)
        assertEquals(0, memoria.de(reel)!!.arranque)
    }

    @Test fun marcarVistoYNoVisto() {
        val memoria = Avances(RuntimeEnvironment.getApplication())
        val sinDuracion = video(50, "x.mp4", dura = 0)
        memoria.marcar(listOf(sinDuracion), true)
        assertTrue(memoria.de(sinDuracion)!!.terminado)
        memoria.marcar(listOf(sinDuracion), false)
        assertEquals(null, memoria.de(sinDuracion))
    }

    @Test fun deFueraSoloEntraLoQueOtraAppEntrega() {
        val yo = "app.arviko.music"
        assertTrue(sirveDeFuera("content", "com.whatsapp.provider.media", yo))
        assertFalse(sirveDeFuera("file", "", yo))
        assertFalse(sirveDeFuera("content", "$yo.compartir", yo))
        assertFalse(sirveDeFuera("content", "0@$yo.compartir", yo))
        assertFalse(sirveDeFuera("http", "x.y", yo))
    }

    @Test fun elCirculoSoloMinimizaUnVideoQueSeEstaViendo() {
        fun decide(sonando: Boolean = true, conError: Boolean = false, puedeFlotar: Boolean = true, enFlotante: Boolean = false, abriendoOtra: Boolean = false) =
            debeMinimizar(sonando, conError, puedeFlotar, enFlotante, abriendoOtra)
        assertTrue(decide())
        assertFalse("en pausa o terminado", decide(sonando = false))
        assertFalse(decide(conError = true))
        assertFalse(decide(puedeFlotar = false))
        assertFalse("ya está flotando", decide(enFlotante = true))
        assertFalse("compartir, subtítulos o borrar", decide(abriendoOtra = true))
    }

    @Test fun moverSubtitulos() {
        assertEquals("00:00:02,500 --> 00:00:04,000\nson las 1:02,000", desplazarSubtitulos("00:00:01,000 --> 00:00:02,500\nson las 1:02,000", 1_500))
        assertEquals("00:00.000 --> 00:01.500", desplazarSubtitulos("00:00.500 --> 00:02.000", -500))
        assertEquals("Dialogue: 0,0:00:03.00,0:00:05.50,Default,,0,0,0,,a las 0:00:01.00", desplazarSubtitulos("Dialogue: 0,0:00:01.00,0:00:03.50,Default,,0,0,0,,a las 0:00:01.00", 2_000))
    }

    @Test fun deslizarDeLado() {
        assertEquals(70_000, trasArrastrar(10_000, 500f, 1000f, 600_000))
        assertEquals(0, trasArrastrar(10_000, -1000f, 1000f, 600_000))
        assertEquals(20_000, trasArrastrar(10_000, 1000f, 2000f, 20_000))
    }
}
