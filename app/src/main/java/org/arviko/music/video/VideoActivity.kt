package org.arviko.music.video

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.arviko.music.App
import org.arviko.music.data.Volumen
import org.arviko.music.ui.ArvikoTheme
import org.arviko.music.ui.AvisoVolumenAlto
import org.arviko.music.ui.BarraVolumen
import org.arviko.music.ui.CampoTexto
import org.arviko.music.ui.Ico
import org.arviko.music.ui.PrimaryButton
import org.arviko.music.ui.SecondaryButton
import org.arviko.music.ui.SiempreNegro
import org.arviko.music.ui.TextSoft
import org.arviko.music.ui.TextoQueCabe
import org.arviko.music.ui.sinAnimaciones
import kotlin.math.roundToInt

@Volatile private var videosEnPantalla = 0

/** Mientras se ve un video, ponerse los audífonos no debe arrancar la música encima. */
val videoALaVista: Boolean get() = videosEnPantalla > 0

private var ultimoVideo: java.lang.ref.WeakReference<VideoActivity>? = null

private const val CUENTA_ATRAS = 8

private val SONIDO_DE_VIDEO = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
private const val ACCION_FLOTANTE = "org.arviko.music.video.FLOTANTE"
private const val CUAL = "cual"

/** Solo se abre lo que otra app entrega por su proveedor; una ruta o nuestros propios archivos, no. */
internal fun sirveDeFuera(esquema: String?, autoridad: String?, paquete: String): Boolean =
    esquema == "content" && !autoridad.isNullOrBlank() && '@' !in autoridad && !autoridad.startsWith(paquete)

/** Al tocar inicio, el video pasa a la ventana flotante solo si de verdad se está viendo. */
internal fun debeMinimizar(sonando: Boolean, conError: Boolean, puedeFlotar: Boolean, enFlotante: Boolean, abriendoOtra: Boolean): Boolean =
    sonando && !conError && puedeFlotar && !enFlotante && !abriendoOtra

/** Un botón de los audífonos que Android entregó a la música estando un video a la vista. */
internal fun botonParaElVideo(intent: Intent): Boolean {
    if (!videoALaVista) return false
    val tecla = androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
    return ultimoVideo?.get()?.atenderBoton(tecla) == true
}

