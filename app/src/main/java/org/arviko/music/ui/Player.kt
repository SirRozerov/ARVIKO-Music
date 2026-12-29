package org.arviko.music.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song
import org.arviko.music.data.formatDuration
import kotlin.math.PI
import kotlin.math.sin

/** Barra pequeña de lo que suena. Sin nada en la cola enseña [pendiente], la última canción, para seguir donde se dejó. */
@Composable
fun MiniPlayer(vm: MusicViewModel, pendiente: Song?, alSeguir: (salto: Int) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier, bajar: @Composable (Song) -> Unit = {}) {
    val state by vm.player.state.collectAsState()
    val seguir = state.queueIds.isEmpty()
    val song = if (seguir) pendiente else vm.cancion(state.currentId)
    val context = androidx.compose.ui.platform.LocalContext.current
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.currentId, state.isPlaying, seguir) {
        position = if (seguir) org.arviko.music.player.UltimaCola(context).posicionMs else vm.player.position()
        while (state.isPlaying) { delay(500); withFrameNanos { }; position = vm.player.position() }
    }
    val duracion = if (seguir) song?.durationMs ?: 0L else state.durationMs
    val progress by animateFloatAsState((position.toFloat() / duracion.coerceAtLeast(1)).coerceIn(0f, 1f), tween(500, easing = LinearEasing), label = "miniProgress")
    val vibra by org.arviko.music.data.Settings.portadaVibra.collectAsState()
    val latido = rememberLatido(state.isPlaying && vibra)
    val avanzado = ArvikoBlueLight
    val vidrio = cristalActivo()
    val forma = RoundedCornerShape(16.dp)
    BoxWithConstraints(modifier) {
        val libre = maxWidth - 190.dp
        val sinAnterior = libre < 90.dp * letraGrande()
        val sinPortada = libre + (if (sinAnterior) 38.dp else 0.dp) < 56.dp * letraGrande()
        Row(
            Modifier.fillMaxWidth().cristalO(Barra, forma).clip(forma).pulsable().clickable(onClick = onOpen)
                .drawWithContent {
                    drawContent()
                    val alto = 2.dp.toPx()
                    drawRect(avanzado, Offset(0f, size.height - alto), androidx.compose.ui.geometry.Size(size.width * progress, alto))
                }
                .heightIn(min = 58.dp).padding(start = 7.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!sinPortada) Box(Modifier.salidaDePortada().graphicsLayer { val k = 1f + 0.04f * latido.value; scaleX = k; scaleY = k; alpha = if (seguir) 0.75f else 1f }) { CoverArt(song, 44.dp, RoundedCornerShape(RADIO_MINI)) }
            AnimatedContent(song?.id to seguir, Modifier.weight(1f).padding(start = 11.dp, end = 6.dp), label = "mini", transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(120))
            }) { (id, retoma) ->
                val esta = if (id == song?.id) song else vm.cancion(id)
                Column {
                    Text(esta?.title ?: "Reproduciendo", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp))
                    val fallo = state.error.takeIf { !retoma }
                    Text(
                        if (retoma) "Seguir donde lo dejaste" else fallo ?: esta?.artist.orEmpty(), Modifier.padding(top = 1.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (retoma) ArvikoBlueSoft else if (fallo != null) RojoAviso else TextSoft, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val tinte = if (vidrio) Fuerte else IconoClaro
            if (!sinAnterior && song?.sinGuardar == true && song.fromTelegram) bajar(song)
            else if (!sinAnterior) IconButton({ if (seguir) alSeguir(-1) else vm.player.previous() }, Modifier.size(38.dp, 46.dp)) { Icon(Ico.Prev, "Anterior", tint = tinte, modifier = Modifier.size(18.dp)) }
            PlayPauseButton(state.isPlaying, 38, icono = 17, nombre = if (seguir) "Reanudar" else null) { if (seguir) alSeguir(0) else vm.player.togglePlay() }
            IconButton({ if (seguir) alSeguir(1) else vm.player.next() }, Modifier.size(38.dp, 46.dp)) { Icon(Ico.Next, "Siguiente", tint = tinte, modifier = Modifier.size(18.dp)) }
        }
    }
}

// 0..1 con la fuerza de lo que suena ahora mismo (graves). Se lee cada cuadro solo mientras suena.
@Composable
fun rememberLatido(sonando: Boolean): State<Float> {
    val quieta = sinAnimaciones()
    val v = remember { mutableFloatStateOf(0f) }
    // Solo se lee dentro de graphicsLayer y del dibujo: cambia cada cuadro sin recomponer la pantalla.
    LaunchedEffect(sonando, quieta) {
        if (!sonando || quieta) { v.floatValue = 0f; return@LaunchedEffect }
        while (true) { withFrameNanos { }; v.floatValue = v.floatValue * 0.7f + org.arviko.music.player.Pulso.nivel() * 0.3f }
    }
    return v
}

/** Golpe de graves (x) y de agudos (y): sube de una vez y baja poco a poco, como un altavoz. */
@Composable
private fun rememberVibracion(sonando: Boolean): State<Offset> {
    val quieta = sinAnimaciones()
    val v = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(sonando, quieta) {
        if (quieta) { v.value = Offset.Zero; return@LaunchedEffect }
        var antes = 0L
        while (sonando || v.value.getDistance() > 0.003f) {
            withFrameNanos { ahora ->
                val baja = if (antes == 0L) 1f else kotlin.math.exp(-(ahora - antes) / 1e9f * 7f)
                antes = ahora
                val p = org.arviko.music.player.Pulso
                v.value = Offset(maxOf(if (sonando) p.graves() else 0f, v.value.x * baja), maxOf(if (sonando) p.agudos() else 0f, v.value.y * baja))
            }
        }
        v.value = Offset.Zero
    }
    return v
}

