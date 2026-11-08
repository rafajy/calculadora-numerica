package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.EspaciosFundamentales
import es.rafael.calcnumerica.core.linalg.MinimaNorma
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * **NNLS** de Lawson y Hanson (*Solving Least Squares Problems*, 1974, cap. 23, algoritmo NNLS): min ‖A·u − b‖₂ con u ≥ 0, por conjunto activo: se añade la variable
 * con mayor componente del gradiente dual w = Aᵀ(b − Au), se resuelve el problema sin restricciones en el conjunto pasivo y, si alguna variable se haría ≤ 0, se
 * interpola hasta la frontera y se saca del conjunto. Termina en un número finito de pasos.
 */
internal object Nnls {
    fun resolver(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val m = a.size
        val n = if (m == 0) 0 else a[0].size
        val x = DoubleArray(n)
        if (n == 0) return x
        val pasivo = BooleanArray(n)
        val normaA = a.maxOf { fila -> fila.sumOf { abs(it) } }
        val tol = 10.0 * 2.220446049250313E-16 * normaA * max(m, n) * max(1.0, b.maxOf { abs(it) })
        fun gradiente(): DoubleArray {
            val r = DoubleArray(m) { i -> b[i] - (0 until n).sumOf { a[i][it] * x[it] } }
            return DoubleArray(n) { j -> (0 until m).sumOf { a[it][j] * r[it] } }
        }
        fun mcPasivo(): DoubleArray {
            val idx = (0 until n).filter { pasivo[it] }
            val z = DoubleArray(n)
            if (idx.isEmpty()) return z
            val k = idx.size
            val mat = Valor.Matriz(m, k, DoubleArray(m * k) { t -> a[t / k][idx[t % k]] })
            val sol = (MinimaNorma.de(mat, b) as? Resultado.Exito)?.valor?.x?.aArray() ?: return z
            for ((c, j) in idx.withIndex()) z[j] = sol[c]
            return z
        }
        var vueltas = 0
        while (vueltas++ < 3 * n + 10) {
            val w = gradiente()
            var t = -1
            var mayor = tol
            for (j in 0 until n) if (!pasivo[j] && w[j] > mayor) { mayor = w[j]; t = j }
            if (t < 0) break
            pasivo[t] = true
            var internas = 0
            while (internas++ < 3 * n + 10) {
                val z = mcPasivo()
                if ((0 until n).all { !pasivo[it] || z[it] > tol }) {
                    for (j in 0 until n) x[j] = if (pasivo[j]) z[j] else 0.0
                    break
                }
                var alfa = Double.POSITIVE_INFINITY
                for (j in 0 until n) if (pasivo[j] && z[j] <= tol) alfa = minOf(alfa, x[j] / (x[j] - z[j]))
                if (!alfa.isFinite()) alfa = 0.0
                for (j in 0 until n) x[j] += alfa * (z[j] - x[j])
                for (j in 0 until n) if (pasivo[j] && x[j] <= tol) { pasivo[j] = false; x[j] = 0.0 }
            }
        }
        return x
    }
}

/** La solución de un subproblema cuadrático: el paso [d] y los multiplicadores de las igualdades y de las desigualdades (≥ 0). */
internal class SolucionQP(val d: DoubleArray, val multEq: DoubleArray, val multIneq: DoubleArray)

/**
 * **Subproblema cuadrático estrictamente convexo**: min ½dᵀGd + cᵀd con A_E·d = b_E y A_I·d ≤ b_I (G simétrica definida positiva, n×n por filas). Se eliminan las
 * igualdades (d = d_p + Z·w con d_p la solución de norma mínima y Z una base ortonormal del núcleo de A_E, por la SVD), y el problema reducido se pasa, con la
 * factorización de Cholesky ZᵀGZ = LLᵀ, a un problema de **distancia mínima** min ‖v‖ con E·v ≥ h, que se resuelve con NNLS (Lawson y Hanson, cap. 23, algoritmo
 * LDP: si el residuo de NNLS es 0, las restricciones son incompatibles). Los multiplicadores se obtienen después por mínimos cuadrados sobre las restricciones
 * activas. `null` si el subproblema no tiene solución factible.
 */
