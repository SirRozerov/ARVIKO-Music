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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
import androidx.compose.ui.unit.dp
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
        while (state.isPlaying) { delay(500); position = vm.player.position() }
    }
    val duracion = if (seguir) song?.durationMs ?: 0L else state.durationMs
    val progress by animateFloatAsState((position.toFloat() / duracion.coerceAtLeast(1)).coerceIn(0f, 1f), tween(500, easing = LinearEasing), label = "miniProgress")
    val latido = rememberLatido(state.isPlaying)
    val vidrio = cristalActivo()
    val forma = RoundedCornerShape(16.dp)
    BoxWithConstraints(modifier) {
        val libre = maxWidth - 190.dp
        val sinAnterior = libre < 90.dp * letraGrande()
        val sinPortada = libre + (if (sinAnterior) 38.dp else 0.dp) < 56.dp * letraGrande()
        Row(
            Modifier.fillMaxWidth().cristalO(Barra, forma).clip(forma).pulsable().clickable { if (seguir) alSeguir(0) else onOpen() }
                .drawWithContent {
                    drawContent()
                    val alto = 2.dp.toPx()
                    drawRect(ArvikoBlueLight, Offset(0f, size.height - alto), androidx.compose.ui.geometry.Size(size.width * progress, alto))
                }
                .heightIn(min = 58.dp).padding(start = 7.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!sinPortada) Box(Modifier.graphicsLayer { val k = 1f + 0.04f * latido.value; scaleX = k; scaleY = k; alpha = if (seguir) 0.75f else 1f }) { CoverArt(song, 44.dp, RoundedCornerShape(10.dp)) }
            AnimatedContent(song?.id to seguir, Modifier.weight(1f).padding(start = 11.dp, end = 6.dp), label = "mini", transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(120))
            }) { (id, retoma) ->
                val esta = if (id == song?.id) song else vm.cancion(id)
                Column {
                    Text(esta?.title ?: "Reproduciendo", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp))
                    val fallo = state.error.takeIf { !retoma }
                    Text(
                        if (retoma) "Seguir donde lo dejaste" else fallo ?: esta?.artist.orEmpty(), Modifier.padding(top = 1.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (retoma) ArvikoBlueSoft else if (fallo != null) RojoAviso else if (vidrio) Color(0xFFC3CEE8) else TextSoft, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val tinte = if (vidrio) Color.White else Color(0xFFC9D3EC)
            if (!sinAnterior && song?.sinGuardar == true) bajar(song)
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
    Canvas(Modifier.size(width = 14.dp, height = 12.dp)) {
        val w = size.width / 5
        for (i in 0..2) {
            val level = if (on) 0.35f + 0.65f * (0.5f + 0.5f * sin(t + i * 2.1f)) else if (sonando) 0.7f else 0.35f
            val h = size.height * level
            drawRoundRect(Cyan, Offset(i * 2 * w, size.height - h), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2))
        }
    }
}

@Composable
fun PlayPauseButton(playing: Boolean, size: Int, icono: Int = (size * 0.4f).toInt(), nombre: String? = null, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val quieta = sinAnimaciones()
    val scale by animateFloatAsState(if (pressed && !quieta) 0.88f else 1f, spring(0.42f, 700f), label = "pressScale")
    Box(
        Modifier.size(size.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).azulO(CircleShape)
            .clickable(interactionSource = press, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(playing, transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)) }, label = "playPause") { p ->
            Icon(if (p) Ico.Pause else Ico.Play, nombre ?: if (p) "Pausar" else "Reproducir", tint = Color.White, modifier = Modifier.size(icono.dp))
        }
    }
}

private const val PIES_DE_ARVIKO = 24.6f / 32
private val SobreColor = Color(0xFFC3CEE8)

