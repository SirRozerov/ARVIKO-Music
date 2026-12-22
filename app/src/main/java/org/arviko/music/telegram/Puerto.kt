package org.arviko.music.telegram

import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi

class ErrorTelegram(val codigo: Int, mensaje: String) : Exception(mensaje) {
    val segundosEspera: Int? get() = segundosDeEspera(message.orEmpty())
}

private val FLOOD = Regex("FLOOD_WAIT_(\\d+)|retry after (\\d+)", RegexOption.IGNORE_CASE)

fun segundosDeEspera(mensaje: String): Int? =
    FLOOD.find(mensaje)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()

/** Lo único que la lógica necesita de TDLib: así las pruebas JVM usan un puerto falso sin cargar la biblioteca nativa. */
interface Puerto {
    suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T
}

const val ESPERA_MAXIMA_AUTOMATICA_S = 30

/**
 * Respeta FLOOD_WAIT: esperas cortas se aguantan solas; las largas (p. ej. horas al pedir códigos)
 * se devuelven a la pantalla para que lo explique, en vez de dejar la app colgada.
 */
suspend fun <T : TdApi.Object> Puerto.enviarRespetandoEspera(f: TdApi.Function<T>, intentos: Int = 3): T {
    var ultimo: ErrorTelegram? = null
    repeat(intentos) {
        try { return enviar(f) } catch (e: ErrorTelegram) {
            val s = e.segundosEspera
            if (s == null || s > ESPERA_MAXIMA_AUTOMATICA_S) throw e
            ultimo = e
            delay((s + 1) * 1000L)
        }
    }
    throw ultimo!!
}
