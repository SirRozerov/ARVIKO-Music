package org.arviko.music.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.R
import org.arviko.music.data.Accesorio
import org.arviko.music.data.Aspecto
import org.arviko.music.data.FechaDeInternet
import org.arviko.music.data.hoySegunElTelefono
import org.arviko.music.data.LetraApp
import org.arviko.music.data.OndaApp
import org.arviko.music.data.Sitio
import org.arviko.music.data.IconoApp
import org.arviko.music.data.Iconos
import org.arviko.music.data.Monedas
import org.arviko.music.data.Premio
import org.arviko.music.data.Song

internal fun textoDeMonedas(n: Int) = if (n < 100_000) "$n" else "${n / 1000} mil"

@Composable
fun SaldoDeMonedas(alTocar: (() -> Unit)? = null) {
    val saldo by Monedas.saldo.collectAsState(Monedas.cuenta.value.saldo)
    val p = LocalPaleta.current
    Row(
        Modifier.padding(horizontal = 4.dp).clip(CircleShape).background(p.avisoFondo).then(if (alTocar != null) Modifier.clickable(onClickLabel = "Abrir la tienda", onClick = alTocar) else Modifier)
            .heightIn(min = 34.dp).padding(start = 7.dp, end = 11.dp).semantics(mergeDescendants = true) { contentDescription = plural(saldo, "moneda", "monedas") },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Moneda(19.dp)
        Text(textoDeMonedas(saldo), Modifier.padding(start = 6.dp).clearAndSetSemantics { }, color = p.avisoTexto, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun TarjetaMonedas(alTocar: () -> Unit) {
    val hoy by Monedas.ganadasHoy.collectAsState(0)
    Row(
        Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).pulsable()
            .clickable(onClickLabel = "Abrir la tienda", onClick = alTocar).heightIn(min = 62.dp).padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Moneda(44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            TextoQueCabe(if (hoy == 0) "Gana monedas con tu música" else "Hoy ganaste ${plural(hoy, "moneda", "monedas")}", MaterialTheme.typography.titleSmall)
            TextoQueCabe("Una por cada minuto que escuchas", MaterialTheme.typography.bodySmall, color = TextSoft)
        }
        Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
    }
}

/** Aviso del reproductor mientras algo suena con el volumen en cero. */
@Composable
internal fun MonedasEnPausa(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Moneda(34.dp, enPausa = true)
    Column(Modifier.padding(start = 12.dp)) {
        Text("Monedas en pausa", color = TextMain, style = MaterialTheme.typography.titleSmall)
        Text("El volumen está en cero", color = TextSoft, style = MaterialTheme.typography.bodySmall)
    }
}

internal fun dibujoDe(i: IconoApp): Int = when (i) {
    IconoApp.Vinilo -> R.drawable.icono_vinilo; IconoApp.Casete -> R.drawable.icono_casete; IconoApp.Neon -> R.drawable.icono_neon
    IconoApp.Tribal -> R.drawable.icono_tribal; IconoApp.Gatito -> R.drawable.icono_gatito; IconoApp.Malecon -> R.drawable.icono_malecon
    IconoApp.Consola -> R.drawable.icono_consola; IconoApp.Astronauta -> R.drawable.icono_astronauta; IconoApp.Selva -> R.drawable.icono_selva
    IconoApp.ReyDeOro -> R.drawable.icono_reydeoro; IconoApp.Cuaderno -> R.drawable.icono_cuaderno; IconoApp.Superheroe -> R.drawable.icono_superheroe
    IconoApp.Guajiro -> R.drawable.icono_guajiro; IconoApp.Fuego -> R.drawable.icono_fuego; IconoApp.Invierno -> R.drawable.icono_invierno
    IconoApp.Fantasma -> R.drawable.icono_fantasma; IconoApp.Calavera -> R.drawable.icono_calavera; IconoApp.Pirata -> R.drawable.icono_pirata
    IconoApp.Primavera -> R.drawable.icono_primavera; IconoApp.Limpio -> R.drawable.icono_limpio
}

/** El dibujo de un icono trae un margen que Android recorta: aquí se recorta igual para enseñar lo que se verá. */
@Composable
private fun DibujoDeIcono(i: IconoApp?, modifier: Modifier) = Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(24)).background(Color.Black)) {
    val grande = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
    if (i != null) Image(painterResource(dibujoDe(i)), null, grande, contentScale = ContentScale.Fit)
    else { Image(painterResource(R.drawable.ic_launcher_background), null, grande); Image(painterResource(R.drawable.ic_launcher_foreground), null, grande) }
}

