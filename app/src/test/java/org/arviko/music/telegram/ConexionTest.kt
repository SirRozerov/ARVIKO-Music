package org.arviko.music.telegram

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Test

class ConexionTest {
    @Test fun conSesionDependeDelEnlaceDeVerdad() {
        assertEquals(Conexion.Conectado, conexionDe(EstadoSesion.Lista, TdApi.ConnectionStateReady(), true))
        assertEquals(Conexion.Conectando, conexionDe(EstadoSesion.Lista, TdApi.ConnectionStateConnecting(), true))
        assertEquals(Conexion.Conectando, conexionDe(EstadoSesion.Lista, null, true))
        assertEquals(Conexion.SinConexion, conexionDe(EstadoSesion.Lista, TdApi.ConnectionStateWaitingForNetwork(), true))
        assertEquals(Conexion.SinConexion, conexionDe(EstadoSesion.Lista, TdApi.ConnectionStateReady(), false))
    }

    @Test fun sinSesionNuncaDiceConectado() {
        for (s in listOf(EstadoSesion.PideTelefono, EstadoSesion.PideCodigo("+53"), EstadoSesion.Cerrando)) assertEquals(Conexion.SesionCerrada, conexionDe(s, TdApi.ConnectionStateReady(), true))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun siTelegramNoRespondeAcabaDiciendoSinConexionYVuelveSola() = runTest(UnconfinedTestDispatcher()) {
        val enlace = MutableStateFlow<TdApi.ConnectionState?>(TdApi.ConnectionStateConnecting())
        val vistas = ArrayList<Conexion>()
        val t = launch { seguirConexion(MutableStateFlow(EstadoSesion.Lista), enlace, MutableStateFlow(true)).collect { vistas += it } }
        advanceTimeBy(PACIENCIA_MS + 1)
        enlace.value = TdApi.ConnectionStateReady()
        assertEquals(listOf(Conexion.Conectando, Conexion.SinConexion, Conexion.Conectado), vistas)
        t.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun alVolverLaRedSePideReconectarUnaVezPorVuelta() = runTest(UnconfinedTestDispatcher()) {
        val red = MutableStateFlow(true); var veces = 0
        val t = launch { red.avisandoAlVolver { veces++ }.collect { } }
        assertEquals("la red que ya había no cuenta", 0, veces)
        red.value = false; assertEquals(0, veces)
        red.value = true; assertEquals(1, veces)
        t.cancel()
    }

    @Test fun soloSeReconectaSiNoHayConexion() {
        assertEquals(listOf(true, true, false, false, false), listOf(TdApi.ConnectionStateConnecting(), TdApi.ConnectionStateWaitingForNetwork(), TdApi.ConnectionStateReady(), TdApi.ConnectionStateUpdating(), null).map { it.hayQueReconectar() })
    }
}
