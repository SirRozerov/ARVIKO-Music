package org.arviko.music.clip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.net.Uri
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Linea
import org.arviko.music.data.Song
import org.arviko.music.ui.Agarre
import org.arviko.music.ui.duraDelTrozo
import org.arviko.music.ui.llevarBorde
import org.arviko.music.ui.paletaDe
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class EditorDeVideoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val dir = File("build/capturas-clip").apply { mkdirs() }
    private val lineas = List(12) { Linea(it * 3_000L, "Línea número $it de la canción") }
    private val onda = FloatArray(96) { 0.2f + 0.8f * abs(sin(it / 5f)) }
    private fun portada(color: Int = 0xFFB3372F.toInt()) = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(color); Canvas(this).drawCircle(110f, 130f, 60f, android.graphics.Paint().apply { this.color = 0xFFFFD9A0.toInt() }) }
    private fun escena(texto: String = "", letra: List<Linea> = lineas, inicio: Long = 0, dura: Long = 15_000) = EscenaClip("Café con lluvia", "Trío Azotea", portada(), onda, letra, inicio, dura, 200_000, null, texto)

    @Test fun laDuracionVaDeCincoASesentaYUnaCancionCortaVaEntera() {
        assertEquals(5_000, duraDelTrozo(1_000, 200_000)); assertEquals(60_000, duraDelTrozo(90_000, 200_000)); assertEquals(47_300, duraDelTrozo(60_000, 47_300))
        assertEquals(8_000, duraDelTrozo(8_000, 200_000)); assertEquals(3_200, duraDelTrozo(8_000, 3_200))
    }

    @Test fun losBordesSeParanEnSusLimitesSinMoverElOtro() {
        val c = 200_000L
        assertEquals(50_000L to 5_000L, llevarBorde(Agarre.Final, 50_000, 15_000, 10_000, c))
        assertEquals(50_000L to 60_000L, llevarBorde(Agarre.Final, 50_000, 15_000, 190_000, c))
        assertEquals(190_000L to 10_000L, llevarBorde(Agarre.Final, 190_000, 8_000, 400_000, c))
        assertEquals(60_000L to 5_000L, llevarBorde(Agarre.Principio, 50_000, 15_000, 64_000, c))
        assertEquals(5_000L to 60_000L, llevarBorde(Agarre.Principio, 50_000, 15_000, 0, c))
        assertEquals(0L to 12_000L, llevarBorde(Agarre.Principio, 4_000, 8_000, -9_000, c))
        assertEquals(0L to 3_200L, llevarBorde(Agarre.Final, 0, 3_200, 9_000, 3_200))
        for (hasta in 0L..c step 730) for (b in listOf(Agarre.Principio, Agarre.Final)) {
            val (i, d) = llevarBorde(b, 50_000, 15_000, hasta, c)
            assertTrue(i >= 0 && i + d <= c && d in 5_000..60_000)
            assertEquals(if (b == Agarre.Principio) 65_000L else 50_000L, if (b == Agarre.Principio) i + d else i)
        }
    }

    @Test fun elTextoPropioCuentaLetrasDeVerdadYNoParteEmojis() {
        val familia = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        assertEquals("Año nuevo, corazón", textoDelClip("Año nuevo,\r\ncorazón"))
        assertEquals(4, letrasDe("ñá$familia\uD83C\uDDE8\uD83C\uDDFA"))
        val lleno = textoDelClip(familia.repeat(90))
        assertEquals(MAX_TEXTO, letrasDe(lleno)); assertEquals(familia.repeat(MAX_TEXTO), lleno)
        assertEquals("", textoDelClip(""))
    }

    @Test fun elTextoTieneSuSitioEnTodasLasCombinaciones() {
        val texto = "Para ti, que siempre llegas tarde pero nunca faltas ñ \uD83D\uDC99"
        val temas = listOf(TemaClip.DePortada) + Aspecto.entries.map { TemaClip.de(paletaDe(it)) }
        for (forma in FormaClip.entries) for (estilo in EstiloClip.entries) for (letra in listOf(lineas, emptyList())) {
            if (estilo == EstiloClip.Letra && letra.isEmpty()) continue
            val alto = 360 * forma.alto / forma.ancho
            val hoja = Bitmap.createBitmap(temas.size * 180, alto / 2, Bitmap.Config.ARGB_8888)
            temas.forEachIndexed { i, tema ->
                val con = DibujoClip(app, escena(texto, letra), estilo, forma, tema, 360, alto)
                val sin = DibujoClip(app, escena("   ", letra), estilo, forma, tema, 360, alto)
                val nada = DibujoClip(app, escena("", letra), estilo, forma, tema, 360, alto)
                val z = con.sitioTexto
                assertTrue(sin.sitioTexto.isEmpty)
                assertTrue("$estilo $forma", z.left >= 0 && z.right <= 360 && z.top >= 0 && z.bottom <= alto)
                assertFalse("$estilo $forma título", RectF.intersects(z, con.sitioTitulo))
                if (letra.isNotEmpty()) assertFalse("$estilo $forma letra", RectF.intersects(z, con.sitioLetra))
                val a = foto(sin, 4_000f, alto); val b = foto(con, 4_000f, alto)
                assertTrue(a.sameAs(foto(nada, 4_000f, alto))); assertFalse(a.sameAs(b))
                val fondo = con.soloFondo()
                for (y in z.top.toInt()..z.bottom.toInt() step 6) for (x in z.left.toInt()..z.right.toInt() step 12) assertTrue("$estilo $forma $i", androidx.core.graphics.ColorUtils.calculateContrast(tema.texto, fondo.getPixel(x.coerceAtMost(359), y) or (0xFF shl 24)) >= 4.5)
                Canvas(hoja).drawBitmap(Bitmap.createScaledBitmap(b, 180, alto / 2, true), i * 180f, 0f, null)
            }
            File(dir, "texto-$estilo-$forma-${letra.size}.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun foto(d: DibujoClip, t: Float, alto: Int) = Bitmap.createBitmap(360, alto, Bitmap.Config.ARGB_8888).also { d.pintar(Canvas(it), t) }

    @Test fun elVideoVaATreintaCuadrosRegulares() {
        assertEquals(30, POR_SEGUNDO)
        assertEquals(900, cuadrosDelVideo(30_000_000)); assertEquals(150, cuadrosDelVideo(5_000_000))
        val saltos = (1 until 900).map { cuandoVaElCuadro(it) / 1000 - cuandoVaElCuadro(it - 1) / 1000 }
        assertTrue(saltos.all { it in 33_333..33_334 })
    }

    @Test fun laLetraCambiaDeSeguidoSinRepetirCuadrosNiSaltar() {
        for (estilo in EstiloClip.entries) {
            val d = DibujoClip(app, escena(), estilo, FormaClip.Vertical, TemaClip.DePortada, 360, 640)
            val z = d.sitioLetra
            fun zona(t: Float) = foto(d, t, 640).let { Bitmap.createBitmap(it, z.left.toInt(), z.top.toInt(), z.width().toInt(), z.height().toInt()) }
            val enPaso = (0 until 150).map { it * 1000f / 30 }.filter { val f = d.focoDeLetra(it)!!; f != kotlin.math.floor(f) }
            assertTrue("$estilo: ${enPaso.size}", enPaso.size >= 11)
            val primero = enPaso.first()
            for (n in -1 until enPaso.size - 1) {
                val a = primero + n * 1000f / 30
                assertFalse("$estilo: se repite a los $a ms", zona(a).sameAs(zona(a + 1000f / 30)))
                assertTrue("$estilo salta a los $a ms", d.focoDeLetra(a + 1000f / 30)!! - d.focoDeLetra(a)!! in 0f..0.13f)
            }
        }
    }

    @Test fun conLineasMuySeguidasLaLetraNoDaSaltos() {
        val rap = listOf(0L, 1_000, 1_150, 1_300, 1_300, 3_000).mapIndexed { i, t -> Linea(t, "verso $i") }
        val d = DibujoClip(app, escena(letra = rap), EstiloClip.Letra, FormaClip.Vertical, TemaClip.DePortada, 360, 640)
        var antes = d.focoDeLetra(0f)!!
        for (ms in 1..4_000) { val f = d.focoDeLetra(ms.toFloat())!!; assertTrue("$ms: $antes a $f", f - antes in -0.001f..0.03f); antes = f }
        assertEquals(5f, antes, 0f)
    }

    @Test fun discoPortadaYAvanceSeMuevenEnCadaCuadro() {
        for ((estilo, letra) in listOf(EstiloClip.Disco to lineas, EstiloClip.Reproductor to emptyList())) {
            val d = DibujoClip(app, escena(letra = letra), estilo, FormaClip.Vertical, TemaClip.DePortada, 360, 640)
            val repetidos = (0 until 60).count {
                val a = foto(d, it * 1000f / 30, 640); val b = foto(d, (it + 1) * 1000f / 30, 640)
                a.sameAs(b).also { a.recycle(); b.recycle() }
            }
            assertEquals("$estilo", 0, repetidos)
        }
    }

    @Test fun elSonidoEntraYSaleSuaveYElSaltoEsperaPoco() {
        assertEquals(0f, fuerzaDelTrozo(0, 5_000, 1000)); assertEquals(0.5f, fuerzaDelTrozo(150, 5_000, 1000)); assertEquals(1f, fuerzaDelTrozo(300, 5_000, 1000)); assertEquals(0f, fuerzaDelTrozo(5_000, 5_000, 1000))
        assertEquals(45, esperaDelSalto(1_000, 1_000, 0)); assertEquals(0, esperaDelSalto(1_100, 1_000, 0)); assertEquals(250, esperaDelSalto(1_100, 1_050, 1_000))
    }

    @Test fun laOndaDelTrozoSeMueveAunqueTodoSueneFuerte() {
        val m = MedidorDeOnda(6_000_000)
        repeat(60) { p -> m.medir(ShortArray(800) { (if (it % 2 == 0) 1 else -1).times(20_000 + 3_000 * (p % 5)).toShort() }, 1, 8_000) }
        val n = m.niveles()!!
        assertEquals(BARRAS_DEL_TROZO, n.size)
        assertTrue("${n.min()} ${n.max()}", n.max() - n.min() > 0.6f)
        assertNull(MedidorDeOnda(6_000_000).apply { medir(ShortArray(48_000), 1, 8_000) }.niveles())
    }

    @Test fun elLectorEmpiezaDondeSeLePide() {
        val hz = 8_000; val f = File(app.cacheDir, "z.wav")
        val datos = ByteBuffer.allocate(44 + hz * 10 * 2).order(ByteOrder.LITTLE_ENDIAN)
        datos.put("RIFF".toByteArray()).putInt(36 + hz * 20).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(hz).putInt(hz * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(hz * 20)
        repeat(hz * 10) { datos.putShort((it / 4).toShort()) }
        f.writeBytes(datos.array())
        LectorDeSonido(app, Uri.fromFile(f)).use { l ->
            for (s in listOf(6L, 2L)) {
                l.ir(s * 1_000_000)
                val m = l.leer()!!
                val cuadro = ByteBuffer.wrap(m.bytes).order(ByteOrder.LITTLE_ENDIAN).short * 4L
                assertEquals(m.us * hz / 1_000_000.0, cuadro.toDouble(), 4.0)
                assertTrue(m.us <= s * 1_000_000 && m.us > s * 1_000_000 - 300_000)
            }
        }
    }

    private fun pedido(texto: String = "", dura: Long = 15_000) = PedidoClip(Song(1, "Café con lluvia", "Trío", "D", 1, 200_000, 0, "/a.mp3"), escena(texto, dura = dura), EstiloClip.Reproductor, FormaClip.Vertical, TemaClip.DePortada)
    private fun esperar(cumple: () -> Boolean) { val fin = System.nanoTime() + 5_000_000_000; while (!cumple()) { check(System.nanoTime() < fin) { "No llegó" }; Thread.sleep(10) } }

    @Test fun volverSinCambiarNadaUsaElMismoVideoYCambiandoHaceOtro() {
        val veces = AtomicInteger()
        val t = TallerDeClips(app) { _, salida, _ -> veces.incrementAndGet(); salida.writeText("video") }
        fun listo(p: PedidoClip): File { t.crear(p); esperar { t.estado.value is EstadoClip.Listo }; return (t.estado.value as EstadoClip.Listo).archivo }
        val uno = listo(pedido())
        t.volver(); assertEquals(EstadoClip.Eligiendo, t.estado.value); assertTrue(uno.isFile)
        assertEquals(uno, listo(pedido())); assertEquals(1, veces.get())
        t.volver(); Thread.sleep(3)
        val dos = listo(pedido("Hola"))
        assertEquals(2, veces.get()); assertFalse(uno.isFile); assertTrue(dos.isFile)
        t.seCompartio(); t.volver(); Thread.sleep(3)
        val tres = listo(pedido("Hola", 8_000))
        assertTrue("La otra app puede estar leyéndolo", dos.isFile)
        t.soltar(); assertFalse(tres.isFile); assertEquals(EstadoClip.Eligiendo, t.estado.value)
    }

    @Test fun volverMientrasCreaCortaYBorraLoEmpezado() {
        val t = TallerDeClips(app) { _, salida, avance -> salida.writeText("a medias"); while (true) { avance(0.4f); Thread.sleep(2) } }
        t.crear(pedido()); esperar { (t.estado.value as? EstadoClip.Creando)?.avance == 0.4f }
        t.volver(); esperar { t.estado.value == EstadoClip.Eligiendo }
        assertTrue(File(app.cacheDir, "compartir").listFiles { f -> f.name.startsWith("clip-") }.orEmpty().isEmpty())
    }

    @Test fun sinEspacioLoDiceYNoDejaArchivo() {
        val llena = object : File(app.cacheDir, "lleno") { override fun getUsableSpace() = 1_000L }
        val salida = object : File(app.cacheDir, "clip-x.mp4") { override fun getAbsoluteFile() = this; override fun getParentFile() = llena }
        val e = assertThrows(FalloClip::class.java) { crearClip(app, Uri.EMPTY, 0, 5_000, FormaClip.Vertical, salida, { _, _, _, _ -> error("no") }) {} }
        assertEquals(MotivoClip.SinEspacio, e.motivo); assertFalse(salida.exists())
    }

    @Test fun loQueSeOyeAlElegirEntraYSaleIgualQueElVideo() {
        val hz = 8_000; val ms = 1_000L; val muestras = ShortArray(hz * 2 * 2) { 10_000 }
        val esperado = muestras.copyOf().also { suavizarPuntas(it, 2, 0, hz * ms / 1000, hz) }
        val puntas = PuntasSuaves().apply { duraMs = ms; configure(androidx.media3.common.audio.AudioProcessor.AudioFormat(hz, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)) }
        repeat(2) { vuelta ->
            puntas.flush(androidx.media3.common.audio.AudioProcessor.StreamMetadata.DEFAULT)
            val oido = ArrayList<Short>()
            for (parte in muestras.toList().chunked(777 * 2)) {
                val b = java.nio.ByteBuffer.allocateDirect(parte.size * 2).order(java.nio.ByteOrder.nativeOrder()); parte.forEach { b.putShort(it) }; b.flip()
                puntas.queueInput(b); val sale = puntas.output; while (sale.hasRemaining()) oido += sale.getShort()
            }
            assertEquals("vuelta $vuelta", esperado.toList(), oido)
        }
    }
}