@Composable
private fun WaveSeekBar(progress: Float, peaks: FloatArray?, playing: Boolean, conColor: Boolean, modifier: Modifier, onSeek: (Float) -> Unit, onSeekFinished: (Float) -> Unit) {
    // Mientras se calcula la onda real se muestra una onda suave que se mueve, para no dejar un hueco.
    val moverOnda = playing && !sinAnimaciones()
    val phase by if (moverOnda && peaks == null) rememberInfiniteTransition(label = "wave").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "phase") else remember { mutableFloatStateOf(0f) }
    val reveal by animateFloatAsState(if (peaks != null) 1f else 0f, tween(600), label = "reveal")
    var width by remember { mutableFloatStateOf(1f) }
    var last by remember { mutableFloatStateOf(progress) }
    var tocando by remember { mutableStateOf(false) }
    val crece by animateFloatAsState(if (tocando) 1.18f else 1f, spring(0.55f, 500f), label = "crece")
    val hecha = if (conColor) Color.White else ArvikoBlueLight
    val resto = if (conColor) Color.White.copy(alpha = 0.24f) else Color(0xFF28303F)
    Canvas(
        modifier.fillMaxWidth().height(50.dp)
            .semantics {
                contentDescription = "Avance de la canción"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                setProgress { v -> onSeekFinished(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) { detectTapGestures { o -> onSeekFinished((o.x / width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { tocando = true },
                    onDragEnd = { tocando = false; onSeekFinished(last) },
                    onDragCancel = { tocando = false; onSeekFinished(last) },
                    onDrag = { change, _ -> last = (change.position.x / width).coerceIn(0f, 1f); onSeek(last) },
                )
            },
    ) {
        width = size.width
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
    val state by vm.player.state.collectAsState()
    val favorites by vm.favoriteIds.collectAsState()
    val todas by vm.songs.collectAsState()
    val songs: (Long?) -> Song? = remember(todas) { { vm.cancion(it) } }
    val song = songs(state.currentId)
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var sleeping by remember { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf(false) }
    var compartiendo by remember { mutableStateOf(false) }
    val oldPhone by org.arviko.music.data.Settings.oldPhone.collectAsState()
    val conColor by org.arviko.music.data.Settings.coloresPortada.collectAsState()
    val lyricsAuto by org.arviko.music.data.Settings.lyricsAuto.collectAsState()
    val lyricsWifi by org.arviko.music.data.Settings.lyricsWifi.collectAsState()
    LaunchedEffect(state.isPlaying, state.currentId) {
        while (true) {
            if (!dragging) position = vm.player.position()
            delay(400)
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
    var estreno by remember { mutableStateOf(false) }
    LaunchedEffect(song?.id) { if (song != null && state.isPlaying) { estreno = true; delay(1600); estreno = false } }
    val total = state.durationMs.coerceAtLeast(1)
    // La última lectura del reproductor pasa unas décimas del final y se veía «1:00» de «0:59».
    val shown = if (dragging) (dragValue * total).toLong() else position.coerceAtMost(total)
    val progress = (shown.toFloat() / total).coerceIn(0f, 1f)
    val suave = if (conColor) SobreColor else TextSoft
    val claro = if (conColor) Color(0xFFDCE5FA) else TextSoft

    val lados = Modifier.padding(horizontal = if (anchoUtil() < 340f) 18.dp else 30.dp)
    val cabecera: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(Ico.Down, "Bajar", tint = Color.White, modifier = Modifier.size(24.dp)) }
            TextoAjustado(if (state.queueIds.isEmpty()) "" else if (song?.sinGuardar == true) "Desde Telegram · sin guardar" else "${state.currentIndex + 1} de ${state.queueIds.size}", MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), Modifier.weight(1f), claro, textAlign = TextAlign.Center)
            Box {
                IconButton({ menu = true }, Modifier.size(48.dp)) { Icon(Ico.MenuDots, "Más", tint = Color.White, modifier = Modifier.size(20.dp)) }
                DropdownMenu(menu, { menu = false }, containerColor = CardHigh, shape = FormaCaja) {
                    @Composable fun opcion(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, alTocar: () -> Unit) =
                        DropdownMenuItem({ Text(texto) }, leadingIcon = { Icon(icono, null, tint = ArvikoBlueSoft, modifier = Modifier.size(20.dp)) }, onClick = { menu = false; alTocar() })
                    opcion(Ico.Shuffle, if (state.shuffle) "Mezcla: activada" else "Mezcla: desactivada") { vm.player.toggleShuffle() }
                    if (song?.sinGuardar != true) opcion(Ico.Plus, "Añadir a una lista") { picking = true }
                    if (song != null && !song.sinGuardar) opcion(Ico.Note, "Editar canción") { editando = true }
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
            val lado = minOf(maxWidth, maxHeight - suelo)
            val escala by animateFloatAsState(if (state.isPlaying || oldPhone) 1f else 0.95f, spring(0.5f, 180f), label = "coverScale")
            val forma = RoundedCornerShape(minOf(20.dp, lado * 0.1f))
            Box(Modifier.width(lado)) {
                Box(Modifier.padding(top = suelo).size(lado).graphicsLayer {
                    val k = escala * (1f + 0.012f * latido.value); scaleX = k; scaleY = k
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }) {
                    if (conColor && !oldPhone) Box(Modifier.matchParentSize().dropShadow(forma, Shadow(radius = 44.dp, color = Color.Black.copy(alpha = 0.5f), offset = DpOffset(0.dp, 18.dp))))
                    AnimatedContent(song?.id, transitionSpec = { (fadeIn(tween(450)) + scaleIn(tween(450), 0.96f)) togetherWith fadeOut(tween(450)) }, label = "cover") { id ->
                        CoverFill(songs(id), 720, Modifier.size(lado), forma)
                    }
                    // Una portada negra sobre el fondo negro no tendría borde: esta línea la separa sin llamar la atención.
                    if (!conColor) Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = 0.09f), forma))
                }
                if (conArviko) Row(Modifier.fillMaxWidth().height(ladoArviko), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        ParticulasMusica(state.isPlaying, latido, Modifier.matchParentSize().graphicsLayer { alpha = 0.7f })
                        MascotTocable(when { estreno -> MascotMood.Headphones; state.isPlaying -> MascotMood.Dancing; else -> MascotMood.Sleeping }, ladoArviko, Modifier.padding(start = 9.dp))
                    }
                    val linea = autoLetra?.takeIf { it.sincronizada }?.let { l -> org.arviko.music.data.Letras.indiceActual(l.lineas, shown).takeIf { it >= 0 }?.let { l.lineas[it].texto } }.orEmpty()
                    AnimatedContent(linea, Modifier.weight(1f).padding(start = 8.dp, bottom = ladoArviko - suelo), transitionSpec = { (fadeIn(tween(260)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(160)) }, label = "linea") { l ->
                        Text(l, Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, enabled = l.isNotBlank()) { lyrics = true }, color = if (conColor) Color.White else ArvikoBlueSoft, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp))
                    }
                }
            }
        }
    }
    val titulos: @Composable () -> Unit = {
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
            if (song?.sinGuardar == true) bajar(song)
            else if (song != null) HeartButton(song.id in favorites, Modifier.offset(x = 12.dp).size(50.dp), 25.dp) { vm.toggleFavorite(song) }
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
                TextoAjustado(formatDuration(state.durationMs), estilo, Modifier.weight(1f), suave, textAlign = TextAlign.End)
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
                BotonReproductor(Ico.Prev, "Anterior", Color.White, 27, Modifier.size(lado)) { vm.player.previous() }
                PlayPauseButton(state.isPlaying, if (justo) 60 else 70, icono = 28) { vm.player.togglePlay() }
                BotonReproductor(Ico.Next, "Siguiente", Color.White, 27, Modifier.size(lado)) { vm.player.next() }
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
                    if (song != null) BotonReproductor(Ico.Share, "Compartir canción", claro, 20, m) { compartiendo = true }
                    BotonReproductor(Ico.Queue, "Cola", claro, 20, m, onQueue)
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Black)) {
        if (conColor) FondoDePortada(song, Modifier.fillMaxSize())
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding(), verticalAlignment = Alignment.CenterVertically) {
            portada(Modifier.weight(0.8f).fillMaxHeight().padding(start = 20.dp, top = 8.dp, bottom = 16.dp))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                cabecera(); titulos(); onda(); controles(); acciones()
            }
        } else Column(Modifier.fillMaxSize().systemBarsPadding()) {
            cabecera()
            // La portada se queda con lo que sobra: en pantallas bajas o con letra grande encoge ella y no los botones.
            portada(lados.fillMaxWidth().weight(1f))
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
    if (lyrics && song != null) LyricsPanel(song, conColor, { position }, { vm.player.seekTo(it); position = it }, onClose = { lyrics = false })
    if (sleeping) SleepDialog(vm) { sleeping = false }
    if (picking && song != null) PlaylistPicker(vm, listOf(song), { picking = false }) { picking = false }
    if (editando && song != null) EditarCancion(song, vm) { editando = false }
    if (compartiendo && song != null) CompartirCancion(song, autoLetra, shown) { compartiendo = false }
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
private fun LyricsPanel(song: Song, conColor: Boolean, position: () -> Long, alSaltar: (Long) -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val claro = if (conColor) Color(0xFFDCE5FA) else TextSoft
    var intento by remember { mutableIntStateOf(0) }
    val estado by produceState<Any?>("cargando", song.id, intento) {
        value = "cargando"
        value = org.arviko.music.data.Letras.cargar(context, song)
    }
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { pos = position(); delay(300) } }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Black)) {
        if (conColor) FondoDePortada(song, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(start = 24.dp, end = 12.dp, top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = claro, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClose) { Icon(Ico.Close, "Cerrar", tint = Color.White) }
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
                    val actual = if (e.sincronizada) org.arviko.music.data.Letras.indiceActual(e.lineas, pos) else -1
                    val list = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(actual) { if (actual >= 0) list.animateScrollToItem((actual - 3).coerceAtLeast(0)) }
                    androidx.compose.foundation.lazy.LazyColumn(state = list, contentPadding = PaddingValues(vertical = 24.dp)) {
                        items(e.lineas.size) { i ->
                            Text(
                                e.lineas[i].texto.ifBlank { " " }, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp),
                                color = animateColorAsState(if (!e.sincronizada || i == actual) Color.White else Color.White.copy(alpha = 0.38f), tween(if (sinAnimaciones()) 0 else 300), label = "linea").value,
                                modifier = Modifier.fillMaxWidth().then(if (e.sincronizada) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Ir a esta parte") { alSaltar(e.lineas[i].ms); pos = e.lineas[i].ms } else Modifier).padding(end = 12.dp, top = 7.dp, bottom = 7.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
