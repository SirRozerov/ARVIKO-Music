package org.arviko.music.telegram

import org.drinkless.tdlib.TdApi

sealed interface EstadoSesion {
    data object Iniciando : EstadoSesion
    data object SinClaves : EstadoSesion
    data object PideTelefono : EstadoSesion
    data class PideCodigo(val telefono: String) : EstadoSesion
    data class PideClave2fa(val pista: String) : EstadoSesion
    data class EsperaQr(val enlace: String) : EstadoSesion
    data class NoSoportado(val motivo: String) : EstadoSesion
    data object Lista : EstadoSesion
    data object Cerrando : EstadoSesion
}

fun estadoDe(a: TdApi.AuthorizationState?): EstadoSesion = when (a) {
    null, is TdApi.AuthorizationStateWaitTdlibParameters -> EstadoSesion.Iniciando
    is TdApi.AuthorizationStateWaitPhoneNumber -> EstadoSesion.PideTelefono
    is TdApi.AuthorizationStateWaitCode -> EstadoSesion.PideCodigo(a.codeInfo?.phoneNumber.orEmpty())
    is TdApi.AuthorizationStateWaitPassword -> EstadoSesion.PideClave2fa(a.passwordHint.orEmpty())
    is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> EstadoSesion.EsperaQr(a.link)
    is TdApi.AuthorizationStateReady -> EstadoSesion.Lista
    is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing, is TdApi.AuthorizationStateClosed -> EstadoSesion.Cerrando
    is TdApi.AuthorizationStateWaitEmailAddress, is TdApi.AuthorizationStateWaitEmailCode ->
        EstadoSesion.NoSoportado("Telegram pide un correo. Entra primero con el número o el QR.")
    is TdApi.AuthorizationStateWaitRegistration -> EstadoSesion.NoSoportado("Este número no tiene cuenta de Telegram.")
    else -> EstadoSesion.NoSoportado("Telegram pide un paso que la app no tiene.")
}
