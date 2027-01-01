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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onVisibilityChanged
import org.arviko.music.data.Baile
import org.arviko.music.data.Bailes
import org.arviko.music.data.DiceDeArtistas
import org.arviko.music.data.baileDeGenero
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
    val duracion = if (seguir) song?.durationMs ?: 0L else state.durationMs
    val quieta = sinAnimaciones()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(state.currentId, state.isPlaying, seguir, duracion, quieta) {
        suspend fun poner(ms: Long) {
            val meta = (ms.toFloat() / duracion.coerceAtLeast(1)).coerceIn(0f, 1f)
            if (quieta || kotlin.math.abs(meta - progress.value) < 0.015f) progress.snapTo(meta) else progress.animateTo(meta, tween(450))
        }
        poner(if (seguir) org.arviko.music.player.UltimaCola(context).posicionMs else vm.player.position())
        // Lo que tarda la barra en avanzar un punto de la pantalla: mirar más a menudo gasta batería y se ve igual.
        val paso = (duracion / 1080).coerceIn(100, 500)
        while (state.isPlaying) { delay(paso); withFrameNanos { }; poner(vm.player.position()) }
    }
    val vibra by org.arviko.music.data.Settings.portadaVibra.collectAsState()
    val latido = rememberLatido(state.isPlaying && vibra)
    PreparaFondo(song)
    val avanzado = ArvikoBlueLight
    val vidrio = cristalActivo()
    val vuelo = LocalVuelo.current
    val forma = RoundedCornerShape(16.dp)
    BoxWithConstraints(modifier) {
        val libre = maxWidth - 190.dp
        val sinAnterior = libre < 90.dp * letraGrande()
        val sinPortada = libre + (if (sinAnterior) 38.dp else 0.dp) < 56.dp * letraGrande()
        Row(
            Modifier.fillMaxWidth().recibePortada(vuelo, avanzado).cristalO(Barra, forma).clip(forma).pulsable().clickable(onClick = onOpen)
                .drawWithContent {
                    drawContent()
                    val alto = 2.dp.toPx()
                    drawRect(avanzado, Offset(0f, size.height - alto), androidx.compose.ui.geometry.Size(size.width * progress.value, alto))
                }
                .heightIn(min = 58.dp).padding(start = 7.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!sinPortada) Box(Modifier.salidaDePortada().graphicsLayer { val k = 1f + 0.04f * latido.value; scaleX = k; scaleY = k; alpha = if (vuelo.volando()) 0f else if (seguir) 0.75f else 1f }) { CoverArt(song, 44.dp, RoundedCornerShape(RADIO_MINI)) }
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

// 0..1 con la fuerza de lo que suena ahora mismo (graves). Se mira unas 30 veces por segundo, y solo mientras suena.
@Composable
fun rememberLatido(sonando: Boolean): State<Float> {
    val quieta = sinAnimaciones()
    val v = remember { mutableFloatStateOf(0f) }
    // Solo se lee dentro de graphicsLayer y del dibujo: cambia sin recomponer la pantalla.
    LaunchedEffect(sonando, quieta) {
        if (!sonando || quieta) { v.floatValue = 0f; return@LaunchedEffect }
        var antes = 0L
        var va = v.floatValue
        while (true) {
            antes = cuadroAlPaso(antes)
            va += (org.arviko.music.player.Pulso.nivel() - va) * 0.5f
            // Un cambio que no mueve ni un punto obligaría a pintar la pantalla para nada.
            if (kotlin.math.abs(va - v.floatValue) > 0.01f) v.floatValue = va
        }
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
            val ahora = cuadroAlPaso(antes)
            val baja = if (antes == 0L) 1f else kotlin.math.exp(-(ahora - antes) / 1e9f * 7f)
            antes = ahora
            val p = org.arviko.music.player.Pulso
            v.value = Offset(maxOf(if (sonando) p.graves() else 0f, v.value.x * baja), maxOf(if (sonando) p.agudos() else 0f, v.value.y * baja))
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
            val n = cuadroAlPaso(antes)
            if (antes != 0L) reloj += (n - antes) / 1e9f * (0.05f + 0.1f * latido.value)
            antes = n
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
    val on = sonando && !sinAnimaciones()
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(on) {
        var antes = 0L
        while (on) { antes = cuadroAlPaso(antes); t = antes / 1_000_000 % 900 / 900f * (2 * PI).toFloat() }
    }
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
    val scale by animateFloatAsState(if (pressed && !quieta) 0.84f else 1f, spring(0.3f, 420f), label = "pressScale")
    val aros = remember { Animatable(2f) }
    var sonaba by remember { mutableStateOf(playing) }
    LaunchedEffect(playing) {
        val empieza = playing && !sonaba
        sonaba = playing
        if (empieza && !quieta && size >= 60) { aros.snapTo(0f); aros.animateTo(1.1f, tween(1100, easing = LinearEasing)) }
    }
    Box(
        Modifier.size(size.dp).drawBehind { arosDeSonido(aros.value) }.graphicsLayer { scaleX = scale; scaleY = scale }.then(if (paleta.aspecto == null) Modifier.clip(CircleShape).azulO(CircleShape) else Modifier.fondoDePlay(paleta))
            .clickable(interactionSource = press, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(playing, Modifier.offset(size.dp * corre.x, size.dp * corre.y), transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)) }, label = "playPause") { p ->
            val gira by transition.animateFloat({ spring(0.6f, 300f) }, label = "gira") { if (it == EnterExitState.PreEnter && !quieta) 90f else 0f }
            Icon(if (p) Ico.Pause else Ico.Play, nombre ?: if (p) "Pausar" else "Reproducir", tint = iconoDePlay(paleta), modifier = Modifier.size(if (paleta.aspecto == org.arviko.music.data.Aspecto.Gatito) (icono * 0.8f).dp else icono.dp).graphicsLayer { rotationZ = gira })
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
private const val LETRA_CRECE = 1.25f
private val NUMEROS = listOf(MascotMood.Congas, MascotMood.Dj, MascotMood.Moonwalk)
private var ultimoNumero: MascotMood? = null
private val DICE = DiceDeArtistas()

/** Qué hace ARVIKO: canta con su micrófono mientras hay voz, lo guarda cuando no, baila si no hay letra y duerme en silencio. */
@Composable
internal fun escenaDeArviko(sonando: Boolean, estreno: Boolean, hayVoz: Boolean, baile: Baile = Baile.Normal): MascotMood {
    var micro by remember { mutableStateOf<MascotMood?>(null) }
    LaunchedEffect(sonando, hayVoz) {
        when {
            !sonando -> micro = null
            hayVoz -> { if (micro == null) { micro = MascotMood.MicOut; delay(DURA_MICROFONO_MS) }; micro = MascotMood.Singing }
            micro != null -> { micro = MascotMood.MicAway; delay(DURA_MICROFONO_MS); micro = null }
        }
    }
    var despierta by remember { mutableStateOf(false) }
    var sonaba by remember { mutableStateOf(sonando) }
    LaunchedEffect(sonando) {
        val empieza = sonando && !sonaba
        sonaba = sonando
        if (empieza) { despierta = true; delay(MascotMood.Jump.duraMs.toLong()) }
        despierta = false
    }
    val libre = sonando && !estreno && micro == null
    var numero by remember { mutableStateOf<MascotMood?>(null) }
    val quieta = sinAnimaciones()
    // Las tumbadoras van con la salsa y los platos con la electrónica; en los demás bailes desentonan.
    val numeros = when (baile) { Baile.Normal -> NUMEROS; Baile.Salsa -> listOf(MascotMood.Congas); Baile.Electronica -> listOf(MascotMood.Dj); else -> emptyList() }
    LaunchedEffect(libre, quieta, baile) {
        numero = null
        if (!libre || quieta || numeros.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(kotlin.random.Random.nextLong(25_000, 50_000))
            withFrameNanos { }
            val n = otraDistinta(numeros, ultimoNumero).also { ultimoNumero = it }
            numero = n
            delay(n.duraMs * 2L)
            numero = null
        }
    }
    return if (!sonando) MascotMood.Sleeping else if (estreno) MascotMood.Headphones else if (despierta) MascotMood.Jump else micro ?: numero ?: MascotMood.Dancing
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
internal fun WaveSeekBar(progress: () -> Float, peaks: FloatArray?, playing: Boolean, conColor: Boolean, modifier: Modifier, onSeek: (Float) -> Unit, onSeekFinished: (Float) -> Unit) {
    // Mientras se calcula la onda real se muestra una onda suave que se mueve, para no dejar un hueco.
    val moverOnda = playing && !sinAnimaciones()
    val phase by if (moverOnda && peaks == null) rememberInfiniteTransition(label = "wave").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "phase") else remember { mutableFloatStateOf(0f) }
    val reveal by animateFloatAsState(if (peaks != null) 1f else 0f, tween(600), label = "reveal")
    val last = remember { floatArrayOf(0f) }
    var tocando by remember { mutableStateOf(false) }
    // El gesto nace una sola vez: sin esto se queda con la duración que había al abrir el reproductor, que en una canción de Telegram aún es cero.
    val mover by androidx.compose.runtime.rememberUpdatedState(onSeek)
    val soltar by androidx.compose.runtime.rememberUpdatedState(onSeekFinished)
    val crece by animateFloatAsState(if (tocando) 1.18f else 1f, spring(0.55f, 500f), label = "crece")
    val quieta = sinAnimaciones()
    // 0 dormida y baja, 1 despierta: al sonar crece desde donde va la canción hacia los lados.
    val vida = remember { Animatable(if (playing) 1f else 0f) }
    LaunchedEffect(playing, quieta) { val meta = if (playing) 1f else 0f; if (quieta) vida.snapTo(meta) else vida.animateTo(meta, tween(if (playing) 1000 else 350, easing = LinearEasing)) }
    fun altura(donde: Float): Float { val v = vida.value * 1.7f - kotlin.math.abs(donde - progress()); return (0.35f + 0.65f * suave(rampa(v, 0f, 0.6f))) * (1f + 0.3f * lomo(v, 0f, 0.7f)) }
    val hecha = if (conColor) Color.White else ArvikoBlueLight
    val resto = if (conColor) Color.White.copy(alpha = 0.24f) else Riel
    val paleta = LocalPaleta.current
    val onda = LocalOnda.current
    val pintor = remember { PintorOnda() }
    val lleva by org.arviko.music.data.Monedas.accesoriosALaVista.collectAsState(org.arviko.music.data.Monedas.accesorios.value)
    remember(paleta.aspecto, lleva) { pintor.vestir(trajeDe(paleta.aspecto), lleva) }
    val reloj = rememberRelojDeOnda(onda != null && moverOnda)
    Canvas(
        modifier.fillMaxWidth().height(50.dp).onVisibilityChanged(minFractionVisible = .01f) { reloj.seVe.value = it }
            .semantics {
                contentDescription = "Avance de la canción"
                progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f)
                setProgress { v -> onSeekFinished(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) { detectTapGestures { o -> soltar((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o -> tocando = true; last[0] = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { tocando = false; soltar(last[0]) },
                    onDragCancel = { tocando = false; soltar(last[0]) },
                    onDrag = { change, _ -> last[0] = (change.position.x / size.width).coerceIn(0f, 1f); mover(last[0]) },
                )
            },
    ) {
        val va = progress()
        fun nivelEn(i: Int, cuantas: Int): Float {
            val t = org.arviko.music.data.Waveform.BUCKETS
            val real = peaks?.let { p -> (i * t / cuantas until ((i + 1) * t / cuantas).coerceAtLeast(i * t / cuantas + 1)).maxOf { p[it.coerceAtMost(t - 1)] } } ?: 0f
            val idle = 0.3f + 0.1f * sin(i * 0.45f + phase)
            return (idle + (real - idle) * reveal) * altura((i + 0.5f) / cuantas)
        }
        if (onda != null) {
            pintor.pintar(this, onda, va, reloj.t.floatValue, reloj.luz.floatValue, crece, resto, paleta.claro) { nivelEn((it * 60).toInt().coerceIn(0, 59), 60) }
            return@Canvas
        }
        val propia = barraDeAvance(paleta, va, crece) { i, cuantas -> nivelEn(i, cuantas) }
        if (propia) return@Canvas
        val hueco = 2.5.dp.toPx()
        val n = (size.width / (3.6.dp.toPx() + hueco)).toInt().coerceIn(16, 90)
        val barW = (size.width - hueco * (n - 1)) / n
        val alto = 42.dp.toPx()
        val total = org.arviko.music.data.Waveform.BUCKETS
        for (i in 0 until n) {
            val real = peaks?.let { p -> (i * total / n until ((i + 1) * total / n).coerceAtLeast(i * total / n + 1)).maxOf { p[it.coerceAtMost(total - 1)] } } ?: 0f
            val idle = 0.22f + 0.1f * sin(i * 0.45f + phase) * (if (playing) 1f else 0f)
            val level = ((idle + (real - idle) * reveal) * altura((i + 0.5f) / n)).coerceIn(0f, 1f)
            val h = (alto * (0.1f + 0.9f * level) * crece).coerceAtMost(size.height)
            val x = i * (barW + hueco)
            // La barra por la que va la canción se pinta a medias: así el avance se ve seguido y no a saltos.
            val parte = (va * n - i).coerceIn(0f, 1f)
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
    var lyrics by rememberSaveable { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Long?>(null) }
    var compartiendo by rememberSaveable { mutableStateOf<Long?>(null) }
    var poniendoLetra by rememberSaveable { mutableStateOf<Long?>(null) }
    var vecesPuesta by remember { mutableIntStateOf(0) }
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
    val pase = remember { PaseDePortada(song?.id) }
    val quieta = sinAnimaciones()
    val estadoVivo by androidx.compose.runtime.rememberUpdatedState(state)
    val puestoAntes = remember { intArrayOf(state.puesto) }
    // El orden de la cola puede cambiar sin que cambie la canción: se apunta el último puesto que tuvo.
    SideEffect { if (song?.id == pase.puesta) puestoAntes[0] = state.puesto }
    LaunchedEffect(song?.id, quieta) {
        val lado = pase.tomarPedido() ?: ladoDelPase(puestoAntes[0], state.puesto, state.queueIds.size)
        puestoAntes[0] = state.puesto
        pase.llegar(song?.id, lado, quieta)
    }
    fun alLado(hacia: Int): Long? = estadoVivo.run { (if (hacia < 0) vm.player.laDeAntes() else null) ?: vecina(queueIds, recorrido, puesto, hacia, repeat == Player.REPEAT_MODE_ALL) }
    val fiesta = rememberFiestaDeMonedas()
    var eligiendoBaile by rememberSaveable { mutableStateOf(false) }
    val etiqueta = song?.let { rememberEtiqueta(it) }
    val baile = song?.let { rememberBaile(it) } ?: Baile.Normal
    var dice by remember { mutableStateOf<Dicho?>(null) }
    LaunchedEffect(song?.id, state.isPlaying, etiqueta != null) {
        if (song == null || !state.isPlaying || etiqueta == null) return@LaunchedEffect
        delay(3_000)
        withFrameNanos { }
        dice = DICE.alSonar(song, android.os.SystemClock.elapsedRealtime())?.let { Dicho(it, 3_500) }
            ?: if (baileDeGenero(etiqueta) == Baile.Normal && Bailes.tocaEnsenarElAviso()) Dicho("Mantén presionado a ARVIKO para elegir cómo baila", 6_000) else null
    }
    LaunchedEffect(song?.id, state.isPlaying) { dice = null }
    var amor by remember { mutableIntStateOf(0) }
    var amando by remember { mutableStateOf(false) }
    LaunchedEffect(amor) { if (amor > 0) { amando = true; delay(MascotMood.Love.duraMs.toLong()); amando = false } }
    var pasandoPortada by remember { mutableStateOf(false) }
    val idActual by androidx.compose.runtime.rememberUpdatedState(song?.id)
    val ambito = rememberCoroutineScope()
    var estreno by remember { mutableStateOf(false) }
    LaunchedEffect(song?.id) { if (song != null && state.isPlaying) { estreno = true; delay(1600); estreno = false } }
    val total = (state.durationMs.takeIf { it > 0 } ?: song?.durationMs ?: 0L).coerceAtLeast(1)
    // La última lectura del reproductor pasa unas décimas del final y se veía «1:00» de «0:59».
    val totalVivo by androidx.compose.runtime.rememberUpdatedState(total)
    val shown = remember { androidx.compose.runtime.derivedStateOf { if (dragging) (dragValue * totalVivo).toLong() else position.coerceAtMost(totalVivo) } }
    // Lo que cambia con cada segundo se mira solo donde se pinta; si no, todo el reproductor se rehacía dos o tres veces por segundo.
    val cantando by remember { androidx.compose.runtime.derivedStateOf { autoLetra?.let { it.sincronizada && org.arviko.music.data.Letras.seCanta(it.lineas, position) } == true } }
    val linea by remember { androidx.compose.runtime.derivedStateOf { autoLetra?.takeIf { it.sincronizada }?.let { l -> l.lineas.getOrNull(org.arviko.music.data.Letras.indiceActual(l.lineas, shown.value))?.texto }.orEmpty() } }
    val suave = if (conColor) SobreColor else TextSoft
    val claro = if (conColor) TextoBoton else TextSoft

    val lados = Modifier.padding(horizontal = if (anchoUtil() < 340f) 18.dp else 30.dp)
    val cabecera: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(Ico.Down, "Bajar", tint = Fuerte, modifier = Modifier.size(24.dp)) }
            TextoAjustado(if (sinVoz && !conSitio) "Monedas en pausa: volumen en cero" else if (state.queueIds.isEmpty()) "" else if (song?.sinGuardar == true) (if (song.fromTelegram) "Desde Telegram · sin guardar" else if (org.arviko.music.data.Muestras.es(song.id)) "Canción de muestra" else "Abierta desde otra app") else "${state.puesto + 1} de ${state.queueIds.size}", MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), Modifier.weight(1f).graphicsLayer { alpha = if (fiesta.activa) 0f else 1f }, claro, textAlign = TextAlign.Center)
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
                        opcion(Ico.OjoTachado, "Ocultar canción") { vm.ocultar(listOf(song)) }
                    }
                    if (song != null) opcion(Ico.Note, "Cómo baila ARVIKO") { eligiendoBaile = true }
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
            val conArviko = maxHeight > 190.dp && maxWidth > 170.dp
            val ladoArviko = if (maxHeight > 330.dp) 88.dp else 66.dp
            // El dibujo de ARVIKO trae aire debajo de los pies: la portada sube hasta donde pisa.
            val suelo = if (conArviko) ladoArviko * PIES_DE_ARVIKO else 0.dp
            val sube = if (conArviko) subidaDeLetra(aspecto, 1f) else 0f
            val lado = minOf(maxWidth, (maxHeight - suelo) / (1f + sube))
            val techo = lado * sube
            val escala by animateFloatAsState(if (state.isPlaying || oldPhone) 1f else 0.9f, spring(0.34f, 121f), label = "coverScale")
            val apagada by animateFloatAsState(if (state.isPlaying || oldPhone) 0f else 0.42f, tween(350), label = "apagada")
            val esquina = if (aspecto == null) minOf(20.dp, lado * 0.1f) else 0.dp
            val forma = if (aspecto == null) RoundedCornerShape(esquina) else formaDePortada(aspecto)
            val giro = rememberGiro(aspecto == org.arviko.music.data.Aspecto.Vinilo && state.isPlaying)
            Box(Modifier.width(lado)) {
                Box(Modifier.padding(top = suelo + techo).size(lado).llegadaDePortada().pointerInput(lado) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val hacia = if (pase.x.value < 0) 1 else -1
                            val pasa = kotlin.math.abs(pase.x.value) > 0.22f && alLado(hacia) != null
                            ambito.launch {
                                if (!pasa) { pase.volver(); return@launch }
                                val antes = idActual
                                pasandoPortada = true
                                pase.pedir(hacia)
                                try {
                                    if (hacia > 0) vm.player.next() else vm.player.previous(siempre = true)
                                    // En cuanto llega la canción nueva, el pase sigue desde donde lo dejó el dedo. Si no llega, la portada vuelve.
                                    val llego = kotlinx.coroutines.withTimeoutOrNull(700) { androidx.compose.runtime.snapshotFlow { idActual }.first { it != antes } }
                                    if (llego == null) { pase.tomarPedido(); pase.volver() }
                                } finally { pasandoPortada = false }
                            }
                        },
                        onDragCancel = { ambito.launch { pase.volver() } },
                    ) { c, dx ->
                        c.consume()
                        if (!pasandoPortada) ambito.launch {
                            val x = pase.x.value + dx / size.width
                            val hacia = if (x < 0) 1 else -1
                            val asoma = alLado(hacia)
                            pase.lado = hacia; pase.otra = asoma
                            // Sin canción por ese lado la portada cede poco, como un tope.
                            pase.x.snapTo((if (asoma == null) pase.x.value + dx / size.width * 0.3f else x).coerceIn(-1f, 1f))
                        }
                    }
                }.graphicsLayer {
                    val (grave, agudo) = vibracion.value
                    val k = escala * (0.99f + 0.03f * grave); scaleX = k; scaleY = k
                    rotationZ = agudo * 0.4f * sin(System.nanoTime() / 1e9f * 46f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }) {
                    for (id in if (pase.otra == null || pase.otra == pase.puesta) listOf(pase.puesta) else listOf(pase.puesta, pase.otra)) key(id) {
                    val esPuesta = id == pase.puesta
                    Box(Modifier.matchParentSize().graphicsLayer { comoTarjeta(if (esPuesta) pase.x.value else pase.x.value + pase.lado, esPuesta, quieta) }) {
                    if (conColor && !oldPhone) Box(Modifier.matchParentSize().apareceConPortada().dropShadow(forma, Shadow(radius = 44.dp, color = Color.Black.copy(alpha = 0.5f), offset = DpOffset(0.dp, 18.dp))))
                    Box(Modifier.esquinaDePortada(esquina).marcoDePortada(LocalPaleta.current)) {
                        CoverFill(songs(id), 720, Modifier.size(lado).graphicsLayer { rotationZ = giro.value }, forma, previa = 44.dp)
                    }
                    // Una portada negra sobre el fondo negro no tendría borde: esta línea la separa sin llamar la atención.
                    if (!conColor && aspecto == null) Box(Modifier.matchParentSize().border(1.dp, Fuerte.copy(alpha = 0.09f), forma))
                    Box(Modifier.matchParentSize().clip(forma).drawBehind { if (apagada > 0f) drawRect(Color.Black, alpha = apagada) })
                    }
                    }
                }
                if (conArviko) Row(Modifier.fillMaxWidth().height(ladoArviko + techo).apareceConPortada(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.align(Alignment.Bottom)) {
                        ParticulasMusica(state.isPlaying, latido, Modifier.matchParentSize().graphicsLayer { alpha = 0.7f })
                        MascotTocable(if (sinVoz) MascotMood.Scratching else if (amando) MascotMood.Love else escenaDeArviko(state.isPlaying, estreno, baile == Baile.Normal && cantando, baile), ladoArviko, Modifier.padding(start = dondeSePara(aspecto, lado.value, 9f).dp).paradero(fiesta.arviko),
                            baile = baile, dice = dice, frasesAlTocar = { song?.takeIf { state.isPlaying }?.let(DICE::alTocar).orEmpty() }, alDecir = DICE::dijo, alMantener = song?.let { { eligiendoBaile = true } })
                    }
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
                (if (quieta) fadeIn(tween(360)) + slideInVertically { it / 4 } else androidx.compose.animation.EnterTransition.None) togetherWith (fadeOut(tween(180)) + slideOutVertically { -it / 8 })
            }) { id ->
                val playingSong = songs(id)
                val nueva = remember { transition.currentState == EnterExitState.PreEnter }
                Column {
                    TituloPorLetras(playingSong?.title ?: "Nada sonando", nueva, MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp), if (sinAnimaciones()) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, repeatDelayMillis = 2500, velocity = 28.dp))
                    Text(playingSong?.artist.orEmpty(), Modifier.animateEnterExit(enter = if (quieta) EnterTransition.None else fadeIn(tween(240, delayMillis = 150)), exit = ExitTransition.None).padding(top = 2.dp), color = suave, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (song?.sinGuardar == true) { if (song.fromTelegram) bajar(song) }
            else if (song != null) HeartButton(song.id in favorites, Modifier.offset(x = 12.dp).size(50.dp), 25.dp, fiesta = true) { if (song.id !in favorites) amor++; vm.toggleFavorite(song) }
        }
        }
    }
    val onda: @Composable () -> Unit = {
        Column(lados.fillMaxWidth()) {
            WaveSeekBar(
                progress = { (shown.value.toFloat() / totalVivo).coerceIn(0f, 1f) }, peaks = peaks, playing = state.isPlaying, conColor = conColor, modifier = Modifier,
                onSeek = { dragging = true; dragValue = it },
                onSeekFinished = { value -> vm.player.seekTo((value * total).toLong()); position = (value * total).toLong(); dragging = false },
            )
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                val estilo = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
                Transcurrido(shown, estilo, Modifier.weight(1f), suave)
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
                BotonReproductor(Ico.Prev, "Anterior", Fuerte, 27, Modifier.size(lado)) { pase.pedir(-1); vm.player.previous() }
                Box(Modifier.size(if (justo) 60.dp else 70.dp), contentAlignment = Alignment.Center) {
                    PlayPauseButton(state.isPlaying, if (justo) 60 else 70, icono = 28) { vm.player.togglePlay() }
                    if (state.cargando) AroDeCarga(if (justo) 70 else 80)
                }
                BotonReproductor(Ico.Next, "Siguiente", Fuerte, 27, Modifier.size(lado)) { pase.pedir(1); vm.player.next() }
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
            // Cada fila entra un poco después que la de encima.
            Column {
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 22.dp else 8.dp))
            Box(Modifier.apareceConPortada(sube = 40.dp)) { titulos() }
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 14.dp else 2.dp))
            Box(Modifier.apareceConPortada(sube = 40.dp, orden = 1)) { onda() }
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 10.dp else 0.dp))
            Box(Modifier.apareceConPortada(sube = 40.dp, orden = 2)) { controles() }
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 20.dp else 0.dp))
            Box(Modifier.apareceConPortada(sube = 40.dp, orden = 3)) { acciones() }
            Spacer(Modifier.height(if (this@BoxWithConstraints.maxHeight > 720.dp) 10.dp else 2.dp))
            }
        }
    }
    MonedasGanadas(fiesta)
    if (eligiendoBaile && song != null) HojaDeBailes(song, baileDeGenero(etiqueta)) { eligiendoBaile = false }
    if (lyrics && song != null) LyricsPanel(song, conColor, state.isPlaying, { if (state.isPlaying) vm.player.position() else position }, { vm.player.seekTo(it); position = it }, { vm.player.togglePlay() }, vecesPuesta = vecesPuesta, alPonerla = { poniendoLetra = song.id }, onClose = { lyrics = false })
    if (sleeping) SleepDialog(vm) { sleeping = false }
    songs(poniendoLetra)?.let { s -> key(s.id) { PonerLetra(s) { poniendoLetra = null; vecesPuesta++ } } }
    // Estas hojas se quedan con la canción en la que se abrieron, aunque mientras tanto empiece otra.
    songs(picking)?.let { s -> PlaylistPicker(vm, listOf(s), { picking = null }) { picking = null } }
    songs(editando)?.let { s -> key(s.id) { EditarCancion(s, vm) { editando = null } } }
    songs(compartiendo)?.let { s -> key(s.id) { CompartirCancion(s, autoLetra.takeIf { s.id == song?.id }, if (s.id == song?.id) shown.value else 0, { cerrar -> TiendaDeLetras(vm, cerrar) }) { compartiendo = null } } }
}