private val DeMentira = Song(-99, "Café con lluvia", "Trío Azotea", "Azotea", 0, 204_000, 0, "")

/** Una pantalla de la app dibujada en pequeño con las piezas de verdad, para que la muestra no prometa lo que luego no es. */
@Composable
internal fun MuestraDeAspecto(a: Aspecto?, canciones: List<Song>, lista: Boolean, modifier: Modifier) {
    val base = remember(a) { a?.let(::paletaDe) }
    val color = acentoElegido()
    val fondo by org.arviko.music.data.Settings.fondo.collectAsState()
    val paleta = base ?: remember(color, fondo) { paletaDe(fondo, color) }
    BoxWithConstraints(modifier.aspectRatio(360f / 740f).clip(RoundedCornerShape(12.dp)).clearAndSetSemantics { }) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * (maxWidth.value / 360f), 1f)) {
            ConPaleta(if (lista) paleta else paleta.paraReproductor()) {
                Box(Modifier.fillMaxSize()) {
                    FondoDeApp(if (lista) SitioDecorado.Lista else SitioDecorado.Reproductor, Modifier.fillMaxSize())
                    if (lista) MuestraDeLista(canciones) else MuestraDeReproductor(canciones.firstOrNull() ?: DeMentira)
                }
            }
        }
    }
}