@OptIn(UnstableApi::class)
class VideoActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    // Sin sesión propia, los botones de los audífonos manejaban la música y no el video.
    private var sesion: MediaSession? = null
    private lateinit var avances: Avances
    private lateinit var gustos: GustosDeSubtitulos
    private var videos by mutableStateOf<List<Video>>(emptyList())
    private var indice by mutableIntStateOf(0)
    private val capitulos = Capitulos()
    private var serie by mutableStateOf<Set<Long>>(emptySet())
    private var porNombre by mutableStateOf(false)
    private var busqueda by mutableStateOf<String?>(null)
    private var faltan by mutableIntStateOf(0)
    private var cuentaAtras: kotlinx.coroutines.Job? = null
    // Hasta que el video está listo la posición es 0: guardarla borraría por dónde iba.
    private var listo = false
    private var reelRehecho = false
    private var completa by mutableStateOf(false)
    // Hasta que sale el primer cuadro del video nuevo, la pantalla todavía enseña el anterior.
    private var primerCuadro by mutableStateOf(false)
    private val realce = Realce()
    private var extraAntes = 100
    // Compartir o elegir subtítulos también cuenta para Android como «salir»: sin esto el video se hacía pequeño al abrirlos.
    private var abriendoOtra = false
    private var enFlotante by mutableStateOf(false)
    private var sonabaAlRehacer = false
    private var borrando by mutableStateOf<Video?>(null)
    // Distingue cada borrado: tras rehacerse la pantalla, uno nuevo no debe heredar el «sí» de otro anterior.
    private var apertura = 0L
    private var porLlamada = PausaPorLlamada()
    private var mirando by mutableStateOf<Video?>(null)

    private val reloj = android.os.Handler(android.os.Looper.getMainLooper())
    private val apagar = Runnable {
        noPasar()
        player.pause()
        estado = estado.copy(apagarEn = 0)
        decir("Temporizador: video en pausa")
    }

    private var subtitulo: ByteArray? = null
    private var nombreSubtitulo = ""
    private var tipoSubtitulo = ""
    private var retraso = 0L
    private var porElegir: String? = null

    private val botonesFlotantes = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) return porLlamada.olvidar()
            when (intent.getStringExtra(CUAL)) {
                "atras" -> saltar(-10_000)
                "adelante" -> saltar(10_000)
                else -> Util.handlePlayPauseButtonAction(player)
            }
        }
    }

    private var estado by mutableStateOf(EstadoVideo())
    // Aparte del resto: cambia dos veces por segundo y solo la leen la línea y sus tiempos.
    private var posicion by mutableLongStateOf(0)
    private var tamano by mutableStateOf(VideoSize.UNKNOWN)
    private var cues by mutableStateOf<List<Cue>>(emptyList())
    private var ajuste by mutableStateOf(Ajuste.Ajustar)
    private var ajusteReel by mutableStateOf<Ajuste?>(null)
    private var indicador by mutableStateOf<String?>(null)
    private var avisoDeIndicador by mutableIntStateOf(0)

    // Abrir el selector de archivos pausa el video; al volver sigue como estaba.
    private var retomar = false
    private val elegirSubtitulos = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::ponerSubtitulos)
        if (retomar) player.play()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        avances = Avances(this)
        gustos = GustosDeSubtitulos(this)
        estado = estado.copy(letra = gustos.letra)
        val pedido = savedInstanceState?.getLong(ID)
        if (!leerPedido(intent, pedido)) return finish()
        ultimoVideo?.get()?.takeIf { it !== this }?.finish()
        ultimoVideo = java.lang.ref.WeakReference(this)
        (application as App).player.pause()
        enFlotante = isInPictureInPictureMode
        player = ExoPlayer.Builder(this, DibujantesDeVideo(this, senal))
            .setAudioAttributes(SONIDO_DE_VIDEO, cedeElSonido(enFlotante))
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(oyente)
        androidx.core.content.ContextCompat.registerReceiver(this, botonesFlotantes, android.content.IntentFilter(ACCION_FLOTANTE).apply { addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY) }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        estado = estado.copy(puedeFlotar = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))
        if (savedInstanceState?.getBoolean(REPITE) == true) estado = estado.copy(repetir = true)
        abrir(indice, sonar = savedInstanceState?.getBoolean(SONABA) ?: true, deCero = savedInstanceState == null && intent.getBooleanExtra(DESDE_CERO, false), alRehacer = savedInstanceState?.getLong(SITIO_DEL_REEL) ?: 0)
        lifecycleScope.launch { Volumen.extra.collect { amplificar() } }
        lifecycleScope.launch { (application as App).player.state.map { it.isPlaying }.distinctUntilChanged().collect { if (it && enFlotante) callarPorLaMusica() } }
        apertura = savedInstanceState?.getLong(APERTURA) ?: 0
        if (enFlotante) vigilarLlamadas()
        savedInstanceState?.getLong(BORRANDO)?.let { id -> borrando = videos.firstOrNull { it.id == id } }
        setContent {
            ArvikoTheme {
                SiempreNegro { Pantalla() }
                borrando?.let { v -> key(apertura) { BorrarVideos(listOf(v), ::trasBorrar) } }
                mirando?.let { v -> DetallesVideo(v) { mirando = null } }
                if (!enFlotante) VentanaGuardando()
            }
        }
    }

    private fun leerPedido(intent: Intent, seguirEn: Long?): Boolean {
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri == null || !sirveDeFuera(uri.scheme, uri.authority, packageName)) return noPuedo("No puedo abrir ese video.")
            var nombre = "Video"
            var tamano = 0L
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) { nombre = c.getString(0)?.take(200) ?: nombre; tamano = c.getLong(1) }
                }
            }
            videos = listOf(Video(-1, nombre, 0, 0, tamano, 0, 0, externa = uri))
            indice = 0
            return true
        }
        val ids = intent.getLongArrayExtra(IDS) ?: LongArray(0)
        val porId = leerVideos(this).associateBy { it.id }
        videos = ids.toList().mapNotNull { porId[it] }
        val pedido = seguirEn ?: ids.getOrNull(intent.getIntExtra(INDICE, 0))
        indice = videos.indexOfFirst { it.id == pedido }
        return indice >= 0 || noPuedo("No encuentro ese video. ¿Lo borraste o moviste?")
    }

    private fun noPuedo(motivo: String): Boolean {
        Toast.makeText(this, motivo, Toast.LENGTH_LONG).show()
        return false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!::player.isInitialized) return
        guardar()
        noPasar()
        setIntent(intent)
        if (leerPedido(intent, null)) abrir(indice, deCero = intent.getBooleanExtra(DESDE_CERO, false)) else finish()
    }

    private fun trasBorrar(borrados: List<Video>) {
        val v = borrando
        borrando = null
        marcarAbriendoOtra(false)
        if (v == null || borrados.isEmpty()) return
        val abierto = videos[indice]
        // Sin esto, el guardado de despedida volvería a apuntar el video borrado.
        if (abierto.id == v.id) listo = false
        olvidarVideos(this, borrados)
        videos = videos.filterNot { it.id == v.id }
        Toast.makeText(this, "Video borrado", Toast.LENGTH_SHORT).show()
        when {
            videos.isEmpty() -> finish()
            abierto.id == v.id -> abrir(indice.coerceAtMost(videos.lastIndex))
            else -> { indice = videos.indexOfFirst { it.id == abierto.id }; publicar() }
        }
    }

    private val senal = org.arviko.music.player.SenalDeAudio()
    private var haySonido = false
    private val miraMonedas = Runnable { contarMonedas() }

    private fun contarMonedas() {
        reloj.removeCallbacks(miraMonedas)
        org.arviko.music.data.Monedas.seOye("video", org.arviko.music.player.oidoDe(this, player, player.volume, haySonido && senal.hay()))
        if (player.isPlaying) reloj.postDelayed(miraMonedas, org.arviko.music.data.Monedas.CADA_MS)
    }

    private val oyente = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) senal.alEmpezar(); contarMonedas() }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) listo = true
            if (playbackState == Player.STATE_ENDED) { guardar(); pasarAlSiguiente() } else noPasar()
            publicar()
            ponerEnFlotante()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) guardar() else {
                porLlamada.olvidar()
                // Sin ceder el sonido, Android ya no calla la música por su cuenta.
                if (enFlotante) (application as App).player.pause()
            }
            // Con el video en la ventanita puede empezar a sonar la música: no debe heredar su ganancia.
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) Volumen.bajarExtraHasta(extraAntes)
            publicar()
            ponerEnFlotante()
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) { tamano = videoSize; siEsReelDesdeElInicio(); ponerRepeticion(); publicar(); ponerEnFlotante() }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || !vertical()) return
            videos.getOrNull(indice)?.let { v -> (player.duration.takeIf { it != C.TIME_UNSET } ?: v.duracionMs).let { avances.guardar(v, it, it) } }
        }
        override fun onRenderedFirstFrame() { primerCuadro = true }
        override fun onAudioSessionIdChanged(audioSessionId: Int) = amplificar()
        override fun onCues(cueGroup: CueGroup) { cues = cueGroup.cues }
        override fun onPlayerError(error: PlaybackException) { estado = estado.copy(error = motivoDeVideo(error.errorCode)); ponerEnFlotante() }

        override fun onTracksChanged(tracks: Tracks) {
            haySonido = tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)
            elegirElCargado(tracks)
            fun muda(tipo: Int) = tracks.containsType(tipo) && !tracks.isTypeSupported(tipo)
            estado = estado.copy(
                aviso = when {
                    muda(C.TRACK_TYPE_VIDEO) -> "Este teléfono no puede mostrar la imagen de este video."
                    muda(C.TRACK_TYPE_AUDIO) -> "Este teléfono no puede reproducir el sonido de este video."
                    else -> null
                },
            )
            publicar()
        }
    }

    /** En una carpeta manda el video abierto: «siguiente» es su próximo capítulo. Los reels se pasan en el orden de la lista. */
    private fun ordenarPara(v: Video) {
        porNombre = vaPorCapitulos(videos, v)
        val orden = if (porNombre) capitulos.ordenar(videos, v) else null
        serie = orden?.serie ?: emptySet()
        if (orden != null) videos = orden.lista
        indice = videos.indexOfFirst { it.id == v.id }
    }

    private fun siguienteCapitulo(): Video? = videos.getOrNull(indice + 1)?.takeIf { it.id in serie && videos.getOrNull(indice)?.id in serie }

    private fun pasarAlSiguiente() {
        if (siguienteCapitulo() == null || busqueda != null || borrando != null || mirando != null || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        cuentaAtras?.cancel()
        cuentaAtras = lifecycleScope.launch {
            for (s in CUENTA_ATRAS downTo 1) { faltan = s; delay(1_000) }
            faltan = 0
            cambiar(indice + 1)
        }
    }

    private fun noPasar() { cuentaAtras?.cancel(); cuentaAtras = null; faltan = 0 }

    private fun abrir(i: Int, sonar: Boolean = true, deCero: Boolean = false, alRehacer: Long = 0) {
        noPasar()
        ordenarPara(videos[i])
        listo = false
        primerCuadro = false
        val v = videos[indice]
        val desde = if (deCero) 0 else alRehacer.takeIf { it > 0 } ?: avances.de(v)?.arranque ?: 0
        reelRehecho = alRehacer > 0
        subtitulo = null
        porElegir = null
        retraso = 0
        cues = emptyList()
        tamano = VideoSize.UNKNOWN
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !gustos.conSubtitulos).build()
        estado = EstadoVideo(titulo = v.titulo, duracion = v.duracionMs, velocidad = estado.velocidad, bloqueado = estado.bloqueado, siguioEn = if (alRehacer > 0) 0 else desde, repetir = estado.repetir, apagarEn = estado.apagarEn, puedeFlotar = estado.puedeFlotar, letra = estado.letra, propio = v.externa == null, fecha = fechaCorta(v.fechaSeg))
        ponerRepeticion()
        player.setMediaItem(MediaItem.fromUri(v.uri), desde)
        player.prepare()
        player.playWhenReady = sonar
        publicar()
        buscarSubtitulo(v)
    }

    /** Ancho y alto con los que se ve, ya girado; 0 si todavía no se sabe. */
    private fun medidas(): Pair<Int, Int> =
        if (tamano.width > 0 && tamano.height > 0) (tamano.width * tamano.pixelWidthHeightRatio).roundToInt() to tamano.height
        else videos.getOrNull(indice)?.let { it.anchoVisto to it.altoVisto } ?: (0 to 0)

    private fun vertical(): Boolean = medidas().let { (w, h) -> w > 0 && h > w }

    // De un video de otra app, o con Android 8 y 9, no se sabe que es un reel hasta que se abre.
    private fun siEsReelDesdeElInicio() {
        if (!vertical() || reelRehecho) return
        val v = videos.getOrNull(indice) ?: return
        if (avances.de(v)?.terminado != false) return
        avances.olvidar(listOf(v))
        player.seekTo(0)
        estado = estado.copy(siguioEn = 0)
    }

    private fun ponerRepeticion() { player.repeatMode = if (estado.repetir || vertical()) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }

    private fun cambiar(i: Int) {
        if (i !in videos.indices) return
        guardar()
        abrir(i)
    }

    private fun guardar() {
        if (!listo || vertical()) return
        val v = videos.getOrNull(indice) ?: return
        val dura = player.duration.takeIf { it != C.TIME_UNSET } ?: v.duracionMs
        avances.guardar(v, player.currentPosition, dura)
    }

    private fun publicar() {
        posicion = player.currentPosition.coerceAtLeast(0)
        estado = estado.copy(
            sonando = !Util.shouldShowPlayButton(player),
            terminado = player.playbackState == Player.STATE_ENDED,
            duracion = player.duration.takeIf { it != C.TIME_UNSET } ?: videos.getOrNull(indice)?.duracionMs ?: 0,
            hayAnterior = indice > 0,
            vertical = vertical(),
            conIntro = medidas().let { (w, h) -> w >= h } && player.duration.let { it != C.TIME_UNSET && it >= 2 * INTRO_MS },
            haySiguiente = indice < videos.lastIndex,
            subtitulos = subtitulos(),
            sonidos = pistas(C.TRACK_TYPE_AUDIO),
            calidad = medidas().let { (w, h) -> if (w > 0 && h > 0) "${minOf(w, h)}p" else null },
        )
    }

    private fun pistas(tipo: Int): List<Opcion> {
        var numero = 0
        return player.currentTracks.groups.filter { it.type == tipo }.flatMap { g ->
            (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
                val f = g.getTrackFormat(i)
                numero++
                val idioma = f.language?.takeIf { it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale("es")).replaceFirstChar(Char::uppercase) }
                val nombre = listOfNotNull(idioma, f.label).distinct().joinToString(" · ").ifBlank { "Pista $numero" }
                Opcion(nombre, g.isTrackSelected(i)) {
                    if (tipo == C.TRACK_TYPE_TEXT) gustos.conSubtitulos = true
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(tipo, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                }
            }
        }
    }

    private fun subtitulos(): List<Opcion> {
        val hay = pistas(C.TRACK_TYPE_TEXT)
        if (hay.isEmpty()) return hay
        val ninguno = Opcion("Sin subtítulos", hay.none { it.elegida }) {
            gustos.conSubtitulos = false
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        return listOf(ninguno) + hay
    }

    private fun ponerSubtitulos(uri: Uri) {
        val nombre = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        val tipo = tipoDeSubtitulo(nombre)
        if (tipo == null) return Toast.makeText(this, "Elige un archivo de subtítulos .srt, .vtt o .ass.", Toast.LENGTH_LONG).show()
        val texto = runCatching {
            val bytes = contentResolver.openInputStream(uri)!!.use { it.leerHasta(MAXIMO_SUBTITULOS + 1) }
            require(bytes.size <= MAXIMO_SUBTITULOS)
            aUtf8(bytes)
        }.getOrNull() ?: return Toast.makeText(this, "No pude leer ese archivo de subtítulos.", Toast.LENGTH_LONG).show()
        subtitulo = texto
        nombreSubtitulo = nombre
        tipoSubtitulo = tipo
        retraso = 0
        gustos.conSubtitulos = true
        cargarSubtitulo()
    }

    private var buscandoSubtitulo: kotlinx.coroutines.Job? = null

    private fun buscarSubtitulo(v: Video) {
        buscandoSubtitulo?.cancel()
        buscandoSubtitulo = lifecycleScope.launch {
            val hallado = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { subtituloDe(this@VideoActivity, v) }.getOrNull() } ?: return@launch
            // La persona pudo abrir otro a mano mientras se buscaba.
            if (subtitulo != null) return@launch
            subtitulo = hallado.texto
            nombreSubtitulo = hallado.nombre
            tipoSubtitulo = tipoDeSubtitulo(hallado.nombre) ?: return@launch
            cargarSubtitulo()
        }
    }

    private fun ponerLetra(l: LetraSubtitulos) { gustos.letra = l; estado = estado.copy(letra = l) }

    private fun cargarSubtitulo() {
        val texto = subtitulo ?: return
        val copia = java.io.File(cacheDir, "subtitulos")
        runCatching { copia.writeBytes(desplazarSubtitulos(String(texto), retraso).toByteArray()) }.onFailure { return }
        val desde = player.currentPosition
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(copia)).setMimeType(tipoSubtitulo).setLabel(nombreSubtitulo).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        porElegir = nombreSubtitulo
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !gustos.conSubtitulos).build()
        player.setMediaItem(MediaItem.Builder().setUri(videos[indice].uri).setSubtitleConfigurations(listOf(sub)).build(), desde)
        player.prepare()
        estado = estado.copy(retrasoMs = retraso)
    }

    // Si el video ya trae subtítulos marcados de fábrica, ganaban al que la persona acaba de abrir.
    private fun elegirElCargado(tracks: Tracks) {
        val nombre = porElegir ?: return
        val grupo = tracks.groups.firstOrNull { g -> g.type == C.TRACK_TYPE_TEXT && g.getTrackFormat(0).label == nombre } ?: return
        porElegir = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(grupo.mediaTrackGroup, 0)).build()
    }

    private fun retrasar(cuanto: Long?) {
        retraso = if (cuanto == null) 0 else retraso + cuanto
        cargarSubtitulo()
    }

    private fun temporizador(minutos: Int) {
        reloj.removeCallbacks(apagar)
        if (minutos > 0) { reloj.postDelayed(apagar, minutos * 60_000L); decir("Se pausa en $minutos min") }
        estado = estado.copy(apagarEn = minutos)
    }

    private fun repetir() {
        val si = !estado.repetir
        estado = estado.copy(repetir = si)
        ponerRepeticion()
        decir(if (si) "Se repite este video" else "Sin repetir")
    }

    private fun parametrosFlotantes(): android.app.PictureInPictureParams {
        fun boton(cual: String, icono: Int, nombre: String, numero: Int) = android.app.RemoteAction(
            android.graphics.drawable.Icon.createWithResource(this, icono), nombre, nombre,
            android.app.PendingIntent.getBroadcast(this, numero, Intent(ACCION_FLOTANTE).setPackage(packageName).putExtra(CUAL, cual), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT),
        )
        val sonando = !Util.shouldShowPlayButton(player)
        val forma = if (tamano.width > 0 && tamano.height > 0) (tamano.width * tamano.pixelWidthHeightRatio / tamano.height).coerceIn(0.42f, 2.39f) else 16f / 9f
        return android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational((forma * 1000).toInt(), 1000))
            .setActions(
                listOf(
                    boton("atras", android.R.drawable.ic_media_rew, "Atrasar 10 segundos", 1),
                    boton("pausa", if (sonando) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (sonando) "Pausar" else "Reproducir", 2),
                    boton("adelante", android.R.drawable.ic_media_ff, "Adelantar 10 segundos", 3),
                ),
            )
            .apply { if (android.os.Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(minimizable()) }
            .build()
    }

    private fun callarPorLaMusica() {
        porLlamada.olvidar()
        if (!player.playWhenReady) return
        player.pause()
        Volumen.bajarExtraHasta(extraAntes)
    }

    private var vigilante: kotlinx.coroutines.Job? = null

    private fun vigilarLlamadas() {
        if (vigilante?.isActive == true) return
        porLlamada = PausaPorLlamada()
        vigilante = lifecycleScope.launch {
            val audio = getSystemService(AudioManager::class.java)
            while (enFlotante || porLlamada.pendiente) {
                when (porLlamada.revisar(hayLlamada(audio), player.playWhenReady)) {
                    AnteLlamada.Pausar -> player.pause()
                    AnteLlamada.Seguir -> player.play()
                    AnteLlamada.Nada -> Unit
                }
                delay(400)
            }
        }
    }

    private fun minimizable() = debeMinimizar(!Util.shouldShowPlayButton(player), estado.error != null, estado.puedeFlotar, enFlotante, abriendoOtra)

    private fun ponerEnFlotante() {
        if (enFlotante || (estado.puedeFlotar && android.os.Build.VERSION.SDK_INT >= 31)) runCatching { setPictureInPictureParams(parametrosFlotantes()) }
    }

    private fun marcarAbriendoOtra(si: Boolean) { abriendoOtra = si; ponerEnFlotante() }

    override fun onResume() {
        super.onResume()
        if (::player.isInitialized) marcarAbriendoOtra(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Desde Android 12 entra solo con setAutoEnterEnabled; pedirlo aquí también lo haría dos veces.
        if (android.os.Build.VERSION.SDK_INT < 31 && ::player.isInitialized && minimizable()) runCatching { enterPictureInPictureMode(parametrosFlotantes()) }
    }

    override fun finish() {
        // Cerrar con el video sonando podía dejarlo en la ventana flotante, o sonando a la vez que el siguiente.
        if (::player.isInitialized && !isDestroyed) player.pause()
        super.finish()
    }

    private fun flotar() {
        val bien = runCatching { enterPictureInPictureMode(parametrosFlotantes()) }.getOrDefault(false)
        if (!bien) Toast.makeText(this, "La ventana flotante está apagada para ARVIKO Music en los ajustes del teléfono.", Toast.LENGTH_LONG).show()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        enFlotante = isInPictureInPictureMode
        if (isInPictureInPictureMode) mirando = null
        ponerEnFlotante()
        // Al cerrar la ventanita con su X, Android solo detiene la pantalla: sin terminarla quedaba escondida.
        if (!isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) return finish()
        player.setAudioAttributes(SONIDO_DE_VIDEO, cedeElSonido(isInPictureInPictureMode))
        if (isInPictureInPictureMode) vigilarLlamadas()
    }

    private fun acostado() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // El botón obliga a la pantalla a girar; en cuanto la persona pone el teléfono así, se suelta para que siga al teléfono otra vez.
    private val postura by lazy {
        object : android.view.OrientationEventListener(this) {
            override fun onOrientationChanged(grados: Int) {
                val pedida = requestedOrientation
                if (!yaEstaAsi(grados, pedida == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)) return
                if (android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, 0) != 1) return
                disable()
                completa = false
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    private fun ponerAcostado(si: Boolean) {
        requestedOrientation = if (si) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        postura.enable()
    }

    private fun ponerCompleta(si: Boolean) { completa = si; ponerAcostado(si) }

    private fun girar() { completa = false; ponerAcostado(!acostado()) }

    private fun decir(texto: String) { indicador = texto; avisoDeIndicador++ }

    private fun saltar(ms: Long) {
        val tope = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + ms).coerceIn(0, tope))
        decir(if (ms < 0) "−${-ms / 1000} s" else "+${ms / 1000} s")
        publicar()
    }

    private fun nivelDeVolumen(): Int {
        Volumen.sincronizar(this)
        val audio = getSystemService(AudioManager::class.java)
        return Volumen.nivelActual(audio.getStreamVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), Volumen.extra.value)
    }

    private fun amplificar() { if (!realce.aplicar(player.audioSessionId, Volumen.extra.value)) Volumen.noSePuedeAmplificar() }

    internal fun atenderBoton(tecla: KeyEvent): Boolean {
        if (sesion == null) return false
        if (tecla.action == KeyEvent.ACTION_DOWN && tecla.repeatCount == 0) when (tecla.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> Util.handlePlayButtonAction(player)
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> player.pause()
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> Util.handlePlayPauseButtonAction(player)
        }
        return true
    }

    private fun compartir(v: Video) { player.pause(); marcarAbriendoOtra(true); enviarVideos(this, listOf(v)) }

    private fun borrar(v: Video) { noPasar(); player.pause(); marcarAbriendoOtra(true); apertura++; borrando = v }

    private fun brillo(): Float = window.attributes.screenBrightness.takeIf { it >= 0 }
        ?: (android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)

    private fun ponerBrillo(v: Float) {
        // Con 0 algunos teléfonos apagan la pantalla del todo.
        window.attributes = window.attributes.apply { screenBrightness = v.coerceAtLeast(0.01f) }
        decir("Brillo ${(v * 100).roundToInt()} %")
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = Volumen.tecla(this, event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = Volumen.tecla(this, event) || super.onKeyUp(keyCode, event)

    override fun onStart() {
        super.onStart()
        videosEnPantalla++
        if (!::player.isInitialized) return
        Volumen.sincronizar(this)
        extraAntes = Volumen.extra.value
        amplificar()
        if (sesion == null) sesion = MediaSession.Builder(this, player).setId("video${hashCode()}").build()
    }

    override fun onStop() {
        super.onStop()
        videosEnPantalla--
        noPasar()
        // Con la sesión viva, un botón de los audífonos hacía sonar el video ya fuera de la pantalla.
        sesion?.release()
        sesion = null
        if (!::player.isInitialized) return
        postura.disable()
        guardar()
        porLlamada.olvidar()
        sonabaAlRehacer = isChangingConfigurations && player.playWhenReady
        player.pause()
        Realce.alSalir(extraAntes)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        videos.getOrNull(indice)?.takeIf { it.externa == null }?.let { outState.putLong(ID, it.id) }
        borrando?.let { outState.putLong(BORRANDO, it.id) }
        outState.putLong(APERTURA, apertura)
        outState.putBoolean(SONABA, sonabaAlRehacer)
        if (isChangingConfigurations && vertical()) outState.putLong(SITIO_DEL_REEL, player.currentPosition)
        outState.putBoolean(REPITE, estado.repetir)
    }

    override fun onDestroy() {
        // Al rehacerse la pantalla, la nueva cerraría a esta; Android las cuenta como la misma y el video se cerraba solo.
        if (ultimoVideo?.get() === this) ultimoVideo = null
        reloj.removeCallbacks(apagar)
        reloj.removeCallbacks(miraMonedas)
        if (::player.isInitialized) org.arviko.music.data.Monedas.seOye("video", org.arviko.music.data.Oido.Parado)
        if (::player.isInitialized) { unregisterReceiver(botonesFlotantes); realce.soltar(); player.release() }
        super.onDestroy()
    }

    @Composable
    private fun Pantalla() {
        var visibles by remember { mutableStateOf(!vertical()) }
        var panel by remember { mutableStateOf<Panel?>(null) }
        var toques by remember { mutableIntStateOf(0) }
        val usando: () -> Unit = { toques++ }
        val abrirPanel: (Panel?) -> Unit = { panel = it; usando() }

        LaunchedEffect(estado.sonando) {
            publicar()
            while (estado.sonando) { delay(500); posicion = player.currentPosition.coerceAtLeast(0) }
        }
        LaunchedEffect(estado.sonando, faltan > 0) {
            window.decorView.keepScreenOn = estado.sonando || faltan > 0
            while (estado.sonando) { delay(5_000); guardar() }
        }
        LaunchedEffect(visibles, toques, estado.sonando, panel, estado.bloqueado) {
            if (visibles && panel == null && (estado.sonando || estado.bloqueado)) { delay(3_500); visibles = false }
        }
        LaunchedEffect(avisoDeIndicador) { delay(900); indicador = null }
        LaunchedEffect(indice, estado.siguioEn) { if (estado.siguioEn > 0) { delay(5_000); estado = estado.copy(siguioEn = 0) } }

        LaunchedEffect(estado.terminado) { if (estado.terminado) visibles = true }

        val guardarMusica = guardaComoMusica()

        BackHandler(busqueda != null) { busqueda = null }
        BackHandler(panel != null) { panel = null }
        BackHandler(estado.bloqueado) { visibles = true; usando() }

        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val ancho = constraints.maxWidth
            val alto = constraints.maxHeight
            val (w, h) = medidas()
            val vertical = vertical()
            LaunchedEffect(vertical, videos.getOrNull(indice)?.id) { if (vertical) visibles = false }
            val forma = formaDe(vertical, ancho, alto, completa, enFlotante)
            val dePie = forma == Forma.DePie
            LaunchedEffect(dePie) {
                WindowInsetsControllerCompat(window, window.decorView).run { if (dePie) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars()) }
            }
            val densidad = LocalDensity.current
            val arriba = if (dePie) WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(densidad) else 0
            val altoZona = if (!dePie) alto else (if (w > 0 && h > 0) ancho * h / w else ancho * 9 / 16).coerceIn((ancho * 0.4f).toInt(), maxOf((alto * 0.42f).toInt(), (ancho * 0.4f).toInt()))
            val ajusteReal = when (forma) {
                Forma.Vertical -> ajusteReel ?: ajusteDeReel(w, h, ancho, alto)
                Forma.Encima -> if (vertical) Ajuste.Ajustar else ajuste
                Forma.DePie, Forma.Flotante -> Ajuste.Ajustar
            }
            val acciones = AccionesVideo(
                volver = { finish() },
                pausar = { Util.handlePlayPauseButtonAction(player) },
                buscar = { player.seekTo(it); publicar() },
                saltar = ::saltar,
                anterior = { cambiar(indice - 1) },
                siguiente = { cambiar(indice + 1) },
                bloquear = { estado = estado.copy(bloqueado = it); panel = null; visibles = true; usando() },
                velocidad = { player.setPlaybackSpeed(it); estado = estado.copy(velocidad = it) },
                ajuste = {
                    if (forma == Forma.Vertical) ajusteReel = if (ajusteReal == Ajuste.Rellenar) Ajuste.Ajustar else Ajuste.Rellenar
                    else ajuste = Ajuste.entries[(ajuste.ordinal + 1) % Ajuste.entries.size]
                },
                girar = ::girar,
                completa = ::ponerCompleta,
                abrirSubtitulos = {
                    retomar = player.playWhenReady
                    marcarAbriendoOtra(true)
                    runCatching { elegirSubtitulos.launch(arrayOf("*/*")) }.onFailure {
                        marcarAbriendoOtra(false)
                        Toast.makeText(this@VideoActivity, "Este teléfono no tiene con qué elegir archivos.", Toast.LENGTH_LONG).show()
                    }
                },
                desdeElPrincipio = { player.seekTo(0); estado = estado.copy(siguioEn = 0); publicar() },
                repetir = ::repetir,
                temporizador = ::temporizador,
                retrasar = ::retrasar,
                letra = ::ponerLetra,
                flotar = { panel = null; flotar() },
                compartir = { videos.getOrNull(indice)?.let(::compartir) },
                musica = { videos.getOrNull(indice)?.let { guardarMusica(listOf(it)) } },
                detalles = { noPasar(); mirando = videos.getOrNull(indice) },
                borrar = { videos.getOrNull(indice)?.let(::borrar) },
            )
            val encima = visibles && !vertical && !estado.bloqueado && estado.error == null
            val corrido = remember { Animatable(0f) }

            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(with(densidad) { arriba.toDp() }))
                Box(Modifier.fillMaxWidth().height(with(densidad) { altoZona.toDp() }).clipToBounds(), contentAlignment = Alignment.Center) {
                    val (cw, ch) = cuadro(ajusteReal, w, h, ancho, altoZona)
                    Box(Modifier.fillMaxSize().offset { IntOffset(0, corrido.value.roundToInt()) }, contentAlignment = Alignment.Center) {
                        AndroidView({ SurfaceView(it).also(player::setVideoSurfaceView) }, with(densidad) { Modifier.requiredSize(cw.toDp(), ch.toDp()) })
                        val v = videos.getOrNull(indice)
                        if (!primerCuadro && v != null) Cubierta(v, vertical, ancho, altoZona)
                        Subtitulos(
                            cues, chicos = dePie || enFlotante, escala = if (enFlotante) 1f else estado.letra.escala, alLado = if (dePie && estado.conIntro) 80.dp else 16.dp,
                            abajo = if (dePie || enFlotante) 10.dp else if (!encima) 24.dp else 112.dp,
                        )
                    }
                    if (faltan > 0 && enFlotante) siguienteCapitulo()?.let { SiguienteCapitulo(it.titulo, faltan, true, {}, {}) }
                    if (enFlotante) return@Box
                    if (vertical) Vecino(corrido, ancho, altoZona)
                    if (!estado.bloqueado) Box(
                        if (vertical) Modifier.fillMaxSize().accionesDelReel(estado, acciones, panel == null) { abrirPanel(Panel.Mas) }
                            .toquesDelReel({ if (estado.error == null) acciones.pausar() }) { abrirPanel(Panel.Mas) }
                            .pasarReels(corrido) { panel == null }.avanzarDeLado { panel == null }
                        else Modifier.fillMaxSize().toquesDelVideo { visibles = !visibles; usando() }.volumenYBrillo().avanzarDeLado { true },
                    )
                    if (vertical && !estado.sonando && !estado.bloqueado && estado.error == null) MarcaDePausa()
                    if (dePie) EsquinasDelVideo(acciones)
                    if (dePie && estado.conIntro && !estado.bloqueado && estado.error == null) BotonIntro(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp)) { saltar(INTRO_MS) }
                    if (dePie && faltan > 0) siguienteCapitulo()?.let { SiguienteCapitulo(it.titulo, faltan, false, { cambiar(indice + 1) }, ::noPasar) }
                    val aviso = indicador ?: estado.aviso.takeIf { estado.error == null }
                    if (dePie || !encima || indicador != null) aviso?.let { LetreroVideo(it) }
                    if (estado.siguioEn > 0 && !estado.bloqueado && aviso == null && !vertical) TextButton(
                        acciones.desdeElPrincipio, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 52.dp),
                        colors = ButtonDefaults.textButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                    ) { Text("Sigues en ${tiempoVideo(estado.siguioEn)} · Ver desde el principio", textAlign = TextAlign.Center) }
                    estado.error?.let { error ->
                        Column(Modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(error, color = Color.White, textAlign = TextAlign.Center)
                            if (!dePie) {
                                Spacer(Modifier.height(16.dp))
                                PrimaryButton("Volver") { finish() }
                                Spacer(Modifier.height(8.dp))
                                if (estado.haySiguiente) SecondaryButton("Video siguiente") { cambiar(indice + 1) }
                            }
                        }
                    }
                }
                if (dePie) PanelDePie(estado, { posicion }, acciones, abrirPanel, if (videos.size > 1) ({ CabeceraDeCarpeta() }) else null, busqueda != null) { enEstaCarpeta(guardarMusica) }
            }
            if (enFlotante) return@BoxWithConstraints
            if (!dePie && encima) ControlesEncima(estado, { posicion }, acciones, abrirPanel, usando)
            else if (vertical && estado.error == null) LineaFina(estado.duracion) { posicion }
            if (!dePie && faltan > 0) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { siguienteCapitulo()?.let { SiguienteCapitulo(it.titulo, faltan, false, { cambiar(indice + 1) }, ::noPasar) } }
            panel?.let { PanelDeOpciones(it, estado, acciones, ajusteReal.takeIf { forma == Forma.Vertical || (forma == Forma.Encima && !vertical) }, { posicion }, abrirPanel) }
            BarraVolumen()
            // Encima de todo, también de la barra de volumen: bloqueado, nada se debe poder tocar.
            if (estado.bloqueado) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { visibles = !visibles; usando() } })
                if (visibles) BotonDesbloquear { acciones.bloquear(false) }
            }
            AvisoVolumenAlto()
        }
    }

    @Composable
    private fun CabeceraDeCarpeta() {
        val abierto = videos.getOrNull(indice) ?: return
        val texto = busqueda
        if (texto == null) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextoQueCabe(if (videos.all { it.carpeta == abierto.carpeta }) "En esta carpeta" else "En esta lista", MaterialTheme.typography.titleMedium, Modifier.weight(1f))
            Text("${videos.size} videos", color = TextSoft, style = MaterialTheme.typography.bodySmall)
            BotonVideo(Ico.Search, "Buscar en esta carpeta") { noPasar(); busqueda = "" }
        } else {
            val foco = remember { FocusRequester() }
            LaunchedEffect(Unit) { foco.requestFocus() }
            CampoTexto(
                texto, { busqueda = it }, "Buscar capítulo o video", Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).focusRequester(foco), icono = Ico.Search,
                alFinal = { BotonVideo(Ico.Close, "Cerrar la búsqueda") { busqueda = null } },
            )
        }
    }

    private fun LazyListScope.enEstaCarpeta(guardarMusica: (List<Video>) -> Unit) {
        val abierto = videos.getOrNull(indice) ?: return
        if (videos.size < 2) return
        val texto = busqueda.orEmpty()
        val hallados = filtrar(videos, texto).mapTo(HashSet()) { it.id }
        val debajo = debajoDelVideo(videos.filter { it.id in hallados || it.id == abierto.id }, abierto, serie, porNombre)
        fun filas(titulo: String?, lista: List<Video>) {
            if (lista.isEmpty()) return
            if (titulo != null) item(key = titulo) { Text(titulo, Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp), color = TextSoft, style = MaterialTheme.typography.labelLarge) }
            items(lista, key = { it.id }) { v ->
                val avance = remember(v.id, abierto.id) { avances.de(v) }
                val opciones = listOf(
                    Opcion("Compartir") { compartir(v) },
                    Opcion("Guardar como música") { guardarMusica(listOf(v)) },
                    Opcion("Detalles") { mirando = v },
                    Opcion("Borrar", peligro = true) { borrar(v) },
                )
                FilaVideo(v, avance, null, opciones, { busqueda = null; cambiar(videos.indexOfFirst { it.id == v.id }) }, null)
            }
        }
        if (busqueda != null) filas(null, primeroElNumeroExacto(debajo.siguientes + debajo.anteriores + debajo.demas, texto))
        else {
            fun titulo(t: String) = t.takeIf { serie.isNotEmpty() }
            filas(titulo("Capítulos siguientes"), debajo.siguientes)
            filas(titulo("Capítulos anteriores"), debajo.anteriores)
            filas(titulo("Otros videos"), debajo.demas)
        }
        if (debajo.siguientes.isEmpty() && debajo.anteriores.isEmpty() && debajo.demas.isEmpty()) item(key = "nada") {
            Text("Ningún otro video se llama así.", Modifier.fillMaxWidth().padding(24.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
    }

    /** Tapa el último cuadro del video anterior; en los verticales con su foto, que es la que venía entrando con el dedo. */
    @Composable
    private fun Cubierta(v: Video, conFoto: Boolean, ancho: Int, alto: Int) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            val foto = if (conFoto && v.externa == null) miniatura(v) else null
            if (foto != null) {
                val dePantallaAlta = alto > ancho
                val ajusteDeFoto = if (!dePantallaAlta) Ajuste.Ajustar else ajusteReel ?: ajusteDeReel(v.anchoVisto, v.altoVisto, ancho, alto)
                Image(foto.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (ajusteDeFoto == Ajuste.Rellenar) ContentScale.Crop else ContentScale.Fit)
            }
        }
    }

    @Composable
    private fun Vecino(corrido: Animatable<Float, AnimationVector1D>, ancho: Int, alto: Int) {
        val lado by remember { derivedStateOf { if (corrido.value < 0) 1 else if (corrido.value > 0) -1 else 0 } }
        if (lado == 0) return
        val v = videos.getOrNull(indice + lado) ?: return
        Box(Modifier.fillMaxSize().offset { IntOffset(0, corrido.value.roundToInt() + lado * alto) }) { Cubierta(v, true, ancho, alto) }
    }

    @Composable
    private fun Modifier.toquesDelVideo(alTocar: () -> Unit): Modifier {
        val tocar by rememberUpdatedState(alTocar)
        return pointerInput(Unit) {
            detectTapGestures(
                onTap = { tocar() },
                onDoubleTap = { sitio ->
                    when (zonaDe(sitio.x, size.width.toFloat())) {
                        Zona.Atras -> saltar(-10_000)
                        Zona.Adelante -> saltar(10_000)
                        Zona.Centro -> Util.handlePlayPauseButtonAction(player)
                    }
                },
            )
        }
    }

    @Composable
    private fun Modifier.toquesDelReel(alTocar: () -> Unit, alMantener: () -> Unit): Modifier {
        val tocar by rememberUpdatedState(alTocar)
        val mantener by rememberUpdatedState(alMantener)
        val vibrar = LocalHapticFeedback.current
        return pointerInput(Unit) {
            detectTapGestures(
                onTap = { tocar() },
                onLongPress = { vibrar.performHapticFeedback(HapticFeedbackType.LongPress); mantener() },
                onDoubleTap = { sitio ->
                    when (zonaDe(sitio.x, size.width.toFloat())) {
                        Zona.Atras -> saltar(-10_000)
                        Zona.Adelante -> saltar(10_000)
                        Zona.Centro -> Unit
                    }
                },
            )
        }
    }

    // El borde de arriba y el de abajo son de Android: deslizar desde ahí saca sus barras.
    private fun lejosDelBorde(y: Float, alto: Int) = y > alto * 0.08f && y < alto * 0.92f

    @Composable
    private fun Modifier.pasarReels(corrido: Animatable<Float, AnimationVector1D>, sePuede: () -> Boolean): Modifier {
        val ambito = rememberCoroutineScope()
        val quieta = sinAnimaciones()
        return pointerInput(quieta) {
            var dedo = 0f
            var vale = false
            val rapidez = VelocityTracker()
            fun soltar(porSegundo: Float) {
                if (!vale) return
                vale = false
                val alto = size.height.toFloat()
                val paso = pasoAlSoltar(dedo, porSegundo, alto, indice > 0, indice < videos.lastIndex)
                ambito.launch {
                    if (paso == 0) { corrido.animateTo(0f, tween(if (quieta) 0 else 200)); return@launch }
                    if (!quieta) corrido.animateTo(-paso * alto, tween(220))
                    cambiar(indice + paso)
                    corrido.snapTo(0f)
                }
            }
            detectVerticalDragGestures(
                onDragStart = { sitio -> vale = sePuede() && lejosDelBorde(sitio.y, size.height) && !corrido.isRunning; dedo = 0f; rapidez.resetTracking() },
                onDragEnd = { soltar(rapidez.calculateVelocity().y) },
                onDragCancel = { dedo = 0f; soltar(0f) },
            ) { cambio, dy ->
                if (!vale) return@detectVerticalDragGestures
                rapidez.addPosition(cambio.uptimeMillis, cambio.position)
                dedo += dy
                val hasta = corridoDe(dedo, size.height.toFloat(), indice > 0, indice < videos.lastIndex)
                ambito.launch { corrido.snapTo(hasta) }
            }
        }
    }

    private fun Modifier.volumenYBrillo(): Modifier = pointerInput(Unit) {
        var izquierda = false
        var valor = 0f
        var vale = false
        var alEmpezar = 0
        var puesto = 0
        // De pie la imagen es baja: sin un mínimo, un roce cambiaba el volumen entero.
        val recorrido = maxOf(size.height * 0.8f, 260.dp.toPx())
        detectVerticalDragGestures(
            onDragStart = { sitio ->
                vale = lejosDelBorde(sitio.y, size.height)
                izquierda = sitio.x < size.width / 2
                alEmpezar = nivelDeVolumen()
                puesto = alEmpezar
                valor = if (izquierda) brillo() else Volumen.sitio(alEmpezar)
            },
        ) { _, dy ->
            if (!vale) return@detectVerticalDragGestures
            valor = trasDeslizar(valor, dy, recorrido)
            if (izquierda) return@detectVerticalDragGestures ponerBrillo(valor)
            if (alEmpezar < 100) valor = valor.coerceAtMost(Volumen.SITIO_DEL_CIEN)
            val nivel = nivelAlDeslizar(valor, alEmpezar)
            if (nivel != puesto) { puesto = nivel; Volumen.fijar(this@VideoActivity, nivel) }
        }
    }

    private fun Modifier.avanzarDeLado(sePuede: () -> Boolean): Modifier = pointerInput(Unit) {
        var desde = 0L
        var andado = 0f
        var destino = -1L
        detectHorizontalDragGestures(
            onDragStart = { sitio ->
                // Los bordes de los lados son del gesto «atrás» de Android.
                destino = if (sePuede() && sitio.x > size.width * 0.07f && sitio.x < size.width * 0.93f && player.duration > 0) 0 else -1
                desde = player.currentPosition
                andado = 0f
            },
            onDragEnd = { if (destino >= 0) { player.seekTo(destino); publicar() } },
        ) { _, dx ->
            if (destino < 0) return@detectHorizontalDragGestures
            andado += dx
            destino = trasArrastrar(desde, andado, size.width.toFloat(), player.duration)
            val salto = (destino - desde) / 1000
            decir("${tiempoVideo(destino)}  (${if (salto < 0) "−" else "+"}${kotlin.math.abs(salto)} s)")
        }
    }

    companion object {
        private const val IDS = "ids"
        private const val INDICE = "indice"
        private const val ID = "id"
        private const val BORRANDO = "borrando"
        private const val APERTURA = "apertura"
        private const val SONABA = "sonaba"
        private const val SITIO_DEL_REEL = "sitio_del_reel"
        private const val REPITE = "repite"
        private const val DESDE_CERO = "desde_cero"

        /** Lo borrado desde la lista puede seguir en la ventana flotante, que volvería a apuntar por dónde iba. */
        fun cerrarSiMuestra(borrados: List<Video>) {
            val a = ultimoVideo?.get() ?: return
            val v = a.videos.getOrNull(a.indice)?.takeIf { it.externa == null } ?: return
            if (borrados.none { it.id == v.id }) return
            a.listo = false
            a.finish()
        }

        fun abrir(context: Context, videos: List<Video>, indice: Int, deCero: Boolean = false): Intent =
            Intent(context, VideoActivity::class.java).putExtra(IDS, LongArray(videos.size) { videos[it].id }).putExtra(INDICE, indice).putExtra(DESDE_CERO, deCero)
    }
}

@Composable
private fun BoxScope.Subtitulos(cues: List<Cue>, chicos: Boolean, escala: Float, alLado: Dp, abajo: Dp) {
    val base = if (chicos) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge
    Column(
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(start = alLado, end = alLado, bottom = abajo),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        cues.forEach { c ->
            val texto = c.text?.toString()
            val foto = c.bitmap
            if (!texto.isNullOrBlank()) Text(texto, Modifier.background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp), color = Color.White, textAlign = TextAlign.Center, style = base.copy(fontSize = base.fontSize * escala, lineHeight = base.lineHeight * escala))
            else if (foto != null) Image(foto.asImageBitmap(), null, Modifier.fillMaxWidth(if (c.size != Cue.DIMEN_UNSET) c.size.coerceIn(0.1f, 1f) else 0.8f))
        }
    }
}

internal fun motivoDeVideo(codigo: Int): String = when (codigo) {
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "No encuentro ese video. ¿Lo borraste o moviste?"
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "No tengo permiso para abrir este video."
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "El archivo del video está dañado o incompleto."
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "El video está dañado o este teléfono no puede abrir su formato."
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "Este teléfono no puede abrir este formato de video."
    else -> "No se pudo abrir este video."
}