internal object SubproblemaQP {
    fun resolver(g: DoubleArray, c: DoubleArray, ae: List<DoubleArray>, be: DoubleArray, ai: List<DoubleArray>, bi: DoubleArray): SolucionQP? {
        // escalado: el objetivo por su mayor elemento diagonal y cada restricción por la norma de su fila (no cambia la solución; los multiplicadores se deshacen)
        val n0 = c.size
        val sg = (0 until n0).maxOfOrNull { g[it * n0 + it] }?.takeIf { it > 0.0 && it.isFinite() } ?: 1.0
        val ne = DoubleArray(ae.size) { normaInf(ae[it]).takeIf { v -> v > 0.0 } ?: 1.0 }
        val ni = DoubleArray(ai.size) { normaInf(ai[it]).takeIf { v -> v > 0.0 } ?: 1.0 }
        val sol = resolverEscalado(
            DoubleArray(g.size) { g[it] / sg }, DoubleArray(n0) { c[it] / sg },
            ae.mapIndexed { k, f -> DoubleArray(f.size) { f[it] / ne[k] } }, DoubleArray(be.size) { be[it] / ne[it] },
            ai.mapIndexed { k, f -> DoubleArray(f.size) { f[it] / ni[k] } }, DoubleArray(bi.size) { bi[it] / ni[it] },
        ) ?: return null
        return SolucionQP(sol.d, DoubleArray(ae.size) { sol.multEq[it] * sg / ne[it] }, DoubleArray(ai.size) { sol.multIneq[it] * sg / ni[it] })
    }

    private fun resolverEscalado(g: DoubleArray, c: DoubleArray, ae: List<DoubleArray>, be: DoubleArray, ai: List<DoubleArray>, bi: DoubleArray): SolucionQP? {
        val n = c.size
        val pe = ae.size
        val mi = ai.size
        // 1) igualdades: d = dp + Z·w
        var dp = DoubleArray(n)
        var z: Array<DoubleArray>? = null // columnas de Z (cada una de n componentes)
        if (pe > 0) {
            val a = Valor.Matriz(pe, n, DoubleArray(pe * n) { ae[it / n][it % n] })
            val sol = (MinimaNorma.de(a, be) as? Resultado.Exito)?.valor ?: return null
            dp = sol.x.aArray()
            val res = (0 until pe).maxOf { i -> abs(ae[i].indices.sumOf { ae[i][it] * dp[it] } - be[i]) }
            if (res > 1e-9 * (1.0 + be.maxOf { abs(it) } + normaInf(dp) * ae.maxOf { fila -> fila.maxOf { abs(it) } })) return null
            val nul = (EspaciosFundamentales.de(a) as? Resultado.Exito)?.valor?.nulo
            z = if (nul == null) emptyArray() else Array(nul.columnas) { col -> DoubleArray(n) { nul[it, col] } }
        }
        val base = z ?: Array(n) { j -> DoubleArray(n).also { it[j] = 1.0 } }
        val q = base.size
        val d: DoubleArray
        if (q == 0) {
            d = dp
            for (j in 0 until mi) if (ai[j].indices.sumOf { ai[j][it] * d[it] } > bi[j] + 1e-9 * (1.0 + abs(bi[j]))) return null
        } else {
            // 2) reducido: Gz = ZᵀGZ, cz = Zᵀ(G·dp + c), M = A_I·Z, r = b_I − A_I·dp
            val gdp = DoubleArray(n) { i -> (0 until n).sumOf { g[i * n + it] * dp[it] } + c[i] }
            val gz = DoubleArray(q * q) { t ->
                val a = base[t / q]
                val b = base[t % q]
                (0 until n).sumOf { i -> a[i] * (0 until n).sumOf { j -> g[i * n + j] * b[j] } }
            }
            val cz = DoubleArray(q) { k -> base[k].indices.sumOf { base[k][it] * gdp[it] } }
            val l = Cholesky.factorizar(gz, q, 0.0) ?: Cholesky.factorizar(gz, q, 1e-12 * (0 until q).maxOf { gz[it * q + it] }.coerceAtLeast(1e-300)) ?: return null
            // w0 = Gz⁻¹·cz ; w = L⁻ᵀ·v − w0
            val w0 = Cholesky.resolver(l, q, cz)
            val w: DoubleArray
            if (mi == 0) {
                w = DoubleArray(q) { -w0[it] }
            } else {
                val mz = Array(mi) { j -> DoubleArray(q) { k -> ai[j].indices.sumOf { ai[j][it] * base[k][it] } } }
                val r = DoubleArray(mi) { j -> bi[j] - ai[j].indices.sumOf { ai[j][it] * dp[it] } }
                // E = M·L⁻ᵀ: la fila j es la solución de L·e = M_jᵀ
                val e = Array(mi) { j -> sustitucionAdelante(l, q, mz[j]) }
                // M·w = E·v − M·w0 ≤ r  ⇔  −E·v ≥ −(r + M·w0)
                val h = DoubleArray(mi) { j -> -(r[j] + mz[j].indices.sumOf { mz[j][it] * w0[it] }) }
                // LDP: min ‖v‖ con G'v ≥ h, G' = −E, escalado v = σ·v̂ con σ = ‖h‖∞ para que v̂ sea de orden 1 (si no, con ‖v‖ grande el último residuo de NNLS,
                // ≈ −1/(1 + ‖v‖²), se confundiría con 0 = «incompatible»). NNLS con Ê = [G'ᵀ; (h/σ)ᵀ] ((q+1)×mi) y f = (0, …, 0, 1)
                val sigma = h.maxOf { abs(it) }.takeIf { it > 0.0 && it.isFinite() } ?: 1.0
                val ehat = Array(q + 1) { fila -> DoubleArray(mi) { j -> if (fila < q) -e[j][fila] else h[j] / sigma } }
                val f = DoubleArray(q + 1).also { it[q] = 1.0 }
                val u = Nnls.resolver(ehat, f)
                val res = DoubleArray(q + 1) { fila -> (0 until mi).sumOf { ehat[fila][it] * u[it] } - f[fila] }
                if (sqrt(res.sumOf { it * it }) <= 1e-10 || abs(res[q]) <= 1e-14) return null
                val v = DoubleArray(q) { -sigma * res[it] / res[q] }
                val lv = sustitucionAtras(l, q, v)
                w = DoubleArray(q) { lv[it] - w0[it] }
            }
            d = DoubleArray(n) { i -> dp[i] + (0 until q).sumOf { k -> base[k][i] * w[k] } }
            for (j in 0 until mi) if (ai[j].indices.sumOf { ai[j][it] * d[it] } > bi[j] + 1e-8 * (1.0 + abs(bi[j]) + normaInf(d) * ai[j].maxOf { abs(it) })) return null
        }
        val (lam, mu) = multiplicadores(g, c, ae, ai, bi, d)
        return SolucionQP(d, lam, mu)
    }

