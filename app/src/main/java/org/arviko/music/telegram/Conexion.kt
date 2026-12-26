package org.arviko.music.telegram

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import org.drinkless.tdlib.TdApi

enum class Conexion(val texto: String) {
    Conectado("Telegram conectado"), Conectando("Conectando…"), SinConexion("Sin conexión"), SesionCerrada("Sesión cerrada")
}

/** Con internet y Telegram caído, TDLib dice «conectando» sin parar: pasado este rato se cuenta como sin conexión. */
const val PACIENCIA_MS = 20_000L

fun conexionDe(sesion: EstadoSesion, enlace: TdApi.ConnectionState?, hayRed: Boolean): Conexion = when (sesion) {
    is EstadoSesion.NoSoportado, EstadoSesion.SinClaves -> Conexion.SinConexion
    EstadoSesion.Iniciando -> if (hayRed) Conexion.Conectando else Conexion.SinConexion
    EstadoSesion.Lista -> when {
        !hayRed || enlace is TdApi.ConnectionStateWaitingForNetwork -> Conexion.SinConexion
        enlace is TdApi.ConnectionStateReady -> Conexion.Conectado
        else -> Conexion.Conectando
    }
    else -> Conexion.SesionCerrada
}

@OptIn(ExperimentalCoroutinesApi::class)
fun seguirConexion(sesion: Flow<EstadoSesion>, enlace: Flow<TdApi.ConnectionState?>, red: Flow<Boolean>): Flow<Conexion> =
    combine(sesion, enlace, red) { s, e, r -> conexionDe(s, e, r) to (e is TdApi.ConnectionStateUpdating) }
        .distinctUntilChanged()
        .transformLatest { (c, poniendoseAlDia) ->
            emit(c)
            if (c == Conexion.Conectando && !poniendoseAlDia) { delay(PACIENCIA_MS); emit(Conexion.SinConexion) }
        }
        .distinctUntilChanged()
