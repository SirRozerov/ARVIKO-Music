package org.arviko.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.arviko.music.data.Aspecto
import org.arviko.music.data.Cuenta
import org.arviko.music.data.Monedas
import org.arviko.music.ui.paletaDe
import org.arviko.music.widget.WidgetMusic
import org.arviko.music.widget.colorDePortada
import org.arviko.music.widget.fondoDeWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-w392dp-h800dp-xhdpi")
class WidgetAspectosTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val ANCHO = 361 * 2
    private val ALTO = 92 * 2

    @Before fun conMonedas() = Monedas.restaurar(Cuenta(compras = Aspecto.entries.associate { it.clave to it.precio }))
    @After fun quitar() = Monedas.ponerAspecto(null)

    private fun portada(vararg colores: Long) = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 300f, 300f, colores[0].toInt(), colores[1].toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 300f, 300f, p)
        p.shader = RadialGradient(190f, 110f, 90f, colores[2].toInt(), colores[1].toInt(), Shader.TileMode.CLAMP); c.drawCircle(190f, 110f, 80f, p)
        p.shader = null; p.color = 0x55000000; c.drawRect(0f, 220f, 300f, 300f, p)
    }

    private val PORTADAS = listOf(portada(0xFF123A8C, 0xFFE0338A, 0xFFFFE082), portada(0xFFF5F5F5, 0xFFDDDDDD, 0xFF111111), portada(0xFF0B0B0B, 0xFF1F1F1F, 0xFF444444))

    private fun vista(): View {
        val manager = shadowOf(android.appwidget.AppWidgetManager.getInstance(app))
        val id = manager.createWidget(WidgetMusic::class.java, R.layout.widget_music)
        WidgetMusic.pintar(app)
        return manager.getViewFor(id).apply { measure(View.MeasureSpec.makeMeasureSpec(ANCHO, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ALTO, View.MeasureSpec.EXACTLY)); layout(0, 0, ANCHO, ALTO) }
    }

    private fun foto(v: View) = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    @Test fun cadaAspectoSeLeeSobreCualquierPortada() {
        for (a in Aspecto.entries) for ((n, cual) in PORTADAS.withIndex()) {
            WidgetMusic.guardar(app, "Mis Ganas de Amar", "Maxxo", n == 0, cual)
            Monedas.ponerAspecto(a)
            val v = vista()
            val titulo = v.findViewById<TextView>(R.id.w_titulo); val artista = v.findViewById<TextView>(R.id.w_artista)
            assertEquals(paletaDe(a).texto.let { android.graphics.Color.valueOf(it.red, it.green, it.blue).toArgb() }, titulo.currentTextColor)
            val fondo = (v.findViewById<ImageView>(R.id.w_fondo).drawable as BitmapDrawable).bitmap
            for (x in 94 * 2 until fondo.width - 28 step 6) for (y in 16 until fondo.height - 16 step 6) for (t in listOf(titulo, artista)) {
                val contraste = ColorUtils.calculateContrast(t.currentTextColor, fondo.getPixel(x, y) or Color.BLACK)
                assertTrue("$a portada $n en $x,$y: $contraste", contraste >= 4.4)
            }
        }
    }

    @Test fun elDeSiempreSigueIgualYVuelveDespuesDeQuitarElAspecto() {
        WidgetMusic.guardar(app, "Mis Ganas de Amar", "Maxxo", false, PORTADAS[0])
        val antes = foto(vista())
        Monedas.ponerAspecto(Aspecto.Gatito)
        assertTrue(!foto(vista()).sameAs(antes))
        Monedas.ponerAspecto(null)
        val v = vista()
        assertTrue(foto(v).sameAs(antes))
        assertEquals(View.GONE, v.findViewById<View>(R.id.w_marco).visibility); assertEquals(View.GONE, v.findViewById<View>(R.id.w_arviko).visibility)
        assertEquals(0xFFF2F5FF.toInt(), v.findViewById<TextView>(R.id.w_titulo).currentTextColor)
        assertTrue((v.findViewById<ImageView>(R.id.w_fondo).drawable as BitmapDrawable).bitmap.sameAs(fondoDeWidget(colorDePortada(PORTADAS[0]), ANCHO, ALTO, 52f)))
    }

    @Test fun sinPortadaLaFranjaEsDelAspecto() {
        for (a in listOf(Aspecto.Gatito, Aspecto.Consola)) {
            WidgetMusic.guardar(app, "Sin portada", "Nadie", false, null)
            Monedas.ponerAspecto(a)
            val fondo = (vista().findViewById<ImageView>(R.id.w_fondo).drawable as BitmapDrawable).bitmap
            assertTrue("$a", android.graphics.Color.luminance(fondo.getPixel(6, fondo.height / 2)) > 0.2f)
        }
    }

    @Test fun capturas() {
        val dir = File("build/capturas").apply { mkdirs() }
        for ((nombre, cual) in listOf("widget-aspectos" to PORTADAS[0], "widget-aspectos-portada-blanca" to PORTADAS[1], "widget-aspectos-sin-cancion" to null)) {
            val hoja = Bitmap.createBitmap(ANCHO * 2 + 60, (ALTO + 20) * 10 + 20, Bitmap.Config.ARGB_8888); val c = Canvas(hoja); c.drawColor(0xFF3A3F4A.toInt())
            if (cual != null) WidgetMusic.guardar(app, "Mis Ganas de Amar (Visualizer)", "Maxxo", true, cual) else app.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().clear().commit().also { File(app.filesDir, "widget_portada.png").delete() }
            (listOf(null) + Aspecto.entries).forEachIndexed { i, a -> Monedas.ponerAspecto(a); c.drawBitmap(foto(vista()), 20f + i % 2 * (ANCHO + 20), 20f + i / 2 * (ALTO + 20), null) }
            File(dir, "$nombre.png").outputStream().use { hoja.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
