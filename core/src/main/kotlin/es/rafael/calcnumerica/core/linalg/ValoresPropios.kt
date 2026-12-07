package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/** Valores propios reales (ascendentes) y sus vectores propios ORTONORMALES (columnas de [vectores]) de una matriz simétrica. */
class ValoresPropiosSimetrica internal constructor(val valores: Valor.Vector, val vectores: Valor.Matriz, val barridos: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("valores propios", valores), Salida("vectores propios", vectores))
    override fun toString() = "ValoresPropiosSimetrica(λ=${valores.aArray().toList()}, $barridos barridos)"
}

/**
 * **Método de Jacobi cíclico** para matrices simétricas (Jacobi, 1846; Rutishauser, «The Jacobi method for real symmetric matrices», 1966; Golub y Van
 * Loan, alg. 8.5.3): rotaciones de plano (p, q) que anulan a_pq, recorridas por barrido, hasta que la parte fuera de la diagonal es ≤ ε·‖A‖_F.
 * Converge cuadráticamente (6 a 10 barridos) y es de precisión RELATIVA para matrices definidas positivas escaladas (Demmel y Veselić, 1992): calcula
 * incluso los valores propios pequeños con muchas cifras. Los vectores propios son ortonormales por construcción (producto de rotaciones).
 * Una matriz no simétrica (|a_ij − a_ji| > 1e-10·máx|a_ij|) es un [ErrorNumerico.ProblemaIncompatible] que remite a la forma de Schur.
 */
object JacobiSimetrica {
    const val MAX_BARRIDOS = 60

    fun de(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ValoresPropiosSimetrica> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(4L * n * n)
        val m = MatrizDensa.de(a)
        if (!m.esSimetrica(TOL_SIMETRIA)) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): Jacobi solo vale para A = Aᵀ; usa «valores propios (general)» o la forma de Schur"))
        }
        // la simetría exacta: se copia el triángulo inferior al superior
        for (i in 0 until n) for (j in i + 1 until n) m[i, j] = m[j, i]
        val v = MatrizDensa.identidad(n)
        val norma = Normas.normaFrobenius(m.aValor())
        var barridos = 0
        if (n > 1 && norma > 0.0) {
            while (true) {
                ctx.punto()
                var fuera = 0.0
                for (i in 0 until n) for (j in i + 1 until n) fuera += m[i, j] * m[i, j]
                if (sqrt(2.0 * fuera) <= EPS * norma) break
                if (barridos >= MAX_BARRIDOS) return Resultado.fallo(ErrorNumerico.NoConverge(MAX_BARRIDOS, MAX_BARRIDOS, "la parte fuera de la diagonal no bajó de ε·‖A‖ en $MAX_BARRIDOS barridos"))
                barridos++
                for (p in 0 until n - 1) for (q in p + 1 until n) {
                    val apq = m[p, q]
                    if (apq == 0.0) continue
                    val theta = (m[q, q] - m[p, p]) / (2.0 * apq)
                    val t = (if (theta >= 0.0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1.0))
                    val c = 1.0 / sqrt(t * t + 1.0)
                    val s = t * c
                    for (k in 0 until n) {
                        val akp = m[k, p]
                        val akq = m[k, q]
                        m[k, p] = c * akp - s * akq
                        m[k, q] = s * akp + c * akq
                    }
                    for (k in 0 until n) {
                        val apk = m[p, k]
                        val aqk = m[q, k]
                        m[p, k] = c * apk - s * aqk
                        m[q, k] = s * apk + c * aqk
                    }
                    for (k in 0 until n) {
                        val vkp = v[k, p]
                        val vkq = v[k, q]
                        v[k, p] = c * vkp - s * vkq
                        v[k, q] = s * vkp + c * vkq
                    }
                }
            }
        }
        val lambda = DoubleArray(n) { m[it, it] }
        val orden = (0 until n).sortedBy { lambda[it] }
        val valores = DoubleArray(n) { lambda[orden[it]] }
        val vectores = MatrizDensa(n, n)
        for (j in 0 until n) for (i in 0 until n) vectores[i, j] = v[i, orden[j]]
        // comprobación: ‖A·V − V·Λ‖ y la ortogonalidad
        val original = MatrizDensa.de(a)
        val av = MatrizDensa.producto(original, vectores)
        for (i in 0 until n) for (j in 0 until n) av[i, j] -= vectores[i, j] * valores[j]
        val residuo = Normas.normaInf(av)
        val g = MatrizDensa.producto(vectores.transpuesta(), vectores)
        for (i in 0 until n) g[i, i] -= 1.0
        val ort = Normas.normaInf(g)
        val escala = max(Normas.normaInf(original), 1e-300)
        val tol = 100.0 * n * EPS
        return Resultado.exito(
            ValoresPropiosSimetrica(Valor.Vector(valores), vectores.aValor(), barridos), CriterioParada.MetodoDirecto, MetodoId.MATRICES_EIG_SIMETRICA,
            iteraciones = barridos,
            residuo = Residuo(residuo, escala, "‖A·V − V·Λ‖∞"),
            comprobacion = Comprobacion("‖A·V − V·Λ‖∞/‖A‖∞ y ‖VᵀV − I‖∞ ≤ 100·n·ε", residuo <= tol * escala && ort <= tol, max(residuo / escala, ort)),
        )
    }
}

