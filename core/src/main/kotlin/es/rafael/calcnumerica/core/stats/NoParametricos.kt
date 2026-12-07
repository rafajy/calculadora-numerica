package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Un contraste de rangos: el [estadistico] (U de Mann–Whitney, W⁺ de Wilcoxon o H de Kruskal–Wallis), su p bilateral, si es la EXACTA de la
 * permutación ([exacta]) o la aproximada, z (aproximación normal) o los grados de libertad (χ²), y el número de datos usados.
 */
class ContrasteRangos internal constructor(
    val nombre: String,
    val estadistico: Double,
    val p: Double,
    val exacta: Boolean,
    val z: Double?,
    val gradosLibertad: Int?,
    val n: Int,
) : ConSalidas {
    override fun salidas() = listOfNotNull(
        Salida("valor p", Valor.Escalar(p)),
        Salida(nombre, Valor.Escalar(estadistico)),
        z?.let { Salida("z", Valor.Escalar(it)) },
        gradosLibertad?.let { Salida("grados de libertad", Valor.Escalar(it.toDouble())) },
    )

    override fun toString() = "ContrasteRangos($nombre=$estadistico, p=$p, exacta=$exacta)"
}

/**
 * Contrastes de rangos (fase 21K; Hollander y Wolfe, *Nonparametric Statistical Methods*, 3.ª ed., 2014, §3.1, §4.1 y §6.1):
 * - **Mann–Whitney** (dos muestras independientes): U = R₁ − n₁(n₁ + 1)/2.
 * - **Wilcoxon de rangos con signo** (una muestra frente a μ₀, o dos pareadas): W⁺ = suma de los rangos de |d| con d > 0; los d = 0 se quitan.
 * - **Kruskal–Wallis** (k muestras): H corregida por empates, p por la χ² con k − 1 grados de libertad (Kruskal y Wallis, 1952; así lo hacen
 *   Conover, §5.2, y R).
 *
 * Sin empates y con muestras de hasta [MAX_EXACTA] datos, la p de Mann–Whitney y la de Wilcoxon son las EXACTAS, contando con enteros cómo se
 * reparten los rangos (recurrencias de Mann y Whitney, 1947, y de la suma de subconjuntos). Si no, la normal con la varianza corregida por empates
 * y la corrección de continuidad ½. La p es bilateral: mín(1, 2·mín(P(T ≤ t), P(T ≥ t))).
 */
object NoParametricos {
    const val MAX_EXACTA = 20

