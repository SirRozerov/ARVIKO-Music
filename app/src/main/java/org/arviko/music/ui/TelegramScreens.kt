package org.arviko.music.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.arviko.music.AudiosDeChat
import org.arviko.music.CargaChats
import org.arviko.music.Progreso
import org.arviko.music.Revision
import org.arviko.music.TelegramViewModel
import org.arviko.music.data.formatDuration
import org.arviko.music.telegram.*

private val Rojo @Composable get() = RojoAviso
const val ENTRAR_OTRA_VEZ = "Telegram pide que entres otra vez. Tus canciones, tus listas y los canales que elegiste siguen aquí."
const val AVISO_LEGAL = "Ves los canales y grupos que ya sigues, y los de «Artistas recomendados» si los abres tú. ARVIKO no incluye música. Respeta los derechos de autor.\n\nARVIKO Music usa la API de Telegram, pero no es una app de Telegram ni está respaldada por Telegram. En los canales verás los anuncios que pone Telegram; ARVIKO no gana nada con ellos."

@Composable
fun TelegramScreen(vm: TelegramViewModel, onOpenChat: (ChatTg) -> Unit, onBack: () -> Unit) {
    val sesion by vm.tg.sesion.collectAsState()
    LaunchedEffect(sesion::class) { if (vm.finEsperaMs.value <= System.currentTimeMillis()) vm.limpiarError() }
    Column {
        BackHeader("Telegram", onBack = onBack)
        AvisoBanner(vm)
        when (val s = sesion) {
            EstadoSesion.Iniciando, EstadoSesion.Cerrando -> Cargando(if (s == EstadoSesion.Cerrando) "Cerrando sesión…" else "Conectando…")
            EstadoSesion.SinClaves -> MensajeCentral("Esta versión no trae las claves de Telegram, así que no puede conectarse.")
            is EstadoSesion.NoSoportado -> PasoTelefono(vm, conQr = true, nota = s.motivo)
            EstadoSesion.PideTelefono -> PasoTelefono(vm, conQr = true, nota = if (vm.tg.hayQueEntrarOtraVez) ENTRAR_OTRA_VEZ else null)
            is EstadoSesion.PideCodigo -> PasoCodigo(vm, s.telefono)
            is EstadoSesion.PideClave2fa -> PasoClave(vm, s.pista)
            is EstadoSesion.EsperaQr -> PasoQr(vm, s.enlace)
            EstadoSesion.Lista -> ListaDeChats(vm, onOpenChat)
        }
    }
}

@Composable
private fun Cargando(texto: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(MascotMood.Loading, 110.dp)
        Spacer(Modifier.height(8.dp))
        Text(texto, color = TextSoft)
    }
}

@Composable
private fun MensajeCentral(texto: String) = Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MascotTocable(MascotMood.Sleeping, 96.dp)
        Spacer(Modifier.height(12.dp))
        Text(texto, color = TextSoft, textAlign = TextAlign.Center)
    }
}

@Composable
fun AvisoBanner(vm: TelegramViewModel) {
    val aviso by vm.aviso.collectAsState()
    val texto = aviso ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).clip(FormaFila).background(CardHigh).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
        IconButton({ vm.aviso.value = null }) { Icon(Ico.Close, "Cerrar aviso", tint = TextSoft) }
    }
}

@Composable
private fun PasoBase(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MascotTocable(MascotMood.Dancing, 84.dp) }
        content()
    }