/** Un vector propio complejo (partes real e imaginaria) normalizado a longitud 1. */
internal class VectorPropioComplejo(val re: DoubleArray, val im: DoubleArray)

/**
 * **Valores y vectores propios de una matriz GENERAL**: los valores propios salen de la forma de Schur real ([SchurReal]) y cada vector propio por
 * **iteración inversa** (Wilkinson, 1958; Peters y Wilkinson, 1979): se resuelve (A − μI)·x_{k+1} = x_k con μ = λ + δ (δ ≈ √ε·‖A‖ para que A − μI no sea
 * exactamente singular), normalizando; con 2 a 4 pasos converge al vector propio de λ (el error se reduce por |λ − μ|/|λ' − μ| en cada paso). Con un λ
 * complejo todo se hace en aritmética compleja. El vector se normaliza a longitud 1 y su componente de mayor módulo se deja real positiva.
 *
 * LÍMITE: con un valor propio múltiple (o dos muy próximos) la iteración inversa devuelve el mismo vector (o uno casi igual) para todos ellos: no
 * descubre la base de un subespacio propio de dimensión > 1 (hace falta Schur reordenada). Se avisa cuando dos valores propios coinciden a menos de
 * √ε·‖A‖. Para matrices simétricas, [JacobiSimetrica] sí da una base ortonormal completa.
 */
class ValoresPropiosGeneral internal constructor(
    val valores: Valor.VectorComplejo,
    /** Un vector propio por valor propio (mismo orden); cada uno es un [Valor.VectorComplejo] de longitud n. */
    val vectores: List<Valor.VectorComplejo>,
    val todosReales: Boolean,
    /** Si todos los valores propios son reales, los vectores como columnas de una matriz real. */
    val matrizVectores: Valor.Matriz?,
    val iteraciones: Int,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("valores propios", valores))
        if (matrizVectores != null) add(Salida("vectores propios", matrizVectores))
        else vectores.take(MAX_SALIDAS).forEachIndexed { k, v -> add(Salida("vector propio ${k + 1}", v)) }
    }

    override fun toString() = "ValoresPropiosGeneral(n=${vectores.size})"

    companion object {
        const val MAX_SALIDAS = 12
    }
}

