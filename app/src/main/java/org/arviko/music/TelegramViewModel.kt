package org.arviko.music

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.arviko.music.telegram.AlmacenRevisionPrefs
import org.arviko.music.telegram.AudioTg
import org.arviko.music.telegram.ChatTg
import org.arviko.music.telegram.ClaveAudio
import org.arviko.music.telegram.EstadoSesion
import org.arviko.music.telegram.FichaChat
import org.arviko.music.telegram.FichasDeChats
import org.arviko.music.telegram.ErrorUi
import org.arviko.music.telegram.ListaChats
import org.arviko.music.telegram.NuevasDeChat
import org.arviko.music.telegram.TipoChat
import org.arviko.music.telegram.claveDe
import org.arviko.music.telegram.errorParaMostrar
import org.arviko.music.telegram.filtrarAudios
import org.arviko.music.telegram.juntarAudios
import org.arviko.music.telegram.hayCuentaDeTelegram

sealed interface CargaChats {
    data object Cargando : CargaChats
    data class Lista(val chats: ListaChats) : CargaChats
    data class Fallo(val error: ErrorUi) : CargaChats
}

data class AudiosDeChat(
    val chatId: Long = 0,
    val audios: List<AudioTg> = emptyList(),
    val siguienteDesde: Long? = null,
    val cargando: Boolean = false,
    val terminado: Boolean = false,
    val error: ErrorUi? = null,
    val busqueda: String = "",
)

sealed interface Progreso {
    data object Esperando : Progreso
    data object EsperandoWifi : Progreso
    data class Bajando(val bajado: Long, val total: Long) : Progreso
    data class Fallo(val texto: String) : Progreso
}

/** Lo que se sabe del canal del artista que se está mirando. */
data class CanalDeArtista(val nombre: String, val chat: ChatTg? = null, val dentro: Boolean = false, val entrando: Boolean = false, val fallo: String? = null)

data class CanalNuevo(val titulo: String, val resultado: NuevasDeChat)

sealed interface Revision {
    data object Buscando : Revision
    data class Resultados(val canales: List<CanalNuevo>) : Revision
    data class Fallo(val error: ErrorUi) : Revision
}

private const val DESCARGAS_A_LA_VEZ = 2
/** Lo que se espera desde la última letra, para no pedirle a Telegram una búsqueda por cada una. */
private const val PAUSA_AL_ESCRIBIR_MS = 450L
/** Unas 300 canciones: de sobra para un rato, sin pedirle a Telegram un canal enorme entero. */
private const val PAGINAS_DE_TODO = 10

class TelegramViewModel(app: Application) : AndroidViewModel(app) {
    // Perezoso: TDLib solo arranca cuando una pantalla de Telegram (o la revisión al abrir) lo necesita.
    val tg by lazy { (app as App).telegram }

    val ocupado = MutableStateFlow(false)
    val error = MutableStateFlow<ErrorUi?>(null)
    val finEsperaMs = MutableStateFlow(0L)
    val aviso = MutableStateFlow<String?>(null)

    private val _chats = MutableStateFlow<CargaChats>(CargaChats.Cargando)
    val chats: StateFlow<CargaChats> = _chats
    val elegidosParaRevisar = MutableStateFlow<Set<Long>>(emptySet())

    private val _audios = MutableStateFlow(AudiosDeChat())
    val audios: StateFlow<AudiosDeChat> = _audios
    private val _hallados = MutableStateFlow(AudiosDeChat())
    val hallados: StateFlow<AudiosDeChat> = _hallados
    private val _encontradas = MutableStateFlow<List<AudioTg>>(emptyList())
    /** Todo lo que salió en las búsquedas de este canal: lo elegido en una sigue elegido al buscar otra cosa. */
    val encontradas: StateFlow<List<AudioTg>> = _encontradas
    private var buscandoEnCanal: Job? = null
    val elegidas = MutableStateFlow<Set<ClaveAudio>>(emptySet())

    private val _progreso = MutableStateFlow<Map<ClaveAudio, Progreso>>(emptyMap())
    val progreso: StateFlow<Map<ClaveAudio, Progreso>> = _progreso
    private val trabajos = HashMap<ClaveAudio, Job>()
    private val turnos = Semaphore(DESCARGAS_A_LA_VEZ)

