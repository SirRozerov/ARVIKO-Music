package org.arviko.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Scanner
import org.arviko.music.data.Settings

@Composable
fun SettingsScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onSleep: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val hideShort by Settings.hideShort.collectAsState()
    val minSeconds by Settings.minSeconds.collectAsState()
    val oculto by org.arviko.music.data.Ocultos.estado.collectAsState()
    val allSongs by vm.songs.collectAsState()
    var cleared by remember { mutableStateOf<String?>(null) }
    val lyricsAuto by Settings.lyricsAuto.collectAsState()
    val lyricsWifi by Settings.lyricsWifi.collectAsState()
    var showFolders by remember { mutableStateOf(false) }
    val folders by produceState<List<Pair<String, Int>>>(emptyList(), showFolders) { if (showFolders) value = withContext(Dispatchers.IO) { Scanner.folders(context) } }
    val version = remember { versionInstalada(context) }

    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    fun alternar(t: String) { abierta = if (abierta == t) null else t }
    Column {
        BackHeader("Ajustes", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            item { SettingsRow(Ico.Palette, "Apariencia", "Fondo negro u oscuro, color principal, modo cristal y teléfono lento") { onOpen(Dest.Apariencia) } }
            item {
                SeccionPlegable("Biblioteca", Ico.Note, abierta == "Biblioteca", { alternar("Biblioteca") }) {
                    SettingsSwitch(Ico.Clock, "Ocultar audios cortos", "Quita tonos y notificaciones de la biblioteca", hideShort) { Settings.setHideShort(it); vm.refresh() }
                    if (hideShort) Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { s -> Pill("$s s", minSeconds == s) { Settings.setMinSeconds(s); vm.refresh() } }
                    }
                    val sub = if (Build_API_29) (if (oculto.carpetas.todas.isEmpty()) "Se escanean todas" else plural(oculto.carpetas.todas.size, "carpeta oculta", "carpetas ocultas")) else "Solo disponible en Android 10 o más"
                    SettingsRow(Ico.Folder, "Carpetas a escanear", sub) { if (Build_API_29) showFolders = !showFolders }
                    if (showFolders) {
                        if (folders.isEmpty()) Text("Buscando carpetas…", color = TextSoft, modifier = Modifier.padding(start = 16.dp))
                        if (folders.isNotEmpty()) org.arviko.music.data.carpetasParaElegir(folders, oculto.carpetas).forEach { (path, count, tapada, madre) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text(plural(count, "pista", "pistas") + if (madre != null) " · Oculta porque está dentro de «$madre»" else if (path in oculto.carpetas.enteras) " · Oculta con sus subcarpetas" else if (tapada) " · Oculta, pero sus subcarpetas no" else "", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                                }
                                if (madre == null) Interruptor(!tapada, "Incluir $path") { if (it) vm.mostrarCarpeta(path) else vm.ocultarCarpeta(path) }
                            }
                        }
                    }
                    SettingsRow(Ico.OjoTachado, "Ocultos", resumenDeOcultos(oculto)) { onOpen(Dest.Ocultos) }
                    SettingsRow(Ico.Note, "Reindexar biblioteca", "Busca de nuevo las canciones del teléfono") { vm.refresh() }
                    SettingsRow(Ico.Queue, "Buscar canciones repetidas", "Encuentra copias de la misma canción y borra las que sobren") { onOpen(Dest.Repetidas) }
                    SettingsRow(Ico.Queue, "Importar listas de reproducción", "Busca archivos .m3u y listas del sistema en tu teléfono") { onOpen(Dest.Import) }
                    val dir = remember { java.io.File(context.cacheDir, "wave2") }
                    val kb by produceState(0L, cleared) { value = withContext(Dispatchers.IO) { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } / 1024 } }
                    SettingsRow(Ico.Close, "Limpiar caché de ondas", cleared ?: "Ocupa $kb KB; se vuelven a calcular al reproducir") { dir.deleteRecursively(); cleared = "Caché limpia" }
                }
            }
            item {
                SeccionPlegable("Sonido", Ico.Equalizer, abierta == "Sonido", { alternar("Sonido") }) {
                    SettingsRow(Ico.Equalizer, "Ecualizador, volumen parejo y mezcla", "Modos de sonido, igualar canciones y transiciones suaves") { onOpen(Dest.Sound) }
                    val saltaSilencios by Settings.skipSilence.collectAsState()
                    SettingsSwitch(Ico.Next, "Saltar silencios", "Quita los silencios largos, también dentro de la canción", saltaSilencios) { Settings.setSkipSilence(it) }
                    SettingsRow(Ico.Timer, "Temporizador de sueño", "Detener después de unos minutos o pistas") { onSleep() }
                    val auto by Settings.autoAuriculares.collectAsState()
                    SettingsSwitch(Ico.Headphones, "Sonar al conectar audífonos", "Si tienes música en pausa, sigue sola al conectar audífonos de cable o Bluetooth", auto) { Settings.setAutoAuriculares(it) }
                    val largos by Settings.seguirLargos.collectAsState()
                    SettingsSwitch(Ico.Clock, "Seguir los audios largos", "Los de más de 20 minutos siguen por donde los dejaste, aunque hayas puesto otra cosa", largos) { Settings.setSeguirLargos(it) }
                    SettingsSwitch(Ico.Lyrics, "Buscar la letra sola", "Al poner una canción envía su título y artista a LRCLIB. La letra queda guardada en el teléfono", lyricsAuto) { Settings.setLyricsAuto(it) }
                    if (lyricsAuto) SettingsSwitch(Ico.Info, "Solo con Wi-Fi", "No gasta datos del móvil para buscar letras", lyricsWifi) { Settings.setLyricsWifi(it) }
                }
            }
            item { SeccionPlegable("Copia de seguridad", Ico.Folder, abierta == "Copia", { alternar("Copia") }) { CopiaAjustes(vm) } }
            item {
                SeccionPlegable("Descargas y Telegram", Ico.Cloud, abierta == "Descargas", { alternar("Descargas") }) {
                    SettingsRow(Ico.Cloud, "Cuenta y grupos de Telegram", "Conecta tu cuenta y elige los canales y grupos de los que bajas música") { onOpen(Dest.Telegram) }
                    val soloWifi by Settings.descargasSoloWifi.collectAsState()
                    SettingsSwitch(Ico.Download, "Bajar solo con Wi-Fi", "Sin Wi-Fi las descargas esperan. Si las quieres ya, te pregunto antes de gastar datos", soloWifi) { Settings.setDescargasSoloWifi(it) }
                    val tgAuto by Settings.tgAuto.collectAsState()
                    SettingsSwitch(Ico.Clock, "Avisar de canciones nuevas en Telegram", "Al abrir la app revisa tus canales elegidos. Si hay canciones nuevas te avisa; si no, no dice nada", tgAuto) { Settings.setTgAuto(it) }
                    SettingsRow(Ico.Headphones, "Pasar canciones a otro teléfono", "Por Wi-Fi, sin gastar datos y sin internet") { onOpen(Dest.Compartir) }
                }
            }
            item {
                SeccionPlegable("Ayuda", Ico.Info, abierta == "Ayuda", { alternar("Ayuda") }) {
                    val c = LocalContext.current
                    SettingsRow(Ico.Info, "Reportar un fallo o sugerir", "Abre tu correo con el mensaje a la vista; tú decides si lo envías") { reportarPorCorreo(c) }
                    var viendo by remember { mutableStateOf(false) }
                    SettingsRow(Ico.Info, "Privacidad", "Qué guarda ARVIKO Music y a qué se conecta") { viendo = true }
                    if (viendo) AvisoPrivacidad { viendo = false }
                    var terminos by remember { mutableStateOf(false) }
                    SettingsRow(Ico.Info, "Términos", "Condiciones de uso") { terminos = true }
                    if (terminos) AvisoTerminos { terminos = false }
                }
            }
            item {
                SeccionPlegable("Información", Ico.Note, abierta == "Información", { alternar("Información") }) {
                    val ms = allSongs.sumOf { it.durationMs }
                    SettingsRow(Ico.Note, "Tu biblioteca", "${plural(allSongs.size, "pista", "pistas")} · ${org.arviko.music.data.Catalogo.de(allSongs).artistas.size} artistas · ${org.arviko.music.data.Catalogo.de(allSongs).albumes.size} álbumes · ${formatTotal(ms)}") {}
                    SettingsRow(Ico.Palette, "Créditos y licencias", "Iconos, letra y programas libres que usa ARVIKO Music") { onOpen(Dest.Licencias) }
                }
            }
            item {
                SeccionPlegable("Acerca de", Ico.Headphones, abierta == "Acerca", { alternar("Acerca") }) {
                    val auto by Settings.updAuto.collectAsState()
                    val soloWifi by Settings.updWifi.collectAsState()
                    SettingsRow(Ico.Info, "ARVIKO Music", "Versión $version · todo se queda en tu teléfono") {}
                    SettingsSwitch(Ico.Clock, "Buscar al abrir la app", "Y al volver a ella. Mira la web de ARVIKO; no envía datos tuyos", auto) { Settings.setUpdAuto(it) }
                    if (auto) SettingsSwitch(Ico.Info, "Solo con Wi-Fi", "Para no gastar datos del móvil", soloWifi) { Settings.setUpdWifi(it) }
                }
            }
            item { TarjetaActualizar() }
            item { BloqueSiguenos({ abrirEnlace(context, it) }) }
            item { AvisoRecuadro("ARVIKO Music guarda todo en tu teléfono. Solo usa internet si conectas Telegram, buscas letras o miras si hay versión nueva.") }
        }
    }
}

