package org.arviko.music

import org.arviko.music.ui.LocalAltoInferior
import org.arviko.music.ui.ventanaBaja
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.arviko.music.player.recuperar
import org.arviko.music.ui.*

internal enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Inicio("Inicio", Ico.Home), Pistas("Pistas", Ico.Note), Artistas("Artistas", Ico.Person), Listas("Listas", Ico.List), Descargas("Descargas", Ico.Download)
}

private sealed interface Screen {
    data object Loading : Screen
    data class Detail(val dest: Dest) : Screen
    data class Main(val tab: Tab) : Screen
}

class PantallaPrincipal : ComponentActivity() {
    private val vm: MusicViewModel by viewModels()
    private val tvm: TelegramViewModel by viewModels()
    private val cvm: CompartirViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Con el estilo «auto» Android pinta un velo gris detrás de sus botones y el negro deja de ser puro.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        // Al girar el teléfono llega otra vez el mismo enlace, que ya se abrió.
        if (savedInstanceState == null) abrirLoQueLlega(intent)
        if (savedInstanceState == null) lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { org.arviko.music.data.Iconos.reparar(applicationContext) }
        setContent {
            val paleta = paletaElegida()
            SideEffect { window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(paleta.fondo.toArgb())) }
            ArvikoTheme(paleta) { Box(Modifier.recuerdaElDedo()) { Root(vm, tvm, cvm); TelonDeAspecto() } }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        abrirLoQueLlega(intent)
    }

    private fun abrirLoQueLlega(intent: android.content.Intent?) {
        val audio = intent?.takeIf { it.action == android.content.Intent.ACTION_VIEW }?.data?.takeIf { it.scheme == "content" }
        if (audio != null) {
            if (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) vm.abrirAudio(audio)
            return
        }
        val enlace = intent?.takeIf { it.action == android.content.Intent.ACTION_VIEW }?.dataString ?: return
        // Abierta desde «recientes», Android repite el enlace de la última vez.
        if (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val lista = org.arviko.music.data.EnlaceLista.leer(enlace)
        if (lista == null) return android.widget.Toast.makeText(this, "Ese enlace no trae una lista de ARVIKO Music.", android.widget.Toast.LENGTH_LONG).show()
        vm.reproductorAbierto = false
        vm.modoCarro = false
        vm.resumenAbierto = null
        vm.pila.removeAll { it is Dest.ListaRecibida }
        vm.pila += Dest.ListaRecibida(lista)
    }

    // Con la app abierta los botones de volumen usan la barra de ARVIKO y no la de Android.
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean = org.arviko.music.data.Volumen.tecla(this, event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean = org.arviko.music.data.Volumen.tecla(this, event) || super.onKeyUp(keyCode, event)
}

@Composable
private fun Root(vm: MusicViewModel, tvm: TelegramViewModel, cvm: CompartirViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val actividad = context as? android.app.Activity
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result[audioPermission] == true
        // Tras negarlo dos veces Android ya no pregunta y el botón no hacía nada: se abre la pantalla de permisos del teléfono.
        // La primera vez no: cerrar la pregunta sin contestar parece lo mismo, pero Android todavía puede volver a preguntar.
        val memoria = context.getSharedPreferences("permisos", android.content.Context.MODE_PRIVATE)
        val yaSeNego = memoria.getBoolean("audio_negado", false)
        if (!granted) memoria.edit().putBoolean("audio_negado", true).apply()
        if (!granted && yaSeNego && actividad != null && !actividad.shouldShowRequestPermissionRationale(audioPermission)) runCatching {
            actividad.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
        }
    }
    LifecycleStartEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, audioPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) { vm.refresh(); vm.player.conectar() }
        onStopOrDispose { }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.mirarLoBorrado(); onPauseOrDispose { } }
    val deFondo by org.arviko.music.data.Settings.acentoDelFondo.collectAsState()
    val ambito = rememberCoroutineScope()
    LifecycleStartEffect(deFondo) {
        val mirar = if (!deFondo) null else ambito.launch(kotlinx.coroutines.Dispatchers.IO) { colorDelFondoDePantalla(context)?.let { org.arviko.music.data.Settings.setAcentoVisto(it.toArgb()) } }
        onStopOrDispose { mirar?.cancel() }
    }
    // El modo carro es negro con cualquier aspecto.
    BarrasDelSistema((context as? android.app.Activity)?.window, claro = LocalPaleta.current.claro && !vm.modoCarro && vm.resumenAbierto == null)
    var bienvenida by rememberSaveable { mutableStateOf(!granted) }
    val yaPermitido = remember { granted }
    // Con el permiso dado de antes ya lee la música el arranque; leerla dos veces hacía más lento abrir la app.
    LaunchedEffect(granted) { if (granted && !yaPermitido) vm.refresh() }

    Box(Modifier.fillMaxSize()) {
        FondoDeApp(SitioDecorado.Lista, Modifier.fillMaxSize())
        // El reproductor grande se dibuja también detrás de la barra de estado; las demás pantallas dejan su hueco.
        Box(if (bienvenida || !granted) Modifier.fillMaxSize().windowInsetsPadding(aLosLados()).statusBarsPadding() else Modifier.fillMaxSize()) {
        if (bienvenida) {
            Bienvenida(granted, { launcher.launch(buildList { add(audioPermission); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }.toTypedArray()) }) { bienvenida = false }
        } else if (!granted) {
            PermissionScreen { launcher.launch(buildList { add(audioPermission); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }.toTypedArray()) }
        } else {
            MainContent(vm, tvm, cvm)
        }
        }
    }
}