private class Chispa(val x: Float, val fase: Float, val vel: Float, val tam: Float, val nota: Boolean, val color: Int)

// Notas y destellos que suben despacio detrás de la portada mientras suena; más rápido cuanto más fuerte va la música.
@Composable
fun ParticulasMusica(sonando: Boolean, latido: State<Float>, modifier: Modifier = Modifier) {
    if (sinAnimaciones()) return
    val chispas = remember { List(18) { Chispa(kotlin.random.Random.nextFloat(), kotlin.random.Random.nextFloat(), 0.6f + kotlin.random.Random.nextFloat() * 0.8f, 0.6f + kotlin.random.Random.nextFloat() * 0.8f, it % 3 == 0, it % 3) } }
    var reloj by remember { mutableFloatStateOf(0f) }
    val visibleS = animateFloatAsState(if (sonando) 1f else 0f, tween(900), label = "chispas")
    val visible by visibleS
    LaunchedEffect(sonando) {
        var antes = 0L
        while (sonando || visibleS.value > 0f) {
            withFrameNanos { n -> if (antes != 0L) reloj += (n - antes) / 1e9f * (0.05f + 0.1f * latido.value); antes = n }
        }
    }
    val colores = listOf(Cyan, ArvikoBlueLight, Color(0xFFEBF0FF))
    Canvas(modifier) {
        if (visible <= 0f) return@Canvas
        chispas.forEach { c ->
            val p = (reloj * c.vel + c.fase) % 1f
            val x = size.width * c.x + kotlin.math.sin((p * 6f + c.fase * 10f)) * 14.dp.toPx()
            val y = size.height * (1f - p)
            val a = visible * (if (p < 0.15f) p / 0.15f else 1f - (p - 0.15f) / 0.85f) * 0.8f
            val col = colores[c.color].copy(alpha = a)
            val r = 3.dp.toPx() * c.tam
            if (c.nota) {
                drawCircle(col, r, Offset(x, y))
                drawRect(col, Offset(x + r * 0.6f, y - r * 3.2f), androidx.compose.ui.geometry.Size(r * 0.45f, r * 3.2f))
                drawRect(col, Offset(x + r * 0.6f, y - r * 3.2f), androidx.compose.ui.geometry.Size(r * 1.5f, r * 0.5f))
            } else drawCircle(col, r * 0.55f, Offset(x, y))
        }
    }
}

// Tres barras que suben y bajan mientras suena; quietas si el teléfono tiene las animaciones apagadas.
@Composable
fun EqBars(sonando: Boolean = true) {
    val on = sonando && animationsEnabled(androidx.compose.ui.platform.LocalContext.current)
    val t by if (on) rememberInfiniteTransition(label = "eq").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(900, easing = LinearEasing)), label = "eqT") else remember { mutableFloatStateOf(0f) }
    val barras = Cyan
    Canvas(Modifier.size(width = 14.dp, height = 12.dp)) {
        val w = size.width / 5
        for (i in 0..2) {
            val level = if (on) 0.35f + 0.65f * (0.5f + 0.5f * sin(t + i * 2.1f)) else if (sonando) 0.7f else 0.35f
            val h = size.height * level
            drawRoundRect(barras, Offset(i * 2 * w, size.height - h), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2))
        }
    }
}

@Composable
fun PlayPauseButton(playing: Boolean, size: Int, icono: Int = (size * 0.4f).toInt(), nombre: String? = null, onClick: () -> Unit) {
    val paleta = LocalPaleta.current
    val corre = corrimientoDelIcono(paleta.aspecto)
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val quieta = sinAnimaciones()
    val scale by animateFloatAsState(if (pressed && !quieta) 0.88f else 1f, spring(0.42f, 700f), label = "pressScale")
    Box(
        Modifier.size(size.dp).graphicsLayer { scaleX = scale; scaleY = scale }.then(if (paleta.aspecto == null) Modifier.clip(CircleShape).azulO(CircleShape) else Modifier.fondoDePlay(paleta))
            .clickable(interactionSource = press, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(playing, Modifier.offset(size.dp * corre.x, size.dp * corre.y), transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)) }, label = "playPause") { p ->
            Icon(if (p) Ico.Pause else Ico.Play, nombre ?: if (p) "Pausar" else "Reproducir", tint = iconoDePlay(paleta), modifier = Modifier.size(if (paleta.aspecto == org.arviko.music.data.Aspecto.Gatito) (icono * 0.8f).dp else icono.dp))
        }
    }
}

/** Espera un poco antes de salir: en las canciones del teléfono la carga dura un suspiro y el aro parpadearía. */
@Composable
internal fun AroDeCarga(lado: Int) {
    var tarda by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); tarda = true }
    if (tarda) androidx.compose.material3.CircularProgressIndicator(Modifier.requiredSize(lado.dp).semantics { contentDescription = "Cargando" }, color = Fuerte, strokeWidth = 2.5.dp)
}

private const val DURA_MICROFONO_MS = 560L

