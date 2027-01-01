package org.arviko.music.player

import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.arviko.music.data.Settings
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import org.arviko.music.telegram.FuenteTelegram
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.data.Play
import org.arviko.music.widget.WidgetMusic
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sound: SoundEngine? = null

    override fun onCreate() {
        super.onCreate()
        vivo = this
        val eq = EqProcessor()
        senal = eq.senal
        val player = ExoPlayer.Builder(this, Renderers(this, eq))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            // Sin esto, en muchos teléfonos baratos la CPU se duerme con la pantalla apagada y la música da saltos.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DataSource.Factory { DefaultDataSource(this, FuenteDeFuera(FuenteTelegram { (application as App).telegram.escuchas.also { escuchas = it } }) { CacheDeMuestras.fuente(this) }) }, org.arviko.music.clip.lectoresExactos()))
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                contarEscucha(reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                // Repetir la lista es lo normal en la app, pero una nota de voz suelta sonaría sin parar.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && player.repeatMode == Player.REPEAT_MODE_ALL && mediaItem?.mediaId?.toLongOrNull()?.let(org.arviko.music.data.Abiertas::es) == true) player.pause()
                // Con la pantalla apagada Android duerme también el Wi-Fi.
                player.setWakeMode(if (mediaItem?.sinGuardar == true) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
            }

            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED)) contarEscucha()
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) { ponerOrdenGuardado(p); soltarEscuchas(p) }
                if (events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) UltimaCola(this@PlaybackService).mezcla = p.shuffleModeEnabled
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) guardarCola(p)
                // Tras un archivo borrado o dañado el reproductor se queda parado del todo: al pasar a otra canción, desde donde sea, hay que prepararlo otra vez.
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && p.playbackState == Player.STATE_IDLE && p.playerError != null && p.mediaItemCount > 0) p.prepare()
                if (events.contains(Player.EVENT_REPEAT_MODE_CHANGED)) WidgetMusic.guardarRepetir(this@PlaybackService, p.repeatMode)
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) cancionActual.value = p.currentMediaItem?.mediaId?.toLongOrNull()
                if (events.contains(Player.EVENT_MEDIA_METADATA_CHANGED) || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) actualizarWidget(p)
            }
        })
        player.addListener(SaltaDanadas(player, ::avisarSaltada))
        largos = SigueLargos(player, Posiciones(this), { Settings.seguirLargos.value }, ::avisarSeguida).also(player::addListener)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) { realce?.release(); realce = null; aplicarRealce(audioSessionId) }
        })
        scope.launch(Dispatchers.Main) { org.arviko.music.data.Volumen.extra.collect { aplicarRealce(player.audioSessionId) } }
        player.repeatMode = WidgetMusic.repetirGuardado(this)
        player.shuffleModeEnabled = UltimaCola(this).mezcla
        scope.launch {
            runCatching {
                val lib = (application as App).library
                lib.repararFechas()
                cancionActual.combine(lib.dao.favorites()) { id, favoritas -> id to (id != null && id in favoritas) }
                    .collect { (id, fav) -> if (id != null) WidgetMusic.guardarFavorita(this@PlaybackService, fav) }
            }
        }
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().also { it.setSmallIcon(org.arviko.music.R.drawable.ic_notification) })
        val open = android.app.PendingIntent.getActivity(
            this, 0, Intent(this, org.arviko.music.PantallaPrincipal::class.java), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val engine = SoundEngine(this, player, eq, ::crearDespedida).also { sound = it }
        engine.recorridoDeCola = ::sacarOrdenDeCola
        engine.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    WidgetMusic.cambiarSuena(this@PlaybackService, WidgetMusic.suena(p))
                }
            }
        })
        session = MediaSession.Builder(this, engine).setCallback(retomar).setBitmapLoader(CoverBitmapLoader(this)).setSessionActivity(open).build()
        // Con la app cerrada el widget arranca el servicio sin que nadie se conecte a la sesión: sin esto no habría tarjeta multimedia.
        session?.let(::addSession)
        contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, volumenDelTelefono)
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(auriculares, aviso)
    }

    // Sin foco de audio propio: el reproductor de siempre ya lo tiene, y pedirlo otra vez lo pararía a él.
    private fun crearDespedida(eq: EqProcessor) = ExoPlayer.Builder(this, Renderers(this, eq))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        .build()

    companion object {
        private const val ENTRADA_MS = 500L
        private var vivo: PlaybackService? = null

        fun suenaSinGuardar() = vivo?.session?.player?.currentMediaItem?.mediaId?.startsWith("-") == true

        fun repetir(modo: Int) { vivo?.session?.player?.repeatMode = modo }

        /** Recorrido que debe quedar en cuanto la cola de ahora, con lo que se le añada o quite, sea [ids]; esos cambios llegan al reproductor un poco después de pedirlos. */
        fun pedirRecorrido(ids: List<String>, orden: List<Int>?) {
            val s = vivo ?: return
            s.ordenGuardado = orden?.let { ids to it }
            s.sound?.reproductor?.let(s::ponerOrdenGuardado)
        }

        /** Recorrido con el que debe entrar la próxima cola [ids]; con null, si va mezclada, empieza por la elegida. */
        fun pedirRecorridoDeCola(ids: List<String>, orden: List<Int>?) {
            val s = vivo ?: return
            s.ordenGuardado = null
            s.ordenDeCola = orden?.let { ids to it }
        }

        /** Trae la última cola en pausa, para verla sin que empiece a sonar. */
        fun preparar(siNoHay: () -> Unit) {
            val s = vivo ?: return siNoHay()
            val p = s.session?.player ?: return siNoHay()
            // Al vaciar la cola mientras sonaba, el reproductor sigue queriendo sonar en cuanto reciba canciones.
            if (p.mediaItemCount == 0) p.pause()
            s.conCola(p, siNoHay) { }
        }

        fun reanudar(salto: Int = 0, siNoHay: () -> Unit) {
            val s = vivo ?: return siNoHay()
            val p = s.session?.player ?: return siNoHay()
            s.conCola(p, siNoHay) {
                if (salto > 0) p.seekToNextMediaItem() else if (salto < 0) p.seekToPreviousMediaItem()
                Util.handlePlayButtonAction(p)
            }
        }
    }

    private var largos: SigueLargos? = null

    private fun avisarSeguida(ms: Long) {
        tostada?.cancel()
        tostada = android.widget.Toast.makeText(this, "Sigo por ${org.arviko.music.data.formatDuration(ms)}. Toca «Anterior» para empezar de nuevo.", android.widget.Toast.LENGTH_LONG).also { it.show() }
    }

    private var tostada: android.widget.Toast? = null
    private var saltadas = 0
    private val olvidarSaltadas = Runnable { saltadas = 0 }

    private fun avisarSaltada(item: MediaItem, codigo: Int, ninguna: Boolean) {
        aviso.removeCallbacks(olvidarSaltadas)
        aviso.postDelayed(olvidarSaltadas, 5_000)
        saltadas++
        val texto = when {
            ninguna && saltadas > 1 -> "No se pudo leer ninguna canción de la cola"
            saltadas > 1 -> "Salté $saltadas canciones que no se pudieron leer"
            else -> "«${item.mediaMetadata.title ?: "Canción"}»: ${motivoDeError(codigo)}"
        }
        // Con muchas dañadas seguidas, un aviso por cada una saldría durante minutos: se deja solo el último.
        tostada?.cancel()
        tostada = android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_SHORT).also { it.show() }
    }

    private val cancionActual = MutableStateFlow<Long?>(null)

    private val volumenDelTelefono = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { org.arviko.music.data.Volumen.sincronizar(this@PlaybackService); contarMonedas() }
    }

    private var realce: android.media.audiofx.LoudnessEnhancer? = null

    // Sobre 100 el volumen sube la ganancia de la música (LoudnessEnhancer); a 100 queda apagado y no toca el sonido.
    private fun aplicarRealce(sesion: Int) {
        if (sesion == C.AUDIO_SESSION_ID_UNSET || sesion == 0) return
        val extra = org.arviko.music.data.Volumen.extra.value
        if (realce == null) realce = runCatching { android.media.audiofx.LoudnessEnhancer(sesion) }.getOrNull()
        realce?.runCatching {
            setTargetGain((2000 * kotlin.math.log10(extra / 100.0)).toInt())
            enabled = extra > 100
        }
    }

    private suspend fun leerColaGuardada(): MediaSession.MediaItemsWithStartPosition? {
        val lib = (application as App).library
        if (lib.songs.value.isEmpty()) lib.refresh()
        val cola = UltimaCola(this).recuperar(lib.songs.value.associateBy { it.id }) ?: return null
        ordenDeCola = cola.orden?.let { cola.canciones.map { s -> s.id.toString() } to it }
        return MediaSession.MediaItemsWithStartPosition(cola.canciones.map(::itemDe), cola.indice, cola.posicionMs)
    }

    // Media3 mezcla de nuevo cada vez que recibe una cola; al recuperarla se le devuelve el recorrido que llevaba.
    @Volatile private var ordenDeCola: Pair<List<String>, List<Int>>? = null
    private var ordenGuardado: Pair<List<String>, List<Int>>? = null

    private fun sacarOrdenDeCola(items: List<MediaItem>): List<Int>? {
        val (ids, orden) = ordenDeCola ?: return null
        if (orden.size != ids.size || items.map { it.mediaId } != ids) return null
        ordenDeCola = null
        return orden
    }

    private fun ponerOrdenGuardado(p: Player) {
        val (ids, orden) = ordenGuardado ?: return
        if (p !is ExoPlayer || p.mediaItemCount != ids.size || orden.size != ids.size) return
        if (ids.indices.any { p.getMediaItemAt(it).mediaId != ids[it] }) return
        ordenGuardado = null
        p.setShuffleOrder(DefaultShuffleOrder(orden.toIntArray(), SystemClock.elapsedRealtime()))
    }

    private fun recorrido(p: Player): List<Int>? {
        if (p !is ExoPlayer || !p.shuffleModeEnabled) return null
        val orden = p.shuffleOrder
        return generateSequence(orden.firstIndex.takeIf { it != C.INDEX_UNSET }) { i -> orden.getNextIndex(i).takeIf { it != C.INDEX_UNSET } }.toList()
    }

    // Los botones del widget pueden llegar con la app cerrada y el reproductor vacío: primero se recupera la última cola.
    private fun conCola(p: Player, siNoHay: () -> Unit = ::soltarPrimerPlano, hacer: () -> Unit) {
        if (p.mediaItemCount > 0) return hacer()
        if (recuperando) return
        recuperando = true
        scope.launch {
            val r = runCatching { leerColaGuardada() }.getOrNull()
            withContext(Dispatchers.Main) {
                recuperando = false
                if (r == null && p.mediaItemCount == 0) return@withContext siNoHay()
                if (r != null && p.mediaItemCount == 0) p.setMediaItems(r.mediaItems, r.startIndex, r.startPositionMs)
                p.prepare()
                hacer()
            }
        }
    }

    private var recuperando = false

    // Android cierra la app si un servicio arrancado desde el widget no se pone en primer plano en unos segundos. Se usa el mismo aviso
    // de Media3 (o uno provisional con su mismo número, que Media3 reemplaza en cuanto suena algo) para no mostrar dos.
    private fun ponerPrimerPlano() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        val id = DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
        val canal = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
        val aviso = nm.activeNotifications.firstOrNull { it.id == id }?.notification ?: run {
            if (nm.getNotificationChannel(canal) == null) nm.createNotificationChannel(
                android.app.NotificationChannel(canal, getString(DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID), android.app.NotificationManager.IMPORTANCE_LOW))
            android.app.Notification.Builder(this, canal).setSmallIcon(org.arviko.music.R.drawable.ic_notification).setContentTitle("ARVIKO Music").build()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(id, aviso, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(id, aviso)
        }
    }

    private fun soltarPrimerPlano() {
        if (session?.player?.playWhenReady == true) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private val retomar = object : MediaSession.Callback {
        // Tras apagar y encender la pantalla con un video en pausa, Android le da el botón de los audífonos a la música.
        // Los botones del aviso de la música también pasan por aquí, pero traen datos: esos sí son para ella.
        override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean =
            (intent.data == null && !session.player.isPlaying && org.arviko.music.video.botonParaElVideo(intent)) || super.onMediaButtonEvent(session, controllerInfo, intent)

        // El servicio está abierto a otras apps para los botones de audífonos, relojes y carros; poner canciones, solo esta app.
        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
            if (controller.uid == android.os.Process.myUid()) super.onAddMediaItems(mediaSession, controller, mediaItems)
            else SettableFuture.create<MutableList<MediaItem>>().apply { setException(UnsupportedOperationException()) }

        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val futuro = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                runCatching { futuro.set(leerColaGuardada() ?: throw IllegalStateException("Sin cola guardada")) }.onFailure { futuro.setException(it) }
            }
            return futuro
        }
    }

    private val MediaItem.sinGuardar get() = mediaId.startsWith("-")
    private var huboEscuchas = false
    // Solo existe si ya sonó alguna: preguntar por él arrancaría Telegram a quien no lo usa.
    @Volatile private var escuchas: org.arviko.music.telegram.ArchivosDeEscucha? = null

    private fun soltarEscuchas(p: Player) {
        val hay = (0 until p.mediaItemCount).any { p.getMediaItemAt(it).sinGuardar }
        if (huboEscuchas && !hay) escuchas?.soltarTodo()
        huboEscuchas = hay
    }

    private fun guardarCola(p: Player) {
        // Una cola con canciones de Telegram sin guardar no se puede recuperar: se deja la última que sí.
        if (p.mediaItemCount == 0 || (0 until p.mediaItemCount).any { p.getMediaItemAt(it).sinGuardar }) return
        UltimaCola(this).guardar(List(p.mediaItemCount) { p.getMediaItemAt(it).mediaId.toLongOrNull() ?: -1L }, p.currentMediaItemIndex, p.currentPosition, recorrido(p))
    }

    private var portadaDe: String? = null
    private val portadas by lazy { CoverBitmapLoader(this) }

    private fun actualizarWidget(p: Player) {
        val m = p.mediaMetadata
        val titulo = m.title?.toString() ?: return WidgetMusic.pintar(this)
        val artista = m.artist?.toString().orEmpty()
        portadaDe = m.artworkUri?.toString()
        val esta = portadaDe
        scope.launch {
            val bmp = runCatching { portadas.loadBitmapFromMetadata(m)?.get() }.getOrNull()
            // El estado se lee al terminar de cargar la portada: el de antes pudo cambiar mientras tanto.
            val suenaAhora = withContext(Dispatchers.Main) { session?.player?.let(WidgetMusic::suena) ?: false }
            if (esta == portadaDe) WidgetMusic.guardar(this@PlaybackService, titulo, artista, suenaAhora, bmp)
        }
    }

    private val escucha = org.arviko.music.data.Escucha<kotlinx.coroutines.Deferred<Long>>(
        abrir = { id, inicio, ms -> scope.async(NonCancellable) { runCatching { (application as App).library.run { dao.addPlay(reproduccion(id, org.arviko.music.data.fechaDe(inicio, SystemClock.elapsedRealtime(), System.currentTimeMillis()), ms)) } }.getOrDefault(-1L) } },
        actualizar = { marca, ms -> scope.launch(NonCancellable) { val id = runCatching { marca.await() }.getOrDefault(-1L); if (id > 0) runCatching { (application as App).library.dao.setListened(id, ms) } } },
    )

    private val tictac = Runnable { contarEscucha() }

    // Solo suma el tiempo que de verdad sonó; el aviso cada 20 s evita perderlo si Android cierra el servicio de golpe.
    private fun contarEscucha(reinicio: Boolean = false) {
        val p = session?.player ?: return
        val suena = p.isPlaying
        escucha.cambio(p.currentMediaItem?.takeIf { !it.sinGuardar }?.mediaId?.toLongOrNull(), suena, SystemClock.elapsedRealtime(), reinicio)
        aviso.removeCallbacks(tictac)
        contarMonedas()
        mirarSiSeOyo()
        if (suena) { aviso.postDelayed(tictac, 20_000); sound?.reproductor?.let(::guardarCola); largos?.anotarAhora() }
    }

    /** Solo lo que suena desde un canal sin guardar: lo descargado ya no pasa por Telegram. */
    private val enCanal = OidaDeVerdad { id -> org.arviko.music.telegram.SinGuardar.audio(id)?.let { (application as App).telegram.seOyo(it) } }
    private val miraSiSeOyo = Runnable { mirarSiSeOyo() }

    private fun mirarSiSeOyo() {
        val p = session?.player ?: return
        aviso.removeCallbacks(miraSiSeOyo)
        enCanal.cambio(SystemClock.elapsedRealtime(), p.currentMediaItem?.takeIf { it.sinGuardar }?.mediaId?.toLongOrNull(), p.isPlaying)?.let { aviso.postDelayed(miraSiSeOyo, it) }
    }

    private var senal: SenalDeAudio? = null
    private var sonaba = false
    private val miraMonedas = Runnable { contarMonedas() }

    private fun contarMonedas() {
        val p = session?.player ?: return
        aviso.removeCallbacks(miraMonedas)
        if (p.isPlaying && !sonaba) senal?.alEmpezar()
        sonaba = p.isPlaying
        val como = oidoDe(this, p, sound?.reproductor?.volume ?: 1f, senal?.hay() != false)
        org.arviko.music.data.Monedas.seOye("musica", como)
        if (p.isPlaying) aviso.postDelayed(miraMonedas, if (como == org.arviko.music.data.Oido.EnSilencio) ENTRADA_MS else org.arviko.music.data.Monedas.CADA_MS)
    }

    private val aviso = Handler(Looper.getMainLooper())
    private val creadoEn = SystemClock.elapsedRealtime()

    private val auriculares = object : AudioDeviceCallback() {
        // Cada salida tiene su propio volumen: al cambiar de altavoz a audífonos la ganancia extra no puede seguir puesta.
        override fun onAudioDevicesRemoved(quitados: Array<out AudioDeviceInfo>) { if (quitados.any { it.isSink }) org.arviko.music.data.Volumen.quitarExtra() }

        override fun onAudioDevicesAdded(nuevos: Array<out AudioDeviceInfo>) {
            // Al registrarse, Android avisa de lo que ya estaba conectado: eso no es «acabo de conectar».
            if (SystemClock.elapsedRealtime() - creadoEn < 1500) return
            if (nuevos.any { it.isSink }) org.arviko.music.data.Volumen.quitarExtra()
            val p = session?.player ?: return
            if (org.arviko.music.video.videoALaVista || (application as App).musicaApartada || !debeArrancar(Settings.autoAuriculares.value, p.mediaItemCount > 0, p.isPlaying, nuevos.map { it.type }, Build.VERSION.SDK_INT)) return
            // El Bluetooth tarda un momento en llevarse el sonido; si se toca antes, sale por el altavoz.
            aviso.postDelayed({ if (!p.isPlaying) Util.handlePlayButtonAction(p) }, 900)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val p = session?.player
        if (intent?.action in WidgetMusic.DE_SONIDO) ponerPrimerPlano()
        when (intent?.action) {
            WidgetMusic.ACCION_SIGUIENTE -> if (p != null) conCola(p) { p.seekToNextMediaItem(); Util.handlePlayButtonAction(p) }
            WidgetMusic.ACCION_ANTERIOR -> if (p != null) conCola(p) { p.seekToPrevious(); Util.handlePlayButtonAction(p) }
            WidgetMusic.ACCION_PLAY_PAUSA -> if (p != null) { if (WidgetMusic.suena(p)) p.pause() else conCola(p) { Util.handlePlayButtonAction(p) } }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    // Sin esto, cerrar la app desde recientes con la música en pausa dejaría el servicio vivo gastando batería.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        // Con «Sonar al conectar audífonos» el servicio se queda en pausa esperando los audífonos.
        val esperarAudifonos = Settings.autoAuriculares.value && p != null && p.mediaItemCount > 0
        if (!esperarAudifonos && (p == null || !p.playWhenReady || p.mediaItemCount == 0)) stopSelf()
    }

    override fun onDestroy() {
        vivo = null
        if (huboEscuchas) escuchas?.soltarTodo()
        contentResolver.unregisterContentObserver(volumenDelTelefono)
        WidgetMusic.cambiarSuena(this, false)
        realce?.release(); realce = null
        escucha.cambio(null, false, SystemClock.elapsedRealtime())
        org.arviko.music.data.Monedas.seOye("musica", org.arviko.music.data.Oido.Parado)
        getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(auriculares)
        aviso.removeCallbacksAndMessages(null)
        largos?.anotarAhora()
        sound?.shutdown()
        sound = null
        session?.run { player.release(); release() }
        session = null
        scope.cancel()
        super.onDestroy()
    }
}

private class Renderers(context: android.content.Context, private val eq: EqProcessor) : DefaultRenderersFactory(context) {
    init {
        // Si el decodificador del teléfono falla con un archivo, se prueba con otro en vez de quedarse callado.
        setEnableDecoderFallback(true)
    }

    override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessorChain(CadenaDeSonido(eq))
            .build()
            .let { if (eq.marcaPulso) SalidaConPulso(it) else it }
}
