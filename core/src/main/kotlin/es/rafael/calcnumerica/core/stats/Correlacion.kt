package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Las tres correlaciones de dos variables con su valor p bilateral (H₀: no hay asociación). [spearmanExacta] y [kendallExacta] dicen si la p es
 * la exacta de la permutación o la aproximada.
 */
class Correlaciones internal constructor(
    val n: Int,
    val pearson: Double,
    val pPearson: Double,
    val spearman: Double,
    val pSpearman: Double,
    val spearmanExacta: Boolean,
    /** τ-b de Kendall (corregida por empates; sin empates es la τ-a). */
    val kendall: Double,
    val pKendall: Double,
    val kendallExacta: Boolean,
) : ConSalidas {
    override fun salidas() = listOf(
        Salida("r de Pearson", Valor.Escalar(pearson)),
        Salida("p (Pearson)", Valor.Escalar(pPearson)),
        Salida("ρ de Spearman", Valor.Escalar(spearman)),
        Salida("p (Spearman)", Valor.Escalar(pSpearman)),
        Salida("τ de Kendall", Valor.Escalar(kendall)),
        Salida("p (Kendall)", Valor.Escalar(pKendall)),
    )

    override fun toString() = "Correlaciones(r=$pearson, ρ=$spearman, τ=$kendall)"
}

/**
 * Correlación de Pearson, de Spearman y τ-b de Kendall (fase 21J):
 * - **Pearson** con sumas centradas de dos pasadas; p por la t de Student con n − 2 grados de libertad.
 * - **Spearman**: Pearson sobre los rangos medios. Sin empates y n ≤ 10, p EXACTA recorriendo las n! permutaciones (algoritmo de Heap) con
 *   aritmética entera; si no, la aproximación t = ρ√((n − 2)/(1 − ρ²)) (Conover, *Practical Nonparametric Statistics*, 3.ª ed., §5.4).
 * - **Kendall** τ-b = S/√((n₀ − n₁)(n₀ − n₂)) (Kendall, 1945). Sin empates y n ≤ 50, p EXACTA por la distribución del número de
 *   inversiones (números de Mahon, recurrencia en probabilidades); si no, la normal con la varianza de S corregida por empates (Kendall,
 *   *Rank Correlation Methods*, 1970, ec. 4.4).
 */
object Correlacion {
    const val MAX_SPEARMAN_EXACTA = 10
    const val MAX_KENDALL_EXACTA = 50