@Composable
private fun MuestraDeReproductor(song: Song) {
    val p = LocalPaleta.current
    val forma = p.aspecto?.let(::formaDePortada) ?: RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxSize().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 98.dp)) {
            Box(Modifier.padding(top = 72.dp).marcoDePortada(p)) { CoverFill(song, 360, Modifier.size(300.dp), forma) }
            Mascot(MascotMood.Headphones, 84.dp, Modifier.padding(start = dondeSePara(p.aspecto, 300f, 0f).dp))
        }
        Text(song.title, Modifier.fillMaxWidth().padding(top = 30.dp), color = p.texto, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
        Text(song.artist, Modifier.fillMaxWidth(), color = p.textoSuave, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        WaveSeekBar({ 0.45f }, remember { FloatArray(96) { 0.25f + 0.7f * kotlin.math.abs(kotlin.math.sin(it / 4f) * kotlin.math.cos(it / 11f)) } }, false, false, Modifier.padding(top = 6.dp), {}, {})
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.Prev, null, tint = p.fuerte, modifier = Modifier.size(28.dp))
            PlayPauseButton(true, 72, icono = 28) {}
            Icon(Ico.Next, null, tint = p.fuerte, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun MuestraDeLista(canciones: List<Song>) {
    val p = LocalPaleta.current
    val filas = canciones.ifEmpty { listOf(DeMentira) }
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pistas", Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp), color = p.texto, style = MaterialTheme.typography.headlineSmall)
        PrimaryButton("Mezclar", Ico.Shuffle, Modifier.heightIn(min = 46.dp)) {}
        repeat(10) { i ->
            val s = filas[i % filas.size]
            Row(Modifier.fillMaxWidth().clip(FormaFila).background(if (i == 0) p.acentoHondo else p.card).bordeDeFila().padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(s, 42.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(s.title, color = if (i == 0) p.acentoSuave else p.texto, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(s.artist, color = p.textoSuave, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                Icon(if (i == 0) Ico.Heart else Ico.HeartOutline, null, tint = if (i == 0) p.acentoClaro else p.iconoTenue, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private enum class PestanaTienda(val nombre: String) { Aspectos("Aspectos"), Temporada("Temporada"), Letras("Letras"), Ondas("Ondas"), Accesorios("Accesorios"), Iconos("Iconos"), Mios("Míos") }

@Composable
fun TiendaScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) = Tienda(vm, PestanaTienda.Aspectos, onOpen, onBack)

/** La tienda abierta encima de otra ventana, en las letras: al cerrarla se sigue donde se estaba. */
@Composable
fun TiendaDeLetras(vm: MusicViewModel, alCerrar: () -> Unit) {
    var visita by remember { mutableStateOf<Dest?>(null) }
    val guardado = rememberSaveableStateHolder()
    fun volver() { if (visita == null) alCerrar() else visita = null }
    Dialog(::volver, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        VolumenEnVentana()
        BarrasDelSistema((LocalView.current.parent as? DialogWindowProvider)?.window)
        Box(Modifier.fillMaxSize().background(Black).windowInsetsPadding(WindowInsets.safeDrawing)) {
            CompositionLocalProvider(LocalAltoInferior provides 0.dp) {
                when (val d = visita) {
                    is Dest.VerPremio -> PremioScreen(vm, d.premio, ::volver)
                    Dest.Regalos -> RegalosScreen(::volver)
                    else -> guardado.SaveableStateProvider("tienda") { Tienda(vm, PestanaTienda.Letras, { visita = it }, ::volver) }
                }
            }
        }
    }
}

@Composable
private fun Tienda(vm: MusicViewModel, primera: PestanaTienda, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val cuenta by Monedas.cuenta.collectAsState()
    val aspecto by Monedas.aspecto.collectAsState()
    val icono by Monedas.icono.collectAsState()
    val songs by vm.songs.collectAsState()
    val letra by Monedas.letra.collectAsState()
    val onda by Monedas.onda.collectAsState()
    val accesorios by Monedas.accesorios.collectAsState()
    val hoy = remember { hoySegunElTelefono() }
    var pestana by rememberSaveable { mutableStateOf(primera) }
    var volverIcono by rememberSaveable { mutableStateOf(false) }
    val conTelon = rememberTelon()
    val muestra = remember(songs) { songs.distinctBy { it.albumId to it.coverPath }.take(10) }
    val columnas = if (anchoUtil() / letraGrande() < 280f) 2 else if (anchoUtil() >= 600f) 5 else 3
    if (volverIcono) CambiarIcono(null) { volverIcono = false }
    Column {
        BackHeader("Tienda", { SaldoDeMonedas(); Spacer(Modifier.width(8.dp)) }, onBack)
        LazyVerticalGrid(
            GridCells.Fixed(columnas), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "regalos", span = { GridItemSpan(maxLineSpan) }) { FilaDeRegalos { onOpen(Dest.Regalos) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.fillMaxWidth().clip(FormaCaja).background(AzulHondo).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mascot(MascotMood.Greeting, 58.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("Ponle otra cara a tu app", color = TextMain, style = MaterialTheme.typography.titleMedium)
                            Text("Se paga solo con monedas, nunca con dinero.", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PestanaTienda.entries.forEach { p -> Pill(p.nombre, p == pestana) { pestana = p } } }
                }
            }
            fun titulo(t: String) = item(key = t, span = { GridItemSpan(maxLineSpan) }) { Text(t, style = MaterialTheme.typography.titleMedium) }
            fun nota(t: String) = item(key = t, span = { GridItemSpan(maxLineSpan) }) { Text(t, color = TextSoft, style = MaterialTheme.typography.bodySmall) }
            fun iconos(todos: Boolean) {
                item(key = "icono de siempre") { Casilla("El de siempre", if (icono == null) "Puesto" else "Volver a este", icono == null, null, { if (icono != null) volverIcono = true }) { DibujoDeIcono(null, it) } }
                val van = IconoApp.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }, contentType = { van[it]::class }) { n ->
                    val i = van[n]
                    Casilla(i.nombre, if (i == icono) "Puesto" else if (cuenta.tiene(i)) "Ya es tuyo" else null, i == icono, i.precio, { onOpen(Dest.VerPremio(i)) }) { DibujoDeIcono(i, it) }
                }
            }
            fun aspectos(van: List<Aspecto>) {
                item(key = "aspecto de siempre") {
                    Casilla("El de siempre", if (aspecto == null) "Puesto" else "Volver a este", aspecto == null, null, { if (aspecto != null) { conTelon { Monedas.ponerAspecto(null) }; Toast.makeText(context, "Volviste al aspecto de siempre", Toast.LENGTH_SHORT).show() } }) { MuestraDeAspecto(null, muestra, false, it) }
                }
                items(van.size, key = { van[it].clave }, contentType = { van[it]::class }) { n ->
                    val a = van[n]
                    Casilla(a.nombre, if (a == aspecto) "Puesto" else if (cuenta.tiene(a)) "Ya es tuyo" else null, a == aspecto, a.precio, nota = a.temporada?.aviso(hoy), alTocar = { onOpen(Dest.VerPremio(a)) }) { MuestraDeAspecto(a, muestra, false, it) }
                }
            }
            fun estado(p: Premio, puesto: Boolean) = if (puesto) "Puesto" else if (cuenta.tiene(p)) "Ya es tuyo" else null
            fun deSiempre(clave: String, puesto: Boolean, quitar: () -> Unit, nombre: String = "La de siempre", dibujo: @Composable (Modifier) -> Unit) =
                item(key = clave) { Casilla(nombre, if (puesto) "Puesta" else "Volver a esta", puesto, null, { if (!puesto) quitar() }, dibujo = dibujo) }
            fun letras(todos: Boolean) {
                deSiempre("letra de siempre", letra == null, { conTelon { Monedas.ponerLetra(null) } }) { MuestraDeLetra(null, it) }
                val van = LetraApp.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }, contentType = { van[it]::class }) { n -> van[n].let { l -> Casilla(l.nombre, estado(l, l == letra), l == letra, l.precio, { onOpen(Dest.VerPremio(l)) }) { MuestraDeLetra(l, it) } } }
            }
            fun ondas(todos: Boolean) {
                deSiempre("onda de siempre", onda == null, { Monedas.ponerOnda(null) }) { MuestraDeOndaDeSiempre(it) }
                val van = OndaApp.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }, contentType = { van[it]::class }) { n -> van[n].let { o -> Casilla(o.nombre, estado(o, o == onda), o == onda, o.precio, { onOpen(Dest.VerPremio(o)) }) { CasillaDeOnda(it) { m -> MuestraDeOnda(o, false, m) } } } }
            }
            fun accesorios(todos: Boolean) {
                item(key = "sin accesorios") { Casilla("Ninguno", if (accesorios.isEmpty()) "Puesto" else "Quitar todos", accesorios.isEmpty(), null, { Monedas.quitarAccesorios() }) { MuestraDeAccesorio(null, it) } }
                val van = Accesorio.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }, contentType = { van[it]::class }) { n -> van[n].let { a -> Casilla(a.nombre, estado(a, a in accesorios), a in accesorios, a.precio, { onOpen(Dest.VerPremio(a)) }) { MuestraDeAccesorio(a, it) } } }
            }
            when (pestana) {
                PestanaTienda.Temporada -> { nota("Solo se consiguen en sus días y vuelven cada año. Lo que consigues es tuyo para siempre."); aspectos(Aspecto.entries.filter { it.temporada != null }.sortedBy { it.temporada!!.faltan(hoy) }) }
                PestanaTienda.Letras -> letras(true)
                PestanaTienda.Ondas -> ondas(true)
                PestanaTienda.Accesorios -> { nota("Uno en la cabeza, uno en la cara y otro en el cuerpo, los tres a la vez."); accesorios(true) }
                PestanaTienda.Iconos -> iconos(true)
                PestanaTienda.Aspectos -> aspectos(Aspecto.entries.filter { it.temporada == null })
                PestanaTienda.Mios -> { titulo("Aspectos"); aspectos(Aspecto.entries.filter { cuenta.tiene(it) }); titulo("Letras"); letras(false); titulo("Ondas"); ondas(false); titulo("Accesorios"); accesorios(false); titulo("Iconos"); iconos(false) }
            }
        }
    }
}

