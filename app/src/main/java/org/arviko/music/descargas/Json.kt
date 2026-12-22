package org.arviko.music.descargas

// Lector propio y pequeño: org.json de Android no funciona en las pruebas de la JVM y no queremos otra librería.
object Json {
    fun leer(texto: String): Any? = Lector(texto).run { val v = valor(); espacios(); if (i != s.length) error("Sobra texto en el JSON"); v }

    fun escribir(v: Any?): String = StringBuilder().also { escribir(v, it) }.toString()

    private fun escribir(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is String -> cadena(v, sb)
            is Boolean, is Int, is Long -> sb.append(v.toString())
            is Number -> sb.append(v.toDouble().toString())
            is Map<*, *> -> {
                sb.append('{')
                v.entries.forEachIndexed { n, (k, x) -> if (n > 0) sb.append(','); cadena(k.toString(), sb); sb.append(':'); escribir(x, sb) }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                v.forEachIndexed { n, x -> if (n > 0) sb.append(','); escribir(x, sb) }
                sb.append(']')
            }
            else -> cadena(v.toString(), sb)
        }
    }

    private fun cadena(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }

    private class Lector(val s: String) {
        var i = 0

        fun espacios() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun valor(): Any? {
            espacios()
            if (i >= s.length) error("JSON incompleto")
            return when (val c = s[i]) {
                '{' -> objeto()
                '[' -> lista()
                '"' -> texto()
                't' -> palabra("true", true)
                'f' -> palabra("false", false)
                'n' -> palabra("null", null)
                else -> if (c == '-' || c.isDigit()) numero() else error("JSON no válido")
            }
        }

        private fun palabra(p: String, v: Any?): Any? {
            if (!s.startsWith(p, i)) error("JSON no válido")
            i += p.length
            return v
        }

        private fun objeto(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++
            espacios()
            if (s.getOrNull(i) == '}') { i++; return m }
            while (true) {
                espacios()
                if (s.getOrNull(i) != '"') error("JSON no válido")
                val k = texto()
                espacios()
                if (s.getOrNull(i) != ':') error("JSON no válido")
                i++
                m[k] = valor()
                espacios()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    '}' -> { i++; return m }
                    else -> error("JSON no válido")
                }
            }
        }

        private fun lista(): List<Any?> {
            val l = ArrayList<Any?>()
            i++
            espacios()
            if (s.getOrNull(i) == ']') { i++; return l }
            while (true) {
                l += valor()
                espacios()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    ']' -> { i++; return l }
                    else -> error("JSON no válido")
                }
            }
        }

        private fun texto(): String {
            val sb = StringBuilder()
            i++
            while (true) {
                if (i >= s.length) error("JSON incompleto")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s.getOrNull(i++) ?: error("JSON incompleto")
                        when (e) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun numero(): Number {
            val ini = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(ini, i)
            return t.toLongOrNull() ?: t.toDoubleOrNull() ?: error("Número no válido")
        }
    }
}

fun Any?.campo(nombre: String): Any? = (this as? Map<*, *>)?.get(nombre)

/** Internet Archive a veces da una lista donde se espera un texto: se toma el primero. */
fun Any?.comoTexto(): String? = when (this) {
    null -> null
    is String -> this
    is List<*> -> firstOrNull()?.comoTexto()
    is Number, is Boolean -> toString()
    else -> null
}

fun Any?.comoLong(): Long? = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull() ?: toDoubleOrNull()?.toLong()
    else -> null
}

fun Any?.comoDouble(): Double? = when (this) {
    is Number -> toDouble()
    is String -> toDoubleOrNull()
    else -> null
}