    fun calcular(x: DoubleArray, y: DoubleArray, ctx: ContextoCalculo): Resultado<Correlaciones> {
        val n = x.size
        if (y.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "las dos variables deben tener los mismos datos ($n y ${y.size})"))
        if (n < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 3 pares"))
        if (!x.all { it.isFinite() } || !y.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        if (x.all { it == x[0] } || y.all { it == y[0] }) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("una de las variables es constante: la correlación no está definida"))
        }
        val r = pearson(x, y)
        val pR = pDeT(r, n)
        val rx = rangos(x)
        val ry = rangos(y)
        val rho = pearson(rx, ry)
        val sinEmpates = x.toSet().size == n && y.toSet().size == n
        val exactaS = sinEmpates && n <= MAX_SPEARMAN_EXACTA
        val pRho = if (exactaS) spearmanExacta(rx, ry, ctx) else pDeT(rho, n)
        val (tau, pTau, exactaK) = kendall(x, y, sinEmpates, ctx)
        val avisos = ArrayList<Aviso>()
        if (!exactaS || !exactaK) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Con " + (if (sinEmpates) "más de $MAX_SPEARMAN_EXACTA datos" else "empates") + " las p de Spearman" + (if (exactaK) "" else " y de Kendall") + " son aproximadas (no las exactas de la permutación)."))
        }
        if (n < 30) avisos.add(Aviso(CodigoAviso.GENERAL, "La p de Pearson supone que los datos son normales; con $n pares y datos asimétricos o con atípicos, fíate más de Spearman o Kendall."))
        return Resultado.exito(Correlaciones(n, r, pR, rho, pRho, exactaS, tau, pTau, exactaK), CriterioParada.MetodoDirecto, MetodoId.ESTAD_CORRELACION, avisos = avisos)
    }

    private fun pearson(x: DoubleArray, y: DoubleArray): Double {
        val mx = Momentos.media(x)
        val my = Momentos.media(y)
        var sxy = 0.0
        var sxx = 0.0
        var syy = 0.0
        for (i in x.indices) {
            val a = x[i] - mx
            val b = y[i] - my
            sxy += a * b; sxx += a * a; syy += b * b
        }
        return (sxy / (sqrt(sxx) * sqrt(syy))).coerceIn(-1.0, 1.0)
    }

    /** p bilateral de una correlación por la t con n − 2 grados de libertad (0 si |r| = 1). */
    private fun pDeT(r: Double, n: Int): Double {
        if (abs(r) >= 1.0) return 0.0
        val gl = (n - 2).toDouble()
        val t = abs(r) * sqrt(gl / ((1 - r) * (1 + r)))
        return minOf(1.0, 2 * DistribucionT.cola(t, gl))
    }

    /** Rangos medios: los empates reciben la media de las posiciones que ocupan. */
    internal fun rangos(v: DoubleArray): DoubleArray {
        val orden = v.indices.sortedBy { v[it] }
        val r = DoubleArray(v.size)
        var i = 0
        while (i < orden.size) {
            var j = i
            while (j + 1 < orden.size && v[orden[j + 1]] == v[orden[i]]) j++
            val medio = (i + j + 2) / 2.0
            for (l in i..j) r[orden[l]] = medio
            i = j + 1
        }
        return r
    }

    /** P(|D − c| ≥ |D_obs − c|) con D = Σ(rxᵢ − πᵢ)², c = (n³ − n)/6, sobre las n! permutaciones (enteros: sin empates los rangos lo son). */
    private fun spearmanExacta(rx: DoubleArray, ry: DoubleArray, ctx: ContextoCalculo): Double {
        val n = rx.size
        val a = IntArray(n) { rx[it].toInt() }
        val b = IntArray(n) { ry[it].toInt() }
        val seisC = n.toLong() * n * n - n // 6c
        var dObs = 0L
        for (i in 0 until n) dObs += (a[i] - b[i]).toLong() * (a[i] - b[i])
        val umbral = abs(seisC - 6 * dObs)
        val perm = IntArray(n) { it + 1 }
        val cnt = IntArray(n)
        var total = 0L
        var cuenta = 0L
        fun visitar() {
            var d = 0L
            for (i in 0 until n) { val e = a[i] - perm[i]; d += e.toLong() * e }
            total++
            if (abs(seisC - 6 * d) >= umbral) cuenta++
        }
        // algoritmo de Heap, iterativo
        visitar()
        var i = 0
        while (i < n) {
            if (cnt[i] < i) {
                val j = if (i % 2 == 0) 0 else cnt[i]
                val t = perm[j]; perm[j] = perm[i]; perm[i] = t
                visitar()
                if (total and 0xFFFF == 0L) ctx.punto()
                cnt[i]++
                i = 0
            } else {
                cnt[i] = 0
                i++
            }
        }
        return cuenta.toDouble() / total
    }

    private fun kendall(x: DoubleArray, y: DoubleArray, sinEmpates: Boolean, ctx: ContextoCalculo): Triple<Double, Double, Boolean> {
        val n = x.size
        var s = 0L
        for (i in 0 until n) {
            if (i % 64 == 0) ctx.punto()
            for (j in i + 1 until n) s += (sign(x[i] - x[j]) * sign(y[i] - y[j])).toLong()
        }
        val n0 = n.toLong() * (n - 1) / 2
        val tx = empates(x)
        val ty = empates(y)
        val n1 = tx.sumOf { it.toLong() * (it - 1) / 2 }
        val n2 = ty.sumOf { it.toLong() * (it - 1) / 2 }
        val tau = (s / sqrt((n0 - n1).toDouble() * (n0 - n2).toDouble())).coerceIn(-1.0, 1.0)
        if (sinEmpates && n <= MAX_KENDALL_EXACTA) return Triple(tau, kendallExacta(n, s), true)
        // varianza de S con empates (Kendall, 1970)
        val v0 = n.toDouble() * (n - 1) * (2 * n + 5)
        val vt = tx.sumOf { it.toDouble() * (it - 1) * (2 * it + 5) }
        val vu = ty.sumOf { it.toDouble() * (it - 1) * (2 * it + 5) }
        val v1 = tx.sumOf { it.toDouble() * (it - 1) } * ty.sumOf { it.toDouble() * (it - 1) } / (2.0 * n * (n - 1))
        val v2 = tx.sumOf { it.toDouble() * (it - 1) * (it - 2) } * ty.sumOf { it.toDouble() * (it - 1) * (it - 2) } / (9.0 * n * (n - 1) * (n - 2))
        val varS = (v0 - vt - vu) / 18 + v1 + v2
        val z = abs(s.toDouble()) / sqrt(varS)
        return Triple(tau, minOf(1.0, 2 * Normal.cdf(-z)), false)
    }

    private fun sign(d: Double): Int = if (d > 0) 1 else if (d < 0) -1 else 0

    /** Los tamaños de los grupos de valores repetidos (solo los de 2 o más). */
    private fun empates(v: DoubleArray): List<Int> = v.toList().groupingBy { it }.eachCount().values.filter { it > 1 }

    /**
     * P(|S| ≥ |s|) sin empates: S = n₀ − 2I, con I el número de inversiones de una permutación al azar. La distribución de I se construye
     * añadiendo un elemento cada vez: P_m(i) = (1/m)·Σ_{j<m} P_{m−1}(i − j).
     */
    private fun kendallExacta(n: Int, s: Long): Double {
        val n0 = n * (n - 1) / 2
        var p = DoubleArray(1) { 1.0 }
        for (m in 2..n) {
            val nueva = DoubleArray(p.size + m - 1)
            // suma móvil de m términos
            var ventana = 0.0
            for (i in nueva.indices) {
                if (i < p.size) ventana += p[i]
                if (i - m >= 0 && i - m < p.size) ventana -= p[i - m]
                nueva[i] = ventana / m
            }
            p = nueva
        }
        val umbral = abs(s)
        var cola = 0.0
        for (i in 0..n0) if (abs(n0 - 2L * i) >= umbral) cola += p[i]
        return minOf(1.0, cola)
    }
}
