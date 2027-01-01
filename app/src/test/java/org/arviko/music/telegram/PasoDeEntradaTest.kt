package org.arviko.music.telegram

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PasoDeEntradaTest {
    private val estado = MutableStateFlow<EstadoSesion>(EstadoSesion.PideCodigo("5355"))
    private var avisos = 0

    private fun puerto(responder: suspend () -> TdApi.Object) = object : Puerto {
        @Suppress("UNCHECKED_CAST")
        override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T {
            val r = responder()
            if (r is TdApi.Error) throw ErrorTelegram(r.code, r.message)
            return r as T
        }
    }

    private suspend fun entrar(p: Puerto) = p.pasoDeEntrada(TdApi.CheckAuthenticationCode("12345"), estado) { avisos++ }

    @Test fun siPideLaClaveDeDosPasosNoEsperaMas() = runTest {
        launch { delay(500); estado.value = EstadoSesion.PideClave2fa("pista") }
        entrar(puerto { awaitCancellation() })
        assertEquals(500, currentTime)
        assertEquals(0, avisos)
    }

    @Test fun sinRespuestaAvisaDeLaRedYTermina() = runTest {
        try { entrar(puerto { awaitCancellation() }); fail() } catch (e: TelegramNoContesta) { assertTrue("tardando" in errorParaMostrar(e).texto) }
        assertEquals(LIMITE_DE_ENTRADA_MS, currentTime)
        assertEquals(1, avisos)
    }

    @Test fun respuestaNormalTermina() = runTest {
        entrar(puerto { delay(300); TdApi.Ok() })
        assertEquals(300, currentTime)
    }

    @Test fun claveMalaYEsperaSeDicenEnseguida() = runTest {
        estado.value = EstadoSesion.PideClave2fa("")
        try { entrar(puerto { error(400, "PASSWORD_HASH_INVALID") }); fail() } catch (e: ErrorTelegram) { assertEquals("La clave no es correcta.", errorParaMostrar(e).texto) }
        try { entrar(puerto { error(429, "Too Many Requests: retry after 20") }); fail() } catch (e: ErrorTelegram) { assertEquals(20, errorParaMostrar(e).segundosEspera) }
        assertEquals(0, currentTime)
    }

    @Test fun elEnlaceQrQueSeRenuevaNoCuentaComoOtroPaso() = runTest {
        estado.value = EstadoSesion.EsperaQr("a")
        launch { delay(100); estado.value = EstadoSesion.EsperaQr("b"); delay(100); estado.value = EstadoSesion.PideCodigo("1") }
        entrar(puerto { awaitCancellation() })
        assertEquals(200, currentTime)
    }

    @Test fun laComprobacionDeAppOficialSeContestaVacia() {
        assertEquals("", rechazoDeVerificacion(TdApi.UpdateApplicationVerificationRequired(7, "n", 1))!!.token)
        assertEquals(8, rechazoDeVerificacion(TdApi.UpdateApplicationRecaptchaVerificationRequired(8, "a", "k"))!!.verificationId)
        assertNull(rechazoDeVerificacion(TdApi.UpdateFile()))
        assertTrue("QR" in errorParaMostrar(ErrorTelegram(400, "VERIFICATION_FAILED")).texto)
    }
}