/** Qué hace ARVIKO: canta con su micrófono mientras hay voz, lo guarda cuando no, baila si no hay letra y duerme en silencio. */
@Composable
internal fun escenaDeArviko(sonando: Boolean, estreno: Boolean, hayVoz: Boolean): MascotMood {
    var micro by remember { mutableStateOf<MascotMood?>(null) }
    LaunchedEffect(sonando, hayVoz) {
        when {
            !sonando -> micro = null
            hayVoz -> { if (micro == null) { micro = MascotMood.MicOut; delay(DURA_MICROFONO_MS) }; micro = MascotMood.Singing }
            micro != null -> { micro = MascotMood.MicAway; delay(DURA_MICROFONO_MS); micro = null }
        }
    }
    return if (!sonando) MascotMood.Sleeping else if (estreno) MascotMood.Headphones else micro ?: MascotMood.Dancing
}

/** Dice la frase más larga que cabe entera; si no cabe ninguna, basta la tarjeta de debajo. */
@Composable
private fun GloboSinVoz(modifier: Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.BottomStart) {
    val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    val estilo = MaterialTheme.typography.bodySmall
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    val frase = remember(constraints, estilo, densidad) {
        val ancho = with(densidad) { constraints.maxWidth - 22.dp.roundToPx() }; val alto = with(densidad) { constraints.maxHeight - 14.dp.roundToPx() }
        listOf("No oigo nada. Sube el volumen y seguimos ganando monedas.", "No oigo nada. Sube el volumen.", "Sube el volumen").firstOrNull { f ->
            ancho > 0 && f.split(' ').all { medidor.measure(it, estilo, softWrap = false).size.width <= ancho } &&
                medidor.measure(f, estilo, constraints = androidx.compose.ui.unit.Constraints(maxWidth = ancho)).size.height <= alto
        }
    }
    if (frase != null) Text(frase, Modifier.clip(RoundedCornerShape(14.dp, 14.dp, 14.dp, 3.dp)).background(AzulHondo).padding(horizontal = 11.dp, vertical = 7.dp), color = TextMain, style = estilo)
}

internal const val PIES_DE_ARVIKO = 24.6f / 32
private val SobreColor = Color(0xFFC3CEE8)

