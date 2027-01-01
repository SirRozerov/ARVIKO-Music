package org.arviko.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.arviko.music.data.Canje
import org.arviko.music.data.Monedas
import org.arviko.music.data.NumeroPropio

/** Nadie pega más que un mensaje; un portapapeles enorme trabaría el campo. */
private const val MAX_PEGADO = 4_000

private val DIA = java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale.forLanguageTag("es"))

internal fun avisoDeCanje(c: Canje): String? = when (c) {
    is Canje.Hecho -> null
    Canje.Usado -> "Este regalo ya lo canjeaste."
    Canje.OtroNumero -> "Este regalo es para otro número."
    is Canje.Vencido -> "Este regalo venció el ${DIA.format(c.ultimoDia)}."
    Canje.FechaMala -> "Revisa la fecha de tu teléfono."
    Canje.Incompleto -> "El código no está completo. Cópialo entero."
    Canje.NoVale -> "Este código no es válido."
    Canje.SinGuardar -> "No se pudo guardar el regalo. Mira si queda espacio en el teléfono y prueba otra vez."
}

@Composable
internal fun FilaDeRegalos(alTocar: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(FormaCaja).background(Card).pulsable().clickable(role = Role.Button, onClick = alTocar).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(Ico.Regalo, null, tint = ArvikoBlueLight, modifier = Modifier.size(26.dp))
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        TextoQueCabe("Regalos", MaterialTheme.typography.titleSmall)
        TextoQueCabe("Canjea un código de monedas", MaterialTheme.typography.bodySmall, color = TextSoft)
    }
    Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
}

@Composable
fun RegalosScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val numero = remember { Monedas.miNumero() }
    var texto by rememberSaveable { mutableStateOf("") }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var llegaron by rememberSaveable { mutableIntStateOf(0) }
    if (llegaron > 0) {
        val cerrar = { llegaron = 0; texto = "" }
        BackHandler(onBack = cerrar)
        return RegaloRecibido(llegaron, onBack, cerrar)
    }
    Column {
        BackHeader("Regalos", { SaldoDeMonedas(); Spacer(Modifier.width(8.dp)) }, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = finDeLista()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Caja("Mi número de ARVIKO", "Mándalo a quien te va a regalar monedas.") {
                SelectionContainer(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    TextoAjustado(
                        NumeroPropio.bonito(numero), MaterialTheme.typography.headlineLarge.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                        Modifier.fillMaxWidth().semantics { contentDescription = "Mi número: " + numero.toList().joinToString(", ") }, color = ArvikoBlueSoft, textAlign = TextAlign.Center,
                    )
                }
                ParDeBotones({ m -> SecondaryButton("Copiar", null, m) { copiar(c, NumeroPropio.bonito(numero)) } }) { m -> PrimaryButton("Compartir", Ico.Share, m) { compartir(c, "Mi número de ARVIKO es ${NumeroPropio.bonito(numero)}") } }
            }
            Caja("Canjear regalo", "Copia el código que te mandaron y pégalo aquí.") {
                CampoTexto(texto, { texto = it.take(MAX_PEGADO); aviso = null }, "Código de regalo", Modifier.fillMaxWidth().padding(top = 4.dp), lineas = 3) {
                    TextButton({ leerPortapapeles(c)?.let { texto = it; aviso = null } }) { Text("Pegar", color = ArvikoBlueSoft) }
                }
                aviso?.let { Text(it, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, color = RojoAviso, style = MaterialTheme.typography.bodyMedium) }
                PrimaryButton("Canjear", null, Modifier.fillMaxWidth()) {
                    val r = Monedas.canjearRegalo(texto)
                    aviso = avisoDeCanje(r)
                    if (r is Canje.Hecho) llegaron = r.monedas
                }
            }
            Text(
                "Funciona sin internet. Este no es tu número de teléfono: lo inventa la app y no dice nada de ti. Si cambias de teléfono o reinstalas la app antes de canjear, pide otro código.",
                Modifier.widthIn(max = 520.dp).padding(horizontal = 6.dp), color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Caja(titulo: String, detalle: String, dentro: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(FormaCaja).background(Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(titulo, Modifier.semantics { heading() }, color = TextMain, style = MaterialTheme.typography.titleMedium)
    Text(detalle, color = TextSoft, style = MaterialTheme.typography.bodyMedium)
    dentro()
}

@Composable
private fun ParDeBotones(uno: @Composable (Modifier) -> Unit, otro: @Composable (Modifier) -> Unit) {
    if (anchoUtil() < 300f || LocalDensity.current.fontScale > 1.3f) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) { uno(Modifier.fillMaxWidth()); otro(Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { uno(Modifier.weight(1f)); otro(Modifier.weight(1f)) }
}

@Composable
internal fun RegaloRecibido(monedas: Int, alIrATienda: () -> Unit, alCerrar: () -> Unit) {
    val saldo = Monedas.cuenta.collectAsState().value.saldo
    // Un segundo toque en «Canjear» caería en estos botones y se saltaría el regalo.
    val desde = remember { SystemClock.uptimeMillis() }
    fun siEsAdrede(hacer: () -> Unit) { if (SystemClock.uptimeMillis() - desde > 700) hacer() }
    Box(Modifier.fillMaxSize()) {
        if (!sinAnimaciones()) Confeti(Modifier.matchParentSize().clearAndSetSemantics { })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = finDeLista()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Mascot(MascotMood.Celebrate, 170.dp)
                Text("¡Tienes un regalo!", Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, color = TextMain, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Más " + plural(monedas, "moneda", "monedas") }, verticalAlignment = Alignment.CenterVertically) {
                    Moneda(44.dp)
                    TextoAjustado("+$monedas", MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold), Modifier.weight(1f, fill = false).padding(start = 10.dp).clearAndSetSemantics { }, color = LocalPaleta.current.avisoTexto)
                }
                Text("Ahora tienes ${plural(saldo, "moneda", "monedas")}", color = TextSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrimaryButton("Ir a la tienda", Ico.Tienda, Modifier.fillMaxWidth()) { siEsAdrede(alIrATienda) }
                    SecondaryButton("Cerrar", null, Modifier.fillMaxWidth()) { siEsAdrede(alCerrar) }
                }
            }
        }
    }
}

private fun copiar(c: Context, texto: String) {
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mi número de ARVIKO", texto))
    // Desde Android 13 el propio teléfono enseña lo que se copió.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(c, "Número copiado", Toast.LENGTH_SHORT).show()
}

private fun leerPortapapeles(c: Context): String? =
    c.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.take(MAX_PEGADO)

private fun compartir(c: Context, texto: String) {
    runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), null)) }
}
