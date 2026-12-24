package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Settings
import org.arviko.music.data.Song

/** Pantalla para el carro: pocas cosas, enormes y quietas. No se apaga sola mientras está abierta. */
@Composable
fun ModoCarro(vm: MusicViewModel, pendiente: Song?, onSeguir: (salto: Int) -> Unit, onCerrar: () -> Unit) = SiempreOscuro {
    val state by vm.player.state.collectAsState()
    val favoritas by vm.favoriteIds.collectAsState()
    val conColor by Settings.coloresPortada.collectAsState()
    val seguir = state.queueIds.isEmpty()
    val song = if (seguir) pendiente else vm.cancion(state.currentId)
    val vista = LocalView.current
    DisposableEffect(Unit) { vista.keepScreenOn = true; onDispose { vista.keepScreenOn = false } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Black)) {
        if (conColor) FondoDePortada(song, Modifier.fillMaxSize())
        val acostado = maxWidth > maxHeight
        val ancho = if (acostado) maxWidth * 0.56f else maxWidth
        val play = minOf(ancho * 0.36f, maxHeight * (if (acostado) 0.42f else 0.24f)).coerceIn(64.dp, 176.dp)
        val saltar = (play * 0.68f).coerceAtLeast(52.dp)
        val chico = (play * 0.46f).coerceIn(48.dp, 72.dp)

        val titulos: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                TextoQueCabe(song?.title ?: "Nada sonando", MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 40.sp), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLineas = if (this@BoxWithConstraints.maxHeight < 420.dp) 2 else 3)
                if (song != null) TextoQueCabe(song.artist, MaterialTheme.typography.titleLarge, Modifier.padding(top = 8.dp), color = TextoBoton, textAlign = TextAlign.Center, maxLineas = 1)
            }
        }
        val botones: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Redondo(Ico.Prev, "Anterior", saltar) { if (seguir) onSeguir(-1) else vm.player.previous() }
                PlayPauseButton(state.isPlaying, play.value.toInt(), nombre = if (seguir) "Reanudar" else null) { if (seguir) onSeguir(0) else vm.player.togglePlay() }
                Redondo(Ico.Next, "Siguiente", saltar) { if (seguir) onSeguir(1) else vm.player.next() }
            }
        }
        val extras: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.SpaceEvenly) {
                Redondo(Ico.Shuffle, if (state.shuffle) "Mezcla activada" else "Mezcla desactivada", chico, state.shuffle) { vm.player.toggleShuffle() }
                if (song != null && !song.sinGuardar) (song.id in favoritas).let { si ->
                    Redondo(if (si) Ico.Heart else Ico.HeartOutline, if (si) "Quitar de favoritos" else "Añadir a favoritos", chico, si) { vm.toggleFavorite(song) }
                }
                Redondo(Ico.Close, "Salir del modo carro", chico, alTocar = onCerrar)
            }
        }
        val margen = Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()
        if (acostado) Row(margen, verticalAlignment = Alignment.CenterVertically) {
            titulos(Modifier.weight(0.44f))
            Column(Modifier.weight(0.56f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) { botones(Modifier.fillMaxWidth()); extras(Modifier.fillMaxWidth()) }
        } else Column(margen.padding(vertical = 12.dp)) {
            titulos(Modifier.fillMaxWidth().weight(1f))
            botones(Modifier.fillMaxWidth())
            extras(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp))
        }
    }
}

@Composable
private fun Redondo(icono: ImageVector, nombre: String, lado: Dp, encendido: Boolean = false, alTocar: () -> Unit) {
    Box(
        Modifier.size(lado).clip(CircleShape).background(if (encendido) AzulHondo else Color.White.copy(alpha = 0.14f)).clickable(onClick = alTocar),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, nombre, tint = if (encendido) ArvikoBlueSoft else Color.White, modifier = Modifier.size(lado * 0.42f)) }
}
