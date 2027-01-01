package org.arviko.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.arviko.music.data.Monedas
import org.arviko.music.data.NumeroPropio
import org.arviko.music.data.Settings
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w360dp-h740dp-xhdpi")
class RegalosPantallaTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val portapapeles get() = app.getSystemService(ClipboardManager::class.java)

    @Before fun preparar() { Settings.init(app); Settings.setOldPhone(true); Monedas.init(app) }

    private fun pegar(t: String) { portapapeles.setPrimaryClip(ClipData.newPlainText("", t)); regla.onNodeWithText("Pegar").performScrollTo().performClick(); regla.waitForIdle() }
    private fun canjear() { regla.onNodeWithText("Canjear").performScrollTo().performClick(); regla.waitForIdle() }

    @Test fun avisaSinBorrarLoPegadoYElNumeroSeLeeLetraALetra() {
        portapapeles.setPrimaryClip(ClipData.newPlainText("", "secreto"))
        regla.setContent { ArvikoTheme { RegalosScreen {} } }
        regla.onNodeWithText("secreto").assertDoesNotExist()
        val numero = Monedas.miNumero()
        regla.onNodeWithText(NumeroPropio.bonito(numero)).assertIsDisplayed()
        regla.onNode(hasContentDescription("Mi número: " + numero.toList().joinToString(", "))).assertExists()
        pegar("ARVIKO-ABCD"); canjear()
        regla.onNodeWithText("El código no está completo. Cópialo entero.").assertExists()
        regla.onNodeWithText("ARVIKO-ABCD").assertExists()
        pegar("ARVIKO-" + "A".repeat(128)); regla.onNodeWithText("El código no está completo. Cópialo entero.").assertDoesNotExist()
        canjear(); regla.onNodeWithText("Este código no es válido.").assertExists()
        assertEquals(1, regla.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes().size)
        regla.onNodeWithText("Copiar").performScrollTo().performClick()
        assertEquals(NumeroPropio.bonito(numero), portapapeles.primaryClip!!.getItemAt(0).text.toString())
    }

    @Test fun elRegaloRecibidoOfreceIrALaTiendaOCerrar() {
        var tienda = 0; var cerrar = 0
        regla.setContent { ArvikoTheme { RegaloRecibido(500, { tienda++ }, { cerrar++ }) } }
        regla.onNodeWithText("¡Tienes un regalo!").assertExists(); regla.onNode(hasContentDescription("Más 500 monedas")).assertExists()
        regla.onNodeWithText("Ir a la tienda").performScrollTo().performClick(); regla.onNodeWithText("Cerrar").performScrollTo().performClick()
        assertEquals("el segundo toque de un doble toque se lo salta", 0, tienda + cerrar)
        android.os.SystemClock.sleep(800)
        regla.onNodeWithText("Ir a la tienda").performScrollTo().performClick(); regla.onNodeWithText("Cerrar").performScrollTo().performClick()
        assertEquals(1, tienda); assertEquals(1, cerrar)
    }

    @Test fun siUnaMuestraNoEstaSeOfreceYouTubePeroSinInternetNo() {
        val abiertos = ArrayList<String>(); var texto by androidx.compose.runtime.mutableStateOf(org.arviko.music.player.NO_DISPONIBLE_AHORA)
        regla.setContent { ArvikoTheme { FalloDeMuestra(texto, "https://youtube.com/@uno") { abiertos += it } } }
        regla.onNodeWithText("Escuchar en YouTube").performClick(); assertEquals(listOf("https://youtube.com/@uno"), abiertos)
        texto = "Sin internet. Cuando vuelva, toca reproducir"; regla.waitForIdle()
        regla.onNodeWithText("Escuchar en YouTube").assertDoesNotExist()
    }
}
