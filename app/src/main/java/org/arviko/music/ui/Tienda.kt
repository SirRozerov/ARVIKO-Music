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
import org.arviko.music.data.Aspecto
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
        WaveSeekBar(0.45f, remember { FloatArray(96) { 0.25f + 0.7f * kotlin.math.abs(kotlin.math.sin(it / 4f) * kotlin.math.cos(it / 11f)) } }, false, false, Modifier.padding(top = 6.dp), {}, {})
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

private enum class PestanaTienda(val nombre: String) { Iconos("Iconos"), Aspectos("Aspectos"), Mios("Míos") }

@Composable
fun TiendaScreen(vm: MusicViewModel, onOpen: (Dest) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val cuenta by Monedas.cuenta.collectAsState()
    val aspecto by Monedas.aspecto.collectAsState()
    val icono by Monedas.icono.collectAsState()
    val songs by vm.songs.collectAsState()
    var pestana by rememberSaveable { mutableStateOf(PestanaTienda.Iconos) }
    var volverIcono by rememberSaveable { mutableStateOf(false) }
    val muestra = remember(songs) { songs.distinctBy { it.albumId to it.coverPath }.take(10) }
    val columnas = if (anchoUtil() / letraGrande() < 280f) 2 else if (anchoUtil() >= 600f) 5 else 3
    if (volverIcono) CambiarIcono(null) { volverIcono = false }
    Column {
        BackHeader("Tienda", { SaldoDeMonedas(); Spacer(Modifier.width(8.dp)) }, onBack)
        LazyVerticalGrid(
            GridCells.Fixed(columnas), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = finDeLista()),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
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
            fun iconos(todos: Boolean) {
                item(key = "icono de siempre") { Casilla("El de siempre", if (icono == null) "Puesto" else "Volver a este", icono == null, null, { if (icono != null) volverIcono = true }) { DibujoDeIcono(null, it) } }
                val van = IconoApp.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }) { n ->
                    val i = van[n]
                    Casilla(i.nombre, if (i == icono) "Puesto" else if (cuenta.tiene(i)) "Ya es tuyo" else null, i == icono, i.precio, { onOpen(Dest.VerPremio(i)) }) { DibujoDeIcono(i, it) }
                }
            }
            fun aspectos(todos: Boolean) {
                item(key = "aspecto de siempre") {
                    Casilla("El de siempre", if (aspecto == null) "Puesto" else "Volver a este", aspecto == null, null, { if (aspecto != null) { Monedas.ponerAspecto(null); Toast.makeText(context, "Volviste al aspecto de siempre", Toast.LENGTH_SHORT).show() } }) { MuestraDeAspecto(null, muestra, false, it) }
                }
                val van = Aspecto.entries.filter { todos || cuenta.tiene(it) }
                items(van.size, key = { van[it].clave }) { n ->
                    val a = van[n]
                    Casilla(a.nombre, if (a == aspecto) "Puesto" else if (cuenta.tiene(a)) "Ya es tuyo" else null, a == aspecto, a.precio, { onOpen(Dest.VerPremio(a)) }) { MuestraDeAspecto(a, muestra, false, it) }
                }
            }
            when (pestana) {
                PestanaTienda.Iconos -> iconos(true)
                PestanaTienda.Aspectos -> aspectos(true)
                PestanaTienda.Mios -> { titulo("Iconos"); iconos(false); titulo("Aspectos"); aspectos(false) }
            }
        }
    }
}

