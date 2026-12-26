package org.arviko.music.video

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import org.arviko.music.data.Settings
import org.arviko.music.ui.ArvikoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.util.ReflectionHelpers

private class BibliotecaFalsa : ContentProvider() {
    val nombres = sortedMapOf(1L to "uno.mp4", 2L to "dos.mp4", 3L to "tres.mp4")
    val pedidos = mutableListOf<List<Long>>()
    val fechas = mutableMapOf<Pair<Long, String>, Long?>()

    override fun onCreate() = true
    override fun query(uri: Uri, columnas: Array<out String>?, s: String?, a: Array<out String>?, o: String?): MatrixCursor {
        val pedida = uri.lastPathSegment?.toLongOrNull()
        return MatrixCursor(columnas!!).apply {
            nombres.filterKeys { pedida == null || it == pedida }.forEach { (id, nombre) ->
                addRow(columnas.map { c ->
                    if (id to c in fechas) fechas[id to c] else when (c) {
                        MediaStore.Video.Media._ID -> id
                        MediaStore.Video.Media.DISPLAY_NAME -> nombre
                        MediaStore.Video.Media.RELATIVE_PATH -> "Movies/"
                        else -> 60_000L + id
                    }
                })
            }
        }
    }

    override fun call(authority: String, method: String, arg: String?, extras: Bundle?) = call(method, arg, extras)
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val clip = extras?.let { e -> e.keySet().firstNotNullOfOrNull { @Suppress("DEPRECATION") e.get(it) as? android.content.ClipData } } ?: return null
        pedidos += (0 until clip.itemCount).map { ContentUris.parseId(clip.getItemAt(it).uri) }
        return Bundle().apply { putParcelable("result", PendingIntent.getActivity(context, pedidos.size, Intent("pedido"), PendingIntent.FLAG_IMMUTABLE)) }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = if (nombres.remove(ContentUris.parseId(uri)) != null) 1 else 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int {
        nombres[ContentUris.parseId(uri)] = v!!.getAsString(MediaStore.Video.Media.DISPLAY_NAME)
        return 1
    }
}

