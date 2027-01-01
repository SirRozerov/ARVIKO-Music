package org.arviko.music.ui

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.clip.OidoDeLetra
import org.arviko.music.data.Borradores
import org.arviko.music.data.LetraAMano
import org.arviko.music.data.Letras
import org.arviko.music.data.Song
import org.arviko.music.data.formatDuration
import org.arviko.music.data.sinMarcasDePalabra

internal enum class PasoDeLetra { Abriendo, Seguir, Poner, Sincronizar, Repasar }

// Al salir de la app, Android guarda la letra varias veces en un espacio de medio mega que comparte con todo lo demás: si no cabe, la cierra.
internal const val MAX_LETRAS = 20_000

private val GUARDA_LETRA = Saver<LetraAMano, String>({ it.aJson() }, { LetraAMano.deJson(it) })

internal fun conDecimas(ms: Long): String = formatDuration(ms) + "," + ms % 1000 / 100

/** Ventana entera para poner una letra a mano. [devuelveLaMusica]: quien la abre desde «Compartir» ya se encarga de que lo que sonaba vuelva. */
@Composable
fun PonerLetra(song: Song, devuelveLaMusica: Boolean = true, alCerrar: () -> Unit) {
    Dialog(alCerrar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        VolumenEnVentana()
        BarrasDelSistema((LocalView.current.parent as? DialogWindowProvider)?.window)
        ContenidoPonerLetra(song, devuelveLaMusica, alCerrar)
    }
}

