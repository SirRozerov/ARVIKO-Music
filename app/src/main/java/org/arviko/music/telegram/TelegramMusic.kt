package org.arviko.music.telegram

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import org.arviko.music.data.Library
import org.drinkless.tdlib.TdApi

data class ClaveAudio(val chatId: Long, val mensajeId: Long)

/**
 * Punto de entrada de la UI. Se crea una vez (App.telegram, perezoso): TDLib solo arranca cuando la
 * pantalla de Telegram lo toca por primera vez.
 */
class TelegramMusic(private val context: Context, private val library: Library) {
    private val cliente = ClienteTd(context)
    private val red = RedWifi(context)
    private val conChats = BuscaChats(cliente)
    private val chats = RepoChats(conChats)
    private val audios = RepoAudios(conChats)
    private val anuncios = RepoAnuncios(conChats)
    private val visitas = Visitas(conChats)
    /** La persona aceptó escuchar con datos móviles; vale hasta que se cierre la app. */
    @Volatile var datosParaEscuchar = false
    val escuchas = ArchivosDeEscucha(cliente, cliente.archivos, hayRed = red::hayRed) { datosParaEscuchar || red.hayWifi() || org.arviko.music.data.Settings.aceptoGastarDatos }
    private val descarga = DescargaAudio(cliente, cliente.archivos)
    private val almacen = AlmacenRevisionPrefs(context)
    private val fichas = FichasDeChats(context)
    private val revisor = Revisor(conChats, almacen)
    private val importador = ImportadorAudio(context, library.dao, DestinoMediaStore(context))

    val sesion: StateFlow<EstadoSesion> = cliente.estado
    val conexion: Flow<Conexion> get() = seguirConexion(cliente.estado, cliente.enlace, red.cambiosDeRed().avisandoAlVolver(cliente::reconectar))
    fun reconectar() = cliente.reconectar()

    val hayQueEntrarOtraVez: Boolean get() = cliente.hayQueEntrarOtraVez

    suspend fun enviarTelefono(numero: String) = cliente.enviarTelefono(numero)
    suspend fun enviarCodigo(codigo: String) = cliente.enviarCodigo(codigo)
    suspend fun enviarClave2fa(clave: String) = cliente.enviarClave2fa(clave)
    suspend fun pedirQr() = cliente.pedirQr()

    /** Borra la sesión y los datos de TDLib. Las canciones ya bajadas se quedan en la biblioteca. */
    suspend fun cerrarSesion(): Boolean {
        SinGuardar.olvidar()
        visitas.olvidar()
        val limpio = cliente.cerrarSesion()
        almacen.borrarTodo()
        fichas.borrarTodo()
        return limpio
    }

    fun hayWifi(): Boolean = red.hayWifi()
    fun cambiosDeWifi(): Flow<Boolean> = red.cambios()

    suspend fun listarChats(): ListaChats = chats.listar()
    suspend fun fichaDe(chatId: Long): FichaChat? {
        val chat = chats.chat(chatId) ?: return null
        return FichaChat(chat.copy(fotoRuta = chats.foto(chat)), chats.cuantosAudios(chatId)).also(fichas::guardar)
    }
    suspend fun fotoDe(chat: ChatTg): String? = chats.foto(chat)

    suspend fun audiosDe(chatId: Long, desde: Long = 0L, minimo: Int = 30): PaginaAudios = audios.pagina(chatId, desde, minimo)

    suspend fun buscarAudios(chatId: Long, texto: String, desde: Long = 0L): PaginaAudios = audios.buscar(chatId, texto, desde)

    suspend fun canalPublico(nombre: String): ChatTg? = chats.publico(nombre)

    suspend fun estoyDentro(chatId: Long) = chats.estoyDentro(chatId)
    suspend fun unirse(chatId: Long) = chats.unirse(chatId)

    fun seVieron(lista: List<AudioTg>) = visitas.seVieron(lista)
    fun seOyo(audio: AudioTg) = visitas.seOyo(audio)

    suspend fun anuncioDe(chatId: Long): AnuncioTg? = anuncios.de(chatId)
    suspend fun anuncioVisto(a: AnuncioTg) = anuncios.visto(a)
    suspend fun anuncioAbierto(a: AnuncioTg) = anuncios.abierto(a)

    /** Canciones ya guardadas en la biblioteca, para marcarlas «ya la tienes» y no bajarlas dos veces. */
    fun descargadas(): Flow<Set<ClaveAudio>> = library.dao.telegramKeys().combine(library.enTelefono) { l, hay -> l.filter { hay == null || it.songId in hay }.map { ClaveAudio(it.chatId, it.messageId) }.toSet() }

    /**
     * Baja un audio que la persona eligió y lo pasa a la biblioteca. Devuelve el id de la canción.
     * Cancelar la corrutina cancela la descarga. La UI avisa antes si no [hayWifi].
     */
    suspend fun descargar(audio: AudioTg, alProgreso: (Long, Long) -> Unit = { _, _ -> }): Long {
        importador.idDeDescargada(audio.chatId, audio.mensajeId)?.let { return it }
        val id = escuchas.guardando(audio.archivoId) {
            val ruta = descarga.descargar(audio, alProgreso)
            val portada = audios.conPortadas(listOf(audio)).first().portadaRuta
            importador.registrar(audio, ruta, portada)
        }
        // Si la está escuchando, borrarla ahora la cortaría: se borra después con las demás.
        if (!escuchas.enUso(audio.archivoId)) runCatching { cliente.enviar(TdApi.DeleteFile(audio.archivoId)) }
        library.refresh()
        return id
    }

    /** La cola de un canal: las que ya están en el teléfono suenan desde ahí y no gastan datos. */
    suspend fun paraEscuchar(lista: List<AudioTg>): List<org.arviko.music.data.Song> {
        val mias = (library.songs.value + library.ocultas.value).associateBy { it.id }
        val ya = library.dao.telegramSongs().associate { ClaveAudio(it.chatId, it.messageId) to it.songId }
        return lista.map { a -> ya[ClaveAudio(a.chatId, a.mensajeId)]?.let(mias::get) ?: SinGuardar.poner(a) }
    }

    fun elegidosParaRevisar(): Set<Long> = revisor.elegidos()
    suspend fun elegirParaRevisar(chatId: Long, elegido: Boolean) = revisor.elegir(chatId, elegido)

    /** Audios nuevos de los chats elegidos desde la última vez que se marcaron vistos. No baja nada. */
    suspend fun revisarNuevas(chatIds: Collection<Long> = revisor.elegidos()): List<NuevasDeChat> = revisor.revisar(chatIds)
    fun marcarVistas(r: NuevasDeChat) = revisor.marcarVistos(r)

    suspend fun crearListaDeCanal(chat: ChatTg): Long? = importador.listaDesdeCanal(chat.id, chat.titulo, chats.foto(chat))
}
