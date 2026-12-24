package org.arviko.music.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.random.Random

val FormaCaja = RoundedCornerShape(14.dp)
val FormaFila = RoundedCornerShape(12.dp)

@Composable
fun IconoMarca(icono: ImageVector, modifier: Modifier = Modifier, lado: Int = 34) {
    Box(modifier.size(lado.dp).background(AzulHondo, RoundedCornerShape((lado * 0.3f).dp)), contentAlignment = Alignment.Center) {
        Icon(icono, null, tint = ArvikoBlueSoft, modifier = Modifier.size((lado * 0.53f).dp))
    }
}

@Composable
fun SeccionPlegable(titulo: String, icono: ImageVector, abierta: Boolean, alTocar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val quieta = sinAnimaciones()
    val giro by animateFloatAsState(if (abierta) 270f else 90f, tween(if (quieta) 0 else 220), label = "flecha")
    Column {
        Surface(shape = FormaCaja, color = Card, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).pulsable().clickable(onClick = alTocar).padding(start = 10.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconoMarca(icono)
                TextoQueCabe(titulo, MaterialTheme.typography.titleMedium, Modifier.weight(1f).padding(start = 14.dp))
                Icon(Ico.ArrowRight, null, tint = if (abierta) ArvikoBlueSoft else TextSoft, modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = giro })
            }
        }
        AnimatedVisibility(
            abierta,
            enter = if (quieta) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (quieta) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Column(Modifier.padding(top = 4.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = contenido)
        }
    }
}

@Composable
fun BotonPildora(texto: String, modifier: Modifier = Modifier, icono: ImageVector? = null, contorno: Boolean = false, alTocar: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(FormaCaja).pulsable().background(if (contorno) CardTop else ArvikoBlue)
            .clickable(onClick = alTocar).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) { Icon(icono, null, tint = if (contorno) Fuerte else Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        TextoQueCabe(texto, MaterialTheme.typography.labelLarge, color = if (contorno) Fuerte else Color.White, textAlign = TextAlign.Center)
    }
}

@Composable
fun AvisoRecuadro(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto, color = LocalPaleta.current.avisoTexto, style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LocalPaleta.current.avisoFondo).padding(16.dp),
    )
}

@Composable
fun BloqueSiguenos(alAbrir: (String) -> Unit, enlaces: org.arviko.music.acerca.Enlaces = org.arviko.music.acerca.Enlaces) {
    Surface(shape = FormaCaja, color = Card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ico.Star, null, tint = Cyan, modifier = Modifier.size(24.dp))
                Text("Síguenos", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
            }
            Text("Novedades, consejos y avisos de ARVIKO Music.", color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            FilaDeBotones(listOf("Instagram", "Canal"), hueco = 10.dp, marco = 68.dp) { m ->
                BotonPildora("Instagram", m, Ico.Person) { alAbrir(org.arviko.music.acerca.Enlaces.INSTAGRAM) }
                BotonPildora("Canal", m, Ico.Queue) { alAbrir(org.arviko.music.acerca.Enlaces.CANAL) }
            }
            BotonPildora("Página web", Modifier.fillMaxWidth(), Ico.Home) { alAbrir(org.arviko.music.acerca.Enlaces.WEB) }
            if (org.arviko.music.acerca.Enlaces.GITHUB.isNotBlank())
                BotonPildora("Código en GitHub", Modifier.fillMaxWidth(), Ico.Folder, contorno = true) { alAbrir(org.arviko.music.acerca.Enlaces.GITHUB) }
        }
    }
}

/** Pestañas de abajo: una pastilla azul que se desliza detrás del icono elegido. */
@Composable
fun BarraPestanas(pestanas: List<Pair<String, ImageVector>>, elegida: Int, alElegir: (Int) -> Unit, modifier: Modifier = Modifier, sinNombres: Boolean = false) {
    val quieta = sinAnimaciones()
    val alto = if (sinNombres) 48.dp else 60.dp
    val vidrio = cristalActivo()
    BoxWithConstraints(modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 4.dp)) {
        val ancho = maxWidth / pestanas.size
        val pastilla = minOf(52.dp, ancho - 4.dp)
        val arriba = if (sinNombres) 10.dp else 6.dp
        val x by animateFloatAsState(elegida.coerceAtLeast(0).toFloat(), if (quieta) snap() else spring(dampingRatio = 0.72f, stiffness = 420f), label = "pastilla")
        val visible by animateFloatAsState(if (elegida >= 0) 1f else 0f, if (quieta) snap() else tween(180), label = "visible")
        Box(
            Modifier.padding(top = arriba).size(pastilla, 28.dp)
                .graphicsLayer {
                    translationX = (ancho * x + (ancho - pastilla) / 2).toPx(); alpha = visible
                    // Mientras viaja se estira un poco, como una gota.
                    val viaje = kotlin.math.abs(x - elegida.coerceAtLeast(0)).coerceAtMost(1f)
                    scaleX = 1f + 0.28f * viaje; scaleY = 1f - 0.12f * viaje
                }
                .azulO(RoundedCornerShape(14.dp)),
        )
        Row {
            pestanas.forEachIndexed { i, (nombre, icono) ->
                val activa = i == elegida
                val color by animateColorAsState(if (activa) Color.White else if (vidrio) TextoBoton else TextSoft, tween(200), label = "color")
                Column(
                    Modifier.width(ancho).heightIn(min = alto).clickable(remember { MutableInteractionSource() }, null) { alElegir(i) }.padding(top = arriba),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { Icon(icono, nombre, tint = color, modifier = Modifier.size(20.dp)) }
                    if (!sinNombres) TextoAjustado(nombre, MaterialTheme.typography.labelSmall, Modifier.padding(start = 1.dp, end = 1.dp, top = 3.dp), if (activa) Fuerte else color, if (activa) FontWeight.SemiBold else null)
                }
            }
        }
    }
}

