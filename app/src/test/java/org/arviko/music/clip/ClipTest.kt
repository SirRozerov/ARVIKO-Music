package org.arviko.music.clip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Linea
import org.arviko.music.data.Song
import org.arviko.music.ui.estiloPosible
import org.arviko.music.ui.inicioDelTrozo
import org.arviko.music.ui.laminaDeCancion
import org.arviko.music.ui.paletaDe
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ClipTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val dir = File("build/capturas-clip").apply { mkdirs() }
    private val lineas = listOf(0L to "Se enfría el café en la ventana", 6_000L to "y en el vapor de la taza", 12_000L to "dibujo un barco de sal", 18_000L to "Que llueva, que llueva más", 24_000L to "que nadie nos vino a buscar").map { (t, l) -> Linea(t, l) }
    private val onda = FloatArray(96) { 0.2f + 0.8f * kotlin.math.abs(kotlin.math.sin(it / 5f)) }

    private fun portada() = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this); c.drawColor(0xFFB3372F.toInt()); c.drawCircle(150f, 130f, 60f, android.graphics.Paint().apply { color = 0xFFFFD9A0.toInt() })
    }
    private fun blanca() = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private fun escena(titulo: String = "Café con lluvia", artista: String = "Trío Azotea", portada: Bitmap? = portada(), letra: List<Linea> = lineas) =
        EscenaClip(titulo, artista, portada, onda, letra, 0, 30_000, 200_000)

    private fun luz(c: Int): Double {
        fun l(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * l(Color.red(c)) + 0.7152 * l(Color.green(c)) + 0.0722 * l(Color.blue(c))
    }
    private fun contraste(a: Int, b: Int): Double { val x = luz(a); val y = luz(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

    private val temas = listOf<Pair<String, TemaClip>>("normal" to TemaClip.DePortada) + Aspecto.entries.map { it.name to TemaClip.de(paletaDe(it)) }

    @Test fun las39CombinacionesSeLeenDePieYEnCuadrado() {
        for (forma in FormaClip.entries) for (estilo in EstiloClip.entries) {
            val hoja = Bitmap.createBitmap(13 * 180, 180 * forma.alto / forma.ancho, Bitmap.Config.ARGB_8888)
            temas.forEachIndexed { i, (nombre, tema) ->
                for (foto in listOf(portada(), blanca())) {
                    val d = DibujoClip(app, escena(portada = foto), estilo, forma, tema, 360, 360 * forma.alto / forma.ancho)
                    val fondo = d.soloFondo()
                    for ((zona, sitio) in listOf("título" to d.sitioTitulo, "letra" to d.sitioLetra)) {
                        assertFalse("$nombre $estilo $forma $zona vacío", sitio.isEmpty)
                        for (y in sitio.top.toInt()..sitio.bottom.toInt() step 6) for (x in sitio.left.toInt()..sitio.right.toInt() step 12) {
                            val c = contraste(tema.texto, fondo.getPixel(x.coerceIn(0, 359), y.coerceIn(0, fondo.height - 1)))
                            assertTrue("$nombre $estilo $forma $zona: $c", c >= 4.5)
                        }
                    }
                }
                val b = Bitmap.createBitmap(180, hoja.height, Bitmap.Config.ARGB_8888)
                DibujoClip(app, escena(), estilo, forma, tema, 180, hoja.height).pintar(Canvas(b), 13_000)
                Canvas(hoja).drawBitmap(b, i * 180f, 0f, null)
            }
            File(dir, "aspectos-$estilo-$forma.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun conLetraSinLetraSinPortadaYConTitulosLargos() {
        val largo = "Una canción con un título larguísimo que no se acaba nunca (Versión extendida en vivo desde el Malecón)"
        val casos = listOf("letra" to escena(), "sin letra" to escena(letra = emptyList()), "sin portada" to escena(portada = null),
            "largo" to escena(largo, "Orquesta Sinfónica de los Tejados de La Habana y sus invitados", letra = lineas.map { it.copy(texto = "${it.texto} ${it.texto} ${it.texto}") }),
            "palabra" to escena("Supercalifragilisticoespialidoso", "A", null, emptyList()))
        for (forma in FormaClip.entries) {
            val h = 270 * forma.alto / forma.ancho
            val hoja = Bitmap.createBitmap(270 * casos.size, h * 3, Bitmap.Config.ARGB_8888)
            EstiloClip.entries.forEachIndexed { f, estilo ->
                casos.forEachIndexed { i, (_, e) ->
                    val b = Bitmap.createBitmap(270, h, Bitmap.Config.ARGB_8888)
                    val d = DibujoClip(app, e, estilo, forma, TemaClip.DePortada, 270, h)
                    d.pintar(Canvas(b), 13_000)
                    assertTrue("$estilo $forma $i", d.sitioTitulo.left >= 0 && d.sitioTitulo.right <= 360 && d.sitioTitulo.bottom <= 360f * h / 270)
                    if (e.lineas.isNotEmpty()) assertFalse("El título pisa la letra: $estilo $forma $i", android.graphics.RectF.intersects(d.sitioTitulo, d.sitioLetra))
                    Canvas(hoja).drawBitmap(b, 270f * i, h.toFloat() * f, null)
                }
            }
            File(dir, "casos-$forma.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun laFotoTomaLosColoresDelAspectoYSinAspectoNoCambia() {
        val song = Song(1, "Café con lluvia", "Trío Azotea", "Azotea", 1, 204_000, 0, "/a.mp3")
        val letra = lineas.take(3).map { it.texto }
        assertTrue(laminaDeCancion(app, song, portada(), letra).sameAs(laminaDeCancion(app, song, portada(), letra, TemaClip.DePortada)))
        val hoja = Bitmap.createBitmap(12 * 180, 320, Bitmap.Config.ARGB_8888)
        Aspecto.entries.forEachIndexed { i, a ->
            val t = TemaClip.de(paletaDe(a))
            for (f in listOf(t.fondo!!.first, t.fondo.second)) { assertTrue("$a", contraste(t.texto, f) >= 4.5); assertTrue("$a suave", contraste(t.suave, f) >= 4.5) }
            Canvas(hoja).drawBitmap(Bitmap.createScaledBitmap(laminaDeCancion(app, song, portada(), letra, t), 180, 320, true), i * 180f, 0f, null)
        }
        File(dir, "foto-aspectos.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun elPrimerCuadroYaEnsenaLaLineaDelTrozo() {
        val d = DibujoClip(app, EscenaClip("Café", "Trío", portada(), onda, lineas, 6_000, 14_950, 200_000), EstiloClip.Letra, FormaClip.Vertical, TemaClip.DePortada, 360, 640)
        val z = d.sitioLetra
        fun letra(t: Long) = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888).let { b -> d.pintar(Canvas(b), t); Bitmap.createBitmap(b, z.left.toInt(), z.top.toInt(), z.width().toInt(), z.height().toInt()) }
        assertTrue(letra(0).sameAs(letra(3_000)))
        assertFalse(letra(0).sameAs(letra(9_000)))
    }

    @Test fun elTrozoNoSeSaleDeLaCancion() {
        assertEquals(0, inicioDelTrozo(-5, 30_000, 200_000))
        assertEquals(170_000, inicioDelTrozo(199_000, 30_000, 200_000))
        assertEquals(0, inicioDelTrozo(9_000, 12_000, 12_000))
        assertEquals(58_000, inicioDelTrozo(58_000, 30_000, 200_000))
    }

    @Test fun sinLetraNoSeUsaLetraGrande() {
        assertEquals(EstiloClip.Reproductor, estiloPosible(EstiloClip.Letra, false))
        assertEquals(EstiloClip.Letra, estiloPosible(EstiloClip.Letra, true))
        assertEquals(EstiloClip.Disco, estiloPosible(EstiloClip.Disco, false))
    }

    @Test fun siElCodificadorFallaBajaLaCalidadSinDarError() {
        val intentos = intentos(3)
        var usados = 0
        assertTrue(filmarComoSePueda(intentos, { false }) { if (++usados < 3) throw IOException() })
        assertEquals(3, usados)
        assertEquals(MotivoClip.Otro, assertThrows(FalloClip::class.java) { filmarComoSePueda(intentos, { false }) { throw IOException() } }.motivo)
        assertEquals(MotivoClip.SinEspacio, assertThrows(FalloClip::class.java) { filmarComoSePueda(intentos, { true }) { throw IOException() } }.motivo)
        assertEquals(MotivoClip.SinCodificador, assertThrows(FalloClip::class.java) { filmarComoSePueda(emptyList(), { false }) {} }.motivo)
        assertThrows(CancellationException::class.java) { filmarComoSePueda(intentos, { false }) { throw CancellationException() } }
    }

    private fun intentos(n: Int) = List(n) { IntentoClip("codec$it", 720, 1280, 1_000_000) }

    private fun pedido() = PedidoClip(Song(1, "Café con lluvia", "Trío", "D", 1, 200_000, 0, "/a.mp3"), escena(), EstiloClip.Reproductor, FormaClip.Vertical, TemaClip.DePortada)
    private fun esperar(cumple: () -> Boolean) { val fin = System.nanoTime() + 5_000_000_000; while (!cumple()) { check(System.nanoTime() < fin) { "No llegó" }; Thread.sleep(10) } }
    private fun restos() = File(app.cacheDir, "compartir").listFiles { f -> f.name.startsWith("clip-") }.orEmpty().toList()

    @Test fun cancelarBorraLoEmpezadoYDejaCrearOtro() {
        val empezo = CountDownLatch(1)
        val veces = AtomicInteger()
        val t = TallerDeClips(app) { _, salida, avance ->
            salida.writeText("a medias"); empezo.countDown()
            if (veces.incrementAndGet() == 1) while (true) { avance(0.3f); Thread.sleep(5) }
            avance(1f)
        }
        t.crear(pedido()); t.crear(pedido())
        assertTrue(empezo.await(5, TimeUnit.SECONDS))
        assertEquals(1, veces.get())
        t.cancelar()
        esperar { t.estado.value == EstadoClip.Eligiendo }
        assertTrue(restos().isEmpty())
        t.crear(pedido())
        esperar { t.estado.value is EstadoClip.Listo }
        assertEquals(1, restos().size)
    }

    @Test fun cancelarNadaMasEmpezarNoDejaLaHojaCreando() {
        val t = TallerDeClips(app) { _, _, avance -> while (true) { avance(0.1f); Thread.sleep(1) } }
        repeat(300) {
            t.crear(pedido()); t.cancelar()
            val tope = System.nanoTime() + 5_000_000_000
            while (t.estado.value !is EstadoClip.Eligiendo && System.nanoTime() < tope) Thread.sleep(1)
            assertEquals("vuelta $it", EstadoClip.Eligiendo, t.estado.value)
        }
    }

    @Test fun elFalloSeCuentaClaroYNoDejaArchivo() {
        val t = TallerDeClips(app) { _, salida, _ -> salida.writeText("x"); throw FalloClip(MotivoClip.SinLeer) }
        t.crear(pedido())
        esperar { t.estado.value is EstadoClip.Fallo }
        assertEquals(MotivoClip.SinLeer.texto, (t.estado.value as EstadoClip.Fallo).texto)
        assertTrue(restos().isEmpty())
    }

    @Test fun dosToquesEnGuardarNoHacenDosCopias() {
        val t = TallerDeClips(app) { _, salida, _ -> salida.writeText("video") }
        t.crear(pedido())
        esperar { t.estado.value is EstadoClip.Listo }
        val avisos = AtomicInteger()
        repeat(3) { t.guardarEnGaleria { avisos.incrementAndGet() } }
        esperar { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); avisos.get() > 0 }
        repeat(2) { t.guardarEnGaleria { avisos.incrementAndGet() } }
        Thread.sleep(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(1, avisos.get())
    }
}
