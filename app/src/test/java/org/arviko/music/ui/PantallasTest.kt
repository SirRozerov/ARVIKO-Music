package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.arviko.music.video.EsquinasDelVideo
import androidx.compose.ui.text.TextLayoutResult
import org.arviko.music.*
import org.arviko.music.data.*
import org.arviko.music.descargas.*
import org.arviko.music.player.PlayerState
import org.arviko.music.telegram.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Abre todas las pantallas, hojas y diálogos en muchos tamaños y letras, y busca lo que se rompe:
 * texto cortado o partido por la mitad de una palabra, botones aplastados o fuera de la pantalla.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h640dp-xhdpi")
class PantallasTest(private val ancho: Int, private val alto: Int, private val letra: Float) {
    companion object {
        private val TAMANOS = listOf(320 to 480, 320 to 568, 360 to 640, 411 to 891, 800 to 1280)

        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}x{1} letra {2}")
        fun casos(): List<Array<Any>> {
            val vueltos = TAMANOS + TAMANOS.map { it.second to it.first }
            val partida = listOf(411 to 400, 411 to 300)
            // Todas tardan unos 15 minutos: con PANTALLAS="320x480-1.0,..." se miran solo algunas.
            val solo = System.getenv("PANTALLAS")?.split(',')
            return (vueltos + partida).flatMap { (w, h) -> listOf(1f, 1.3f, 2f).map { arrayOf<Any>(w, h, it) } }.filter { solo == null || "${it[0]}x${it[1]}-${it[2]}" in solo }
        }
    }

    private val regla = createComposeRule()
    @get:Rule val cadena: RuleChain = RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.setQualifiers("es-w${ancho}dp-h${alto}dp-${if (ancho > alto) "land" else "port"}-mdpi")
                RuntimeEnvironment.setFontScale(letra)
                base.evaluate()
            }
        }
    }).around(regla)

    private val app get() = RuntimeEnvironment.getApplication() as App
    private val caso get() = "${ancho}x$alto-${letra}"
    private val dir get() = File("build/pantallas/$caso").apply { mkdirs() }
    private val fallos = linkedSetOf<String>()

    private fun poner(objeto: Any, campo: String, valor: Any?) {
        var c: Class<*>? = objeto.javaClass
        while (c != null) {
            val f = runCatching { c!!.getDeclaredField(campo) }.getOrNull()
            if (f != null) { f.isAccessible = true; f.set(objeto, valor); return }
            c = c.superclass
        }
        error("sin campo $campo")
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> flujo(objeto: Any, campo: String) = objeto.javaClass.getDeclaredField(campo).apply { isAccessible = true }.get(objeto) as kotlinx.coroutines.flow.MutableStateFlow<T>

    private fun <T> vacio(c: Class<T>): T {
        val u = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        @Suppress("UNCHECKED_CAST") return u.allocateInstance(c) as T
    }

    private val canciones = (1..40).map {
        Song(it.toLong(), if (it == 1) "Una canción con un título muy largo para una pantalla pequeña (en vivo)" else "Canción $it", "Artista ${it % 7}", "Álbum ${it % 5}", (it % 5).toLong(), 180_000L + it * 1000, 1_760_000_000L + it * 86_400, "/storage/emulated/0/Music/Carpeta ${it % 3}/c$it.mp3")
    }
    private val sesion = kotlinx.coroutines.flow.MutableStateFlow<EstadoSesion>(EstadoSesion.PideTelefono)

    private fun nodos(n: SemanticsNode): Sequence<SemanticsNode> = sequence { yield(n); n.children.forEach { yieldAll(nodos(it)) } }
    // Robolectric tira lo que quede pendiente al acabar una prueba, y con eso Compose deja de avisar de los cambios en las siguientes: hay que avisar a mano.
    private fun avisar() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        regla.runOnUiThread { medirPendiente() }
    }

    // Por lo mismo, un diálogo puede quedarse sin volver a dibujarse y con una medida a medias, y la prueba lo espera para siempre. Si la pantalla midiera sin parar seguiría pendiente y fallaría igual.
    private fun medirPendiente() {
        val ventanas = Class.forName("android.view.WindowManagerGlobal").let { c -> c.getDeclaredField("mViews").apply { isAccessible = true }.get(c.getMethod("getInstance").invoke(null)) } as List<*>
        fun baja(v: android.view.View) {
            if (v is androidx.compose.ui.platform.ViewRootForTest && v.hasPendingMeasureOrLayout) v.measureAndLayoutForTest()
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) baja(v.getChildAt(i))
        }
        ventanas.toList().forEach { baja(it as android.view.View) }
    }
    private fun raices() = avisar().let { regla.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes() }
    private fun texto(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
    private fun textoDentro(n: SemanticsNode) = nodos(n).map(::texto).firstOrNull { it.isNotBlank() }.orEmpty()
    private fun desplaza(n: SemanticsNode, horizontal: Boolean): Boolean {
        val r = n.config.getOrNull(if (horizontal) SemanticsProperties.HorizontalScrollAxisRange else SemanticsProperties.VerticalScrollAxisRange)
        return r != null
    }
    private fun ancestros(n: SemanticsNode) = generateSequence(n.parent) { it.parent }

    // Los datos de la persona pueden ser largos y es normal que acaben en «…»; los textos de la app no.
    private fun esDato(t: String) = t.startsWith("Una canción") || t.startsWith("Canción") || t.startsWith("Artista") || t.startsWith("Álbum ") || t.startsWith("Canal ") || t.startsWith("La más puesta") || t.startsWith("Disco libre") || t.startsWith("Archivo") || t.startsWith("/storage") || t.startsWith("Lista ") || t.startsWith("Carpeta") || t.startsWith("No se pudo conectar") || t.startsWith("Canal") || t.startsWith("MP3 ") || t.startsWith("y en el vapor de la taza")

    private fun revisar(pantalla: String) {
        for (raiz in raices()) {
            val w = raiz.size.width; val h = raiz.size.height
            for (n in nodos(raiz)) {
                val t = texto(n)
                val p = n.positionInRoot
                val visible = n.boundsInRoot
                if (p.x + n.size.width <= 0f) continue
                if (visible.width <= 0f || visible.height <= 0f) {
                    val tocable = n.config.getOrNull(SemanticsActions.OnClick) != null
                    val rueda = ancestros(n).any { desplaza(it, true) || desplaza(it, false) }
                    if ((tocable || t.length > 1) && !rueda && t != "160") fallos += "$pantalla: no se ve «${textoDentro(n)}» (en ${p.x.toInt()},${p.y.toInt()} mide ${n.size.width}x${n.size.height})"
                    continue
                }
                if (n.config.getOrNull(SemanticsActions.OnClick) != null) {
                    val ruedaH = ancestros(n).any { desplaza(it, true) }; val ruedaV = ancestros(n).any { desplaza(it, false) }
                    if (!ruedaH && (p.x < -1 || p.x + n.size.width > w + 1)) fallos += "$pantalla: se sale a lo ancho «${textoDentro(n)}»"
                    if (!ruedaV && (p.y < -1 || p.y + n.size.height > h + 1)) fallos += "$pantalla: se sale a lo alto «${textoDentro(n)}»"
                    val toque = n.touchBoundsInRoot
                    if (!ruedaV && !ruedaH && (toque.width < 47f || toque.height < 47f)) fallos += "$pantalla: zona de toque chica «${textoDentro(n)}» ${toque.width.toInt()}x${toque.height.toInt()}"
                }
                val salida = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(salida)
                val l = salida.firstOrNull() ?: continue
                val s = l.layoutInput.text.text
                if (s.isBlank()) continue
                val partida = (0 until l.lineCount - 1).any { i -> val f = l.getLineEnd(i); f in 1 until s.length && s[f - 1].isLetterOrDigit() && s[f].isLetterOrDigit() }
                if (partida && !s.startsWith("http") && !s.startsWith("ARVIKO-") && !pantalla.startsWith("06-licencia-")) fallos += "$pantalla: palabra partida en «${s.take(40)}» (ancho ${l.size.width})"
                if (!esDato(s) && ((0 until l.lineCount).any { l.isLineEllipsized(it) } || (0 until l.lineCount).any { l.getLineRight(it) - l.getLineLeft(it) > l.size.width + 2 } || l.multiParagraph.height > l.size.height + 2)) fallos += "$pantalla: cortado «${s.take(50)}» (ancho ${l.size.width})"
                val sp = l.layoutInput.style.fontSize.value * letra
                if (sp < 9f) fallos += "$pantalla: letra diminuta ${"%.1f".format(sp)} «${s.take(40)}»"
            }
        }
    }

    private fun foto(nombre: String) {
        raices().indices.forEach { i ->
            runCatching {
                val v = (raices()[i].root as androidx.compose.ui.platform.ViewRootForTest).view
                val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
                File(dir, if (i == 0) "$nombre.png" else "$nombre-capa$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun esperar(ms: Long = 900) { repeat(3) { avisar(); shadowOf(android.os.Looper.getMainLooper()).idle(); regla.mainClock.advanceTimeBy(ms / 3) } }

    /** Baja por la pantalla hasta el final, mirando cada tramo; al final lo último debe quedar por encima de la barra flotante. */
    private fun recorrer(pantalla: String) {
        revisar(pantalla); foto(pantalla)
        for (i in 1..14) {
            val rueda = raices().asReversed().firstNotNullOfOrNull { r ->
                nodos(r).firstOrNull { n -> n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { it.value() < it.maxValue() } == true && n.boundsInRoot.height > 20 }
            } ?: break
            regla.runOnUiThread { rueda.config[SemanticsActions.ScrollBy].action?.invoke(0f, rueda.boundsInRoot.height * 0.7f) }
            esperar(600)
            revisar(pantalla)
        }
        raices().flatMap { nodos(it).toList() }.filter { n -> n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null && n.boundsInRoot.height > 20 }
            .forEach { n -> for (i in 1..60) { if (n.config[SemanticsProperties.VerticalScrollAxisRange].let { it.value() >= it.maxValue() }) break; regla.runOnUiThread { n.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 4000f) }; esperar(150) } }
        esperar(1500)
        if (raices().size == 1 && listOf("04", "05", "12").none { pantalla.startsWith(it) }) debajoDeLaBarra(pantalla)
        foto("$pantalla-fin")
    }

    private fun debajoDeLaBarra(pantalla: String) {
        val r = raices().first()
        val barra = nodos(r).lastOrNull { texto(it) == "Descargas" && it.boundsInRoot.bottom > r.size.height - 90 } ?: return
        val mini = nodos(r).lastOrNull { texto(it) == "Siguiente" && it.boundsInRoot.top < barra.boundsInRoot.top }
        val techo = (mini ?: barra).boundsInRoot.top - 14
        nodos(r).filter { n -> n.layoutInfo.isPlaced && n.positionInRoot.x + n.size.width > 0 && n.config.getOrNull(SemanticsActions.OnClick) != null && ancestros(n).any { desplaza(it, false) } && n.boundsInRoot.height > 0 && n.boundsInRoot.bottom > techo + 4 }
            .forEach { fallos += "$pantalla: tapado por la barra de abajo «${textoDentro(it)}» (${it.boundsInRoot.bottom.toInt()} > ${techo.toInt()})" }
    }

    private fun tocar(que: String, cual: Int = 0): Boolean {
        val n = raices().asReversed().firstNotNullOfOrNull { r -> nodos(r).filter { texto(it) == que }.drop(cual).firstOrNull() } ?: return false
        val a = (sequenceOf(n) + ancestros(n)).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null } ?: return false
        regla.runOnUiThread { a.config[SemanticsActions.OnClick].action?.invoke() }
        esperar()
        return true
    }

    // El código es de verdad, de 1 moneda y para un número inventado.
    private fun regaloCanjeado(vm: MusicViewModel) {
        // Monedas vive lo que el proceso: sus preferencias pueden ser las de la primera prueba.
        val suyas = org.arviko.music.data.Monedas.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.get(org.arviko.music.data.Monedas) as android.content.SharedPreferences
        suyas.edit().putString("numero", "ABCDEF2T").remove("regalosUsados").commit()
        fun canjear(codigo: String) {
            app.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("", codigo))
            tocar("Pegar"); tocar("Canjear")
        }
        vm.pila.clear(); vm.pila += Dest.Regalos; esperar()
        canjear("ARVIKO-" + "K7QM4T9X".repeat(12)); recorrer("20-regalo-incompleto")
        canjear("ARVIKO-CEAEJNSZCEAAD58ZU4XUAY5ESP6MYZAQQVU86BADDK4KGD2KWHLJDYAQ7RBERU9NMEL6BGTWLPSWB7LY5AVDUEZMRCMGJEQFDUZ94HY3JSNGRE5F2N5SQW39GRNNXWQS"); recorrer("20-regalo-canjeado")
        if (raices().none { r -> nodos(r).any { texto(it) == "¡Tienes un regalo!" } }) fallos += "no sale «¡Tienes un regalo!»"
    }

    // Un audio de verdad: con uno que no existe, en vez del botón de marcar saldría el aviso de que no suena.
    private val conSonido by lazy {
        val hz = 8_000; val datos = hz * 20 * 2
        val wav = File(app.cacheDir, "veinte.wav").apply { writeBytes(java.nio.ByteBuffer.allocate(44 + datos).order(java.nio.ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + datos).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(hz).putInt(hz * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(datos).array()) }
        canciones[0].copy(id = -4_000_000_000_000_000_000, path = wav.path, durationMs = 20_000)
    }

    private fun letraAMano(alPoner: (Int) -> Unit) {
        val l = LetraAMano.desde("Línea uno\n\nLínea dos, que es bastante más larga y ocupa varios renglones en la pantalla\nLínea tres\nLínea cuatro\nLínea cinco")
        fun abrir(que: String, borrador: LetraAMano?, guardada: String) {
            alPoner(1); esperar()
            Borradores.borrar(app, conSonido.id); Letras.guardar(app, conSonido.id, guardada)
            borrador?.let { Borradores.guardar(app, conSonido.id, it) }
            // La lectura del borrador va por otro hilo.
            alPoner(30); repeat(8) { Thread.sleep(40); esperar(300) }
            recorrer("30-letra-$que")
        }
        abrir("poner", null, "")
        abrir("sincronizar", null, l.texto)
        abrir("seguir", l.marcar(1_000).marcar(4_000), "")
        if (tocar("Seguir")) {
            // En el teléfono más pequeño con la letra al doble no cabe entera en la lista; se lee en el botón de marcar.
            if (!(alto == 480 && letra == 2f) && raices().none { r -> nodos(r).any { texto(it) == "Línea tres" && it.boundsInRoot.height >= it.size.height - 1 } }) fallos += "30-letra-a-medias: no se ve entera la línea que toca marcar"
            recorrer("30-letra-a-medias")
        } else fallos += "no sale «Seguir»"
        abrir("repasar", null, l.marcar(1_000).marcar(4_000).marcar(7_000).marcar(9_000).marcar(12_000).lrc())
        if (tocar("Línea cinco")) recorrer("30-letra-afinar") else fallos += "no sale la línea"
        if (tocar("Marcar de nuevo")) recorrer("30-letra-marcar-de-nuevo") else fallos += "no sale «Marcar de nuevo»"
        alPoner(1); esperar()
        edits(alPoner)
        alPoner(1); esperar()
    }

    private var letraDelEdit by mutableStateOf<org.arviko.music.data.Letra?>(null)
    private var elegido: android.net.Uri? = null
    private val elige = object : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) { dispatchResult(requestCode, elegido) }
        }
    }

    private fun edits(alPoner: (Int) -> Unit) {
        Letras.guardar(app, conSonido.id, ""); letraDelEdit = null
        val cuenta = flujo<org.arviko.music.data.Cuenta>(org.arviko.music.data.Monedas, "_cuenta")
        cuenta.value = org.arviko.music.data.Cuenta(1640 * 60_000L, org.arviko.music.data.LetraApp.entries.associate { it.clave to 200 }, java.time.LocalDate.now().toEpochDay(), 0)
        elegido = File(app.cacheDir, "edit.png").also { f -> f.outputStream().use { Bitmap.createBitmap(300, 500, Bitmap.Config.ARGB_8888).also { b -> for (y in 0 until 500) for (x in 0 until 300) b.setPixel(x, y, android.graphics.Color.HSVToColor(floatArrayOf(20f + y / 12f, 0.6f, 0.9f - y / 900f))) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }.let(android.net.Uri::fromFile)
        alPoner(31); esperar()
        if (!tocar("Edit")) fallos += "no sale «Edit»"
        recorrer("31-edit-sin-letra")
        letraDelEdit = org.arviko.music.data.Letra(listOf("Huele a café la mañana", "la lluvia toca el portal", "y en el vapor de la taza, que es una línea bastante más larga que las demás", "dibujo un barco de sal").mapIndexed { i, t -> org.arviko.music.data.Linea(i * 3_000L, t) }, true)
        esperar(); recorrer("31-edit-elegir")
        if (!tocar("Con una foto")) fallos += "no sale «Con una foto»"
        repeat(10) { Thread.sleep(40); esperar(300) }
        recorrer("31-edit-foto")
        if (tocar("Cambiar foto")) Unit else fallos += "no sale «Cambiar foto»"
        if (tocar("Más en la tienda")) { esperar(); recorrer("31-edit-tienda") } else fallos += "no sale «Más en la tienda»"
        alPoner(1); esperar(1500); elegido = videoDeMentira(app, 15_000); alPoner(31); esperar()
        if (!tocar("Edit") || !tocar("Con un video")) fallos += "no sale «Con un video»"
        repeat(10) { Thread.sleep(40); esperar(300) }
        recorrer("31-edit-video")
    }

    private fun subir() = raices().flatMap { nodos(it).toList() }.filter { desplaza(it, false) }.forEach { n -> regla.runOnUiThread { n.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, -9000f) } }

    private fun resumenes(vm: MusicViewModel, alPoner: (Int) -> Unit) {
        fun leer() = repeat(10) { Thread.sleep(40); esperar(300) }
        vm.pila.clear(); tocar("Inicio")
        flujo<Set<Long>?>(app.library, "_enTelefono").value = canciones.mapTo(HashSet()) { it.id }; leer(); recorrer("32-inicio-esperando")
        val hoy = java.time.LocalDate.now(); val zona = java.time.ZoneId.systemDefault()
        kotlinx.coroutines.runBlocking {
            for (d in 0..430L step 2) for (k in 0..3) app.library.dao.addPlay(Play(songId = 1L + (d + k) % 9, playedAt = hoy.minusDays(d).atTime(8 + k * 4, 0).atZone(zona).toInstant().toEpochMilli(), listenedMs = 180_000, titulo = "Canción ${1 + (d + k) % 9}", artista = "Artista"))
        }
        vm.pila += Dest.ResumenesAnteriores; esperar(); recorrer("32-resumenes-anteriores")
        vm.pila.clear(); esperar(); subir(); leer()
        if (raices().none { r -> nodos(r).any { texto(it) == "Nuevo" } }) fallos += "no sale «Nuevo»"
        recorrer("32-inicio-resumenes")
        vm.resumenAbierto = vm.resumenes.value!!.recientes.first().lapso; leer()
        revisar("32-resumen-abierto"); foto("32-resumen-abierto")
        if (raices().none { r -> nodos(r).any { texto(it) == "Cerrar" } }) fallos += "no se abre el resumen"
        alPoner(33)
        for (i in imagenesDe(ResumenDePrueba.de(Periodo.Anio)).indices) {
            leer(); revisar("32-imagen-$i"); foto("32-imagen-$i")
            regla.onRoot().performTouchInput { click(Offset(width * 0.55f, height * 0.5f)) }
        }
        alPoner(1)
        vm.resumenAbierto = null; esperar(1500)
        alPoner(32); leer(); recorrer("32-compartir-resumen")
        alPoner(1); esperar(1500)
    }

    private fun tiendaYVideo(vm: MusicViewModel) {
        flujo<org.arviko.music.data.Cuenta>(org.arviko.music.data.Monedas, "_cuenta").value = org.arviko.music.data.Cuenta(1640 * 60_000L, mapOf("icono.Vinilo" to 250), java.time.LocalDate.now().toEpochDay(), 1602 * 60_000L)
        for ((nombre, d) in listOf("tienda" to Dest.Tienda, "regalos" to Dest.Regalos, "aspecto" to Dest.VerPremio(org.arviko.music.data.Aspecto.Neon), "aspecto-caro" to Dest.VerPremio(org.arviko.music.data.Aspecto.OroNegro), "icono" to Dest.VerPremio(org.arviko.music.data.IconoApp.Pirata))) {
            vm.pila.clear(); vm.pila += d; esperar(); recorrer("20-$nombre")
            if (d == Dest.Tienda) for (t in listOf("Aspectos", "Míos")) { vm.pila.clear(); esperar(300); vm.pila += d; esperar(); if (tocar(t)) recorrer("20-tienda-$t") else fallos += "no sale «$t»" }
        }
        regaloCanjeado(vm)
        vm.pila.clear(); vm.reproductorAbierto = true; esperar(1500)
        val sinVolumen = flujo<Boolean>(org.arviko.music.data.Monedas, "_sinVolumen")
        sinVolumen.value = true; esperar(); recorrer("05-sin-volumen"); sinVolumen.value = false; esperar()
        if (!tocar("Compartir canción")) fallos += "no sale «Compartir canción»"
        if (tocar("Video")) recorrer("20-video-elegir") else fallos += "no sale «Video»"
        val estado = flujo<org.arviko.music.clip.EstadoClip>(app.clips, "_estado")
        flujo<Bitmap?>(app.clips, "_muestra").value = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.RED) }
        estado.value = org.arviko.music.clip.EstadoClip.Creando(1, 0.64f); esperar(); recorrer("20-video-creando")
        estado.value = org.arviko.music.clip.EstadoClip.Listo(1, "Canción", File(app.cacheDir, "x.mp4"), 30_000, org.arviko.music.clip.FormaClip.Vertical); esperar(); recorrer("20-video-listo")
        estado.value = org.arviko.music.clip.EstadoClip.Eligiendo
        regla.runOnUiThread { vm.reproductorAbierto = false }; esperar(1500)
    }

    @Test fun todasLasPantallas() {
        // Si el primero en tocar los búferes de Android es un hilo que se cancela, Robolectric cierra la máquina entera.
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(4))
        org.arviko.music.acerca.Enlaces.publicada = true
        shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.ACCESS_NETWORK_STATE)
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        flujo<List<Song>>(app.library, "_songs").value = canciones
        flujo<Boolean>(app.library, "_loaded").value = true
        val estado = flujo<PlayerState>(app.player, "_state")
        estado.value = PlayerState(1, true, canciones.map { it.id }, 0, false, 0, 215_000, "MP3 · 320 kbps · 44,1 kHz")
        kotlinx.coroutines.runBlocking {
            app.library.dao.insert(PlaylistEntity(name = "Lista para el gimnasio y para correr")); app.library.dao.appendToPlaylist(1, listOf(1, 2, 3))
            app.library.dao.addFavorite(Favorite(1, 1)); app.library.dao.addFavorite(Favorite(2, 2))
        }

        // FOTO=1 mira todo con una foto de fondo muy recargada.
        if (System.getenv("FOTO") != null) kotlinx.coroutines.runBlocking {
            val b = Bitmap.createBitmap(300, 500, Bitmap.Config.ARGB_8888).also { b -> for (y in 0 until 500) for (x in 0 until 300) b.setPixel(x, y, android.graphics.Color.HSVToColor(floatArrayOf((x * 7 + y * 3) % 360f, 0.7f, if ((x / 20 + y / 20) % 2 == 0) 1f else 0.4f))) }
            val f = File(app.cacheDir, "fondo.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            ponerFotoDeFondo(app, android.net.Uri.fromFile(f)); ponerFotoDeLista(app, app.library.dao, 1, android.net.Uri.fromFile(f))
        }

        val tg = vacio(TelegramMusic::class.java)
        poner(tg, "library", app.library); poner(tg, "sesion", sesion)
        val cliente = vacio(org.arviko.music.telegram.ClienteTd::class.java)
        poner(cliente, "memoria", app.getSharedPreferences("telegram_sesion", 0).apply { edit().putBoolean("entrar_otra_vez", true).commit() })
        poner(tg, "cliente", cliente)
        poner(tg, "visitas", org.arviko.music.telegram.Visitas(org.arviko.music.telegram.PuertoFalso { org.drinkless.tdlib.TdApi.Ok() }))
        poner(app, "telegram\$delegate", lazyOf(tg))
        val vm = MusicViewModel(app); val tvm = TelegramViewModel(app); val cvm = CompartirViewModel(app)

        var capa by mutableStateOf(0)
        var enVideos = emptyList<org.arviko.music.video.Video>()
        val viendo = org.arviko.music.video.EstadoVideo("Canción en video con un nombre bastante largo", true, false, 3_725_000, 1.25f, true, true,
            subtitulos = listOf(org.arviko.music.video.Opcion("Sin subtítulos", true) {}, org.arviko.music.video.Opcion("Español", false) {}), puedeFlotar = true, fecha = "24 dic", calidad = "1080p", conIntro = true)
        val vistos = mapOf(1L to org.arviko.music.video.avance(900_000, 3_725_000, 9), 2L to org.arviko.music.video.avance(3_725_000, 3_725_000), 3L to org.arviko.music.video.avance(900_000, 3_725_000, 5))
        regla.mainClock.autoAdvance = false
        regla.setContent {
            ArvikoTheme {
                Box(Modifier.fillMaxSize().background(Black)) {
                    when (capa) {
                        0 -> Bienvenida(false, {}, {})
                        1 -> { MainContent(vm, tvm, cvm) }
                        2 -> { MainContent(vm, tvm, cvm); SleepDialog(vm) {} }
                        30 -> { ContenidoPonerLetra(conSonido, true) {} }
                        31 -> androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides elige) { CompartirCancion(conSonido, letraDelEdit, 0, { cerrar -> TiendaDeLetras(vm, cerrar) }) { capa = 1 } }
                        32 -> { val r = ResumenDePrueba.de(Periodo.Anio); ContenidoCompartirResumen(r, androidx.compose.runtime.remember { PintorResumen(app, r, ResumenDePrueba.portadas(), emptySet()) }, imagenesDe(r), Imagen.Todo) }
                        33 -> ImagenesDelResumen(ResumenDePrueba.de(Periodo.Anio), androidx.compose.runtime.remember { ResumenDePrueba.portadas() }, {}, {})
                        3 -> { PlaylistPicker(vm, canciones.take(2), {}) {} }
                        4 -> { AvisoPrivacidad {} }
                        5 -> { NameDialog("Renombrar lista", "Lista para el gimnasio", {}) {} }
                        6 -> { AvisoTerminos {} }
                        7 -> { CompartirListaHoja("Lista para el gimnasio", canciones) {} }
                        8 -> { AbrirListaDialogo({}) {} }
                        10 -> { AvisoEscucharConDatos(5_000_000, {}) {} }
                        11 -> {
                            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                                val a = AudioTg(1, 1, "Canción con un título bastante largo para una fila", "Artista del canal", 200, "a.mp3", "audio/mpeg", 5_000_000, 5, null, null, 0)
                                FilaAudio(a, false, false, null, {}, {}, {}, eligiendo = false)
                                FilaAudio(a, false, false, null, {}, {}, {}, eligiendo = false, actual = true, sonando = true)
                                FilaAudio(a, false, false, Progreso.Bajando(2_000_000, 5_000_000), {}, {}, {}, eligiendo = false)
                                FilaAudio(a, true, false, null, {}, {}, {}, eligiendo = false)
                                FilaAudio(a, false, true, null, {}, {}, {}, eligiendo = true)
                            }
                        }
                        13, 15, 20, 21, 23, 24, 25 -> {
                            val vista = org.arviko.music.video.VistaVideos(app).apply {
                                seccion = when (capa) { 20 -> org.arviko.music.video.Seccion.Carpetas; 23, 25 -> org.arviko.music.video.Seccion.Reels; else -> org.arviko.music.video.Seccion.Todos }
                                if (capa == 24) carpeta = "DCIM/Carpeta 1"
                                seleccion = if (capa == 21) setOf(1L, 2L) else emptySet()
                            }
                            val lista = if (capa == 25) enVideos.filterNot { it.esReel } else if (capa == 15) enVideos.take(4) else enVideos
                            org.arviko.music.video.ListaDeVideos(vista, if (capa == 15) org.arviko.music.video.AccesoVideos.Parte else org.arviko.music.video.AccesoVideos.Todo, lista, vistos, org.arviko.music.video.AccionesLista())
                        }
                        14 -> org.arviko.music.video.ListaDeVideos(org.arviko.music.video.VistaVideos(app), org.arviko.music.video.AccesoVideos.Nada, null, emptyMap(), org.arviko.music.video.AccionesLista())
                        16 -> org.arviko.music.video.ControlesEncima(viendo, { 65_000 }, org.arviko.music.video.AccionesVideo(), {}, {})
                        26 -> org.arviko.music.video.PanelDeOpciones(org.arviko.music.video.Panel.Mas, viendo.copy(vertical = true, conIntro = false), org.arviko.music.video.AccionesVideo(), org.arviko.music.video.Ajuste.Rellenar, { 65_000 }) {}
                        27 -> Column { Box(Modifier.fillMaxWidth().height(minOf(200, alto / 3).dp)) { EsquinasDelVideo(org.arviko.music.video.AccionesVideo()) }
                            org.arviko.music.video.PanelDePie(viendo, { 65_000 }, org.arviko.music.video.AccionesVideo(), {}) { items(enVideos.size) { org.arviko.music.video.FilaVideo(enVideos[it], null, null, emptyList(), {}, null) } } }
                        17, 18, 22 -> org.arviko.music.video.PanelDeOpciones(if (capa == 17) org.arviko.music.video.Panel.Subtitulos else if (capa == 18) org.arviko.music.video.Panel.Velocidad else org.arviko.music.video.Panel.Mas,
                            viendo, org.arviko.music.video.AccionesVideo(), org.arviko.music.video.Ajuste.Ajustar, { 65_000 }) {}
                        19 -> org.arviko.music.video.BotonDesbloquear {}
                        12 -> { Column { for (p in listOf(null, Progreso.Esperando, Progreso.Bajando(1, 3), Progreso.Fallo("x"))) { androidx.compose.foundation.layout.Row { BotonBajar(p, false, false) {}; BotonBajar(p, false, true) {} } }; BotonBajar(null, true, false) {} } }
                        9 -> { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { FilaAnuncio(AnuncioTg(1, 1, "Canal de recetas cubanas", "Aprende a hacer congrí, ropa vieja y yuca con mojo desde tu casa.", "Ver canal", "https://t.me/x", "Recetas S.A.", false, null), {}, {}) } }
                    }
                }
            }
        }
        esperar(); recorrer("01-bienvenida-1")
        tocar("Empezar"); recorrer("01-bienvenida-2")
        capa = 1; esperar(1500)
        // RESUMEN=1 se queda en los resúmenes de semana, mes y año.
        if (System.getenv("RESUMEN") != null) { resumenes(vm) { capa = it }; assertTrue(fallos.joinToString("\n"), fallos.isEmpty()); return }
        letraAMano { capa = it }
        // LETRA=1 se queda en la letra puesta a mano y en el edit.
        if (System.getenv("LETRA") != null) { assertTrue(fallos.joinToString("\n"), fallos.isEmpty()); return }
        resumenes(vm) { capa = it }
        tiendaYVideo(vm)
        // NUEVO=1 se queda en la tienda y en compartir en video.
        if (System.getenv("NUEVO") != null) { assertTrue(fallos.joinToString("\n"), fallos.isEmpty()); return }
        for (t in listOf("Inicio", "Pistas", "Artistas", "Listas", "Descargas")) { tocar(t); recorrer("02-$t") }
        tocar("Pistas")
        if (tocar("Más opciones")) { recorrer("03-menu-de-cancion"); tocar("Seleccionar varias"); revisar("03-seleccion"); foto("03-seleccion"); tocar("Cancelar") }

        tocar("Inicio"); regla.onRoot().performTouchInput { swipe(Offset(2f, height * 0.4f), Offset(width * 0.8f, height * 0.4f), 200) }; esperar(1500)
        recorrer("04-menu-lateral"); regla.onRoot().performTouchInput { swipe(Offset(width * 0.7f, height * 0.4f), Offset(2f, height * 0.4f), 200) }; esperar(1500)

        vm.reproductorAbierto = true; esperar(1500); recorrer("05-reproductor")
        if (tocar("Más")) { revisar("05-reproductor-menu"); foto("05-reproductor-menu"); tocar("Mezcla: desactivada") }
        if (tocar("Letra")) { recorrer("05-letra"); tocar("Cerrar") }
        if (tocar("Compartir canción")) { recorrer("05-compartir-cancion"); regla.runOnUiThread { vm.reproductorAbierto = false }; esperar(); regla.runOnUiThread { vm.reproductorAbierto = true }; esperar(1500) }
        if (tocar("Más") && tocar("Editar canción")) { esperar(3000); recorrer("05-editar-cancion"); tocar("Más, cerrado"); recorrer("05-editar-cancion-mas") }
        Settings.setColoresPortada(false); regla.runOnUiThread { vm.reproductorAbierto = false }; esperar(); regla.runOnUiThread { vm.reproductorAbierto = true }; esperar(1500); recorrer("05-reproductor-negro"); Settings.setColoresPortada(true)
        vm.reproductorAbierto = false; esperar()

        val destinos = linkedMapOf(
            "favoritos" to Dest.Favorites, "historial" to Dest.History, "cola" to Dest.Queue, "lista" to Dest.Playlist(1), "artista" to Dest.Artist("Artista 1"),
            "albumes" to Dest.Albums, "carpetas" to Dest.Folders, "buscar" to Dest.Search, "sonido" to Dest.Sound, "importar" to Dest.Import, "repetidas" to Dest.Repetidas, "ocultos" to Dest.Ocultos,
            "apariencia" to Dest.Apariencia, "actualizaciones" to Dest.Actualizaciones, "resumen" to Dest.Resumen(Periodo.entries.first()), "compartir" to Dest.Compartir,
            "auto" to Dest.Auto(ListaAuto.SinEstrenar), "logros" to Dest.Logros, "licencias" to Dest.Licencias,
            "lista-recibida" to Dest.ListaRecibida(ListaCompartida("Lista para la guagua", listOf(CancionDeLista("Canción 2", "Artista 2"), CancionDeLista("Canción que falta", "Artista 9")))),
        )
        for ((nombre, d) in destinos) { vm.pila.clear(); vm.pila += d; esperar(); recorrer("06-$nombre") }
        org.arviko.music.data.Ocultos.init(RuntimeEnvironment.getApplication())
        org.arviko.music.data.Ocultos.poner(org.arviko.music.data.LoOculto(vm.songs.value.take(2).map { org.arviko.music.data.CancionOculta(it) }, org.arviko.music.data.CarpetasOcultas(setOf("Carpeta con un nombre largo/", "Carpeta con un nombre largo/de sonidos/"), setOf("Carpeta vieja/"))))
        vm.pila.clear(); vm.pila += Dest.Ocultos; esperar(); recorrer("06-ocultos-con-cosas")
        org.arviko.music.data.Ocultos.poner(org.arviko.music.data.LoOculto())
        vm.pila.clear(); vm.pila += Dest.Settings; esperar()
        recorrer("07-ajustes")
        for (s in listOf("Biblioteca", "Sonido", "Copia de seguridad", "Descargas y Telegram", "Apariencia", "Ayuda", "Información", "Acerca de")) {
            vm.pila.clear(); esperar(300); vm.pila += Dest.Settings; esperar(600)
            for (i in 0..8) {
                if (tocar(s)) break
                val lista = raices().flatMap { nodos(it).toList() }.first { it.config.getOrNull(SemanticsActions.ScrollBy) != null && desplaza(it, false) && it.positionInRoot.x >= 0 }
                regla.runOnUiThread { lista.config[SemanticsActions.ScrollBy].action?.invoke(0f, 90f) }; esperar(300)
            }
            recorrer("07-ajustes-${s.replace(' ', '-')}")
        }

        vm.pila.clear(); vm.pila += Dest.Compartir; esperar()
        cvm.envio.value = Envio.Activo(listOf("http://192.168.1.20:8123/abcd1234"), 12, 84_000_000, 3); esperar(); recorrer("08-compartiendo")
        cvm.envio.value = Envio.Eligiendo

        if (tocar("Pasar la app")) recorrer("08-pasar-la-app") else fallos += "no sale «Pasar la app»"

        vm.pila.clear(); vm.pila += Dest.Licencias; esperar(); tocar("Inter"); recorrer("06-licencia-inter")
        vm.pila.clear(); vm.modoCarro = true; esperar(); recorrer("05-modo-carro"); vm.modoCarro = false; esperar()

        vm.pila.clear(); vm.pila += Dest.Telegram; esperar(); recorrer("11-telegram-numero")
        for ((n, e) in listOf("codigo" to EstadoSesion.PideCodigo("+5355555555"), "clave" to EstadoSesion.PideClave2fa("mi perro"), "qr" to EstadoSesion.EsperaQr("tg://login?token=abcdefghijklmnopqrstuvwxyz0123456789"))) { sesion.value = e; esperar(); recorrer("11-telegram-$n") }
        val chats = (1..6).map { ChatTg(it.toLong(), "Canal de música número $it", TipoChat.entries.first(), null, null) }
        flujo<CargaChats>(tvm, "_chats").value = CargaChats.Lista(ListaChats(chats, chats.take(2).map { it.copy(id = it.id + 50) }))
        fun audio(i: Int) = AudioTg(1, i.toLong(), "Canción $i", "Artista $i", 200, "c$i.mp3", "audio/mpeg", 5_000_000, i, null, null, 0)
        val nuevas = CanalNuevo("Canal de música cubana", NuevasDeChat(1, (1..6).map(::audio), 6))
        vm.pila.clear(); tvm.revision.value = Revision.Resultados(listOf(nuevas)); tvm.elegidasRevision.value = setOf(claveDe(nuevas.resultado.audios[0])); esperar(); recorrer("12-aviso-canciones-nuevas")
        tvm.revision.value = null; esperar()

        flujo<Int>(Volumen, "_nivel").value = 160; flujo<Int>(Volumen, "_aviso").value += 1; esperar(600); revisar("13-barra-volumen"); foto("13-barra-volumen")
        flujo<Boolean>(Volumen, "_pideAviso").value = true; esperar(); recorrer("13-aviso-volumen"); Volumen.cerrarAviso(); esperar(3000)
        val videos = (1..12L).map { org.arviko.music.video.Video(it, if (it == 1L) "Canción en video con un nombre muy largo grabado en la fiesta.mp4" else "Canción $it.mp4", 3_725_000, 1_760_000_000, 1_500_000_000, if (it % 4 == 0L) 1080 else 1920, if (it % 4 == 0L) 1920 else 1080, carpeta = "DCIM/Carpeta ${it % 3}") }
        enVideos = videos
        for ((nombre, c) in listOf("15-videos" to 13, "15-videos-sin-permiso" to 14, "15-videos-parte" to 15, "15-videos-carpetas" to 20, "15-videos-elegidos" to 21, "16-video-controles" to 16, "16-video-subtitulos" to 17, "16-video-velocidad" to 18, "16-video-bloqueado" to 19, "16-video-opciones" to 22, "15-videos-reels" to 23, "15-videos-en-carpeta" to 24, "15-videos-sin-reels" to 25, "16-video-reel" to 26, "16-video-de-pie" to 27)) { capa = c; esperar(); recorrer(nombre) }

        capa = 2; esperar(); recorrer("14-temporizador")
        capa = 3; esperar(); recorrer("14-anadir-a-lista")
        capa = 4; esperar(); recorrer("14-privacidad")
        capa = 5; esperar(); recorrer("14-nombre")
        capa = 6; esperar(); recorrer("14-terminos")
        capa = 7; esperar(3000); recorrer("14-compartir-lista")
        capa = 8; esperar(); recorrer("14-abrir-lista")
        capa = 9; esperar(); recorrer("14-anuncio")
        capa = 10; esperar(); recorrer("14-escuchar-con-datos")
        capa = 11; esperar(); recorrer("14-filas-del-canal")
        capa = 12; esperar(); recorrer("14-boton-descargar")

        File("build/pantallas/$caso.txt").writeText(fallos.joinToString("\n"))
        assertTrue("${fallos.size} cosas rotas en $caso:\n" + fallos.take(40).joinToString("\n"), fallos.isEmpty())
    }
}
