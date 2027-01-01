package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.arviko.music.AudiosDeChat
import org.arviko.music.CanalDeArtista
import org.arviko.music.TelegramViewModel
import org.arviko.music.acerca.Artista
import org.arviko.music.acerca.ArtistasRecomendados
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.arviko.music.player.CacheDeMuestras
import org.arviko.music.player.NO_DISPONIBLE_AHORA
import org.arviko.music.telegram.ClaveAudio
import org.arviko.music.telegram.Conexion
import org.arviko.music.telegram.claveDe
import org.arviko.music.telegram.inicialDe

const val DALES_UNA_OPORTUNIDAD = "Dales una oportunidad, te van a gustar"
const val CONECTA_PARA_OIR_TODO = "Conecta Telegram para oír todas sus canciones"
const val SIN_CONEXION_CON_TELEGRAM = "Sin conexión con Telegram. Cuando vuelva, saldrán sus canciones."
const val SUMA_UNA_VISTA = "Al ver aquí sus canciones o escucharlas, Telegram puede sumar una vista en su canal."

@Composable
private fun rememberFotoDeArtista(a: Artista, lado: Dp): Bitmap? {
    val c = LocalContext.current
    val llegaron by ArtistasRecomendados.fotos.collectAsState()
    val ruta = remember(a, llegaron) { ArtistasRecomendados.archivoDe(c, a)?.takeIf { it.exists() }?.path }
    return rememberFileBitmap(ruta, (lado.value * c.resources.displayMetrics.density).toInt().coerceAtLeast(64), llegaron)
}