@Composable
internal fun WaveSeekBar(progress: Float, peaks: FloatArray?, playing: Boolean, conColor: Boolean, modifier: Modifier, onSeek: (Float) -> Unit, onSeekFinished: (Float) -> Unit) {
    // Mientras se calcula la onda real se muestra una onda suave que se mueve, para no dejar un hueco.
    val moverOnda = playing && !sinAnimaciones()
    val phase by if (moverOnda && peaks == null) rememberInfiniteTransition(label = "wave").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "phase") else remember { mutableFloatStateOf(0f) }
    val reveal by animateFloatAsState(if (peaks != null) 1f else 0f, tween(600), label = "reveal")
    var last by remember { mutableFloatStateOf(progress) }
    var tocando by remember { mutableStateOf(false) }
    // El gesto nace una sola vez: sin esto se queda con la duración que había al abrir el reproductor, que en una canción de Telegram aún es cero.
    val mover by androidx.compose.runtime.rememberUpdatedState(onSeek)
    val soltar by androidx.compose.runtime.rememberUpdatedState(onSeekFinished)
    val crece by animateFloatAsState(if (tocando) 1.18f else 1f, spring(0.55f, 500f), label = "crece")
    val hecha = if (conColor) Color.White else ArvikoBlueLight
    val resto = if (conColor) Color.White.copy(alpha = 0.24f) else Riel
    val paleta = LocalPaleta.current
    Canvas(
        modifier.fillMaxWidth().height(50.dp)
            .semantics {
                contentDescription = "Avance de la canción"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                setProgress { v -> onSeekFinished(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) { detectTapGestures { o -> soltar((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { tocando = true },
                    onDragEnd = { tocando = false; soltar(last) },
                    onDragCancel = { tocando = false; soltar(last) },
                    onDrag = { change, _ -> last = (change.position.x / size.width).coerceIn(0f, 1f); mover(last) },
                )
            },
    ) {
        val propia = barraDeAvance(paleta, progress, crece) { i, cuantas ->
            val t = org.arviko.music.data.Waveform.BUCKETS
            val real = peaks?.let { p -> (i * t / cuantas until ((i + 1) * t / cuantas).coerceAtLeast(i * t / cuantas + 1)).maxOf { p[it.coerceAtMost(t - 1)] } } ?: 0f
            val idle = 0.3f + 0.1f * sin(i * 0.45f + phase)
            idle + (real - idle) * reveal
        }
        if (propia) return@Canvas
        val hueco = 2.5.dp.toPx()
        val n = (size.width / (3.6.dp.toPx() + hueco)).toInt().coerceIn(16, 90)
        val barW = (size.width - hueco * (n - 1)) / n
        val alto = 42.dp.toPx()
        val total = org.arviko.music.data.Waveform.BUCKETS
        for (i in 0 until n) {
            val real = peaks?.let { p -> (i * total / n until ((i + 1) * total / n).coerceAtLeast(i * total / n + 1)).maxOf { p[it.coerceAtMost(total - 1)] } } ?: 0f
            val idle = 0.22f + 0.1f * sin(i * 0.45f + phase) * (if (playing) 1f else 0f)
            val level = (idle + (real - idle) * reveal).coerceIn(0f, 1f)
            val h = (alto * (0.1f + 0.9f * level) * crece).coerceAtMost(size.height)
            val x = i * (barW + hueco)
            // La barra por la que va la canción se pinta a medias: así el avance se ve seguido y no a saltos.
            val parte = (progress * n - i).coerceIn(0f, 1f)
            val r = androidx.compose.ui.geometry.CornerRadius(barW / 2)
            drawRoundRect(androidx.compose.ui.graphics.lerp(resto, hecha, parte), Offset(x, (size.height - h) / 2), androidx.compose.ui.geometry.Size(barW, h), r)
        }
    }
}

@Composable
fun NowPlayingScreen(vm: MusicViewModel, onBack: () -> Unit, onQueue: () -> Unit, onSound: () -> Unit = {}, bajar: @Composable (Song) -> Unit = {}) {
    val conColor by org.arviko.music.data.Settings.coloresPortada.collectAsState()
    val paleta = LocalPaleta.current
    // Con un aspecto puesto mandan sus colores y su dibujo, no los de la portada.
    if (paleta.aspecto != null) ConPaleta(remember(paleta) { paleta.paraReproductor() }) { ReproductorGrande(vm, onBack, onQueue, onSound, bajar) }
    else SiempreNegro(conColor) { ReproductorGrande(vm, onBack, onQueue, onSound, bajar) }
}

@Composable
private fun ReproductorGrande(vm: MusicViewModel, onBack: () -> Unit, onQueue: () -> Unit, onSound: () -> Unit, bajar: @Composable (Song) -> Unit) {
    val state by vm.player.state.collectAsState()
    val favorites by vm.favoriteIds.collectAsState()
    val todas by vm.songs.collectAsState()
    val songs: (Long?) -> Song? = remember(todas) { { vm.cancion(it) } }
    val song = songs(state.currentId)
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Long?>(null) }
    var sleeping by remember { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Long?>(null) }
    var compartiendo by rememberSaveable { mutableStateOf<Long?>(null) }
    val oldPhone by org.arviko.music.data.Settings.oldPhone.collectAsState()
    val aspecto = LocalPaleta.current.aspecto
    val conColor = org.arviko.music.data.Settings.coloresPortada.collectAsState().value && aspecto == null
    val sinVolumen by org.arviko.music.data.Monedas.sinVolumen.collectAsState()
    val sinVoz = sinVolumen && state.isPlaying
    val conSitio = !ventanaBaja() && !cabeceraEstorba()
    val lyricsAuto by org.arviko.music.data.Settings.lyricsAuto.collectAsState()
    val lyricsWifi by org.arviko.music.data.Settings.lyricsWifi.collectAsState()
    LaunchedEffect(state.isPlaying, state.currentId) {
        while (true) {
            if (!dragging) position = vm.player.position()
            delay(400)
            // Con la app en segundo plano no hay cuadros: aquí espera dormida en vez de gastar batería.
            withFrameNanos { }
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val letraCambiada by org.arviko.music.data.Letras.cambios.collectAsState()
    val autoLetra by produceState<org.arviko.music.data.Letra?>(null, song?.id, song?.title, lyricsAuto, lyricsWifi, letraCambiada) {
        value = null
        if (lyricsAuto && song != null) {
            val red = !lyricsWifi || org.arviko.music.telegram.RedWifi(context).hayWifi()
            value = org.arviko.music.data.Letras.alPonerCancion(context, song, red)
        }
    }
    val peaks by produceState<FloatArray?>(null, song?.id) { value = null; value = song?.takeIf { !it.sinGuardar }?.let { org.arviko.music.data.Waveform.load(context, it) } }
    val latido = rememberLatido(state.isPlaying)
    val vibra by org.arviko.music.data.Settings.portadaVibra.collectAsState()
    val vibracion = rememberVibracion(state.isPlaying && vibra)
    val desliz = remember { androidx.compose.animation.core.Animatable(0f) }
    var pasandoPortada by remember { mutableStateOf(false) }
    val idActual by androidx.compose.runtime.rememberUpdatedState(song?.id)
    val ambito = rememberCoroutineScope()
    var estreno by remember { mutableStateOf(false) }
    LaunchedEffect(song?.id) { if (song != null && state.isPlaying) { estreno = true; delay(1600); estreno = false } }
    val total = (state.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0L).coerceAtLeast(1)
    // La última lectura del reproductor pasa unas décimas del final y se veía «1:00» de «0:59».
    val shown = if (dragging) (dragValue * total).toLong() else position.coerceAtMost(total)
    val progress = (shown.toFloat() / total).coerceIn(0f, 1f)
    val suave = if (conColor) SobreColor else TextSoft
    val claro = if (conColor) TextoBoton else TextSoft

    val lados = Modifier.padding(horizontal = if (anchoUtil() < 340f) 18.dp else 30.dp)
    val cabecera: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(Ico.Down, "Bajar", tint = Fuerte, modifier = Modifier.size(24.dp)) }
            TextoAjustado(if (sinVoz && !conSitio) "Monedas en pausa: volumen en cero" else if (state.queueIds.isEmpty()) "" else if (song?.sinGuardar == true) (if (song.fromTelegram) "Desde Telegram · sin guardar" else "Abierta desde otra app") else "${state.puesto + 1} de ${state.queueIds.size}", MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), Modifier.weight(1f), claro, textAlign = TextAlign.Center)
            Box {
                IconButton({ menu = true }, Modifier.size(48.dp)) { Icon(Ico.MenuDots, "Más", tint = Fuerte, modifier = Modifier.size(20.dp)) }
                DropdownMenu(menu, { menu = false }, containerColor = CardHigh, shape = FormaCaja) {
                    @Composable fun opcion(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, alTocar: () -> Unit) =
                        DropdownMenuItem({ Text(texto) }, leadingIcon = { Icon(icono, null, tint = ArvikoBlueSoft, modifier = Modifier.size(20.dp)) }, onClick = { menu = false; alTocar() })
                    opcion(Ico.Shuffle, if (state.shuffle) "Mezcla: activada" else "Mezcla: desactivada") { vm.player.toggleShuffle() }
                    if (song?.sinGuardar != true) opcion(Ico.Plus, "Añadir a una lista") { picking = song?.id }
                    if (song != null && !song.sinGuardar) opcion(Ico.Note, "Editar canción") { editando = song.id }
                    if (song != null && !song.sinGuardar) {
                        opcion(Ico.Person, "Ir al artista") { vm.irA(Dest.Artist(song.artist)) }
                        opcion(Ico.Gallery, "Ir al álbum") { vm.irA(vm.albumDe(song)) }
                        opcion(Ico.Share, "Enviar la canción") { enviarCancion(context, song) }
                    }
                    opcion(Ico.Carro, "Modo carro") { vm.modoCarro = true }
                    opcion(Ico.Timer, "Temporizador de sueño") { sleeping = true }
                    opcion(Ico.Queue, "Ver la cola") { onQueue() }
                }
            }
        }
    }
    val portada: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.BottomCenter) {
            // Más pequeña que esto ya no es una portada, es un punto: mejor dejar el aire.
            if (maxHeight < 84.dp) return@BoxWithConstraints
            val conArviko = !oldPhone && maxHeight > 190.dp && maxWidth > 170.dp
            val ladoArviko = if (maxHeight > 330.dp) 88.dp else 66.dp
            // El dibujo de ARVIKO trae aire debajo de los pies: la portada sube hasta donde pisa.
            val suelo = if (conArviko) ladoArviko * PIES_DE_ARVIKO else 0.dp
            val sube = if (conArviko) subidaDeLetra(aspecto, 1f) else 0f
            val lado = minOf(maxWidth, (maxHeight - suelo) / (1f + sube))
            val techo = lado * sube
            val escala by animateFloatAsState(if (state.isPlaying || oldPhone) 1f else 0.95f, spring(0.5f, 180f), label = "coverScale")
            val esquina = if (aspecto == null) minOf(20.dp, lado * 0.1f) else 0.dp
            val forma = if (aspecto == null) RoundedCornerShape(esquina) else formaDePortada(aspecto)
            val giro = rememberGiro(aspecto == org.arviko.music.data.Aspecto.Vinilo && state.isPlaying)
            Box(Modifier.width(lado)) {
                Box(Modifier.padding(top = suelo + techo).size(lado).llegadaDePortada().pointerInput(lado) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val x = desliz.value; val pasa = kotlin.math.abs(x) > size.width * 0.22f
                            ambito.launch {
                                if (!pasa) { desliz.animateTo(0f, spring(0.7f, 500f)); return@launch }
                                val lejos = if (x < 0) -size.width * 1.2f else size.width * 1.2f
                                val antes = idActual
                                pasandoPortada = true
                                try {
                                    desliz.animateTo(lejos, tween(140))
                                    if (x < 0) vm.player.next() else vm.player.previous(siempre = true)
                                    // La portada nueva entra por el otro lado cuando ya es la nueva: si no, se vería volver la vieja.
                                    kotlinx.coroutines.withTimeoutOrNull(700) { androidx.compose.runtime.snapshotFlow { idActual }.first { it != antes } }
                                    desliz.snapTo(-lejos)
                                    withFrameNanos { }
                                    desliz.animateTo(0f, spring(0.85f, 420f))
                                } finally { pasandoPortada = false }
                            }
                        },
                        onDragCancel = { ambito.launch { desliz.animateTo(0f) } },
                    ) { c, dx -> c.consume(); ambito.launch { desliz.snapTo(desliz.value + dx) } }
                }.graphicsLayer {
                    val (grave, agudo) = vibracion.value
                    val k = escala * (0.99f + 0.03f * grave); scaleX = k; scaleY = k
                    rotationZ = agudo * 0.4f * sin(System.nanoTime() / 1e9f * 46f)
                    translationX = desliz.value
                    alpha = 1f - (kotlin.math.abs(desliz.value) / size.width).coerceIn(0f, 1f) * 0.8f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }) {
                    if (conColor && !oldPhone) Box(Modifier.matchParentSize().apareceConPortada().dropShadow(forma, Shadow(radius = 44.dp, color = Color.Black.copy(alpha = 0.5f), offset = DpOffset(0.dp, 18.dp))))
                    AnimatedContent(song?.id, Modifier.esquinaDePortada(esquina).marcoDePortada(LocalPaleta.current), transitionSpec = { if (pasandoPortada) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None else (fadeIn(tween(450)) + scaleIn(tween(450), 0.96f)) togetherWith fadeOut(tween(450)) }, label = "cover") { id ->
                        CoverFill(songs(id), 720, Modifier.size(lado).graphicsLayer { rotationZ = giro.value }, forma, previa = 44.dp)
                    }
                    // Una portada negra sobre el fondo negro no tendría borde: esta línea la separa sin llamar la atención.
                    if (!conColor && aspecto == null) Box(Modifier.matchParentSize().border(1.dp, Fuerte.copy(alpha = 0.09f), forma))
                }
                if (conArviko) Row(Modifier.fillMaxWidth().height(ladoArviko + techo).apareceConPortada(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.align(Alignment.Bottom)) {
                        ParticulasMusica(state.isPlaying, latido, Modifier.matchParentSize().graphicsLayer { alpha = 0.7f })
                        MascotTocable(if (sinVoz) MascotMood.Scratching else escenaDeArviko(state.isPlaying, estreno, autoLetra?.let { it.sincronizada && org.arviko.music.data.Letras.seCanta(it.lineas, position) } == true), ladoArviko, Modifier.padding(start = dondeSePara(aspecto, lado.value, 9f).dp))
                    }
                    val linea = autoLetra?.takeIf { it.sincronizada }?.let { l -> org.arviko.music.data.Letras.indiceActual(l.lineas, shown).takeIf { it >= 0 }?.let { l.lineas[it].texto } }.orEmpty()
                    if (sinVoz) GloboSinVoz(Modifier.weight(1f).padding(start = 8.dp, bottom = ladoArviko - suelo + maxOf(techo, 6.dp))) else AnimatedContent(linea, Modifier.weight(1f).padding(start = 8.dp, bottom = ladoArviko - suelo + techo), transitionSpec = { (fadeIn(tween(260)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(160)) }, label = "linea") { l ->
                        Text(l, Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, enabled = l.isNotBlank()) { lyrics = true }, color = if (conColor) Color.White else ArvikoBlueSoft, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp))
                    }
                }
            }
        }
    }
    val titulos: @Composable () -> Unit = {
        Column {
        androidx.compose.animation.AnimatedVisibility(sinVoz && conSitio) { MonedasEnPausa(lados.padding(bottom = 10.dp)) }
        Row(lados.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(song?.id, Modifier.weight(1f), label = "titles", transitionSpec = {
                (fadeIn(tween(360)) + slideInVertically { it / 4 }) togetherWith (fadeOut(tween(180)) + slideOutVertically { -it / 8 })
            }) { id ->
                val playingSong = songs(id)
                Column {
                    Text(playingSong?.title ?: "Nada sonando", if (sinAnimaciones()) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, repeatDelayMillis = 2500, velocity = 28.dp), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(playingSong?.artist.orEmpty(), Modifier.padding(top = 2.dp), color = suave, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (song?.sinGuardar == true) { if (song.fromTelegram) bajar(song) }
            else if (song != null) HeartButton(song.id in favorites, Modifier.offset(x = 12.dp).size(50.dp), 25.dp) { vm.toggleFavorite(song) }
        }
        }
    }
    val onda: @Composable () -> Unit = {
        Column(lados.fillMaxWidth()) {
            WaveSeekBar(
                progress = progress, peaks = peaks, playing = state.isPlaying, conColor = conColor, modifier = Modifier,
                onSeek = { dragging = true; dragValue = it },
                onSeekFinished = { value -> vm.player.seekTo((value * total).toLong()); position = (value * total).toLong(); dragging = false },
            )
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                val estilo = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
                TextoAjustado(formatDuration(shown), estilo, Modifier.weight(1f), suave)
                TextoAjustado(formatDuration(if (total > 1) total else 0), estilo, Modifier.weight(1f), suave, textAlign = TextAlign.End)
            }
        }
    }
    val nombreRepetir = when (state.repeat) { Player.REPEAT_MODE_ONE -> "Repetir: una"; Player.REPEAT_MODE_ALL -> "Repetir: todas"; else -> "Repetir: no" }
    val repetir: @Composable (Modifier) -> Unit = { m ->
        BotonReproductor(if (state.repeat == Player.REPEAT_MODE_ONE) Ico.RepeatOne else Ico.Repeat, nombreRepetir, if (state.repeat != Player.REPEAT_MODE_OFF) ArvikoBlueLight else claro, 22, m) { vm.player.cycleRepeat() }
    }
    val controles: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.padding(horizontal = if (anchoUtil() < 340f) 10.dp else 22.dp).fillMaxWidth()) {
            val angosto = maxWidth < 252.dp
            val justo = maxWidth < 280.dp
            val lado = if (justo) 46.dp else 52.dp
            Row(Modifier.fillMaxWidth().heightIn(min = 74.dp), horizontalArrangement = if (angosto) Arrangement.SpaceEvenly else Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (!angosto) BotonReproductor(Ico.Shuffle, if (state.shuffle) "Mezcla activada" else "Mezcla desactivada", if (state.shuffle) ArvikoBlueLight else claro, 22, Modifier.size(lado)) { vm.player.toggleShuffle() }
                BotonReproductor(Ico.Prev, "Anterior", Fuerte, 27, Modifier.size(lado)) { vm.player.previous() }
                Box(Modifier.size(if (justo) 60.dp else 70.dp), contentAlignment = Alignment.Center) {
                    PlayPauseButton(state.isPlaying, if (justo) 60 else 70, icono = 28) { vm.player.togglePlay() }
                    if (state.cargando) AroDeCarga(if (justo) 70 else 80)
                }
                BotonReproductor(Ico.Next, "Siguiente", Fuerte, 27, Modifier.size(lado)) { vm.player.next() }
                if (!angosto) repetir(Modifier.size(lado))
            }
        }
    }
    val acciones: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.padding(start = if (anchoUtil() < 340f) 18.dp else 30.dp, end = if (anchoUtil() < 340f) 8.dp else 16.dp).fillMaxWidth()) {
            // Los datos del audio a medias no dicen nada; un error sí tiene que poder leerse, así que ese baja a su propia línea.
            val datos = state.error ?: state.audioInfo.ifBlank { "Audio" }
            val estilo = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
            val anchoDatos = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.text.rememberTextMeasurer().measure(datos, estilo, softWrap = false).size.width.toDp() }
            val angosto = maxWidth < 230.dp
            val caben = !angosto && anchoDatos * 0.8f <= maxWidth - 188.dp
            Column {
                if (!caben) Text(datos, Modifier.fillMaxWidth(), color = if (state.error != null) RojoAviso else TextSoft, style = estilo, maxLines = if (state.error != null) 2 else 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (caben) Arrangement.Start else Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (caben) TextoAjustado(datos, estilo, Modifier.weight(1f), if (state.error != null) RojoAviso else TextSoft)
                    val m = if (angosto) Modifier.weight(1f).height(48.dp) else Modifier.size(46.dp, 48.dp)
                    // Sin sitio para la fila completa, repetir baja aquí; la mezcla sigue en el menú de arriba.
                    if (angosto) repetir(m)
                    BotonReproductor(Ico.Equalizer, "Ecualizador", claro, 20, m, onSound)
                    BotonReproductor(Ico.Lyrics, "Letra", if (lyrics) ArvikoBlueLight else claro, 20, m) { lyrics = !lyrics }
                    if (song != null) BotonReproductor(Ico.Share, "Compartir canción", claro, 20, m) { compartiendo = song.id }
                    BotonReproductor(Ico.Queue, "Cola", claro, 20, m, onQueue)
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().apareceConPortada(fondo = true).background(Black)) { if (conColor) FondoDePortada(song, Modifier.fillMaxSize()) else FondoDeApp(SitioDecorado.Reproductor, Modifier.fillMaxSize()) }
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding(), verticalAlignment = Alignment.CenterVertically) {
            portada(Modifier.zIndex(1f).weight(0.8f).fillMaxHeight().padding(start = 20.dp, top = 8.dp, bottom = 16.dp))
            Column(Modifier.weight(1f).fillMaxHeight().apareceConPortada().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                cabecera(); titulos(); onda(); controles(); acciones()
            }
        } else Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.apareceConPortada()) { cabecera() }
            // La portada se queda con lo que sobra: en pantallas bajas o con letra grande encoge ella y no los botones.
            portada(lados.zIndex(1f).fillMaxWidth().weight(1f))
            Column(Modifier.apareceConPortada(sube = 40.dp)) {
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 22.dp else 8.dp))
            titulos()
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 14.dp else 2.dp))
            onda()
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 10.dp else 0.dp))
            controles()
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 20.dp else 0.dp))
            acciones()
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 10.dp else 2.dp))
            }
        }
    }
    if (lyrics && song != null) LyricsPanel(song, conColor, state.isPlaying, { if (state.isPlaying) vm.player.position() else position }, { vm.player.seekTo(it); position = it }, { vm.player.togglePlay() }, onClose = { lyrics = false })
    if (sleeping) SleepDialog(vm) { sleeping = false }
    // Estas hojas se quedan con la canción en la que se abrieron, aunque mientras tanto empiece otra.
    songs(picking)?.let { s -> PlaylistPicker(vm, listOf(s), { picking = null }) { picking = null } }
    songs(editando)?.let { s -> key(s.id) { EditarCancion(s, vm) { editando = null } } }
    songs(compartiendo)?.let { s -> key(s.id) { CompartirCancion(s, autoLetra.takeIf { s.id == song?.id }, if (s.id == song?.id) shown else 0) { compartiendo = null } } }
}

