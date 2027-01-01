package org.arviko.music.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import org.arviko.music.App
import org.arviko.music.clip.EstadoClip
import org.arviko.music.clip.FormaClip
import org.arviko.music.clip.SaleLetra
import org.arviko.music.data.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class CompartirEditTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as App
    private val song = Song(5, "Café", "Trío", "Disco", 1, 60_000, 0, "/tmp/no-hay.mp3")
    private val letra = Letra(listOf(Linea(0, "uno"), Linea(5_000, "dos")), true)
    private var responde: Uri? = null
    private val abiertos = ArrayList<Any?>()
    private val registro = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) { abiertos += input; dispatchResult(requestCode, responde) }
        }
    }

    @Before fun limpio() {
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        Settings.setSaleEdit(SaleLetra.Suave); comprar()
    }

    private fun comprar(vararg l: LetraApp) {
        val f = Monedas::class.java.getDeclaredField("_cuenta").apply { isAccessible = true }.get(Monedas)
        @Suppress("UNCHECKED_CAST") (f as kotlinx.coroutines.flow.MutableStateFlow<Cuenta>).value = Cuenta(0, l.associate { it.clave to it.precio }, 0, 0)
    }
    private fun foto(n: String = "f.png") = Uri.fromFile(File(app.cacheDir, n).also { f -> f.outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF884422.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) } })
    private fun esperar(t: String) = regla.waitUntil(15_000) { regla.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty() }
    private fun abrir(l: Letra? = letra, tienda: (@Composable (() -> Unit) -> Unit)? = null) {
        regla.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides registro) { ArvikoTheme { ContenidoCompartir(song, l, 0, tienda) {} } } }
        regla.onNodeWithText("Edit").performClick()
    }
    private fun conFoto(tienda: (@Composable (() -> Unit) -> Unit)? = null) { responde = foto(); abrir(tienda = tienda); regla.onNodeWithText("Con una foto").performClick(); esperar("Cambiar foto") }

    @Test fun sinLetraLlevaAPonerla() {
        abrir(null); regla.onNodeWithText("Falta la letra").assertExists(); regla.onNodeWithText("Con una foto").assertDoesNotExist()
        regla.onNodeWithText("Poner la letra").performClick(); regla.waitForIdle()
        regla.onNodeWithText("Falta la letra").assertDoesNotExist()
    }

    @Test fun conLetraSinTiemposOfreceSincronizar() { abrir(Letra(letra.lineas, false)); regla.onNodeWithText("Falta poner la letra a tiempo").assertExists(); regla.onNodeWithText("Sincronizar").assertExists() }

    @Test fun eligeLaFotoYEmpiezaEnSuave() {
        conFoto()
        assertEquals(1, abiertos.size)
        regla.onNodeWithText("Suave").assertIsSelected(); regla.onNodeWithText("Normal").assertIsSelected()
        regla.onNodeWithText("Karaoke").performScrollTo().performClick(); assertEquals(SaleLetra.Karaoke, Settings.saleEdit.value)
    }

    @Test fun cancelarElSelectorDejaLaFotoYUnaRotaLoDice() {
        conFoto(); responde = null
        regla.onNodeWithText("Cambiar foto").performClick(); regla.waitForIdle(); regla.onNodeWithText("Cambiar foto").assertExists()
        responde = Uri.fromFile(File(app.cacheDir, "rota.png").apply { writeText("no soy una foto") })
        regla.onNodeWithText("Cambiar foto").performClick(); esperar("No pude abrir esa foto. Prueba con otra."); esperar("Cambiar foto")
    }

    @Test fun salenSoloLasCompradasYLaNuevaQuedaPuesta() {
        comprar(LetraApp.Pixel)
        conFoto { cerrar -> LaunchedEffect(Unit) { comprar(LetraApp.Pixel, LetraApp.Gruesa); cerrar() } }
        regla.onNodeWithText("Pixel").assertExists(); regla.onNodeWithText("Gruesa").assertDoesNotExist(); regla.onNodeWithText("Normal").assertIsSelected()
        regla.onNodeWithText("Más en la tienda").performScrollTo().performClick(); esperar("Gruesa")
        regla.waitForIdle(); regla.onNodeWithText("Gruesa").assertIsSelected()
    }

    @Test fun siNoSePuedeCrearLoDiceYNoPierdeLaFoto() {
        conFoto(); regla.onNodeWithContentDescription("Así se verá el edit", substring = true).performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(80f, 0f)) }
        regla.onNodeWithText("Crear video").performClick()
        esperar("Este teléfono no puede leer el sonido de esta canción, así que no se puede hacer el video."); regla.onNodeWithText("Cambiar foto").assertExists()
    }

    @Test fun unVideoQueNoSeAbreLoDiceYDejaLoQueHabia() {
        responde = Uri.fromFile(File(app.cacheDir, "roto.mp4").apply { writeText("no soy un video") }); abrir()
        regla.onNodeWithText("Con un video").performClick(); esperar("No pude abrir ese video. Prueba con otro."); regla.onNodeWithText("Con una foto").assertExists()
    }

    @Test fun unVideoCortoDejaLasDosPartesConSuDuracion() {
        Settings.setDuraClip(30_000); responde = videoDeMentira(app, 8_000); abrir()
        regla.onNodeWithText("Con un video").performClick(); esperar("Parte del video")
        regla.onNodeWithText("Parte de la canción").assertExists(); regla.onAllNodesWithText("0:00 a 0:08").assertCountEquals(2)
        regla.onNodeWithContentDescription("El video va sin su sonido").assertExists(); regla.onNodeWithText("Oscurecer el video").assertExists()
        assertEquals("la duración preferida se respeta para otro video", 30_000L, Settings.duraClip.value)
        regla.onNodeWithContentDescription("1 segundo más").assertExists(); regla.onNodeWithText("30 s").assertDoesNotExist()
    }

    private fun pantallaDeVideo(): android.view.TextureView {
        fun busca(v: android.view.View): android.view.TextureView? = v as? android.view.TextureView ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { busca(g.getChildAt(it)) } }
        return regla.runOnIdle { busca((regla.onRoot().fetchSemanticsNode().root as androidx.compose.ui.platform.ViewRootForTest).view)!! }
    }

    @Test fun otroVideoEstrenaPantallaYQuitaElFalloDelAnterior() {
        responde = videoDeMentira(app, 8_000); abrir(); regla.onNodeWithText("Con un video").performClick(); esperar("Parte del video")
        val antes = pantallaDeVideo()
        ponerEstado(EstadoClip.Fallo(5, "Ese no se pudo.")); esperar("Ese no se pudo.")
        responde = videoDeMentira(app, 6_000); regla.onNodeWithText("Cambiar").performScrollTo().performClick()
        regla.waitUntil(15_000) { regla.onAllNodesWithText("0:00 a 0:06").fetchSemanticsNodes().size == 2 }
        regla.onNodeWithText("Ese no se pudo.").assertDoesNotExist()
        assertNotSame("con la de antes se queda parado el último cuadro del otro video", antes, pantallaDeVideo())
    }

    private fun losBotonesVanDebajo(vararg botones: SemanticsMatcher) {
        for (f in FormaClip.entries) {
            Settings.setFormaClip(f); regla.waitForIdle()
            val dibujo = regla.onNodeWithContentDescription("Así se verá el edit", substring = true).getBoundsInRoot()
            for (b in botones) regla.onNode(b).getBoundsInRoot().let { assertTrue("$f: $it encima de $dibujo", it.top >= dibujo.bottom) }
        }
        Settings.setFormaClip(FormaClip.Vertical)
    }

    @Test fun losBotonesNoTapanLaLetraConFoto() { conFoto(); losBotonesVanDebajo(hasText("Cambiar foto"), hasContentDescription("Oír")) }

    @Test fun losBotonesNoTapanLaLetraConVideo() {
        responde = videoDeMentira(app, 8_000); abrir(); regla.onNodeWithText("Con un video").performClick(); esperar("Parte del video")
        losBotonesVanDebajo(hasText("Cambiar"), hasContentDescription("El video va sin su sonido"))
    }

    // Medido con un video de 8,97 segundos y una canción de 40,05: cada parte decía una duración distinta.
    @Test fun lasDuracionesQueSeLeenCoinciden() {
        assertEquals("0:00 a 0:09", deCuandoACuando(0, 8_966)); assertEquals("0:31 a 0:40", deCuandoACuando(31_079, 8_966)); assertEquals(9, enSegundos(8_966))
        assertEquals("0:31 a 0:39", deCuandoACuando(31_900, 8_000)); assertEquals("0:59 a 1:29", deCuandoACuando(59_999, 30_000)); assertEquals("0:04 a 0:12", deCuandoACuando(4_000, 8_400))
        responde = videoDeMentira(app, 8_966); abrir(); regla.onNodeWithText("Con un video").performClick(); esperar("Parte del video")
        regla.onAllNodesWithText("0:00 a 0:09").assertCountEquals(2); regla.onNodeWithText("9 s").assertExists()
    }

    @Test fun laVistaPreviaAprovechaLaPantallaYCabeALoAncho() {
        assertEquals(290f, medidaDeLaVista(405, 720, FormaClip.Vertical, false).second)
        for (w in listOf(320, 360, 411, 800)) for (h in listOf(300, 480, 640, 720, 891, 1280)) for (f in FormaClip.entries) for (v in listOf(true, false)) {
            val (a, b) = medidaDeLaVista(w, h, f, v)
            assertTrue("$w x $h $f: $a", a <= w - 36); assertEquals("sin estirar", f.ancho / f.alto.toFloat(), a / b, 0.001f)
        }
    }

    @Test fun elVideoDeOtraCancionNoSaleAlCompartirEsta() {
        val deOtra = File(app.cacheDir, "otra.mp4").apply { writeText("x") }
        ponerEstado(EstadoClip.Listo(77, "Otra", deOtra, 8_000, FormaClip.Vertical))
        abrir(); regla.onNodeWithText("Tu video está listo").assertDoesNotExist(); regla.onNodeWithText("Con una foto").assertExists()
        assertEquals(EstadoClip.Eligiendo, app.clips.estado.value)
    }

    private fun ponerEstado(e: EstadoClip) {
        @Suppress("UNCHECKED_CAST") (app.clips.javaClass.getDeclaredField("_estado").apply { isAccessible = true }.get(app.clips) as kotlinx.coroutines.flow.MutableStateFlow<EstadoClip>).value = e
    }

    @Test fun volverDelVideoConservaLaFoto() {
        conFoto(); regla.onNodeWithText("De golpe").performScrollTo().performClick()
        ponerEstado(EstadoClip.Creando(5, 0.4f, true)); esperar("Creando tu edit"); regla.onNodeWithText("Cambiar foto").assertDoesNotExist()
        ponerEstado(EstadoClip.Eligiendo); esperar("Cambiar foto"); regla.onNodeWithText("De golpe").assertIsSelected()
    }
}

internal fun videoDeMentira(app: android.content.Context, duraMs: Long): Uri {
    val uri = Uri.fromFile(File(app.cacheDir, "video-$duraMs.mp4").apply { writeText("x") })
    val f = android.media.MediaFormat.createVideoFormat("video/avc", 1920, 1080).apply { setLong(android.media.MediaFormat.KEY_DURATION, duraMs * 1000); setInteger(android.media.MediaFormat.KEY_ROTATION, 90) }
    org.robolectric.shadows.ShadowMediaExtractor.addTrack(org.robolectric.shadows.util.DataSource.toDataSource(app, uri, null), f, ByteArray(10))
    org.robolectric.shadows.ShadowMediaCodecList.addCodec(org.robolectric.shadows.MediaCodecInfoBuilder.newBuilder().setName("de.mentira").setCapabilities(org.robolectric.shadows.MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(android.media.MediaFormat.createVideoFormat("video/avc", 1920, 1080)).setColorFormats(intArrayOf(0x7F420888)).setProfileLevels(arrayOf(android.media.MediaCodecInfo.CodecProfileLevel())).build()).build())
    return uri
}
