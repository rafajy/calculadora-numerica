package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.sqrt

internal const val RANGO = "el resultado excede el rango de los números representables"

/**
 * Matemática escalar de las funciones integradas. Todo en `Double` (IEEE-754); donde la fórmula
 * ingenua pierde cifras (asinh/acosh/atanh cerca de 0 o de 1) se usa una forma estable, y donde el
 * resultado debe ser un entero exacto (`log(8,2)`, `root(27,3)`, `nCr`) se garantiza.
 *
 * Los errores de dominio se señalan con [falla] en la posición [pos] del nodo.
 */
internal object Mat {
    private const val LN2 = 0.6931471805599453

    /** Garantiza un resultado finito (NaN e infinito son errores) y normaliza -0 a 0. */
    fun finito(r: Double, pos: Int): Double {
        if (r.isNaN()) falla(pos, "el resultado no está definido")
        if (r.isInfinite()) falla(pos, RANGO)
        return if (r == 0.0) 0.0 else r
    }

    /** Un número para un mensaje: sin «.0» si es entero y con coma decimal. */
    fun texto(x: Double): String = if (x == Math.rint(x) && abs(x) < 1e15) x.toLong().toString() else textoDouble(x).replace('.', ',')

    // ---------- hiperbólicas inversas ----------

    /** asinh(x) = sign(x)·ln(|x| + sqrt(x²+1)), en forma estable con log1p. */
    fun asinh(x: Double): Double {
        val a = abs(x)
        val r = if (a > 1e150) {
            ln(a) + LN2
        } else {
            ln1p(a + a * a / (1.0 + sqrt(1.0 + a * a)))
        }
        return if (x < 0) -r else r
    }

    /** acosh(x) = ln(x + sqrt(x²−1)) para x ≥ 1, con t = x−1 para no perder cifras cerca de 1. */
    fun acosh(x: Double): Double {
        if (x > 1e150) return ln(x) + LN2
        val t = x - 1.0
        return ln1p(t + sqrt(t * (t + 2.0)))
    }

    /** atanh(x) = ½·ln((1+x)/(1−x)) = ½·ln1p(2x/(1−x)), con signo por simetría. */
    fun atanh(x: Double): Double {
        val a = abs(x)
        val r = 0.5 * ln1p(2.0 * a / (1.0 - a))
        return if (x < 0) -r else r
    }

    // ---------- logaritmos y raíces ----------

    /** log₂(x): exacto para potencias de 2. */
    fun log2(x: Double): Double {
        val e = Math.getExponent(x)
        // e = -1023 marca a los subnormales; el menor exponente normal de un double es -1022
        if (e >= -1022 && Math.scalb(1.0, e) == x) return e.toDouble()
        return ln(x) / LN2
    }

    /** log_b(x), exacto cuando x es una potencia entera de b (`log(8,2)` = 3, no 2,9999999999999996). */
    fun logBase(x: Double, b: Double): Double {
        val q = ln(x) / ln(b)
        val r = Math.rint(q)
        if (abs(r) <= 1074.0 && abs(q - r) <= 16 * Math.ulp(q) && Math.pow(b, r) == x) return r
        return q
    }

    /** Raíz n-ésima de x ≥ 0 con n ≠ 0, exacta cuando el resultado es un entero. */
    fun raizPositiva(x: Double, n: Double, pos: Int): Double {
        if (n < 0) {
            if (x == 0.0) falla(pos, "división por cero (raíz de 0 con índice negativo)")
            return 1.0 / raizPositiva(x, -n, pos)
        }
        if (x == 0.0) return 0.0
        if (n == 1.0) return x
        if (n == 2.0) return sqrt(x)
        if (n == 3.0) return Math.cbrt(x)
        val r0 = Math.pow(x, 1.0 / n)
        if (n == floor(n) && n <= 1024.0) {
            val k = Math.rint(r0)
            if (k >= 1.0 && abs(r0 - k) <= 1e-9 * k) {
                var p = 1.0
                for (j in 0 until n.toInt()) p *= k
                if (p == x) return k
            }
        }
        return r0
    }

    /** root(x, n) real: con x < 0 solo vale si n es un entero impar. */
    fun raiz(x: Double, n: Double, pos: Int): Double {
        if (n == 0.0) falla(pos, "el índice de la raíz no puede ser 0")
        if (x < 0) {
            if (n != floor(n) || n % 2.0 == 0.0) {
                falla(pos, "la raíz de un número negativo con índice par o no entero no es real (aún no hay números complejos)")
            }
            return -raizPositiva(-x, n, pos)
        }
        return raizPositiva(x, n, pos)
    }

