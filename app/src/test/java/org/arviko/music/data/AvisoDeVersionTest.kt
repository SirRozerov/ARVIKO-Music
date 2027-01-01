package org.arviko.music.data

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.arviko.music.acerca.Enlaces
import org.arviko.music.acerca.EstadoActualizacion
import org.arviko.music.acerca.VersionNueva
import org.arviko.music.acerca.VersionPublicada
import org.arviko.music.ui.buscarAlAbrir
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

private const val MINUTO = 60_000L
private const val HORA = 60 * MINUTO
private const val DIA = 24 * HORA

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AvisoDeVersionTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("version_nueva", Context.MODE_PRIVATE)
    private val hoy = 1_800_000_000_000L
    private val sinRespuesta = EstadoActualizacion.NoSePudo("sin conexión")
    private val publicadaAntes = Enlaces.publicada

    @Before fun limpio() {
        Enlaces.publicada = true
        prefs.edit().clear().commit()
        app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().clear().commit()
        Settings::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
        Settings.init(app)
    }

    @After fun comoEstaba() { Enlaces.publicada = publicadaAntes }

    private fun version(codigo: Int) = VersionPublicada(codigo, "0.$codigo", Enlaces.WEB + "music/$codigo.apk", "", "a".repeat(64))
    private fun toca(ahora: Long) = VersionNueva.vaAMirar(app, activo = true, redPermitida = true, ahora)
    private fun mirar(r: EstadoActualizacion, ahora: Long = hoy) = runBlocking { VersionNueva.alAbrir(app, 1, activo = true, redPermitida = true, ahora) { r } }
    private fun seVe(ahora: Long) = VersionNueva.pendiente(app, 1, ahora) != null

    @Test fun unaRespuestaBuenaEsperaTresHoras() {
        for (r in listOf(EstadoActualizacion.Nueva(version(5)), EstadoActualizacion.AlDia, EstadoActualizacion.SinPublicar)) {
            prefs.edit().clear().commit()
            assertEquals("$r", r is EstadoActualizacion.Nueva, mirar(r))
            assertFalse("$r", toca(hoy + 3 * HORA - 1))
            assertTrue("$r", toca(hoy + 3 * HORA))
        }
    }

    @Test fun unFalloSoloEsperaCincoMinutos() {
        assertFalse(mirar(sinRespuesta))
        assertFalse("no insiste en cada regreso", toca(hoy + 5 * MINUTO - 1))
        assertTrue("ni gasta la espera de tres horas", toca(hoy + 5 * MINUTO))
    }

    @Test fun trasUnFalloUnaRespuestaBuenaVuelveALasTresHoras() {
        mirar(sinRespuesta)
        assertTrue(mirar(EstadoActualizacion.Nueva(version(5)), hoy + 5 * MINUTO))
        assertFalse(toca(hoy + 2 * HORA))
    }

    @Test fun unaConsultaCanceladaNoCuenta() = runBlocking {
        val consulta = launch(start = CoroutineStart.UNDISPATCHED) { VersionNueva.alAbrir(app, 1, true, true, hoy) { awaitCancellation() } }
        consulta.cancelAndJoin()
        assertTrue(toca(hoy + 1))
    }

    @Test fun conElRelojAtrasadoSeVuelveAMirar() {
        mirar(EstadoActualizacion.AlDia)
        assertTrue(toca(hoy - DIA))
        prefs.edit().clear().commit()
        mirar(sinRespuesta)
        assertTrue(toca(hoy - DIA))
    }

    @Test fun ahoraNoEscondeLaTarjetaTresDias() {
        VersionNueva.guardar(app, version(5))
        assertTrue(seVe(hoy))
        VersionNueva.descartar(app, hoy)
        assertFalse(seVe(hoy))
        assertFalse(seVe(hoy + 3 * DIA - 1))
        assertTrue(seVe(hoy + 3 * DIA))
    }

    @Test fun unaVersionMasNuevaSaleEnseguida() {
        VersionNueva.guardar(app, version(5))
        VersionNueva.descartar(app, hoy)
        VersionNueva.guardar(app, version(6))
        assertEquals("0.6", VersionNueva.pendiente(app, 1, hoy + 1)?.first)
    }

    @Test fun loDescartadoAntesSinFechaVuelveAVerse() {
        VersionNueva.guardar(app, version(5))
        prefs.edit().putInt("descartada", 5).commit()
        assertNotNull(VersionNueva.pendiente(app, 1, hoy))
        assertNull("ya instalada", VersionNueva.pendiente(app, 5, hoy))
    }

    @Test fun siElRelojRetrocedeNoQuedaEscondida() {
        VersionNueva.guardar(app, version(5))
        VersionNueva.descartar(app, hoy)
        assertTrue(seVe(hoy - DIA))
    }

    @Test fun dosRegresosSeguidosHacenUnaSolaConsulta() = runBlocking {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) })
        // Con datos móviles: así se ve también que ya no hace falta Wi-Fi.
        Settings.setUpdWifi(false)
        var consultas = 0; var artistas = 0
        val web = CompletableDeferred<EstadoActualizacion>()
        val regresos = List(2) { launch { buscarAlAbrir(app, { consultas++; web.await() }, { artistas++ }) } }
        repeat(5) { yield() }
        web.complete(sinRespuesta)
        regresos.forEach { it.join() }
        assertEquals("consultas y listas de artistas", 1 to 1, consultas to artistas)
        buscarAlAbrir(app, { consultas++; sinRespuesta }, { artistas++ })
        assertEquals("mismo límite para las dos cosas", 1 to 1, consultas to artistas)
    }
}
