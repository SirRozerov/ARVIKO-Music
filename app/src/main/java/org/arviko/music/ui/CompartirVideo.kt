package org.arviko.music.ui

import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.clip.DibujoClip
import org.arviko.music.clip.EnGaleria
import org.arviko.music.clip.EscenaClip
import org.arviko.music.clip.EstadoClip
import org.arviko.music.clip.EstiloClip
import org.arviko.music.clip.FormaClip
import org.arviko.music.clip.MAX_TROZO_MS
import org.arviko.music.clip.MIN_TROZO_MS
import org.arviko.music.clip.OidoDelTrozo
import org.arviko.music.clip.duracionDe
import org.arviko.music.clip.PedidoClip
import org.arviko.music.clip.MAX_TEXTO
import org.arviko.music.clip.TemaClip
import org.arviko.music.clip.letrasDe
import org.arviko.music.clip.textoDelClip
import org.arviko.music.clip.ondaDelTrozo
import org.arviko.music.clip.pesoAproximado
import org.arviko.music.data.Abiertas
import org.arviko.music.data.Letra
import org.arviko.music.data.Letras
import org.arviko.music.data.Linea
import org.arviko.music.data.Monedas
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.arviko.music.data.Waveform
import org.arviko.music.data.formatDuration

/** Dónde empieza el trozo: donde pide la persona, sin salirse por el final de la canción. */
internal fun inicioDelTrozo(pedidoMs: Long, duraMs: Long, cancionMs: Long): Long = pedidoMs.coerceIn(0, (cancionMs - duraMs).coerceAtLeast(0))

/** Una canción más corta que el mínimo va entera. */
internal fun duraDelTrozo(pedidaMs: Long, cancionMs: Long): Long = pedidaMs.coerceIn(MIN_TROZO_MS, MAX_TROZO_MS).coerceAtMost(cancionMs)

internal enum class Agarre { Principio, Centro, Final }

/** Dónde quedan el inicio y la duración al llevar un borde hasta [hastaMs]. El otro borde no se mueve, y se para en 5 segundos, en 60 y en las puntas de la canción. */
internal fun llevarBorde(borde: Agarre, inicioMs: Long, duraMs: Long, hastaMs: Long, cancionMs: Long, maxMs: Long = MAX_TROZO_MS): Pair<Long, Long> {
    val fin = inicioMs + duraMs
    val pedida = if (borde == Agarre.Principio) fin - hastaMs else hastaMs - inicioMs
    val tope = minOf(maxMs, if (borde == Agarre.Principio) fin else cancionMs - inicioMs)
    val dura = ((pedida + 500).floorDiv(1000L) * 1000).coerceIn(minOf(MIN_TROZO_MS, tope), tope)
    return (if (borde == Agarre.Principio) fin - dura else inicioMs) to dura
}

/** Las dos partes duran lo mismo: si el video es más corto, el edit dura lo que el video. */
internal fun duraDelEdit(pedidaMs: Long, cancionMs: Long, videoMs: Long?): Long = duraDelTrozo(pedidaMs, minOf(cancionMs, videoMs ?: cancionMs))

internal fun enSegundos(ms: Long): Int = ((ms + 500) / 1000).toInt()

/** El final sale de la duración que se enseña: cortando cada tiempo por su lado, un trozo de 9 segundos se leía «0:00 a 0:08». */
internal fun deCuandoACuando(inicioMs: Long, duraMs: Long): String = "${formatDuration(inicioMs)} a ${formatDuration(inicioMs / 1000 * 1000 + enSegundos(duraMs) * 1000L)}"

/** El que se puede usar ahora. El preferido no se borra: con otra canción con letra vuelve a salir. */
internal fun estiloPosible(preferido: EstiloClip, conLetra: Boolean) = if (preferido == EstiloClip.Letra && !conLetra) EstiloClip.Reproductor else preferido

/** El trozo elegido y su sonido, igual en «Video» y en «Edit». */
internal class TrozoOido(
    val inicio: Long, val quiere: Boolean, val sePuedeOir: Boolean, val van: () -> Long, val sonandoEn: () -> Long,
    val mover: (Long) -> Unit, val durar: (Long) -> Unit, val estirar: (Long, Long) -> Unit, val alSoltar: () -> Unit, val alternar: () -> Unit, val callar: () -> Unit,
)