@Composable
internal fun ContenidoPonerLetra(song: Song, devuelveLaMusica: Boolean, alCerrar: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val ambito = rememberCoroutineScope()
    var paso by rememberSaveable { mutableStateOf(PasoDeLetra.Abriendo) }
    var letra by rememberSaveable(stateSaver = GUARDA_LETRA) { mutableStateOf(LetraAMano(emptyList())) }
    var texto by rememberSaveable { mutableStateOf("") }
    var guardadaAntes by rememberSaveable { mutableStateOf("") }
    var terminada by remember { mutableStateOf(false) }
    var lento by rememberSaveable { mutableStateOf(false) }

    val oido = remember(song.id) { OidoDeLetra(context, song.uri) { app.player.olvidarApartada() } }
    val actividad = LocalActivity.current
    DisposableEffect(oido) {
        app.player.alDormir = { oido.pausar() }
        onDispose {
            app.player.alDormir = null
            oido.soltar()
            if (devuelveLaMusica && actividad?.isChangingConfigurations != true) app.player.devolver()
        }
    }
    LifecycleStartEffect(oido) { onStopOrDispose { oido.pausar() } }
    LaunchedEffect(oido, lento) { oido.lento(lento) }
    val vista = LocalView.current
    DisposableEffect(oido.suena) { vista.keepScreenOn = oido.suena; onDispose { vista.keepScreenOn = false } }
    fun sonarDesde(ms: Long?) {
        if (app.player.state.value.isPlaying) app.player.apartar()
        if (ms != null) oido.ir(ms)
        oido.seguir()
    }

    fun actual() = if (paso == PasoDeLetra.Poner) letra.conTexto(texto) else letra
    fun ponerTexto(l: LetraAMano) { letra = l; texto = l.texto; paso = PasoDeLetra.Poner }
    fun aSincronizar(l: LetraAMano) { letra = l; paso = PasoDeLetra.Sincronizar; sonarDesde(l.paraSeguir()) }
    fun aRepasar(l: LetraAMano) { oido.pausar(); letra = l; paso = PasoDeLetra.Repasar }

    LaunchedEffect(oido) { if (paso == PasoDeLetra.Sincronizar) oido.ir(letra.paraSeguir()) }
    val leido by produceState<Pair<LetraAMano?, String>?>(null, song.id) { value = withContext(Dispatchers.IO) { Borradores.leer(context, song.id) to Letras.texto(context, song.id) } }
    LaunchedEffect(leido) {
        val (borrador, guardada) = leido?.takeIf { paso == PasoDeLetra.Abriendo } ?: return@LaunchedEffect
        guardadaAntes = guardada
        when {
            borrador != null && borrador.conMarcas -> { letra = borrador; paso = PasoDeLetra.Seguir }
            borrador != null -> ponerTexto(borrador)
            guardada.isNotBlank() -> LetraAMano.desde(guardada).let { if (it.completa) aRepasar(it) else aSincronizar(it) }
            else -> paso = PasoDeLetra.Poner
        }
    }

    fun apuntar(l: LetraAMano) {
        if (paso == PasoDeLetra.Abriendo || terminada) return
        if (l == LetraAMano.desde(guardadaAntes)) Borradores.borrar(context, song.id) else Borradores.guardar(context, song.id, l)
    }
    LaunchedEffect(letra, texto) { if (paso != PasoDeLetra.Abriendo) { delay(400); val l = actual(); withContext(Dispatchers.IO) { apuntar(l) } } }
    val alIrse by rememberUpdatedState { apuntar(actual()) }
    LifecycleStartEffect(song.id) { onStopOrDispose { alIrse() } }

    fun cerrar() {
        val l = actual()
        if (!l.vacia && l != LetraAMano.desde(guardadaAntes)) Toast.makeText(context, "Guardé lo que llevas. Puedes seguir cuando quieras.", Toast.LENGTH_LONG).show()
        alCerrar()
    }
    fun guardar(queda: String) {
        ambito.launch {
            val bien = withContext(Dispatchers.IO) { runCatching { Letras.guardar(context, song.id, queda) }.isSuccess }
            if (!bien) { Toast.makeText(context, "No pude guardar la letra. Mira si queda espacio en el teléfono.", Toast.LENGTH_LONG).show(); return@launch }
            terminada = true
            withContext(Dispatchers.IO) { Borradores.borrar(context, song.id) }
            Toast.makeText(context, "Letra guardada", Toast.LENGTH_SHORT).show()
            alCerrar()
        }
    }
    fun atras() = when (paso) {
        PasoDeLetra.Sincronizar, PasoDeLetra.Repasar -> { oido.pausar(); ponerTexto(letra) }
        else -> cerrar()
    }
    BackHandler(onBack = ::atras)

    Box(Modifier.fillMaxSize().background(Black)) {
        FondoDeApp(SitioDecorado.Lista, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding(), contentAlignment = Alignment.TopCenter) {
            when (paso) {
                PasoDeLetra.Abriendo -> {}
                PasoDeLetra.Seguir -> SeguirLetra(letra, ::cerrar, { if (letra.completa) aRepasar(letra) else aSincronizar(letra) }) { ponerTexto(LetraAMano(letra.lineas.map { it.copy(ms = null) })) }
                PasoDeLetra.Poner -> EscribirLetra(
                    song, texto, remember(texto, letra) { letra.conTexto(texto) }, ::cerrar, { texto = it.take(MAX_LETRAS) },
                    alPegar = { pegado -> texto = sinMarcasDePalabra(pegado).take(MAX_LETRAS); LetraAMano.desde(texto).let { if (it.completa) aRepasar(it) } },
                    alSeguir = { l -> if (l.completa) aRepasar(l) else aSincronizar(l) }, alGuardar = { guardar(it.texto) },
                )
                PasoDeLetra.Sincronizar -> SincronizarLetra(
                    song, letra, oido, lento, { lento = !lento }, ::cerrar, ::sonarDesde,
                    { ms -> letra.marcar(ms).let { if (it.completa) aRepasar(it) else letra = it } },
                    { letra.deshacer()?.let { (l, a) -> letra = l; sonarDesde(a) } },
                )
                PasoDeLetra.Repasar -> RepasarLetra(song, letra, oido, ::atras, ::sonarDesde, { letra = it }) { guardar(letra.lrc()) }
            }
        }
    }
}

@Composable
private fun CabeceraDeLetra(titulo: String, icono: ImageVector, dicho: String, alTocar: () -> Unit, final: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(alTocar, Modifier.size(48.dp)) { Icon(icono, dicho, tint = Fuerte, modifier = Modifier.size(20.dp)) }
        TextoQueCabe(titulo, MaterialTheme.typography.titleMedium, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, color = TextMain)
        final()
    }
}

