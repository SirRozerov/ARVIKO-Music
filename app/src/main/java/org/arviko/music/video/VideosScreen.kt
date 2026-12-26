package org.arviko.music.video

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.ui.*
import org.arviko.music.ui.DropdownMenu

private fun concedido(context: Context, permiso: String) = ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED

private fun accesoActual(context: Context): AccesoVideos = accesoVideos(
    todos = concedido(context, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE),
    elegidos = Build.VERSION.SDK_INT >= 34 && concedido(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
)

private fun permisosDeVideo(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Lo que la persona está mirando; el orden y la sección se recuerdan. */
class VistaVideos(context: Context) {
    private val prefs = context.getSharedPreferences("videos_vista", Context.MODE_PRIVATE)
    private var ordenGuardado by mutableStateOf(Orden.entries.firstOrNull { it.name == prefs.getString("orden", null) } ?: Orden.Fecha)
    private var alRevesGuardado by mutableStateOf(prefs.getBoolean("al_reves", false))
    private var seccionGuardada by mutableStateOf(
        Seccion.entries.firstOrNull { it.name == prefs.getString("seccion", null) } ?: if (prefs.getBoolean("carpetas", false)) Seccion.Carpetas else Seccion.Todos,
    )
    var orden: Orden
        get() = ordenGuardado
        set(v) { ordenGuardado = v; prefs.edit().putString("orden", v.name).apply() }
    var alReves: Boolean
        get() = alRevesGuardado
        set(v) { alRevesGuardado = v; prefs.edit().putBoolean("al_reves", v).apply() }
    var seccion: Seccion
        get() = seccionGuardada
        set(v) { seccionGuardada = v; carpeta = null; prefs.edit().putString("seccion", v.name).apply() }
    private var reelsEnCarpetas by mutableStateOf(prefs.getBoolean("reels_por_carpeta", false))
    var reelsPorCarpeta: Boolean
        get() = reelsEnCarpetas
        set(v) { reelsEnCarpetas = v; carpeta = null; prefs.edit().putBoolean("reels_por_carpeta", v).apply() }
    private var carpetaAbierta by mutableStateOf<String?>(null)
    // Lo elegido en una carpeta no debe seguir elegido, sin verse, al entrar en otra.
    var carpeta: String?
        get() = carpetaAbierta
        set(v) { carpetaAbierta = v; seleccion = emptySet() }
    var busqueda by mutableStateOf<String?>(null)
    var seleccion by mutableStateOf<Set<Long>>(emptySet())

    companion object {
        fun guarda(context: Context) = androidx.compose.runtime.saveable.Saver<VistaVideos, android.os.Bundle>(
            save = { v ->
                android.os.Bundle().apply { putString("carpeta", v.carpeta); putString("busqueda", v.busqueda); putLongArray("seleccion", v.seleccion.toLongArray()) }
            },
            restore = { b ->
                VistaVideos(context).apply { carpeta = b.getString("carpeta"); busqueda = b.getString("busqueda"); seleccion = b.getLongArray("seleccion")!!.toSet() }
            },
        )
    }
}

class AccionesLista(
    val volver: () -> Unit = {},
    val pedir: () -> Unit = {},
    val abrir: (videos: List<Video>, indice: Int, desdeElInicio: Boolean) -> Unit = { _, _, _ -> },
    val enviar: (List<Video>) -> Unit = {},
    val musica: (List<Video>) -> Unit = {},
    val borrar: (List<Video>) -> Unit = {},
    val renombrar: (Video) -> Unit = {},
    val detalles: (Video) -> Unit = {},
    val marcar: (List<Video>, Boolean) -> Unit = { _, _ -> },
)

@Composable
fun VideosScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    val vista = rememberSaveable(saver = VistaVideos.guarda(context)) { VistaVideos(context) }
    var acceso by remember { mutableStateOf(accesoActual(context)) }
    var videos by remember { mutableStateOf<List<Video>?>(null) }
    var avances by remember { mutableStateOf<Map<Long, Avance>>(emptyMap()) }
    var borrando by rememberSaveable(stateSaver = GuardaVideos) { mutableStateOf(null) }
    var renombrando by rememberSaveable(stateSaver = GuardaVideos) { mutableStateOf(null) }
    // Cada apertura de borrar o renombrar es nueva: lo que un giro dejó a medias en otra no debe pasar a este video.
    var apertura by rememberSaveable { mutableLongStateOf(0) }
    var mirando by remember { mutableStateOf<Video?>(null) }

    var carga by remember { mutableStateOf<Job?>(null) }

    fun recargar() {
        acceso = accesoActual(context)
        if (acceso == AccesoVideos.Nada) return
        carga?.cancel()
        carga = ambito.launch {
            val (lista, vistos) = withContext(Dispatchers.IO) {
                val lista = leerVideos(context)
                val memoria = Avances(context)
                lista to lista.mapNotNull { v -> memoria.de(v)?.let { v.id to it } }.toMap()
            }
            videos = lista
            avances = vistos
            val hay = lista.mapTo(HashSet()) { it.id }
            vista.seleccion = vista.seleccion.filterTo(HashSet()) { it in hay }
            if (vista.carpeta != null && lista.none { it.carpeta == vista.carpeta && (it.esReel || vista.seccion != Seccion.Reels) }) vista.carpeta = null
        }
    }

    var podiaExplicar by remember { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val actividad = context as? Activity
        val memoria = context.getSharedPreferences("permisos", Context.MODE_PRIVATE)
        val yaSeNego = memoria.getBoolean("video_negado", false)
        val permiso = permisosDeVideo().first()
        recargar()
        if (accesoActual(context) != AccesoVideos.Nada) return@rememberLauncherForActivityResult
        memoria.edit().putBoolean("video_negado", true).apply()
        // Tras negarlo dos veces Android ya no pregunta: solo queda la pantalla de permisos del teléfono.
        // Si antes aún podía preguntar, la persona acaba de ver el diálogo y no hay que sacarla de la app.
        if (yaSeNego && !podiaExplicar && actividad != null && !actividad.shouldShowRequestPermissionRationale(permiso)) runCatching {
            actividad.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }

    fun preguntar() {
        podiaExplicar = (context as? Activity)?.shouldShowRequestPermissionRationale(permisosDeVideo().first()) == true
        pedir.launch(permisosDeVideo())
    }

    // La pregunta sale sola solo la primera vez que se entra; después la pide el botón.
    LaunchedEffect(Unit) {
        val memoria = context.getSharedPreferences("permisos", Context.MODE_PRIVATE)
        if (accesoActual(context) == AccesoVideos.Nada && !memoria.getBoolean("video_preguntado", false)) {
            memoria.edit().putBoolean("video_preguntado", true).apply()
            preguntar()
        }
    }
    // Con la ventana flotante la lista nunca deja de verse: lo visto cambia sin que ella se entere.
    DisposableEffect(Unit) {
        val prefs = context.getSharedPreferences("videos", Context.MODE_PRIVATE)
        var cuenta: Job? = null
        // Android avisa una vez por cada video cambiado: al marcar cientos, recalcular en cada aviso trababa la pantalla.
        val alCambiar = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            cuenta?.cancel()
            cuenta = ambito.launch {
                kotlinx.coroutines.delay(100)
                val lista = videos.orEmpty()
                avances = withContext(Dispatchers.IO) { val memoria = Avances(context); lista.mapNotNull { v -> memoria.de(v)?.let { v.id to it } }.toMap() }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(alCambiar)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(alCambiar) }
    }
    // Al volver del reproductor cambia lo visto.
    LifecycleStartEffect(Unit) { recargar(); onStopOrDispose { } }

    val guardarMusica = guardaComoMusica()
    ListaDeVideos(
        vista, acceso, videos, avances,
        AccionesLista(
            volver = onBack,
            pedir = ::preguntar,
            abrir = { lista, i, deCero -> context.startActivity(VideoActivity.abrir(context, lista, i, deCero)) },
            enviar = { enviarVideos(context, it) },
            musica = { guardarMusica(it); vista.seleccion = emptySet() },
            borrar = { apertura++; borrando = it },
            renombrar = { apertura++; renombrando = listOf(it) },
            detalles = { mirando = it },
            marcar = { lista, visto ->
                Avances(context).marcar(lista, visto)
                vista.seleccion = emptySet()
                recargar()
            },
        ),
    )
    borrando?.let { lista -> key(apertura) {
        BorrarVideos(lista) { borrados ->
            VideoActivity.cerrarSiMuestra(borrados)
            olvidarVideos(context, borrados)
            borrando = null
            if (borrados.isNotEmpty()) {
                vista.seleccion = emptySet()
                Toast.makeText(context, if (borrados.size == 1) "Video borrado" else "${borrados.size} videos borrados", Toast.LENGTH_SHORT).show()
            }
            recargar()
        }
    } }
    renombrando?.let { (v) -> key(apertura) { RenombrarVideo(v) { renombrando = null; recargar() } } }
    mirando?.let { v -> DetallesVideo(v) { mirando = null } }
    VentanaGuardando()
}

internal fun olvidarVideos(context: Context, borrados: List<Video>) {
    Avances(context).olvidar(borrados)
    borrados.forEach(::olvidarMiniatura)
}

private const val DURA_CLAQUETA_MS = 1_100L
private val MARGEN = 14.dp

internal fun escenaDeLaLista(conClaqueta: Boolean, sinAnimaciones: Boolean): MascotMood =
    if (conClaqueta && !sinAnimaciones) MascotMood.Clapper else MascotMood.Popcorn

@Composable
internal fun ListaDeVideos(vista: VistaVideos, acceso: AccesoVideos, videos: List<Video>?, avances: Map<Long, Avance>, a: AccionesLista) {
    val busqueda = vista.busqueda
    val enCarpeta = vista.carpeta
    val seccion = vista.seccion
    val ordenados = remember(videos, vista.orden, vista.alReves) { ordenar(videos.orEmpty(), vista.orden, vista.alReves) }
    val visibles = remember(ordenados, busqueda, enCarpeta, seccion) {
        val base = when {
            seccion == Seccion.Reels -> reelsDe(ordenados).filter { enCarpeta == null || it.carpeta == enCarpeta }
            enCarpeta != null -> ordenados.filter { it.carpeta == enCarpeta }
            else -> ordenados
        }
        filtrar(base, busqueda.orEmpty())
    }
    val elegidos = visibles.filter { it.id in vista.seleccion }
    val eligiendo = vista.seleccion.isNotEmpty()

    BackHandler(enCarpeta != null) { vista.carpeta = null }
    BackHandler(busqueda != null) { vista.busqueda = null }
    BackHandler(eligiendo) { vista.seleccion = emptySet() }

    fun alternar(v: Video) { vista.seleccion = if (v.id in vista.seleccion) vista.seleccion - v.id else vista.seleccion + v.id }
    fun elegidoDe(v: Video) = if (eligiendo) v.id in vista.seleccion else null
    fun tocar(lista: List<Video>, v: Video) { if (eligiendo) alternar(v) else a.abrir(lista, lista.indexOf(v), false) }
    // Desde la portada o «Seguir viendo», los botones de anterior y siguiente recorren la carpeta de ese video.
    fun tocarSuelto(v: Video, deCero: Boolean = false) {
        if (eligiendo) return alternar(v)
        val suya = if (v.esReel) reelsDe(ordenados) else ordenados.filter { it.carpeta == v.carpeta }
        a.abrir(suya, suya.indexOf(v), deCero)
    }

    val quieta = sinAnimaciones()
    var conClaqueta by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) { if (conClaqueta) { kotlinx.coroutines.delay(DURA_CLAQUETA_MS); conClaqueta = false } }

    val rueda = rememberLazyListState()
    val sitio = "$seccion|${vista.reelsPorCarpeta}|$enCarpeta|${busqueda != null}"
    val sitios = remember { HashMap<String, Pair<Int, Int>>() }
    var sitioAnterior by remember { mutableStateOf(sitio) }
    SideEffect {
        if (sitio != sitioAnterior) {
            sitios[sitioAnterior] = rueda.firstVisibleItemIndex to rueda.firstVisibleItemScrollOffset
            sitioAnterior = sitio
            val (i, corrido) = sitios[sitio] ?: (0 to 0)
            rueda.requestScrollToItem(i, corrido)
        }
    }
    val columnas = (LocalConfiguration.current.screenWidthDp / 150).coerceAtLeast(3)
    val cuadrosPorFila = if (anchoUtil() < 200f) 1 else (LocalConfiguration.current.screenWidthDp / 180).coerceAtLeast(2)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), rueda, contentPadding = PaddingValues(bottom = finDeLista() + if (eligiendo) 130.dp else 0.dp)) {
            item(key = "cabecera") {
                CabeceraVideos(vista, visibles, videos?.size, acceso != AccesoVideos.Nada, escenaDeLaLista(conClaqueta, quieta), a.volver)
            }
            if (acceso != AccesoVideos.Nada && enCarpeta == null) item(key = "secciones") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = MARGEN, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Seccion.entries.forEach { x -> Pill(x.nombre, x == seccion) { vista.seccion = x } }
                }
            }
            if (busqueda != null) item(key = "buscar") {
                val foco = remember { FocusRequester() }
                LaunchedEffect(Unit) { foco.requestFocus() }
                CampoTexto(busqueda, { vista.busqueda = it }, "Buscar videos", Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).focusRequester(foco), icono = Ico.Search)
            }
            if (acceso == AccesoVideos.Nada) {
                item(key = "permiso") {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(Ico.Video, "Para mostrar tus videos necesito tu permiso. No salen del teléfono.", mood = MascotMood.Searching)
                        PrimaryButton("Permitir", onClick = a.pedir)
                    }
                }
                return@LazyColumn
            }
            if (videos == null) {
                item(key = "cargando") { EmptyState(Ico.Video, "Buscando tus videos…", mood = MascotMood.Loading) }
                return@LazyColumn
            }
            if (acceso == AccesoVideos.Parte) item(key = "parte") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text("Solo ves los videos que elegiste.", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    SecondaryButton("Elegir más videos", Ico.Plus, onClick = a.pedir)
                }
            }
            fun filas(lista: List<Video>, alTocar: (Video) -> Unit = { tocar(lista, it) }) = items(lista, key = { it.id }) { v ->
                FilaVideo(v, avances[v.id], elegidoDe(v), opcionesDeFila(v, avances[v.id], a) { alternar(v) }, { alTocar(v) }, { alternar(v) })
            }
            fun cuadros(grupos: List<GrupoDeVideos>, deReels: Boolean = false) = items(grupos.chunked(cuadrosPorFila), key = { "c:" + it.first().carpeta }) { trozo ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    trozo.forEach { g -> CuadroCarpeta(g, Modifier.weight(1f).fillMaxHeight(), deReels) { vista.carpeta = g.carpeta } }
                    repeat(cuadrosPorFila - trozo.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            fun fila(clave: String, titulo: String, lista: List<Video>, verTodos: (() -> Unit)?, alTocar: (Video) -> Unit) = item(key = clave) {
                Column {
                    TituloDeFila(titulo, if (verTodos != null) plural(lista.size, "video", "videos") else null, verTodos)
                    FilaDeTarjetas(lista, avances, ::elegidoDe, alTocar, ::alternar)
                }
            }
            when {
                videos.isEmpty() -> item(key = "vacio") { VacioDeVideos("Todavía no hay videos", "Aquí saldrán los videos que grabes o guardes en el teléfono.") }
                seccion == Seccion.Reels && enCarpeta == null && videos.none { it.esReel } ->
                    item(key = "vacio") { VacioDeVideos("Todavía no hay reels", "Aquí saldrán solos los videos que grabes con el teléfono de pie.") }
                visibles.isEmpty() -> item(key = "vacio") { EmptyState(Ico.Video, "Ningún video se llama así.", mood = MascotMood.Searching) }
                // Quien busca un capítulo quiere poder pasar al siguiente, que no sale en lo buscado.
                busqueda != null && seccion != Seccion.Reels -> filas(visibles) { tocarSuelto(it) }
                busqueda != null || (enCarpeta != null && seccion != Seccion.Reels) -> filas(visibles)
                seccion == Seccion.Carpetas -> {
                    cuadros(porCarpeta(visibles))
                }
                seccion == Seccion.Reels -> {
                    if (enCarpeta == null) item(key = "comoReels") { SelectorDeReels(vista.reelsPorCarpeta) { vista.reelsPorCarpeta = it } }
                    if (vista.reelsPorCarpeta && enCarpeta == null) return@LazyColumn cuadros(porCarpeta(visibles), deReels = true)
                    item(key = "titulo") { TituloConOrden(plural(visibles.size, "video", "videos"), vista, fijo = "Recientes") }
                    items(visibles.chunked(columnas), key = { "r:" + it.first().id }) { trozo ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            trozo.forEach { v -> TarjetaVideo(v, avances[v.id], elegidoDe(v), Modifier.weight(1f).aspectRatio(0.6f), { tocar(visibles, v) }, { alternar(v) }) }
                            repeat(columnas - trozo.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                else -> {
                    val inicio = inicioDeVideos(ordenados, avances)
                    inicio.portada?.let { v ->
                        item(key = "portada") {
                            PortadaVideo(v, avances[v.id], elegidoDe(v), alVer = { tocarSuelto(v) }, alEmpezar = { tocarSuelto(v, deCero = true) }, alMantener = { alternar(v) })
                        }
                    }
                    if (inicio.seguir.isNotEmpty()) fila("seguir", "Seguir viendo", inicio.seguir, null) { tocarSuelto(it) }
                    if (inicio.reels.isNotEmpty()) fila("reels", "Reels", inicio.reels, { vista.seccion = Seccion.Reels }) { tocar(inicio.reels, it) }
                    if (inicio.carpetas.isNotEmpty()) {
                        item(key = "carpetas") { TituloDeFila("Carpetas", null, null) }
                        cuadros(inicio.carpetas)
                    }
                    if (inicio.lista.isNotEmpty()) {
                        item(key = "titulo") { TituloConOrden("Todos los videos", vista) }
                        filas(inicio.lista)
                    }
                }
            }
        }
        if (eligiendo) BarraDeElegidos(
            elegidos, a, alTodos = { vista.seleccion = visibles.map { it.id }.toSet() }, alSalir = { vista.seleccion = emptySet() },
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = (LocalAltoInferior.current - 6.dp).coerceAtLeast(4.dp)),
        )
    }
}

private fun opcionesDeFila(v: Video, avance: Avance?, a: AccionesLista, seleccionar: () -> Unit): List<Opcion> {
    val visto = avance?.terminado == true
    return listOf(
        Opcion("Compartir") { a.enviar(listOf(v)) },
        Opcion("Guardar como música") { a.musica(listOf(v)) },
        Opcion("Cambiar nombre") { a.renombrar(v) },
        Opcion("Detalles") { a.detalles(v) },
        Opcion(if (visto) "Marcar como no visto" else "Marcar como visto") { a.marcar(listOf(v), !visto) },
        Opcion("Seleccionar", elegir = seleccionar),
        Opcion("Borrar", peligro = true) { a.borrar(listOf(v)) },
    )
}

@Composable
private fun CabeceraVideos(vista: VistaVideos, visibles: List<Video>, cuantos: Int?, conAcceso: Boolean, escena: MascotMood, volver: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val enCarpeta = vista.carpeta
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ if (enCarpeta != null) vista.carpeta = null else volver() }, Modifier.size(48.dp)) { Icon(Ico.Back, "Volver", modifier = Modifier.size(20.dp)) }
        if (enCarpeta == null && anchoUtil() >= 250f) MascotTocable(escena, 42.dp, Modifier.padding(end = 8.dp))
        Row(Modifier.weight(1f).padding(start = 2.dp)) {
            TextoAjustado(if (enCarpeta != null) nombreDeCarpeta(enCarpeta) else "Videos", MaterialTheme.typography.headlineSmall, Modifier.weight(1f, fill = false).alignByBaseline())
            val cuenta = if (enCarpeta != null) visibles.size else cuantos
            if (cuenta != null && conAcceso) Text("$cuenta", Modifier.padding(start = 8.dp).alignByBaseline(), color = TextSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
        }
        if (!conAcceso) return@Row
        BotonCabecera(Ico.Search, "Buscar videos") { vista.busqueda = if (vista.busqueda == null) "" else null }
        Box {
            BotonCabecera(Ico.MenuDots, "Ordenar y elegir") { menu = true }
            MenuDeOrden(vista, menu, { menu = false }, conOrden = vista.seccion != Seccion.Reels) {
                if (visibles.isNotEmpty()) DropdownMenuItem({ Text("Seleccionar todo") }, onClick = {
                    if (vista.seccion == Seccion.Carpetas && enCarpeta == null && vista.busqueda == null) vista.seccion = Seccion.Todos
                    if (vista.seccion == Seccion.Reels && enCarpeta == null && vista.busqueda == null) vista.reelsPorCarpeta = false
                    vista.seleccion = visibles.map { it.id }.toSet()
                    menu = false
                })
            }
        }
    }
}