@Composable
internal fun rememberTrozoOido(song: Song, lineas: List<Linea>, posicionMs: Long, dura: Long, total: Long): TrozoOido {
    val context = LocalContext.current
    var pedido by rememberSaveable { mutableLongStateOf(-1L) }
    // Sin tocar nada, el trozo empieza en la línea que sonaba al abrir. La canción sigue: si la siguiera, la ventana se movería sola y la muestra no pasaría del principio.
    val alAbrir = rememberSaveable(song.id) { posicionMs }
    val inicio = inicioDelTrozo(if (pedido >= 0) pedido else lineas.getOrNull(Letras.indiceActual(lineas, alAbrir))?.ms ?: alAbrir, dura, total)
    val jugador = remember { (context.applicationContext as App).player }
    var callado by rememberSaveable { mutableStateOf(false) }
    var quiere by remember { mutableStateOf(jugador.state.value.isPlaying || jugador.apartada && !callado) }
    var soltadas by remember { mutableIntStateOf(0) }
    // Al quitar los audífonos o si otra app se queda con el sonido, la música tampoco debe volver sola al cerrar.
    val oido = remember(song.id) { OidoDelTrozo(context, song.uri) { quiere = false; jugador.olvidarApartada() } }
    DisposableEffect(oido) {
        jugador.alDormir = { quiere = false }
        onDispose { jugador.alDormir = null; oido.soltar() }
    }
    LifecycleStartEffect(oido) { onStopOrDispose { quiere = false } }
    SideEffect { oido.durar(dura) }
    var soltadaOida by remember(oido) { mutableIntStateOf(0) }
    LaunchedEffect(oido, inicio, soltadas, quiere) {
        if (!quiere) return@LaunchedEffect oido.pausar()
        if (jugador.state.value.isPlaying) jugador.apartar()
        if (oido.estaEn != inicio || soltadaOida != soltadas) {
            delay(oido.prepararSalto())
            oido.saltar(inicio)
            soltadaOida = soltadas
        }
        oido.seguir()
    }
    if (oido.fallo) LaunchedEffect(oido) { quiere = false; jugador.devolver() }
    val quieta = sinAnimaciones()
    var van by remember(oido, inicio) { mutableLongStateOf(0L) }
    LaunchedEffect(oido, inicio, oido.suena, quieta) {
        var pintado = 0L
        while (oido.suena) {
            oido.paso()
            val ahora = android.os.SystemClock.elapsedRealtime()
            if (!quieta || ahora - pintado >= 500) { van = oido.posicion(); pintado = ahora }
            if (quieta) delay(50) else withFrameNanos { }
        }
    }
    fun oirDesde(ms: Long) { pedido = ms; callado = false; if (!oido.fallo) quiere = true }
    fun mover(ms: Long) = oirDesde(inicioDelTrozo(ms, dura, total))
    fun durar(ms: Long) { pedido = inicio; Settings.setDuraClip(ms) }
    return TrozoOido(
        inicio, quiere, !oido.fallo, { van }, { if (quiere) inicio + van else -1 }, ::mover, ::durar,
        { desde, cuanto -> if (cuanto != dura) Settings.setDuraClip(cuanto); if (desde != inicio) oirDesde(desde) else pedido = desde },
        { soltadas++ }, { callado = quiere; quiere = !quiere }, { quiere = false; oido.pausar() },
    )
}

/** Los videos y los edits se crean con canciones que están en el teléfono y que se sabe cuánto duran. */
@Composable
internal fun ConSuDuracion(song: Song, pestanas: @Composable () -> Unit, editor: @Composable (Song) -> Unit) {
    if (song.sinGuardar && !Abiertas.es(song.id)) return Column(Modifier.padding(horizontal = 18.dp)) {
        pestanas()
        EmptyState(Ico.Download, if (org.arviko.music.data.Muestras.es(song.id)) "Es una canción de muestra. Los videos se crean con las que tienes en el teléfono." else "Esta canción todavía está en Telegram. Descárgala y podrás crear su video.", mood = MascotMood.Searching)
    }
    if (song.durationMs > 0) return editor(song)
    // Un audio abierto desde otra app puede no traer su duración: sin medirla, el trozo sería de 1 segundo.
    val context = LocalContext.current
    val medida by produceState<Long?>(null, song.id) {
        val suena = (context.applicationContext as App).player.state.value
        value = suena.durationMs.takeIf { suena.currentId == song.id && it > 0 } ?: withContext(Dispatchers.IO) { duracionDe(context, song.uri) } ?: 0
    }
    val dura = medida
    if (dura != null && dura > 0) editor(remember(song, dura) { song.copy(durationMs = dura) })
    else Column(Modifier.padding(horizontal = 18.dp)) {
        pestanas()
        if (dura != null) EmptyState(Ico.Video, "No pude saber cuánto dura esta canción, y sin eso no puedo crear su video.", mood = MascotMood.Sad)
    }
}

