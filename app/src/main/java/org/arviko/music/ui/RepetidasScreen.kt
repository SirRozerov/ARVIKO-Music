package org.arviko.music.ui

import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arviko.music.MusicViewModel
import org.arviko.music.data.buscarRepetidas

@Composable
fun RepetidasScreen(vm: MusicViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val songs by vm.songs.collectAsState()
    val grupos = remember(songs) { buscarRepetidas(songs) }
    val borrar = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) vm.trasBorrar(vm.porBorrar); vm.porBorrar = emptyList() }
    Column {
        BackHeader("Canciones repetidas", onBack = onBack)
        if (grupos.isEmpty()) PantallaVacia(Ico.Check, "No encontré canciones repetidas.", mood = MascotMood.Clapping)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(grupos.size) { i ->
                val g = grupos[i]
                Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    g.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(s, 44.dp, RoundedCornerShape(10.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(s.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.path.ifBlank { s.artist }, color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (Build.VERSION.SDK_INT >= 30 && !s.fromTelegram) TextButton({
                                vm.porBorrar = listOf(s)
                                val req = MediaStore.createDeleteRequest(context.contentResolver, listOf(s.uri))
                                borrar.launch(IntentSenderRequest.Builder(req.intentSender).build())
                            }) { Text("Borrar") }
                        }
                    }
                }
            }
        }
    }
}
