package org.arviko.music.data

import android.content.ComponentName
import android.content.Intent
import androidx.media3.common.C
import org.arviko.music.player.SenalDeAudio
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonedasTest {
    private fun con(monedas: Int, vararg compras: Premio) = Cuenta(monedas * MONEDA_MS + compras.sumOf { it.precio } * MONEDA_MS, compras.associate { it.clave to it.precio })
    private fun dejar(c: Cuenta) {
        @Suppress("UNCHECKED_CAST")
        (Monedas.javaClass.getDeclaredField("_cuenta").apply { isAccessible = true }.get(Monedas) as kotlinx.coroutines.flow.MutableStateFlow<Cuenta>).value = c
    }

    @Test fun soloGanaLoQueSeOye() {
        assertEquals(Oido.Suena, comoSeOye(true, 5, false, 1f, true))
        assertEquals(Oido.SinVolumen, comoSeOye(true, 0, false, 1f, true))
        assertEquals(Oido.SinVolumen, comoSeOye(true, 5, true, 1f, true))
        assertEquals(Oido.EnSilencio, comoSeOye(true, 5, false, 0f, true))
        assertEquals(Oido.EnSilencio, comoSeOye(true, 5, false, 1f, false))
        assertEquals(Oido.Parado, comoSeOye(false, 5, false, 1f, true))
    }

    @Test fun losSegundosSueltosSeJuntanYElHuecoLargoNoCuenta() {
        var ms = 0L
        val m = Medidor { ms += it }
        m.cambio("musica", true, 0); m.cambio("musica", true, 3_000); m.cambio("musica", false, 5_000)
        m.cambio("musica", false, 90_000)
        assertEquals(5_000, ms)
        m.cambio("musica", true, 100_000); m.cambio("musica", true, 5_000_000)
        assertEquals(15_000, ms)
    }

    @Test fun musicaYVideoALaVezCuentanUnaVez() {
        var ms = 0L
        val m = Medidor { ms += it }
        m.cambio("musica", true, 0); m.cambio("video", true, 0)
        for (t in 3_000L..60_000L step 3_000) { m.cambio("musica", true, t); m.cambio("video", true, t) }
        assertEquals(60_000, ms)
    }

    @Test fun unaMonedaPorMinutoYLaCuentaDeHoy() {
        var c = Cuenta().sumar(59_999, 10)
        assertEquals(0, c.saldo)
        c = c.sumar(1, 10)
        assertEquals(1, c.saldo); assertEquals(1, c.hoy(10)); assertEquals(0, c.hoy(11))
        c = c.sumar(120_000, 11)
        assertEquals(3, c.saldo); assertEquals(2, c.hoy(11))
    }

    @Test fun ningunDetalleCuestaMasQueUnAspectoEntero() {
        val aspecto = Aspecto.entries.minOf { it.precio }
        for (d in LetraApp.entries + OndaApp.entries + Accesorio.entries) assertTrue(d.clave, d.precio <= aspecto)
    }

    @Test fun siBajaUnPrecioLoYaCanjeadoGuardaLoQueCosto() {
        val antes = Cuenta(1000 * MONEDA_MS, mapOf(Aspecto.Neon.clave to 900))
        assertEquals(100, antes.saldo); assertTrue(antes.tiene(Aspecto.Neon)); assertEquals(antes, antes.canjear(Aspecto.Neon))
    }

    @Test fun canjearCobraUnaVezYNuncaDejaElSaldoNegativo() {
        val c = con(350)
        val d = c.canjear(IconoApp.Vinilo)!!
        assertEquals(100, d.saldo); assertTrue(d.tiene(IconoApp.Vinilo))
        assertEquals(d, d.canjear(IconoApp.Vinilo))
        assertNull(d.canjear(IconoApp.Limpio)); assertEquals(100, d.saldo)
    }

    @Test fun variosToquesALaVezCobranUnaSolaVez() {
        dejar(con(Aspecto.Neon.precio + 100))
        val hilos = Executors.newFixedThreadPool(8)
        repeat(40) { hilos.execute { Monedas.canjear(Aspecto.Neon) } }
        hilos.shutdown(); assertTrue(hilos.awaitTermination(10, TimeUnit.SECONDS))
        assertEquals(100, Monedas.cuenta.value.saldo)
        val guardada = Cuenta.deJson(JSONObject((Monedas.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.get(Monedas) as android.content.SharedPreferences).getString("cuenta", null)!!))
        assertEquals(100, guardada.saldo); assertTrue(guardada.tiene(Aspecto.Neon))
    }

    @Test fun restaurarNoMultiplicaYNoQuitaNada() {
        val telefono = con(50, IconoApp.Vinilo)
        val copia = con(200, Aspecto.Cuaderno)
        val una = telefono.juntarCon(copia)
        assertTrue(una.tiene(IconoApp.Vinilo) && una.tiene(Aspecto.Cuaderno)); assertTrue(una.saldo >= 0)
        assertEquals(una, una.juntarCon(copia)); assertEquals(una, una.juntarCon(copia).juntarCon(copia))
        assertEquals(0, telefono.juntarCon(copia).copy(dia = 5).hoy(5) - telefono.copy(dia = 5).hoy(5))
    }

    @Test fun laCopiaLlevaMonedasYLaViejaSigueSirviendo() {
        val d = DatosCopia(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), con(70, Aspecto.Comic, IconoApp.Fuego))
        val leida = FormatoCopia.leer(FormatoCopia.escribir(d)).monedas!!
        assertEquals(70, leida.saldo); assertTrue(leida.tiene(Aspecto.Comic) && leida.tiene(IconoApp.Fuego))
        assertNull(FormatoCopia.leer(FormatoCopia.escribir(d.copy(monedas = null))).monedas)
        assertNull(FormatoCopia.leer("""{"app":"arviko-music","version":1,"canciones":[]}""").monedas)
    }

    @Test fun laPruebaNoCambiaLoQueEsSuyo() {
        dejar(con(5, Aspecto.Selva)); Monedas.ponerAspecto(Aspecto.Selva)
        Monedas.probar(Aspecto.Neon)
        assertEquals(Aspecto.Neon, Monedas.prueba.value?.aspecto); assertEquals(Aspecto.Selva, Monedas.aspecto.value)
        Monedas.ponerAspecto(Aspecto.Neon); assertEquals(Aspecto.Selva, Monedas.aspecto.value)
        Monedas.dejarDeProbar(); Monedas.ponerAspecto(null); assertNull(Monedas.aspecto.value)
    }

    @Test fun elSonidoMudoNoCuenta() {
        fun pcm(v: Short) = ByteBuffer.allocate(4_000).order(ByteOrder.nativeOrder()).apply { repeat(2_000) { putShort(v) }; flip() }
        assertFalse(SenalDeAudio.suena(pcm(0), C.ENCODING_PCM_16BIT)); assertFalse(SenalDeAudio.suena(pcm(10), C.ENCODING_PCM_16BIT))
        assertTrue(SenalDeAudio.suena(pcm(900), C.ENCODING_PCM_16BIT))
        val s = SenalDeAudio()
        assertTrue("Sin poder medir se da por bueno", s.hay(99_999))
        s.alConfigurar(C.ENCODING_PCM_16BIT); s.mirar(pcm(900), C.ENCODING_PCM_16BIT, 100_000)
        assertTrue(s.hay(103_000)); assertFalse(s.hay(105_000))
    }

    @Suppress("DEPRECATION")
    private fun entradas(): List<ComponentName> {
        val app = RuntimeEnvironment.getApplication()
        return app.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName), 0).map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    }

    private fun siempreHayUnSoloIcono() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals(listOf("org.arviko.music.MainActivity"), entradas().map { it.className })
        for (i in IconoApp.entries + null) {
            assertTrue(Iconos.poner(app, i))
            assertEquals("$i", listOf(Iconos.puerta(i)), entradas().map { it.className })
            assertTrue(Iconos.poner(app, i))
        }
        // Un cambio cortado a la mitad deja dos: al abrir se arregla.
        app.packageManager.setComponentEnabledSetting(ComponentName(app.packageName, Iconos.puerta(IconoApp.Fuego)), 1, 1)
        assertEquals(2, entradas().size)
        Monedas.anotarIcono(null); Iconos.reparar(app)
        assertEquals(listOf("org.arviko.music.MainActivity"), entradas().map { it.className })
    }

    @Test fun unSoloIconoEnAndroidNuevo() = siempreHayUnSoloIcono()
    @Test @Config(sdk = [28]) fun unSoloIconoEnAndroidViejo() = siempreHayUnSoloIcono()
}