@Composable
internal fun EditorDeVideo(song: Song, letra: Letra?, posicionMs: Long, fallo: String?, alPonerLetra: () -> Unit, pestanas: @Composable () -> Unit) {
    val context = LocalContext.current
    val taller = remember { (context.applicationContext as App).clips }
    val total = song.durationMs.coerceAtLeast(1_000)
    val lineas = remember(letra) { letra?.takeIf { it.sincronizada }?.lineas.orEmpty() }
    val preferido by Settings.estiloClip.collectAsState()
    val estilo = estiloPosible(preferido, lineas.isNotEmpty())
    val forma by Settings.formaClip.collectAsState()
    val duraPreferida by Settings.duraClip.collectAsState()
    val dura = duraDelTrozo(duraPreferida, total)
    val trozoOido = rememberTrozoOido(song, lineas, posicionMs, dura, total)
    val inicio = trozoOido.inicio
    val aspecto by Monedas.aspecto.collectAsState()
    val tema = remember(aspecto) { TemaClip.deLaApp() }
    val baile = rememberBaile(song)
    val accesorios by Monedas.accesorios.collectAsState()
    val portada by produceState<Pair<Boolean, android.graphics.Bitmap?>>(false to null, song.id, song.coverPath) { value = true to withContext(Dispatchers.IO) { leerPortada(context, song, 720) } }
    val onda by produceState<FloatArray?>(null, song.id) { value = Waveform.load(context, song) }
    var texto by rememberSaveable(song.id) { mutableStateOf("") }
    var ondaTrozo by remember(song.id) { mutableStateOf<FloatArray?>(null) }
    LaunchedEffect(song.id, inicio, dura) {
        delay(250)
        ondaTrozo = withContext(Dispatchers.Default) { runCatching { ondaDelTrozo(context, song.uri, inicio, dura) { isActive } }.getOrNull() }
    }
    fun escena(desde: Long, trozo: FloatArray? = null) = EscenaClip(song.title, song.artist, portada.second, onda, lineas, desde, dura, total, trozo, texto, baile, accesorios)

    // Tumbado, en un teléfono chico o con la letra grande, el botón de oír quedaría fuera de la vista debajo del dibujo.
    val bajita = LocalConfiguration.current.run { screenHeightDp / fontScale } < 600
    var escribiendo by remember { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var huboTeclado by remember { mutableStateOf(false) }
    // Al esconder el teclado con «atrás» el campo sigue elegido: hay que soltarlo para que vuelva el resto del editor.
    LaunchedEffect(teclado) { if (teclado) huboTeclado = true else if (huboTeclado) { huboTeclado = false; foco.clearFocus() } }
    val vista: @Composable () -> Unit = {
        val alto = LocalConfiguration.current.screenHeightDp.let { h -> if (escribiendo) (h - 570).coerceIn(90, 220) else (h - if (lineas.isEmpty()) 530 else 640).coerceIn(130, 280) }.dp
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(alto), contentAlignment = Alignment.Center) {
            val ancho = if (forma == FormaClip.Vertical) alto * 9 / 16 else alto
            VistaDelClip(if (portada.first) escena(inicio, ondaTrozo) else null, estilo, forma, tema, ancho, alto, trozoOido.van)
        }
    }
    val trozo: @Composable () -> Unit = {
        MandosDelTrozo(trozoOido, dura, total)
        VentanaDelTrozo(onda, inicio, dura, total, { trozoOido.van().toFloat() / dura }, trozoOido.alSoltar, trozoOido.estirar, trozoOido.mover)
        if (!trozoOido.sePuedeOir) AvisoRecuadro("Este teléfono no puede hacer sonar esta canción.", Modifier.padding(top = 10.dp))
        DuracionDelTrozo(inicio, dura, total, alDurar = trozoOido.durar)
        if (lineas.isNotEmpty()) LineasDelTrozo(lineas, inicio, dura, trozoOido.sonandoEn, trozoOido.mover)
    }

    Column(Modifier.imePadding().padding(horizontal = 18.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // Con el teclado abierto solo caben el dibujo y el campo: lo demás vuelve al terminar de escribir.
            if (!escribiendo) pestanas()
            if (bajita && !escribiendo) trozo()
            vista()
            if (!bajita && !escribiendo) trozo()
            if (!escribiendo) {
            Text("Estilo", Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
            Estilos(if (portada.first) remember(portada, onda, lineas, dura) { escena(inicioDelTrozo(lineas.getOrNull(lineas.size / 3)?.ms ?: 0, dura, total)) } else null, estilo, lineas.isNotEmpty(), letra != null, alPonerLetra.takeIf { !song.sinGuardar }, tema)
            }
            CampoTexto(
                texto, { texto = textoDelClip(it) }, "Añade un texto (opcional)", Modifier.fillMaxWidth().padding(top = 16.dp).onFocusChanged { escribiendo = it.isFocused },
                teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            val letras = letrasDe(texto)
            Text("$letras de $MAX_TEXTO", Modifier.fillMaxWidth().padding(top = 4.dp).semantics { contentDescription = "$letras letras de $MAX_TEXTO" }, color = if (letras >= MAX_TEXTO) ArvikoBlueSoft else TextSoft, textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
            if (!escribiendo) Opciones("Forma", FormaClip.entries.map { it.nombre }, forma.ordinal) { Settings.setFormaClip(FormaClip.entries[it]) }
            if (fallo != null) AvisoRecuadro(fallo, Modifier.padding(top = 14.dp))
        }
        if (escribiendo) PrimaryButton("Listo", Ico.Check, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) { foco.clearFocus() }
        else Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { TextoQueCabe("Pesará unos ${pesoEnMb(pesoAproximado(forma, dura))}", MaterialTheme.typography.bodySmall, color = TextSoft, textAlign = TextAlign.Center) }
        if (!escribiendo) PrimaryButton("Crear video", Ico.Video, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp).heightIn(min = 50.dp)) {
            if (portada.first) trozoOido.callar()
            if (portada.first) taller.crear(PedidoClip(song, escena(inicio, ondaTrozo), estilo, forma, tema))
        }
    }
}

@Composable
internal fun MandosDelTrozo(t: TrozoOido, dura: Long, total: Long, titulo: String = "Elige el trozo") {
    val inicio = t.inicio
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            TextoQueCabe(titulo, MaterialTheme.typography.titleSmall)
            TextoQueCabe(deCuandoACuando(inicio, dura), MaterialTheme.typography.bodyMedium, color = ArvikoBlueSoft)
        }
        AfinarTrozo("−1 s", "Empezar 1 segundo antes", inicio > 0) { t.mover(inicio - 1000) }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(if (t.sePuedeOir) ArvikoBlue else CardHigh).clickable(t.sePuedeOir, role = Role.Button, onClick = t.alternar),
            contentAlignment = Alignment.Center,
        ) { Icon(if (t.quiere) Ico.Pause else Ico.Play, if (t.quiere) "Pausar el trozo" else "Oír el trozo", tint = if (t.sePuedeOir) SobreBoton else TextSoft, modifier = Modifier.size(20.dp)) }
        AfinarTrozo("+1 s", "Empezar 1 segundo después", inicio < total - dura) { t.mover(inicio + 1000) }
    }
}

