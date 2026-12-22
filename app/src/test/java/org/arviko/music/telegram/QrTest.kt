package org.arviko.music.telegram

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrTest {
    @Test fun correccionReedSolomonCoincideConElEjemploConocido() {
        val datos = intArrayOf(32, 91, 11, 120, 209, 114, 220, 77, 67, 64, 236, 17, 236, 17, 236, 17).map { it.toByte() }.toByteArray()
        val esperado = intArrayOf(196, 35, 39, 119, 235, 215, 231, 226, 93, 23).map { it.toByte() }.toByteArray()
        assertArrayEquals(esperado, Qr.restoRs(datos, Qr.divisorRs(10)))
    }

    @Test fun enlaceDeTelegramCabeYSeLeeDeVuelta() {
        val enlace = "tg://login?token=" + "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-abcde"
        val qr = Qr.codificar(enlace)
        assertNotNull(qr)
        assertEquals(qr!!.version * 4 + 17, qr.tamano)
        assertEquals(enlace, leer(qr))
    }

    @Test fun variosTamanosSeLeenDeVuelta() {
        for (largo in listOf(1, 5, 17, 18, 32, 53, 54, 62, 78, 90, 106, 107, 150, 213, 214, 300, 458, 600, 666)) {
            val texto = (0 until largo).map { 'a' + (it * 7 % 26) }.joinToString("")
            val qr = Qr.codificar(texto)
            assertNotNull("largo $largo", qr)
            assertEquals("largo $largo", texto, leer(qr!!))
        }
    }

    @Test fun siNoCabeDevuelveNull() {
        assertNull(Qr.codificar("x".repeat(2000)))
    }

    @Test fun densoUsaMenosCuadros() {
        val texto = "https://arviko-app.github.io/music/lista/#1" + "aB3_".repeat(100)
        val denso = Qr.codificar(texto, denso = true)!!
        assertEquals(texto, leer(denso))
        assertTrue(denso.version <= 14); assertTrue(denso.version < Qr.codificar(texto)!!.version)
    }

    @Test fun losTresBuscadoresEstanEnSuSitio() {
        val qr = Qr.codificar("tg://login?token=abc")!!
        val n = qr.tamano
        for ((cx, cy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            assertTrue(qr.oscuro(cx, cy)); assertTrue(qr.oscuro(cx + 6, cy + 6))
            assertFalse(qr.oscuro(cx + 1, cy + 1)); assertTrue(qr.oscuro(cx + 3, cy + 3))
        }
    }

    // Lector independiente del dibujo: deduce qué módulos son de función por la geometría, no por lo que guardó el codificador.
    private fun leer(qr: Qr): String {
        val n = qr.tamano
        val v = qr.version
        val esFuncion = Array(n) { BooleanArray(n) }
        for (i in 0 until n) { esFuncion[6][i] = true; esFuncion[i][6] = true }
        for (y in 0..8) for (x in 0..8) esFuncion[y][x] = true
        for (y in 0..8) for (x in n - 8 until n) esFuncion[y][x] = true
        for (y in n - 8 until n) for (x in 0..8) esFuncion[y][x] = true
        // Tabla del estándar (ISO 18004, anexo E), copiada aparte para no fiarse de la fórmula del codificador.
        val alin = arrayOf(
            intArrayOf(), intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30), intArrayOf(6, 34),
            intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46), intArrayOf(6, 28, 50), intArrayOf(6, 30, 54), intArrayOf(6, 32, 58), intArrayOf(6, 34, 62),
            intArrayOf(6, 26, 46, 66), intArrayOf(6, 26, 48, 70), intArrayOf(6, 26, 50, 74), intArrayOf(6, 30, 54, 78), intArrayOf(6, 30, 56, 82), intArrayOf(6, 30, 58, 86), intArrayOf(6, 34, 62, 90),
        )[v - 1]
        if (v >= 7) for (a in 0..5) for (b in n - 11..n - 9) { esFuncion[a][b] = true; esFuncion[b][a] = true; assertEquals(qr.oscuro(a, b), qr.oscuro(b, a)) }
        for (a in alin.indices) for (b in alin.indices) {
            if ((a == 0 && b == 0) || (a == 0 && b == alin.lastIndex) || (a == alin.lastIndex && b == 0)) continue
            for (dy in -2..2) for (dx in -2..2) esFuncion[alin[b] + dy][alin[a] + dx] = true
        }

        var formato = 0
        val orden1 = listOf(8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8, 7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8)
        orden1.forEachIndexed { i, (x, y) -> if (qr.oscuro(x, y)) formato = formato or (1 shl i) }
        var formato2 = 0
        for (i in 0..7) if (qr.oscuro(n - 1 - i, 8)) formato2 = formato2 or (1 shl i)
        for (i in 8..14) if (qr.oscuro(8, n - 15 + i)) formato2 = formato2 or (1 shl i)
        assertEquals("las dos copias del formato deben coincidir", formato, formato2)
        val palabraFormato = formato xor 0x5412
        val nivel = if ((palabraFormato ushr 13) == 1) 0 else 1
        val mascara = (palabraFormato ushr 10) and 7
        var resto = palabraFormato ushr 10
        repeat(10) { resto = (resto shl 1) xor ((resto ushr 9) * 0x537) }
        assertEquals("el código del formato debe ser válido", palabraFormato and 0x3FF, resto and 0x3FF)

        fun mascaraEn(x: Int, y: Int) = when (mascara) {
            0 -> (x + y) % 2 == 0; 1 -> y % 2 == 0; 2 -> x % 3 == 0; 3 -> (x + y) % 3 == 0
            4 -> (x / 3 + y / 2) % 2 == 0; 5 -> x * y % 2 + x * y % 3 == 0
            6 -> (x * y % 2 + x * y % 3) % 2 == 0; else -> ((x + y) % 2 + x * y % 3) % 2 == 0
        }
        val bits = ArrayList<Boolean>()
        var x = n - 1
        var sube = true
        while (x > 0) {
            if (x == 6) x--
            val filas = if (sube) (n - 1 downTo 0) else (0 until n)
            for (y in filas) for (dx in 0..1) {
                val cx = x - dx
                if (!esFuncion[y][cx]) bits.add(qr.oscuro(cx, y) xor mascaraEn(cx, y))
            }
            sube = !sube
            x -= 2
        }
        val palabras = ByteArray(bits.size / 8) { i -> (0 until 8).fold(0) { a, j -> (a shl 1) or (if (bits[i * 8 + j]) 1 else 0) }.toByte() }

        val eccBloque = arrayOf(
            intArrayOf(7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28),
            intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26),
        )[nivel][v - 1]
        val bloques = arrayOf(
            intArrayOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8),
            intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16),
        )[nivel][v - 1]
        val totalDatos = palabras.size - eccBloque * bloques
        val largos = List(bloques) { totalDatos / bloques + if (it >= bloques - totalDatos % bloques) 1 else 0 }
        val partes = largos.map { ByteArray(it) }
        var leidas = 0
        for (i in 0 until largos.max()) for (b in 0 until bloques) if (i < largos[b]) partes[b][i] = palabras[leidas++]
        val datos = partes.reduce { a, b -> a + b }
        for (b in 0 until bloques) {
            val ecc = ByteArray(eccBloque) { i -> palabras[totalDatos + i * bloques + b] }
            assertArrayEquals("ECC del bloque $b", Qr.restoRs(partes[b], Qr.divisorRs(eccBloque)), ecc)
        }

        var pos = 0
        fun leerBits(k: Int): Int { var r = 0; repeat(k) { r = (r shl 1) or ((datos[pos / 8].toInt() ushr (7 - pos % 8)) and 1); pos++ }; return r }
        assertEquals("modo bytes", 4, leerBits(4))
        val largo = leerBits(if (v < 10) 8 else 16)
        return String(ByteArray(largo) { leerBits(8).toByte() }, Charsets.UTF_8)
    }
}