private val Build_API_29 = android.os.Build.VERSION.SDK_INT >= 29

/** Interruptor de 44x26 del diseño, más pequeño que el de Material pero con la misma zona para el dedo. */
@Composable
fun Interruptor(encendido: Boolean, nombre: String? = null, alCambiar: (Boolean) -> Unit) {
    val quieta = sinAnimaciones()
    val paso by animateFloatAsState(if (encendido) 1f else 0f, if (quieta) snap() else spring(0.6f, 520f), label = "interruptor")
    val fondo by animateColorAsState(if (encendido) ArvikoBlue else Riel, tween(if (quieta) 0 else 200), label = "fondo")
    val apagado = IconoClaro
    val puesto = SobreBoton
    Box(
        Modifier.toggleable(encendido, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = alCambiar)
            .then(if (nombre != null) Modifier.semantics { contentDescription = nombre } else Modifier).size(width = 48.dp, height = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp, 26.dp).drawBehind {
            drawRoundRect(fondo, cornerRadius = CornerRadius(size.height / 2))
            val radio = 10.dp.toPx()
            drawCircle(if (encendido) puesto else apagado, radio, Offset(13.dp.toPx() + 18.dp.toPx() * paso, size.height / 2))
        })
    }
}

@Composable
internal fun SettingsHeader(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun FilaDeAjuste(icon: ImageVector?, title: String, subtitle: String, modifier: Modifier, final: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().clip(FormaCaja).background(Card).heightIn(min = 54.dp).padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null && anchoUtil() >= 220f) IconoMarca(icon, Modifier.padding(end = 6.dp))
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            TextoQueCabe(title, MaterialTheme.typography.titleSmall, maxLineas = 4)
            TextoQueCabe(subtitle, MaterialTheme.typography.bodySmall, color = TextSoft, maxLineas = 12)
        }
        final()
    }
}

@Composable
internal fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) =
    FilaDeAjuste(icon, title, subtitle, Modifier.aparecer(0).pulsable().clip(FormaCaja).clickable(onClick = onClick)) { Icon(Ico.ArrowRight, null, tint = TenueIcono, modifier = Modifier.padding(end = 4.dp).size(16.dp)) }

@Composable
internal fun SettingsSwitch(icon: ImageVector?, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    FilaDeAjuste(icon, title, subtitle, Modifier.aparecer(0).clip(FormaCaja).clickable { onChange(!checked) }) { Interruptor(checked, title, onChange) }
