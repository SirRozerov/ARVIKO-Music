package org.arviko.music.ui

import org.arviko.music.data.Baile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal enum class Ojos { Abiertos, Arcos, Cerrados, Guino, Grandes, Concentrados, Preocupados, Duda, Sueno }
internal enum class Boca { Nada, Sonrisa, Abierta, O, Recta, Triste, Risa, Bostezo }

/**
 * Una postura de ARVIKO, medida en los cuadros de su dibujo (el cuerpo mide 14 de ancho y 12 de alto).
 * Se reutiliza en cada cuadro de la animación: crear una nueva cada vez daría trabajo de sobra a los teléfonos lentos.
 */
internal class Pose {
    @JvmField var x = 0f
    @JvmField var y = 0f
    /** Más de 1, alto y delgado; menos de 1, aplastado. */
    @JvmField var estira = 1f
    @JvmField var inclina = 0f
    /** Cuadros que sube cada mano. */
    @JvmField var izq = 0f
    @JvmField var der = 0f
    @JvmField var pasos = 0f
    @JvmField var miraX = 0f
    @JvmField var miraY = 0f
    @JvmField var luz = 0f
    @JvmField var audifonosY = 0f
    @JvmField var audifonosGiro = 0f
    @JvmField var abre = 1f
    @JvmField var ojos = Ojos.Abiertos
    @JvmField var boca = Boca.Nada
    /** La mano la dibuja la escena, porque sujeta algo. */
    @JvmField var sinIzq = false
    @JvmField var sinDer = false

    fun limpiar() {
        x = 0f; y = 0f; estira = 1f; inclina = 0f; izq = 0f; der = 0f; pasos = 0f; miraX = 0f; miraY = 0f; luz = 0f
        audifonosY = 0f; audifonosGiro = 0f; abre = 1f; ojos = Ojos.Abiertos; boca = Boca.Nada; sinIzq = false; sinDer = false
    }

    fun copiar(o: Pose) {
        x = o.x; y = o.y; estira = o.estira; inclina = o.inclina; izq = o.izq; der = o.der; pasos = o.pasos; miraX = o.miraX; miraY = o.miraY; luz = o.luz
        audifonosY = o.audifonosY; audifonosGiro = o.audifonosGiro; abre = o.abre; ojos = o.ojos; boca = o.boca; sinIzq = o.sinIzq; sinDer = o.sinDer
    }

    /** Se acerca a esta postura viniendo de [o]: con [k] en 0 es la otra, en 1 esta. Cara y manos cambian de una vez. */
    fun venirDe(o: Pose, k: Float) {
        x = mezcla(o.x, x, k); y = mezcla(o.y, y, k); estira = mezcla(o.estira, estira, k); inclina = mezcla(o.inclina, inclina, k)
        izq = mezcla(o.izq, izq, k); der = mezcla(o.der, der, k); miraX = mezcla(o.miraX, miraX, k); miraY = mezcla(o.miraY, miraY, k); luz = mezcla(o.luz, luz, k)
        audifonosY = mezcla(o.audifonosY, audifonosY, k); audifonosGiro = mezcla(o.audifonosGiro, audifonosGiro, k)
    }
}

private const val VUELTA = (PI * 2).toFloat()

