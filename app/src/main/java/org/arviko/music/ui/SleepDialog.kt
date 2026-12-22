package org.arviko.music.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepDialog(vm: MusicViewModel, onDismiss: () -> Unit) {
    val active by vm.player.sleep.collectAsState()
    var minutes by remember { mutableStateOf("30") }
    var byTracks by remember { mutableStateOf(false) }
    val iniciar = {
        val n = minutes.toIntOrNull() ?: 0
        if (n > 0) { if (byTracks) vm.player.sleepAfterTracks(n) else vm.player.sleepInMinutes(n) }
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardHigh, modifier = Modifier.imePadding(), properties = DialogoConTeclado,
        title = { Text("Detener después de") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (active != null) Text("Activo: $active", color = Cyan)
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Minutos", !byTracks) { byTracks = false; minutes = "30" }
                    Pill("Pistas", byTracks) { byTracks = true; minutes = "3" }
                }
                CampoTexto(minutes, { minutes = it.filter(Char::isDigit).take(3) }, if (byTracks) "Pistas" else "Minutos", Modifier.fillMaxWidth(), fondo = CampoEnDialogo,
                    teclado = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done))
                if (!byTracks) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 90 to "1h 30m", 120 to "2h").forEach { (m, l) -> Pill(l, minutes == m.toString()) { minutes = m.toString() } }
                }
            }
        },
        confirmButton = {
            TextButton(iniciar, enabled = (minutes.toIntOrNull() ?: 0) > 0) { Text("Iniciar") }
        },
        dismissButton = {
            Row {
                if (active != null) TextButton({ vm.player.cancelSleep(); onDismiss() }) { Text("Apagar") }
                TextButton(onDismiss) { Text("Cancelar") }
            }
        },
    )
}
