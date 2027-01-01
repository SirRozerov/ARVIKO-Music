package org.arviko.music.ui

import android.content.Context
import android.graphics.Matrix
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.clip.DibujoEdit
import org.arviko.music.clip.Encuadre
import org.arviko.music.clip.EscenaClip
import org.arviko.music.clip.EstiloClip
import org.arviko.music.clip.FormaClip
import org.arviko.music.clip.FondoDelEdit
import org.arviko.music.clip.FotoDelEdit
import org.arviko.music.clip.MAX_TROZO_MS
import org.arviko.music.clip.PedidoClip
import org.arviko.music.clip.PedidoEdit
import org.arviko.music.clip.SaleLetra
import org.arviko.music.clip.TemaClip
import org.arviko.music.clip.VideoDelEdit
import org.arviko.music.clip.VideoNoValido
import org.arviko.music.clip.destinoDelVideo
import org.arviko.music.clip.leerVideoDelEdit
import org.arviko.music.clip.lineasCantadas
import org.arviko.music.clip.pesoAproximado
import org.arviko.music.clip.tiraDelVideo
import org.arviko.music.data.Letra
import org.arviko.music.data.LetraApp
import org.arviko.music.data.Monedas
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.arviko.music.data.Waveform
import org.arviko.music.data.leerFotoDelEdit

private const val CUADROS_DE_TIRA = 8

private val GuardaEncuadre = listSaver<Encuadre, Float>({ listOf(it.zoom, it.x, it.y) }, { Encuadre(it[0], it[1], it[2]) })

/** Primero, con qué se hace; sin letra a tiempo, el camino para ponerla. */
@Composable
internal fun ElegirEdit(song: Song, letra: Letra?, posicionMs: Long, fallo: String?, alPonerLetra: () -> Unit, alIrALaTienda: (() -> Unit)?, pestanas: @Composable () -> Unit) {
    val context = LocalContext.current
    val lineas = remember(letra) { letra?.takeIf { it.sincronizada }?.lineas.orEmpty() }
    var elegida by rememberSaveable { mutableStateOf<String?>(null) }
    var esVideo by rememberSaveable { mutableStateOf(false) }
    var encuadre by rememberSaveable(stateSaver = GuardaEncuadre) { mutableStateOf(Encuadre()) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    val fondo by produceState<FondoDelEdit?>(null, elegida) {
        val uri = elegida ?: return@produceState run { value = null }
        try { value = if (esVideo) withContext(Dispatchers.IO) { leerVideoDelEdit(context, Uri.parse(uri)) } else FotoDelEdit(uri, leerFotoDelEdit(context, Uri.parse(uri))) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            aviso = (e as? VideoNoValido)?.message ?: if (esVideo) "No pude abrir ese video. Prueba con otro." else "No pude abrir esa foto. Prueba con otra."
            esVideo = value is VideoDelEdit; elegida = value?.quien
        }
    }
    // Cancelar el selector deja lo que ya estaba.
    fun sinAvisos() { aviso = null; if (fallo != null) (context.applicationContext as App).clips.volver() }
    fun elegido(uri: Uri?, video: Boolean) { if (uri != null) { sinAvisos(); if (uri.toString() != elegida) { esVideo = video; elegida = uri.toString(); encuadre = Encuadre() } } }
    val selectorDeFoto = rememberLauncherForActivityResult(PickVisualMedia()) { elegido(it, false) }
    val selectorDeVideo = rememberLauncherForActivityResult(PickVisualMedia()) { elegido(it, true) }
    fun elegirFoto() = selectorDeFoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    fun elegirVideo() = selectorDeVideo.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly))
    if (elegida != null) BackHandler { elegida = null; sinAvisos() }

    val elFondo = fondo
    if (lineas.none { it.texto.isNotBlank() }) PaginaDelEdit(pestanas) { FaltaLaLetra(letra != null, alPonerLetra) }
    else if (elegida == null || elFondo == null) PaginaDelEdit(pestanas) {
        if (elegida != null) Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ArvikoBlueLight) }
        else ConQueSeHace(aviso ?: fallo, ::elegirFoto, ::elegirVideo)
    } else EditorDeEdit(song, letra!!, posicionMs, elFondo, encuadre, { encuadre = it }, aviso ?: fallo, if (elFondo is VideoDelEdit) ::elegirVideo else ::elegirFoto, alIrALaTienda, pestanas)
}