    val revision = MutableStateFlow<Revision?>(null)
    val elegidasRevision = MutableStateFlow<Set<ClaveAudio>>(emptySet())
    /** Lo último que apareció en los chats elegidos y la persona aún no abrió desde Descargas. */
    val novedades = MutableStateFlow<List<CanalNuevo>>(emptyList())
    private var abiertaDesdeDescargas = false
    private val _fichas = MutableStateFlow<List<FichaChat>>(emptyList())
    val fichas: StateFlow<List<FichaChat>> = _fichas
    private val alDia = HashSet<Long>()
    /** Sin cuenta no se arranca TDLib solo para decirlo. */
    fun conexion(): kotlinx.coroutines.flow.Flow<org.arviko.music.telegram.Conexion?> =
        if (hayCuenta) tg.conexion
        else kotlinx.coroutines.flow.flowOf(org.arviko.music.telegram.Conexion.SesionCerrada.takeIf { org.arviko.music.telegram.pideEntrarOtraVez(getApplication()) })
    val hayCuenta: Boolean get() = hayCuentaDeTelegram(getApplication())
    private val _enCurso = MutableStateFlow<Map<ClaveAudio, AudioTg>>(emptyMap())
    val enCurso: StateFlow<Map<ClaveAudio, AudioTg>> = _enCurso
    private var yaPregunto = false
    private var buscandoNuevas: Job? = null

    private var intento: Job? = null

    private fun intentar(bloque: suspend () -> Unit) {
        if (ocupado.value) return
        ocupado.value = true
        error.value = null
        intento = viewModelScope.launch {
            try { bloque() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                val u = errorParaMostrar(e)
                error.value = u
                finEsperaMs.value = u.segundosEspera?.let { System.currentTimeMillis() + it * 1000L } ?: 0L
            } finally { ocupado.value = false }
        }
    }

    fun limpiarError() { error.value = null; finEsperaMs.value = 0L }
    fun dejarIntento() { intento?.cancel(); limpiarError() }

    fun enviarTelefono(numero: String) = intentar { tg.enviarTelefono(numero) }
    fun enviarCodigo(codigo: String) = intentar { tg.enviarCodigo(codigo) }
    fun enviarClave2fa(clave: String) = intentar { tg.enviarClave2fa(clave) }
    fun pedirQr() = intentar { tg.pedirQr() }

    fun cerrarSesion() {
        viewModelScope.launch {
            cancelarTodo()
            getApplication<App>().player.quitarSinGuardar()
            val limpio = tg.cerrarSesion()
            _chats.value = CargaChats.Cargando
            _audios.value = AudiosDeChat()
            olvidarBusqueda()
            elegidas.value = emptySet()
            elegidosParaRevisar.value = emptySet()
            anuncio.value = null
            canalDeArtista.value = null
            _fichas.value = emptyList()
            novedades.value = emptyList()
            alDia.clear()
            aviso.value = if (limpio) "Sesión cerrada. Tus canciones se quedan en el teléfono."
            else "Sesión cerrada en este teléfono. Telegram no respondió: puedes quitarla desde Telegram, en Dispositivos."
        }
    }

    fun cargarChats(forzar: Boolean = false) {
        if (!forzar && _chats.value is CargaChats.Lista) return
        _chats.value = CargaChats.Cargando
        viewModelScope.launch {
            try {
                _chats.value = CargaChats.Lista(tg.listarChats())
                elegidosParaRevisar.value = tg.elegidosParaRevisar()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _chats.value = CargaChats.Fallo(errorParaMostrar(e))
            }
        }
    }

    fun chatPorId(id: Long, titulo: String): ChatTg {
        val lista = (_chats.value as? CargaChats.Lista)?.chats
        return lista?.let { it.todos.firstOrNull { c -> c.id == id } } ?: ChatTg(id, titulo, TipoChat.CANAL, null, null)
    }

