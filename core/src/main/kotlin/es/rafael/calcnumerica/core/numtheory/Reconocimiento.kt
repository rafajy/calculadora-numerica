package es.rafael.calcnumerica.core.numtheory

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Una forma cerrada candidata: [texto] (π²/6, √(2π)…), su [valor] en doble precisión, el [residuo] relativo |x − valor|/|x|, las [cifras] que
 * explica (−log₁₀ del residuo, hasta las que tiene x) y su [complejidad] en cifras (lo que «cuesta» escribirla: las de sus enteros y constantes).
 */
data class Candidato(val texto: String, val valor: Double, val residuo: Double, val cifras: Double, val complejidad: Double) {
    /** Cifras explicadas de sobra: lo que la forma explica más allá de lo que cuesta. */
    val margen: Double get() = cifras - complejidad
}

/** El número buscado y los candidatos aceptados, del mejor al peor. */
class ReconocimientoNumero internal constructor(val x: Double, val cifrasDisponibles: Double, val candidatos: List<Candidato>) : ConSalidas {
    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("x", Valor.Escalar(x)),
        if (candidatos.isEmpty()) null else Salida(
            "candidatos", Valor.Tabla(listOf("valor", "residuo", "cifras", "complejidad"), candidatos.map { doubleArrayOf(it.valor, it.residuo, it.cifras, it.complejidad) }),
        ),
    )
}

/**
 * **Reconocimiento de constantes** (fase 25D, PM08; Borwein y Bailey, *Mathematics by Experiment*, cap. 6; Ferguson, Bailey y Arno, «Analysis of
 * PSLQ, an integer relation finding algorithm», Math. Comp. 68, 1999): ¿es x una forma cerrada sencilla?
 * - racionales p/q por fracciones continuas, y q·c, q/c (c = π, π², π³, π⁴, e, e², γ, ζ(3)), √(q), √(qπ), √(qe), ln q;
 * - relaciones enteras a₀x + a₁ + a₂c = 0 con c = π, √2, √3, √5, e, ln 2, π² por **PSLQ** en doble precisión.
 * Cada forma se juzga por sus cifras explicadas D frente a su complejidad C (cifras de sus enteros más un coste por constante): se acepta si
 * D − C ≥ mín(8, D_máx/2). Con 15,6 cifras de un double, una coincidencia casual con 8 cifras de sobra tiene probabilidad ~10⁻⁸ por forma
 * probada (Gauss-Kuzmin): por eso 1000 números aleatorios no dan ningún falso positivo. Una coincidencia es siempre una **conjetura**.
 */
object Reconocimiento {
    private const val EPS = 2.220446049250313e-16
    /** Las cifras de un double: −log₁₀ ε. */
    val CIFRAS_DOUBLE: Double = -log10(EPS)
    private const val Q_MAX = 1_000_000L
    private const val P_MAX = 10_000_000_000L
    private const val MAX_CANDIDATOS = 5

    private val GAMMA = 0.5772156649015329
    private val ZETA3 = 1.2020569031595942

    /** Una constante para las formas q·c y q/c: su texto, su valor y su coste en cifras. */
    private class Constante(val texto: String, val valor: Double, val coste: Double, val divisible: Boolean)

    private val CONSTANTES = listOf(
        Constante("π", PI, 1.0, true), Constante("π²", PI * PI, 1.3, true), Constante("π³", PI * PI * PI, 1.5, false), Constante("π^4", PI * PI * PI * PI, 1.6, false),
        Constante("e", E, 1.0, true), Constante("e²", E * E, 1.3, false), Constante("γ", GAMMA, 1.5, false), Constante("ζ(3)", ZETA3, 1.5, false),
    )

    /** Las constantes de las relaciones de PSLQ a₀x + a₁ + a₂c = 0. */
    private val BASE_PSLQ = listOf("π" to PI, "√2" to sqrt(2.0), "√3" to sqrt(3.0), "√5" to sqrt(5.0), "e" to E, "ln 2" to ln(2.0), "π²" to PI * PI)