@Composable
private fun PildoraDeTexto(texto: String, lleno: Boolean = false, sePuede: Boolean = true, alTocar: () -> Unit) {
    Box(Modifier.clip(FormaBoton).clickable(sePuede, role = Role.Button, onClick = alTocar).heightIn(min = 48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(texto, Modifier.alpha(if (sePuede) 1f else 0.5f).clip(CircleShape).background(if (lleno) ArvikoBlue else CardHigh).padding(horizontal = 16.dp, vertical = 9.dp), color = if (lleno) SobreBoton else TextoBoton, maxLines = 1, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SeguirLetra(letra: LetraAMano, alCerrar: () -> Unit, alSeguir: () -> Unit, deNuevo: () -> Unit) {
    Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
        CabeceraDeLetra("Poner la letra", Ico.Close, "Cerrar", alCerrar)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(MascotMood.Singing, 112.dp, Modifier.padding(top = 20.dp, bottom = 14.dp))
            Text(if (letra.completa) "Te faltó guardar esta letra" else "Dejaste esta letra a medias", color = TextMain, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            Text("Llevas ${letra.marcadas} de ${plural(letra.cuantas, "línea", "líneas")} a tiempo.", Modifier.padding(top = 6.dp, bottom = 22.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            PrimaryButton("Seguir", modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = alSeguir)
            SecondaryButton("Empezar de nuevo", modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp), onClick = deNuevo)
            Text("Si empiezas de nuevo, el texto se queda y se quitan los tiempos.", Modifier.padding(top = 10.dp, bottom = 16.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EscribirLetra(song: Song, texto: String, letra: LetraAMano, alCerrar: () -> Unit, alEscribir: (String) -> Unit, alPegar: (String) -> Unit, alSeguir: (LetraAMano) -> Unit, alGuardar: (LetraAMano) -> Unit) {
    val context = LocalContext.current
    val foco = LocalFocusManager.current
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var porPegar by rememberSaveable { mutableStateOf<String?>(null) }
    fun pegar() {
        val copiado = runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
        when {
            copiado.isNullOrBlank() -> Toast.makeText(context, "No hay ningún texto copiado", Toast.LENGTH_SHORT).show()
            texto.isBlank() -> alPegar(copiado)
            else -> porPegar = sinMarcasDePalabra(copiado).take(MAX_LETRAS)
        }
    }
    porPegar?.let { nuevo ->
        AlertDialog(
            { porPegar = null }, confirmButton = { TextButton({ porPegar = null; alPegar(nuevo) }) { Text("Cambiarla") } }, dismissButton = { TextButton({ porPegar = null }) { Text("Cancelar") } },
            title = { Text("¿Cambiar la letra?") }, text = { Text("Lo que copiaste ocupará el lugar de la letra que ya hay en el cuadro.") },
        )
    }
    val baja = cabeceraEstorba()
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().then(if (baja && !teclado) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
        CabeceraDeLetra("Poner la letra", Ico.Back, "Volver", alCerrar) { PildoraDeTexto("Pegar") { pegar() } }
        if (!teclado) Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverArt(song, 48.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text(song.title, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(song.artist, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
        val dedo = remember { MutableInteractionSource() }
        val activo by dedo.collectIsFocusedAsState()
        BasicTextField(
            texto, alEscribir,
            Modifier.padding(horizontal = 18.dp, vertical = 6.dp).fillMaxWidth().then(if (baja && !teclado) Modifier.height(220.dp) else Modifier.weight(1f)).semantics { contentDescription = "Letra de la canción" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextMain, lineHeight = 26.sp), cursorBrush = SolidColor(ArvikoBlueLight), interactionSource = dedo,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        ) { dentro ->
            Box(Modifier.fillMaxSize().clip(FormaFila).background(FondoCampo).border(1.5.dp, if (activo) ArvikoBlueLight else Color.Transparent, FormaFila).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (texto.isEmpty()) Text("Pega o escribe aquí la letra", color = TextoVacio, style = MaterialTheme.typography.bodyLarge)
                dentro()
            }
        }
        Row(Modifier.padding(horizontal = 20.dp).heightIn(min = if (teclado) 48.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Una línea por cada frase que se canta", Modifier.weight(1f), color = TextSoft, style = MaterialTheme.typography.bodySmall)
            if (teclado) TextButton({ foco.clearFocus() }) { Text("Listo", color = ArvikoBlueSoft) }
            else Text(plural(letra.cuantas, "línea", "líneas"), Modifier.padding(start = 10.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        if (!teclado) Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp)) {
            val hay = letra.cuantas > 0
            PrimaryButton(if (letra.completa) "Repasar los tiempos" else "Sincronizar", modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).alpha(if (hay) 1f else 0.5f)) { if (hay) alSeguir(letra) }
            SecondaryButton("Guardar sin tiempos", modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp).alpha(if (hay) 1f else 0.5f)) { if (hay) alGuardar(letra) }
        }
    }
}

@Composable
private fun AvanceDeLetra(posicion: () -> Long, totalMs: Long) {
    val riel = Riel; val lleno = ArvikoBlueLight
    val segundo by remember(posicion) { derivedStateOf { posicion() / 1000 * 1000 } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(formatDuration(segundo), color = TextSoft, style = MaterialTheme.typography.labelMedium)
        Canvas(Modifier.padding(horizontal = 10.dp).weight(1f).height(4.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(riel, cornerRadius = r)
            if (totalMs > 0) drawRoundRect(lleno, size = Size(size.width * (posicion().toFloat() / totalMs).coerceIn(0f, 1f), size.height), cornerRadius = r)
        }
        Text(formatDuration(totalMs), color = TextSoft, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun rememberPosicion(oido: OidoDeLetra): State<Long> {
    val pos = remember(oido) { mutableLongStateOf(oido.posicion()) }
    LaunchedEffect(oido, oido.suena) { do { pos.longValue = oido.posicion(); delay(80); withFrameNanos { } } while (oido.suena) }
    return pos
}

/** Cuenta el instante en que baja el dedo. Si la canción está parada, tocarlo la hace seguir y no marca nada. */
@Composable
private fun BotonDeMarcar(oido: OidoDeLetra, linea: String, parada: String, alSeguir: () -> Unit, alMarcar: (Long) -> Unit) {
    var alBajar by remember { mutableLongStateOf(-1L) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ArvikoBlue)
            .pointerInput(oido) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); alBajar = if (oido.suena) oido.posicion() else -1 } }
            .clickable(role = Role.Button) { if (oido.suena) alMarcar(if (alBajar >= 0) alBajar else oido.posicion()) else alSeguir(); alBajar = -1 }
            .heightIn(min = 84.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextoQueCabe(if (oido.suena) "Toca cuando empiece" else parada, MaterialTheme.typography.titleMedium, color = SobreBoton, textAlign = TextAlign.Center)
        if (oido.suena) TextoQueCabe("«$linea»", MaterialTheme.typography.bodyMedium, Modifier.padding(top = 3.dp), color = SobreBoton.copy(alpha = 0.85f), maxLineas = 1, minEscala = if (letraGrande() > 1.15f) 0.7f else 1f)
    }
}

@Composable
private fun Mando(nombre: String, sePuede: Boolean, modifier: Modifier, elegido: Boolean? = null, alTocar: () -> Unit, dentro: @Composable (Color) -> Unit) {
    val color = if (elegido == true) SobreBoton else if (sePuede) TextoBoton else TextSoft.copy(alpha = 0.5f)
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(sePuede, role = Role.Button, onClick = alTocar).semantics { if (elegido != null) toggleableState = androidx.compose.ui.state.ToggleableState(elegido) }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (elegido == true) ArvikoBlue else CardHigh), contentAlignment = Alignment.Center) { dentro(color) }
        TextoQueCabe(nombre, MaterialTheme.typography.labelMedium, Modifier.padding(top = 5.dp), color = if (sePuede) TextSoft else TextSoft.copy(alpha = 0.5f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun SincronizarLetra(song: Song, letra: LetraAMano, oido: OidoDeLetra, lento: Boolean, alLento: () -> Unit, alCerrar: () -> Unit, sonarDesde: (Long?) -> Unit, alMarcar: (Long) -> Unit, alVolver: () -> Unit) {
    val pos = rememberPosicion(oido)
    val toca = letra.siguiente ?: letra.lineas.lastIndex
    val panel: @Composable (Modifier) -> Unit = { m ->
        Column(m.clip(RoundedCornerShape(26.dp)).background(Card).verticalScroll(rememberScrollState()).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (oido.fallo) AvisoRecuadro("Este teléfono no puede hacer sonar esta canción.")
            else BotonDeMarcar(
                oido, letra.lineas.getOrNull(toca)?.texto.orEmpty(), if (oido.acabo) "Seguir desde la última línea" else if (letra.marcadas == 0) "Reproducir la canción" else "Seguir la canción",
                { sonarDesde(if (oido.acabo) letra.paraSeguir() else null) }, alMarcar,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mando("Volver una", letra.hechas.isNotEmpty() && !oido.fallo, Modifier.weight(1f), alTocar = alVolver) { Icon(Ico.Prev, null, tint = it, modifier = Modifier.size(20.dp)) }
                Mando(if (oido.suena) "Pausa" else "Seguir", !oido.fallo, Modifier.weight(1f), alTocar = { if (oido.suena) oido.pausar() else sonarDesde(if (oido.acabo) letra.paraSeguir() else null) }) { Icon(if (oido.suena) Ico.Pause else Ico.Play, null, tint = it, modifier = Modifier.size(20.dp)) }
                Mando("Más lento", !oido.fallo, Modifier.weight(1f), lento, alLento) { TextoAjustado("0,75×", MaterialTheme.typography.labelLarge, Modifier.padding(horizontal = 4.dp).clearAndSetSemantics { }, it) }
            }
        }
    }
    val dosColumnas = LocalConfiguration.current.run { screenHeightDp < 520 && screenWidthDp > screenHeightDp }
    val cabecera: @Composable () -> Unit = {
        CabeceraDeLetra("Sincronizar letra", Ico.Close, "Cerrar", alCerrar) { TextoAjustado("${letra.numero} de ${letra.cuantas}", MaterialTheme.typography.labelLarge, if (dosColumnas) Modifier.widthIn(max = 56.dp) else Modifier, TextSoft) }
        AvanceDeLetra({ pos.value }, song.durationMs)
    }
    if (dosColumnas) Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) { cabecera(); LineasPorMarcar(letra, toca, conHoras = false, Modifier.weight(1f)) }
        panel(Modifier.weight(1f).align(Alignment.CenterVertically).padding(12.dp))
    } else Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        cabecera()
        LineasPorMarcar(letra, toca, conHoras = true, Modifier.weight(1f))
        panel(Modifier.padding(12.dp).heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.62f).dp))
    }
}

// Las medidas van con la lista: parada, la línea de encima acaba a 7 y la primera entera empieza a 21.
private fun Modifier.puntasDesvanecidas() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val h = size.height
    if (h > 60.dp.toPx()) drawRect(Brush.verticalGradient(0f to Color.Transparent, 7.dp.toPx() / h to Color.Transparent, 21.dp.toPx() / h to Color.Black, 1f - 24.dp.toPx() / h to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun LineasPorMarcar(letra: LetraAMano, toca: Int, conHoras: Boolean, modifier: Modifier) {
    val quieta = sinAnimaciones()
    // Donde caben pocos renglones, con dos líneas ya marcadas encima la que toca quedaba fuera de la vista.
    val encima = if (!cabeceraEstorba()) 2 else if (letraGrande() > 1.15f) 0 else 1
    val lista = rememberLazyListState((toca - encima).coerceAtLeast(0))
    LaunchedEffect(toca) { (toca - encima).coerceAtLeast(0).let { if (quieta) lista.scrollToItem(it) else lista.animateScrollToItem(it) } }
    LazyColumn(modifier.fillMaxWidth().puntasDesvanecidas(), lista, contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 40.dp)) {
        items(letra.lineas.size) { i ->
            val l = letra.lineas[i]
            if (l.texto.isBlank()) return@items Spacer(Modifier.height(12.dp))
            val esta = i == toca
            Row(Modifier.fillMaxWidth().padding(vertical = if (esta) 12.dp else 7.dp).semantics { selected = esta }, verticalAlignment = Alignment.CenterVertically) {
                val ms = l.ms
                if (ms != null) Icon(Ico.Check, "Lista", tint = ArvikoBlueSoft, modifier = Modifier.padding(end = 8.dp).size(16.dp))
                TextoQueCabe(
                    l.texto, if (esta) MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                    Modifier.weight(1f), color = if (esta) Fuerte else Fuerte.copy(alpha = if (ms != null || !l.seCanta) 0.45f else 0.6f), maxLineas = Int.MAX_VALUE,
                )
                if (ms != null && conHoras) Text(formatDuration(ms), Modifier.padding(start = 10.dp), color = TextSoft, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun RepasarLetra(song: Song, letra: LetraAMano, oido: OidoDeLetra, alVolver: () -> Unit, sonarDesde: (Long?) -> Unit, alCambiar: (LetraAMano) -> Unit, alGuardar: () -> Unit) {
    val pos = rememberPosicion(oido)
    val visibles = remember(letra) { letra.lineas.indices.filter { letra.lineas[it].ms != null && letra.lineas[it].texto.isNotBlank() } }
    var elegida by rememberSaveable { mutableIntStateOf(-1) }
    var otraVez by rememberSaveable { mutableStateOf(false) }
    val suena by remember(letra) { derivedStateOf { if (!oido.suena) -1 else letra.lineas.indices.lastOrNull { i -> letra.lineas[i].ms?.let { it <= pos.value } == true } ?: -1 } }
    BackHandler(otraVez) { otraVez = false }
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        CabeceraDeLetra("Repasar", Ico.Back, "Volver al texto", alVolver) { PildoraDeTexto("Guardar", lleno = true, alTocar = alGuardar) }
        AvanceDeLetra({ pos.value }, song.durationMs)
        val lista = rememberLazyListState()
        // La última línea se abre por debajo del borde: hay que subirla para que se vean sus botones.
        LaunchedEffect(elegida, otraVez) {
            withFrameNanos { }
            lista.layoutInfo.run { visibleItemsInfo.firstOrNull { it.key == elegida }?.let { it.offset + it.size - viewportEndOffset } }?.takeIf { it > 0 }?.let { lista.scrollBy(it.toFloat()) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), lista, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(visibles.size, { visibles[it] }) { n ->
                val i = visibles[n]; val l = letra.lineas[i]; val ms = l.ms ?: 0; val si = i == elegida
                Column(Modifier.fillMaxWidth().clip(FormaFila).background(if (si) Card else Color.Transparent)) {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Oír esta línea") { elegida = i; otraVez = false; sonarDesde(letra.paraOir(i)) }.semantics { selected = si }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(conDecimas(ms), Modifier.padding(end = 14.dp).widthIn(min = 58.dp), color = ArvikoBlueSoft, style = MaterialTheme.typography.labelLarge)
                        Text(l.texto, Modifier.weight(1f), color = if (i == suena) ArvikoBlueSoft else TextMain, fontWeight = if (i == suena || si) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (si) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Redondo("−", "Esta línea 0,1 segundos antes", ms > 0) { alCambiar(letra.mover(i, -100)) }
                            Text("0,1 s", Modifier.weight(1f), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                            Redondo("+", "Esta línea 0,1 segundos más tarde", true) { alCambiar(letra.mover(i, 100)) }
                        }
                        SecondaryButton("Marcar de nuevo", modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { otraVez = true; sonarDesde(letra.paraOir(i)) }
                    }
                }
            }
        }
        val linea = letra.lineas.getOrNull(elegida)
        if (oido.fallo) AvisoRecuadro("Este teléfono no puede hacer sonar esta canción, pero puedes guardar la letra.", Modifier.padding(12.dp))
        else if (otraVez && linea != null) Column(Modifier.padding(12.dp).clip(RoundedCornerShape(26.dp)).background(Card).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BotonDeMarcar(oido, linea.texto, "Oírla otra vez", { sonarDesde(letra.paraOir(elegida)) }) { alCambiar(letra.marcarDeNuevo(elegida, it)); otraVez = false }
            TextButton({ otraVez = false }, Modifier.heightIn(min = 48.dp)) { Text("Cancelar", color = TextSoft) }
        } else if (!ventanaBaja()) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Mascot(if (oido.suena) MascotMood.Dancing else MascotMood.Headphones, 56.dp)
            Text("Toca una línea para oírla y corregirla.", Modifier.weight(1f).padding(start = 12.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            if (oido.suena) IconButton({ oido.pausar() }, Modifier.size(48.dp)) { Icon(Ico.Pause, "Pausa", tint = Fuerte, modifier = Modifier.size(20.dp)) }
        }
    }
}