/** Grados del disco del aspecto Vinilo. Solo se lee al dibujar, y en pausa no gasta nada. */
@Composable
private fun rememberGiro(gira: Boolean): State<Float> {
    val quieta = sinAnimaciones()
    val grados = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(gira, quieta) {
        var antes = 0L
        while (gira && !quieta) withFrameNanos { ahora -> if (antes != 0L) grados.floatValue = (grados.floatValue + (ahora - antes) / 1e9f * 40f) % 360f; antes = ahora }
    }
    return grados
}

/** Botón redondo que se hunde un poco al tocarlo. */
@Composable
private fun BotonReproductor(icono: androidx.compose.ui.graphics.vector.ImageVector, nombre: String, color: Color, lado: Int, modifier: Modifier, alTocar: () -> Unit) {
    val dedo = remember { MutableInteractionSource() }
    val hundido by dedo.collectIsPressedAsState()
    val quieta = sinAnimaciones()
    val escala by animateFloatAsState(if (hundido && !quieta) 0.82f else 1f, spring(0.4f, 700f), label = "hundir")
    val tinte by animateColorAsState(color, tween(if (quieta) 0 else 200), label = "tinte")
    IconButton(alTocar, modifier, interactionSource = dedo) { Icon(icono, nombre, tint = tinte, modifier = Modifier.size(lado.dp).graphicsLayer { scaleX = escala; scaleY = escala }) }
}