/** De 0 a 1 mientras [t] va de [a] a [b]. */
internal fun rampa(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
internal fun suave(x: Float) = x * x * (3f - 2f * x)
internal fun tramo(t: Float, a: Float, b: Float) = suave(rampa(t, a, b))
/** Llega, se pasa un poco y vuelve. */
internal fun conRebote(x: Float): Float { val y = x - 1f; return 1f + 2.7f * y * y * y + 1.7f * y * y }
/** Sube y baja una vez entre [a] y [b]. */
internal fun lomo(t: Float, a: Float = 0f, b: Float = 1f) = sin(PI.toFloat() * rampa(t, a, b))
/** Vaivén de -1 a 1, [veces] por vuelta. */
internal fun vaiven(t: Float, veces: Float = 1f, desfase: Float = 0f) = sin(VUELTA * (veces * t + desfase))
internal fun mezcla(a: Float, b: Float, k: Float) = a + (b - a) * k
internal fun parte(x: Float): Float { val r = x % 1f; return if (r < 0) r + 1f else r }
/** De 1 a 0 después de cada uno de los [n] golpes de la vuelta. */
internal fun golpe(t: Float, n: Int) = exp(-parte(t * n) * 5f)

/** Altura de un salto con impulso y caída; negativo es hacia arriba. */
internal fun saltoY(t: Float, a: Float, b: Float, alto: Float): Float {
    val u = rampa(t, a, b)
    if (u < .22f || u >= .72f) return 0f
    val v = (u - .22f) / .5f
    return -4f * alto * v * (1f - v)
}

/** Lo que se aplasta y se estira en ese mismo salto. */
internal fun saltoEstira(t: Float, a: Float, b: Float): Float {
    val u = rampa(t, a, b)
    return when {
        u <= 0f || u >= 1f -> 1f
        u < .22f -> 1f - .2f * suave(u / .22f)
        u < .72f -> { val v = (u - .22f) / .5f; mezcla(.8f, 1f + .16f * abs(1f - 2f * v), rampa(v, 0f, .15f)) }
        else -> { val w = (u - .72f) / .28f; mezcla(1.16f, 1f - .22f * cos(w * 1.5f * PI.toFloat()) * (1f - w) * (1f - w), rampa(w, 0f, .15f)) }
    }
}

internal const val CONGAS_POR_VUELTA = 8

/** Con cuánta fuerza acaba de caer una mano en su tumbadora, de 0 a 1. */
internal fun golpeDeConga(q: Float, izquierda: Boolean): Float {
    val i = (parte(q) * CONGAS_POR_VUELTA).toInt()
    if (i == 1 || i == 4 || i == 7 || (i % 2 == 0) != izquierda) return 0f
    val b = parte(q * CONGAS_POR_VUELTA)
    return exp(-b * 4f) * (if (b < .02f) .6f else 1f)
}

internal fun sitioDeLupa(q: Float) = mezcla(17.5f, 24f, .5f - .5f * cos(VUELTA * q))
internal fun mordida(q: Float) = lomo(q, .4f, .72f)
internal fun palmada(q: Float) = suave(.5f - .5f * cos(VUELTA * 2f * q))
internal fun claquetaAbierta(q: Float) = if (q < .42f) 1f - .25f * lomo(q, 0f, .42f) else (1f - rampa(q, .42f, .5f)).let { it * it } + .14f * lomo(q, .5f, .66f)
internal fun interruptorEncendido(q: Float) = tramo(q, .42f, .52f)

/** Pone en [p] cómo está ARVIKO en el momento [q] de su escena, de 0 a 1. */
internal fun posar(mood: MascotMood, baile: Baile, q: Float, p: Pose) {
    p.limpiar()
    when (mood) {
        MascotMood.Dancing -> when (baile) {
            Baile.Normal -> bailar(q, p)
            Baile.Rap -> rapear(q, p)
            Baile.Reggaeton -> deLadoALado(q, p)
            Baile.Electronica -> saltarConLuces(q, p)
            Baile.Rock -> tocarGuitarra(q, p)
            Baile.Balada -> mecerse(q, p)
            Baile.Salsa -> tocarMaracas(q, p)
        }
        MascotMood.Singing -> {
            val b = parte(q * 4); val larga = q > .45f && q < .85f
            p.x = -2.5f; p.y = -.8f * lomo(b)
            p.estira = if (larga) 1.06f + .02f * vaiven(q, 10f) else .96f + .07f * lomo(b)
            p.inclina = if (larga) -7f * lomo(q, .45f, .85f) else 4f * vaiven(q, 2f)
            p.izq = if (larga) 6.2f * lomo(q, .42f, .88f) + 1f else 1.5f + vaiven(q, 2f)
            p.sinDer = true
            p.ojos = if (larga) Ojos.Cerrados else Ojos.Arcos
            p.boca = Boca.Abierta; p.abre = if (larga) 1f else .35f + .6f * lomo(b)
            p.luz = golpe(q, 4)
        }
        MascotMood.MicOut -> sacarMicrofono(q, p)
        MascotMood.MicAway -> sacarMicrofono(1f - q, p)
        MascotMood.Sleeping -> {
            p.x = -2.5f; p.y = .8f; p.estira = 1f + .055f * vaiven(q); p.inclina = -5f + 2f * vaiven(q, 1f, .15f)
            p.ojos = Ojos.Cerrados; p.boca = Boca.O; p.audifonosGiro = 6f; p.audifonosY = .4f
        }
        MascotMood.Loading -> {
            val b = parte(q * 4)
            p.x = -4.5f; p.y = -.5f * lomo(b); p.estira = .97f + .06f * lomo(b); p.inclina = 4f + 3f * vaiven(q, 2f)
            p.der = 1.4f + .5f * vaiven(q, 2f); p.pasos = q * 2; p.miraX = 1f; p.boca = if (q > .5f) Boca.Sonrisa else Boca.Nada; p.luz = golpe(q, 4)
        }
        MascotMood.Greeting -> {
            p.y = saltoY(q, .02f, .24f, 4.5f); p.estira = saltoEstira(q, .02f, .24f) * (1f + .02f * vaiven(q, 2f))
            p.inclina = 5f * lomo(q, .2f, .9f) + 1.5f * vaiven(q, 4f)
            val subida = 1f + 3f * lomo(q, .02f, .24f)
            p.der = if (q > .2f && q < .88f) mezcla(subida, 4.6f + 1.9f * vaiven(q, 6f), rampa(q, .2f, .26f) * (1f - rampa(q, .82f, .88f))) else subida
            p.izq = subida
            p.ojos = if (q > .5f && q < .68f) Ojos.Guino else Ojos.Arcos; p.boca = if (q < .5f) Boca.Abierta else Boca.Sonrisa
        }
        MascotMood.Headphones -> {
            val puestos = q > .3f; val b = parte(q * 6)
            p.audifonosY = -4.5f * (1f - conRebote(rampa(q, .08f, .3f)))
            p.estira = if (puestos) .94f + .08f * lomo(b) - .1f * lomo(q, .28f, .38f) else 1f + .04f * rampa(q, 0f, .2f)
            p.y = if (puestos) -.8f * lomo(b) else 0f
            p.inclina = if (puestos) 5f * vaiven(q, 3f) else 0f
            val alza = 5.5f * (1f - tramo(q, .28f, .4f))
            p.izq = alza + if (puestos) 1.8f + vaiven(q, 3f) else 0f; p.der = alza + if (puestos) 1.8f - vaiven(q, 3f) else 0f
            p.pasos = if (puestos) q * 3 else 0f; p.miraY = if (puestos) 0f else -1f
            p.ojos = if (puestos) Ojos.Arcos else Ojos.Abiertos; p.boca = if (puestos) Boca.Abierta else Boca.Nada
            p.luz = if (puestos) golpe(q, 6) else 0f
        }
        MascotMood.Clapping -> {
            val k = palmada(q)
            p.y = -.9f * k; p.estira = .96f + .07f * k; p.inclina = 4f * vaiven(q); p.pasos = q
            p.sinIzq = true; p.sinDer = true; p.ojos = Ojos.Arcos; p.boca = if (q < .5f) Boca.Sonrisa else Boca.Abierta; p.abre = .6f; p.luz = k * .6f
        }
        MascotMood.Searching -> {
            val k = (sitioDeLupa(q) - 20.7f) / 3.3f
            p.x = -3.4f + k * .8f; p.y = -.6f * abs(vaiven(q, 4f)); p.estira = 1f + .03f * vaiven(q, 8f); p.inclina = k * 7f
            p.der = 2.2f + k; p.pasos = q * 4; p.miraX = k * 1.3f; p.miraY = -.2f; p.boca = if (q > .42f && q < .62f) Boca.O else Boca.Nada
        }
        MascotMood.Scratching -> {
            p.x = -2f; p.inclina = -5f + 1.2f * vaiven(q, 4f); p.estira = 1f + .02f * vaiven(q, 2f)
            p.izq = .5f; p.sinDer = true; p.ojos = Ojos.Duda; p.boca = Boca.Recta
        }
        MascotMood.Yawning -> {
            val k = lomo(q, .2f, .78f)
            p.x = -2f; p.estira = 1f + .13f * k - .05f * lomo(q, .05f, .25f); p.inclina = -5f * k; p.y = 0f
            p.izq = 6f * k; p.der = 6f * k; p.ojos = if (k > .3f) Ojos.Cerrados else Ojos.Sueno
            p.boca = if (k > .15f) Boca.Bostezo else Boca.Nada; p.abre = k; p.audifonosGiro = -3f * k
        }
        MascotMood.Switch -> {
            val si = q > .47f
            p.x = -4.5f + 1.2f * lomo(q, .15f, .7f); p.inclina = 7f * lomo(q, .1f, .62f)
            p.y = saltoY(q, .55f, .95f, 3.5f); p.estira = saltoEstira(q, .55f, .95f)
            p.der = 1f + 2.2f * lomo(q, .12f, .75f); p.izq = if (si) 5f * lomo(q, .5f, 1f) else 0f
            p.miraX = if (si) 0f else 1.1f; p.ojos = if (si) Ojos.Arcos else Ojos.Abiertos; p.boca = if (si) Boca.Abierta else Boca.Nada
            p.luz = interruptorEncendido(q) * .9f
        }
        MascotMood.Wink -> {
            val k = tramo(q, .1f, .24f) * (1f - tramo(q, .72f, .86f))
            p.inclina = 8f * k; p.estira = 1f - .07f * lomo(q, .02f, .16f) + .04f * k; p.der = 1f + 4.2f * k; p.izq = 1f
            p.ojos = if (k > .5f) Ojos.Guino else Ojos.Abiertos; p.boca = Boca.Sonrisa
        }
        MascotMood.Laugh -> {
            val b = abs(vaiven(q, 2f))
            p.x = .7f * vaiven(q, 2f); p.y = -1.1f * b; p.estira = .92f + .12f * b; p.inclina = 5f * vaiven(q)
            p.izq = 3.6f + b; p.der = 3.6f + b; p.ojos = Ojos.Arcos; p.boca = Boca.Risa; p.abre = .6f + .4f * b
        }
        MascotMood.Jump -> {
            p.y = saltoY(q, 0f, 1f, 6f); p.estira = saltoEstira(q, 0f, 1f)
            val k = rampa(-p.y, 0f, 2.5f)
            p.izq = 1f + 5f * k; p.der = 1f + 5f * k; p.miraY = -k; p.boca = Boca.Sonrisa
        }
        MascotMood.Celebrate -> {
            val u = parte(q * 2)
            p.y = saltoY(u, 0f, 1f, 7f); p.estira = saltoEstira(u, 0f, 1f); p.inclina = (if (q < .5f) 10f else -10f) * vaiven(rampa(u, .2f, .75f), .5f)
            val k = 6.3f * rampa(-p.y, 0f, 2.5f) + 1f
            p.izq = k; p.der = k; p.ojos = Ojos.Arcos; p.boca = Boca.Abierta; p.luz = golpe(q, 2)
        }
        MascotMood.Sad -> {
            p.x = .5f * vaiven(q); p.y = .8f; p.estira = .95f + .025f * vaiven(q, 2f); p.inclina = -3f + 2f * vaiven(q)
            p.izq = -.8f; p.der = -.8f; p.ojos = Ojos.Preocupados; p.boca = Boca.Triste; p.audifonosGiro = 5f; p.audifonosY = .4f
        }
        MascotMood.Empty -> {
            val lado = (vaiven(q) * 1.8f).coerceIn(-1f, 1f)
            p.x = -4f + .5f * lado; p.miraX = 1.2f * lado; p.inclina = 3.5f * lado; p.estira = 1f + .025f * vaiven(q, 3f); p.pasos = q * 2; p.izq = .6f; p.der = .6f
        }
        MascotMood.Surprised -> {
            p.y = saltoY(q, 0f, .5f, 4.5f); p.estira = saltoEstira(q, 0f, .5f) * (1f + .02f * vaiven(q, 8f))
            val k = 1f - tramo(q, .8f, 1f) * .5f
            p.izq = 5.5f * k; p.der = 5.5f * k; p.ojos = Ojos.Grandes; p.boca = Boca.O
        }
        MascotMood.Popcorn -> {
            val k = mordida(q); val mastica = q > .56f && q < .92f
            p.x = -2.4f + .4f * k; p.y = if (mastica) -.4f * abs(vaiven(q, 6f)) else 0f; p.estira = 1f + (if (mastica) .035f * vaiven(q, 12f) else .02f * vaiven(q, 2f))
            p.inclina = 3f - 5f * k; p.izq = 1f; p.sinDer = true; p.miraX = 1f; p.miraY = -.2f
            p.ojos = if (k > .5f || mastica) Ojos.Arcos else Ojos.Abiertos
            p.boca = if (k > .35f) Boca.Abierta else if (mastica) Boca.O else Boca.Nada; p.abre = .5f + .5f * k
        }
        MascotMood.Clapper -> {
            val si = q > .46f
            p.x = -4f; p.y = saltoY(q, .42f, .9f, 2.5f); p.estira = saltoEstira(q, .42f, .9f); p.inclina = 4f * (1f - rampa(q, .4f, .5f))
            p.izq = if (si) 5f * lomo(q, .44f, 1f) else 0f; p.der = 2f; p.pasos = q * 2
            p.miraX = if (si) 0f else 1f; p.ojos = if (si) Ojos.Arcos else Ojos.Abiertos; p.boca = if (si) Boca.Sonrisa else Boca.Nada
        }
        MascotMood.Congas -> {
            val b = lomo(parte(q * 4))
            p.sinIzq = true; p.sinDer = true; p.y = -3.6f - .8f * b; p.estira = .97f + .06f * b; p.inclina = 6f * vaiven(q, 2f)
            p.ojos = if (q > .55f && q < .8f) Ojos.Cerrados else Ojos.Arcos; p.boca = Boca.Abierta; p.luz = golpe(q, 4); p.abre = .35f + .6f * p.luz
        }
        MascotMood.Dj -> {
            val b = lomo(parte(q * 8)); val saluda = q > .5f && q < .78f
            p.sinIzq = true; p.sinDer = !saluda; p.y = -3f - .7f * b; p.estira = .96f + .07f * b; p.inclina = 4f * vaiven(q, 2f)
            p.der = if (saluda) 6.4f * tramo(q, .5f, .56f) * (1f - tramo(q, .72f, .78f)) + 1.5f else 1.8f
            p.ojos = if (saluda) Ojos.Arcos else Ojos.Concentrados; p.boca = if (saluda) Boca.Abierta else Boca.Sonrisa; p.luz = golpe(q, 8)
        }
        MascotMood.Love -> {
            val u = parte(q * 2); val k = 6f * lomo(q, .05f, .95f)
            p.y = saltoY(u, 0f, 1f, 7f); p.estira = saltoEstira(u, 0f, 1f); p.inclina = 8f * vaiven(q)
            p.izq = k; p.der = k; p.ojos = Ojos.Arcos; p.boca = Boca.Abierta
        }
        MascotMood.Moonwalk -> {
            val anda = q < .72f; val giro = lomo(q, .72f, .96f)
            // Se inclina y suelta la mano poco a poco: de golpe se vería un tirón al empezar la vuelta y al girar.
            val echado = tramo(q, 0f, .07f) * (1f - tramo(q, .66f, .74f))
            p.x = mezcla(6.4f, -6.4f, suave(if (anda) q / .72f else 1f)) + if (anda) 0f else 12.8f * tramo(q, .72f, .96f)
            p.y = if (anda) 0f else -2.5f * giro; p.estira = 1f + .04f * vaiven(q, 8f)
            p.inclina = (8f + 3f * vaiven(q, 4f)) * echado - 10f * giro
            p.izq = 1f + .8f * vaiven(q, 4f) * echado + 4f * lomo(q, .74f, .98f); p.der = 1f + 4.8f * echado + 4f * lomo(q, .74f, .98f)
            p.pasos = q * 7; p.miraX = if (anda) 1.2f else 0f; p.ojos = if (anda) Ojos.Abiertos else Ojos.Arcos; p.boca = Boca.Sonrisa; p.luz = golpe(q, 8)
        }
    }
}

private fun rapear(q: Float, p: Pose) {
    val b = parte(q * 8); val s = vaiven(q, 2f)
    p.x = s * 1.8f; p.y = -.7f * lomo(b); p.estira = .95f + .08f * lomo(b); p.inclina = s * 8f; p.pasos = q * 4
    p.sinIzq = true; p.sinDer = true
    p.ojos = if (q > .6f && q < .78f) Ojos.Arcos else Ojos.Concentrados
    p.boca = Boca.Abierta; p.abre = .3f + .7f * abs(vaiven(q, 8f, .1f)); p.luz = golpe(q, 8)
}

/** El golpe del dembow, de 1 a 0: tres en cada compás. */
internal fun dembow(q: Float): Float {
    val b = parte(q * 4)
    return when { b >= .75f -> exp(-(b - .75f) * 9f); b >= .375f -> exp(-(b - .375f) * 9f); else -> exp(-b * 9f) }
}

private fun deLadoALado(q: Float, p: Pose) {
    val d = if (q < .5f) 1f else -1f; val h = dembow(q); val sube = 3.6f + 2.4f * abs(vaiven(q, 4f))
    p.x = d * mezcla(-3.2f, 3.2f, tramo(parte(q * 2), .05f, .95f))
    p.y = -1.1f * abs(vaiven(q, 4f)); p.estira = 1f - .09f * h; p.inclina = d * 3f + 4f * vaiven(q, 4f); p.pasos = q * 8
    p.izq = if (q < .5f) 1.8f else sube; p.der = if (q < .5f) sube else 1.8f
    p.boca = if (q > .4f && q < .6f) Boca.Abierta else Boca.Sonrisa; p.luz = h
}

private fun saltarConLuces(q: Float, p: Pose) {
    val u = parte(q * 4)
    p.y = saltoY(u, 0f, 1f, 5.5f); p.estira = saltoEstira(u, 0f, 1f); p.inclina = 4f * vaiven(q, 2f)
    p.sinIzq = true; p.sinDer = true; p.ojos = Ojos.Arcos; p.boca = Boca.Abierta; p.luz = golpe(q, 4)
}

private fun tocarGuitarra(q: Float, p: Pose) {
    val b = parte(q * 8); val solo = q > .55f && q < .9f
    p.x = -.6f; p.y = -.8f * lomo(b); p.estira = if (solo) 1.05f else .9f + .16f * lomo(b)
    p.inclina = if (solo) -13f * lomo(q, .55f, .9f) else 3f + 8f * exp(-b * 3f); p.pasos = q * 4
    p.sinIzq = true; p.sinDer = true; p.ojos = Ojos.Cerrados
    p.boca = if (solo) Boca.Abierta else if (q > .3f) Boca.Sonrisa else Boca.Recta; p.luz = golpe(q, 8)
}

private fun mecerse(q: Float, p: Pose) {
    val s = vaiven(q)
    p.x = s * 2f; p.y = -.3f * abs(s); p.estira = 1f + .03f * vaiven(q, 2f); p.inclina = s * 8f; p.izq = 1.6f + .5f * s
    p.sinDer = true; p.ojos = Ojos.Cerrados; p.boca = if (q > .3f && q < .7f) Boca.O else Boca.Sonrisa; p.luz = .25f + .25f * vaiven(q, 2f)
}

private fun tocarMaracas(q: Float, p: Pose) {
    val s = vaiven(q, 2f)
    p.x = s * 2.2f; p.y = -abs(vaiven(q, 4f)); p.estira = .96f + .06f * lomo(parte(q * 8)); p.inclina = -s * 6f; p.pasos = q * 4
    p.sinIzq = true; p.sinDer = true; p.ojos = if (q > .45f && q < .55f) Ojos.Guino else Ojos.Arcos
    p.boca = if (q % .5f > .3f) Boca.Abierta else Boca.Sonrisa; p.luz = golpe(q, 8)
}

internal fun posarEnLaTabla(q: Float, p: Pose) {
    p.limpiar()
    p.inclina = 6f * vaiven(q, 2f); p.estira = 1f + .04f * vaiven(q, 4f); p.izq = 4f + vaiven(q, 2f); p.der = 4f - vaiven(q, 2f)
    p.ojos = Ojos.Arcos; p.boca = Boca.Sonrisa
}

/** Los del coro del rap: se mueven con quien canta, sin quitarle el sitio. */
internal fun posarCorista(q: Float, p: Pose) {
    p.limpiar()
    val m = 1.5f + 4f * lomo(parte(q * 4), .1f, .9f)
    p.estira = .95f + .08f * lomo(parte(q * 8)); p.inclina = 5f * vaiven(q, 4f); p.izq = m; p.der = m; p.ojos = Ojos.Arcos; p.boca = Boca.Sonrisa
}

private fun bailar(q: Float, p: Pose) {
    val b = lomo(parte(q * 8))
    p.luz = golpe(q, 8)
    if (q < .5f) {
        val s = vaiven(q * 2, 2f)
        p.x = s * 3.4f; p.y = -1.8f * abs(vaiven(q, 4f)); p.estira = .92f + .13f * b; p.inclina = s * 9f
        p.izq = 1.5f + 3.5f * maxOf(0f, -s); p.der = 1.5f + 3.5f * maxOf(0f, s); p.pasos = q * 4
        p.ojos = if (q > .2f && q < .27f) Ojos.Guino else Ojos.Arcos; p.boca = Boca.Sonrisa
    } else if (q < .75f) {
        val v = vaiven((q - .5f) * 4, 2f)
        p.x = v * 1.5f; p.estira = .94f + .1f * b; p.inclina = -v * 5f; p.izq = 3.2f + 3f * v; p.der = 3.2f - 3f * v; p.pasos = q * 4
        p.miraX = v * 1.1f; p.boca = Boca.Abierta; p.abre = .4f + .5f * b
    } else {
        p.y = saltoY(q, .75f, .995f, 5.5f); p.estira = saltoEstira(q, .75f, .995f); p.inclina = 8f * vaiven(rampa(q, .78f, .96f))
        p.izq = 6f * lomo(q, .74f, 1f); p.der = p.izq; p.ojos = Ojos.Arcos; p.boca = Boca.Abierta
    }
}

private fun sacarMicrofono(q: Float, p: Pose) {
    p.x = -2.5f * tramo(q, 0f, .8f); p.inclina = 5f * lomo(q, .05f, .8f); p.estira = 1f - .08f * lomo(q, 0f, .35f) + .06f * lomo(q, .35f, 1f)
    p.izq = 1f + .5f * q; p.der = .5f; p.sinDer = q > .12f
    p.miraX = if (q < .8f) 1.1f else 0f; p.ojos = if (q < .8f) Ojos.Abiertos else Ojos.Arcos; p.boca = Boca.Sonrisa
}
