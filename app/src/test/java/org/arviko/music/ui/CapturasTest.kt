package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

// Capturas para revisar el diseño a ojo (se guardan en app/build/capturas). No comprueban nada.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h800dp-xhdpi")
class CapturasTest {
    @get:Rule val regla = createComposeRule()

    private fun guardar(nombre: String, contenido: @Composable () -> Unit) {
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { contenido() } }
        regla.mainClock.advanceTimeBy(1500)
        val bmp = regla.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/capturas").apply { mkdirs() }
        File(dir, "$nombre.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as org.arviko.music.App
    private val vm by lazy {
        // En Robolectric el servicio de música no puede conectarse de verdad: si lo intenta, revienta.
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        org.arviko.music.MusicViewModel(app)
    }

    @Composable private fun Pantalla(contenido: @Composable () -> Unit) {
        androidx.compose.foundation.layout.Box(Modifier.background(Black)) { contenido() }
    }

    @Test fun pantallas() {
        val lista = listOf<Pair<String, @Composable () -> Unit>>(
            "1-bienvenida" to { Bienvenida(false, {}, {}) },
            "2-inicio" to { HomeScreen(vm) {} },
            "3-pistas" to { TracksScreen(vm) {} },
            "4-listas" to { ListsScreen(vm) {} },
            "5-ajustes" to { SettingsScreen(vm, {}, {}) {} },
            "6-reproductor" to { NowPlayingScreen(vm, {}, {}) },
            "7-sonido" to { SoundScreen {} },
        )
        val dir = File("build/capturas").apply { mkdirs() }
        var actual by androidx.compose.runtime.mutableStateOf(0)
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { Pantalla { lista[actual].second() } } }
        lista.forEachIndexed { i, (nombre, _) ->
            actual = i
            regla.mainClock.advanceTimeBy(2000)
            val bmp = regla.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$nombre.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun descargas() {
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        val tvm = org.arviko.music.TelegramViewModel(app)
        guardar("8-descargas") { Pantalla { DescargasTab(tvm) {} } }
    }

    @Test @Config(qualifiers = "es-w390dp-h800dp-xhdpi") fun indicadorDeTelegram() = guardar("8b-telegram-conectado") {
        Pantalla {
            androidx.compose.foundation.layout.Column {
                for (c in org.arviko.music.telegram.Conexion.entries) Cabecera("Descargas") {
                    EstadoTelegram(c, Modifier.padding(end = 4.dp))
                    BotonCabecera(Ico.Repeat, "Revisar ahora") {}
                    BotonCabecera(Ico.Settings, "Ajustes") {}
                }
            }
        }
    }

    @Test fun avisoCancionesNuevas() {
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        // TDLib es código nativo y no carga en Robolectric: se arma una TelegramMusic vacía que solo sabe decir qué canciones ya están guardadas.
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val falsa = unsafe.allocateInstance(org.arviko.music.telegram.TelegramMusic::class.java)
        org.arviko.music.telegram.TelegramMusic::class.java.getDeclaredField("library").apply { isAccessible = true }.set(falsa, app.library)
        org.arviko.music.telegram.TelegramMusic::class.java.getDeclaredField("visitas").apply { isAccessible = true }.set(falsa, org.arviko.music.telegram.Visitas(org.arviko.music.telegram.PuertoFalso { org.drinkless.tdlib.TdApi.Ok() }))
        org.arviko.music.App::class.java.getDeclaredField("telegram\$delegate").apply { isAccessible = true }.set(app, lazyOf(falsa))
        val tvm = org.arviko.music.TelegramViewModel(app)
        fun audio(m: Long, t: String, a: String, seg: Int, mb: Long) = org.arviko.music.telegram.AudioTg(1, m, t, a, seg, "$t.mp3", "audio/mpeg", mb * 1_000_000, m.toInt(), null, null, 0)
        val nuevas = org.arviko.music.CanalNuevo("Canciones del patio", org.arviko.music.telegram.NuevasDeChat(1, listOf(
            audio(1, "Café con lluvia", "Trío Azotea", 204, 5), audio(2, "Mango verde", "Los del Balcón", 238, 6), audio(3, "Tejado y luna", "Nube Bajita", 187, 4),
        ), 3))
        tvm.revision.value = org.arviko.music.Revision.Resultados(listOf(nuevas))
        tvm.elegidasRevision.value = setOf(org.arviko.music.telegram.claveDe(nuevas.resultado.audios[0]))
        guardar("9-aviso-canciones-nuevas") { Pantalla { RevisionDeInicio(tvm) } }
    }

    @Test fun volumen() {
        val lista = listOf<Pair<String, @Composable () -> Unit>>(
            "10-volumen-A" to {
                androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
                    listOf(0, 60, 100, 220).forEach { PanelVolumenHorizontal(it) }
                }
            },
            "11-volumen-B" to {
                Row(Modifier.padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    listOf(0, 60, 100, 220).forEach { PanelVolumenVertical(it) }
                }
            },
            "12-volumen-aviso" to { Column(Modifier.padding(20.dp)) { ContenidoAvisoVolumen({}, {}) } },
        )
        val dir = File("build/capturas").apply { mkdirs() }
        var actual by androidx.compose.runtime.mutableStateOf(0)
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { Pantalla { lista[actual].second() } } }
        lista.forEachIndexed { i, (nombre, _) ->
            actual = i
            regla.mainClock.advanceTimeBy(1200)
            val bmp = regla.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$nombre.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    // Las fotos del README salen de aquí: canciones, artistas y portadas inventados, nunca de la música de nadie.
    private val inventadas = listOf(
        "Café con lluvia" to "Trío Azotea", "Malecón a las seis" to "Marea Lenta", "Satélite de barrio" to "Radio Tejado", "Domingo sin reloj" to "Los del Balcón",
        "Ventana encendida" to "Marea Lenta", "Bicicleta azul" to "Nube Bajita", "Postal de agosto" to "Trío Azotea", "Mango verde" to "Los del Balcón",
        "El faro duerme" to "Marea Lenta", "Arena en los zapatos" to "Nube Bajita", "Baila la escoba" to "Los del Balcón", "Carta sin sello" to "Trío Azotea",
        "Semáforo en azul" to "Radio Tejado", "Dos cucharadas" to "Los del Balcón", "Luces de feria" to "Radio Tejado", "Siesta larga" to "Nube Bajita",
        "Mapa de tu risa" to "Trío Azotea", "Pasos en la escalera" to "Marea Lenta", "Última parada" to "Radio Tejado", "Tejado y luna" to "Nube Bajita",
        "Guitarra en la maleta" to "Trío Azotea", "Vuelvo en verano" to "Marea Lenta", "Patio de atrás" to "Los del Balcón", "Cometa de papel" to "Nube Bajita",
    )
    private val discos = listOf("Azotea", "Marea Lenta", "Frecuencia Tejado", "Balcón", "Bajito")

    private fun portadaDePrueba(n: Int, a: Int, b: Int): String {
        val m = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(m); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 600f, a, b, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 600f, 600f, p); p.shader = null
        fun ola(y: Float, alto: Float, color: Int) { val t = android.graphics.Path(); t.moveTo(0f, 600f); t.lineTo(0f, y); for (x in 0..600 step 10) t.lineTo(x.toFloat(), y + alto * kotlin.math.sin(x / 95.0 + y).toFloat()); t.lineTo(600f, 600f); t.close(); p.color = color; c.drawPath(t, p) }
        when (n) {
            0 -> { p.color = 0xFFFFD9A0.toInt(); c.drawCircle(300f, 270f, 120f, p); p.color = b; for (i in 0..5) c.drawRect(150f, 270f + i * 22, 450f, 274f + i * 24, p); listOf(0 to 170, 110 to 250, 210 to 140, 330 to 220, 430 to 180, 520 to 270).forEach { (x, h) -> p.color = 0xFF12060C.toInt(); c.drawRect(x.toFloat(), 600f - h, x + 118f, 600f, p); p.color = 0xFFFFC46B.toInt(); for (k in 0..2) c.drawRect(x + 22f + k * 30, 625f - h, x + 36f + k * 30, 645f - h, p) } }
            1 -> { p.color = 0xEEFFFFFF.toInt(); c.drawCircle(420f, 170f, 70f, p); ola(330f, 26f, 0x55FFFFFF); ola(400f, 30f, 0x771BFBFD); ola(480f, 24f, 0xCC04283F.toInt()) }
            2 -> { p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 14f; for (i in 1..6) { p.color = (0xFF - i * 34 shl 24) or 0x1BFBFD; c.drawArc(300f - i * 55, 330f - i * 55, 300f + i * 55, 330f + i * 55, 205f, 130f, false, p) }; p.style = android.graphics.Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt(); c.drawCircle(300f, 330f, 24f, p); c.drawRect(293f, 330f, 307f, 600f, p) }
            3 -> { p.color = 0xFF2C0F06.toInt(); c.drawRect(0f, 450f, 600f, 470f, p); for (x in 20..600 step 56) c.drawRect(x.toFloat(), 470f, x + 12f, 600f, p); listOf(130f, 300f, 470f).forEachIndexed { i, x -> p.color = 0xFF2C0F06.toInt(); c.drawRect(x - 40, 390f, x + 40, 450f, p); p.color = listOf(0xFF2F8F5B, 0xFF3FB574, 0xFF257A4C)[i].toInt(); for (k in -2..2) { c.save(); c.rotate(k * 26f, x, 390f); c.drawOval(x - 16, 240f, x + 16, 392f, p); c.restore() } } }
            else -> { p.color = 0xFFFFFFFF.toInt(); for (i in 0..40) c.drawCircle((i * 137 % 600).toFloat(), (i * 89 % 380).toFloat(), 2f + i % 3, p); p.color = 0xFFF2F0DC.toInt(); c.drawCircle(300f, 230f, 90f, p); p.color = a; c.drawCircle(338f, 208f, 80f, p); p.color = 0xFFBFD2FF.toInt(); listOf(150f to 430f, 230f to 395f, 320f to 385f, 410f to 420f, 470f to 445f).forEach { (x, y) -> c.drawCircle(x, y, 72f, p) }; c.drawRect(150f, 430f, 470f, 516f, p) }
        }
        return File(app.filesDir, "p$n.png").apply { outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
    }

    /** La barra y la letra van por la mitad: sin servicio de música, la app siempre estaría en 0:00. */
    private fun fingirPosicion(ms: Long) {
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val mando = unsafe.allocateInstance(androidx.media3.session.MediaController::class.java)
        fun poner(o: Any, campo: String, valor: Any?) = o.javaClass.getDeclaredField(campo).apply { isAccessible = true }.set(o, valor)
        val campo = mando.javaClass.getDeclaredField("impl")
        poner(mando, "impl", java.lang.reflect.Proxy.newProxyInstance(campo.type.classLoader, arrayOf(campo.type)) { _, metodo, _ ->
            when (metodo.returnType) { Long::class.javaPrimitiveType -> ms; Boolean::class.javaPrimitiveType -> true; Int::class.javaPrimitiveType -> 0; Float::class.javaPrimitiveType -> 1f; else -> null }
        })
        poner(mando, "applicationHandler", android.os.Handler(android.os.Looper.getMainLooper()))
        poner(app.player, "controller", mando)
    }

    /** La app entera con datos, en el tamaño del teléfono de los bocetos, para ponerla al lado de ellos. */
    @Test @Config(qualifiers = "es-w405dp-h896dp-xhdpi") fun aplicacion() {
        // Si el primero en tocar los búferes de Android es un hilo que se cancela, Robolectric cierra la máquina entera.
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(4))
        val shadow = org.robolectric.Shadows.shadowOf(app)
        shadow.grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.ACCESS_NETWORK_STATE)
        shadow.declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        val portadas = listOf(0xFFB23A48 to 0xFF3A0F2B, 0xFF1D7FA8 to 0xFF06263A, 0xFF10356B to 0xFF050B1F, 0xFFE2A24A to 0xFF9A4522, 0xFF2B3A8C to 0xFF0D1233).mapIndexed { i, (a, b) -> portadaDePrueba(i, a.toInt(), b.toInt()) }
        val artistas = listOf("Trío Azotea", "Marea Lenta", "Radio Tejado", "Los del Balcón", "Nube Bajita")
        val canciones = inventadas.mapIndexed { i, (t, a) -> val d = artistas.indexOf(a); org.arviko.music.data.Song(i + 1L, t, a, discos[d], d.toLong(), 170_000L + i * 4000, 1_760_000_000L - i * 86_400, "/storage/emulated/0/Music/c$i.mp3", portadas[d]) }
        fun <T> flujo(o: Any, campo: String): kotlinx.coroutines.flow.MutableStateFlow<T> { @Suppress("UNCHECKED_CAST") return o.javaClass.getDeclaredField(campo).apply { isAccessible = true }.get(o) as kotlinx.coroutines.flow.MutableStateFlow<T> }
        flujo<List<org.arviko.music.data.Song>>(app.library, "_songs").value = canciones; flujo<Boolean>(app.library, "_loaded").value = true
        val estado = flujo<org.arviko.music.player.PlayerState>(app.player, "_state")
        estado.value = org.arviko.music.player.PlayerState(1, true, canciones.map { it.id }, 0, false, 0, 170_000, "FLAC · 912 kbps · 44,1 kHz"); fingirPosicion(87_000)
        kotlinx.coroutines.runBlocking {
            for ((n, c) in listOf("Para correr" to listOf(1L, 2, 3, 4, 7, 11), "Noches de lluvia" to listOf(20L, 5, 9, 1), "Fiesta en el patio" to listOf(11L, 13, 8, 15, 6))) app.library.dao.appendToPlaylist(app.library.dao.insert(org.arviko.music.data.PlaylistEntity(name = n)), c)
            app.library.dao.addFavorite(org.arviko.music.data.Favorite(1, 1))
            for (i in 0 until 30) app.library.dao.addPlay(org.arviko.music.data.Play(songId = (i % 7) + 1L, playedAt = java.time.LocalDate.now().minusDays(1L + i % 3).atTime(20, i).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), listenedMs = 170_000))
            org.arviko.music.data.Letras.guardar(app, 1, "[00:00.00]Huele a café la mañana\n[00:40.00]la lluvia toca el portal\n[01:20.00]y en el vapor de la taza\n[01:26.00]dibujo un barco de sal\n[01:32.00]Que llueva, que llueva más\n[01:38.00]que no hay prisa por salir\n[01:44.00]si la ciudad se va flotando\n[01:50.00]yo me quedo por aquí")
        }
        // Un año largo de escuchas, para que «Tus resúmenes» salga lleno en Inicio.
        kotlinx.coroutines.runBlocking {
            val hoy = java.time.LocalDate.now(); val zona = java.time.ZoneId.systemDefault()
            for (d in 8..430L step 2) for (k in 0..4) { val s = canciones[((d + k) % 9).toInt()]; app.library.dao.addPlay(org.arviko.music.data.Play(songId = s.id, playedAt = hoy.minusDays(d).atTime(9 + k * 3, 0).atZone(zona).toInstant().toEpochMilli(), listenedMs = 180_000, titulo = s.title, artista = s.artist)) }
        }
        flujo<Set<Long>?>(app.library, "_enTelefono").value = canciones.mapTo(HashSet()) { it.id }
        fun <T> vacio(c: Class<T>): T { val u = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe; @Suppress("UNCHECKED_CAST") return u.allocateInstance(c) as T }
        fun poner(o: Any, campo: String, valor: Any?) { val f = generateSequence<Class<*>>(o.javaClass) { it.superclass }.firstNotNullOf { runCatching { it.getDeclaredField(campo) }.getOrNull() }; f.isAccessible = true; f.set(o, valor) }
        val tg = vacio(org.arviko.music.telegram.TelegramMusic::class.java); poner(tg, "library", app.library)
        poner(tg, "sesion", kotlinx.coroutines.flow.MutableStateFlow<org.arviko.music.telegram.EstadoSesion>(org.arviko.music.telegram.EstadoSesion.PideTelefono))
        val cliente = vacio(org.arviko.music.telegram.ClienteTd::class.java); poner(cliente, "memoria", app.getSharedPreferences("telegram_sesion", 0)); poner(tg, "cliente", cliente)
        poner(cliente, "estado", kotlinx.coroutines.flow.MutableStateFlow<org.arviko.music.telegram.EstadoSesion>(org.arviko.music.telegram.EstadoSesion.Lista))
        poner(cliente, "enlace", kotlinx.coroutines.flow.MutableStateFlow<org.drinkless.tdlib.TdApi.ConnectionState?>(org.drinkless.tdlib.TdApi.ConnectionStateReady()))
        poner(tg, "red", org.arviko.music.telegram.RedWifi(app)); poner(tg, "visitas", org.arviko.music.telegram.Visitas(org.arviko.music.telegram.PuertoFalso { org.drinkless.tdlib.TdApi.Ok() }))
        poner(app, "telegram\$delegate", lazyOf(tg))
        val tvm = org.arviko.music.TelegramViewModel(app); val cvm = org.arviko.music.CompartirViewModel(app)
        regla.mainClock.autoAdvance = false
        // FONDO=Oscuro COLOR=Verde saca las mismas fotos con otros colores.
        val conFondo = System.getenv("FONDO")?.let(org.arviko.music.data.Fondo::valueOf); val conColor = System.getenv("COLOR")?.let(org.arviko.music.data.ColorPrincipal::valueOf)
        conFondo?.let(org.arviko.music.data.Settings::setFondo); conColor?.let(org.arviko.music.data.Settings::setColorPrincipal)
        val prefijo = listOfNotNull("app", conFondo?.name, conColor?.name).joinToString("-")
        regla.setContent { ArvikoTheme { Pantalla { org.arviko.music.MainContent(vm, tvm, cvm) } } }
        fun raices() = regla.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        fun esperar(ms: Long = 2400) = repeat(8) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(60); regla.mainClock.advanceTimeBy(ms / 8) }
        fun foto(nombre: String, quieta: Boolean = true) {
            if (quieta) esperar()
            val vistas = raices().map { (it.root as androidx.compose.ui.platform.ViewRootForTest).view }
            val b = Bitmap.createBitmap(vistas[0].width, vistas[0].height, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
            vistas.forEach { v -> val l = IntArray(2); v.getLocationInWindow(l); c.save(); if (v.height < b.height) c.translate(0f, (b.height - v.height).toFloat()); v.draw(c); c.restore() }
            File("build/capturas").apply { mkdirs() }.let { d -> File(d, "$prefijo-$nombre.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        fun tocar(que: String) {
            fun todos(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap(::todos)
            fun texto(n: androidx.compose.ui.semantics.SemanticsNode) = n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString { it.text } ?: n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.joinToString().orEmpty()
            val n = raices().asReversed().firstNotNullOfOrNull { r -> todos(r).firstOrNull { n -> texto(n) == que && generateSequence(n) { it.parent }.any { androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config } } } ?: error("no encuentro «$que»: " + raices().flatMap(::todos).map(::texto).filter { it.isNotBlank() })
            val a = generateSequence(n) { it.parent }.first { androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config }
            regla.runOnUiThread { a.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?.invoke() }; esperar()
        }
        if (System.getenv("TIENDA") != null) {
            flujo<org.arviko.music.data.Cuenta>(org.arviko.music.data.Monedas, "_cuenta").value = org.arviko.music.data.Cuenta(1240 * 60_000L + 400 * 60_000L, mapOf("icono.Vinilo" to 250, "icono.Limpio" to 150), java.time.LocalDate.now().toEpochDay(), (1640 - 38) * 60_000L)
            fun ver(d: Dest, n: String) { regla.runOnUiThread { vm.pila.clear(); vm.pila += d }; foto("tienda-$n") }
            regla.runOnUiThread { vm.pila.clear() }; tocar("Inicio"); foto("tienda-inicio")
            ver(Dest.Tienda, "iconos"); tocar("Aspectos"); foto("tienda-aspectos"); tocar("Míos"); foto("tienda-mios")
            ver(Dest.VerPremio(org.arviko.music.data.Aspecto.Neon), "neon"); ver(Dest.VerPremio(org.arviko.music.data.Aspecto.OroNegro), "caro"); ver(Dest.VerPremio(org.arviko.music.data.IconoApp.Pirata), "pirata")
            ver(Dest.Apariencia, "apariencia"); regla.runOnUiThread { vm.pila.clear() }
            regla.runOnUiThread { vm.reproductorAbierto = true }; esperar(); flujo<Boolean>(org.arviko.music.data.Monedas, "_sinVolumen").value = true; foto("tienda-sin-volumen"); flujo<Boolean>(org.arviko.music.data.Monedas, "_sinVolumen").value = false
            tocar("Compartir canción"); foto("clip-foto"); tocar("Video"); esperar(); foto("clip-elegir")
            val taller = app.clips
            flujo<org.arviko.music.clip.EstadoClip>(taller, "_estado").value = org.arviko.music.clip.EstadoClip.Creando(1, 0.64f); foto("clip-creando")
            flujo<org.arviko.music.clip.EstadoClip>(taller, "_estado").value = org.arviko.music.clip.EstadoClip.Listo(1, "Café con lluvia", File(app.cacheDir, "x.mp4"), 30_000, org.arviko.music.clip.FormaClip.Vertical); foto("clip-listo")
            return
        }
        // ARTISTAS=1 saca la fila, la lista y la página del artista en sus tres casos, y los apartados nuevos de la tienda.
        if (System.getenv("ARTISTAS") != null) {
            val uno = org.arviko.music.acerca.ArtistasRecomendados.interpretar(app.assets.open("artistas.json").bufferedReader().readText())!!.single()
            val conMuestras = uno; val sinMuestras = uno.copy(muestras = emptyList())
            flujo<List<org.arviko.music.acerca.Artista>>(org.arviko.music.acerca.ArtistasRecomendados, "_lista").value = listOf(conMuestras, uno.copy(nombre = "Otro artista"), uno.copy(nombre = "Tercero"))
            fun ver(d: Dest, n: String) { regla.runOnUiThread { vm.pila.clear(); vm.pila += d }; foto(n) }
            app.getSharedPreferences("telegram_sesion", 0).edit().putBoolean("conectado", false).commit()
            regla.runOnUiThread { vm.pila.clear() }; tocar("Inicio"); foto("artistas-inicio")
            ver(Dest.Artistas, "artistas-lista"); ver(Dest.VerArtista(conMuestras), "artista-muestras"); ver(Dest.VerArtista(sinMuestras), "artista-youtube")
            flujo<org.arviko.music.data.Cuenta>(org.arviko.music.data.Monedas, "_cuenta").value = org.arviko.music.data.Cuenta(1240 * 60_000L)
            ver(Dest.Tienda, "tienda-iconos")
            for (p in listOf("Temporada", "Letras", "Ondas", "Accesorios")) { tocar(p); foto("tienda-$p") }
            ver(Dest.VerPremio(org.arviko.music.data.Aspecto.Medianoche), "premio-en-fecha"); ver(Dest.VerPremio(org.arviko.music.data.Aspecto.Carnaval), "premio-fuera")
            return
        }
        // ASPECTOS=1 (o los nombres, con comas) saca los aspectos y el de siempre en las pantallas donde más cambian, y nada más.
        if (System.getenv("ASPECTOS") != null) {
            val pedidos = System.getenv("ASPECTOS").split(",")
            for (a in (listOf<org.arviko.music.data.Aspecto?>(null) + org.arviko.music.data.Aspecto.entries).filter { pedidos == listOf("1") || "$it" in pedidos }) {
                flujo<org.arviko.music.data.Aspecto?>(org.arviko.music.data.Monedas, "_aspecto").value = a
                for (t in listOf("Inicio", "Pistas")) { tocar(t); foto("aspecto-$a-$t") }
                regla.runOnUiThread { vm.reproductorAbierto = true }; foto("aspecto-$a-reproductor"); estado.value = estado.value.copy(isPlaying = false); foto("aspecto-$a-duerme"); estado.value = estado.value.copy(isPlaying = true); regla.runOnUiThread { vm.reproductorAbierto = false }; esperar()
                regla.runOnUiThread { vm.pila.clear(); vm.pila += Dest.Settings }; foto("aspecto-$a-ajustes"); regla.runOnUiThread { vm.pila.clear() }; esperar()
            }
            flujo<org.arviko.music.data.Aspecto?>(org.arviko.music.data.Monedas, "_aspecto").value = null
            return
        }
        for (t in listOf("Inicio", "Pistas", "Artistas", "Listas", "Descargas")) { tocar(t); foto(t) }
        tocar("Inicio"); vm.resumenes.value?.recientes?.firstOrNull()?.let { r ->
            regla.runOnUiThread { vm.resumenAbierto = r.lapso }; foto("resumen"); regla.runOnUiThread { vm.resumenAbierto = null }; esperar()
        }
        tocar("Pistas"); tocar("Más opciones"); foto("menu-cancion"); tocar("Editar canción"); foto("editar"); tocar("Cancelar"); esperar()
        vm.pila.clear(); regla.runOnUiThread { vm.reproductorAbierto = true }
        for (i in 1..6) { regla.mainClock.advanceTimeBy(64); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); foto("abre-$i", quieta = false) }
        esperar()
        regla.runOnUiThread { vm.reproductorAbierto = false }
        for (i in 1..5) { regla.mainClock.advanceTimeBy(64); foto("cierra-$i", quieta = false) }
        esperar(); foto("cerrado"); regla.runOnUiThread { vm.reproductorAbierto = true }; esperar()
        foto("reproductor"); tocar("Letra"); foto("letra"); tocar("Ajustar"); foto("ajustar"); tocar("Listo"); tocar("Cerrar"); tocar("Compartir canción"); foto("compartir")
        regla.runOnUiThread { vm.reproductorAbierto = false }; esperar()
        org.arviko.music.data.Settings.setColoresPortada(false); regla.runOnUiThread { vm.reproductorAbierto = true }; foto("reproductor-negro"); org.arviko.music.data.Settings.setColoresPortada(true)
        regla.runOnUiThread { vm.reproductorAbierto = false }; esperar()
        for ((n, d) in linkedMapOf("ajustes" to Dest.Settings, "apariencia" to Dest.Apariencia, "numeros" to Dest.Resumen(org.arviko.music.data.Periodo.Semana), "artista" to Dest.Artist("Marea Lenta"), "cola" to Dest.Queue, "albumes" to Dest.Albums, "buscar" to Dest.Search, "sonido" to Dest.Sound, "telegram" to Dest.Telegram, "compartir-telefono" to Dest.Compartir)) { regla.runOnUiThread { vm.pila.clear(); vm.pila += d }; foto(n) }
        regla.runOnUiThread { vm.pila.clear(); vm.modoCarro = true }; foto("carro"); regla.runOnUiThread { vm.modoCarro = false }; esperar()
        regla.runOnUiThread { vm.pila.clear() }; org.arviko.music.data.Settings.setCristal(true); tocar("Pistas"); foto("cristal-pistas"); org.arviko.music.data.Settings.setCristal(false)
        app.getSharedPreferences("telegram_sesion", 0).edit().putBoolean("conectado", true).commit()
        val fichas = org.arviko.music.telegram.FichasDeChats(app); val tipos = org.arviko.music.telegram.TipoChat.entries
        listOf("Canciones del patio" to 214, "Discos de la azotea" to 96, "Los del barrio" to 58).forEachIndexed { i, (n, c) -> fichas.guardar(org.arviko.music.telegram.FichaChat(org.arviko.music.telegram.ChatTg(i + 1L, n, tipos[i / 2], null, null), c)) }
        org.arviko.music.telegram.AlmacenRevisionPrefs(app).guardarElegidos(setOf(1, 2, 3))
        fun audio(chat: Long, m: Long) = org.arviko.music.telegram.AudioTg(chat, m, inventadas[m.toInt()].first, inventadas[m.toInt()].second, 204, "$m.mp3", "audio/mpeg", 3_400_000, m.toInt(), null, null, 0)
        tvm.novedades.value = listOf(org.arviko.music.CanalNuevo("Canciones del patio", org.arviko.music.telegram.NuevasDeChat(1, listOf(audio(1, 1), audio(1, 2)), 2)), org.arviko.music.CanalNuevo("Discos de la azotea", org.arviko.music.telegram.NuevasDeChat(2, listOf(audio(2, 3)), 3)))
        val clave = org.arviko.music.telegram.claveDe(audio(1, 9))
        flujo<Map<org.arviko.music.telegram.ClaveAudio, org.arviko.music.telegram.AudioTg>>(tvm, "_enCurso").value = mapOf(clave to audio(1, 9))
        flujo<Map<org.arviko.music.telegram.ClaveAudio, org.arviko.music.Progreso>>(tvm, "_progreso").value = mapOf(clave to org.arviko.music.Progreso.Bajando(2_100_000, 3_400_000))
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        val conRed = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { org.robolectric.Shadows.shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, conRed)
        tocar("Inicio"); tocar("Descargas"); foto("descargas-llena")
        estado.value = org.arviko.music.player.PlayerState(); tocar("Inicio"); foto("inicio-vacio")
    }

    @Test @Config(qualifiers = "es-w405dp-h896dp-xhdpi") fun widget() {
        val manager = android.appwidget.AppWidgetManager.getInstance(app)
        val id = org.robolectric.Shadows.shadowOf(manager).createWidget(org.arviko.music.widget.WidgetMusic::class.java, org.arviko.music.R.layout.widget_music)
        val portadas = listOf(0xFFB23A48 to 0xFF3A0F2B, 0xFF1D7FA8 to 0xFF06263A, 0xFF10356B to 0xFF050B1F, 0xFFFFFFFF to 0xFFEEEEEE)
        val d = app.resources.displayMetrics.density
        val hoja = Bitmap.createBitmap((393 * d).toInt(), (110 * d * portadas.size).toInt(), Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(hoja); c.drawColor(0xFF2A2F36.toInt())
        portadas.forEachIndexed { i, (a, b) ->
            org.arviko.music.widget.WidgetMusic.guardar(app, listOf("Café con lluvia", "Malecón a las seis", "Satélite de barrio", "Una canción con un nombre larguísimo que no cabe")[i], listOf("Trío Azotea", "Marea Lenta", "Radio Tejado", "Los del Balcón")[i], i % 2 == 0, android.graphics.BitmapFactory.decodeFile(portadaDePrueba(i, a.toInt(), b.toInt())))
            org.arviko.music.widget.WidgetMusic.pintar(app)
            val v = org.robolectric.Shadows.shadowOf(manager).getViewFor(id)
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec((361 * d).toInt(), android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec((92 * d).toInt(), android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            c.save(); c.translate(16 * d, (9 + 110 * i) * d); v.draw(c); c.restore()
        }
        File("build/capturas").apply { mkdirs() }.let { dir -> File(dir, "widget.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun mascotaGrande() {
        val moods = listOf(MascotMood.Dancing, MascotMood.Greeting, MascotMood.Clapping, MascotMood.Loading, MascotMood.Switch, MascotMood.Headphones, MascotMood.Scratching)
        guardar("mascota-grande") {
            Column(Modifier.background(Black)) {
                moods.forEach { m ->
                    Row { listOf(0f, .15f, .4f, .7f).forEach { q -> Image(retrato(270, m, q).asImageBitmap(), null, Modifier.size(90.dp)) } }
                }
            }
        }
    }

    /** Fotogramas sueltos para los GIF del README (los junta herramientas/fotos-readme.py). */
    @Test fun fotogramasDeLaMascota() {
        val dir = File("build/capturas/mascota").apply { mkdirs() }
        for (m in listOf(MascotMood.Dancing, MascotMood.Loading, MascotMood.Searching, MascotMood.Sleeping, MascotMood.Celebrate)) for (f in 0 until m.duraMs / 80)
            File(dir, "${m.name}-$f-80.png").outputStream().use { retrato(320, m, f * 80f / m.duraMs).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun mascota() {
        val moods = MascotMood.entries
        guardar("mascota") {
            Column(Modifier.background(Black).padding(4.dp)) {
                moods.forEach { m ->
                    Row {
                        Text(m.name, fontSize = 8.sp, modifier = Modifier.size(52.dp, 40.dp))
                        (0 until 8).forEach { f ->
                            Image(retrato(114, m, f / 8f).asImageBitmap(), null, Modifier.size(38.dp))
                        }
                    }
                }
            }
        }
    }

    @Test fun laFotoDelCanalSaleDentroDeSuLista() {
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        val foto = File(app.filesDir, "canal.png").apply {
            outputStream().use { s -> Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00FF00.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, s) }
        }
        val id = kotlinx.coroutines.runBlocking { app.library.dao.insert(org.arviko.music.data.PlaylistEntity(name = "Canal", coverPath = foto.path)) }
        val vm = org.arviko.music.MusicViewModel(app)
        regla.setContent { ArvikoTheme { Pantalla { DetailScreen(Dest.Playlist(id), vm, {}) {} } } }
        fun verdes(): Int {
            val b = regla.onRoot().captureToImage().asAndroidBitmap()
            var n = 0
            for (x in 0 until b.width step 4) for (y in 0 until b.height step 4) if (b.getPixel(x, y) == 0xFF00FF00.toInt()) n++
            return n
        }
        regla.waitUntil(10_000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); verdes() > 200 }
    }
}
