package org.arviko.music.telegram

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import java.io.IOException

const val AVISAR_DE_LA_RED_MS = 12_000L
const val LIMITE_DE_ENTRADA_MS = 45_000L

class TelegramNoContesta : IOException("Telegram no contestó a tiempo")

/**
 * TDLib no pone límite a estas peticiones: con la conexión muerta (al volver de mirar el código, por ejemplo) la pantalla
 * se quedaba en «Un momento…» para siempre. Que la sesión pase a otro paso cuenta como respuesta, aunque el «Ok» no llegue.
 */
suspend fun <T : TdApi.Object> Puerto.pasoDeEntrada(f: TdApi.Function<T>, estado: StateFlow<EstadoSesion>, reconectar: () -> Unit) {
    val antes = estado.value::class
    withTimeoutOrNull(LIMITE_DE_ENTRADA_MS) {
        coroutineScope {
            val insistir = launch { delay(AVISAR_DE_LA_RED_MS); reconectar() }
            val respuesta = async { runCatching { enviar(f) } }
            val otroPaso = async { estado.first { it::class != antes } }
            val resultado = select<Result<Any>> {
                otroPaso.onAwait { Result.success(it) }
                respuesta.onAwait { it }
            }
            insistir.cancel(); respuesta.cancel(); otroPaso.cancel()
            resultado.getOrThrow()
        }
    } ?: throw TelegramNoContesta()
}

/** Solo las apps oficiales de Telegram pueden pasar esta comprobación. Sin contestarla, TDLib retiene la petición para siempre. */
fun rechazoDeVerificacion(o: TdApi.Object): TdApi.SetApplicationVerificationToken? = when (o) {
    is TdApi.UpdateApplicationVerificationRequired -> TdApi.SetApplicationVerificationToken(o.verificationId, "")
    is TdApi.UpdateApplicationRecaptchaVerificationRequired -> TdApi.SetApplicationVerificationToken(o.verificationId, "")
    else -> null
}
