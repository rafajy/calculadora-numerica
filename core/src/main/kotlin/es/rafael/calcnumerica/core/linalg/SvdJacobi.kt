package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A = U·Σ·Vᵀ (SVD «delgada»): [u] es m×k y [v] es n×k con columnas ortonormales, k = mín(m, n), y [s] son los valores singulares en ORDEN
 * DECRECIENTE (σ₁ ≥ σ₂ ≥ … ≥ 0).
 */
class FactorizacionSVD internal constructor(val u: Valor.Matriz, val s: Valor.Vector, val v: Valor.Matriz, val barridos: Int) : ConSalidas {
    val k: Int get() = s.tamano

    override fun salidas(): List<Salida> = listOf(Salida("U", u), Salida("valores singulares", s), Salida("V", v))
    override fun toString() = "FactorizacionSVD(${u.filas}×${v.filas}, σ₁=${s[0]}, $barridos barridos)"
}

/**
 * **SVD estable por Jacobi unilateral** (Hestenes, 1958), con el preacondicionamiento de Drmač y Veselić («New fast and accurate Jacobi SVD
 * algorithm», SIAM J. Matrix Anal. Appl., 2008) y NUNCA a través de AᵀA (que eleva al cuadrado el número de condición y pierde la mitad de las
 * cifras de los valores singulares pequeños):
 *
 * 1. Si m < n se factoriza Aᵀ y se intercambian U y V.
 * 2. QR con pivoteo de columnas (Businger y Golub) de A: A·P = Q·R con R n×n triangular superior.
 * 3. Jacobi unilateral sobre Rᵀ: se aplican rotaciones de plano a pares de columnas (p, q), con
 *    t = signo(ζ)/(|ζ| + √(1 + ζ²)), ζ = (β − α)/(2γ), hasta que todos los pares son ortogonales a precisión de máquina
 *    (|γ| ≤ ε·√(α·β) para α = ‖uₚ‖², β = ‖u_q‖², γ = uₚ·u_q). Las normas de las columnas son los valores singulares.
 *
 * Es de precisión RELATIVA: calcula incluso los valores singulares pequeños con muchas cifras (Hilbert, matrices graduadas) y es invariante a la
 * escala (1e-8 y 1e8). Con σᵢ = 0 (matriz deficiente de rango) las columnas que faltan de V se completan hasta una base ortonormal.
 * Converge cuadráticamente, en 6 a 15 barridos; más de [MAX_BARRIDOS] es un [ErrorNumerico.NoConverge].
 */