internal fun pesoEnMb(bytes: Long): String = (bytes / 1_000_000.0).let { if (it < 9.95) "%.1f MB".format(java.util.Locale.ROOT, it).replace('.', ',').replace(",0", "") else "${Math.round(it)} MB" }

/** La letra para empezar en una línea: la que se está oyendo va resaltada. */
@Composable
internal fun LineasDelTrozo(lineas: List<Linea>, inicio: Long, dura: Long, ahora: () -> Long, alElegir: (Long) -> Unit) {
    val conTexto = remember(lineas) { lineas.filter { it.texto.isNotBlank() } }
    val suena by remember(conTexto) { derivedStateOf { ahora().let { a -> if (a < 0) -1 else conTexto.indexOfLast { it.ms <= a } } } }
    Text("O toca la línea donde quieres que empiece", Modifier.padding(top = 12.dp, bottom = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
    val primera = conTexto.indexOfLast { it.ms <= inicio }.coerceAtLeast(0)
    val lista = rememberLazyListState((primera - 1).coerceAtLeast(0))
    // Sigue a la ventana, no al sonido: moverse sola mientras alguien busca una línea se la quitaría del dedo.
    LaunchedEffect(primera) { if (lista.layoutInfo.visibleItemsInfo.let { v -> v.isNotEmpty() && v.none { it.index == primera } }) lista.scrollToItem((primera - 1).coerceAtLeast(0)) }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 128.dp), lista, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items(conTexto.size) { i ->
            val l = conTexto[i]
            val dentro = l.ms in inicio until inicio + dura
            val esta = i == suena
            Row(
                Modifier.fillMaxWidth().clip(FormaFila).background(if (esta) ArvikoBlue else if (dentro) AzulHondo else Barra).clickable(onClickLabel = "Empezar aquí") { alElegir(l.ms) }
                    .semantics { selected = esta }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l.texto, Modifier.weight(1f), color = if (esta) SobreBoton else if (dentro) ArvikoBlueSoft else TextMain, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text(formatDuration(l.ms), Modifier.padding(start = 10.dp), color = if (esta) SobreBoton else TextSoft, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun DuracionDelTrozo(inicio: Long, dura: Long, total: Long, maxMs: Long = MAX_TROZO_MS, alDurar: (Long) -> Unit) {
    val tope = minOf(maxMs, total - inicio)
    val segundos = enSegundos(dura)
    val fija = minOf(maxMs, total) <= MIN_TROZO_MS
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TextoQueCabe("Duración", MaterialTheme.typography.titleSmall, Modifier.weight(1f))
        AfinarTrozo("−", "1 segundo menos", !fija && dura > MIN_TROZO_MS) { alDurar(((dura - 1) / 1000 * 1000).coerceAtLeast(MIN_TROZO_MS)) }
        TextoAjustado("$segundos s", MaterialTheme.typography.titleMedium, Modifier.width(52.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = plural(segundos, "segundo", "segundos") }, textAlign = TextAlign.Center)
        AfinarTrozo("+", "1 segundo más", !fija && dura < tope) { alDurar(minOf(dura / 1000 * 1000 + 1000, tope)) }
    }
    if (!fija) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in listOf(15, 30, 60).filter { it * 1000L <= minOf(total, maxMs) }) {
            val ms = n * 1000L
            val si = dura == duraDelTrozo(ms, total)
            Box(Modifier.weight(1f).clip(FormaBoton).background(if (si) ArvikoBlue else CardHigh).selectable(si, role = Role.RadioButton) { alDurar(ms) }.heightIn(min = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                TextoAjustado("$n s", MaterialTheme.typography.labelLarge, color = if (si) SobreBoton else TextoBoton)
            }
        }
    }
}

@Composable
private fun AfinarTrozo(texto: String, dicho: String, sePuede: Boolean, alTocar: () -> Unit) {
    Box(
        Modifier.size(52.dp, 48.dp).clip(FormaBoton).background(CardHigh).tocarOMantener(sePuede, alTocar).semantics { contentDescription = dicho }.padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { TextoAjustado(texto, MaterialTheme.typography.labelLarge, Modifier.clearAndSetSemantics { }, color = if (sePuede) TextoBoton else TextSoft.copy(alpha = 0.5f)) }
}

/** Se mueve con el mismo dibujo que tendrá el archivo, a la vez que lo que se oye. */
@Composable
private fun VistaDelClip(escena: EscenaClip?, estilo: EstiloClip, forma: FormaClip, tema: TemaClip, ancho: Dp, alto: Dp, van: () -> Long) {
    val context = LocalContext.current
    val densidad = LocalDensity.current
    val w = with(densidad) { ancho.roundToPx() }; val h = with(densidad) { alto.roundToPx() }
    val clave = escena?.let { listOf(it.inicioMs, it.duraMs, it.portada, it.onda, it.trozo, it.lineas.size, it.texto, it.baile, it.accesorios) }
    var dibujo by remember { mutableStateOf<DibujoClip?>(null) }
    LaunchedEffect(clave, estilo, forma, tema, w) {
        if (escena == null) return@LaunchedEffect
        // Mientras se arrastra la ventana cambia muchas veces por segundo.
        if (dibujo != null) delay(60)
        dibujo = withContext(Dispatchers.Default) { DibujoClip(context, escena, estilo, forma, tema, w, h) }
    }
    Box(Modifier.size(ancho, alto).clip(RoundedCornerShape(16.dp)).background(Card).semantics { contentDescription = "Así se verá el video: ${estilo.nombre}, ${forma.nombre.lowercase()}" }) {
        val d = dibujo
        // Al cambiar de forma, el dibujo anterior tiene otra proporción y se vería estirado un instante.
        if (d != null && d.forma == forma) Canvas(Modifier.fillMaxSize()) { val ahora = van(); drawIntoCanvas { d.pintar(it.nativeCanvas, ahora) } }
    }
}

@Composable
private fun Estilos(escena: EscenaClip?, elegido: EstiloClip, conLetra: Boolean, sinTiempos: Boolean, alPonerLetra: (() -> Unit)?, tema: TemaClip) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EstiloClip.entries.forEach { e ->
            val sePuede = e != EstiloClip.Letra || conLetra
            val mini by produceState<android.graphics.Bitmap?>(null, escena, tema) {
                if (escena != null) value = withContext(Dispatchers.Default) {
                    android.graphics.Bitmap.createBitmap(180, 180, android.graphics.Bitmap.Config.ARGB_8888).also { DibujoClip(context, escena, e, FormaClip.Cuadrado, tema, 180, 180).pintar(android.graphics.Canvas(it), escena.duraMs / 3) }
                }
            }
            val si = e == elegido
            Column(
                Modifier.weight(1f).clip(FormaFila).background(if (si) AzulHondo else Barra).then(if (si) Modifier.border(2.dp, ArvikoBlueLight, FormaFila) else Modifier)
                    .selectable(si, enabled = sePuede, role = Role.RadioButton) { Settings.setEstiloClip(e) }.padding(7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.widthIn(max = 72.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(Card).alpha(if (sePuede) 1f else 0.4f)) {
                    mini?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                }
                TextoQueCabe(e.nombre, MaterialTheme.typography.labelMedium, Modifier.padding(top = 5.dp), color = if (si) ArvikoBlueSoft else if (sePuede) TextMain else TextSoft, textAlign = TextAlign.Center)
                if (!sePuede) {
                    TextoQueCabe(if (sinTiempos) "Falta ponerla a tiempo" else "Sin letra", MaterialTheme.typography.labelSmall, color = TextSoft, textAlign = TextAlign.Center, maxLineas = 3)
                    if (alPonerLetra != null) Box(Modifier.padding(top = 5.dp).fillMaxWidth().clip(FormaBoton).background(ArvikoBlue).clickable(role = Role.Button, onClick = alPonerLetra).heightIn(min = 48.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                        TextoQueCabe(if (sinTiempos) "Sincronizar" else "Ponerla", MaterialTheme.typography.labelMedium, color = SobreBoton, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

// Con toda la canción a la vista un segundo mide un par de puntos: al agarrar un borde se acerca, y el borde se queda bajo el dedo.
private const val A_LA_VISTA_MS = 75_000f

private class Acercada(val borde: Agarre, val desdeMs: Float, val msPorPx: Float)

@Composable
internal fun VentanaDelTrozo(onda: FloatArray?, inicioMs: Long, duraMs: Long, totalMs: Long, van: () -> Float, alSoltar: () -> Unit, alEstirar: (Long, Long) -> Unit, alMover: (Long) -> Unit, que: String = "Trozo de la canción", maxMs: Long = MAX_TROZO_MS, tira: List<ImageBitmap?>? = null) {
    val tope by rememberUpdatedState(maxMs)
    val ventana = AzulHondo; val borde = ArvikoBlueLight; val dentro = ArvikoBlueSoft; val fuera = TenueIcono; val asa = Fuerte
    val inicio by rememberUpdatedState(inicioMs)
    val dura by rememberUpdatedState(duraMs)
    val mover by rememberUpdatedState(alMover)
    val estirar by rememberUpdatedState(alEstirar)
    val soltar by rememberUpdatedState(alSoltar)
    var cerca by remember(totalMs) { mutableStateOf<Acercada?>(null) }
    fun libre() = (totalMs - dura).coerceAtLeast(0)
    // En una mezcla de una hora 5 segundos serían una raya: así siempre queda sitio para agarrar los dos bordes y el centro.
    fun anchoVentana(w: Float, minimo: Float) = (w * dura / totalMs).coerceIn(minOf(minimo, w), w)
    fun izquierda(w: Float, v: Float) = if (libre() == 0L) 0f else (w - v) * inicio / libre()
    Canvas(
        Modifier.fillMaxWidth().height(62.dp).clip(FormaFila).background(Barra)
            .semantics {
                contentDescription = que
                stateDescription = "De ${deCuandoACuando(inicioMs, duraMs)}"
                progressBarRangeInfo = ProgressBarRangeInfo(if (libre() == 0L) 0f else inicioMs.toFloat() / libre(), 0f..1f)
                customActions = listOf(
                    CustomAccessibilityAction("Empezar 1 segundo antes") { mover(inicioMs - 1000); true },
                    CustomAccessibilityAction("Empezar 1 segundo después") { mover(inicioMs + 1000); true },
                )
                setProgress { mover((it.coerceIn(0f, 1f) * libre()).toLong()); true }
            }
            .pointerInput(totalMs) {
                val m = MARGEN_DE_ONDA.toPx()
                detectTapGestures { o ->
                    val w = size.width - 2 * m
                    val v = anchoVentana(w, MINIMO_DE_VENTANA.toPx())
                    if (w > v) mover(((o.x - m - v / 2) / (w - v)).coerceIn(0f, 1f).times(libre()).toLong())
                }
            }
            .pointerInput(totalMs) {
                val m = MARGEN_DE_ONDA.toPx()
                val porDentro = 14.dp.toPx(); val porFuera = 30.dp.toPx()
                awaitEachGesture {
                    val dedo = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width - 2 * m
                    val v = anchoVentana(w, MINIMO_DE_VENTANA.toPx())
                    val x = m + izquierda(w, v)
                    val que = when (dedo.position.x) {
                        in x - porFuera..x + porDentro -> Agarre.Principio
                        in x + v - porDentro..x + v + porFuera -> Agarre.Final
                        else -> Agarre.Centro
                    }.takeIf { minOf(totalMs, tope) > MIN_TROZO_MS } ?: Agarre.Centro
                    var va = 0f
                    val primero = awaitHorizontalTouchSlopOrCancellation(dedo.id) { c, dx -> c.consume(); va = dx } ?: return@awaitEachGesture
                    val msPorPx = minOf(totalMs.toFloat(), A_LA_VISTA_MS) / w
                    val finMs = inicio + dura
                    val salida = if (que == Agarre.Principio) inicio else finMs
                    if (que != Agarre.Centro) cerca = Acercada(que, salida - (if (que == Agarre.Principio) x - m else x + v - m) * msPorPx, msPorPx)
                    val parte = if (libre() == 0L) 0f else inicio.toFloat() / libre()
                    fun llevar() {
                        if (que == Agarre.Centro) { if (w > v) mover(((parte + va / (w - v)).coerceIn(0f, 1f) * libre()).toLong()) }
                        else llevarBorde(que, inicio, dura, salida + (va * msPorPx).toLong(), totalMs, tope).let { (i, d) -> if (i != inicio || d != dura) estirar(i, d) }
                    }
                    try {
                        llevar()
                        horizontalDrag(primero.id) { va += it.positionChange().x; it.consume(); llevar() }
                    } finally {
                        cerca = null
                        soltar()
                    }
                }
            },
    ) {
        val m = MARGEN_DE_ONDA.toPx()
        val w = size.width - 2 * m
        val z = cerca
        val v = if (z != null) dura / z.msPorPx else anchoVentana(w, MINIMO_DE_VENTANA.toPx())
        val x = m + if (z != null) (inicio - z.desdeMs) / z.msPorPx else izquierda(w, v)
        val esquina = CornerRadius(10.dp.toPx())
        if (tira != null) {
            val cada = w / tira.size
            tira.forEachIndexed { i, b ->
                // Al agarrar un borde la ventana se acerca, y la tira con ella.
                val de = totalMs.toFloat() * i / tira.size; val a = totalMs.toFloat() * (i + 1) / tira.size
                val x1 = if (z != null) m + (de - z.desdeMs) / z.msPorPx else m + i * cada; val x2 = if (z != null) m + (a - z.desdeMs) / z.msPorPx else m + (i + 1) * cada
                if (b == null || x2 < 0 || x1 > size.width) return@forEachIndexed
                val corte = minOf(b.width.toFloat(), b.height * (x2 - x1) / size.height).toInt().coerceAtLeast(1)
                val altoCorte = (corte * size.height / (x2 - x1)).toInt().coerceIn(1, b.height)
                drawImage(b, IntOffset((b.width - corte) / 2, (b.height - altoCorte) / 2), IntSize(corte, altoCorte), IntOffset(x1.toInt(), 0), IntSize((x2 - x1).toInt() + 1, size.height.toInt()))
            }
            val velo = Color.Black.copy(alpha = 0.55f)
            drawRect(velo, Offset.Zero, Size(x.coerceAtLeast(0f), size.height)); drawRect(velo, Offset(x + v, 0f), Size((size.width - x - v).coerceAtLeast(0f), size.height))
        } else drawRoundRect(ventana, Offset(x, 0f), Size(v, size.height), esquina)
        val n = if (tira != null) 0 else 60; val paso = w / n.coerceAtLeast(1); val g = paso * 0.5f
        repeat(n) { i ->
            val cx = m + i * paso + (paso - g) / 2
            val ms = if (z != null) z.desdeMs + (cx + g / 2 - m) * z.msPorPx else (i + 0.5f) / n * totalMs
            if (ms < 0 || ms > totalMs) return@repeat
            val nivel = onda?.let { o -> o[(ms / totalMs * o.size).toInt().coerceIn(0, o.size - 1)] } ?: 0.25f
            val h = (size.height - 18.dp.toPx()) * (0.1f + 0.9f * nivel)
            val esta = cx + g / 2 in x..(x + v)
            drawRoundRect(if (esta) dentro else fuera.copy(alpha = 0.55f), Offset(cx, (size.height - h) / 2), Size(g, h), CornerRadius(g / 2))
        }
        val t = 2.dp.toPx()
        drawRoundRect(borde, Offset(x + t / 2, t / 2), Size(v - t, size.height - t), esquina, style = Stroke(t))
        for (ax in listOf(x, x + v - 9.dp.toPx())) {
            drawRoundRect(borde, Offset(ax, 0f), Size(9.dp.toPx(), size.height), CornerRadius(5.dp.toPx()))
            drawRoundRect(ventana, Offset(ax + 3.5f.dp.toPx(), size.height * 0.34f), Size(2.dp.toPx(), size.height * 0.32f), CornerRadius(t))
        }
        val aqui = x + 9.dp.toPx() + (v - 18.dp.toPx()) * van().coerceIn(0f, 1f)
        drawLine(asa, Offset(aqui, t), Offset(aqui, size.height - t), t)
        drawCircle(asa, 4.dp.toPx(), Offset(aqui, 5.dp.toPx()))
    }
}

private val MARGEN_DE_ONDA = 14.dp
private val MINIMO_DE_VENTANA = 72.dp

@Composable
internal fun Opciones(titulo: String, nombres: List<String>, elegida: Int, alElegir: (Int) -> Unit) {
    Text(titulo, Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        nombres.forEachIndexed { i, n ->
            val si = i == elegida
            Box(Modifier.weight(1f).clip(FormaBoton).background(if (si) ArvikoBlue else CardHigh).selectable(si, role = Role.RadioButton) { alElegir(i) }.heightIn(min = 44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                TextoAjustado(n, MaterialTheme.typography.labelLarge, color = if (si) SobreBoton else TextoBoton)
            }
        }
    }
}

@Composable
internal fun CreandoVideo(avance: Float, titulo: String, conVideo: Boolean, muestra: android.graphics.Bitmap?, alCancelar: () -> Unit) {
    val vista = LocalView.current
    // Con la pantalla apagada Android frena la app y el video tardaría mucho más.
    DisposableEffect(Unit) { vista.keepScreenOn = true; onDispose { vista.keepScreenOn = false } }
    val por = (avance * 100).toInt().coerceIn(0, 100)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(titulo, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge)
        val alto = (LocalConfiguration.current.screenHeightDp * 0.34f).dp.coerceIn(120.dp, 340.dp)
        muestra?.let { Image(it.asImageBitmap(), null, Modifier.padding(top = 16.dp).height(alto).aspectRatio(it.width / it.height.toFloat()).clip(RoundedCornerShape(16.dp)).alpha(0.5f)) }
        Mascot(MascotMood.Dancing, 112.dp, Modifier.padding(top = 14.dp, bottom = 16.dp))
        LinearProgressIndicator({ avance.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(0.86f).height(6.dp), color = ArvikoBlueLight, trackColor = Riel, drawStopIndicator = {})
        Text(if (conVideo) "$por %. Con un video tarda más que con una foto. Puedes seguir usando el teléfono." else "$por %. Se hace en tu teléfono, sin internet. Puedes usar otra app mientras tanto.", Modifier.padding(top = 12.dp, bottom = 26.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        SecondaryButton("Cancelar", null, Modifier.fillMaxWidth().padding(bottom = 14.dp).heightIn(min = 50.dp), alCancelar)
    }
}

@Composable
internal fun VideoListo(e: EstadoClip.Listo, alCambiar: () -> Unit) {
    val context = LocalContext.current
    val taller = remember { (context.applicationContext as App).clips }
    val guardar = guardaEnGaleria { taller.guardarEnGaleria { bien -> Toast.makeText(context, if (bien) "Video guardado en tu galería" else "No se pudo guardar el video. Mira si queda espacio.", Toast.LENGTH_LONG).show() } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (e.edit) "Tu edit está listo" else "Tu video está listo", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge)
        val alto = (LocalConfiguration.current.screenHeightDp * 0.46f).dp.coerceIn(170.dp, 460.dp)
        VerClip(e, Modifier.padding(top = 14.dp).heightIn(max = alto).aspectRatio(e.forma.ancho / e.forma.alto.toFloat(), matchHeightConstraintsFirst = true).clip(RoundedCornerShape(16.dp)).background(Color.Black))
        Text("${plural(enSegundos(e.duraMs), "segundo", "segundos")}, ${e.forma.nombre.lowercase()}", Modifier.padding(top = 10.dp, bottom = 12.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
        PrimaryButton("Compartir", Ico.Share, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { taller.seCompartio(); compartirArchivo(context, e.archivo, "video/mp4") }
        SecondaryButton(textoDeGaleria(e.galeria), if (e.galeria == EnGaleria.Si) Ico.Check else Ico.Download, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp), guardar)
        TextButton(alCambiar, Modifier.padding(vertical = 6.dp).heightIn(min = 48.dp)) { Text(if (e.edit) "Cambiar el edit" else "Cambiar el video", color = TextSoft, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun VerClip(e: EstadoClip.Listo, modifier: Modifier) {
    val context = LocalContext.current
    var suena by remember { mutableStateOf(false) }
    val exo = remember(e.archivo) {
        ExoPlayer.Builder(context).setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true).setHandleAudioBecomingNoisy(true).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(e.archivo)))
            addListener(object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { suena = isPlaying } })
            prepare()
        }
    }
    DisposableEffect(exo) { onDispose { exo.release() } }
    androidx.lifecycle.compose.LifecycleStartEffect(exo) { onStopOrDispose { exo.pause() } }
    Box(
        modifier.clickable(onClickLabel = if (suena) "Pausar" else "Ver el video") {
            if (exo.isPlaying) exo.pause()
            else {
                (context.applicationContext as App).player.pause()
                if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
                exo.play()
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView({ TextureView(it) }, Modifier.fillMaxSize(), update = { exo.setVideoTextureView(it) })
        if (!suena) Box(Modifier.size(60.dp).background(Color.Black.copy(alpha = 0.62f), CircleShape), contentAlignment = Alignment.Center) { Icon(Ico.Play, "Ver el video", tint = Color.White, modifier = Modifier.size(24.dp)) }
    }
}