    /** x^y real: la base negativa con exponente no entero no es real; 0 con exponente negativo es una división por cero. */
    fun potencia(x: Double, y: Double, pos: Int): Double {
        if (x == 0.0 && y < 0.0) falla(pos, "división por cero (0 elevado a un exponente negativo)")
        val r = Math.pow(x, y)
        if (r.isNaN()) falla(pos, "el resultado no es real (base negativa con exponente no entero; aún no hay números complejos)")
        if (r.isInfinite()) falla(pos, RANGO)
        return if (r == 0.0) 0.0 else r
    }

    // ---------- redondeos y restos ----------

    /** round: al entero más cercano; los empates se van lejos del cero (2,5 → 3; −2,5 → −3). */
    fun redondear(x: Double): Double {
        val a = abs(x)
        val base = floor(a)
        val r = if (a - base >= 0.5) base + 1.0 else base
        return if (x < 0) -r else r
    }

    fun truncar(x: Double): Double = if (x < 0) Math.ceil(x) else floor(x)

    /** Resto con el signo del dividendo (como `%` en IEEE, exacto). */
    fun resto(a: Double, b: Double, pos: Int): Double {
        if (b == 0.0) falla(pos, "división por cero")
        return a % b
    }

    /** Módulo con el signo del divisor: mod(−7,3) = 2. */
    fun modulo(a: Double, b: Double, pos: Int): Double {
        val r = resto(a, b, pos)
        return if (r != 0.0 && (r < 0.0) != (b < 0.0)) r + b else r
    }

    // ---------- combinatoria exacta ----------

    private val FACTORIALES: DoubleArray by lazy {
        val t = DoubleArray(171)
        var f = BigInteger.ONE
        t[0] = 1.0
        for (k in 1..170) {
            f = f.multiply(BigInteger.valueOf(k.toLong()))
            t[k] = f.toDouble() // BigInteger.doubleValue redondea correctamente una sola vez
        }
        t
    }

    fun factorial(n: Double, pos: Int): Double {
        if (n < 0.0 || n != floor(n)) falla(pos, "el factorial requiere un entero no negativo")
        if (n > 170.0) falla(pos, RANGO)
        return FACTORIALES[n.toInt()]
    }

    private fun enterosParaCombinatoria(nombre: String, n: Double, k: Double, pos: Int) {
        if (n != floor(n) || k != floor(k) || k < 0.0 || k > n) falla(pos, "$nombre(n, k) necesita enteros con 0 ≤ k ≤ n")
        if (n > 9.007199254740992E15) falla(pos, RANGO)
    }

    private const val LIMITE_BITS = 1030

    /** C(n, k) exacto con BigInteger (c = c·(n−k+j)/j es siempre entero) y un solo redondeo a double. */
    fun combinaciones(n: Double, k: Double, pos: Int): Double = finito(combinacionesExactas(n, k, pos).toDouble(), pos)

    /** C(n, k) exacto (auditoría 2026-11-29, BUG-007: el valor entero completo para la etiqueta exacta). */
    fun combinacionesExactas(n: Double, k: Double, pos: Int): BigInteger {
        enterosParaCombinatoria("nCr", n, k, pos)
        val nl = n.toLong()
        val kk = minOf(k.toLong(), nl - k.toLong())
        var c = BigInteger.ONE
        for (j in 1..kk) {
            c = c.multiply(BigInteger.valueOf(nl - kk + j)).divide(BigInteger.valueOf(j))
            if (c.bitLength() > LIMITE_BITS) falla(pos, RANGO)
        }
        return c
    }

    /** P(n, k) = n·(n−1)·…·(n−k+1) exacto con BigInteger. */
    fun variaciones(n: Double, k: Double, pos: Int): Double = finito(variacionesExactas(n, k, pos).toDouble(), pos)

    /** P(n, k) exacto (auditoría 2026-11-29, BUG-007). */
    fun variacionesExactas(n: Double, k: Double, pos: Int): BigInteger {
        enterosParaCombinatoria("nPr", n, k, pos)
        val nl = n.toLong()
        var p = BigInteger.ONE
        for (j in 0 until k.toLong()) {
            p = p.multiply(BigInteger.valueOf(nl - j))
            if (p.bitLength() > LIMITE_BITS) falla(pos, RANGO)
        }
        return p
    }
}