object SVD {
    const val MAX_BARRIDOS = 60

    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionSVD> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        val m = a.filas
        val n = a.columnas
        ctx.reservarCeldas(4L * m * m + 4L * n * n + 2L * m * n)
        val densa = MatrizDensa.de(a)
        val resultado = (if (m >= n) svdAlta(densa, ctx) else svdAlta(densa.transpuesta(), ctx)?.let { Descomposicion(it.v, it.s, it.u, it.barridos) })
            ?: return Resultado.fallo(ErrorNumerico.NoConverge(MAX_BARRIDOS, MAX_BARRIDOS, "el Jacobi unilateral no ortogonalizó las columnas en $MAX_BARRIDOS barridos"))
        val u = resultado.u
        val s = resultado.s
        val v = resultado.v
        val barridos = resultado.barridos
        val k = min(m, n)
        val f = FactorizacionSVD(u.aValor(), Valor.Vector(s), v.aValor(), barridos)
        // comprobación posterior: ‖A − U·Σ·Vᵀ‖ y la ortogonalidad de U y V
        val usv = MatrizDensa(m, n)
        for (i in 0 until m) for (j in 0 until n) {
            var t = 0.0
            for (l in 0 until k) t += u[i, l] * s[l] * v[j, l]
            usv[i, j] = t - densa[i, j]
        }
        val residuo = Normas.normaInf(usv)
        val escala = max(Normas.normaInf(densa), 1e-300)
        val ortU = ortogonalidad(u)
        val ortV = ortogonalidad(v)
        val tol = 100.0 * max(m, n) * EPS
        val superada = residuo <= tol * escala && ortU <= tol && ortV <= tol
        val avisos = ArrayList<Aviso>()
        if (s.last() == 0.0 || (s[0] > 0.0 && s.last() <= max(m, n) * EPS * s[0])) {
            avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "La matriz es deficiente de rango (σ_mín ≈ 0): las columnas de V (o de U) de los σ nulos se completaron hasta una base ortonormal."))
        }
        return Resultado.exito(
            f, CriterioParada.MetodoDirecto, MetodoId.MATRICES_SVD,
            iteraciones = barridos,
            residuo = Residuo(residuo, escala, "‖A − U·Σ·Vᵀ‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A − U·Σ·Vᵀ‖∞/‖A‖∞, ‖UᵀU − I‖ y ‖VᵀV − I‖ ≤ 100·máx(m, n)·ε", superada, max(residuo / escala, max(ortU, ortV))),
        )
    }

    /** Solo los valores singulares (decrecientes): la misma factorización, sin devolver U ni V. */
    fun valoresSingulares(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<Valor.Vector> {
        return when (val r = factorizar(a, ctx)) {
            is Resultado.Fallo -> r
            is Resultado.Exito -> Resultado.exito(r.valor.s, CriterioParada.MetodoDirecto, MetodoId.MATRICES_SVD, iteraciones = r.iteraciones, avisos = r.avisos, comprobacion = r.comprobacion)
        }
    }

    /**
     * Amplía una matriz de columnas ortonormales [delgada] (n×k, k ≤ n) a una base ortonormal COMPLETA n×n: las k primeras columnas son las dadas y
     * las demás se completan (Gram-Schmidt reortogonalizado con la base canónica). Sirve para los espacios nulos (la SVD delgada no los trae enteros).
     */
    internal fun ampliarABase(delgada: Valor.Matriz): MatrizDensa {
        val n = delgada.filas
        val k = delgada.columnas
        val x = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until k) x[i, j] = delgada[i, j]
        completarBase(x, BooleanArray(n) { it >= k })
        return x
    }

    private class Descomposicion(val u: MatrizDensa, val s: DoubleArray, val v: MatrizDensa, val barridos: Int)

    /** ‖XᵀX − I‖ en norma infinito. */
    private fun ortogonalidad(x: MatrizDensa): Double {
        val g = MatrizDensa.producto(x.transpuesta(), x)
        for (i in 0 until g.filas) g[i, i] -= 1.0
        return Normas.normaInf(g)
    }

    /** SVD de una matriz m×n con m ≥ n: U (m×n, ortonormal por construcción: Q₁·V′), σ y V (n×n), o `null` si no converge. */
    private fun svdAlta(a: MatrizDensa, ctx: ContextoCalculo): Descomposicion? {
        val m = a.filas
        val n = a.columnas
        // 2. QR con pivoteo de columnas: A·P = Q·R
        val perm = IntArray(n) { it }
        val qr = QR.reflexiones(a.copia(), ctx, perm)
        val r1 = MatrizDensa(n, n)
        for (i in 0 until n) for (j in i until n) r1[i, j] = qr.r[i, j]
        // 3. Jacobi unilateral sobre W = R1ᵀ
        val w = r1.transpuesta()
        val vw = MatrizDensa.identidad(n)
        var barridos = 0
        var rotaciones: Int
        do {
            ctx.punto()
            if (barridos >= MAX_BARRIDOS) return null
            barridos++
            rotaciones = 0
            for (p in 0 until n - 1) for (q in p + 1 until n) {
                var alfa = 0.0
                var beta = 0.0
                var gamma = 0.0
                for (i in 0 until n) {
                    val x = w[i, p]
                    val y = w[i, q]
                    alfa += x * x
                    beta += y * y
                    gamma += x * y
                }
                if (alfa == 0.0 || beta == 0.0 || abs(gamma) <= EPS * sqrt(alfa * beta)) continue
                rotaciones++
                val zeta = (beta - alfa) / (2.0 * gamma)
                val t = (if (zeta >= 0.0) 1.0 else -1.0) / (abs(zeta) + sqrt(1.0 + zeta * zeta))
                val c = 1.0 / sqrt(1.0 + t * t)
                val s = c * t
                for (i in 0 until n) {
                    val x = w[i, p]
                    val y = w[i, q]
                    w[i, p] = c * x - s * y
                    w[i, q] = s * x + c * y
                    val vx = vw[i, p]
                    val vy = vw[i, q]
                    vw[i, p] = c * vx - s * vy
                    vw[i, q] = s * vx + c * vy
                }
            }
        } while (rotaciones > 0)
        // σⱼ = ‖w[:, j]‖; se ordenan de mayor a menor
        val sigma = DoubleArray(n) { j -> Normas.norma2(DoubleArray(n) { w[it, j] }) }
        val orden = (0 until n).sortedByDescending { sigma[it] }
        val s = DoubleArray(n) { sigma[orden[it]] }
        // A = (Q1·Vw)·Σ·U'ᵀ·Pᵀ con U' = w/σ: U = Q1·Vw (m×n); V = P·U' (se reordena la fila perm[j])
        val q1 = MatrizDensa(m, n)
        for (i in 0 until m) for (j in 0 until n) q1[i, j] = qr.q[i, j]
        val vOrdenada = MatrizDensa(n, n)
        for (j in 0 until n) for (i in 0 until n) vOrdenada[i, j] = vw[i, orden[j]]
        val u = MatrizDensa.producto(q1, vOrdenada)
        val uPrima = MatrizDensa(n, n)
        val completar = BooleanArray(n)
        val umbral = n * EPS * (if (s.isNotEmpty()) s[0] else 0.0)
        for (j in 0 until n) {
            val sj = s[j]
            if (sj > umbral && sj > 0.0) for (i in 0 until n) uPrima[i, j] = w[i, orden[j]] / sj else completar[j] = true
        }
        completarBase(uPrima, completar)
        val v = MatrizDensa(n, n)
        for (j in 0 until n) for (i in 0 until n) v[perm[i], j] = uPrima[i, j]
        return Descomposicion(u, s, v, barridos)
    }

    /**
     * Rellena las columnas marcadas de [x] con vectores unitarios ortogonales a todas las demás (Gram-Schmidt reortogonalizado con la base
     * canónica): una base ortonormal completa cuando la SVD tiene valores singulares nulos.
     */
    internal fun completarBase(x: MatrizDensa, completar: BooleanArray) {
        val filas = x.filas
        var candidato = 0
        for (j in completar.indices) {
            if (!completar[j]) continue
            while (candidato < filas) {
                val v = DoubleArray(filas)
                v[candidato] = 1.0
                candidato++
                repeat(2) {
                    for (l in completar.indices) {
                        if (l == j || (completar[l] && l > j)) continue
                        var d = 0.0
                        for (i in 0 until filas) d += v[i] * x[i, l]
                        for (i in 0 until filas) v[i] -= d * x[i, l]
                    }
                }
                val norma = Normas.norma2(v)
                if (norma > 1e-8) {
                    for (i in 0 until filas) x[i, j] = v[i] / norma
                    break
                }
            }
        }
    }
}