@Composable
private fun AvisoLegal() {
    Row(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(14.dp), verticalAlignment = Alignment.Top) {
        Icon(Ico.Info, null, tint = ArvikoBlueLight, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(AVISO_LEGAL, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun rememberRestante(vm: TelegramViewModel): Int {
    val fin by vm.finEsperaMs.collectAsState()
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(fin) {
        while (true) {
            ahora = System.currentTimeMillis()
            if (fin <= ahora) break
            delay(1000)
        }
    }
    return segundosRestantes(fin, ahora)
}

@Composable
private fun ErrorYEspera(vm: TelegramViewModel, restante: Int, local: String? = null) {
    val e by vm.error.collectAsState()
    val texto = local ?: e?.texto ?: return
    Text(texto, color = Rojo)
    if (local == null && restante > 0) Text("Puedes volver a intentar en ${textoEspera(restante)}.", color = TextSoft)
}

@Composable
private fun BotonContinuar(vm: TelegramViewModel, restante: Int, habilitado: Boolean = true, onClick: () -> Unit) {
    val ocupado by vm.ocupado.collectAsState()
    PrimaryButton(if (ocupado) "Un momento…" else if (restante > 0) "Espera ${textoEspera(restante)}" else "Continuar", modifier = Modifier.fillMaxWidth()) {
        if (!ocupado && restante == 0 && habilitado) onClick()
    }
}

@Composable
private fun PasoTelefono(vm: TelegramViewModel, conQr: Boolean, nota: String? = null, alVolver: (() -> Unit)? = null) {
    var pais by rememberSaveable { mutableStateOf(paisPredeterminado.iso) }
    var resto by rememberSaveable { mutableStateOf("") }
    var eligiendo by remember { mutableStateOf(false) }
    var invalido by remember { mutableStateOf(false) }
    val restante = rememberRestante(vm)
    val ocupado by vm.ocupado.collectAsState()
    val actual = paises.first { it.iso == pais }
    if (alVolver != null) BackHandler(onBack = alVolver)
    PasoBase {
        AvisoLegal()
        if (nota != null) Text(nota, color = Rojo)
        Text("Toca la bandera para cambiar de país y escribe el resto de tu número.", color = TextSoft)
        val bandera: @Composable () -> Unit = {
            Row(
                Modifier.heightIn(min = 48.dp).clip(FormaFila).background(FondoCampo).clickable { eligiendo = true }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(actual.bandera, style = MaterialTheme.typography.titleLarge)
                Text(actual.prefijo, Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
                Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.padding(start = 4.dp).size(16.dp))
            }
        }
        val numero: @Composable (Modifier) -> Unit = { m ->
            CampoTexto(resto, { resto = it.filter { c -> c.isDigit() || c in "+ -()" }; invalido = false }, "Tu número", m, teclado = KeyboardOptions(keyboardType = KeyboardType.Phone))
        }
        if (anchoUtil() < 280f) { bandera(); numero(Modifier.fillMaxWidth()) }
        else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { bandera(); numero(Modifier.weight(1f)) }
        ErrorYEspera(vm, restante, if (invalido) "Ese número no es válido. Revisa que esté completo." else null)
        BotonContinuar(vm, restante) { normalizarTelefono(if (resto.trim().startsWith("+")) resto else actual.prefijo + " " + resto)?.let { vm.enviarTelefono(it) } ?: run { invalido = true } }
        if (conQr) SecondaryButton("Entrar con un código QR", modifier = Modifier.fillMaxWidth()) { if (!ocupado) vm.pedirQr() }
        if (alVolver != null) TextButton(alVolver, Modifier.align(Alignment.CenterHorizontally)) { Text("Volver") }
    }
    if (eligiendo) ElegirPais({ eligiendo = false }) { pais = it.iso; eligiendo = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ElegirPais(alCerrar: () -> Unit, alElegir: (Pais) -> Unit) {
    var busca by remember { mutableStateOf("") }
    val lista = remember(busca) { filtrarPaises(busca) }
    Hoja(alCerrar) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("País", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            CampoTexto(busca, { busca = it }, "Buscar país o prefijo", Modifier.fillMaxWidth().padding(vertical = 8.dp), Ico.Search)
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(lista, key = { it.iso }) { p ->
                    Row(Modifier.fillMaxWidth().clickable { alElegir(p) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.bandera, style = MaterialTheme.typography.titleLarge)
                        Text(p.nombre, Modifier.weight(1f).padding(horizontal = 12.dp))
                        Text(p.prefijo, color = TextSoft)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PasoCodigo(vm: TelegramViewModel, telefono: String) {
    var codigo by rememberSaveable { mutableStateOf("") }
    val restante = rememberRestante(vm)
    var otroNumero by rememberSaveable(telefono) { mutableStateOf(false) }
    if (otroNumero) { PasoTelefono(vm, conQr = false) { otroNumero = false }; return }
    PasoBase {
        AvisoLegal()
        Text("Telegram mandó un código a $telefono. Míralo en tu app de Telegram o en un SMS.", color = TextSoft)
        CampoTexto(codigo, { codigo = it.filter(Char::isDigit) }, "Código", Modifier.fillMaxWidth(), teclado = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        ErrorYEspera(vm, restante)
        BotonContinuar(vm, restante, codigo.isNotEmpty()) { vm.enviarCodigo(codigo) }
        TextButton({ vm.dejarIntento(); otroNumero = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Usar otro número") }
    }
}

@Composable
private fun PasoClave(vm: TelegramViewModel, pista: String) {
    var clave by remember { mutableStateOf("") }
    val restante = rememberRestante(vm)
    var otroNumero by rememberSaveable { mutableStateOf(false) }
    if (otroNumero) { PasoTelefono(vm, conQr = false) { otroNumero = false }; return }
    PasoBase {
        Text("Tu cuenta tiene una clave de dos pasos. Escríbela para entrar.", color = TextSoft)
        if (pista.isNotBlank()) Text("Pista: $pista", color = TextSoft)
        CampoTexto(clave, { clave = it }, "Clave", Modifier.fillMaxWidth(), teclado = KeyboardOptions(keyboardType = KeyboardType.Password), tapar = PasswordVisualTransformation())
        ErrorYEspera(vm, restante)
        BotonContinuar(vm, restante, clave.isNotEmpty()) { vm.enviarClave2fa(clave) }
        TextButton({ vm.dejarIntento(); otroNumero = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Usar otro número") }
    }
}

@Composable
private fun PasoQr(vm: TelegramViewModel, enlace: String) {
    val context = LocalContext.current
    var conNumero by remember { mutableStateOf(false) }
    var sinTelegram by remember { mutableStateOf(false) }
    if (conNumero) { PasoTelefono(vm, conQr = false) { conNumero = false }; return }
    PasoBase {
        AvisoLegal()
        Text("En otro teléfono con Telegram: Ajustes, Dispositivos, Conectar dispositivo. Y escanea este código.", color = TextSoft)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CodigoQr(enlace, 240.dp) }
        Text("Si tienes Telegram en este mismo teléfono, abre el enlace.", color = TextSoft)
        PrimaryButton("Abrir en Telegram", modifier = Modifier.fillMaxWidth()) {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(enlace)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { sinTelegram = true }
        }
        if (sinTelegram) Text("No encontré Telegram en este teléfono.", color = Rojo)
        SecondaryButton("Copiar enlace", modifier = Modifier.fillMaxWidth()) {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Enlace de Telegram", enlace).apply { description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } })
            vm.aviso.value = "Enlace copiado."
        }
        TextButton({ conNumero = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Mejor uso mi número") }
    }
}

@Composable
fun CodigoQr(enlace: String, lado: Dp) {
    val qr = remember(enlace) { Qr.codificar(enlace) }
    if (qr == null) { Text("El enlace es muy largo para el código. Usa los botones de abajo.", color = TextSoft); return }
    // Los lectores necesitan negro sobre blanco y un margen de 4 módulos; el tema oscuro no sirve aquí.
    // Tiene que verse entero de una vez: a medias no se puede escanear.
    val cabe = minOf(lado, (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.6f).dp)
    Canvas(Modifier.widthIn(max = cabe).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
        val total = qr.tamano + 8
        val celda = size.width / total
        for (y in 0 until qr.tamano) for (x in 0 until qr.tamano) {
            if (qr.oscuro(x, y)) drawRect(Color.Black, Offset((x + 4) * celda, (y + 4) * celda), Size(celda + 0.5f, celda + 0.5f))
        }
    }
}

@Composable
private fun ListaDeChats(vm: TelegramViewModel, onOpenChat: (ChatTg) -> Unit) {
    LaunchedEffect(Unit) { vm.cargarChats() }
    val carga by vm.chats.collectAsState()
    val revisar by vm.elegidosParaRevisar.collectAsState()
    var busqueda by rememberSaveable { mutableStateOf("") }
    var confirmando by remember { mutableStateOf(false) }

    when (val c = carga) {
        CargaChats.Cargando -> Cargando("Buscando tus canales, grupos y bots…")
        is CargaChats.Fallo -> PasoBase {
            Text(c.error.texto, color = Rojo)
            PrimaryButton("Probar otra vez", modifier = Modifier.fillMaxWidth()) { vm.cargarChats(forzar = true) }
        }
        is CargaChats.Lista -> {
            val canales = filtrarChats(c.chats.canales, busqueda)
            val grupos = filtrarChats(c.chats.grupos, busqueda)
            LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item {
                    val auto by org.arviko.music.data.Settings.tgAuto.collectAsState()
                    val soloWifi by org.arviko.music.data.Settings.tgSoloWifi.collectAsState()
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SettingsSwitch(Ico.Clock, "Avisar de canciones nuevas al abrir", "Si hay canciones nuevas en los canales que elegiste te avisa; si no, no dice nada", auto) { org.arviko.music.data.Settings.setTgAuto(it) }
                        SettingsSwitch(Ico.Info, "Solo con Wi-Fi", "No gasta datos del móvil al revisar", soloWifi) { org.arviko.music.data.Settings.setTgSoloWifi(it) }
                        if (revisar.isNotEmpty()) SecondaryButton("Buscar canciones nuevas ahora", modifier = Modifier.fillMaxWidth()) { vm.revisarAhora() }
                    }
                }
                item {
                    CampoTexto(busqueda, { busqueda = it }, "Buscar", Modifier.fillMaxWidth().padding(vertical = 6.dp), Ico.Search)
                }
                item { Text("Activa los que quieras tener en Descargas. ARVIKO mira si hay canciones nuevas solo en esos.", Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall) }
                item { SeccionChats("Canales", canales.size) }
                if (canales.isEmpty()) item { Text(if (busqueda.isBlank()) "No sigues ningún canal con audios que se puedan guardar." else "Nada con ese nombre.", color = TextSoft) }
                items(canales, key = { it.id }, contentType = { "chat" }) { ChatFila(vm, it, it.id in revisar, onOpenChat) }
                item { SeccionChats("Grupos", grupos.size) }
                if (grupos.isEmpty()) item { Text(if (busqueda.isBlank()) "No estás en ningún grupo con audios que se puedan guardar." else "Nada con ese nombre.", color = TextSoft) }
                items(grupos, key = { it.id }, contentType = { "chat" }) { ChatFila(vm, it, it.id in revisar, onOpenChat) }
                val bots = filtrarChats(c.chats.bots, busqueda)
                if (bots.isNotEmpty()) {
                    item { SeccionChats("Bots que usas", bots.size) }
                    items(bots, key = { it.id }, contentType = { "chat" }) { ChatFila(vm, it, it.id in revisar, onOpenChat) }
                }
                item {
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton("Cerrar sesión de Telegram", modifier = Modifier.fillMaxWidth()) { confirmando = true }
                }
            }
        }
    }
    if (confirmando) AlertDialog(
        onDismissRequest = { confirmando = false }, containerColor = CardHigh,
        title = { Text("¿Cerrar sesión de Telegram?") },
        text = { Text("Las canciones que ya bajaste se quedan en tu teléfono. Para ver canales otra vez tendrás que entrar de nuevo.") },
        confirmButton = { TextButton({ confirmando = false; vm.cerrarSesion() }) { Text("Cerrar sesión", color = Rojo) } },
        dismissButton = { TextButton({ confirmando = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun SeccionChats(titulo: String, cantidad: Int) {
    Text("$titulo ($cantidad)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp))
}

@Composable
private fun ChatFila(vm: TelegramViewModel, chat: ChatTg, revisar: Boolean, onOpen: (ChatTg) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(FormaFila).background(Card).pulsable().clickable { onOpen(chat) }.heightIn(min = 58.dp).padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarChat(vm, chat, 42.dp)
        Text(chat.titulo, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Interruptor(revisar, "Tener ${chat.titulo} en Descargas") { vm.revisarEsteCanal(chat, it) }
    }
}

@Composable
internal fun AvatarChat(vm: TelegramViewModel, chat: ChatTg, tam: Dp) {
    val ruta by produceState(chat.fotoRuta, chat.id) { if (value == null) value = runCatching { vm.tg.fotoDe(chat) }.getOrNull() }
    val px = (tam.value * LocalContext.current.resources.displayMetrics.density).toInt().coerceAtLeast(64)
    val b = rememberFileBitmap(ruta, px)
    Box(Modifier.size(tam).clip(CircleShape).background(ArvikoBlue), contentAlignment = Alignment.Center) {
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(inicialDe(chat.titulo), color = SobreBoton, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

// Aviso de WiFi y permiso de escritura en un solo sitio: toda descarga pasa por aquí y solo arranca con un toque de la persona.
@Composable
fun Descargador(vm: TelegramViewModel, contenido: @Composable (pedir: (List<AudioTg>) -> Unit) -> Unit) {
    val context = LocalContext.current
    var esperaDatos by remember { mutableStateOf<List<AudioTg>?>(null) }
    var esperaPermiso by remember { mutableStateOf<List<AudioTg>>(emptyList()) }
    var conDatosAlVolver by remember { mutableStateOf(false) }
    var sinPermiso by remember { mutableStateOf(false) }
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) vm.descargar(esperaPermiso, conDatosAlVolver) else sinPermiso = true
        esperaPermiso = emptyList()
    }

    fun conPermiso(lista: List<AudioTg>, conDatos: Boolean) {
        val concedido = escrituraConcedida(context)
        if (hacePermisoDeEscritura(Build.VERSION.SDK_INT, concedido)) { esperaPermiso = lista; conDatosAlVolver = conDatos; lanzador.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        else vm.descargar(lista, conDatos)
    }
    fun pedir(lista: List<AudioTg>) {
        if (lista.isEmpty()) return
        when (antesDeBajar(vm.tg.hayWifi(), datosConfirmados = !org.arviko.music.data.Settings.descargasSoloWifi.value)) {
            AntesDeBajar.BAJAR -> conPermiso(lista, conDatos = !org.arviko.music.data.Settings.descargasSoloWifi.value)
            AntesDeBajar.PEDIR_CONFIRMACION_DATOS -> esperaDatos = lista
        }
    }
    contenido(::pedir)

    esperaDatos?.let { lista ->
        AlertDialog(
            onDismissRequest = { esperaDatos = null }, containerColor = CardHigh,
            title = { Text("No hay Wi-Fi") },
            text = { Text("Bajar ${plural(lista.size, "canción", "canciones")} (${textoTamanoTotal(lista)}) gastará tus datos móviles. ¿Quieres bajarlas igual?") },
            confirmButton = { TextButton({ esperaDatos = null; conPermiso(lista, conDatos = true) }) { Text("Bajar con datos") } },
            dismissButton = { TextButton({ esperaDatos = null; conPermiso(lista, conDatos = false) }) { Text("Esperar al Wi-Fi") } },
        )
    }
    if (sinPermiso) AlertDialog(
        onDismissRequest = { sinPermiso = false }, containerColor = CardHigh,
        title = { Text("Falta un permiso") },
        text = { Text("Sin permiso para guardar archivos no puedo dejar las canciones en tu teléfono.") },
        confirmButton = { TextButton({ sinPermiso = false }) { Text("Entendido") } },
    )
}

private fun escrituraConcedida(context: android.content.Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

private fun claveDeFila(a: AudioTg) = "${a.chatId}:${a.mensajeId}"

/** Avisa de las canciones que de verdad salieron en pantalla, no de todas las cargadas. */
@Composable
internal fun CuentaVisitas(rueda: LazyListState, audios: List<AudioTg>, clave: (AudioTg) -> Any, alVer: (List<AudioTg>) -> Unit) {
    LaunchedEffect(rueda, audios) {
        val porClave = audios.associateBy(clave)
        snapshotFlow { rueda.layoutInfo.visibleItemsInfo.mapNotNull { porClave[it.key] } }.distinctUntilChanged().collect { if (it.isNotEmpty()) alVer(it) }
    }
}

@Composable
fun ChatAudiosScreen(vm: TelegramViewModel, chatId: Long, titulo: String, onBack: () -> Unit) {
    LaunchedEffect(chatId) { vm.abrirChat(chatId) }
    val chat = remember(chatId) { vm.chatPorId(chatId, titulo) }
    val estado by vm.audios.collectAsState()
    val elegidas by vm.elegidas.collectAsState()
    val progreso by vm.progreso.collectAsState()
    val ya by remember(vm) { vm.tg.descargadas() }.collectAsState(emptySet())
    val anuncio by vm.anuncio.collectAsState()
    val hallados by vm.hallados.collectAsState()
    val encontradas by vm.encontradas.collectAsState()
    var texto by rememberSaveable(chatId) { mutableStateOf("") }
    val busqueda = texto.trim()
    val buscando = busqueda.isNotEmpty()
    LaunchedEffect(chatId, busqueda) { vm.buscarEnCanal(chatId, busqueda) }
    val canal = if (estado.chatId == chatId) estado else AudiosDeChat(chatId, cargando = true)
    val lista = when {
        !buscando -> canal
        hallados.chatId == chatId && hallados.busqueda == busqueda -> hallados
        else -> AudiosDeChat(chatId, cargando = true, busqueda = busqueda)
    }
    val elegibles = elegiblesParaBajar(lista.audios, ya)
    val aBajar = remember(canal.audios, encontradas, elegidas, ya) { juntarAudios(canal.audios, encontradas).filter { claveDe(it) in elegidas && claveDe(it) !in ya } }

    val reproductor by vm.reproductor.collectAsState()
    val eligiendo = elegidas.isNotEmpty()
    val sonandoClave by produceState<ClaveAudio?>(null, reproductor.currentId, ya) { value = reproductor.currentId?.let { vm.claveDeCancion(it) } }
    BackHandler(buscando) { texto = "" }
    BackHandler(eligiendo) { vm.elegidas.value = emptySet() }

    var todoConDatos by remember { mutableStateOf(false) }
    if (todoConDatos) AvisoEscucharConDatos(canal.audios.firstOrNull()?.tamanoBytes ?: 0L, { todoConDatos = false }) { todoConDatos = false; vm.tg.datosParaEscuchar = true; vm.escucharTodo(chatId) }
    Escuchador(vm, entre = lista.audios.takeIf { buscando }) { escuchar -> Descargador(vm) { pedir ->
        CabeceraQueSeVa({
            BackHeader(titulo, onBack = onBack)
            if (buscando || canal.audios.isNotEmpty()) CampoTexto(
                texto, { texto = it }, if (anchoUtil() < 330f) "Buscar" else "Buscar en todo el canal", Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), Ico.Search,
                alFinal = { if (texto.isNotEmpty()) IconButton({ texto = "" }) { Icon(Ico.Close, "Borrar", tint = TextSoft, modifier = Modifier.size(18.dp)) } },
            )
            AvisoBanner(vm)
            if (aBajar.isNotEmpty()) BarraDeElegidas(aBajar, { pedir(aBajar) }, { vm.elegidas.value = emptySet() })
        }) {
            val ruedaCanal = rememberLazyListState()
            val ruedaBusqueda = rememberSaveable(busqueda, saver = LazyListState.Saver) { LazyListState() }
            val rueda = if (buscando) ruedaBusqueda else ruedaCanal
            CuentaVisitas(rueda, lista.audios, { it.mensajeId }, vm::seVieron)
            LazyColumn(state = rueda, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item {
                    Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!buscando && lista.audios.isNotEmpty()) PrimaryButton("Reproducir todo", Ico.Play, Modifier.fillMaxWidth()) { if (vm.tg.datosParaEscuchar || vm.tg.hayWifi()) vm.escucharTodo(chatId) else todoConDatos = true }
                        if (!buscando) SecondaryButton("Crear lista con lo descargado de este canal", Ico.Queue, Modifier.fillMaxWidth()) { vm.crearListaDeCanal(chat) }
                        if (lista.audios.isNotEmpty()) Text(if (eligiendo) "Toca las que quieras bajar." else "Toca una canción para escucharla sin guardarla. Deja el dedo sobre una para elegir varias.", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                        if (elegibles.isNotEmpty()) TextButton({
                            val estas = elegibles.map(::claveDe).toSet()
                            vm.elegidas.value = if (elegidas.containsAll(estas)) elegidas - estas else elegidas + estas
                        }) { Text(if (elegibles.all { claveDe(it) in elegidas }) "Quitar la selección" else "Elegir todas las que faltan") }
                    }
                }
                anuncio?.takeIf { !buscando && it.chatId == chatId }?.let { a -> item(key = "anuncio") { FilaAnuncio(a, { vm.anuncioVisto(a) }) { vm.anuncioAbierto(a) } } }
                if (lista.audios.isEmpty() && !lista.cargando && lista.error == null) item {
                    if (buscando) EmptyState(Ico.Search, "No encontré «$busqueda» aquí. Prueba con una palabra completa del título o del artista.", mood = MascotMood.Searching)
                    else EmptyState(Ico.Note, "No encontré audios que se puedan guardar en este chat.")
                }
                items(lista.audios, key = { it.mensajeId }, contentType = { "audio" }) { a ->
                    val clave = claveDe(a)
                    FilaAudio(
                        a, clave in ya, clave in elegidas, progreso[clave], { vm.alternarElegida(clave) }, { vm.cancelar(clave) }, { vm.descartarFallo(clave) },
                        eligiendo, clave == sonandoClave, reproductor.isPlaying, { escuchar(a, clave in ya) }, { pedir(listOf(a)) },
                    )
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        lista.error?.let { Text(it.texto, color = Rojo) }
                        if (lista.cargando) CircularProgressIndicator(color = ArvikoBlueLight)
                        else if (!lista.terminado) SecondaryButton(if (lista.error != null) "Probar otra vez" else "Cargar más", modifier = Modifier.fillMaxWidth()) { if (buscando) vm.cargarMasHallados() else vm.cargarMasAudios() }
                        else if (lista.audios.isNotEmpty()) Text("No hay más.", color = TextSoft)
                    }
                }
            }
        }
    } }
}

@Composable
internal fun FilaAnuncio(a: AnuncioTg, alVerse: () -> Unit, alAbrir: () -> Unit) {
    val context = LocalContext.current
    var preguntando by remember(a.id) { mutableStateOf(false) }
    if (preguntando) AlertDialog(
        onDismissRequest = { preguntando = false }, containerColor = CardHigh,
        title = { Text("¿Abrir este enlace?") }, text = { Text(a.url) },
        confirmButton = { TextButton({ preguntando = false; alAbrir(); abrirEnlace(context, a.url) }) { Text("Abrir") } },
        dismissButton = { TextButton({ preguntando = false }) { Text("Cancelar") } },
    )
    Column(
        Modifier.fillMaxWidth().clip(FormaCaja).background(CardHigh)
            // Telegram solo cuenta el anuncio como visto si se pudo leer entero.
            .onGloballyPositioned { if (it.boundsInWindow().height >= it.size.height - 1) alVerse() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (a.recomendado) "Recomendado" else "Patrocinado · anuncio de Telegram", color = TextSoft, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (a.imagen != null && anchoUtil() >= 220f) { PortadaArchivo(a.imagen, 56.dp, RoundedCornerShape(9.dp)); Spacer(Modifier.width(12.dp)) }
            Column {
                if (a.titulo.isNotBlank()) Text(a.titulo, style = MaterialTheme.typography.titleSmall)
                if (a.texto.isNotBlank()) Text(a.texto, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (a.patrocinador.isNotBlank()) Text(a.patrocinador, color = TextSoft, style = MaterialTheme.typography.bodySmall)
        if (a.url.isNotBlank()) SecondaryButton(a.boton.ifBlank { "Ver más" }, modifier = Modifier.fillMaxWidth()) { if (esDeTelegram(a.url)) { alAbrir(); abrirEnlace(context, a.url) } else preguntando = true }
    }
}

@Composable
private fun BarraDeElegidas(aBajar: List<AudioTg>, onBajar: () -> Unit, onQuitar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(FormaCaja).background(AzulHondo).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${plural(aBajar.size, "elegida", "elegidas")} · ${textoTamanoTotal(aBajar)}", color = Cyan, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Descargar elegidas", Ico.Down, Modifier.weight(1f), onBajar)
            IconButton(onQuitar) { Icon(Ico.Close, "Quitar la selección", tint = TextSoft) }
        }
    }
}

/** Con [eligiendo] el toque marca la fila; si no, pone la canción, y dejar el dedo empieza a elegir varias. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaAudio(
    audio: AudioTg, yaDescargada: Boolean, elegida: Boolean, progreso: Progreso?,
    onElegir: () -> Unit, onCancelar: () -> Unit, onDescartar: () -> Unit,
    eligiendo: Boolean = true, actual: Boolean = false, sonando: Boolean = false, onEscuchar: () -> Unit = {}, onBajar: () -> Unit = {}, sePuedenVarias: Boolean = true,
) {
    val bajando = progreso != null && progreso !is Progreso.Fallo
    val sePuedeElegir = !yaDescargada && !bajando
    val fondo by animateFondo(elegida || actual)
    Row(
        Modifier.fillMaxWidth().clip(FormaFila).background(fondo)
            .combinedClickable(
                enabled = !eligiendo || sePuedeElegir, onClickLabel = if (eligiendo) "Elegir" else "Escuchar", onLongClickLabel = if (sePuedeElegir && sePuedenVarias) "Elegir varias" else null,
                onLongClick = if (sePuedeElegir && sePuedenVarias) onElegir else null, onClick = if (eligiendo) onElegir else onEscuchar,
            ).heightIn(min = 58.dp).padding(start = 8.dp, end = if (eligiendo) 8.dp else 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (eligiendo) {
            if (yaDescargada) Icon(Ico.Check, "Ya descargada", tint = Cyan, modifier = Modifier.padding(end = 10.dp).size(24.dp))
            else Box(Modifier.padding(end = 10.dp).size(24.dp).clip(CircleShape).background(if (elegida) ArvikoBlue else CardTop), contentAlignment = Alignment.Center) {
                if (elegida) Icon(Ico.Check, "Elegida", tint = SobreBoton, modifier = Modifier.size(16.dp))
            }
        }
        if (anchoUtil() >= 220f) { PortadaArchivo(audio.portadaRuta, 42.dp, RoundedCornerShape(9.dp)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (actual) { EqBars(sonando); Spacer(Modifier.width(7.dp)) }
                Text(audio.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (actual) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.titleSmall)
            }
            Text(audio.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
            val datos = listOfNotNull(formatDuration(audio.duracionSeg * 1000L), audio.tamanoBytes.takeIf { it > 0 }?.let(::bytesLegibles)).joinToString(" · ")
            Text(datos + if (yaDescargada) " · Ya descargada" else "", color = if (yaDescargada) Cyan else TextSoft.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
            when (progreso) {
                Progreso.Esperando -> Text("En espera…", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                Progreso.EsperandoWifi -> Text("Esperando el Wi-Fi…", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                is Progreso.Bajando -> LinearProgressIndicator(
                    progress = { if (progreso.total > 0) (progreso.bajado.toFloat() / progreso.total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = ArvikoBlueLight, trackColor = CardTop,
                )
                is Progreso.Fallo -> Text(progreso.texto, color = Rojo, style = MaterialTheme.typography.bodySmall)
                null -> {}
            }
        }
        if (bajando) TextButton(onCancelar) { Text("Cancelar") }
        else if (progreso is Progreso.Fallo) TextButton(onDescartar) { Text("Quitar") }
        else if (!eligiendo) {
            if (yaDescargada) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Ico.Check, "Ya descargada", tint = Cyan, modifier = Modifier.size(21.dp)) }
            else IconButton(onBajar, Modifier.size(48.dp)) { Icon(Ico.Download, "Descargar", tint = ArvikoBlueSoft, modifier = Modifier.size(21.dp)) }
        }
    }
}

/** El botón «Descargar» del reproductor mientras suena una canción de Telegram que no está guardada. */
@Composable
fun BajarLaQueSuena(vm: TelegramViewModel, song: org.arviko.music.data.Song, chico: Boolean) {
    val audio = remember(song.id) { SinGuardar.audio(song.id) } ?: return
    val clave = claveDe(audio)
    val progresos by vm.progreso.collectAsState()
    val ya by remember(vm) { vm.tg.descargadas() }.collectAsState(emptySet())
    Descargador(vm) { pedir -> BotonBajar(progresos[clave], clave in ya, chico) { pedir(listOf(audio)) } }
}

@Composable
internal fun BotonBajar(progreso: Progreso?, ya: Boolean, chico: Boolean, alTocar: () -> Unit) {
    val texto = when {
        ya -> "Descargada"
        progreso == null -> "Descargar"
        progreso is Progreso.Bajando -> if (progreso.total > 0) "${(progreso.bajado * 100 / progreso.total).coerceIn(0, 100)} %" else "Bajando"
        progreso is Progreso.Fallo -> "Reintentar"
        progreso == Progreso.EsperandoWifi -> "Sin Wi-Fi"
        else -> "En espera"
    }
    val sePuede = !ya && (progreso == null || progreso is Progreso.Fallo)
    val icono = if (ya) Ico.Check else Ico.Download
    if (chico) {
        IconButton(alTocar, Modifier.size(38.dp, 46.dp), enabled = sePuede) {
            if (progreso is Progreso.Bajando) CircularProgressIndicator({ if (progreso.total > 0) (progreso.bajado.toFloat() / progreso.total).coerceIn(0f, 1f) else 0f }, Modifier.size(20.dp).semantics { contentDescription = "Bajando" }, color = ArvikoBlueLight, trackColor = CardTop, strokeWidth = 2.5.dp)
            else Icon(icono, texto, tint = if (ya) Cyan else ArvikoBlueSoft, modifier = Modifier.size(20.dp))
        }
        return
    }
    val tinta = if (sePuede) SobreBoton else ArvikoBlueSoft
    Row(
        Modifier.padding(start = 10.dp).heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape).background(if (sePuede) ArvikoBlue else AzulHondo).clickable(enabled = sePuede, onClick = alTocar).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        // Con poco sitio manda el nombre de la canción: queda solo el icono, y el avance en números cuando está bajando.
        val conTexto = anchoUtil() >= 300f
        if (conTexto || progreso !is Progreso.Bajando) Icon(icono, if (conTexto) null else texto, tint = tinta, modifier = Modifier.size(19.dp))
        if (conTexto) Spacer(Modifier.width(8.dp))
        if (conTexto || progreso is Progreso.Bajando) Text(texto, color = tinta, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
    }
}

/** Avisa antes de escuchar con datos móviles; basta con aceptarlo una vez mientras la app sigue abierta. */
@Composable
internal fun Escuchador(vm: TelegramViewModel, entre: List<AudioTg>? = null, contenido: @Composable (pedir: (AudioTg, yaLaTiene: Boolean) -> Unit) -> Unit) {
    var pide by remember { mutableStateOf<AudioTg?>(null) }
    contenido { a, yaLaTiene -> if (yaLaTiene || vm.tg.datosParaEscuchar || vm.tg.hayWifi()) vm.escuchar(a, entre) else pide = a }
    pide?.let { a -> AvisoEscucharConDatos(a.tamanoBytes, { pide = null }) { pide = null; vm.tg.datosParaEscuchar = true; vm.escuchar(a, entre) } }
}

@Composable
internal fun AvisoEscucharConDatos(bytes: Long, onDismiss: () -> Unit, onOk: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, containerColor = CardHigh,
    title = { Text("No hay Wi-Fi") },
    text = { Text("Escuchar esta canción gasta casi los mismos datos que descargarla${if (bytes > 0) " (${bytesLegibles(bytes)})" else ""}. Las que suenen después también gastan.", Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton(onOk) { Text("Escuchar con datos") } },
    dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
)

@Composable
private fun animateFondo(elegida: Boolean) =
    androidx.compose.animation.animateColorAsState(if (elegida) AzulHondo else Card, label = "filaAudio")

@Composable
fun RevisionDeInicio(vm: TelegramViewModel, atiendeAtras: Boolean = true) {
    val revision by vm.revision.collectAsState()
    when (val r = revision) {
        null -> {}
        else -> {
            BackHandler(atiendeAtras) { if (r is Revision.Resultados) vm.terminarRevision() else vm.responderRevision(false) }
            Box(Modifier.fillMaxSize().background(Black).pointerInput(Unit) { detectTapGestures { } }) { PantallaRevision(vm, r) }
        }
    }
}

@Composable
private fun PantallaRevision(vm: TelegramViewModel, r: Revision) {
    Column(Modifier.windowInsetsPadding(aLosLados()).statusBarsPadding()) {
        BackHeader("Canciones nuevas") { if (r is Revision.Resultados) vm.terminarRevision() else vm.responderRevision(false) }
        when (r) {
            Revision.Buscando -> Cargando("Buscando canciones nuevas…")
            is Revision.Fallo -> PasoBase {
                Text(r.error.texto, color = Rojo)
                PrimaryButton("Cerrar", modifier = Modifier.fillMaxWidth()) { vm.revision.value = null }
            }
            is Revision.Resultados -> ResultadosRevision(vm, r)
        }
    }
}

@Composable
private fun ResultadosRevision(vm: TelegramViewModel, r: Revision.Resultados) {
    val elegidas by vm.elegidasRevision.collectAsState()
    val progreso by vm.progreso.collectAsState()
    val ya by remember(vm) { vm.tg.descargadas() }.collectAsState(emptySet())
    val todas = r.canales.flatMap { it.resultado.audios }
    val aBajar = todas.filter { claveDe(it) in elegidas && claveDe(it) !in ya }

    Descargador(vm) { pedir ->
        CabeceraQueSeVa({
            AvisoBanner(vm)
            if (aBajar.isNotEmpty()) BarraDeElegidas(aBajar, { pedir(aBajar) }, { vm.elegidasRevision.value = emptySet() })
        }) {
            val rueda = rememberLazyListState()
            CuentaVisitas(rueda, todas, ::claveDeFila, vm::seVieron)
            LazyColumn(state = rueda, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (todas.isEmpty()) item { EmptyState(Ico.Note, "No hay canciones nuevas en tus canales.") }
                else item(key = "aviso") {
                    val canalesConNovedades = r.canales.count { it.resultado.audios.isNotEmpty() }
                    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp)).background(ArvikoBlue).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                TextoQueCabe("¡Hay canciones nuevas!", MaterialTheme.typography.titleLarge, color = SobreBoton, fontWeight = FontWeight.Bold, maxLineas = 3)
                                Text(
                                    "${plural(todas.size, "canción nueva", "canciones nuevas")} en ${plural(canalesConNovedades, "chat", "chats")}. Elige cuáles quieres bajar.",
                                    color = SobreBoton.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            MascotTocable(MascotMood.Celebrate, if (estrecha()) 56.dp else 84.dp)
                        }
                        TextButton({ vm.elegidasRevision.value = todas.map { claveDe(it) }.filter { it !in ya }.toSet() }, Modifier.padding(top = 4.dp)) {
                            Text("Elegir todas", color = SobreBoton, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                r.canales.forEach { canal ->
                    if (canal.resultado.audios.isEmpty() && canal.resultado.error == null) return@forEach
                    item(key = "t${canal.resultado.chatId}") { SectionTitle("${canal.titulo} (${canal.resultado.audios.size})") }
                    if (canal.resultado.error != null) item(key = "e${canal.resultado.chatId}") { Text("No pude revisar este canal.", color = Rojo, modifier = Modifier.padding(start = 20.dp)) }
                    items(canal.resultado.audios, key = ::claveDeFila, contentType = { "audio" }) { a ->
                        val clave = claveDe(a)
                        FilaAudio(a, clave in ya, clave in elegidas, progreso[clave], { vm.alternarElegidaRevision(clave) }, { vm.cancelar(clave) }, { vm.descartarFallo(clave) })
                    }
                }
                item { PrimaryButton("Terminar", modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 6.dp, end = 6.dp)) { vm.terminarRevision() } }
            }
        }
    }
}
