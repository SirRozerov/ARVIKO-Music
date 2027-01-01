package org.arviko.music.telegram

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.arviko.music.BuildConfig
import org.arviko.music.telegram.oficial.ClaveTelegram
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val CONECTADO = "conectado"

/** Sin arrancar TDLib. Quien viene de una versión que no lo anotaba cuenta como conectado si ya usó Telegram aquí. */
fun hayCuentaDeTelegram(contexto: Context): Boolean =
    contexto.getSharedPreferences("telegram_sesion", Context.MODE_PRIVATE).getBoolean(CONECTADO, contexto.filesDir.resolve("tdlib").exists())

/** Telegram cerró la sesión sin que nadie lo pidiera aquí (la quitaron desde otro teléfono o la app cambió de clave). */
fun pideEntrarOtraVez(contexto: Context): Boolean =
    contexto.getSharedPreferences("telegram_sesion", Context.MODE_PRIVATE).getBoolean("entrar_otra_vez", false)

class ClienteTd(private val contexto: Context) : Puerto {
    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.Iniciando)
    val estado: StateFlow<EstadoSesion> = _estado

    private val _enlace = MutableStateFlow<TdApi.ConnectionState?>(null)
    val enlace: StateFlow<TdApi.ConnectionState?> = _enlace

    private val _archivos = MutableSharedFlow<TdApi.File>(extraBufferCapacity = 128, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val archivos: SharedFlow<TdApi.File> = _archivos

    @Volatile private var cliente: Client? = null
    private val candado = Any()

    private val memoria = contexto.getSharedPreferences("telegram_sesion", Context.MODE_PRIVATE)
    @Volatile private var pedidoPorLaPersona = false

    val hayQueEntrarOtraVez: Boolean get() = memoria.getBoolean("entrar_otra_vez", false)

    init { borrarTemporales(); abrir() }

    // Lo que se escuchó o quedó a medias la última vez. TDLib no lo recuerda (useFileDatabase = false) y ocuparía sitio para siempre.
    private fun borrarTemporales() { for (d in listOf("music", "temp")) contexto.filesDir.resolve("tdlib/archivos/$d").deleteRecursively() }

    // TDLib avisa desde su propio hilo, a veces antes de que [cliente] quede guardado: quien responde espera al candado.
    private fun abrir() = synchronized(candado) { _enlace.value = null; cliente = crear() }

    private fun crear(): Client {
        Client.execute(TdApi.SetLogVerbosityLevel(0))
        return Client.create({ o -> alActualizar(o) }, null, null)
    }

    private fun alActualizar(o: TdApi.Object) {
        when (o) {
            is TdApi.UpdateAuthorizationState -> alCambiarAutorizacion(o.authorizationState)
            is TdApi.UpdateConnectionState -> _enlace.value = o.state
            is TdApi.UpdateFile -> _archivos.tryEmit(o.file)
            else -> rechazoDeVerificacion(o)?.let { r -> synchronized(candado) { cliente }?.send(r) { } }
        }
    }

    private fun alCambiarAutorizacion(a: TdApi.AuthorizationState) {
        synchronized(candado) { }
        when (a) {
            is TdApi.AuthorizationStateWaitTdlibParameters ->
                ClaveTelegram.leer(contexto)?.let { _estado.value = EstadoSesion.Iniciando; enviarParametros(it) }
                    ?: run { _estado.value = EstadoSesion.SinClaves }
            is TdApi.AuthorizationStateReady -> { memoria.edit().remove("entrar_otra_vez").putBoolean(CONECTADO, true).apply(); apagarDescargasAutomaticas(); _estado.value = EstadoSesion.Lista }
            is TdApi.AuthorizationStateClosed -> {
                _estado.value = EstadoSesion.Cerrando
                memoria.edit().putBoolean("entrar_otra_vez", !pedidoPorLaPersona).putBoolean(CONECTADO, false).apply()
                pedidoPorLaPersona = false
                // También llega si la persona cerró esta sesión desde otro teléfono: sin empezar de nuevo quedaba «Cerrando sesión…» para siempre.
                terminarCierreDeSesion()
            }
            else -> _estado.value = estadoDe(a)
        }
    }

    private fun enviarParametros(clave: ClaveTelegram.Par) {
        val dir = contexto.filesDir.resolve("tdlib").absolutePath
        val p = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = dir
            filesDirectory = "$dir/archivos"
            databaseEncryptionKey = CifradoClave.claveBase(contexto)
            useFileDatabase = false
            useChatInfoDatabase = true
            useMessageDatabase = false
            useSecretChats = false
            apiId = clave.apiId
            apiHash = clave.apiHash
            systemLanguageCode = "es"
            deviceModel = Build.MODEL ?: "Android"
            systemVersion = Build.VERSION.RELEASE ?: ""
            applicationVersion = "ARVIKO Music ${BuildConfig.VERSION_NAME}"
        }
        cliente?.send(p) { r -> if (r is TdApi.Error) _estado.value = EstadoSesion.NoSoportado("Telegram no pudo abrir su sesión en este teléfono. Cierra la app del todo y vuelve a abrirla.") }
    }

    // Que TDLib no baje nada solo (ni en WiFi): cada descarga la pide el usuario con [DescargaAudio].
    private fun apagarDescargasAutomaticas() {
        val apagado = TdApi.AutoDownloadSettings(false, 0, 0L, 0L, 0, false, false, false, false)
        listOf(TdApi.NetworkTypeMobile(), TdApi.NetworkTypeMobileRoaming(), TdApi.NetworkTypeWiFi(), TdApi.NetworkTypeOther())
            .forEach { cliente?.send(TdApi.SetAutoDownloadSettings(apagado, it)) { } }
    }

    /** TDLib espacia sus reintentos: tras un corte largo tardaba minutos en volver. Avisarle de la red le hace probar ya. */
    fun reconectar() { if (_enlace.value.hayQueReconectar()) conectarDeNuevo() }

    private fun conectarDeNuevo() { cliente?.send(TdApi.SetNetworkType(TdApi.NetworkTypeOther())) { } }

    private suspend fun <T : TdApi.Object> entrar(f: TdApi.Function<T>) = pasoDeEntrada(f, _estado, ::conectarDeNuevo)

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T = suspendCancellableCoroutine { cont: CancellableContinuation<T> ->
        val c = cliente ?: return@suspendCancellableCoroutine cont.resumeWithException(ErrorTelegram(500, "Sin cliente"))
        c.send(f) { r ->
            if (!cont.isActive) return@send
            if (r is TdApi.Error) cont.resumeWithException(ErrorTelegram(r.code, r.message)) else cont.resume(r as T)
        }
    }

    suspend fun enviarTelefono(numero: String) { entrar(TdApi.SetAuthenticationPhoneNumber(numero, null)) }
    suspend fun enviarCodigo(codigo: String) { entrar(TdApi.CheckAuthenticationCode(codigo)) }
    suspend fun enviarClave2fa(clave: String) { entrar(TdApi.CheckAuthenticationPassword(clave)) }
    suspend fun pedirQr() { entrar(TdApi.RequestQrCodeAuthentication(LongArray(0))) }

    /** true si Telegram cerró la sesión como es debido; false si no hubo red y se borró solo lo local. */
    suspend fun cerrarSesion(): Boolean {
        pedidoPorLaPersona = true
        val limpio = withTimeoutOrNull(15_000) { runCatching { enviar(TdApi.LogOut()) }.isSuccess } ?: false
        if (!limpio) cliente?.send(TdApi.Destroy()) { }
        return limpio
    }

    private fun terminarCierreDeSesion() {
        contexto.filesDir.resolve("tdlib").deleteRecursively()
        CifradoClave.olvidar(contexto)
        abrir()
    }
}