/** Girar rehace la pantalla: la respuesta del sistema tiene que caer en el video elegido y en ningún otro. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w411dp-h891dp-xhdpi")
class BorrarYGirarTest {
    // La regla vieja seguía el borrado en un hilo de fondo, donde Android no deja mostrar avisos, y fallaba a veces; la app siempre sigue en el principal.
    @get:Rule val regla = createComposeRule()
    private val giro by lazy { StateRestorationTester(regla) }
    private val app get() = RuntimeEnvironment.getApplication()
    private val biblioteca = BibliotecaFalsa()
    private val abiertos = mutableListOf<Int>()
    private val sistema = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) { abiertos += requestCode }
    }
    private val sdk = Build.VERSION.SDK_INT

    @Before fun preparar() {
        Settings.init(app)
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_EXTERNAL_STORAGE)
        biblioteca.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", biblioteca)
        leerVideos(app).forEach { Avances(app).guardar(it, 30_000, 60_000) }
        giro.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides object : ActivityResultRegistryOwner { override val activityResultRegistry = sistema }) {
                ArvikoTheme { VideosScreen {} }
            }
        }
        esperarA("uno")
    }

    @After fun dejar() = ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)

    private fun esperarA(texto: String) = regla.waitUntil(5_000) { regla.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
    private fun menu(id: Long, opcion: String) {
        regla.onAllNodesWithContentDescription("Opciones del video")[ordenar(leerVideos(app), Orden.Fecha).indexOfFirst { it.id == id }].performClick()
        regla.onNodeWithText(opcion).performClick()
        regla.waitForIdle()
    }
    private fun contestar(si: Boolean) {
        regla.runOnUiThread { sistema.dispatchResult(abiertos.last(), if (si) Activity.RESULT_OK else Activity.RESULT_CANCELED, null) }
        regla.waitForIdle()
    }
    private fun girar() { giro.emulateSavedInstanceStateRestore(); regla.waitForIdle() }
    private fun avance(id: Long, tamano: Long = 60_000L + id) = Avances(app).de(Video(id, "", 0, 0, tamano, 0, 0))

    @Test fun borrarGirandoSoloTocaElElegido() {
        menu(2, "Borrar")
        assertEquals(listOf(listOf(2L)), biblioteca.pedidos)
        girar()
        biblioteca.nombres.remove(2)
        contestar(true)
        regla.waitUntil(5_000) { regla.onAllNodesWithText("dos").fetchSemanticsNodes().isEmpty() }
        assertNull(avance(2))
        assertNotNull(avance(1))

        menu(1, "Borrar")
        assertEquals(listOf(listOf(2L), listOf(1L)), biblioteca.pedidos)
        contestar(false)
        assertNotNull(avance(1))
    }

    @Test fun renombrarGirandoSoloTocaElElegido() {
        // Con el campo de texto a la vista Compose nunca queda quieto en Robolectric: mientras tanto el reloj se mueve a mano.
        fun pasar(ms: Long = 600) { repeat(4) { regla.mainClock.advanceTimeBy(ms / 4); shadowOf(android.os.Looper.getMainLooper()).idle() } }
        fun abrir(id: Long) {
            regla.mainClock.autoAdvance = false
            regla.onAllNodesWithContentDescription("Opciones del video")[ordenar(leerVideos(app), Orden.Fecha).indexOfFirst { it.id == id }].performClick()
            pasar()
            regla.onNodeWithText("Cambiar nombre").performClick()
            pasar()
        }
        abrir(2)
        regla.onNode(hasSetTextAction()).performTextReplacement("fiesta")
        pasar()
        regla.onNodeWithText("Guardar").performClick()
        pasar()
        regla.mainClock.autoAdvance = true
        girar()
        contestar(true)
        esperarA("fiesta")
        assertEquals(mapOf(1L to "uno.mp4", 2L to "fiesta.mp4", 3L to "tres.mp4"), biblioteca.nombres.toMap())

        abrir(1)
        regla.onNode(hasSetTextAction()).assertTextContains("uno")
    }

    @Test fun laSeleccionYLaBusquedaSobrevivenAlGiro() {
        regla.onNodeWithContentDescription("Buscar videos").performClick()
        regla.onNode(hasSetTextAction()).performTextInput("dos")
        regla.waitForIdle()
        regla.onAllNodesWithText("dos").onLast().performTouchInput { longClick() }
        esperarA("1 seleccionado")
        girar()
        esperarA("1 seleccionado")
        regla.onNodeWithText("Borrar").performClick()
        regla.waitForIdle()
        assertEquals(listOf(listOf(2L)), biblioteca.pedidos)
    }

    @Test fun conElFiltroVacioNoSePuedeBorrarNada() {
        regla.onAllNodesWithText("dos").onLast().performTouchInput { longClick() }
        regla.onNodeWithContentDescription("Buscar videos").performClick()
        regla.onNode(hasSetTextAction()).performTextInput("zzz")
        regla.waitForIdle()
        regla.onNodeWithText("Borrar").assertIsNotEnabled()
    }

    @Test fun enAndroid10GirarAntesDeConfirmarNoBorraNada() {
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 29)
        menu(2, "Borrar")
        esperarA("¿Borrar este video?")
        girar()
        esperarA("¿Borrar este video?")
        assertEquals(3, biblioteca.nombres.size)
        regla.onAllNodesWithText("Borrar").onLast().performClick()
        regla.waitUntil(5_000) { regla.onAllNodesWithText("dos").fetchSemanticsNodes().isEmpty() }
        assertEquals(setOf(1L, 3L), biblioteca.nombres.keys.toSet())
        assertNull(avance(2))
    }
}

/** Un video copiado de otro sitio puede llegar sin fecha: salía «31 dic 1969». */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w411dp-h891dp-xhdpi")
class VideosSinFechaTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val dia = 1_700_000_000L

    private fun leer(vararg fechas: Triple<Long, String, Long?>): Map<Long, Video> {
        val biblioteca = BibliotecaFalsa()
        for (id in 1L..3L) {
            biblioteca.fechas[id to MediaStore.Video.Media.DATE_ADDED] = 0
            biblioteca.fechas[id to MediaStore.Video.Media.DATE_MODIFIED] = 0
            biblioteca.fechas[id to MediaStore.Video.Media.DATE_TAKEN] = null
        }
        fechas.forEach { (id, columna, valor) -> biblioteca.fechas[id to columna] = valor }
        biblioteca.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", biblioteca)
        return leerVideos(app).associateBy { it.id }
    }

    @Test fun usaOtraFechaSiFaltaLaDeAnadido() {
        val v = leer(Triple(1, MediaStore.Video.Media.DATE_MODIFIED, dia), Triple(2, MediaStore.Video.Media.DATE_TAKEN, (dia + 86_400) * 1000), Triple(3, MediaStore.Video.Media.DATE_MODIFIED, 315_532_800))
        assertEquals(listOf(dia, dia + 86_400, 0L), listOf(1L, 2L, 3L).map { v.getValue(it).fechaSeg })
        assertEquals("sin fecha va al final", listOf(2L, 1L, 3L), v.keys.toList())
        assertEquals(listOf(2L, 1L, 3L), ordenar(v.values.toList(), Orden.Fecha).map { it.id })
    }

    @Test fun sinNingunaFechaNoSeEnsenaNinguna() {
        Settings.init(app)
        val v = leer().getValue(1)
        assertEquals("", fechaCorta(v.fechaSeg))
        assertTrue(detallesDe(v).none { it.first == "Fecha" })
        regla.setContent { ArvikoTheme { FilaVideo(v, null, null, emptyList(), {}, null) } }
        regla.onNodeWithText(tamanoLegible(v.tamano)).assertExists()
    }
}