    /**
     * Las formas cerradas candidatas para [x]; [cifras] = las cifras significativas fiables de x (15,65 para un double completo; menos si se
     * escribió redondeado).
     */
    fun reconocer(x: Double, cifras: Double = CIFRAS_DOUBLE): Resultado<ReconocimientoNumero> {
        if (!x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "debe ser un número finito"))
        if (!(cifras > 0) || cifras > CIFRAS_DOUBLE + 1e-9) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cifras", "entre 0 y ${"%.2f".formatearRaiz(CIFRAS_DOUBLE)}"))
        if (x == 0.0) {
            val c = Candidato("0", 0.0, 0.0, cifras, 0.0)
            return Resultado.exito(ReconocimientoNumero(x, cifras, listOf(c)), CriterioParada.PasosFijos(1L), MetodoId.RECONOCER_CONSTANTE, avisos = listOf(conjetura(c)))
        }
        val y = abs(x)
        val signo = if (x < 0) "−" else ""
        val margen = min(8.0, cifras / 2)
        val todos = ArrayList<Candidato>()
        var probadas = 0L
        // el texto se escribe solo si la forma se acepta (escribir una raíz factoriza su radicando)
        fun probar(valor: Double, complejidad: Double, texto: () -> String) {
            probadas++
            if (!valor.isFinite() || valor <= 0) return
            val r = abs(valor - y) / y
            val d = min(cifras, if (r == 0.0) cifras else -log10(r))
            if (d - complejidad < margen) return
            todos.add(Candidato(signo + texto(), if (x < 0) -valor else valor, r, d, complejidad))
        }
        // racionales y q·c, q/c
        for ((p, q) in convergentes(y)) probar(p.toDouble() / q, cifrasDe(p, q)) { fraccion(p, q) }
        for (c in CONSTANTES) {
            for ((p, q) in convergentes(y / c.valor)) probar(p.toDouble() / q * c.valor, cifrasDe(p, q) + c.coste) { conConstante(p, q, c.texto) }
            if (c.divisible) for ((p, q) in convergentes(y * c.valor)) probar(p.toDouble() / q / c.valor, cifrasDe(p, q) + c.coste + 0.3) { entreConstante(p, q, c.texto) }
        }
        // raíces: y² = q, q·π, q·e
        for ((nombre, c, coste) in listOf(Triple("", 1.0, 0.5), Triple("π", PI, 1.5), Triple("e", E, 1.5))) {
            for ((p, q) in convergentes(y * y / c)) probar(sqrt(p.toDouble() / q * c), cifrasDe(p, q) + coste) { raiz(p, q, nombre) }
        }
        // logaritmos: e^y = q
        if (y < 700) for ((p, q) in convergentes(exp(y))) if (p != q) probar(ln(p.toDouble() / q), cifrasDe(p, q) + 0.7) { if (q == 1L) "ln $p" else "ln($p/$q)" }
        // relaciones enteras por PSLQ
        for ((nombre, c) in BASE_PSLQ) {
            val a = pslq(doubleArrayOf(y, 1.0, c)) ?: continue
            if (a[0] == 0L || a.any { abs(it) > 100_000 }) continue
            val s = if (a[0] < 0) -1 else 1
            val a0 = s * a[0]; val a1 = -s * a[1]; val a2 = -s * a[2] // y = (a1 + a2·c)/a0
            if (a2 == 0L) continue
            val valor = (a1 + a2 * c) / a0
            probar(valor, a.sumOf { log10(1.0 + abs(it)) } + 1.0) { relacion(a1, a2, a0, nombre) }
        }
        val aceptados = todos.filter { it.margen >= margen }
            .groupBy { it.texto }.map { (_, v) -> v.maxBy { it.margen } }
            .sortedWith(compareByDescending<Candidato> { it.margen }.thenBy { it.complejidad })
            .take(MAX_CANDIDATOS)
        val avisos = if (aceptados.isEmpty()) {
            listOf(Aviso(CodigoAviso.GENERAL, "ninguna forma sencilla: ninguna de las formas probadas explica al menos ${"%.1f".formatearRaiz(margen).replace('.', ',')} cifras más de las que cuesta escribirla"))
        } else listOf(conjetura(aceptados.first()))
        return Resultado.exito(ReconocimientoNumero(x, cifras, aceptados), CriterioParada.PasosFijos(probadas), MetodoId.RECONOCER_CONSTANTE, avisos = avisos)
    }

    private fun conjetura(c: Candidato) = Aviso(
        CodigoAviso.GENERAL,
        "conjetura: «${c.texto}» coincide en ${"%.1f".formatearRaiz(c.cifras).replace('.', ',')} cifras con una forma de complejidad " +
            "${"%.1f".formatearRaiz(c.complejidad).replace('.', ',')}; es muy probable, pero no es una demostración",
    )

    /** Las cifras de los enteros de una fracción (log₁₀ |p| + log₁₀ q, con 1 → 0). */
    private fun cifrasDe(p: Long, q: Long) = log10(max(1.0, abs(p).toDouble())) + log10(q.toDouble())

    /** Los convergentes p/q de la fracción continua de t > 0 con q ≤ Q_MAX y p ≤ P_MAX. */
    internal fun convergentes(t: Double): List<Pair<Long, Long>> {
        if (!t.isFinite() || t <= 0 || t > P_MAX) return emptyList()
        val r = ArrayList<Pair<Long, Long>>()
        var p0 = 0L; var q0 = 1L; var p1 = 1L; var q1 = 0L
        var resto = t
        for (k in 0 until 40) {
            val a = floor(resto)
            if (a > P_MAX) break
            val ai = a.toLong()
            val p2 = ai * p1 + p0; val q2 = ai * q1 + q0
            if (q2 > Q_MAX || p2 > P_MAX || p2 < 0 || q2 < 0) break
            if (p2 > 0) r.add(p2 to q2)
            p0 = p1; q0 = q1; p1 = p2; q1 = q2
            val f = resto - a
            if (f < 1e-300) break
            resto = 1 / f
        }
        return r
    }

    private fun fraccion(p: Long, q: Long) = if (q == 1L) "$p" else "$p/$q"

    private fun conConstante(p: Long, q: Long, c: String) = when {
        p == 1L && q == 1L -> c
        q == 1L -> "$p$c"
        p == 1L -> "$c/$q"
        else -> "$p$c/$q"
    }

    private fun entreConstante(p: Long, q: Long, c: String) = when {
        q == 1L -> "$p/$c"
        else -> "$p/($q$c)"
    }

    private fun mcd(a: Long, b: Long): Long { var x = abs(a); var y = abs(b); while (y != 0L) { val t = x % y; x = y; y = t }; return x }

    /** √(p/q·c) racionalizada: a√b/q con b libre de cuadrados (o √(p/q) si no gana nada). */
    private fun raiz(p: Long, q: Long, c: String): String {
        if (c.isNotEmpty()) return when {
            q == 1L && p == 1L -> "√$c"
            q == 1L -> "√($p$c)"
            else -> "√($p$c/$q)"
        }
        // √(p/q) = √(pq)/q; pq = a²·b
        val n = p * q
        var a = 1L; var b = n
        var k = 2L
        while (k * k <= b) { while (b % (k * k) == 0L) { b /= k * k; a *= k }; k++ }
        val g = mcd(a, q)
        val num = a / g; val den = q / g
        return when {
            den == 1L && num == 1L -> "√$b"
            den == 1L -> "$num√$b"
            num == 1L && q != 1L && a == 1L -> "√($p/$q)"
            num == 1L -> "√$b/$den"
            else -> "$num√$b/$den"
        }
    }

    /** (a1 + a2·c)/a0 legible: «(1 + √5)/2» si las dos partes comparten denominador, «1 + π/2» si no. */
    private fun relacion(a1: Long, a2: Long, a0: Long, c: String): String {
        val g1 = mcd(a1, a0).coerceAtLeast(1); val g2 = mcd(a2, a0)
        val n1 = a1 / g1; val d1 = a0 / g1
        val n2 = a2 / g2; val d2 = a0 / g2
        fun termino(n: Long, d: Long): String {
            val m = abs(n)
            val base = if (m == 1L) c else "$m$c"
            return if (d == 1L) base else "$base/$d"
        }
        if (a1 == 0L) return (if (n2 < 0) "−" else "") + termino(n2, d2)
        val g = mcd(mcd(a1, a2), a0)
        val b1 = a1 / g; val b2 = a2 / g; val b0 = a0 / g
        if (d1 == d2 && b0 > 1) {
            val segundo = (if (abs(b2) == 1L) c else "${abs(b2)}$c")
            return "($b1 ${if (b2 < 0) "−" else "+"} $segundo)/$b0"
        }
        val primero = if (d1 == 1L) "$n1" else "$n1/$d1"
        return "$primero ${if (n2 < 0) "−" else "+"} ${termino(abs(n2), d2)}"
    }

    /**
     * **PSLQ** (Ferguson, Bailey y Arno, 1999) en doble precisión: un vector entero a ≠ 0 con a·x ≈ 0, o null si no encuentra uno con
     * coeficientes razonables. Con n = 3 y doubles, halla relaciones con coeficientes de hasta ~10⁵.
     */
    internal fun pslq(x: DoubleArray, maxIter: Int = 500): LongArray? {
        val n = x.size
        val gamma = sqrt(4.0 / 3)
        val norma = sqrt(x.sumOf { it * it })
        if (norma == 0.0) return null
        val y = DoubleArray(n) { x[it] / norma }
        val s = DoubleArray(n) { k -> sqrt((k until n).sumOf { y[it] * y[it] }) }
        val h = Array(n) { DoubleArray(n - 1) }
        for (i in 0 until n) for (j in 0 until n - 1) {
            h[i][j] = when {
                i < j -> 0.0
                i == j -> if (s[j] == 0.0) 0.0 else s[j + 1] / s[j]
                else -> if (s[j] == 0.0 || s[j + 1] == 0.0) 0.0 else -y[i] * y[j] / (s[j] * s[j + 1])
            }
        }
        val a = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        val b = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        fun reducir(i: Int, j: Int) {
            if (h[j][j] == 0.0) return
            val t = (h[i][j] / h[j][j]).roundToLong().toDouble()
            if (t == 0.0) return
            y[j] += t * y[i]
            for (k in 0..j) h[i][k] -= t * h[j][k]
            for (k in 0 until n) { a[i][k] -= t * a[j][k]; b[k][j] += t * b[k][i] }
        }
        for (i in 1 until n) for (j in i - 1 downTo 0) reducir(i, j)
        val ymax = y.maxOf { abs(it) }
        for (iter in 0 until maxIter) {
            // relación hallada: la columna de B del y más pequeño
            val jmin = y.indices.minBy { abs(y[it]) }
            if (abs(y[jmin]) < 1e-14 * ymax) {
                val rel = LongArray(n) { b[it][jmin].roundToLong() }
                if (rel.all { it == 0L }) return null
                return rel
            }
            if (b.any { fila -> fila.any { abs(it) > 1e7 } }) return null
            var m = 0
            var mejor = -1.0
            for (i in 0 until n - 1) { val v = Math.pow(gamma, (i + 1).toDouble()) * abs(h[i][i]); if (v > mejor) { mejor = v; m = i } }
            // intercambio de m y m + 1
            run { val t = y[m]; y[m] = y[m + 1]; y[m + 1] = t }
            run { val t = a[m]; a[m] = a[m + 1]; a[m + 1] = t }
            run { val t = h[m]; h[m] = h[m + 1]; h[m + 1] = t }
            for (k in 0 until n) { val t = b[k][m]; b[k][m] = b[k][m + 1]; b[k][m + 1] = t }
            if (m < n - 2) {
                val t0 = sqrt(h[m][m] * h[m][m] + h[m][m + 1] * h[m][m + 1])
                if (t0 == 0.0) return null
                val t1 = h[m][m] / t0; val t2 = h[m][m + 1] / t0
                for (i in m until n) {
                    val t3 = h[i][m]; val t4 = h[i][m + 1]
                    h[i][m] = t1 * t3 + t2 * t4
                    h[i][m + 1] = -t2 * t3 + t1 * t4
                }
            }
            for (i in m + 1 until n) for (j in min(i - 1, m + 1) downTo 0) reducir(i, j)
        }
        return null
    }
}