@Composable
private fun LyricsPanel(song: Song, conColor: Boolean, sonando: Boolean, position: () -> Long, alSaltar: (Long) -> Unit, alReproducir: () -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val claro = if (conColor) TextoBoton else TextSoft
    var intento by remember { mutableIntStateOf(0) }
    val estado by produceState<Any?>("cargando", song.id, intento) {
        value = "cargando"
        value = org.arviko.music.data.Letras.cargar(context, song)
    }
    var pos by remember { mutableLongStateOf(0L) }
    val posicion by androidx.compose.runtime.rememberUpdatedState(position)
    val ajuste = (estado as? org.arviko.music.data.Letra)?.let { rememberAjuste(context, song.id, it) }
    var ajustando by remember { mutableStateOf(false) }
    val panelAbierto = ajustando && !song.sinGuardar && (estado as? org.arviko.music.data.Letra)?.sincronizada == true
    val tumbado = androidx.compose.ui.platform.LocalConfiguration.current.run { screenHeightDp < 520 && screenWidthDp > screenHeightDp }
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    var altoPanel by remember { mutableStateOf(0.dp) }
    LaunchedEffect(ajuste, ajustando) {
        if (ajustando) ajuste?.apuntar(posicion())
        while (true) { pos = posicion(); if (ajustando) ajuste?.va(pos); delay(100); withFrameNanos { } }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        VolumenEnVentana()
        val vista = androidx.compose.ui.platform.LocalView.current
        // Solo mientras suena: con la música en pausa y el teléfono olvidado se gastaría la batería.
        DisposableEffect(sonando) { vista.keepScreenOn = sonando; onDispose { vista.keepScreenOn = false } }
        BarrasDelSistema((androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window)
        Box(Modifier.fillMaxSize().background(Black)) {
        if (conColor) FondoDePortada(song, Modifier.fillMaxSize()) else FondoDeApp(SitioDecorado.Lista, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(start = 24.dp, end = 12.dp, top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = claro, style = MaterialTheme.typography.bodySmall)
                }
                // Sin guardar en el teléfono no hay dónde recordar el ajuste.
                if (!(panelAbierto && tumbado) && !song.sinGuardar && (estado as? org.arviko.music.data.Letra)?.sincronizada == true) Box(Modifier.clip(FormaBoton).clickable(role = androidx.compose.ui.semantics.Role.Button) { ajustando = !ajustando }.heightIn(min = 48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text("Ajustar", Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(Fuerte.copy(alpha = 0.13f)).padding(horizontal = 14.dp, vertical = 8.dp), color = Fuerte, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                if (!(panelAbierto && tumbado)) IconButton(onClose) { Icon(Ico.Close, "Cerrar", tint = Fuerte) }
            }
            when (val e = estado) {
                "cargando" -> Text("Buscando la letra…", color = claro, modifier = Modifier.padding(top = 24.dp))
                org.arviko.music.data.NoHayLetra, org.arviko.music.data.SinRespuestaDeLetras -> Column(Modifier.padding(top = 24.dp)) {
                    Text(
                        if (e == org.arviko.music.data.SinRespuestaDeLetras) "No pude conectar para buscar la letra. Revisa tu internet y prueba otra vez."
                        else if (song.sinGuardar) "No encontré la letra de esta canción."
                        else "No encontré la letra de esta canción. Puedes ponerla tú en «Editar canción».",
                        color = claro,
                    )
                    TextButton({ intento++ }) { Text("Probar otra vez", color = if (conColor) Color.White else ArvikoBlueSoft) }
                }
                is org.arviko.music.data.Letra -> {
                    val lineas = ajuste?.lineas ?: e.lineas
                    val actual by remember(e, ajuste) { androidx.compose.runtime.derivedStateOf { if (e.sincronizada) org.arviko.music.data.Letras.indiceActual(ajuste?.lineas ?: e.lineas, pos) else -1 } }
                    val list = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(actual) { if (actual >= 0) list.animateScrollToItem((actual - 3).coerceAtLeast(0)) }
                    androidx.compose.foundation.lazy.LazyColumn(state = list, contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp + if (panelAbierto && !tumbado) altoPanel else 0.dp), modifier = if (panelAbierto && tumbado) Modifier.fillMaxWidth(0.48f) else Modifier) {
                        items(e.lineas.size) { i ->
                            Text(
                                e.lineas[i].texto.ifBlank { " " }, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp),
                                color = animateColorAsState(if (!e.sincronizada || i == actual) Fuerte else Fuerte.copy(alpha = 0.38f), tween(if (sinAnimaciones()) 0 else 300), label = "linea").value,
                                modifier = Modifier.fillMaxWidth().then(if (e.sincronizada) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Ir a esta parte") { val a = if (panelAbierto && ajuste != null) ajuste.elegir(i) else lineas[i].ms; alSaltar(a); pos = a } else Modifier).padding(end = 12.dp, top = 7.dp, bottom = 7.dp),
                            )
                        }
                    }
                }
            }
        }
        if (panelAbierto && ajuste != null) PanelDeAjuste(
            ajuste, sonando, posicion, alReproducir,
            Modifier.align(if (tumbado) Alignment.CenterEnd else Alignment.BottomCenter).systemBarsPadding().padding(12.dp).then(if (tumbado) Modifier.fillMaxWidth(0.5f) else Modifier.widthIn(max = 560.dp).fillMaxWidth())
                .onSizeChanged { altoPanel = with(densidad) { it.height.toDp() } + 24.dp },
        ) { ajustando = false }
        }
    }
}