@Composable
private fun MenuDeOrden(vista: VistaVideos, abierto: Boolean, cerrar: () -> Unit, conOrden: Boolean = true, masOpciones: @Composable () -> Unit = {}) {
    DropdownMenu(abierto, cerrar, containerColor = CardHigh, shape = FormaCaja) {
        if (conOrden) Orden.entries.forEach { o ->
            DropdownMenuItem({ Text("Por " + o.nombre.lowercase()) }, onClick = { vista.orden = o; cerrar() }, trailingIcon = { if (vista.orden == o) Icon(Ico.Check, "Elegido", Modifier.size(16.dp)) })
        }
        if (conOrden) DropdownMenuItem({ Text("Invertir orden") }, onClick = { vista.alReves = !vista.alReves; cerrar() }, trailingIcon = { if (vista.alReves) Icon(Ico.Check, "Activado", Modifier.size(16.dp)) })
        masOpciones()
    }
}

/** Va en una sola pieza y más bajo que las pestañas de arriba, para que no parezcan las mismas repetidas. */
@Composable
private fun SelectorDeReels(porCarpeta: Boolean, alElegir: (Boolean) -> Unit) {
    val forma = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Row(Modifier.padding(horizontal = MARGEN, vertical = 6.dp).fillMaxWidth().clip(forma).background(Card).padding(3.dp).selectableGroup()) {
        for ((nombre, deCarpeta) in listOf("Todos" to false, "Carpetas" to true)) {
            val elegido = porCarpeta == deCarpeta
            Row(
                Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(if (elegido) CardTop else Color.Transparent)
                    .selectable(elegido, role = Role.RadioButton) { if (!elegido) alElegir(deCarpeta) }.heightIn(min = 42.dp).padding(horizontal = 6.dp)
                    .clearAndSetSemantics { contentDescription = if (deCarpeta) "Reels por carpetas" else "Todos los reels juntos" },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (deCarpeta) Ico.Folder else Ico.Video, null, tint = if (elegido) ArvikoBlueSoft else TextSoft, modifier = Modifier.padding(end = 7.dp).size(16.dp))
                TextoQueCabe(nombre, MaterialTheme.typography.labelLarge, color = if (elegido) TextMain else TextSoft, maxLineas = 1)
            }
        }
    }
}

