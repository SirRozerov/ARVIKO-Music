package org.arviko.music.video

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.arviko.music.data.DeVideos
import org.arviko.music.data.Scanner
import org.arviko.music.data.Settings
import org.arviko.music.ui.ArvikoTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

private class MusicaFalsa : ContentProvider() {
    val filtros = mutableListOf<String?>()
    val hay = mutableSetOf<Long>()
    override fun onCreate() = true
    override fun query(uri: Uri, columnas: Array<out String>?, s: String?, a: Array<out String>?, o: String?): MatrixCursor {
        filtros += s
        return MatrixCursor(columnas!!).apply { uri.lastPathSegment?.toLongOrNull()?.takeIf { it in hay }?.let { id -> addRow(columnas.map { id }) } }
    }
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w411dp-h891dp-xhdpi")
class GuardarMusicaTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val musica = MusicaFalsa()

    @Before fun preparar() {
        Settings.init(app)
        musica.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", musica)
    }

    @Test fun elNombreSirveComoArchivo() {
        assertEquals("Sr. Big en vivo.m4a", nombreDeCancion("Sr. Big en vivo"))
        assertEquals("a_b_c.m4a", nombreDeCancion("a/b:c"))
        assertEquals("Audio de video.m4a", nombreDeCancion(" ... "))
        val largo = nombreDeCancion("🎉".repeat(200))
        assertTrue(largo.toByteArray().size <= 204)
        assertFalse('?' in String(largo.toByteArray()))
    }

    @Test fun elResumenDiceQuePasoConCadaUno() {
        assertEquals("«Fiesta» ya está en tu música", resumenDeGuardado("Fiesta", listOf(Guardado.Si)))
        assertEquals("Ese video no tiene sonido", resumenDeGuardado("Fiesta", listOf(Guardado.SinSonido)))
        assertEquals(
            "2 guardados en tu música · 1 ya estaba · 1 sin sonido · 2 no se pudieron (falta espacio)",
            resumenDeGuardado("Fiesta", listOf(Guardado.Si, Guardado.Si, Guardado.YaEstaba, Guardado.SinSonido, Guardado.No, Guardado.SinEspacio)),
        )
    }

    @Test fun elSonidoEnvolventeBajaADosCanalesConLasVoces() {
        val (izquierdo, derecho) = aDosCanales(shortArrayOf(0, 0, 10_000, 0, 0, 0), 6, 1).toList()
        assertEquals(4_200f, izquierdo.toFloat(), 2f)
        assertEquals(izquierdo, derecho)
        val soloTraseroDerecho = aDosCanales(shortArrayOf(0, 0, 0, 0, 0, 10_000), 6, 1)
        assertEquals(0, soloTraseroDerecho[0].toInt())
        assertTrue(soloTraseroDerecho[1] > 0)
        assertEquals(Short.MAX_VALUE, aDosCanales(ShortArray(6) { Short.MAX_VALUE }, 6, 1)[0])
        for (canales in listOf(3, 5)) aDosCanales(ShortArray(canales) { if (it == 2) 10_000 else 0 }, canales, 1).forEach { assertTrue("la voz del centro con $canales canales", it > 3_000) }
        aDosCanales(shortArrayOf(0, 0, 10_000, 0), 4, 1).let { assertTrue(it[0] > 3_000); assertEquals(0, it[1].toInt()) }
        aDosCanales(shortArrayOf(0, 0, 0, 0, 10_000), 5, 1).let { assertEquals(0, it[0].toInt()); assertTrue(it[1] > 3_000) }
    }

    @Test fun elSonidoDeEstudioSeReduceParaElCodificador() {
        assertEquals(listOf(1, 1, 2, 2, 4), listOf(44_100, 48_000, 88_200, 96_000, 192_000).map(::reduccion))
        assertArrayEquals(shortArrayOf(200, -200), aDosCanales(shortArrayOf(100, -100, 300, -300), 2, 2))
        assertArrayEquals(shortArrayOf(1, 2, 3), aDosCanales(shortArrayOf(1, 2, 3), 1, 1))
    }

    @Test fun laBibliotecaNoEscondeLoQueSalioDeUnReel() {
        Scanner.scan(app)
        assertFalse(musica.filtros.last()!!.contains(" IN "))
        DeVideos(app).anotar("7:100", 42)
        Scanner.scan(app)
        assertTrue(musica.filtros.last()!!.endsWith("(duration >= ? OR _id IN (42))"))
    }

    @Test fun siSeBorroLaCancionSePuedeGuardarOtraVez() {
        val memoria = DeVideos(app)
        assertFalse(memoria.yaGuardada("7:100"))
        memoria.anotar("7:100", 42)
        musica.hay += 42
        assertTrue(memoria.yaGuardada("7:100"))
        musica.hay.clear()
        assertFalse(memoria.yaGuardada("7:100"))
    }

    private fun lista(vista: VistaVideos, guardados: MutableList<List<Long>>) = regla.setContent {
        ArvikoTheme { ListaDeVideos(vista, AccesoVideos.Todo, listOf(Video(1, "uno.mp4", 60_000, 2, 100, 1920, 1080), Video(2, "dos.mp4", 60_000, 1, 100, 1920, 1080)), emptyMap(), AccionesLista(musica = { l -> guardados += l.map { it.id } })) }
    }

    @Test fun cadaVideoTieneElBoton() {
        val guardados = mutableListOf<List<Long>>()
        lista(VistaVideos(app).apply { seccion = Seccion.Todos }, guardados)
        regla.onAllNodesWithContentDescription("Opciones del video")[1].performClick()
        regla.onNodeWithText("Guardar como música").performClick()
        assertEquals(listOf(listOf(2L)), guardados)
    }

    @Test fun variosALaVez() {
        val guardados = mutableListOf<List<Long>>()
        lista(VistaVideos(app).apply { seccion = Seccion.Todos; seleccion = setOf(1, 2) }, guardados)
        regla.onNodeWithText("Música").performClick()
        assertEquals(listOf(listOf(1L, 2L)), guardados)
    }

    @Test fun laVentanaDejaOcultarYCancelar() {
        var ocultos = 0
        var cancelados = 0
        regla.setContent { ArvikoTheme { DialogoGuardando(Guardando("Fiesta", 0.4f, 2, 3), { ocultos++ }, { cancelados++ }) } }
        regla.onNodeWithText("40 % · 2 de 3").assertIsDisplayed()
        regla.onNodeWithText("Ocultar").performClick()
        regla.onNodeWithText("Cancelar").performClick()
        assertEquals(1 to 1, ocultos to cancelados)
    }
}