@Composable
private fun MuestraDeLetra(l: LetraApp?, modifier: Modifier) = Box(modifier.aspectRatio(1.25f).clip(RoundedCornerShape(14.dp)).background(Card), contentAlignment = Alignment.Center) {
    val a = LocalPaleta.current.aspecto
    TextoQueCabe("Asere", remember(a, l) { tipografia(a, l) }.headlineMedium, Modifier.padding(horizontal = 6.dp), color = TextMain, textAlign = TextAlign.Center)
}

@Composable
private fun CasillaDeOnda(modifier: Modifier, dibujo: @Composable (Modifier) -> Unit) = Box(modifier.aspectRatio(1.25f).clip(RoundedCornerShape(14.dp)).background(Card).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
    // Se dibuja con el tamaño del reproductor y se encoge entera: en una casilla estrecha las piezas saldrían apretadas.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * maxWidth.value / 190f, 1f)) { dibujo(Modifier.width(190.dp).height(50.dp)) }
    }
}

@Composable
private fun MuestraDeOndaDeSiempre(modifier: Modifier) = CasillaDeOnda(modifier) { m ->
    CompositionLocalProvider(LocalOnda provides null) { WaveSeekBar({ 0.55f }, NIVELES_DE_MUESTRA, false, false, m, {}, {}) }
}