@Composable
private fun Transcurrido(ms: State<Long>, estilo: androidx.compose.ui.text.TextStyle, modifier: Modifier, color: Color) {
    val texto by remember(ms) { androidx.compose.runtime.derivedStateOf { formatDuration(ms.value) } }
    TextoAjustado(texto, estilo, modifier, color)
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
private fun SinLetra(sinConexion: Boolean, claro: Color, alPonerla: (() -> Unit)?, otraVez: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(if (sinConexion) MascotMood.Sad else MascotMood.Searching, 120.dp)
        Text(if (sinConexion) "No pude conectar para buscar la letra" else "Esta canción no tiene letra", Modifier.padding(top = 14.dp), color = Fuerte, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        Text(
            (if (sinConexion) "Revisa tu internet y prueba otra vez." else "") + if (alPonerla == null) "" else if (sinConexion) " O ponla tú: pégala o escríbela." else "Pégala o escríbela, y luego la pones a tiempo con la voz.",
            Modifier.padding(top = 6.dp, bottom = 20.dp), color = claro, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        if (alPonerla != null) PrimaryButton("Poner la letra", modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 50.dp), onClick = alPonerla)
        TextButton(otraVez, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("Buscarla otra vez", color = Fuerte) }
    }
}

@Composable
private fun LyricsPanel(song: Song, conColor: Boolean, sonando: Boolean, position: () -> Long, alSaltar: (Long) -> Unit, alReproducir: () -> Unit, vecesPuesta: Int, alPonerla: () -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val claro = if (conColor) TextoBoton else TextSoft
    val quieta = sinAnimaciones()
    var intento by remember { mutableIntStateOf(0) }
    val estado by produceState<Any?>("cargando", song.id, intento, vecesPuesta) {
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
                val conTiempos = (estado as? org.arviko.music.data.Letra)?.sincronizada
                if (!(panelAbierto && tumbado) && !song.sinGuardar && conTiempos != null) Box(Modifier.clip(FormaBoton).clickable(role = androidx.compose.ui.semantics.Role.Button) { if (conTiempos) ajustando = !ajustando else alPonerla() }.heightIn(min = 48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text(if (conTiempos) "Ajustar" else "Sincronizar", Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(Fuerte.copy(alpha = 0.13f)).padding(horizontal = 14.dp, vertical = 8.dp), color = Fuerte, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                if (!(panelAbierto && tumbado)) IconButton(onClose) { Icon(Ico.Close, "Cerrar", tint = Fuerte) }
            }
            when (val e = estado) {
                "cargando" -> Text("Buscando la letra…", color = claro, modifier = Modifier.padding(top = 24.dp))
                org.arviko.music.data.NoHayLetra, org.arviko.music.data.SinRespuestaDeLetras -> SinLetra(e == org.arviko.music.data.SinRespuestaDeLetras, claro, alPonerla.takeIf { !song.sinGuardar }) { intento++ }
                is org.arviko.music.data.Letra -> {
                    val lineas = ajuste?.lineas ?: e.lineas
                    val actual by remember(e, ajuste) { androidx.compose.runtime.derivedStateOf { if (e.sincronizada) org.arviko.music.data.Letras.indiceActual(ajuste?.lineas ?: e.lineas, pos) else -1 } }
                    val cantando by remember(e, ajuste) { androidx.compose.runtime.derivedStateOf { e.sincronizada && org.arviko.music.data.Letras.seCanta(ajuste?.lineas ?: e.lineas, pos) } }
                    val viva = e.sincronizada && !quieta
                    val relleno = remember { mutableFloatStateOf(0f) }
                    LaunchedEffect(actual, lineas, viva, sonando) {
                        val l = lineas.getOrNull(actual)
                        relleno.floatValue = 0f
                        if (!viva || l == null) return@LaunchedEffect
                        val dura = duraLaLinea(l.texto, l.ms, lineas.getOrNull(actual + 1)?.ms)
                        do { withFrameNanos { }; relleno.floatValue = ((posicion() - l.ms).toFloat() / dura).coerceIn(0f, 1f) } while (sonando && relleno.floatValue < 1f)
                    }
                    val list = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(actual) { if (actual >= 0) list.animateScrollToItem((actual - 3).coerceAtLeast(0)) }
                    androidx.compose.foundation.lazy.LazyColumn(state = list, contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp + if (panelAbierto && !tumbado) altoPanel else 0.dp), modifier = (if (panelAbierto && tumbado) Modifier.fillMaxWidth(0.48f) else Modifier).weight(1f)) {
                        items(e.lineas.size, contentType = { "linea" }) { i ->
                            val caja = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
                            val crece = animateFloatAsState(if (viva && i == actual) 1f else 0f, spring(0.62f, 130f), label = "crece")
                            Text(
                                e.lineas[i].texto.ifBlank { " " }, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp),
                                color = animateColorAsState(if (!e.sincronizada || (i == actual && !viva)) Fuerte else Fuerte.copy(alpha = if (i == actual) 0.45f else 0.38f), tween(if (quieta) 0 else 300), label = "linea").value,
                                onTextLayout = { caja[0] = it },
                                modifier = Modifier.fillMaxWidth().then(if (e.sincronizada) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Ir a esta parte") { val a = if (panelAbierto && ajuste != null) ajuste.elegir(i) else lineas[i].ms; alSaltar(a); pos = a } else Modifier).graphicsLayer {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                    val k = 1f + (LETRA_CRECE - 1f) * crece.value; scaleX = k; scaleY = k
                                }.padding(top = if (viva) 10.dp else 7.dp, bottom = if (viva) 10.dp else 7.dp)
                                    // Crece sin volver a repartir las palabras: se le guarda el sitio desde el principio.
                                    .then(if (viva) Modifier.fillMaxWidth(1f / LETRA_CRECE) else Modifier.padding(end = 12.dp))
                                    .then(if (viva && i == actual) Modifier.llenar({ caja[0] }, Fuerte) { relleno.floatValue } else Modifier),
                            )
                        }
                    }
                    // Tiene su propia franja: encima de la letra taparía palabras.
                    if (!panelAbierto && !tumbado && !quieta) Mascot(
                        escenaDeArviko(sonando, false, cantando), 80.dp,
                        Modifier.align(Alignment.End).padding(end = 6.dp, bottom = 6.dp), baile = rememberBaile(song),
                    )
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