@Composable
private fun CaraDeArtista(a: Artista, lado: Dp, modifier: Modifier = Modifier, foto: Bitmap? = rememberFotoDeArtista(a, lado)) {
    Box(modifier.size(lado).clip(CircleShape).background(ArvikoBlue), contentAlignment = Alignment.Center) {
        if (foto != null) Image(foto.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(inicialDe(a.nombre), color = SobreBoton, fontWeight = FontWeight.Bold, style = when { lado > 90.dp -> MaterialTheme.typography.headlineLarge; lado > 40.dp -> MaterialTheme.typography.titleMedium; else -> MaterialTheme.typography.labelMedium })
    }
}

/** En Inicio, encima de Mezclar, Reproducir y Videos. Sin artistas en la lista no ocupa nada. */
@Composable
fun FilaDeArtistas(alTocar: () -> Unit) {
    val lista by ArtistasRecomendados.lista.collectAsState()
    if (lista.isEmpty()) return
    val caras = remember(lista) { ArtistasRecomendados.delDia(lista, java.time.LocalDate.now().toEpochDay()).take(3) }
    Row(
        Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 4.dp).fillMaxWidth().clip(FormaCaja).background(Card).pulsable()
            .clickable(role = Role.Button, onClick = alTocar).heightIn(min = 50.dp).padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (anchoUtil() >= 240f) Row(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy((-11).dp)) { caras.forEach { CaraDeArtista(it, 31.dp, Modifier.border(2.dp, Card, CircleShape)) } }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            TextoQueCabe("Artistas recomendados", MaterialTheme.typography.titleSmall)
            TextoQueCabe("Conócelos y entra a sus canales", MaterialTheme.typography.bodySmall, color = TextSoft)
        }
        Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun ArtistasScreen(alAbrir: (Artista) -> Unit, onBack: () -> Unit) {
    val lista by ArtistasRecomendados.lista.collectAsState()
    Column {
        BackHeader("Artistas recomendados", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "arviko") {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MascotTocable(MascotMood.Greeting, 84.dp)
                    Text(if (lista.isEmpty()) "Ahora no hay artistas aquí. Vuelve otro día." else DALES_UNA_OPORTUNIDAD, Modifier.padding(start = 12.dp).weight(1f, fill = false).clip(FormaCaja).background(CardHigh).padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(lista, key = { it.nombre }, contentType = { "artista" }) { a ->
                Row(
                    Modifier.fillMaxWidth().clip(FormaCaja).background(Card).pulsable().clickable(role = Role.Button) { alAbrir(a) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CaraDeArtista(a, 55.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(a.nombre, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (a.descripcion.isNotEmpty()) Text(a.descripcion, color = TextSoft, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun colorDe(foto: Bitmap): Color = Bitmap.createScaledBitmap(foto, 1, 1, true).let { Color(it.getPixel(0, 0)) }

@Composable
fun ArtistaScreen(vm: TelegramViewModel, a: Artista, alConectar: () -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    val conCuenta = remember { vm.hayCuenta }
    val nombreDelCanal = a.canal
    val como = comoSeOye(a, conCuenta)
    LaunchedEffect(nombreDelCanal, como) { if (como == ComoSeOye.Canal) vm.verArtista(nombreDelCanal!!) }
    val visto by vm.canalDeArtista.collectAsState()
    val canal = visto?.takeIf { it.nombre == nombreDelCanal } ?: CanalDeArtista(nombreDelCanal.orEmpty())
    val estado by vm.audios.collectAsState()
    val audios = canal.chat?.let { ch -> estado.takeIf { it.chatId == ch.id } } ?: AudiosDeChat(cargando = como == ComoSeOye.Canal && canal.fallo == null)
    // Sin internet, TDLib no falla: se queda esperando y la rueda giraría sin fin ni explicación.
    val conexion by remember(vm, conCuenta) { vm.conexion() }.collectAsState(null)
    val progreso by vm.progreso.collectAsState()
    val ya by remember(vm, conCuenta) { if (conCuenta) vm.tg.descargadas() else kotlinx.coroutines.flow.flowOf(emptySet()) }.collectAsState(emptySet())
    val anuncio by vm.anuncio.collectAsState()
    val reproductor by vm.reproductor.collectAsState()
    val sonando by produceState<ClaveAudio?>(null, reproductor.currentId, ya) { value = reproductor.currentId?.let { vm.claveDeCancion(it) } }
    val jugador = remember { (c.applicationContext as org.arviko.music.App).player }
    val muestras = remember(a, como) { if (como == ComoSeOye.Muestras) org.arviko.music.data.Muestras.de(c, a) else emptyList() }

    val fotoDelArtista = rememberFotoDeArtista(a, 115.dp)
    val tinte = remember(fotoDelArtista) { fotoDelArtista?.let { Color(org.arviko.music.widget.colorDePortada(it)) } }
    EscuchadorDeMuestras(vm, a, jugador::play) { oir -> EscuchadorDeTodo(vm) { todo -> Escuchador(vm) { escuchar -> Descargador(vm) { pedir ->
        Column(Modifier.drawBehind {
            if (tinte != null) drawRect(Brush.verticalGradient(listOf(tinte.copy(alpha = .55f), tinte.copy(alpha = .22f), Color.Transparent), endY = 520.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 520.dp.toPx()))
        }) {
            BackHeader("", onBack = onBack)
            AvisoBanner(vm)
            val rueda = rememberLazyListState()
            if (como == ComoSeOye.Canal) CuentaVisitas(rueda, audios.audios, { it.mensajeId }, vm::seVieron)
            LazyColumn(state = rueda, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item(key = "quien") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Retrato(a, fotoDelArtista)
                        Text(a.nombre, Modifier.padding(top = 10.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        if (a.descripcion.isNotEmpty()) Text(a.descripcion, Modifier.padding(top = 8.dp).widthIn(max = 460.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        val principal: (@Composable (Modifier) -> Unit)? = when (como) {
                            ComoSeOye.Canal -> { m -> PrimaryButton("Escuchar aquí", Ico.Play, m) { if (audios.audios.isNotEmpty()) todo(audios) else if (canal.fallo != null) vm.verArtista(nombreDelCanal!!) else if (audios.error != null) vm.cargarMasAudios() else vm.reconectar() } }
                            ComoSeOye.Muestras -> { m -> PrimaryButton("Escuchar aquí", Ico.Play, m) { oir(muestras) } }
                            ComoSeOye.YouTube -> { m -> PrimaryButton("Escuchar en YouTube", Ico.Play, m) { abrirEnlace(c, a.youtube!!) } }
                            ComoSeOye.Conectar -> { m -> PrimaryButton("Conectar Telegram", Ico.Avion, m, alConectar) }
                            ComoSeOye.Nada -> null
                        }
                        val unirme: (@Composable (Modifier) -> Unit)? = if (nombreDelCanal == null) null else { m ->
                            if (canal.dentro) SecondaryButton("Ya estás en el canal", Ico.Check, m) {}
                            else SecondaryButton(if (canal.entrando) "Entrando…" else "Unirme al canal", null, m) { if (conCuenta && canal.chat != null) vm.unirmeAlCanal() else abrirEnlace(c, a.telegram!!) }
                        }
                        if (principal != null && unirme != null) DosIguales(Modifier.padding(top = 16.dp), principal, unirme) else (principal ?: unirme)?.invoke(Modifier.padding(top = 16.dp).fillMaxWidth())
                        if (nombreDelCanal != null && !conCuenta && como != ComoSeOye.Conectar) Text(
                            CONECTA_PARA_OIR_TODO, Modifier.padding(top = 6.dp).clip(FormaBoton).clickable(role = Role.Button, onClick = alConectar).heightIn(min = 48.dp).padding(horizontal = 12.dp).wrapContentHeight(),
                            color = ArvikoBlueSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                        )
                        if (como == ComoSeOye.Canal && audios.cargando && audios.audios.isEmpty() && conexion == Conexion.SinConexion)
                            Text(SIN_CONEXION_CON_TELEGRAM, Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        SusEnlaces(a)
                    }
                }
                if (como == ComoSeOye.Muestras) {
                    item(key = "titulo") { Text("Canciones de muestra", Modifier.padding(top = 8.dp, bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
                    items(muestras, key = { it.id }, contentType = { "muestra" }) { s ->
                        val actual = reproductor.currentId == s.id
                        FilaDeMuestra(s.title, a.muestras.firstOrNull { it.url == s.path }?.bytes ?: 0, actual, reproductor.isPlaying) { if (actual) jugador.togglePlay() else oir(listOf(s)) }
                    }
                    reproductor.error?.takeIf { muestras.any { it.id == reproductor.currentId } }?.let { e -> item(key = "error") { FalloDeMuestra(e, a.youtube) { abrirEnlace(c, it) } } }
                }
                if (como == ComoSeOye.Canal) {
                    item(key = "titulo") { Text("Sus canciones", Modifier.padding(top = 8.dp, bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
                    anuncio?.takeIf { it.chatId == canal.chat?.id }?.let { n -> item(key = "anuncio") { FilaAnuncio(n, { vm.anuncioVisto(n) }) { vm.anuncioAbierto(n) } } }
                    items(audios.audios, key = { it.mensajeId }, contentType = { "audio" }) { s ->
                        val clave = claveDe(s)
                        FilaAudio(
                            s, clave in ya, false, progreso[clave], {}, { vm.cancelar(clave) }, { vm.descartarFallo(clave) },
                            eligiendo = false, actual = clave == sonando, sonando = reproductor.isPlaying, onEscuchar = { escuchar(s, clave in ya) }, onBajar = { pedir(listOf(s)) }, sePuedenVarias = false,
                        )
                    }
                    item(key = "mas") {
                        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fallo = canal.fallo ?: audios.error?.texto
                            when {
                                fallo != null -> { Text(fallo, color = TextSoft, textAlign = TextAlign.Center); SecondaryButton("Probar otra vez") { if (canal.fallo != null) vm.verArtista(nombreDelCanal!!) else vm.cargarMasAudios() } }
                                audios.cargando -> CircularProgressIndicator(color = ArvikoBlueLight)
                                !audios.terminado -> SecondaryButton("Cargar más", modifier = Modifier.fillMaxWidth()) { vm.cargarMasAudios() }
                                audios.audios.isEmpty() -> Text("No encontré canciones en su canal.", color = TextSoft)
                            }
                        }
                    }
                }
                if (como == ComoSeOye.Canal) item(key = "vistas") { Text(SUMA_UNA_VISTA, Modifier.fillMaxWidth().padding(vertical = 10.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall) }
            }
        }
    } } } }
}

/** De dónde sale la música del artista. Es el único sitio que hay que cambiar si se decide otra cosa. */
internal enum class ComoSeOye { Canal, Muestras, YouTube, Conectar, Nada }
internal fun comoSeOye(a: Artista, conCuenta: Boolean) = when {
    conCuenta && a.canal != null -> ComoSeOye.Canal
    a.muestras.isNotEmpty() -> ComoSeOye.Muestras
    a.youtube != null -> ComoSeOye.YouTube
    a.canal != null -> ComoSeOye.Conectar
    else -> ComoSeOye.Nada
}

internal fun pesoDeMuestra(bytes: Long): String = if (bytes <= 0) "" else "%.1f MB".format(java.util.Locale.ROOT, bytes / 1_000_000.0).replace('.', ',')

@Composable
private fun FilaDeMuestra(titulo: String, bytes: Long, actual: Boolean, sonando: Boolean, alTocar: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(FormaCaja).background(Card).pulsable().clickable(role = Role.Button, onClick = alTocar).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(if (actual && sonando) Ico.Pause else Ico.Play, if (actual && sonando) "Pausar" else "Escuchar", tint = ArvikoBlueLight, modifier = Modifier.size(20.dp))
    Text(titulo, Modifier.weight(1f).padding(horizontal = 12.dp), color = if (actual) ArvikoBlueSoft else TextMain, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
    Text(pesoDeMuestra(bytes), color = TextSoft, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun FalloDeMuestra(texto: String, youtube: String?, alAbrir: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(texto, color = TextSoft, textAlign = TextAlign.Center)
    if (texto == NO_DISPONIBLE_AHORA && youtube != null) SecondaryButton("Escuchar en YouTube") { alAbrir(youtube) }
}

internal fun hayQueAvisarDeDatos(soloWifi: Boolean, hayWifi: Boolean, aceptados: Boolean, guardada: () -> Boolean) = soloWifi && !hayWifi && !aceptados && !guardada()

@Composable
private fun EscuchadorDeMuestras(vm: TelegramViewModel, a: Artista, tocar: (List<Song>, Int) -> Unit, contenido: @Composable ((List<Song>) -> Unit) -> Unit) {
    val c = LocalContext.current
    var pide by remember { mutableStateOf<List<Song>?>(null) }
    fun bytes(s: Song) = a.muestras.firstOrNull { it.url == s.path }?.bytes ?: 0
    contenido { l ->
        if (hayQueAvisarDeDatos(Settings.descargasSoloWifi.value, vm.tg.hayWifi(), vm.tg.datosParaEscuchar) { l.all { CacheDeMuestras.guardada(c, it.path, bytes(it)) } }) pide = l
        else tocar(l, 0)
    }
    pide?.let { l -> AvisoEscucharConDatos(bytes(l.first()), { pide = null }) { pide = null; vm.tg.datosParaEscuchar = true; tocar(l, 0) } }
}

@Composable
private fun EscuchadorDeTodo(vm: TelegramViewModel, contenido: @Composable ((AudiosDeChat) -> Unit) -> Unit) {
    var pide by remember { mutableStateOf<AudiosDeChat?>(null) }
    contenido { l -> if (vm.tg.datosParaEscuchar || vm.tg.hayWifi()) vm.escucharTodo(l.chatId) else pide = l }
    pide?.let { l -> AvisoEscucharConDatos(l.audios.first().tamanoBytes, { pide = null }) { pide = null; vm.tg.datosParaEscuchar = true; vm.escucharTodo(l.chatId) } }
}

@Composable
private fun Retrato(a: Artista, foto: Bitmap?) {
    val luz = remember(foto) { foto?.let(::colorDe) } ?: ArvikoBlue
    Box(Modifier.fillMaxWidth().height(172.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) { drawCircle(Brush.radialGradient(listOf(luz.copy(alpha = .8f), luz.copy(alpha = .55f), Color.Transparent), radius = 86.dp.toPx()), 86.dp.toPx()) }
        CaraDeArtista(a, 115.dp, Modifier.border(3.dp, Brush.linearGradient(listOf(Color(0xFF1BFBFD), Color(0xFF0A6CFF))), CircleShape).padding(6.dp), foto)
    }
}

/** Dos a la par; con poco ancho o la letra grande, uno debajo del otro. */
@Composable
private fun DosIguales(modifier: Modifier, uno: @Composable (Modifier) -> Unit, otro: @Composable (Modifier) -> Unit) {
    if (anchoUtil() < 330f || LocalDensity.current.fontScale > 1.2f) Column(modifier.fillMaxWidth()) { uno(Modifier.fillMaxWidth()); otro(Modifier.fillMaxWidth()) }
    else Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { uno(Modifier.weight(1f)); otro(Modifier.weight(1f)) }
}

@Composable
private fun SusEnlaces(a: Artista) {
    val c = LocalContext.current
    val enlaces: List<Triple<String, ImageVector, String>> = listOfNotNull(
        a.instagram?.let { Triple("Instagram", Ico.Camara, it) }, a.youtube?.let { Triple("YouTube", Ico.Pantalla, it) }, a.spotify?.let { Triple("Spotify", Ico.Note, it) }, a.telegram?.let { Triple("Telegram", Ico.Avion, it) },
    )
    if (enlaces.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((nombre, icono, url) in enlaces) Column(
            Modifier.weight(1f).clip(FormaCaja).background(Card).pulsable().clickable(role = Role.Button) { abrirEnlace(c, url) }.heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        ) {
            Icon(icono, null, tint = ArvikoBlueLight, modifier = Modifier.size(22.dp))
            TextoQueCabe(nombre, MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}