@Composable
private fun Confeti(modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "confeti").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    val trozos = remember { List(24) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(3)) } }
    val colores = listOf(Cyan, ArvikoBlueLight, Color(0xFFEBF0FF))
    Canvas(modifier) {
        trozos.forEach { (x, fase, c) ->
            val p = (t + fase) % 1f
            drawRect(colores[c].copy(alpha = 1f - p), Offset(x * size.width, p * size.height), Size(8.dp.toPx(), 8.dp.toPx()))
        }
    }
}

@Composable
private fun PasoBase(paso: Int, saltar: (() -> Unit)?, contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..3).forEach { Box(Modifier.height(6.dp).width(if (it == paso) 28.dp else 10.dp).background(if (it == paso) Cyan else CardTop, RoundedCornerShape(3.dp))) }
            }
            if (saltar != null) TextButton(saltar) { Text("Saltar", color = TextSoft) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), content = contenido,
        )
    }
}

@Composable
private fun TarjetaPunto(icono: ImageVector, titulo: String, detalle: String) {
    Surface(shape = FormaCaja, color = Card, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconoMarca(icono, lado = 40)
            Column(Modifier.padding(start = 14.dp)) {
                Text(titulo, fontWeight = FontWeight.SemiBold)
                Text(detalle, color = TextSoft, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun Bienvenida(permitido: Boolean, alPedir: () -> Unit, alTerminar: () -> Unit) {
    var paso by rememberSaveable { mutableIntStateOf(1) }
    var rechazado by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(permitido) { if (permitido && paso == 2) paso = 3 }
    AnimatedContent(
        paso, label = "pasos",
        transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut()) },
    ) { p ->
        when (p) {
            1 -> PasoBase(1, { paso = 2 }) {
                MascotaGrande(MascotMood.Greeting)
                Text("¡Hola! Soy ARVIKO Music", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Tu música, sin complicaciones:", color = TextSoft, textAlign = TextAlign.Center)
                TarjetaPunto(Ico.Note, "Toda tu música junta", "Pistas, artistas, álbumes y listas")
                TarjetaPunto(Ico.Equalizer, "Suena como tú quieres", "Ecualizador, mezcla entre canciones y volumen parejo")
                TarjetaPunto(Ico.Cloud, "Tu música de Telegram", "De los canales y grupos que ya sigues")
                Text("Usa la API de Telegram, pero es una app independiente: no es de Telegram ni está respaldada por Telegram.", color = TextSoft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                BotonPildora("Empezar", Modifier.fillMaxWidth()) { paso = 2 }
            }
            2 -> PasoBase(2, if (permitido) null else ({ rechazado = true })) {
                MascotaGrande(MascotMood.Headphones)
                Text("Dos permisos y listo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                TarjetaPunto(Ico.Folder, "Leer tus audios", "Para mostrar las canciones de tu teléfono. No salen de aquí.")
                TarjetaPunto(Ico.Queue, "Avisos", "Para los controles en la barra mientras suena la música.")
                Text("Solo usa internet si conectas Telegram, buscas letras o miras si hay versión nueva.", color = TextSoft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                if (rechazado) AvisoRecuadro("Sin permitir los audios no puedo mostrar tu música. Puedes permitirlo ahora o en Ajustes del teléfono.")
                BotonPildora("Permitir", Modifier.fillMaxWidth()) { rechazado = true; alPedir() }
            }
            else -> PasoBase(3, null) {
                Box(contentAlignment = Alignment.Center) {
                    Confeti(Modifier.matchParentSize())
                    MascotaGrande(MascotMood.Clapping)
                }
                Text("¡Todo listo!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Toca a ARVIKO cuando quieras: reacciona. Los permisos se cambian en Ajustes del teléfono.", color = TextSoft, textAlign = TextAlign.Center)
                BotonPildora("Ir a mi música", Modifier.fillMaxWidth(), Ico.Play) { alTerminar() }
            }
        }
    }
}

@Composable
private fun MascotaGrande(mood: MascotMood) = MascotTocable(mood, if (cabeceraEstorba()) 96.dp else 160.dp)

fun abrirEnlace(c: Context, url: String) {
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { android.widget.Toast.makeText(c, "Instala un navegador para abrir este enlace.", android.widget.Toast.LENGTH_LONG).show() }
}
