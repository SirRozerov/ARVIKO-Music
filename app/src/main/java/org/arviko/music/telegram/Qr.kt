package org.arviko.music.telegram

/**
 * Generador de QR sin librerías: modo bytes, versiones 1 a 20, corrección L o M. Si no cabe devuelve null.
 */
class Qr private constructor(val version: Int, private val modulos: Array<BooleanArray>) {
    val tamano: Int get() = modulos.size
    fun oscuro(x: Int, y: Int): Boolean = modulos[y][x]

    companion object {
        private const val VERSION_MAX = 20
        // Índice 0 = L, 1 = M. Valores para las versiones 1 a 20.
        private val ECC_POR_BLOQUE = arrayOf(
            intArrayOf(7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28),
            intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26),
        )
        private val BLOQUES = arrayOf(
            intArrayOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8),
            intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16),
        )
        private val FORMATO_ECC = intArrayOf(1, 0)

        internal fun alineacion(v: Int): IntArray {
            if (v == 1) return intArrayOf()
            val n = v / 7 + 2
            val paso = (v * 4 + n * 2 + 1) / (n * 2 - 2) * 2
            return IntArray(n) { i -> if (i == 0) 6 else v * 4 + 10 - (n - 1 - i) * paso }
        }

        /** Con [denso] el dibujo lleva menos corrección y sale con cuadros más grandes: mejor para textos largos. */
        fun codificar(texto: String, denso: Boolean = false): Qr? {
            val datos = texto.toByteArray(Charsets.UTF_8)
            for (nivel in if (denso) intArrayOf(0) else intArrayOf(1, 0)) {
                for (v in 1..VERSION_MAX) {
                    if (capacidadDatos(v, nivel) * 8 >= 4 + bitsDeCuenta(v) + datos.size * 8) return construir(v, nivel, datos)
                }
            }
            return null
        }

        private fun bitsDeCuenta(v: Int) = if (v < 10) 8 else 16

        private fun codewordsTotales(v: Int): Int {
            var bits = (16 * v + 128) * v + 64
            if (v >= 2) { val n = v / 7 + 2; bits -= (25 * n - 10) * n - 55 }
            if (v >= 7) bits -= 36
            return bits / 8
        }

        private fun capacidadDatos(v: Int, nivel: Int) = codewordsTotales(v) - ECC_POR_BLOQUE[nivel][v - 1] * BLOQUES[nivel][v - 1]

        private fun construir(v: Int, nivel: Int, datos: ByteArray): Qr {
            val capacidad = capacidadDatos(v, nivel)
            val bits = ArrayList<Boolean>()
            fun poner(valor: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((valor ushr i) and 1 == 1) }
            poner(0b0100, 4)
            poner(datos.size, bitsDeCuenta(v))
            datos.forEach { poner(it.toInt() and 0xFF, 8) }
            poner(0, minOf(4, capacidad * 8 - bits.size))
            while (bits.size % 8 != 0) bits.add(false)
            val palabras = ArrayList<Int>()
            for (i in bits.indices step 8) { var b = 0; for (j in 0 until 8) b = (b shl 1) or (if (bits[i + j]) 1 else 0); palabras.add(b) }
            var relleno = 0xEC
            while (palabras.size < capacidad) { palabras.add(relleno); relleno = relleno xor (0xEC xor 0x11) }

            val todas = entrelazar(v, nivel, palabras.map { it.toByte() }.toByteArray())
            return Dibujo(v, nivel, todas).resultado()
        }

        private fun entrelazar(v: Int, nivel: Int, datos: ByteArray): ByteArray {
            val bloques = BLOQUES[nivel][v - 1]
            val ecc = ECC_POR_BLOQUE[nivel][v - 1]
            // Cuando no se reparte exacto, los últimos bloques llevan un byte de datos más.
            val corto = datos.size / bloques
            val cortos = bloques - datos.size % bloques
            val divisor = divisorRs(ecc)
            var desde = 0
            val partes = (0 until bloques).map { b -> val n = corto + (if (b < cortos) 0 else 1); datos.copyOfRange(desde, desde + n).also { desde += n } }
            val codigos = partes.map { restoRs(it, divisor) }
            val salida = ArrayList<Byte>()
            for (i in 0..corto) partes.forEach { if (i < it.size) salida.add(it[i]) }
            for (i in 0 until ecc) codigos.forEach { salida.add(it[i]) }
            return salida.toByteArray()
        }

        internal fun divisorRs(grado: Int): ByteArray {
            val r = ByteArray(grado)
            r[grado - 1] = 1
            var raiz = 1
            repeat(grado) {
                for (j in r.indices) {
                    r[j] = multiplicar(r[j].toInt() and 0xFF, raiz).toByte()
                    if (j + 1 < r.size) r[j] = (r[j].toInt() xor r[j + 1].toInt()).toByte()
                }
                raiz = multiplicar(raiz, 2)
            }
            return r
        }

        internal fun restoRs(datos: ByteArray, divisor: ByteArray): ByteArray {
            val r = ByteArray(divisor.size)
            for (b in datos) {
                val factor = (b.toInt() xor r[0].toInt()) and 0xFF
                System.arraycopy(r, 1, r, 0, r.size - 1)
                r[r.size - 1] = 0
                for (i in r.indices) r[i] = (r[i].toInt() xor multiplicar(divisor[i].toInt() and 0xFF, factor)).toByte()
            }
            return r
        }

        private fun multiplicar(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }
    }

    private class Dibujo(val v: Int, val nivel: Int, val palabras: ByteArray) {
        val n = v * 4 + 17
        val m = Array(n) { BooleanArray(n) }
        val fija = Array(n) { BooleanArray(n) }

        fun resultado(): Qr {
            patronesFijos()
            colocarDatos()
            var mejor = 0
            var mejorPuntos = Int.MAX_VALUE
            for (mascara in 0..7) {
                aplicarMascara(mascara)
                formato(mascara)
                val p = penalizacion()
                if (p < mejorPuntos) { mejorPuntos = p; mejor = mascara }
                aplicarMascara(mascara)
            }
            aplicarMascara(mejor)
            formato(mejor)
            return Qr(v, m)
        }

        fun poner(x: Int, y: Int, oscuro: Boolean) { m[y][x] = oscuro; fija[y][x] = true }

        fun patronesFijos() {
            for (i in 0 until n) { poner(6, i, i % 2 == 0); poner(i, 6, i % 2 == 0) }
            buscador(3, 3); buscador(n - 4, 3); buscador(3, n - 4)
            val pos = alineacion(v)
            for (i in pos.indices) for (j in pos.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == pos.lastIndex) || (i == pos.lastIndex && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) poner(pos[i] + dx, pos[j] + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
            }
            formato(0)
            if (v >= 7) numeroDeVersion()
        }

        fun numeroDeVersion() {
            var resto = v
            repeat(12) { resto = (resto shl 1) xor ((resto ushr 11) * 0x1F25) }
            val bits = (v shl 12) or resto
            for (i in 0..17) { val a = n - 11 + i % 3; val b = i / 3; val si = (bits ushr i) and 1 != 0; poner(a, b, si); poner(b, a, si) }
        }

        fun buscador(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val d = maxOf(Math.abs(dx), Math.abs(dy))
                val x = cx + dx; val y = cy + dy
                if (x in 0 until n && y in 0 until n) poner(x, y, d != 2 && d != 4)
            }
        }

        fun formato(mascara: Int) {
            val dato = (FORMATO_ECC[nivel] shl 3) or mascara
            var resto = dato
            repeat(10) { resto = (resto shl 1) xor ((resto ushr 9) * 0x537) }
            val bits = ((dato shl 10) or resto) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 != 0
            for (i in 0..5) poner(8, i, bit(i))
            poner(8, 7, bit(6)); poner(8, 8, bit(7)); poner(7, 8, bit(8))
            for (i in 9..14) poner(14 - i, 8, bit(i))
            for (i in 0..7) poner(n - 1 - i, 8, bit(i))
            for (i in 8..14) poner(8, n - 15 + i, bit(i))
            poner(8, n - 8, true)
        }

        fun colocarDatos() {
            var i = 0
            var derecha = n - 1
            while (derecha >= 1) {
                if (derecha == 6) derecha = 5
                for (vert in 0 until n) for (j in 0..1) {
                    val x = derecha - j
                    val arriba = ((derecha + 1) and 2) == 0
                    val y = if (arriba) n - 1 - vert else vert
                    if (!fija[y][x] && i < palabras.size * 8) {
                        m[y][x] = ((palabras[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) != 0
                        i++
                    }
                }
                derecha -= 2
            }
        }

        fun aplicarMascara(k: Int) {
            for (y in 0 until n) for (x in 0 until n) {
                val invertir = when (k) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invertir && !fija[y][x]) m[y][x] = !m[y][x]
            }
        }

        fun penalizacion(): Int {
            var p = 0
            for (eje in 0..1) for (a in 0 until n) {
                var racha = 1
                for (b in 1 until n) {
                    if (celda(eje, a, b) == celda(eje, a, b - 1)) { racha++; if (racha == 5) p += 3 else if (racha > 5) p++ } else racha = 1
                }
                for (b in 0..n - 11) {
                    if (patron(eje, a, b, PATRON_A) || patron(eje, a, b, PATRON_B)) p += 40
                }
            }
            for (y in 0 until n - 1) for (x in 0 until n - 1) {
                val c = m[y][x]
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) p += 3
            }
            val oscuros = m.sumOf { f -> f.count { it } }
            val k = Math.abs(oscuros * 20 - n * n * 10) / (n * n)
            return p + k * 10
        }

        fun celda(eje: Int, a: Int, b: Int) = if (eje == 0) m[a][b] else m[b][a]

        fun patron(eje: Int, a: Int, b: Int, p: BooleanArray) = p.indices.all { celda(eje, a, b + it) == p[it] }
    }
}

private val PATRON_A = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
private val PATRON_B = booleanArrayOf(false, false, false, false, true, false, true, true, true, false, true)