@Composable
private fun PaginaDelEdit(pestanas: @Composable () -> Unit, contenido: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 18.dp)) { pestanas(); contenido() }

@Composable
private fun ConQueSeHace(aviso: String?, alElegirFoto: () -> Unit, alElegirVideo: () -> Unit) {
    Text("Haz un edit con lo tuyo", Modifier.padding(top = 22.dp), style = MaterialTheme.typography.titleMedium)
    Text("La letra sale encima, al ritmo de la canción.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
    if (aviso != null) AvisoRecuadro(aviso, Modifier.padding(bottom = 12.dp))
    Camino(Ico.Gallery, "Con una foto", "Se mueve despacio mientras suena", alElegirFoto)
    Camino(Ico.Video, "Con un video", "Se le quita el sonido y suena la canción", alElegirVideo)
    Row(Modifier.padding(top = 4.dp).fillMaxWidth().clip(FormaCaja).background(Card).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Mascot(MascotMood.Greeting, 56.dp)
        Text("Solo veo lo que elijas, y no lo toco: hago un video nuevo. No sale de tu teléfono hasta que lo compartas.", Modifier.padding(start = 14.dp), color = TextoBoton, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Camino(icono: ImageVector, titulo: String, detalle: String, alTocar: () -> Unit) = Row(
    Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(FormaCaja).background(CardHigh).clickable(role = Role.Button, onClick = alTocar).padding(horizontal = 18.dp, vertical = 18.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icono, null, tint = ArvikoBlueSoft, modifier = Modifier.size(32.dp))
    Column(Modifier.padding(start = 18.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        Text(detalle, Modifier.padding(top = 2.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FaltaLaLetra(sinTiempos: Boolean, alPonerLetra: () -> Unit) {
    val raya = TenueIcono
    Column(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(FormaCaja).background(Card).drawBehind {
            val t = 1.5.dp.toPx()
            drawRoundRect(raya, androidx.compose.ui.geometry.Offset(t / 2, t / 2), androidx.compose.ui.geometry.Size(size.width - t, size.height - t), CornerRadius(18.dp.toPx()), Stroke(t, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }.padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Mascot(MascotMood.Searching, 96.dp)
        Text(if (sinTiempos) "Falta poner la letra a tiempo" else "Falta la letra", Modifier.padding(top = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Text("Ponla a tiempo una vez y ya podrás hacer edits con esta canción.", Modifier.padding(top = 6.dp, bottom = 18.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        PrimaryButton(if (sinTiempos) "Sincronizar" else "Poner la letra", modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().heightIn(min = 50.dp), onClick = alPonerLetra)
    }
}

@Composable
private fun EditorDeEdit(
    song: Song, letra: Letra, posicionMs: Long, fondo: FondoDelEdit, encuadre: Encuadre, alEncuadrar: (Encuadre) -> Unit,
    aviso: String?, alCambiar: () -> Unit, alIrALaTienda: (() -> Unit)?, pestanas: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val taller = remember { (context.applicationContext as App).clips }
    val total = song.durationMs.coerceAtLeast(1_000)
    val lineas = letra.lineas
    val forma by Settings.formaClip.collectAsState()
    val sale by Settings.saleEdit.collectAsState()
    val duraPreferida by Settings.duraClip.collectAsState()
    val video = fondo as? VideoDelEdit
    val dura = duraDelEdit(duraPreferida, total, video?.duraMs)
    val maxMs = minOf(MAX_TROZO_MS, video?.duraMs ?: MAX_TROZO_MS)
    var pedidoVideo by rememberSaveable(fondo.quien) { mutableLongStateOf(0L) }
    val inicioVideo = if (video == null) 0 else inicioDelTrozo(pedidoVideo, dura, video.duraMs)
    val trozoOido = rememberTrozoOido(song, lineas, posicionMs, dura, total)
    val inicio = trozoOido.inicio
    val onda by produceState<FloatArray?>(null, song.id) { value = Waveform.load(context, song) }
    var oscuro by rememberSaveable { mutableStateOf<Float?>(null) }
    val oscurecer = oscuro ?: sale.oscuro
    val estilo = rememberEstiloDeLetra()
    val escena = remember(song, lineas, inicio, dura) { EscenaClip(song.title, song.artist, null, null, lineas, inicio, dura, total) }
    val pedido = PedidoEdit(fondo, encuadre, oscurecer, sale, estilo.letra, inicioVideo)
    val tira = remember(fondo.quien) { mutableStateListOf<ImageBitmap?>().apply { repeat(CUADROS_DE_TIRA) { add(null) } } }
    val altoTira = with(LocalDensity.current) { 62.dp.roundToPx() }
    if (video != null) LaunchedEffect(video) { withContext(Dispatchers.IO) { tiraDelVideo(context, video, CUADROS_DE_TIRA, altoTira, { isActive }) { i, b -> tira[i] = b.asImageBitmap() } } }
    var videoMal by remember(fondo.quien) { mutableStateOf(false) }
    val haySobre = remember(escena) { lineasCantadas(lineas).any { it.hasta > inicio && it.desde < inicio + dura } }

    val pantalla = LocalConfiguration.current
    val bajita = pantalla.run { screenHeightDp / fontScale } < 600
    val vista: @Composable () -> Unit = {
        val (ancho, alto) = medidaDeLaVista(pantalla.screenWidthDp, pantalla.screenHeightDp, forma, video != null).let { (w, h) -> w.dp to h.dp }
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VistaDelEdit(escena, pedido, forma, ancho, alto, alEncuadrar, trozoOido) { videoMal = true }
            // Debajo y no encima: en la vista previa taparían la letra.
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), itemVerticalAlignment = Alignment.CenterVertically) {
                if (video != null) SinSonido() else if (!bajita) OirLaVista(trozoOido)
                BotonDeLaVista(if (video != null) "Cambiar" else "Cambiar foto", alCambiar)
            }
            Text(if (video != null) "Muévelo con un dedo y acércalo con dos" else "Muévela con un dedo y acércala con dos", Modifier.padding(top = 2.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
    }
    val partes: @Composable () -> Unit = {
        if (video != null) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextoQueCabe("Parte del video", MaterialTheme.typography.titleSmall, Modifier.weight(1f))
                TextoQueCabe(deCuandoACuando(inicioVideo, dura), MaterialTheme.typography.bodyMedium, color = ArvikoBlueSoft)
            }
            VentanaDelTrozo(
                null, inicioVideo, dura, video.duraMs, { trozoOido.van().toFloat() / dura }, trozoOido.alSoltar,
                { desde, cuanto -> pedidoVideo = desde; if (cuanto != dura) trozoOido.durar(minOf(cuanto, total)) }, { pedidoVideo = it }, "Parte del video", minOf(maxMs, total), tira,
            )
        }
        MandosDelTrozo(trozoOido, dura, total, if (video != null) "Parte de la canción" else "Elige el trozo")
        VentanaDelTrozo(onda, inicio, dura, total, { trozoOido.van().toFloat() / dura }, trozoOido.alSoltar, trozoOido.estirar, trozoOido.mover, maxMs = maxMs)
        if (!trozoOido.sePuedeOir) AvisoRecuadro("Este teléfono no puede hacer sonar esta canción.", Modifier.padding(top = 10.dp))
        if (!haySobre) AvisoRecuadro("En este trozo no se canta: el edit saldría sin letra.", Modifier.padding(top = 10.dp))
    }
    val afinar: @Composable () -> Unit = {
        DuracionDelTrozo(inicio, dura, total, maxMs, alDurar = trozoOido.durar)
        LineasDelTrozo(lineas, inicio, dura, trozoOido.sonandoEn, trozoOido.mover)
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            pestanas()
            if (bajita) { partes(); afinar() }
            vista()
            if (aviso != null) AvisoRecuadro(aviso, Modifier.padding(top = 4.dp))
            else if (videoMal) AvisoRecuadro("Este teléfono no puede enseñar ese video. Puede que tampoco pueda crear el edit: prueba con otro.", Modifier.padding(top = 4.dp))
            if (video != null && !bajita) partes()
            Opciones("Cómo sale", SaleLetra.entries.map { it.nombre }, sale.ordinal) { Settings.setSaleEdit(SaleLetra.entries[it]) }
            EstiloDeLetra(estilo, alIrALaTienda)
            val oscurece = if (video != null) "Oscurecer el video" else "Oscurecer la foto"
            Text(oscurece, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
            Deslizador(oscurecer, { oscuro = it }, 0f..1f, 0, oscurece)
            if (!bajita) { if (video == null) partes(); afinar() }
            Opciones("Forma", FormaClip.entries.map { it.nombre }, forma.ordinal) { Settings.setFormaClip(FormaClip.entries[it]) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { TextoQueCabe("Pesará unos ${pesoEnMb(pesoAproximado(forma, dura, pedido.bitsPorPunto))}", MaterialTheme.typography.bodySmall, color = TextSoft, textAlign = TextAlign.Center) }
        PrimaryButton("Crear video", Ico.Video, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp).heightIn(min = 50.dp)) {
            trozoOido.callar()
            taller.crear(PedidoClip(song, escena, EstiloClip.Letra, forma, TemaClip.deLaApp(), pedido))
        }
    }
}

@Composable
private fun BotonDeLaVista(texto: String, alTocar: () -> Unit) = Box(Modifier.clip(FormaBoton).clickable(role = Role.Button, onClick = alTocar).heightIn(min = 48.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.clip(CircleShape).background(CardHigh).padding(horizontal = 14.dp, vertical = 9.dp)) { TextoAjustado(texto, MaterialTheme.typography.labelMedium, color = TextoBoton) }
}

@Composable
private fun OirLaVista(t: TrozoOido) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(t.sePuedeOir, role = Role.Button, onClick = t.alternar), contentAlignment = Alignment.Center) {
    Box(Modifier.size(38.dp).background(CardHigh, CircleShape), contentAlignment = Alignment.Center) {
        Icon(if (t.quiere) Ico.Pause else Ico.Play, if (t.quiere) "Pausar" else "Oír", tint = TextoBoton.copy(alpha = if (t.sePuedeOir) 1f else 0.4f), modifier = Modifier.size(16.dp))
    }
}

/** Ancho y alto de la vista previa. Con un video es algo menor: debajo tienen que verse las dos partes que se eligen. */
internal fun medidaDeLaVista(anchoDp: Int, altoDp: Int, forma: FormaClip, conVideo: Boolean): Pair<Float, Float> {
    val alto = (altoDp - if (conVideo) 500 else 430).coerceIn(150, 380).toFloat()
    return if (forma == FormaClip.Vertical) alto * 9 / 16 to alto else minOf(alto, anchoDp - 36f).let { it to it }
}

/** El mismo dibujo que tendrá el archivo. La foto sigue al dedo; con dos se acerca. */
@Composable
private fun VistaDelEdit(escena: EscenaClip, edit: PedidoEdit, forma: FormaClip, ancho: Dp, alto: Dp, alEncuadrar: (Encuadre) -> Unit, trozo: TrozoOido, alFallarElVideo: () -> Unit) {
    val context = LocalContext.current
    val densidad = LocalDensity.current
    val w = with(densidad) { ancho.roundToPx() }; val h = with(densidad) { alto.roundToPx() }
    val encuadre by rememberUpdatedState(edit.encuadre)
    val encuadrar by rememberUpdatedState(alEncuadrar)
    val fondo = edit.fondo
    val van = trozo.van
    var dibujo by remember { mutableStateOf<DibujoEdit?>(null) }
    LaunchedEffect(escena, fondo, edit.oscurecer, edit.sale, edit.letra, forma, w, h) {
        if (dibujo != null) delay(60)
        dibujo = withContext(Dispatchers.Default) { DibujoEdit(context, escena, edit, forma, w, h) { encuadre } }
    }
    fun mover(dx: Float, dy: Float, acerca: Float) { if (fondo != null) encuadrar(encuadre.mover(dx, dy, acerca, fondo.ancho, fondo.alto, w.toFloat(), h.toFloat())) }
    Box(
        Modifier.size(ancho, alto).clip(RoundedCornerShape(16.dp)).background(Card)
            .semantics {
                contentDescription = "Así se verá el edit: ${edit.sale.nombre}, ${forma.nombre.lowercase()}"
                val paso = w / 10f
                customActions = listOf("Acercar" to { mover(0f, 0f, 1.2f) }, "Alejar" to { mover(0f, 0f, 1 / 1.2f) }, "Mover a la izquierda" to { mover(-paso, 0f, 1f) }, "Mover a la derecha" to { mover(paso, 0f, 1f) }, "Subir" to { mover(0f, -paso, 1f) }, "Bajar" to { mover(0f, paso, 1f) })
                    .map { (n, que) -> CustomAccessibilityAction(n) { que(); true } }
            }
            .pointerInput(fondo?.quien, w, h) { detectTapGestures(onDoubleTap = { encuadrar(Encuadre()) }) }
            .pointerInput(fondo?.quien, w, h) { detectTransformGestures { _, va, acerca, _ -> mover(va.x, va.y, acerca) } },
    ) {
        if (fondo is VideoDelEdit) key(fondo.quien) { VideoEnVista(fondo, edit.videoInicioMs, trozo, w, h, { encuadre }, alFallarElVideo) }
        val d = dibujo
        if (d != null && d.forma == forma) Canvas(Modifier.fillMaxSize()) { val ahora = van(); encuadre; drawIntoCanvas { d.pintar(it.nativeCanvas, ahora.toFloat()) } }
    }
}

@Composable
private fun SinSonido() = Row(Modifier.clearAndSetSemantics { contentDescription = "El video va sin su sonido" }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Ico.Mudo, null, tint = TextSoft, modifier = Modifier.size(20.dp))
    TextoAjustado("Sin su sonido", MaterialTheme.typography.labelMedium, Modifier.padding(start = 6.dp), TextSoft)
}

/** Más rápido o más lento hasta ponerse a la par de la canción: saltar cada vez que se separan daría tirones. */
internal fun velocidadParaAlcanzar(faltaMs: Long): Float = if (kotlin.math.abs(faltaMs) < 60) 1f else (1f + faltaMs / 1000f).coerceIn(0.5f, 2f)

private const val SEPARADOS_MS = 1_500L
private const val ENTRE_SALTOS_MS = 400L

/** Unos teléfonos giran el video al enseñarlo y otros no. Aquí llega siempre como está en el archivo, y lo gira la vista. */
private class VideoSinGirar(context: Context) : DefaultRenderersFactory(context) {
    override fun buildVideoRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean, eventHandler: Handler, eventListener: VideoRendererEventListener, allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>) {
        val hecho = MediaCodecVideoRenderer.Builder(context).setCodecAdapterFactory(codecAdapterFactory).setMediaCodecSelector(mediaCodecSelector).setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
            .setEnableDecoderFallback(true).setEventHandler(eventHandler).setEventListener(eventListener).setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)
        out.add(object : MediaCodecVideoRenderer(hecho) {
            override fun getMediaFormat(format: Format, codecMimeType: String, codecMaxValues: CodecMaxValues, codecOperatingRate: Float, deviceNeedsNoPostProcessWorkaround: Boolean, tunnelingAudioSessionId: Int): MediaFormat =
                super.getMediaFormat(format, codecMimeType, codecMaxValues, codecOperatingRate, deviceNeedsNoPostProcessWorkaround, tunnelingAudioSessionId).apply { setInteger(MediaFormat.KEY_ROTATION, 0) }
        })
    }
}

/** El video sin sonido, a la par de lo que suena. */
@Composable
private fun VideoEnVista(video: VideoDelEdit, inicioMs: Long, trozo: TrozoOido, w: Int, h: Int, encuadre: () -> Encuadre, alFallar: () -> Unit) {
    val context = LocalContext.current
    val desde by rememberUpdatedState(inicioMs)
    val suyo by rememberUpdatedState(trozo)
    val fallar by rememberUpdatedState(alFallar)
    val exo = remember(video.quien) {
        ExoPlayer.Builder(context, VideoSinGirar(context)).build().apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            addListener(object : Player.Listener { override fun onPlayerError(error: PlaybackException) = fallar() })
            setMediaItem(MediaItem.fromUri(Uri.parse(video.quien)), inicioMs)
        }
    }
    DisposableEffect(exo) { onDispose { exo.release() } }
    // Fuera de la vista suelta el lector de video: otra app puede necesitarlo, y si Android se lo quitara, al volver saldría como que el video no se puede ver.
    LifecycleStartEffect(exo) { exo.prepare(); onStopOrDispose { exo.stop() } }
    LaunchedEffect(exo) {
        var ultimoSalto = 0L
        var puesto = -1L
        while (true) {
            val ahora = SystemClock.elapsedRealtime()
            val toca = desde + suyo.van()
            val va = suyo.quiere && suyo.sePuedeOir
            exo.playWhenReady = va
            val falta = toca - exo.currentPosition
            val salta = if (va) kotlin.math.abs(falta) > SEPARADOS_MS else toca != puesto
            if (salta && ahora - ultimoSalto >= ENTRE_SALTOS_MS) { exo.seekTo(toca); ultimoSalto = ahora; puesto = toca }
            else if (va && exo.playbackState == Player.STATE_READY) velocidadParaAlcanzar(falta).let { if (kotlin.math.abs(it - exo.playbackParameters.speed) > 0.04f) exo.setPlaybackSpeed(it) }
            if (va) puesto = -1L
            delay(100)
        }
    }
    AndroidView({ TextureView(it).also(exo::setVideoTextureView) }, Modifier.fillMaxSize(), update = { t ->
        val r = encuadre().dentro().sitio(video.ancho, video.alto, w.toFloat(), h.toFloat())
        t.setTransform(Matrix().apply { setPolyToPoly(floatArrayOf(0f, 0f, w.toFloat(), 0f, 0f, h.toFloat()), 0, destinoDelVideo(video.giro, r), 0, 3) })
    })
}

internal class EstiloElegido(val letra: LetraApp?, val suyas: List<LetraApp>, val poner: (LetraApp?) -> Unit)

/** Empieza con la letra que lleva la app. Al volver de la tienda queda puesta la recién comprada. */
@Composable
internal fun rememberEstiloDeLetra(): EstiloElegido {
    val cuenta by Monedas.cuenta.collectAsState()
    val suyas = remember(cuenta) { LetraApp.entries.filter { cuenta.tiene(it) } }
    var clave by rememberSaveable { mutableStateOf(Monedas.letra.value?.name.orEmpty()) }
    var tenia by rememberSaveable { mutableStateOf(suyas.joinToString(",") { it.name }) }
    LaunchedEffect(suyas) {
        suyas.lastOrNull { it.name !in tenia.split(",") }?.let { clave = it.name }
        tenia = suyas.joinToString(",") { it.name }
    }
    return EstiloElegido(suyas.firstOrNull { it.name == clave }, suyas) { clave = it?.name.orEmpty() }
}

@Composable
private fun EstiloDeLetra(e: EstiloElegido, alIrALaTienda: (() -> Unit)?) {
    Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextoQueCabe("Estilo de letra", MaterialTheme.typography.titleSmall, Modifier.weight(1f))
        if (alIrALaTienda != null) TextButton(alIrALaTienda, Modifier.heightIn(min = 48.dp)) { TextoAjustado("Más en la tienda", MaterialTheme.typography.labelLarge, color = ArvikoBlueSoft) }
    }
    val columnas = if (anchoUtil() < 300f) 3 else 4
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf<LetraApp?>(null) + e.suyas).chunked(columnas).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { l ->
                    val si = l == e.letra
                    val color = if (si) SobreBoton else TextoBoton
                    Column(
                        Modifier.weight(1f).clip(FormaBoton).background(if (si) ArvikoBlue else CardHigh).selectable(si, role = Role.RadioButton) { e.poner(l) }.heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        val estilo = MaterialTheme.typography.titleLarge
                        TextoAjustado("Aa", if (l == null) estilo.copy(fontFamily = Inter) else estilo.copy(fontFamily = l.familia), color = color)
                        TextoQueCabe(l?.nombre?.substringBefore(" de ") ?: "Normal", MaterialTheme.typography.labelSmall, color = color, textAlign = TextAlign.Center)
                    }
                }
                repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