object ValoresPropios {
    /** Valores y vectores propios de una matriz cuadrada cualquiera. */
    fun general(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ValoresPropiosGeneral> {
        val schur = when (val r = SchurReal.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
            is Resultado.Exito -> r
        }
        val n = a.filas
        val lambda = schur.valor.valores
        val densa = MatrizDensa.de(a)
        val escala = max(Normas.norma1(densa), 1e-300)
        val avisos = ArrayList<Aviso>()
        avisos.addAll(schur.avisos)
        // pares de valores propios casi iguales
        val tolMultiple = sqrt(EPS) * escala
        var multiples = false
        for (i in 0 until n) for (j in i + 1 until n) if (hypot(lambda.re(i) - lambda.re(j), lambda.im(i) - lambda.im(j)) <= tolMultiple) multiples = true
        if (multiples) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Hay valores propios múltiples o casi iguales: la iteración inversa puede devolver el MISMO vector para todos ellos (no halla la base de un subespacio propio de dimensión > 1)."))
        val vectores = ArrayList<VectorPropioComplejo>()
        var peor = 0.0
        val rng = Rng(12345L)
        for (k in 0 until n) {
            ctx.punto()
            val v = iteracionInversa(densa, lambda.re(k), lambda.im(k), escala, rng, ctx)
                ?: return Resultado.fallo(ErrorNumerico.NoConverge(8, 8, "la iteración inversa no convergió para el valor propio ${k + 1}"))
            vectores.add(v)
            peor = max(peor, residuoPropio(densa, lambda.re(k), lambda.im(k), v) / escala)
        }
        val todosReales = (0 until n).all { lambda.im(it) == 0.0 }
        val matriz = if (todosReales) Valor.Matriz(n, n, DoubleArray(n * n) { vectores[it % n].re[it / n] }) else null
        val tol = 1e4 * n * EPS
        if (peor > tol) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "‖A·v − λ·v‖/‖A‖ llega a ${"%.2e".formatearRaiz(peor)}: algún valor propio está mal condicionado (matriz muy no normal)."))
        return Resultado.exito(
            ValoresPropiosGeneral(lambda, vectores.map { Valor.VectorComplejo(it.re, it.im) }, todosReales, matriz, schur.iteraciones),
            CriterioParada.MetodoDirecto, MetodoId.MATRICES_EIG_GENERAL,
            iteraciones = schur.iteraciones,
            residuo = Residuo(peor * escala, escala, "máx ‖A·v − λ·v‖₂ (v unitario)"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A·v − λ·v‖₂/‖A‖₁ ≤ 1e4·n·ε para cada par (λ, v)", peor <= tol, peor),
        )
    }

    /** ‖A·v − λ·v‖₂ con v de norma 1. */
    private fun residuoPropio(a: MatrizDensa, lre: Double, lim: Double, v: VectorPropioComplejo): Double {
        val n = a.filas
        val r = DoubleArray(2 * n)
        for (i in 0 until n) {
            var sr = 0.0
            var si = 0.0
            for (j in 0 until n) {
                sr += a[i, j] * v.re[j]
                si += a[i, j] * v.im[j]
            }
            r[i] = sr - (lre * v.re[i] - lim * v.im[i])
            r[n + i] = si - (lre * v.im[i] + lim * v.re[i])
        }
        return Normas.norma2(r)
    }

    /** Iteración inversa para λ = lre + i·lim (real o complejo): devuelve el vector propio unitario o `null`. */
    internal fun iteracionInversa(a: MatrizDensa, lre: Double, lim: Double, escala: Double, rng: Rng, ctx: ContextoCalculo): VectorPropioComplejo? {
        val n = a.filas
        if (n == 1) return VectorPropioComplejo(doubleArrayOf(1.0), doubleArrayOf(0.0))
        val delta = sqrt(EPS) * escala
        var xr = DoubleArray(n) { 0.5 + rng.siguienteDouble() }
        var xi = DoubleArray(n) { if (lim != 0.0) rng.siguienteDouble() - 0.5 else 0.0 }
        // (A − μI) con μ = λ + δ, factorizada UNA vez en aritmética compleja
        val lu = ComplejaLU(a, lre + delta, lim)
        var anterior = Double.NaN
        repeat(8) { paso ->
            ctx.punto()
            val (yr, yi) = lu.resolver(xr, xi)
            val norma = hypot(Normas.norma2(yr), Normas.norma2(yi))
            if (!norma.isFinite() || norma == 0.0) return null
            xr = DoubleArray(n) { yr[it] / norma }
            xi = DoubleArray(n) { yi[it] / norma }
            // el crecimiento ‖y‖ ≈ 1/|λ − μ| se estabiliza cuando x converge
            if (paso >= 1 && abs(norma - anterior) <= 1e-6 * norma) return normalizar(xr, xi)
            anterior = norma
        }
        return normalizar(xr, xi)
    }

