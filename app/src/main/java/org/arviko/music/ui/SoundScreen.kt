package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Settings
import org.arviko.music.player.Eq
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(onBack: () -> Unit) {
    val preset by Settings.eqPreset.collectAsState()
    val custom by Settings.eqCustom.collectAsState()
    val normalize by Settings.normalize.collectAsState()
    val fadeSeconds by Settings.fadeSeconds.collectAsState()
    val fadePause by Settings.fadePause.collectAsState()
    val skipSilence by Settings.skipSilence.collectAsState()
    val gains = Eq.gains(preset, custom)

    Column {
        BackHeader("Sonido", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { SettingsHeader("Ecualizador") }
            item {
                Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).padding(14.dp)) {
                    Text("Modo", style = MaterialTheme.typography.titleSmall)
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Eq.PRESETS.forEachIndexed { i, p -> Pill(p.name, preset == i) { Settings.setEqPreset(i) } }
                        Pill("A tu gusto", preset == Eq.CUSTOM) { Settings.setEqPreset(Eq.CUSTOM) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Eq.FREQS.forEachIndexed { i, f ->
                        val db = gains.getOrElse(i) { 0f }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.width((92 * letraGrande().coerceAtMost(1.25f)).dp)) {
                                TextoQueCabe(Eq.LABELS[i], MaterialTheme.typography.bodyMedium)
                                Text(if (f >= 1000) "${f / 1000} kHz" else "$f Hz", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                            }
                            Deslizador(
                                db,
                                { v ->
                                    val next = gains.toMutableList().also { it[i] = v.roundToInt().toFloat() }
                                    Settings.setEqCustom(next)
                                    if (preset != Eq.CUSTOM) Settings.setEqPreset(Eq.CUSTOM)
                                },
                                -Eq.MAX_DB..Eq.MAX_DB, (Eq.MAX_DB * 2).toInt() - 1, Eq.LABELS[i], Modifier.weight(1f), desdeElMedio = true,
                            )
                            Text(dbText(db), color = if (db == 0f) TextSoft else ArvikoBlueLight, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(48.dp).padding(start = 6.dp))
                        }
                    }
                    if (preset != 0) TextButton(onClick = { Settings.setEqPreset(0); Settings.setEqCustom(List(Eq.FREQS.size) { 0f }) }) { Text("Dejar plano", color = ArvikoBlueLight) }
                }
            }
            item { SettingsHeader("Volumen") }
            item { SettingsSwitch(Ico.Headphones, "Volumen parejo", "Baja las canciones muy fuertes para que todas suenen parecido", normalize) { Settings.setNormalize(it) } }
            item { SettingsHeader("Entre canciones") }
            item {
                Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).aparecer(0).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextoQueCabe("Mezcla entre canciones", MaterialTheme.typography.titleSmall, Modifier.weight(1f))
                        Text(if (fadeSeconds == 0) "Apagado" else "$fadeSeconds s", color = if (fadeSeconds == 0) TextSoft else ArvikoBlueLight)
                    }
                    Text("Las dos canciones suenan juntas un momento: una se va mientras la otra entra", color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    Deslizador(fadeSeconds.toFloat(), { Settings.setFadeSeconds(it.roundToInt()) }, 0f..10f, 9, "Segundos de mezcla")
                }
            }
            item { SettingsSwitch(Ico.Play, "Fundido al pausar", "Pausar y reanudar sin golpe", fadePause) { Settings.setFadePause(it) } }
            item { SettingsSwitch(Ico.Next, "Saltar silencios", "Quita los silencios largos, también dentro de la canción", skipSilence) { Settings.setSkipSilence(it) } }
            item {
                Text(
                    "Las canciones ya se encadenan sin pausa cuando el archivo lo permite (FLAC, OGG, M4A y MP3 bien codificados).",
                    color = TextSoft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
    }
}

private fun dbText(db: Float) = when {
    db > 0f -> "+${db.roundToInt()} dB"
    else -> "${db.roundToInt()} dB"
}
