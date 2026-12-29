package org.arviko.music.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.Tab
import org.arviko.music.data.ColorPrincipal
import org.arviko.music.data.Fondo
import org.arviko.music.data.Settings
import org.arviko.music.data.Song

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AparienciaScreen(vm: MusicViewModel, onBack: () -> Unit, onTienda: () -> Unit = {}) {
    val aspecto by org.arviko.music.data.Monedas.aspecto.collectAsState()
    val fondo by Settings.fondo.collectAsState()
    val principal by Settings.colorPrincipal.collectAsState()
    val deFondo by Settings.acentoDelFondo.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val color by Settings.coloresPortada.collectAsState()
    val vibra by Settings.portadaVibra.collectAsState()
    val cristal by Settings.cristal.collectAsState()
    val lento by Settings.oldPhone.collectAsState()
    val ligeras by Settings.lowCovers.collectAsState()
    val pestana by Settings.defaultTab.collectAsState()
    val songs by vm.songs.collectAsState()
    val estado by vm.player.state.collectAsState()
    val muestra = remember(songs, estado.currentId) { (listOfNotNull(songs.firstOrNull { it.id == estado.currentId }) + songs).distinctBy { it.albumId to it.coverPath }.take(10) }
    val conMuestras = !ventanaBaja()
    Column {
        BackHeader("Apariencia", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (conMuestras) item {
                Row(Modifier.fillMaxWidth().padding(bottom = 18.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                    MiniReproductor(muestra.firstOrNull(), color)
                    MiniLista(muestra, cristal && !lento)
                }
            }
            item { SettingsRow(Ico.Tienda, "Tienda de iconos y aspectos", aspecto?.let { "Tienes puesto «${it.nombre}»" } ?: "Cámbiale la cara a la app con tus monedas", onTienda) }
            aspecto?.let { item { AvisoRecuadro("El fondo y los colores de aquí abajo se guardan y vuelven cuando pongas el aspecto de siempre.", Modifier.padding(vertical = 6.dp)) } }
            item {
                Bloque("Fondo") { Fondo.entries.forEach { f -> Pill(f.nombre, fondo == f) { Settings.setFondo(f) } } }
            }
            item {
                Bloque("Color principal", if (deFondo) "Ahora lo pone tu fondo de pantalla. Toca uno para elegirlo tú." else principal.nombre) {
                    ColorPrincipal.entries.forEach { c -> Muestra(c, !deFondo && c == principal) { Settings.setColorPrincipal(c) } }
                }
            }
            if (hayColorDeFondo) item {
                SettingsSwitch(null, "Color de tu fondo de pantalla", "El color principal sale de la imagen que tienes de fondo en el teléfono, y cambia con ella.", deFondo) { si ->
                    if (si) colorDelFondoDePantalla(context)?.let { Settings.setAcentoVisto(it.toArgb()) }
                    Settings.setAcentoDelFondo(si)
                }
            }
            item { SettingsSwitch(null, "Color de la portada", "El reproductor toma los colores de la canción. Apagado, usa el fondo que elegiste.", color) { Settings.setColoresPortada(it) } }
            item { SettingsSwitch(null, "La portada vibra con la música", "La portada se mueve al ritmo de la canción. Apagado, se queda quieta.", vibra) { Settings.setPortadaVibra(it) } }
            item { SettingsSwitch(null, "Modo cristal", "Las barras y las ventanas dejan ver lo que hay detrás. Gasta un poco más de batería.", cristal) { Settings.setCristal(it) } }
            item { SettingsSwitch(null, "Teléfono lento", "Quita animaciones y desenfoques para que todo vaya fluido.", lento) { Settings.setOldPhone(it); if (it) Settings.setLowCovers(true) } }
            item { SettingsSwitch(null, "Portadas ligeras", "Carga portadas más pequeñas: menos memoria y más rápido.", ligeras) { Settings.setLowCovers(it) } }
            item {
                Bloque("Pestaña al abrir") { Tab.entries.forEachIndexed { i, t -> Pill(t.label, pestana == i) { Settings.setDefaultTab(i) } } }
            }
            item {
                Text(
                    "Con el fondo «Negro puro», en pantallas AMOLED los puntos negros se apagan y gastan menos batería.",
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bloque(titulo: String, detalle: String? = null, opciones: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        if (detalle != null) Text(detalle, color = TextSoft, style = MaterialTheme.typography.bodySmall)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { opciones() }
    }
}

@Composable
private fun Muestra(c: ColorPrincipal, elegido: Boolean, alTocar: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).selectable(elegido, role = Role.RadioButton, onClick = alTocar).semantics { contentDescription = c.nombre },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (elegido) 42.dp else 34.dp).background(c.color, CircleShape).then(if (elegido) Modifier.border(2.dp, Fuerte, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
            if (elegido) Icon(Ico.Check, null, tint = Color.White, modifier = Modifier.size(19.dp))
        }
    }
}

private val MarcoMini = RoundedCornerShape(20.dp)

@Composable
private fun RowScope.TelefonoMini(contenido: @Composable BoxScope.() -> Unit) =
    Box(Modifier.weight(1f, fill = false).widthIn(max = 150.dp).fillMaxWidth().height(300.dp).clip(MarcoMini).background(Black).border(1.dp, Riel, MarcoMini), content = contenido)

@Composable
private fun Raya(ancho: Dp, alto: Dp, color: Color, modifier: Modifier = Modifier) = Box(modifier.size(ancho, alto).background(color, CircleShape))

@Composable
private fun RowScope.MiniReproductor(song: Song?, conColor: Boolean) = TelefonoMini { SiempreNegro(conColor) {
    val alfa by animateFloatAsState(if (conColor) 1f else 0f, tween(if (sinAnimaciones()) 0 else 500), label = "color")
    FondoDePortada(song, Modifier.matchParentSize().graphicsLayer { alpha = alfa })
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 24.dp)) {
        Mascot(MascotMood.Dancing, 28.dp, Modifier.padding(start = 6.dp))
        CoverFill(song, 260, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(9.dp))
        Raya(76.dp, 7.dp, TextMain, Modifier.padding(top = 14.dp))
        Raya(44.dp, 5.dp, TextSoft, Modifier.padding(top = 6.dp))
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(0.4f to ArvikoBlueLight, 0.4f to LocalPaleta.current.tirador), CircleShape))
        Box(Modifier.padding(top = 15.dp).align(Alignment.CenterHorizontally).size(30.dp).background(ArvikoBlue, CircleShape))
    }
} }