    /** Pinta lo guardado de los chats elegidos y, una vez por apertura, lo pone al día con Telegram. Sin cuenta no arranca nada. */
    fun mostrarElegidos() {
        val ids = AlmacenRevisionPrefs(getApplication()).elegidos()
        _fichas.value = FichasDeChats(getApplication()).leer(ids)
        novedades.update { l -> l.filter { it.resultado.chatId in ids } }
        if (ids.isEmpty() || !hayCuenta || alDia.containsAll(ids)) return
        viewModelScope.launch {
            if (withTimeoutOrNull(20_000) { tg.sesion.first { it != EstadoSesion.Iniciando } } != EstadoSesion.Lista) return@launch
            (ids - alDia).forEach { id ->
                try { if (tg.fichaDe(id) != null) alDia += id } catch (e: CancellationException) { throw e } catch (e: Exception) { return@forEach }
            }
            _fichas.value = FichasDeChats(getApplication()).leer(AlmacenRevisionPrefs(getApplication()).elegidos())
        }
    }

    val canalDeArtista = MutableStateFlow<CanalDeArtista?>(null)
    private var viendoArtista: Job? = null

    /** Busca el canal público de un artista y trae sus canciones, sin unirse a él. */
    fun verArtista(nombre: String) {
        val antes = canalDeArtista.value
        if (antes?.nombre == nombre && antes.chat != null) { abrirChat(antes.chat.id); return }
        viendoArtista?.cancel()
        canalDeArtista.value = CanalDeArtista(nombre)
        viendoArtista = viewModelScope.launch {
            canalDeArtista.value = try {
                esperarSesion()
                val chat = tg.canalPublico(nombre)
                if (chat?.tipo != TipoChat.CANAL) CanalDeArtista(nombre, fallo = "Este canal solo se puede oír en Telegram.")
                else { abrirChat(chat.id); CanalDeArtista(nombre, chat, dentro = tg.estoyDentro(chat.id)) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { CanalDeArtista(nombre, fallo = errorParaMostrar(e).texto) }
        }
    }

    fun reconectar() = tg.reconectar()

    /** Solo se llama cuando la persona toca «Unirme al canal». */
    fun unirmeAlCanal() {
        val antes = canalDeArtista.value ?: return
        val chat = antes.chat ?: return
        if (antes.dentro || antes.entrando) return
        canalDeArtista.value = antes.copy(entrando = true)
        viewModelScope.launch {
            var dentro = false
            try {
                dentro = tg.unirse(chat.id)
                if (!dentro) aviso.value = "Telegram no te dejó entrar ahora. Prueba desde Telegram."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { aviso.value = errorParaMostrar(e).texto }
            canalDeArtista.update { if (it?.nombre == antes.nombre) it.copy(dentro = dentro, entrando = false) else it }
        }
    }

    fun revisarEsteCanal(chat: ChatTg, activar: Boolean) {
        viewModelScope.launch {
            try {
                tg.elegirParaRevisar(chat.id, activar)
                elegidosParaRevisar.value = tg.elegidosParaRevisar()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                aviso.value = errorParaMostrar(e).texto
            }
        }
    }

    fun abrirChat(chatId: Long) {
        if (_audios.value.chatId == chatId) return
        _audios.value = AudiosDeChat(chatId = chatId)
        olvidarBusqueda()
        elegidas.value = emptySet()
        cargarMasAudios()
        anuncio.value = null
        viewModelScope.launch {
            val a = try { esperarSesion(); tg.anuncioDe(chatId) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (_audios.value.chatId == chatId) anuncio.value = a
        }
    }

    val reproductor get() = getApplication<App>().player.state

    /** La fila del canal que corresponde a la canción que suena, esté guardada o no. */
    suspend fun claveDeCancion(id: Long): ClaveAudio? =
        if (id < 0) org.arviko.music.telegram.SinGuardar.audio(id)?.let(::claveDe)
        else getApplication<App>().library.dao.telegramSongs().firstOrNull { it.songId == id }?.let { ClaveAudio(it.chatId, it.messageId) }

    /** Pone la canción y, detrás, las demás de [entre] o, sin ella, las del canal. Si ya es la que suena, la pausa o la sigue. */
    fun escuchar(a: AudioTg, entre: List<AudioTg>? = null) {
        val player = getApplication<App>().player
        viewModelScope.launch {
            trayendoMas?.cancel()
            val lista = (entre ?: _audios.value.audios).takeIf { a in it } ?: listOf(a)
            val cola = tg.paraEscuchar(lista)
            val i = lista.indexOf(a)
            if (player.state.value.currentId == cola[i].id) player.togglePlay() else player.play(cola, i)
        }
    }

    private var trayendoMas: Job? = null

    /** Pone el canal desde el principio y va añadiendo detrás las que aún no se habían cargado, mientras siga siendo esa la cola. */
    fun escucharTodo(chatId: Long) {
        val player = getApplication<App>().player
        val abierto = _audios.value.takeIf { it.chatId == chatId && it.audios.isNotEmpty() } ?: return
        val lista = abierto.audios
        trayendoMas?.cancel()
        trayendoMas = viewModelScope.launch {
            val cola = tg.paraEscuchar(lista)
            player.play(cola, 0)
            var desde = abierto.siguienteDesde
            // Recién abierta la app, el reproductor tarda un momento en conectarse y la cola aún se ve vacía.
            withTimeoutOrNull(10_000) { player.state.first { cola[0].id in it.queueIds } } ?: return@launch
            val puestas = lista.mapTo(HashSet()) { it.mensajeId }
            repeat(PAGINAS_DE_TODO) {
                val pagina = try { tg.audiosDe(chatId, desde ?: return@launch) } catch (e: CancellationException) { throw e } catch (e: Exception) { return@launch }
                desde = pagina.siguienteDesde
                val mas = tg.paraEscuchar(pagina.audios.filter { puestas.add(it.mensajeId) })
                if (cola[0].id !in player.state.value.queueIds) return@launch
                if (mas.isNotEmpty()) player.addToQueue(mas)
            }
        }
    }

    fun seVieron(lista: List<AudioTg>) = tg.seVieron(lista)

    val anuncio = MutableStateFlow<org.arviko.music.telegram.AnuncioTg?>(null)
    private val anunciosVistos = HashSet<Pair<Long, Long>>()

    fun anuncioVisto(a: org.arviko.music.telegram.AnuncioTg) {
        if (anunciosVistos.add(a.chatId to a.id)) viewModelScope.launch { runCatching { tg.anuncioVisto(a) } }
    }
    fun anuncioAbierto(a: org.arviko.music.telegram.AnuncioTg) { viewModelScope.launch { runCatching { tg.anuncioAbierto(a) } } }

    // Al tocar un canal nada más abrir la app, TDLib aún no terminó de entrar y rechaza cualquier pedido.
    private suspend fun esperarSesion() {
        val estado = withTimeoutOrNull(20_000) { tg.sesion.first { it != EstadoSesion.Iniciando } } ?: throw java.io.IOException("Telegram no arrancó")
        if (estado != EstadoSesion.Lista) throw org.arviko.music.telegram.ErrorTelegram(401, "Sesión cerrada")
    }

    fun cargarMasAudios() {
        val actual = _audios.value
        if (actual.cargando || actual.terminado) return
        _audios.value = actual.copy(cargando = true, error = null)
        viewModelScope.launch {
            try {
                esperarSesion()
                val pagina = tg.audiosDe(actual.chatId, actual.siguienteDesde ?: 0L)
                _audios.update { a ->
                    if (a.chatId != actual.chatId) a
                    else {
                        val vistos = a.audios.map { it.mensajeId }.toSet()
                        a.copy(audios = a.audios + pagina.audios.filter { it.mensajeId !in vistos }, siguienteDesde = pagina.siguienteDesde, terminado = pagina.siguienteDesde == null, cargando = false)
                    }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _audios.update { if (it.chatId == actual.chatId) it.copy(cargando = false, error = errorParaMostrar(e)) else it }
            }
        }
    }

    private fun olvidarBusqueda() {
        buscandoEnCanal?.cancel()
        _hallados.value = AudiosDeChat()
        _encontradas.value = emptyList()
    }

    /** Enseña al momento lo que ya está cargado y lo completa con lo que Telegram encuentra en todo el canal. */
    fun buscarEnCanal(chatId: Long, texto: String) {
        val q = texto.trim()
        val antes = _hallados.value
        if (antes.chatId == chatId && antes.busqueda == q) return
        buscandoEnCanal?.cancel()
        if (q.isEmpty()) { _hallados.value = AudiosDeChat(); return }
        val cargados = _audios.value.takeIf { it.chatId == chatId }?.audios.orEmpty()
        _hallados.value = AudiosDeChat(chatId, filtrarAudios(cargados, q), cargando = true, busqueda = q)
        buscandoEnCanal = viewModelScope.launch { delay(PAUSA_AL_ESCRIBIR_MS); traerHallados() }
    }

    fun cargarMasHallados() {
        val actual = _hallados.value
        if (actual.busqueda.isEmpty() || actual.cargando || actual.terminado) return
        _hallados.value = actual.copy(cargando = true, error = null)
        buscandoEnCanal = viewModelScope.launch { traerHallados() }
    }

    private suspend fun traerHallados() {
        val actual = _hallados.value
        fun siSigue(cambio: (AudiosDeChat) -> AudiosDeChat) = _hallados.update { if (it.chatId == actual.chatId && it.busqueda == actual.busqueda) cambio(it) else it }
        try {
            esperarSesion()
            val pagina = tg.buscarAudios(actual.chatId, actual.busqueda, actual.siguienteDesde ?: 0L)
            siSigue { it.copy(audios = juntarAudios(it.audios, pagina.audios), siguienteDesde = pagina.siguienteDesde, terminado = pagina.siguienteDesde == null, cargando = false) }
            _encontradas.update { juntarAudios(it, pagina.audios) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            siSigue { it.copy(cargando = false, error = errorParaMostrar(e)) }
        }
    }

    fun alternarElegida(clave: ClaveAudio) = elegidas.update { if (clave in it) it - clave else it + clave }
    fun alternarElegidaRevision(clave: ClaveAudio) = elegidasRevision.update { if (clave in it) it - clave else it + clave }

    /** Solo se llama desde el botón de la persona, después de los avisos de WiFi y permiso. Sin [conDatos], cada canción espera a que haya WiFi. */
    fun descargar(lista: List<AudioTg>, conDatos: Boolean = false) {
        lista.forEach { a ->
            val clave = claveDe(a)
            if (trabajos[clave]?.isActive == true) return@forEach
            _enCurso.update { it + (clave to a) }
            _progreso.update { it + (clave to Progreso.Esperando) }
            trabajos[clave] = viewModelScope.launch {
                try {
                    turnos.withPermit {
                        if (!conDatos) esperarWifi(clave)
                        conReintentos { tg.descargar(a) { bajado, total ->
                            _progreso.update { m ->
                                val ahora = m[clave]
                                if (ahora is Progreso.Bajando && bajado - ahora.bajado < PASO_PROGRESO && bajado < total) m else m + (clave to Progreso.Bajando(bajado, total))
                            }
                        } }
                    }
                    _progreso.update { it - clave }
                    elegidas.update { it - clave }
                    elegidasRevision.update { it - clave }
                } catch (e: CancellationException) {
                    _progreso.update { it - clave }
                    throw e
                } catch (e: Exception) {
                    _progreso.update { it + (clave to Progreso.Fallo(errorParaMostrar(e).texto)) }
                }
            }
        }
    }

    private suspend fun esperarWifi(clave: ClaveAudio) {
        val red = org.arviko.music.telegram.RedWifi(getApplication())
        while (org.arviko.music.data.Settings.descargasSoloWifi.value && !red.hayWifi()) {
            _progreso.update { it + (clave to Progreso.EsperandoWifi) }
            delay(3_000)
        }
        _progreso.update { it + (clave to Progreso.Esperando) }
    }

    // TDLib guarda el trozo ya bajado: al volver a pedir el archivo sigue donde se quedó.
    private suspend fun <T> conReintentos(bloque: suspend () -> T): T {
        var intento = 0
        while (true) {
            try { return bloque() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                intento++
                if (!org.arviko.music.telegram.valeReintentar(e, intento)) throw e
                val red = org.arviko.music.telegram.RedWifi(getApplication())
                while (!red.hayRed()) delay(5_000)
                delay(3_000L * intento)
            }
        }
    }

    fun cancelar(clave: ClaveAudio) { trabajos.remove(clave)?.cancel(); _progreso.update { it - clave } }
    fun cancelarTodo() { trabajos.values.forEach { it.cancel() }; trabajos.clear(); _progreso.value = emptyMap() }
    fun descartarFallo(clave: ClaveAudio) = _progreso.update { if (it[clave] is Progreso.Fallo) it - clave else it }

    fun crearListaDeCanal(chat: ChatTg) {
        viewModelScope.launch {
            aviso.value = try {
                if (tg.crearListaDeCanal(chat) != null) "Lista creada. La encuentras en Listas." else "Aún no bajaste canciones de este canal."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { "No se pudo crear la lista." }
        }
    }

    /** Una vez por apertura de la app: revisa en silencio y solo enseña algo si hay canciones nuevas; antes solo si la persona ya eligió alguno y la sesión está lista. */
    fun alAbrirApp() {
        if (yaPregunto) return
        yaPregunto = true
        if (!org.arviko.music.data.Settings.tgAuto.value) return
        if (org.arviko.music.data.Settings.tgSoloWifi.value && !org.arviko.music.telegram.RedWifi(getApplication()).hayWifi()) return
        viewModelScope.launch {
            if (AlmacenRevisionPrefs(getApplication()).elegidos().isEmpty()) return@launch
            val estado = withTimeoutOrNull(20_000) { tg.sesion.first { it != EstadoSesion.Iniciando } }
            if (estado == EstadoSesion.PideTelefono && tg.hayQueEntrarOtraVez) aviso.value = org.arviko.music.ui.ENTRAR_OTRA_VEZ
            if (estado != EstadoSesion.Lista || tg.elegidosParaRevisar().isEmpty()) return@launch
            val nuevas = try { tg.revisarNuevas() } catch (e: CancellationException) { throw e } catch (e: Exception) { return@launch }
            val conNovedades = nuevas.filter { it.error == null && it.audios.isNotEmpty() }
            if (conNovedades.isEmpty()) return@launch
            val nombres = runCatching { nombresDeChats() }.getOrDefault(emptyMap())
            val canales = conNovedades.map { CanalNuevo(nombres[it.chatId] ?: "Canal", it) }
            novedades.value = canales
            if (revision.value != null) return@launch
            elegidasRevision.value = emptySet()
            abiertaDesdeDescargas = false
            revision.value = Revision.Resultados(canales)
        }
    }

    fun revisarAhora() = responderRevision(true)

    fun verNovedades() {
        if (novedades.value.isEmpty()) return
        elegidasRevision.value = emptySet()
        abiertaDesdeDescargas = true
        revision.value = Revision.Resultados(novedades.value)
    }

    fun responderRevision(quiere: Boolean) {
        buscandoNuevas?.cancel()
        if (!quiere) { revision.value = null; return }
        val falta = when {
            tg.sesion.value != EstadoSesion.Lista -> "Primero entra a tu cuenta de Telegram."
            tg.elegidosParaRevisar().isEmpty() -> "Elige al menos un canal para avisarte."
            else -> null
        }
        if (falta != null) { revision.value = Revision.Fallo(ErrorUi(falta)); return }
        abiertaDesdeDescargas = true
        revision.value = Revision.Buscando
        elegidasRevision.value = emptySet()
        buscandoNuevas = viewModelScope.launch {
            try {
                val nuevas = tg.revisarNuevas()
                val nombres = nombresDeChats()
                revision.value = Revision.Resultados(nuevas.map { CanalNuevo(nombres[it.chatId] ?: "Canal", it) })
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                revision.value = Revision.Fallo(errorParaMostrar(e))
            }
        }
    }

    private suspend fun nombresDeChats(): Map<Long, String> {
        val lista = (_chats.value as? CargaChats.Lista)?.chats ?: tg.listarChats().also { _chats.value = CargaChats.Lista(it) }
        return lista.todos.associate { it.id to it.titulo }
    }

    fun terminarRevision() {
        (revision.value as? Revision.Resultados)?.canales?.forEach { tg.marcarVistas(it.resultado) }
        if (abiertaDesdeDescargas) novedades.value = emptyList()
        revision.value = null
        elegidasRevision.value = emptySet()
    }

    private companion object { const val PASO_PROGRESO = 64 * 1024L }
}