@Composable
private fun TituloConOrden(titulo: String, vista: VistaVideos, fijo: String? = null) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TextoQueCabe(titulo, MaterialTheme.typography.titleMedium, Modifier.weight(1f))
        if (fijo != null) Text(fijo, Modifier.padding(horizontal = 10.dp, vertical = 14.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        else Box {
            Row(Modifier.clip(FormaFila).clickable(onClickLabel = "Ordenar") { menu = true }.heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(nombreDeOrden(vista.orden, vista.alReves), color = TextSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Icon(Ico.Down, null, tint = TextSoft, modifier = Modifier.padding(start = 4.dp).size(13.dp))
            }
            MenuDeOrden(vista, menu, { menu = false })
        }
    }
}

@Composable
private fun TituloDeFila(titulo: String, cuantos: String?, verTodos: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (verTodos != null) Modifier.clickable(onClickLabel = "Ver todos", onClick = verTodos) else Modifier).padding(top = 18.dp, bottom = 6.dp).heightIn(min = 44.dp).padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 11.dp).size(4.dp, 22.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).background(ArvikoBlue))
        TextoQueCabe(titulo, MaterialTheme.typography.titleLarge, Modifier.weight(1f), maxLineas = 1)
        if (cuantos != null) Text(cuantos, Modifier.padding(start = 8.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        if (verTodos != null) Icon(Ico.ArrowRight, "Ver todos", tint = TextSoft, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
}

@Composable
private fun VacioDeVideos(titulo: String, texto: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = if (estrecha()) 20.dp else 40.dp, vertical = if (ventanaBaja()) 12.dp else 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MascotTocable(MascotMood.Empty, if (cabeceraEstorba()) 96.dp else 150.dp)
        Spacer(Modifier.height(14.dp))
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(texto, Modifier.padding(top = 6.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun BarraDeElegidos(elegidos: List<Video>, a: AccionesLista, alTodos: () -> Unit, alSalir: () -> Unit, modifier: Modifier) {
    val hay = elegidos.isNotEmpty()
    Column(modifier.fillMaxWidth().clip(FormaCaja).background(CardHigh).pointerInput(Unit) { detectTapGestures { } }.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoQueCabe(plural(elegidos.size, "seleccionado", "seleccionados"), MaterialTheme.typography.titleSmall, Modifier.weight(1f).padding(start = 8.dp), TextMain)
            Box(Modifier.weight(1f).clip(FormaFila).clickable(onClick = alTodos).heightIn(min = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
                TextoQueCabe("Seleccionar todo", MaterialTheme.typography.labelLarge, color = ArvikoBlueSoft, textAlign = TextAlign.End)
            }
            IconButton(alSalir) { Icon(Ico.Close, "Cancelar", tint = TextSoft) }
        }
        Row(Modifier.fillMaxWidth()) {
            AccionDeElegidos("Compartir", Ico.Share, hay) { a.enviar(elegidos) }
            AccionDeElegidos("Música", Ico.Note, hay, descripcion = "Guardar como música") { a.musica(elegidos) }
            AccionDeElegidos("Visto", Ico.Ojo, hay) { a.marcar(elegidos, true) }
            AccionDeElegidos("No visto", Ico.OjoTachado, hay) { a.marcar(elegidos, false) }
            AccionDeElegidos("Borrar", Ico.Papelera, hay, RojoAviso) { a.borrar(elegidos) }
        }
    }
}

@Composable
private fun RowScope.AccionDeElegidos(nombre: String, icono: ImageVector, activa: Boolean, tono: Color = TextoBoton, descripcion: String? = null, alTocar: () -> Unit) {
    val color = if (activa) tono else TextSoft.copy(alpha = 0.45f)
    Column(
        Modifier.weight(1f).clip(FormaFila).clickable(enabled = activa, role = Role.Button, onClick = alTocar).heightIn(min = 52.dp).padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icono, descripcion, tint = color, modifier = Modifier.size(20.dp))
        TextoQueCabe(nombre, MaterialTheme.typography.labelMedium, Modifier.padding(top = 4.dp), color, textAlign = TextAlign.Center, maxLineas = 1)
    }
}
