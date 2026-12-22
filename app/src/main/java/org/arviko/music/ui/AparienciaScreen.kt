package org.arviko.music.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.Tab
import org.arviko.music.data.Settings
import org.arviko.music.data.Song

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AparienciaScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val color by Settings.coloresPortada.collectAsState()
    val cristal by Settings.cristal.collectAsState()
    val lento by Settings.oldPhone.collectAsState()
    val ligeras by Settings.lowCovers.collectAsState()
    val pestana by Settings.defaultTab.collectAsState()
    val songs by vm.songs.collectAsState()
    val estado by vm.player.state.collectAsState()
    val muestra = remember(songs, estado.currentId) { (listOfNotNull(songs.firstOrNull { it.id == estado.currentId }) + songs).distinctBy { it.albumId to it.coverPath }.take(10) }
    val conMuestras = !ventanaBaja()
    Column {
        BackHeader("Apariencia", onBack)
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (conMuestras) item {
                Row(Modifier.fillMaxWidth().padding(bottom = 18.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                    MiniReproductor(muestra.firstOrNull(), color)
                    MiniLista(muestra, cristal && !lento)
                }
            }
            item { SettingsSwitch(null, "Color de la portada", "El reproductor toma los colores de la canción. Apagado, queda en negro puro.", color) { Settings.setColoresPortada(it) } }
            item { SettingsSwitch(null, "Modo cristal", "Las barras y las ventanas dejan ver lo que hay detrás. Gasta un poco más de batería.", cristal) { Settings.setCristal(it) } }
            item { SettingsSwitch(null, "Teléfono lento", "Quita animaciones y desenfoques para que todo vaya fluido.", lento) { Settings.setOldPhone(it); if (it) Settings.setLowCovers(true) } }
            item { SettingsSwitch(null, "Portadas ligeras", "Carga portadas más pequeñas: menos memoria y más rápido.", ligeras) { Settings.setLowCovers(it) } }
            item {
                Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
                    Text("Pestaña al abrir", style = MaterialTheme.typography.titleSmall)
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Tab.entries.forEachIndexed { i, t -> Pill(t.label, pestana == i) { Settings.setDefaultTab(i) } }
                    }
                }
            }
            item {
                Text(
                    "El fondo de ARVIKO Music siempre es negro puro. En pantallas AMOLED esos puntos se apagan y gastan menos.",
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private val MarcoMini = RoundedCornerShape(20.dp)

@Composable
private fun RowScope.TelefonoMini(contenido: @Composable BoxScope.() -> Unit) =
    Box(Modifier.weight(1f, fill = false).widthIn(max = 150.dp).fillMaxWidth().height(300.dp).clip(MarcoMini).background(Black).border(1.dp, Color(0xFF28303F), MarcoMini), content = contenido)

@Composable
private fun Raya(ancho: Dp, alto: Dp, color: Color, modifier: Modifier = Modifier) = Box(modifier.size(ancho, alto).background(color, CircleShape))

@Composable
private fun RowScope.MiniReproductor(song: Song?, conColor: Boolean) = TelefonoMini {
    val alfa by animateFloatAsState(if (conColor) 1f else 0f, tween(if (sinAnimaciones()) 0 else 500), label = "color")
    FondoDePortada(song, Modifier.matchParentSize().graphicsLayer { alpha = alfa })
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 24.dp)) {
        Mascot(MascotMood.Dancing, 28.dp, Modifier.padding(start = 6.dp))
        CoverFill(song, 260, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(9.dp))
        Raya(76.dp, 7.dp, TextMain, Modifier.padding(top = 14.dp))
        Raya(44.dp, 5.dp, TextSoft, Modifier.padding(top = 6.dp))
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(0.4f to ArvikoBlueLight, 0.4f to Color(0xFF39435A)), CircleShape))
        Box(Modifier.padding(top = 15.dp).align(Alignment.CenterHorizontally).size(30.dp).background(ArvikoBlue, CircleShape))
    }
}

@Composable
private fun RowScope.MiniLista(songs: List<Song>, vidrio: Boolean) = TelefonoMini {
    val anchos = listOf(52, 70, 60, 46, 64, 50, 72, 56, 40, 66)
    Column(Modifier.padding(start = 5.dp, end = 5.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Raya(44.dp, 8.dp, TextMain, Modifier.padding(start = 6.dp, bottom = 0.dp))
        Spacer(Modifier.height(5.dp))
        anchos.forEachIndexed { i, a ->
            Row(Modifier.fillMaxWidth().height(23.dp).background(Card, RoundedCornerShape(5.dp)).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(songs.getOrNull(i % songs.size.coerceAtLeast(1)), 17.dp, RoundedCornerShape(4.dp))
                Raya(a.dp, 4.dp, Color(0xFF5D6A8A), Modifier.padding(start = 6.dp))
            }
        }
    }
    val forma = RoundedCornerShape(7.dp)
    // Aquí el vidrio es una muestra: tinte claro y borde de luz, sin desenfocar de verdad un dibujo tan pequeño.
    val barra: Modifier = if (vidrio) Modifier.background(Color(0xCC26324A), forma).border(1.dp, Color.White.copy(alpha = 0.22f), forma) else Modifier
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 5.dp, end = 5.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().height(26.dp).then(if (vidrio) barra else Modifier.background(Barra, forma)).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Raya(50.dp, 4.dp, Color(0xFFC9D3EC)); Spacer(Modifier.weight(1f)); Raya(16.dp, 16.dp, ArvikoBlue)
        }
        Row(Modifier.fillMaxWidth().height(25.dp).then(if (vidrio) barra else Modifier.background(Black, forma)), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            Raya(16.dp, 9.dp, ArvikoBlue); repeat(3) { Raya(8.dp, 8.dp, Color(0xFF5D6A8A)) }
        }
    }
}