    /** Longitud 1 y el componente de mayor módulo real y positivo (la fase queda fijada). */
    private fun normalizar(xr: DoubleArray, xi: DoubleArray): VectorPropioComplejo {
        val n = xr.size
        var mejor = 0
        var mod = -1.0
        for (i in 0 until n) {
            val m = hypot(xr[i], xi[i])
            if (m > mod * (1 + 1e-12)) { mod = m; mejor = i }
        }
        val fr = xr[mejor] / mod
        val fi = -xi[mejor] / mod // conjugado de la fase del componente mayor
        val re = DoubleArray(n) { xr[it] * fr - xi[it] * fi }
        val im = DoubleArray(n) { xr[it] * fi + xi[it] * fr }
        val norma = hypot(Normas.norma2(re), Normas.norma2(im))
        for (i in 0 until n) {
            re[i] /= norma
            im[i] /= norma
            if (abs(im[i]) <= 1e-300) im[i] = 0.0
        }
        return VectorPropioComplejo(re, im)
    }

    /** LU con pivoteo parcial de A − μI en aritmética compleja (μ = mre + i·mim). */
    internal class ComplejaLU(a: MatrizDensa, mre: Double, mim: Double) {
        private val n = a.filas
        private val re = Array(n) { i -> DoubleArray(n) { j -> a[i, j] - if (i == j) mre else 0.0 } }
        private val im = Array(n) { i -> DoubleArray(n) { j -> if (i == j) -mim else 0.0 } }
        private val piv = IntArray(n) { it }

        init {
            for (k in 0 until n) {
                var p = k
                var mayor = hypot(re[k][k], im[k][k])
                for (i in k + 1 until n) {
                    val m = hypot(re[i][k], im[i][k])
                    if (m > mayor) { mayor = m; p = i }
                }
                if (p != k) {
                    val tr = re[k]; re[k] = re[p]; re[p] = tr
                    val ti = im[k]; im[k] = im[p]; im[p] = ti
                    val t = piv[k]; piv[k] = piv[p]; piv[p] = t
                }
                if (mayor == 0.0) { re[k][k] = 1e-300 }
                val dr = re[k][k]
                val di = im[k][k]
                val den = dr * dr + di * di
                for (i in k + 1 until n) {
                    // multiplicador = a_ik / a_kk (complejo)
                    val ar = re[i][k]
                    val ai = im[i][k]
                    val mr = (ar * dr + ai * di) / den
                    val mi = (ai * dr - ar * di) / den
                    re[i][k] = mr
                    im[i][k] = mi
                    for (j in k + 1 until n) {
                        re[i][j] -= mr * re[k][j] - mi * im[k][j]
                        im[i][j] -= mr * im[k][j] + mi * re[k][j]
                    }
                }
            }
        }

        fun resolver(br: DoubleArray, bi: DoubleArray): Pair<DoubleArray, DoubleArray> {
            val xr = DoubleArray(n) { br[piv[it]] }
            val xi = DoubleArray(n) { bi[piv[it]] }
            for (i in 0 until n) {
                var sr = xr[i]
                var si = xi[i]
                for (j in 0 until i) {
                    sr -= re[i][j] * xr[j] - im[i][j] * xi[j]
                    si -= re[i][j] * xi[j] + im[i][j] * xr[j]
                }
                xr[i] = sr
                xi[i] = si
            }
            for (i in n - 1 downTo 0) {
                var sr = xr[i]
                var si = xi[i]
                for (j in i + 1 until n) {
                    sr -= re[i][j] * xr[j] - im[i][j] * xi[j]
                    si -= re[i][j] * xi[j] + im[i][j] * xr[j]
                }
                val dr = re[i][i]
                val di = im[i][i]
                val den = dr * dr + di * di
                xr[i] = (sr * dr + si * di) / den
                xi[i] = (si * dr - sr * di) / den
            }
            return xr to xi
        }
    }
}
