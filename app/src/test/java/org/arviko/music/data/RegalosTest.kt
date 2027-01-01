package org.arviko.music.data

import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class RegalosTest {
    private val llaves = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val campo = Monedas.javaClass.getDeclaredField("prefs").apply { isAccessible = true }
    private var antes: Any? = null

    /** Como si la app se abriera de nuevo: solo queda lo que llegó al disco. */
    private fun reabrir() { campo.set(Monedas, null); Monedas.init(RuntimeEnvironment.getApplication()) }
    private val prefs get() = campo.get(Monedas) as SharedPreferences

    @Before fun limpio() {
        antes = campo.get(Monedas)
        RuntimeEnvironment.getApplication().getSharedPreferences("monedas", 0).edit().clear().commit(); reabrir()
    }
    @After fun comoEstaba() { prefs.edit().clear().commit(); reabrir(); campo.set(Monedas, antes) }

    private fun numeroEnBytes(n: String): ByteArray {
        val signos = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val v = n.fold(0L) { a, c -> (a shl 5) or signos.indexOf(c).toLong() }
        return ByteArray(5) { i -> (v shr (8 * (4 - i))).toByte() }
    }

    private fun codigo(monedas: Int, numero: String = Monedas.miNumero(), tipo: Int = 0x11, id: Long = System.nanoTime()) = firmar(tipo, numeroEnBytes(numero), monedas, id)

    private fun paraTodos(monedas: Int, desde: LocalDate, hasta: LocalDate) =
        firmar(0x12, java.nio.ByteBuffer.allocate(5).putShort(desde.toEpochDay().toShort()).putShort(hasta.toEpochDay().toShort()).array(), monedas, System.nanoTime())

    private fun firmar(tipo: Int, destino: ByteArray, monedas: Int, id: Long): String {
        val datos = byteArrayOf(tipo.toByte()) + destino + byteArrayOf((monedas shr 8).toByte(), monedas.toByte()) + java.nio.ByteBuffer.allocate(8).putLong(id).array()
        val der = Signature.getInstance("SHA256withECDSA").run { initSign(llaves.private); update(datos); sign() }
        val r = java.math.BigInteger(der.copyOfRange(4, 4 + der[3])); val s = java.math.BigInteger(der.copyOfRange(6 + der[3], der.size))
        fun de32(n: java.math.BigInteger) = n.toByteArray().takeLast(32).toByteArray().let { ByteArray(32 - it.size) + it }
        return "ARVIKO-" + Regalos.aSignos(datos + de32(r) + de32(s))
    }

    private val hoy = LocalDate.of(2027, 1, 2)
    private fun canjear(t: String, dia: LocalDate = hoy) = Monedas.canjearRegalo(t, llaves.public, dia)
    private val saldo get() = Monedas.cuenta.value.saldo

    @Test fun unCodigoBuenoSirveUnaVezYVariosDistintosSirvenTodos() {
        val uno = codigo(500)
        assertEquals(Canje.Hecho(500), canjear(uno)); assertEquals(500, saldo)
        assertEquals(Canje.Usado, canjear(uno)); assertEquals(500, saldo)
        assertEquals(Canje.Hecho(100), canjear(codigo(100))); assertEquals(600, saldo)
        repeat(50) { assertEquals(Canje.Hecho(1), canjear(codigo(1))) }
        assertEquals(650, saldo)
    }

    @Test fun unRegaloNoSonMinutosEscuchados() {
        canjear(codigo(500))
        assertEquals(0L, Monedas.ganadas()); assertEquals(0, Monedas.cuenta.value.hoy(java.time.LocalDate.now().toEpochDay()))
    }

    @Test fun loQueNoValeSeDiceYNoDaNada() {
        val bueno = codigo(500)
        val otro = generateSequence { NumeroPropio.nuevo() }.first { it != Monedas.miNumero() }
        assertEquals(Canje.OtroNumero, canjear(codigo(500, otro)))
        assertEquals(Canje.NoVale, canjear(codigo(500, tipo = 0x21)))
        assertEquals(Canje.NoVale, canjear(codigo(10_001))); assertEquals(Canje.NoVale, canjear(codigo(0)))
        assertEquals("firmado con otra llave", Canje.NoVale, Monedas.canjearRegalo(bueno))
        for (i in 7 until bueno.length) { val c = if (bueno[i] == 'A') 'B' else 'A'; assertEquals("signo $i", Canje.NoVale, canjear(bueno.replaceRange(i, i + 1, "$c"))) }
        for (n in listOf(0, 3, 7, 20, bueno.length - 1)) assertEquals(Canje.Incompleto, canjear(bueno.take(n)))
        assertEquals(Canje.Incompleto, canjear(bueno.dropLast(6) + " es para ti")); assertEquals(Canje.Incompleto, canjear("hola"))
        assertEquals(0, saldo)
        assertEquals("tras tantos fallos el bueno sigue sirviendo", Canje.Hecho(500), canjear(bueno))
    }

    @Test fun seEntiendeComoLlegaDeWhatsApp() {
        fun prueba(como: (String) -> String) { val c = codigo(7); assertEquals(como(c), Canje.Hecho(7), canjear(como(c))) }
        prueba { "¡Hola! Un regalo para ARVIKO Music.\n\n$it\n\nDisfrútalo" }
        prueba { "  " + it.chunked(20).joinToString("\n") + " " }
        prueba { "ARVIKO-" + it.drop(7).chunked(4).joinToString(" ") }
        prueba { "*$it*" }
        prueba { it.replace("ARVIKO-", "arviko\u2011") }
        prueba { it.chunked(30).joinToString("\u200B") }
        prueba { it + "\nVE A LA TIENDA" }
    }

    @Test fun dosToquesALaVezLoCobranUnaVez() {
        val c = codigo(300); val salio = CopyOnWriteArrayList<Canje>()
        val hilos = Executors.newFixedThreadPool(8)
        repeat(40) { hilos.execute { salio += canjear(c) } }
        hilos.shutdown(); assertTrue(hilos.awaitTermination(20, TimeUnit.SECONDS))
        assertEquals(1, salio.count { it is Canje.Hecho }); assertEquals(39, salio.count { it == Canje.Usado }); assertEquals(300, saldo)
    }

    @Test fun siSeCierraJustoDespuesNiSePierdeNiSeRepite() {
        val c = codigo(300); val yo = Monedas.miNumero()
        canjear(c); reabrir()
        assertEquals(300, saldo); assertEquals(yo, Monedas.miNumero()); assertEquals(Canje.Usado, canjear(c))
    }

    @Test fun siNoSePuedeGuardarNoSeDaNadaYElCodigoSigueSirviendo() {
        val c = codigo(300); val buenas = prefs
        lateinit var editor: SharedPreferences.Editor
        editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { _, m, _ -> when (m.name) { "commit" -> false; "apply" -> null; else -> editor } } as SharedPreferences.Editor
        campo.set(Monedas, object : SharedPreferences by buenas { override fun edit() = editor })
        assertEquals(Canje.SinGuardar, canjear(c)); assertEquals(0, saldo)
        campo.set(Monedas, buenas)
        assertEquals(Canje.Hecho(300), canjear(c)); assertEquals(300, saldo)
    }

    private fun copia() = FormatoCopia.escribir(DatosCopia(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), Monedas.cuenta.value))
    private fun restaurar(t: String) = Monedas.restaurar(FormatoCopia.leer(t).monedas!!)

    @Test fun restaurarUnaCopiaDeAntesNoDejaCobrarloOtraVez() {
        val deAntes = copia(); val c = codigo(500); val yo = Monedas.miNumero()
        canjear(c); restaurar(deAntes)
        assertEquals(500, saldo); assertEquals(yo, Monedas.miNumero()); assertEquals(Canje.Usado, canjear(c)); assertEquals(500, saldo)
    }

    @Test fun enOtroTelefonoVuelvenLasMonedasPeroElCodigoViejoNoSirve() {
        val c = codigo(500); val otro = codigo(200); val yo = Monedas.miNumero()
        canjear(c); val t = copia()
        assertFalse("ni el número ni lo usado salen en la copia", yo in t || NumeroPropio.bonito(yo) in t || "numero" in t || "regalosUsados" in t)
        prefs.edit().clear().commit()
        (Monedas.cuenta as kotlinx.coroutines.flow.MutableStateFlow).value = Cuenta(); reabrir()
        assertNotEquals(yo, Monedas.miNumero()); restaurar(t); restaurar(t)
        assertEquals(500, saldo); assertEquals(0L, Monedas.ganadas())
        assertEquals(Canje.OtroNumero, canjear(c)); assertEquals(Canje.OtroNumero, canjear(otro))
    }

    private val creado = LocalDate.of(2026, 12, 31)
    private val vence = LocalDate.of(2027, 1, 7)

    @Test fun elDeTodosValeEnSusDiasUnaVezPorTelefono() {
        for ((dia, sale) in listOf(creado.minusDays(2) to Canje.FechaMala, creado.minusDays(1) to Canje.Hecho(50), creado to Canje.Hecho(50), vence to Canje.Hecho(50), vence.plusDays(1) to Canje.Vencido(vence)))
            assertEquals("$dia", sale, canjear(paraTodos(50, creado, vence), dia))
        assertEquals(150, saldo)
        val c = paraTodos(500, creado, vence)
        assertEquals(Canje.Hecho(500), canjear(c)); assertEquals(Canje.Usado, canjear(c)); reabrir(); assertEquals(Canje.Usado, canjear(c))
        assertEquals("usado antes que vencido", Canje.Usado, canjear(c, vence.plusDays(30)))
        assertEquals(650, saldo); assertEquals(0L, Monedas.ganadas())
        assertEquals("Este regalo venció el 7 de enero.", org.arviko.music.ui.avisoDeCanje(Canje.Vencido(vence)))
    }

    @Test fun elDeTodosTieneTopesYNoSePuedeRetocar() {
        assertEquals(Canje.NoVale, canjear(paraTodos(2_001, creado, vence))); assertEquals(Canje.NoVale, canjear(paraTodos(50, creado, creado.plusDays(61)))); assertEquals(Canje.NoVale, canjear(paraTodos(50, vence, creado)))
        assertEquals(Canje.Hecho(2_000), canjear(paraTodos(2_000, creado, creado.plusDays(60))))
        val signos = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun datosDe(c: String) = c.drop(7).fold(java.math.BigInteger.ZERO) { n, x -> n.shiftLeft(5).or(java.math.BigInteger.valueOf(signos.indexOf(x).toLong())) }.toByteArray().let { ByteArray(80 - it.size) + it }
        fun retocar(c: String, cambio: (ByteArray) -> Unit) = "ARVIKO-" + Regalos.aSignos(datosDe(c).also(cambio))
        val general = paraTodos(50, creado, vence); val personal = codigo(50)
        assertEquals(general, retocar(general) {})
        assertEquals("más plazo", Canje.NoVale, canjear(retocar(general) { it[4] = (it[4] + 20).toByte() }))
        assertEquals("más monedas", Canje.NoVale, canjear(retocar(general) { it[6] = 2 }))
        assertEquals("de persona a general", Canje.NoVale, canjear(retocar(personal) { it[0] = 0x12 }))
        assertEquals("de general a persona", Canje.NoVale, canjear(retocar(general) { it[0] = 0x11 }))
    }

    @Test fun elDeTodosNoSeCobraOtraVezReinstalandoYRestaurando() {
        val c = paraTodos(500, creado, vence); val otro = paraTodos(100, creado, vence)
        canjear(c); val t = copia()
        fun reinstalar() { prefs.edit().clear().commit(); (Monedas.cuenta as kotlinx.coroutines.flow.MutableStateFlow).value = Cuenta(); reabrir() }
        reinstalar(); restaurar(t)
        assertEquals(Canje.Usado, canjear(c)); assertEquals(500, saldo)
        reinstalar(); assertEquals(Canje.Hecho(500), canjear(c)); assertEquals(Canje.Hecho(100), canjear(otro)); restaurar(t); restaurar(t)
        assertEquals("no se dobla ni se pierde el otro", 600, saldo); assertEquals(Canje.Usado, canjear(otro))
    }

    @Test fun loCompradoConUnRegaloSigueCuadrandoAlRestaurar() {
        val c = Cuenta(regalado = 500).canjear(Aspecto.Gatito)!!
        val r = Cuenta().juntarCon(c)
        assertTrue(r.tiene(Aspecto.Gatito)); assertEquals(c.saldo, r.saldo); assertEquals(0L, r.ganadoMs)
        assertEquals(0, FormatoCopia.leer("""{"app":"arviko-music","version":1,"canciones":[],"monedas":{"ganadoMs":60000,"compras":{}}}""").monedas!!.regalado)
    }

    @Test fun elNumeroNotaUnSignoMalODosCambiadosDeSitio() {
        val signos = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        repeat(100) {
            val n = NumeroPropio.nuevo()
            assertTrue(NumeroPropio.estaBien(n)); assertTrue(Regex("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}").matches(NumeroPropio.bonito(n)))
            for (i in 0..7) for (s in signos) if (s != n[i]) assertFalse(NumeroPropio.estaBien(n.replaceRange(i, i + 1, "$s")))
            for (i in 0..6) if (n[i] != n[i + 1]) assertFalse(NumeroPropio.estaBien(n.take(i) + n[i + 1] + n[i] + n.drop(i + 2)))
        }
        assertEquals(200, List(200) { NumeroPropio.nuevo() }.toSet().size)
    }

    // Hecho con el programa de la laptop y su llave de verdad, de 1 moneda y para un número inventado.
    @Test fun unCodigoDelProgramaDeLaLaptopSirveEnLaApp() {
        prefs.edit().putString("numero", "ABCDEF2T").commit()
        assertEquals(Canje.Hecho(1), Monedas.canjearRegalo("ARVIKO-CEAEJNSZCEAAD58ZU4XUAY5ESP6MYZAQQVU86BADDK4KGD2KWHLJDYAQ7RBERU9NMEL6BGTWLPSWB7LY5AVDUEZMRCMGJEQFDUZ94HY3JSNGRE5F2N5SQW39GRNNXWQS"))
    }
}