@Composable
private fun RowScope.MiniLista(songs: List<Song>, vidrio: Boolean) = TelefonoMini {
    val anchos = listOf(52, 70, 60, 46, 64, 50, 72, 56, 40, 66)
    Column(Modifier.padding(start = 5.dp, end = 5.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Raya(44.dp, 8.dp, TextMain, Modifier.padding(start = 6.dp, bottom = 0.dp))
        Spacer(Modifier.height(5.dp))
        anchos.forEachIndexed { i, a ->
            Row(Modifier.fillMaxWidth().height(23.dp).background(Card, RoundedCornerShape(5.dp)).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(songs.getOrNull(i % songs.size.coerceAtLeast(1)), 17.dp, RoundedCornerShape(4.dp))
                Raya(a.dp, 4.dp, TenueIcono.copy(alpha = 0.7f), Modifier.padding(start = 6.dp))
            }
        }
    }
    val forma = RoundedCornerShape(7.dp)
    // Aquí el vidrio es una muestra: tinte claro y borde de luz, sin desenfocar de verdad un dibujo tan pequeño.
    val barra: Modifier = if (vidrio) Modifier.background(LocalPaleta.current.cardTop.copy(alpha = 0.8f), forma).border(1.dp, Fuerte.copy(alpha = 0.22f), forma) else Modifier
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 5.dp, end = 5.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().height(26.dp).then(if (vidrio) barra else Modifier.background(Barra, forma)).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Raya(50.dp, 4.dp, IconoClaro); Spacer(Modifier.weight(1f)); Raya(16.dp, 16.dp, ArvikoBlue)
        }
        Row(Modifier.fillMaxWidth().height(25.dp).then(if (vidrio) barra else Modifier.background(Black, forma)), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            Raya(16.dp, 9.dp, ArvikoBlue); repeat(3) { Raya(8.dp, 8.dp, TenueIcono.copy(alpha = 0.7f)) }
        }
    }
}
