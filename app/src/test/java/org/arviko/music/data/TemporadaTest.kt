package org.arviko.music.data

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TemporadaTest {
    private fun dia(t: String) = LocalDate.parse(t)
    private fun dejar(c: Cuenta) {
        @Suppress("UNCHECKED_CAST")
        (Monedas.javaClass.getDeclaredField("_cuenta").apply { isAccessible = true }.get(Monedas) as kotlinx.coroutines.flow.MutableStateFlow<Cuenta>).value = c
    }

    @Test fun losBordesDeCadaTemporada() {
        val bordes = mapOf(
            Aspecto.Enamorados to listOf("2027-02-06", "2027-02-07", "2027-02-15", "2027-02-16"),
            Aspecto.ParaMama to listOf("2027-04-30", "2027-05-01", "2027-05-15", "2027-05-16"),
            Aspecto.Carnaval to listOf("2027-06-30", "2027-07-01", "2027-07-31", "2027-08-01"),
            Aspecto.Brujas to listOf("2027-10-23", "2027-10-24", "2027-11-02", "2027-11-03"),
            Aspecto.Navidad to listOf("2027-12-07", "2027-12-08", "2027-12-25", "2027-12-26"),
            Aspecto.Medianoche to listOf("2027-12-25", "2027-12-26", "2028-01-06", "2028-01-07"),
        )
        assertEquals(bordes.keys, Aspecto.entries.filter { it.temporada != null }.toSet())
        for ((a, d) in bordes) assertEquals("$a", listOf(false, true, true, false), d.map { a.temporada!!.abierta(dia(it)) })
    }

    @Test fun medianocheCruzaElAnoYCadaAnoVuelve() {
        val t = Aspecto.Medianoche.temporada!!
        for (d in listOf("2027-12-31", "2028-01-01", "2030-12-31", "2031-01-01")) assertTrue(d, t.abierta(dia(d)))
        assertEquals(7, t.quedan(dia("2027-12-30"))); assertEquals(5, t.quedan(dia("2028-01-01"))); assertEquals(0, t.quedan(dia("2028-01-06")))
        assertEquals(1, t.faltan(dia("2027-12-25"))); assertEquals(354, t.faltan(dia("2027-01-06").plusDays(1)) + 1)
    }

    @Test fun losAvisosSeEntienden() {
        val t = Aspecto.Enamorados.temporada!!
        assertEquals("Vuelve el 7 de febrero", t.aviso(dia("2027-01-10")))
        assertEquals("Quedan 3 días", t.aviso(dia("2027-02-12")))
        assertEquals("Queda 1 día", t.aviso(dia("2027-02-14")))
        assertEquals("Hoy es el último día", t.aviso(dia("2027-02-15")))
        assertEquals("Vuelve el 7 de febrero", t.aviso(dia("2027-02-16")))
        assertEquals("Del 7 al 15 de febrero", t.fechas)
        assertEquals("Del 26 de diciembre al 6 de enero", Aspecto.Medianoche.temporada!!.fechas)
    }

    @Test fun laFechaDeInternetEsLaDeLaHabana() {
        fun ms(t: String) = ZonedDateTime.parse(t).toInstant().toEpochMilli()
        assertEquals(dia("2027-02-06"), FechaDeInternet.diaDe(200, ms("2027-02-07T03:00:00Z")))
        assertEquals(dia("2027-02-07"), FechaDeInternet.diaDe(200, ms("2027-02-07T06:00:00Z")))
        assertNull(FechaDeInternet.diaDe(200, 0)); assertNull(FechaDeInternet.diaDe(302, ms("2027-02-07T06:00:00Z"))); assertNull(FechaDeInternet.diaDe(500, 1))
    }

    @Test fun soloSeCobraEnSuFechaYLoCompradoEsParaSiempre() {
        val a = Aspecto.Enamorados
        dejar(Cuenta((a.precio + 800) * MONEDA_MS))
        assertFalse(Monedas.canjear(a)); assertFalse(Monedas.canjear(a, dia("2027-02-06"))); assertFalse(Monedas.canjear(a, dia("2027-02-16")))
        assertEquals(a.precio + 800, Monedas.cuenta.value.saldo)
        assertTrue(Monedas.canjear(a, dia("2027-02-07"))); assertEquals(800, Monedas.cuenta.value.saldo)
        assertTrue(Monedas.canjear(a)); assertEquals(800, Monedas.cuenta.value.saldo)
        assertTrue(Monedas.canjear(Aspecto.Vinilo) || Monedas.cuenta.value.saldo < Aspecto.Vinilo.precio)
        dejar(Cuenta())
    }

    @Test fun ningunaFamiliaDePremiosSePierdeEnLaCopia() {
        val todos: List<Premio> = Aspecto.entries + IconoApp.entries + LetraApp.entries + OndaApp.entries + Accesorio.entries
        assertEquals(todos.size, todos.map { it.clave }.toSet().size)
        val c = Cuenta(9_000_000 * MONEDA_MS, todos.associate { it.clave to it.precio })
        assertEquals(c.compras, Cuenta.deJson(org.json.JSONObject(c.aJson().toString())).compras)
        assertTrue(Cuenta().juntarCon(c).tiene(Aspecto.Medianoche))
    }
}