@Composable
private fun Casilla(nombre: String, estado: String?, puesto: Boolean, precio: Int?, alTocar: () -> Unit, dibujo: @Composable (Modifier) -> Unit) = Column(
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
    val puesto = premio == aspecto || premio == icono
    val quedan = cuenta.saldo - premio.precio
    val muestra = remember(songs) { songs.distinctBy { it.albumId to it.coverPath }.take(10) }
    // Tumbado y con la letra grande, una fila más abajo dejaría sin sitio al botón de canjear.
    val cabeFijo = LocalConfiguration.current.let { it.screenHeightDp / it.fontScale } >= 420f
    val cuentas: @Composable () -> Unit = {
        if (!suyo) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                Text(premio.detalle, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text("Cambia el fondo, los botones, la barra y el traje de ARVIKO. Puedes volver al de siempre cuando quieras.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            } else if (premio is IconoApp) {
                Box(Modifier.fillMaxWidth().padding(vertical = 26.dp), contentAlignment = Alignment.Center) { DibujoDeIcono(premio, Modifier.fillMaxWidth(0.5f).widthIn(max = 200.dp)) }
                Text("Así se verá la app en tu pantalla de inicio", style = MaterialTheme.typography.titleMedium)
                Text("La forma del borde la pone tu teléfono. Puedes volver al icono de siempre cuando quieras.", Modifier.padding(top = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            }
            if (!cabeFijo) { Spacer(Modifier.height(16.dp)); cuentas() }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = LocalAltoInferior.current + 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cabeFijo) cuentas()
            if (premio is Aspecto && !suyo) SecondaryButton(if (prueba?.aspecto == premio) "Dejar de probar" else "Probar 1 minuto", null, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { if (prueba?.aspecto == premio) Monedas.dejarDeProbar() else Monedas.probar(premio) }
            if (!suyo) Button(
                {
                    if (Monedas.canjear(premio)) {
                        if (premio is Aspecto) { Monedas.ponerAspecto(premio); Toast.makeText(context, "«${premio.nombre}» ya es tuyo y lo tienes puesto", Toast.LENGTH_LONG).show() }
                        else { Toast.makeText(context, "«${premio.nombre}» ya es tuyo", Toast.LENGTH_SHORT).show(); cambiando = true }
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = quedan >= 0, shape = FormaBoton,
                colors = ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = SobreBoton, disabledContainerColor = CardHigh, disabledContentColor = TextSoft),
            ) {
                Text("Canjear por", style = MaterialTheme.typography.labelLarge)
                Moneda(19.dp, Modifier.padding(horizontal = 8.dp))
                Text("${premio.precio}", style = MaterialTheme.typography.labelLarge)
            } else if (puesto) SecondaryButton("Volver al de siempre", null, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                if (premio is Aspecto) Monedas.ponerAspecto(null) else cambiando = true
            } else PrimaryButton(if (premio is Aspecto) "Ponérmelo" else "Usar este icono", Ico.Check, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                if (premio is Aspecto) Monedas.ponerAspecto(premio) else cambiando = true
            }
        }
    }
}

/** Sigue a la persona por toda la app mientras prueba un aspecto. */
@Composable
fun AvisoDePrueba() {
    val context = LocalContext.current
    val prueba by Monedas.prueba.collectAsState()
    var ultima by remember { mutableStateOf<org.arviko.music.data.Prueba?>(null) }
    var segundos by remember { mutableIntStateOf(60) }
    LaunchedEffect(prueba) {
        val p = prueba
        val antes = ultima
        ultima = p ?: ultima
        if (p == null) {
            if (antes != null && android.os.SystemClock.elapsedRealtime() >= antes.hasta) Toast.makeText(context, "Se acabó la prueba. Volviste a tu aspecto.", Toast.LENGTH_LONG).show()
            ultima = null
            return@LaunchedEffect
        }
        while (true) { segundos = ((p.hasta - android.os.SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceIn(0, 60); delay(500) }
    }
    AnimatedVisibility(prueba != null) {
        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp).fillMaxWidth().clip(FormaCaja).background(AzulHondo).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Probando «${prueba?.aspecto?.nombre.orEmpty()}» · $segundos s", Modifier.weight(1f), color = TextMain, style = MaterialTheme.typography.bodyMedium)
            TextButton(Monedas::dejarDeProbar, Modifier.heightIn(min = 44.dp)) { Text("Dejar", color = ArvikoBlueSoft) }
        }
    }
}
