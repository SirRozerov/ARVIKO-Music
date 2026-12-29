package org.arviko.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.acerca.Credito
import org.arviko.music.acerca.CREDITOS

@Composable
fun LicenciasScreen(onBack: () -> Unit) {
    var viendo by remember { mutableStateOf<Credito?>(null) }
    if (viendo != null) BackHandler { viendo = null }
    val credito = viendo
    if (credito != null) { TextoDeLicencia(credito) { viendo = null }; return }
    Column {
        BackHeader("Créditos y licencias", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            item { Text("ARVIKO Music funciona gracias al trabajo de estas personas y proyectos.", Modifier.padding(horizontal = 6.dp, vertical = 6.dp), color = TextSoft) }
            items(CREDITOS, key = { it.nombre }) { c -> SettingsRow(Ico.Note, c.nombre, "${c.para}\n${c.licencia}") { viendo = c } }
        }
    }
}

@Composable
private fun TextoDeLicencia(c: Credito, onBack: () -> Unit) {
    val context = LocalContext.current
    val parrafos by produceState(emptyList<String>(), c) {
        value = withContext(Dispatchers.IO) { runCatching { context.assets.open("licencias/${c.archivo}").bufferedReader().readText().split(Regex("\n\\s*\n")) }.getOrDefault(emptyList()) }
    }
    Column {
        BackHeader(c.nombre, onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(c.autor, style = MaterialTheme.typography.titleSmall) }
            if (c.nota.isNotEmpty()) item { Text(c.nota, color = TextSoft, style = MaterialTheme.typography.bodyMedium) }
            // Los saltos del original son para una pantalla de 80 letras; aquí partirían cada frase en dos.
            items(parrafos.size) { i -> Text(parrafos[i].trim().replace(Regex("\\s*\n\\s*"), " "), color = TextSoft, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
