package org.arviko.music.data

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.LocalDate

/** Letras y números sin los que se confunden al copiarlos a mano: faltan el 0, la O, el 1 y la I. */
private const val SIGNOS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
/** El primer byte junta la versión del formato, que es la 1, con el tipo de regalo. */
private const val PARA_UNA_PERSONA = 0x11
private const val PARA_TODOS = 0x12
private const val BYTES_DE_DATOS = 16
private const val BYTES_DE_FIRMA = 64
private const val SIGNOS_DE_REGALO = (BYTES_DE_DATOS + BYTES_DE_FIRMA) * 8 / 5
const val MAX_MONEDAS_DE_REGALO = 10_000
const val MAX_MONEDAS_PARA_TODOS = 2_000
const val MAX_DIAS_PARA_TODOS = 60

/** El número al azar con el que se piden regalos. No sale de nada del teléfono, y el último signo comprueba los demás. */
object NumeroPropio {
    private const val LARGO = 8

    fun nuevo(azar: SecureRandom = SecureRandom()): String {
        val v = List(LARGO - 1) { azar.nextInt(SIGNOS.length) }
        return (v + control(v)).joinToString("") { "${SIGNOS[it]}" }
    }

    fun estaBien(n: String): Boolean {
        val v = n.map(SIGNOS::indexOf)
        return v.size == LARGO && v.none { it < 0 } && control(v.dropLast(1)) == v.last()
    }

    fun bonito(n: String) = if (n.length == LARGO) n.take(4) + "-" + n.drop(4) else n

    // Cada lugar pesa distinto, así se nota tanto un signo cambiado como dos seguidos al revés.
    private fun control(v: List<Int>) = doble(v.fold(0) { c, x -> doble(c) xor x })
    private fun doble(c: Int) = (c shl 1) xor (if (c and 16 != 0) 0x25 else 0)
}

sealed interface Canje {
    data class Hecho(val monedas: Int) : Canje
    data object Usado : Canje
    data object OtroNumero : Canje
    data class Vencido(val ultimoDia: LocalDate) : Canje
    data object FechaMala : Canje
    data object Incompleto : Canje
    data object NoVale : Canje
    data object SinGuardar : Canje
}

/** [numero] es null en los regalos para todos, que solo valen de [desde] a [hasta], los dos incluidos. */
internal class Regalo(val numero: String?, val monedas: Int, val id: String, val desde: LocalDate = LocalDate.MIN, val hasta: LocalDate = LocalDate.MAX)

/** Los códigos se crean y se firman fuera de la app. Aquí solo está la llave pública, que sirve para comprobarlos y no para hacerlos. */
internal object Regalos {
    val LLAVE: PublicKey by lazy { llave("MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEuriOMcftUhRncxwuzo62B+phpaE3vhpNGnEyue/q3Iv527zNz9das7hI4IuLu71t7uZ0C8rRvXyHsKiKHgTGfg==") }

    fun llave(texto: String): PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(texto, Base64.DEFAULT)))

    private val PRINCIPIO = Regex("ARVIKO\\s*[-\u2010-\u2015]", RegexOption.IGNORE_CASE)

    /** Los signos del primer código entero que haya en lo pegado, con el mensaje alrededor o partido en renglones; null si no hay ninguno entero. */
    fun buscar(texto: String): String? = PRINCIPIO.findAll(texto).firstNotNullOfOrNull { p ->
        val r = StringBuilder()
        for (i in p.range.last + 1 until texto.length) {
            val c = texto[i]
            if (c in SIGNOS) r.append(c) else if (!seSalta(c)) break
            if (r.length == SIGNOS_DE_REGALO) return@firstNotNullOfOrNull r.toString()
        }
        null
    }

    // WhatsApp y algunos teclados meten marcas que no se ven o asteriscos de negrita.
    private fun seSalta(c: Char) = c.isWhitespace() || c == '\u00A0' || c == '*' || c == '-' || Character.getType(c) == Character.FORMAT.toInt()

    /** Null si la firma no es de ARVIKO o lo de dentro no se entiende. */
    fun abrir(signos: String, llave: PublicKey = LLAVE): Regalo? {
        val todo = aBytes(signos)
        val datos = todo.copyOf(BYTES_DE_DATOS)
        val firmado = runCatching {
            Signature.getInstance("SHA256withECDSA").run { initVerify(llave); update(datos); verify(enDer(todo.copyOfRange(BYTES_DE_DATOS, todo.size))) }
        }.getOrDefault(false)
        if (!firmado) return null
        fun dos(i: Int) = (datos[i].toInt() and 255 shl 8) or (datos[i + 1].toInt() and 255)
        val monedas = dos(6)
        val id = datos.drop(8).joinToString("") { "%02x".format(it) }
        return when (datos[0].toInt()) {
            PARA_UNA_PERSONA -> Regalo(aSignos(datos.copyOfRange(1, 6)), monedas, id).takeIf { monedas in 1..MAX_MONEDAS_DE_REGALO }
            PARA_TODOS -> Regalo(null, monedas, id, LocalDate.ofEpochDay(dos(1).toLong()), LocalDate.ofEpochDay(dos(3).toLong()))
                .takeIf { monedas in 1..MAX_MONEDAS_PARA_TODOS && dos(3) - dos(1) in 0..MAX_DIAS_PARA_TODOS }
            else -> null
        }
    }

    fun aSignos(b: ByteArray): String {
        val n = BigInteger(1, b)
        return (b.size * 8 / 5 - 1 downTo 0).joinToString("") { "${SIGNOS[n.shiftRight(5 * it).toInt() and 31]}" }
    }

    private fun aBytes(s: String): ByteArray {
        val n = s.fold(BigInteger.ZERO) { n, c -> n.shiftLeft(5).or(BigInteger.valueOf(SIGNOS.indexOf(c).toLong())) }.toByteArray()
        return ByteArray(s.length * 5 / 8).also { r -> for (i in 1..minOf(r.size, n.size)) r[r.size - i] = n[n.size - i] }
    }

    // Java quiere la firma en DER; en el código va sin envoltorio porque así ocupa siempre lo mismo.
    private fun enDer(f: ByteArray): ByteArray {
        fun entero(b: ByteArray) = BigInteger(1, b).toByteArray().let { byteArrayOf(2, it.size.toByte()) + it }
        val dos = entero(f.copyOf(32)) + entero(f.copyOfRange(32, 64))
        return byteArrayOf(0x30, dos.size.toByte()) + dos
    }
}
