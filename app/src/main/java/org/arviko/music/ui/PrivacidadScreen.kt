package org.arviko.music.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Mismo texto que docs/PRIVACIDAD.md y la web; una prueba avisa si dejan de coincidir. */
val AVISO_PRIVACIDAD: List<Pair<String, String>> = listOf(
    "Lo básico" to "ARVIKO Music no tiene cuentas ni estadísticas, y ARVIKO no pone publicidad. No manda nada a ARVIKO. Tu música, tus listas y lo que escuchas se quedan en tu teléfono.",
    "Permisos" to "Música: para encontrar las canciones del teléfono. Videos: solo si entras en Videos, para verlos o guardar su sonido como música; no salen del teléfono. Avisos: para los controles de reproducción, las descargas y los videos que creas para compartir. Ajustes del sistema: solo si eliges «Usar como tono de llamada».",
    "Audios que abres desde otra app" to "Si abres un audio desde tus archivos o WhatsApp y no está en tu música, la app guarda una copia temporal en el teléfono para poder tocarlo. La borra al abrir otro audio así o la próxima vez que se inicia. No se sube a ningún sitio.",
    "Fotos y videos que eliges" to "Si eliges una foto para una lista o para el fondo de la app, solo se abre esa foto, no tu galería. ARVIKO guarda en el teléfono una copia más pequeña, sin el lugar donde se hizo. La borra cuando la cambias, la quitas o borras la lista. No se sube a ningún sitio. Para un «Edit» eliges una foto o un video: la app abre solo ese, no lo cambia y hace un video nuevo en tu teléfono, sin el sonido del tuyo. No guarda copia del original, y el video nuevo solo sale de tu teléfono si tú lo compartes.",
    "Telegram" to "Solo si entras. Tu número y el código van directo a Telegram, no a ARVIKO. Telegram recibe también el modelo de tu teléfono, la versión de Android y de la app, y tu dirección IP, como con cualquier app suya. La sesión se guarda cifrada en el teléfono. La app solo lee tus canales, grupos y bots para mostrar audios y baja los que tú eliges. Si abres un artista recomendado, busca su canal público; solo te une a él si lo tocas. Cuando una canción de un canal aparece en tu pantalla, aunque no la escuches, la app avisa a Telegram y puede sumar una vista en esa publicación, como en su app. Avisa otra vez cuando la escuchas 5 segundos. El artista ve el número, no quién fue. Lo que escuchas sin descargar pasa por el teléfono solo mientras suena y se borra solo. «Cerrar sesión» la borra.",
    "Anuncios de Telegram" to "En algunos canales Telegram pone un anuncio y pide a todas las apps que lo enseñen. Lo elige Telegram, que sabe si lo viste o lo tocaste. ARVIKO no gana nada con él ni recibe esos datos.",
    "Letras" to "Para buscar la letra, el nombre de la canción, el artista, el álbum y la duración van a LRCLIB, una web libre de letras. Puedes apagarlo en Ajustes. Las letras que escribes o pegas tú, y sus tiempos, se quedan en tu teléfono: no se mandan a LRCLIB ni a ARVIKO.",
    "Pasar canciones y la app" to "Mientras compartes, quien esté en tu mismo Wi-Fi y tenga el código puede ver y bajar lo que elegiste. Al salir de esa pantalla se apaga.",
    "Compartir listas" to "La imagen y el enlace llevan el nombre de la lista y los nombres de sus canciones y artistas. Van dentro del propio enlace: la web de ARVIKO no los recibe. Los ve quien tenga la imagen o el enlace.",
    "Copia de seguridad" to "Es un archivo sin cifrar que se guarda donde tú elijas. Lleva tus listas, favoritas, historial, letras, cambios, monedas, los bailes elegidos, qué canciones y carpetas ocultaste y las fotos que pusiste, no las canciones. Guárdalo en un sitio de confianza.",
    "Regalos de monedas" to "Si entras en Regalos, la app inventa un número al azar que no dice nada de ti ni de tu teléfono. Se queda en este teléfono, no se envía solo y no va en la copia de seguridad: sale únicamente si tú lo copias o lo compartes. Los códigos de regalo se comprueban en el teléfono, sin internet. La copia de seguridad lleva cuántas monedas te regalaron y qué códigos para todos ya usaste, para que no se cobren dos veces.",
    "Actualizaciones" to "Si está activado, la app pregunta a la web de ARVIKO si hay versión nueva y pone al día la lista de artistas recomendados. Las canciones de muestra de esos artistas se bajan de ahí solo cuando las tocas. No manda datos tuyos; la web solo ve tu dirección IP, como cualquier página. Al conseguir un estilo de temporada, la app le pide a la misma web la fecha de hoy, sin decirle nada tuyo.",
    "Borrar todo" to "Si desinstalas la app se borra todo lo suyo. Se quedan la música que bajaste, en la carpeta Música, y las copias de seguridad que guardaste.",
)

