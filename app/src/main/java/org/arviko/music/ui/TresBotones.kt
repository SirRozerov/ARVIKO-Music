package org.arviko.music.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

class Boton(val texto: String, val icono: ImageVector, val principal: Boolean = false, val alTocar: () -> Unit)

/** Tres botones en una fila: con el icono al lado si el texto cabe, encima si no, y apilados solo con letra muy grande. */
@Composable
fun TresBotones(botones: List<Boton>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val medidor = rememberTextMeasurer()
        val estilo = MaterialTheme.typography.labelLarge
        val mayor = with(LocalDensity.current) { botones.maxOf { medidor.measure(it.texto, estilo, softWrap = false).size.width }.toDp() }
        val cada = (maxWidth - 16.dp) / 3
        when {
            mayor * 0.85f <= cada - 34.dp -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { botones.forEach { UnBoton(it, Modifier.weight(1f), encima = false) } }
            mayor * 0.75f <= cada - 10.dp -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { botones.forEach { UnBoton(it, Modifier.weight(1f), encima = true) } }
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { botones.forEach { UnBoton(it, Modifier.fillMaxWidth(), encima = false) } }
        }
    }
}

@Composable
private fun UnBoton(b: Boton, modifier: Modifier, encima: Boolean) {
    Button(
        b.alTocar, modifier.heightIn(min = if (encima) 56.dp else 48.dp).pulsable(), shape = RoundedCornerShape(12.dp),
        colors = if (b.principal) ButtonDefaults.buttonColors(containerColor = ArvikoBlue, contentColor = Color.White) else ButtonDefaults.buttonColors(containerColor = CardHigh, contentColor = TextoBoton),
        contentPadding = PaddingValues(horizontal = if (encima) 4.dp else 6.dp, vertical = 6.dp),
    ) {
        if (encima) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(b.icono, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.height(4.dp))
            TextoDeBoton(b.texto)
        } else {
            Icon(b.icono, null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            TextoDeBoton(b.texto)
        }
    }
}