    fun mannWhitney(x: DoubleArray, y: DoubleArray, ctx: ContextoCalculo): Resultado<ContrasteRangos> {
        validar(x, "primera muestra", 1)?.let { return Resultado.fallo(it) }
        validar(y, "segunda muestra", 1)?.let { return Resultado.fallo(it) }
        val n1 = x.size
        val n2 = y.size
        if (n1 + n2 < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 3 datos entre las dos muestras"))
        ctx.punto()
        val todos = x + y
        val r = Correlacion.rangos(todos)
        var r1 = 0.0
        for (i in 0 until n1) r1 += r[i]
        val u = r1 - n1 * (n1 + 1) / 2.0
        val emp = empates(todos)
        val avisos = ArrayList<Aviso>()
        if (emp.isEmpty() && n1 <= MAX_EXACTA && n2 <= MAX_EXACTA) {
            val cuentas = distribucionU(n1, n2)
            val total = cuentas.sum().toDouble()
            val k = Math.round(u).toInt()
            val menor = (0..k).sumOf { cuentas[it] }.toDouble()
            val mayor = (k until cuentas.size).sumOf { cuentas[it] }.toDouble()
            val p = minOf(1.0, 2 * minOf(menor, mayor) / total)
            return Resultado.exito(ContrasteRangos("U", u, p, true, null, null, n1 + n2), CriterioParada.MetodoDirecto, MetodoId.ESTAD_MANN_WHITNEY)
        }
        val n = n1 + n2
        val corr = emp.sumOf { t -> t.toDouble() * t * t - t } / (n.toDouble() * (n - 1))
        val varU = n1.toDouble() * n2 / 12 * ((n + 1) - corr)
        if (!(varU > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todos los datos son iguales: los rangos no distinguen las muestras"))
        val (z, p) = normalConContinuidad(u - n1.toDouble() * n2 / 2, varU)
        avisos.add(Aviso(CodigoAviso.GENERAL, (if (emp.isNotEmpty()) "Hay empates" else "Alguna muestra tiene más de $MAX_EXACTA datos") + ": la p es la de la aproximación normal (con la corrección por empates y la de continuidad), no la exacta."))
        return Resultado.exito(ContrasteRangos("U", u, p, false, z, null, n), CriterioParada.MetodoDirecto, MetodoId.ESTAD_MANN_WHITNEY, avisos = avisos)
    }

    /** Wilcoxon de rangos con signo de d = x − y (pareadas, [y] no nulo) o d = x − μ₀. */
    fun wilcoxon(x: DoubleArray, y: DoubleArray?, mu0: Double, ctx: ContextoCalculo): Resultado<ContrasteRangos> {
        validar(x, "datos", 1)?.let { return Resultado.fallo(it) }
        if (y != null && y.size != x.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("segunda muestra", "en un contraste pareado debe tener los mismos datos que la primera (${x.size})"))
        if (y != null) validar(y, "segunda muestra", 1)?.let { return Resultado.fallo(it) }
        if (!mu0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("μ₀", "debe ser un número finito"))
        ctx.punto()
        val todas = DoubleArray(x.size) { if (y != null) x[it] - y[it] else x[it] - mu0 }
        val d = todas.filter { it != 0.0 }.toDoubleArray()
        val ceros = todas.size - d.size
        val avisos = ArrayList<Aviso>()
        if (ceros > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "Se han quitado $ceros diferencias nulas (el método de Wilcoxon solo usa las que tienen signo)."))
        val n = d.size
        if (n < 1) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todas las diferencias son 0: no hay nada que contrastar"))
        val absd = DoubleArray(n) { abs(d[it]) }
        val r = Correlacion.rangos(absd)
        var w = 0.0
        for (i in 0 until n) if (d[i] > 0) w += r[i]
        val emp = empates(absd)
        if (emp.isEmpty() && ceros == 0 && n <= MAX_EXACTA) {
            val cuentas = distribucionW(n)
            val total = cuentas.sum().toDouble()
            val k = Math.round(w).toInt()
            val menor = (0..k).sumOf { cuentas[it] }.toDouble()
            val mayor = (k until cuentas.size).sumOf { cuentas[it] }.toDouble()
            val p = minOf(1.0, 2 * minOf(menor, mayor) / total)
            return Resultado.exito(ContrasteRangos("W⁺", w, p, true, null, null, n), CriterioParada.MetodoDirecto, MetodoId.ESTAD_WILCOXON, avisos = avisos)
        }
        val varW = n.toDouble() * (n + 1) * (2 * n + 1) / 24 - emp.sumOf { t -> t.toDouble() * t * t - t } / 48
        if (!(varW > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("las diferencias no permiten el contraste (varianza nula)"))
        val (z, p) = normalConContinuidad(w - n.toDouble() * (n + 1) / 4, varW)
        avisos.add(Aviso(CodigoAviso.GENERAL, (if (emp.isNotEmpty() || ceros > 0) "Hay empates o ceros" else "Hay más de $MAX_EXACTA diferencias") + ": la p es la de la aproximación normal (con la corrección por empates y la de continuidad), no la exacta."))
        return Resultado.exito(ContrasteRangos("W⁺", w, p, false, z, null, n), CriterioParada.MetodoDirecto, MetodoId.ESTAD_WILCOXON, avisos = avisos)
    }

    fun kruskalWallis(grupos: List<DoubleArray>, ctx: ContextoCalculo): Resultado<ContrasteRangos> {
        if (grupos.size < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grupos", "hacen falta al menos 2 grupos"))
        grupos.forEachIndexed { i, g -> validar(g, "grupo ${i + 1}", 1)?.let { return Resultado.fallo(it) } }
        val todos = DoubleArray(grupos.sumOf { it.size }).also { a -> var i = 0; for (g in grupos) for (v in g) a[i++] = v }
        val n = todos.size
        if (n < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 3 datos"))
        ctx.punto()
        val r = Correlacion.rangos(todos)
        var suma = 0.0
        var i = 0
        for (g in grupos) {
            var ri = 0.0
            for (j in g.indices) ri += r[i + j]
            suma += ri * ri / g.size
            i += g.size
        }
        val emp = empates(todos)
        val c = 1 - emp.sumOf { t -> t.toDouble() * t * t - t } / (n.toDouble() * n * n - n)
        if (!(c > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todos los datos son iguales: los rangos no distinguen los grupos"))
        val h = max(0.0, (12.0 / (n.toDouble() * (n + 1)) * suma - 3.0 * (n + 1)) / c)
        val gl = grupos.size - 1
        val avisos = ArrayList<Aviso>()
        if (grupos.any { it.size < 5 }) avisos.add(Aviso(CodigoAviso.GENERAL, "Hay grupos de menos de 5 datos: la p de la χ² es aproximada (con grupos tan pequeños, mejor tablas exactas)."))
        return Resultado.exito(ContrasteRangos("H", h, ChiCuadrado.supervivencia(h, gl.toDouble()), false, null, gl, n), CriterioParada.MetodoDirecto, MetodoId.ESTAD_KRUSKAL_WALLIS, avisos = avisos)
    }

    private fun validar(x: DoubleArray, nombre: String, minimo: Int): ErrorNumerico? = when {
        x.size < minimo -> ErrorNumerico.ParametroInvalido(nombre, "faltan datos")
        x.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido(nombre, "hay un dato que no es un número finito")
        else -> null
    }

    private fun empates(v: DoubleArray): List<Int> = v.toList().groupingBy { it }.eachCount().values.filter { it > 1 }

    /** z = (|T − μ| − ½)/σ (0 si |T − μ| < ½) y p = 2·Φ(−z). */
    private fun normalConContinuidad(desvio: Double, varianza: Double): Pair<Double, Double> {
        val z = max(0.0, abs(desvio) - 0.5) / sqrt(varianza)
        return (if (desvio < 0) -z else z) to minOf(1.0, 2 * Normal.cdf(-z))
    }

    /** Cuántas de las C(m + n, m) ordenaciones dan U = u (u = 0…mn): f(m, n, u) = f(m − 1, n, u − n) + f(m, n − 1, u). */
    internal fun distribucionU(m: Int, n: Int): LongArray {
        // f[j][u] para el m actual y j = 0…n
        var prev = Array(n + 1) { LongArray(1).also { it[0] = 1 } } // m = 0: una forma, U = 0
        for (mm in 1..m) {
            val cur = Array(n + 1) { LongArray(mm * it + 1) }
            cur[0][0] = 1
            for (j in 1..n) {
                val a = cur[j]
                for (u in a.indices) {
                    var v = 0L
                    if (u - j >= 0 && u - j < prev[j].size) v += prev[j][u - j]
                    if (u < cur[j - 1].size) v += cur[j - 1][u]
                    a[u] = v
                }
            }
            prev = cur
        }
        return prev[n]
    }

    /** Cuántos de los 2ⁿ subconjuntos de {1…n} suman w (w = 0…n(n + 1)/2). */
    internal fun distribucionW(n: Int): LongArray {
        val c = LongArray(n * (n + 1) / 2 + 1)
        c[0] = 1
        for (k in 1..n) for (w in c.size - 1 downTo k) c[w] += c[w - k]
        return c
    }
}