@Composable
private fun PermissionScreen(onAsk: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ARVIKO Music", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Text("Para mostrar tu música necesito leer los audios del teléfono. Tu música no sale del teléfono.", color = TextSoft)
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Permitir") { onAsk() }
    }
}

@Composable
internal fun AlVolverALaApp(listo: Boolean, hacer: suspend () -> Unit) {
    val ambito = rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(listo) {
        if (listo) ambito.launch { runCatching { hacer() } }
        onPauseOrDispose { }
    }
}

private fun claveDe(d: Dest) = "${d::class.java.name}:${d.hashCode()}"

@Composable
internal fun MainContent(vm: MusicViewModel, tvm: TelegramViewModel, cvm: CompartirViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.entries[org.arviko.music.data.Settings.defaultTab.value.coerceIn(0, Tab.entries.lastIndex)]) }
    val stack = vm.pila
    val loaded by vm.loaded.collectAsState()
    val state by vm.player.state.collectAsState()
    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(loaded) { if (loaded) tvm.alAbrirApp() }
    AlVolverALaApp(loaded) { buscarAlAbrir(appContext) }

    BackHandler(stack.isNotEmpty()) { stack.removeLastOrNull() }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var sleeping by remember { mutableStateOf(false) }
    val open: (Dest) -> Unit = { d -> stack += d }
    val volver: () -> Unit = { stack.removeLastOrNull() }
    fun go(t: Tab) { stack.clear(); tab = t; scope.launch { drawer.close() } }
    fun push(d: Dest) { stack += d; scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer, gesturesEnabled = stack.isEmpty() && !vm.reproductorAbierto && !vm.modoCarro && vm.resumenAbierto == null,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Card, drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp), modifier = Modifier.widthIn(max = 300.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MascotTocable(MascotMood.Greeting, 52.dp)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text("ARVIKO Music", style = MaterialTheme.typography.titleLarge)
                        Text("Tu música, tu ritmo", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Tab.entries.forEach { t -> DrawerItem(t.icon, t.label, stack.isEmpty() && t == tab) { go(t) } }
                HorizontalDivider(color = CardTop, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                DrawerItem(Ico.HeartOutline, "Favoritos") { push(Dest.Favorites) }
                DrawerItem(Ico.Flame, "Más reproducido") { push(Dest.MostPlayed) }
                DrawerItem(Ico.Clock, "Historial") { push(Dest.History) }
                DrawerItem(Ico.Queue, "Cola") { push(Dest.Queue) }
                DrawerItem(Ico.Gallery, "Álbumes") { push(Dest.Albums) }
                DrawerItem(Ico.Folder, "Carpetas") { push(Dest.Folders) }
                HorizontalDivider(color = CardTop, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                DrawerItem(Ico.Search, "Buscar") { push(Dest.Search) }
                DrawerItem(Ico.Carro, "Modo carro") { vm.modoCarro = true; scope.launch { drawer.close() } }
                DrawerItem(Ico.Tienda, "Tienda") { push(Dest.Tienda) }
                DrawerItem(Ico.Headphones, "Pasar a otro teléfono") { push(Dest.Compartir) }
                DrawerItem(Ico.Timer, "Temporizador de sueño") { sleeping = true; scope.launch { drawer.close() } }
                DrawerItem(Ico.Settings, "Ajustes") { push(Dest.Settings) }
                }
            }
        },
    ) {
    // «Atrás» lo atiende el último que se registró: por eso cada uno aparece solo cuando su capa está abierta.
    if (drawer.isOpen) BackHandler { scope.launch { drawer.close() } }
    if (sleeping) SleepDialog(vm) { sleeping = false }
    var altoInferior by remember { mutableIntStateOf(0) }
    // Con el teclado fuera, el mini reproductor y las pestañas subían con él y tapaban justo el campo en el que se escribe.
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    CompositionLocalProvider(LocalAltoInferior provides if (teclado) 0.dp else with(LocalDensity.current) { altoInferior.toDp() }) {
    val vidrio = cristalActivo()
    val fuente = rememberFuenteCristal()
    val ajustes = org.arviko.music.data.Settings
    val ruta by ajustes.fotoFondo.collectAsState()
    val oscurecer by ajustes.fondoOscurecer.collectAsState()
    val difuminar by ajustes.fondoDifuminar.collectAsState()
    var medida by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val paleta = LocalPaleta.current
    val imagen = rememberFondoConFoto(ruta, remember(paleta) { paleta.sobreFoto() }, oscurecer, difuminar, medida, recordar = true)?.imagen
    val enPestanas = stack.isEmpty()
    val conFoto = ruta != null && enPestanas
    val seVeFoto = androidx.compose.animation.core.animateFloatAsState(if (conFoto && imagen != null) 1f else 0f, tween(if (sinAnimaciones()) 0 else 220), label = "foto de fondo")
    SideEffect { fuente.foto = imagen?.let { i -> { fotoEntera(i, medida, seVeFoto.value) } } }
    val crece = remember { PortadaQueCrece() }
    val seVe = remember { mutableStateOf(true) }
    val vuelo = remember { VueloDePortada() }
    val quieta = sinAnimaciones()
    CompositionLocalProvider(LocalPortadaQueCrece provides crece, LocalVuelo provides vuelo) {
    Box(Modifier.fillMaxSize().onSizeChanged { medida = it }) {
        if (imagen != null) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { fotoEntera(imagen, medida, seVeFoto.value) }
        val top = stack.lastOrNull()
        // La pantalla que sale se vuelve a dibujar con su propio destino: si leyera el estado actual, al terminar la carga intentaría abrir una pestaña llamada «carga» y la app se cerraría.
        val target: Screen = when {
            !loaded -> Screen.Loading
            top != null -> Screen.Detail(top)
            else -> Screen.Main(tab)
        }
        // Al volver de un álbum, un artista o un aspecto, la pantalla de antes sigue a la misma altura y con lo que se buscaba; al salir de ella se olvida.
        val guardadas = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val abiertas = stack.map(::claveDe).toSet()
        val conocidas = remember { mutableSetOf<String>() }
        LaunchedEffect(abiertas) { (conocidas - abiertas).forEach(guardadas::removeState); conocidas.clear(); conocidas += abiertas }
        Box(Modifier.fillMaxSize().then(if (vidrio) Modifier.comoFuenteDeCristal(fuente) else Modifier)) {
        CompositionLocalProvider(LocalSeVeArviko provides seVe) { AnimatedContent(
            target, Modifier.windowInsetsPadding(aLosLados()).statusBarsPadding().imePadding(), label = "pantalla",
            transitionSpec = {
                val from = initialState; val to = targetState
                if (from is Screen.Main && to is Screen.Main) {
                    val dir = if (to.tab.ordinal >= from.tab.ordinal) 1 else -1
                    (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 8 * dir }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 12 * dir })
                } else (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 24 }) togetherWith fadeOut(tween(120))
            },
        ) { screen ->
            val clave = when (screen) { is Screen.Detail -> claveDe(screen.dest); is Screen.Main -> screen.tab.name; Screen.Loading -> "carga" }
            SobreFoto(ruta != null && screen !is Screen.Detail) { guardadas.SaveableStateProvider(clave) { when (screen) {
                Screen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Mascot(MascotMood.Loading, 150.dp)
                        Text("Cargando tu música…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Un momento, ARVIKO busca tus canciones", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
                is Screen.Detail -> when (val d = screen.dest) {
                    Dest.Actualizaciones -> ActualizacionesScreen(volver)
                    Dest.Apariencia -> AparienciaScreen(vm, volver) { open(Dest.Tienda) }
                    Dest.Tienda -> TiendaScreen(vm, open, volver)
                    Dest.Regalos -> RegalosScreen(volver)
                    is Dest.VerPremio -> PremioScreen(vm, d.premio, volver)
                    Dest.Compartir -> CompartirScreen(cvm, vm, onDescargas = { go(Tab.Descargas) }, onBack = volver)
                    Dest.Queue -> QueueScreen(vm, volver)
                    Dest.Repetidas -> RepetidasScreen(vm, volver)
                    Dest.Ocultos -> OcultosScreen(vm, volver)
                    is Dest.Resumen -> ResumenScreen(vm, d.periodo, { open(Dest.Logros) }, { open(Dest.ResumenesAnteriores) }, volver)
                    Dest.ResumenesAnteriores -> ResumenesAnterioresScreen(vm, volver)
                    Dest.Logros -> LogrosScreen(vm, volver)
                    Dest.Licencias -> LicenciasScreen(volver)
                    Dest.Videos -> org.arviko.music.video.VideosScreen(volver)
                    is Dest.ListaRecibida -> ListaRecibidaScreen(vm, d.lista, open, volver)
                    Dest.Settings -> SettingsScreen(vm, open, onSleep = { sleeping = true }, onBack = volver)
                    Dest.Artistas -> ArtistasScreen({ open(Dest.VerArtista(it)) }, volver)
                    is Dest.VerArtista -> ArtistaScreen(tvm, d.artista, { open(Dest.Telegram) }, volver)
                    Dest.Telegram -> TelegramScreen(tvm, { open(Dest.TelegramChat(it.id, it.titulo)) }, volver)
                    is Dest.TelegramChat -> ChatAudiosScreen(tvm, d.chatId, d.titulo, volver)
                    Dest.Sound -> SoundScreen(volver)
                    Dest.Import -> ImportScreen(vm, volver)
                    Dest.Search -> SearchScreen(vm, open, volver)
                    Dest.Albums -> AlbumsScreen(vm, open, volver)
                    Dest.Folders -> FoldersScreen(vm, open, volver)
                    is Dest.Artist, is Dest.Playlist, Dest.Favorites, Dest.History, Dest.MostPlayed, is Dest.Album, is Dest.Folder, is Dest.Auto -> DetailScreen(d, vm, open, volver)
                    is Dest.AnadirALista -> AnadirCancionesScreen(vm, d.id, volver)
                }
                is Screen.Main -> when (screen.tab) {
                    Tab.Inicio -> HomeScreen(vm, open)
                    Tab.Pistas -> TracksScreen(vm, open)
                    Tab.Artistas -> ArtistsScreen(vm, open)
                    Tab.Listas -> ListsScreen(vm, open)
                    Tab.Descargas -> DescargasTab(tvm, open)
                }
            } } }
        } }
        }

        val baja = ventanaBaja()
        // En una ventana baja las pantallas de dentro ya tienen su flecha para volver: las pestañas solo quitarían sitio.
        val conPestanas = !baja || stack.isEmpty()
        val juntos = baja && conPestanas && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 480
        val history by vm.history.collectAsState()
        val songs by vm.songs.collectAsState()
        val sinCola = state.queueIds.isEmpty()
        val pendiente = remember(songs, sinCola, history.firstOrNull()) {
            if (!sinCola) null else org.arviko.music.player.UltimaCola(appContext).recuperar(vm.songMap())?.let { it.canciones[it.indice] } ?: history.firstOrNull()
        }
        // Se espera a que la cola esté puesta: abierto antes, el reproductor diría un momento «Nada sonando».
        var porAbrir by remember { mutableStateOf(false) }
        LaunchedEffect(porAbrir, sinCola) {
            if (!porAbrir) return@LaunchedEffect
            if (sinCola) kotlinx.coroutines.delay(1_500)
            vm.reproductorAbierto = true
            porAbrir = false
        }
        val mini: @Composable (Modifier) -> Unit = { m ->
            AnimatedVisibility(!sinCola || pendiente != null, m, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                MiniPlayer(vm, pendiente, alSeguir = { salto -> vm.player.reanudar(history, salto) }, onOpen = { if (sinCola) vm.player.preparar(history); porAbrir = true }, bajar = { BajarLaQueSuena(tvm, it, chico = true) })
            }
        }
        val pestanas: @Composable (Modifier) -> Unit = { m ->
            Box(m, contentAlignment = Alignment.Center) {
                BarraPestanas(Tab.entries.map { it.label to it.icon }, if (stack.isEmpty()) tab.ordinal else -1, { stack.clear(); tab = Tab.entries[it] }, sinNombres = baja)
            }
        }
        if (stack.lastOrNull() != Dest.Import && !teclado) SobreFoto(conFoto) { CompositionLocalProvider(LocalFuenteCristal provides if (vidrio) fuente else null) {
            Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { altoInferior = it.height }.windowInsetsPadding(aLosLados())) {
                // En liso, la lista se apaga antes de llegar a la barra y debajo todo es negro macizo; en cristal las barras flotan y se ve pasar.
                if (!vidrio) Box(Modifier.fillMaxWidth().height(14.dp).detrasDeBarra(Black, imagen, medida, seVeFoto, seApaga = true))
                Column(if (vidrio) Modifier else Modifier.detrasDeBarra(Black, imagen, medida, seVeFoto).pointerInput(Unit) { detectTapGestures { } }) {
                    val panel = RoundedCornerShape(18.dp)
                    AvisoDeshacer(vm)
                    AvisoDePrueba()
                    if (juntos) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { mini(Modifier) }
                        pestanas(Modifier.padding(start = 8.dp).width(248.dp).then(if (vidrio) Modifier.cristalO(Black, panel) else Modifier))
                    } else {
                        mini(Modifier.padding(start = 8.dp, end = 8.dp, bottom = if (vidrio) 6.dp else 4.dp))
                        if (conPestanas) pestanas(Modifier.fillMaxWidth().then(if (vidrio) Modifier.padding(horizontal = 8.dp).cristalO(Black, panel) else Modifier))
                    }
                    if (vidrio) Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().then(if (vidrio) Modifier.detrasDeBarra(Black, imagen, medida, seVeFoto) else Modifier).navigationBarsPadding())
                }
            }
        } }

        PortadaVolando(vuelo)

        RevisionDeInicio(tvm, atiendeAtras = !vm.reproductorAbierto && !vm.modoCarro && vm.resumenAbierto == null)

        val viaja = crece.puede && !quieta
        AnimatedVisibility(
            vm.reproductorAbierto,
            enter = if (viaja) EnterTransition.None else slideInVertically(tween(320)) { it } + fadeIn(),
            exit = if (viaja) ExitTransition.None else slideOutVertically(tween(260)) { it } + fadeOut(),
        ) {
            val avance = transition.animateFloat({ if (viaja && targetState == EnterExitState.Visible) spring(0.74f, 230f, 0.002f) else tween(if (viaja) 300 else 0, easing = FastOutSlowInEasing) }, label = "portada que crece") { if (it == EnterExitState.Visible || !viaja) 1f else 0f }
            val lleno = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            DisposableEffect(lleno) { seVe.value = !lleno; onDispose { seVe.value = true } }
            DisposableEffect(avance) { crece.avance = avance; onDispose { crece.avance = null } }
            // Sin tragarse los toques, tocar la portada pulsaba la canción de la lista que queda debajo.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                BackHandler { vm.reproductorAbierto = false }
                NowPlayingScreen(vm, onBack = { vm.reproductorAbierto = false }, onQueue = { vm.reproductorAbierto = false; stack += Dest.Queue }, onSound = { vm.reproductorAbierto = false; stack += Dest.Sound }, bajar = { BajarLaQueSuena(tvm, it, chico = false) })
                // El de las pantallas queda tapado por el reproductor.
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { AvisoDeshacer(vm) }
            }
        }

        AnimatedVisibility(vm.modoCarro, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(Black).pointerInput(Unit) { detectTapGestures { } }) {
                BackHandler { vm.modoCarro = false }
                ModoCarro(vm, pendiente, { salto -> vm.player.reanudar(history, salto) }) { vm.modoCarro = false }
            }
        }

        // Al cerrarse el resumen sigue pintado mientras se desvanece: se recuerda cuál era.
        var ultimoResumen by remember { mutableStateOf(vm.resumenAbierto) }
        vm.resumenAbierto?.let { ultimoResumen = it }
        AnimatedVisibility(vm.resumenAbierto != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            DisposableEffect(Unit) { seVe.value = false; onDispose { seVe.value = true } }
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { ultimoResumen?.let { VisorDeResumen(vm, it) { vm.resumenAbierto = null } } }
        }

        // Va después del reproductor grande para que se vea también encima de él.
        org.arviko.music.ui.BarraVolumen()
        org.arviko.music.ui.AvisoVolumenAlto()
    }
    }
    }
    }
}

@Composable
private fun DrawerItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, elegida: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(FormaFila).background(if (elegida) AzulHondo else Color.Transparent).clickable(onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (elegida) ArvikoBlueSoft else TextSoft, modifier = Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 14.dp), color = if (elegida) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.titleSmall)
    }
}