private val NIVELES_DE_MUESTRA = FloatArray(96) { 0.25f + 0.7f * kotlin.math.abs(kotlin.math.sin(it / 4f) * kotlin.math.cos(it / 11f)) }

@Composable
private fun MuestraDeAccesorio(a: Accesorio?, modifier: Modifier) = Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Card).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { ArvikoQuieto(maxWidth * .8f, setOfNotNull(a)) }
}

@Composable
private fun Casilla(nombre: String, estado: String?, puesto: Boolean, precio: Int?, alTocar: () -> Unit, nota: String? = null, dibujo: @Composable (Modifier) -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = alTocar).padding(2.dp)
        .semantics(mergeDescendants = true) { stateDescription = estado ?: "Cuesta ${plural(precio ?: 0, "moneda", "monedas")}" },
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.fillMaxWidth().then(if (puesto) Modifier.border(3.dp, ArvikoBlueLight, RoundedCornerShape(22.dp)) else Modifier).padding(6.dp)) {
        dibujo(Modifier.fillMaxWidth())
        // La muestra lleva botones de verdad: esta capa los tapa para que el toque sea de la casilla.
        Box(Modifier.matchParentSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = alTocar).clearAndSetSemantics { })
    }
    TextoQueCabe(nombre, MaterialTheme.typography.titleSmall, Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
    if (estado != null) TextoQueCabe(estado, MaterialTheme.typography.labelMedium, color = if (puesto) ArvikoBlueSoft else TextSoft, textAlign = TextAlign.Center)
    else Row(verticalAlignment = Alignment.CenterVertically) {
        Moneda(17.dp)
        Text("$precio", Modifier.padding(start = 5.dp).clearAndSetSemantics { }, color = TextMain, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
    }
    if (nota != null && estado == null) TextoQueCabe(nota, MaterialTheme.typography.labelMedium, color = ArvikoBlueSoft, textAlign = TextAlign.Center)
}

/** Android tarda en repintar el inicio, y algunos teléfonos mueven el icono o cierran la app: se avisa antes. */
@Composable
private fun CambiarIcono(nuevo: IconoApp?, alCerrar: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var cambiando by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = alCerrar, containerColor = CardHigh,
        title = { Text("¿Cambiar el icono?") },
        text = { Text("En algunos teléfonos el icono cambia de sitio en la pantalla de inicio, o la app se cierra un momento. Tu música y tus listas no se tocan.", Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton({
                cambiando = true
                ambito.launch {
                    val antes = Monedas.icono.value
                    // Se anota antes de cambiarlo: si Android cierra la app justo ahí, al volver sabe cuál toca.
                    Monedas.anotarIcono(nuevo)
                    val bien = withContext(Dispatchers.IO) { Iconos.poner(context, nuevo) }
                    if (!bien) Monedas.anotarIcono(antes)
                    Toast.makeText(context, if (bien) "Icono cambiado. Puede tardar unos segundos en verse." else "Este teléfono no dejó cambiar el icono", Toast.LENGTH_LONG).show()
                    alCerrar()
                }
            }, enabled = !cambiando) { Text("Cambiar") }
        },
        dismissButton = { TextButton(alCerrar) { Text("Ahora no") } },
    )
}

@Composable
fun PremioScreen(vm: MusicViewModel, premio: Premio, onBack: () -> Unit) {
    val context = LocalContext.current
    val cuenta by Monedas.cuenta.collectAsState()
    val aspecto by Monedas.aspecto.collectAsState()
    val prueba by Monedas.prueba.collectAsState()
    val icono by Monedas.icono.collectAsState()
    val songs by vm.songs.collectAsState()
    var cambiando by rememberSaveable { mutableStateOf(false) }
    val suyo = cuenta.tiene(premio)
    val letra by Monedas.letra.collectAsState()
    val onda by Monedas.onda.collectAsState()
    val accesorios by Monedas.accesorios.collectAsState()
    val puesto = premio == aspecto || premio == icono || premio == letra || premio == onda || premio in accesorios
    val quedan = cuenta.saldo - premio.precio
    val hoy = remember { hoySegunElTelefono() }
    val temporada = (premio as? Aspecto)?.temporada
    // El reloj del teléfono solo decide si se enseña el botón; antes de cobrar se pregunta la fecha a internet.
    val enFecha = temporada?.abierta(hoy) != false
    var comprobando by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    val conTelon = rememberTelon()
    fun poner(si: Boolean) = when (premio) {
        is Aspecto -> conTelon { Monedas.ponerAspecto(premio.takeIf { si }) }
        is LetraApp -> conTelon { Monedas.ponerLetra(premio.takeIf { si }) }
        is OndaApp -> Monedas.ponerOnda(premio.takeIf { si })
        is Accesorio -> Monedas.ponerAccesorio(premio, si)
        is IconoApp -> cambiando = true
    }
    val muestra = remember(songs) { songs.distinctBy { it.albumId to it.coverPath }.take(10) }
    // Tumbado y con la letra grande, una fila más abajo dejaría sin sitio al botón de canjear.
    val cabeFijo = LocalConfiguration.current.let { it.screenHeightDp / it.fontScale } >= 420f
    val cuentas: @Composable () -> Unit = {
        if (!suyo && enFecha) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (quedan >= 0) "Te quedarán" else "Te faltan", Modifier.weight(1f), color = TextSoft, style = MaterialTheme.typography.bodyLarge)
            Moneda(18.dp)
            Text(textoDeMonedas(kotlin.math.abs(quedan)), Modifier.padding(start = 7.dp), color = TextMain, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (cambiando && premio is IconoApp) CambiarIcono(premio.takeIf { !puesto }) { cambiando = false }
    Column(Modifier.fillMaxSize()) {
        BackHeader(premio.nombre, { SaldoDeMonedas(); Spacer(Modifier.width(8.dp)) }, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (premio is Aspecto) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                    for (lista in listOf(false, true)) Box(Modifier.weight(1f, fill = false).widthIn(max = 220.dp)) {
                        MuestraDeAspecto(premio, muestra, lista, Modifier.fillMaxWidth())
                        Box(Modifier.matchParentSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }.clearAndSetSemantics { })
                    }
                }
                premio.temporada?.let { t -> Text("${t.fechas} · ${if (suyo) "Ya es tuyo para siempre" else t.aviso(hoy)}", Modifier.padding(top = 14.dp).clip(RoundedCornerShape(50)).background(CardHigh).padding(horizontal = 14.dp, vertical = 7.dp), color = ArvikoBlueSoft, style = MaterialTheme.typography.labelLarge) }
                Text(premio.detalle, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text("Cambia el fondo, los botones, la barra y el traje de ARVIKO. Puedes volver al de siempre cuando quieras.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            } else if (premio is IconoApp) {
                Box(Modifier.fillMaxWidth().padding(vertical = 26.dp), contentAlignment = Alignment.Center) { DibujoDeIcono(premio, Modifier.fillMaxWidth(0.5f).widthIn(max = 200.dp)) }
                Text("Así se verá la app en tu pantalla de inicio", style = MaterialTheme.typography.titleMedium)
                Text("La forma del borde la pone tu teléfono. Puedes volver al icono de siempre cuando quieras.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            }
            if (premio is LetraApp) {
                val t = remember(aspecto, premio) { tipografia(aspecto, premio) }
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(FormaCaja).background(Card).padding(horizontal = 18.dp, vertical = 20.dp)) {
                    Text(muestra.firstOrNull()?.title ?: DeMentira.title, style = t.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(muestra.firstOrNull()?.artist ?: DeMentira.artist, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("Mañana, ¿qué escuchamos?", Modifier.padding(top = 18.dp), style = t.titleLarge)
                    Text("ABC ÑÁÉÍÓÚ abc 0123456789", Modifier.padding(top = 6.dp), color = TextSoft, style = t.titleLarge)
                }
                Text("Para los títulos y la letra de las canciones", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text("Las listas y los ajustes siguen con la letra de siempre, que se lee mejor en pequeño.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            } else if (premio is OndaApp) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(FormaCaja).background(Card).padding(horizontal = 20.dp, vertical = 44.dp).clearAndSetSemantics { }) { MuestraDeOnda(premio, true, Modifier.fillMaxWidth().height(50.dp)) }
                Text("El avance de la canción, a tu manera", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text("Se toca y se arrastra igual que siempre. Se ve en el reproductor, con cualquier aspecto.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            } else if (premio is Accesorio) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(FormaCaja).background(Card).padding(top = 40.dp, bottom = 14.dp), contentAlignment = Alignment.Center) { Mascot(MascotMood.Dancing, 150.dp, prendas = accesorios.filterTo(LinkedHashSet()) { it.sitio != premio.sitio } + premio) }
                Text("Se lo pone ARVIKO en toda la app", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text("Va en ${when (premio.sitio) { Sitio.Cabeza -> "la cabeza"; Sitio.Cara -> "la cara"; Sitio.Cuerpo -> "el cuerpo" }} y se puede llevar con los de los otros sitios. También sale al compartir.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            }
            if (!cabeFijo) { Spacer(Modifier.height(16.dp)); cuentas() }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = LocalAltoInferior.current + 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cabeFijo) cuentas()
            if (premio !is IconoApp && !suyo) SecondaryButton(if (prueba?.premio == premio) "Dejar de probar" else "Probar 1 minuto", null, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { conTelon { if (prueba?.premio == premio) Monedas.dejarDeProbar() else Monedas.probar(premio) } }
            if (!suyo && !enFecha) Text("${temporada!!.aviso(hoy)}. Junta tus monedas para ese día.", Modifier.fillMaxWidth().padding(vertical = 10.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            else if (!suyo) Button(
                {
                    fun entregar(dia: java.time.LocalDate? = null) = if (Monedas.canjear(premio, dia)) {
                        if (premio !is IconoApp) { poner(true); Toast.makeText(context, "«${premio.nombre}» ya es tuyo y lo tienes puesto", Toast.LENGTH_LONG).show() }
                        else { Toast.makeText(context, "«${premio.nombre}» ya es tuyo", Toast.LENGTH_SHORT).show(); cambiando = true }
                    } else Unit
                    if (temporada == null) entregar() else ambito.launch {
                        comprobando = true
                        val dia = FechaDeInternet.hoy()
                        comprobando = false
                        when {
                            dia == null -> Toast.makeText(context, "Conéctate un momento para comprobar la fecha", Toast.LENGTH_LONG).show()
                            !temporada.abierta(dia) -> Toast.makeText(context, "Hoy no es su fecha. ${temporada.aviso(dia)}", Toast.LENGTH_LONG).show()
                            else -> entregar(dia)
                        }
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = quedan >= 0 && !comprobando, shape = FormaBoton,
                colors = ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = SobreBoton, disabledContainerColor = CardHigh, disabledContentColor = TextSoft),
            ) {
                if (comprobando) Text("Comprobando la fecha…", style = MaterialTheme.typography.labelLarge) else {
                Text("Canjear por", style = MaterialTheme.typography.labelLarge)
                Moneda(19.dp, Modifier.padding(horizontal = 8.dp))
                Text("${premio.precio}", style = MaterialTheme.typography.labelLarge)
                }
            } else if (puesto) SecondaryButton(when (premio) { is Accesorio -> "Quitárselo"; is LetraApp, is OndaApp -> "Volver a la de siempre"; else -> "Volver al de siempre" }, null, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                poner(false)
            } else PrimaryButton(when (premio) { is Aspecto -> "Ponérmelo"; is IconoApp -> "Usar este icono"; is Accesorio -> "Ponérselo a ARVIKO"; else -> "Usarla" }, Ico.Check, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                poner(true)
            }
        }
    }
}

/** Sigue a la persona por toda la app mientras prueba algo de la tienda. */
@Composable
fun AvisoDePrueba() {
    val context = LocalContext.current
    val conTelon = rememberTelon()
    val prueba by Monedas.prueba.collectAsState()
    var ultima by remember { mutableStateOf<org.arviko.music.data.Prueba?>(null) }
    var segundos by remember { mutableIntStateOf(60) }
    LaunchedEffect(prueba) {
        val p = prueba
        val antes = ultima
        ultima = p ?: ultima
        if (p == null) {
            if (antes != null && android.os.SystemClock.elapsedRealtime() >= antes.hasta) Toast.makeText(context, "Se acabó la prueba. Todo vuelve a estar como lo tenías.", Toast.LENGTH_LONG).show()
            ultima = null
            return@LaunchedEffect
        }
        while (true) { segundos = ((p.hasta - android.os.SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceIn(0, 60); delay(500) }
    }
    AnimatedVisibility(prueba != null) {
        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp).fillMaxWidth().clip(FormaCaja).background(AzulHondo).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Probando «${prueba?.premio?.nombre.orEmpty()}» · $segundos s", Modifier.weight(1f), color = TextMain, style = MaterialTheme.typography.bodyMedium)
            TextButton({ conTelon { Monedas.dejarDeProbar() } }, Modifier.heightIn(min = 44.dp)) { Text("Dejar", color = ArvikoBlueSoft) }
        }
    }
}