/** Mismo texto que docs/TERMINOS.md y la web. */
val TERMINOS_USO: List<Pair<String, String>> = listOf(
    "Qué es" to "ARVIKO Music es un reproductor para la música que tienes en tu teléfono. No trae canciones, no las vende y no es una tienda ni una web de música. Al usarla aceptas estos términos.",
    "Precio" to "Es sin costo. No tiene compras dentro ni anuncios de ARVIKO. En algunos canales verás los anuncios que pone Telegram.",
    "Monedas" to "Se ganan escuchando o con un código de regalo, y solo sirven dentro de la app. No tienen valor en dinero: no se compran, no se venden ni se cambian por dinero.",
    "Tu música" to "Usa la app con música que tengas derecho a escuchar, guardar o pasar a otros. Tú eres responsable de lo que bajas, compartes y copias, y de respetar los derechos de autor.",
    "Telegram" to "Conectar Telegram es opcional. La app usa la API de Telegram, pero es independiente: no es de Telegram ni está respaldada por Telegram. Necesitas tu propia cuenta, tener la edad mínima que Telegram pide en tu país y cumplir sus términos. ARVIKO no escribe mensajes, solo se une a un canal si tocas «Unirme al canal» y no guarda ni pone lo que un canal protege. Escuchar sin descargar también gasta datos.",
    "En el carro" to "El modo carro no sustituye tu atención. Elige la música antes de salir o deja que lo haga otra persona, y cumple las leyes de tránsito.",
    "Volumen" to "Escuchar muy alto mucho tiempo daña el oído. Subir el volumen por encima de 100 también puede dañar altavoces o audífonos.",
    "Sin garantía" to "La app se ofrece «tal cual». Puede fallar o dejar de funcionar una parte si cambian Android, Telegram o LRCLIB. Guarda copias de lo que te importe. En la medida en que lo permita la ley, ARVIKO no responde de pérdidas ni daños por usarla.",
    "Descarga segura" to "Bájala solo de arviko-app.github.io o recíbela de alguien de confianza. Todas las versiones oficiales van firmadas con la misma llave y Android no deja actualizar con una copia cambiada.",
    "Nombre y dibujo" to "No uses el nombre ARVIKO ni su dibujo para presentar otra app como si fuera la oficial.",
    "Cambios y contacto" to "Si cambian estos términos, lo diremos en las novedades de la versión. Se rigen por las leyes de la República de Cuba, sin perjuicio de los derechos que te den las leyes de tu país. Dudas: arviko.app@gmail.com.",
)

@Composable
fun AvisoPrivacidad(onDismiss: () -> Unit) = TextoLegal("Tu privacidad", AVISO_PRIVACIDAD, onDismiss)

@Composable
fun AvisoTerminos(onDismiss: () -> Unit) = TextoLegal("Términos de uso", TERMINOS_USO, onDismiss)

@Composable
private fun TextoLegal(nombre: String, partes: List<Pair<String, String>>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardHigh,
        confirmButton = { TextButton(onDismiss) { Text("Entendido") } },
        title = { Text(nombre) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                partes.forEach { (titulo, texto) ->
                    Text(titulo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(texto, color = TextSoft, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
            }
        },
    )
}