    private fun sustitucionAdelante(l: DoubleArray, n: Int, b: DoubleArray): DoubleArray {
        val y = DoubleArray(n)
        for (i in 0 until n) { var s = b[i]; for (k in 0 until i) s -= l[i * n + k] * y[k]; y[i] = s / l[i * n + i] }
        return y
    }

    private fun sustitucionAtras(l: DoubleArray, n: Int, b: DoubleArray): DoubleArray {
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) { var s = b[i]; for (k in i + 1 until n) s -= l[k * n + i] * x[k]; x[i] = s / l[i * n + i] }
        return x
    }

    /** Multiplicadores (λ, μ) por mínimos cuadrados de G·d + c + A_Eᵀλ + A_actᵀμ = 0 sobre las restricciones activas; μ < 0 se recorta a 0. */
    private fun multiplicadores(g: DoubleArray, c: DoubleArray, ae: List<DoubleArray>, ai: List<DoubleArray>, bi: DoubleArray, d: DoubleArray): Array<DoubleArray> {
        val n = c.size
        val grad = DoubleArray(n) { i -> (0 until n).sumOf { g[i * n + it] * d[it] } + c[i] }
        val activas = ai.indices.filter { j -> ai[j].indices.sumOf { ai[j][it] * d[it] } >= bi[j] - 1e-9 * (1.0 + abs(bi[j]) + normaInf(d) * ai[j].maxOf { abs(it) }) }
        val columnas = ae + activas.map { ai[it] }
        val lam = DoubleArray(ae.size)
        val mu = DoubleArray(ai.size)
        if (columnas.isEmpty()) return arrayOf(lam, mu)
        val k = columnas.size
        val a = Valor.Matriz(n, k, DoubleArray(n * k) { t -> columnas[t % k][t / k] })
        val m = (MinimaNorma.de(a, DoubleArray(n) { -grad[it] }) as? Resultado.Exito)?.valor?.x?.aArray() ?: return arrayOf(lam, mu)
        for (i in ae.indices) lam[i] = m[i]
        for ((t, j) in activas.withIndex()) mu[j] = max(0.0, m[ae.size + t])
        return arrayOf(lam, mu)
    }
}
