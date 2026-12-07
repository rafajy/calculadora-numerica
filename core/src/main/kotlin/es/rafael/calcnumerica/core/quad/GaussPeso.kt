package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import es.rafael.calcnumerica.core.special.Gamma
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** El peso w(x) de una cuadratura gaussiana (fase 28B). */
enum class PesoGauss {
    /** x^α·e^(−x) en [0, ∞) (Laguerre generalizado; α = 0 es el de Laguerre). */
    LAGUERRE,

    /** e^(−x²) en (−∞, ∞). */
    HERMITE,

    /** (1 − x)^α·(1 + x)^β en [−1, 1] (α = β = −½ es Chebyshev; α = β = 0, Legendre). */
    JACOBI,
}

/** Los n nodos y pesos de una regla gaussiana: ∫ w(x)·f(x) dx ≈ Σ pesos[i]·f(nodos[i]). */
class ReglaGaussiana(val nodos: DoubleArray, val pesos: DoubleArray)

/** La integral con peso: el valor de la regla de n puntos y el de la de 2n (con el que se estima el error). */
class IntegralConPeso(val valor: Double, val conDoble: Double, val regla: ReglaGaussiana) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("Integral", Valor.Escalar(valor)), Salida("con 2n puntos", Valor.Escalar(conDoble)))
    override fun toString() = "IntegralConPeso($valor, n = ${regla.nodos.size})"
}

/**
 * **Cuadraturas gaussianas con peso por Golub–Welsch** (Golub y Welsch, *Math. Comp.* 23, 1969; Gautschi, *Orthogonal Polynomials*, 2004, §3.1):
 * los nodos de la regla de n puntos son los valores propios de la matriz de Jacobi, la tridiagonal simétrica con los coeficientes aₖ y √bₖ de la
 * recurrencia de los polinomios ortogonales del peso, y los pesos, μ₀ por el cuadrado de la primera componente de cada vector propio.
 *
 * - Valores propios por el método QL con desplazamientos implícitos (Numerical Recipes 3.ª ed., §11.4, `tqli`).
 * - Después, cada nodo se pule con dos pasos de Newton sobre pₙ (evaluado por la recurrencia ortonormal), y su peso se calcula por la fórmula de
 *   Christoffel wᵢ = μ₀/Σₖ p̂ₖ(xᵢ)², que equivale a la de Golub–Welsch pero tiene error relativo pequeño también en los pesos diminutos.
 * - La regla de n puntos es exacta para polinomios de grado ≤ 2n − 1. El error se estima con la de 2n puntos (2·|Q₂ₙ − Qₙ|, más el redondeo), y la
 *   integral se contrasta con un método adaptativo sobre w(x)·f(x): límites infinitos (Laguerre y Hermite) o, en Jacobi, Gauss-Kronrod tras el
 *   cambio de variable que quita las singularidades de los extremos.
 */
object GaussPeso {
    const val N_MAXIMO = 200
    private const val EPS = 2.220446049250313e-16

    /** La regla de n puntos; `null` si los parámetros no valen (α, β > −1; 1 ≤ n ≤ [N_MAXIMO]). */
    fun regla(peso: PesoGauss, n: Int, alfa: Double = 0.0, beta: Double = 0.0): ReglaGaussiana? {
        if (n !in 1..N_MAXIMO || problema(peso, alfa, beta) != null) return null
        val a = DoubleArray(n)
        val b = DoubleArray(n) // b[k] = √bₖ, el coeficiente entre p̂ₖ₋₁ y p̂ₖ (b[0] no se usa)
        val mu0: Double
        when (peso) {
            PesoGauss.LAGUERRE -> {
                for (k in 0 until n) a[k] = 2.0 * k + alfa + 1
                for (k in 1 until n) b[k] = sqrt(k * (k + alfa))
                mu0 = Gamma.gamma(alfa + 1)
            }
            PesoGauss.HERMITE -> {
                for (k in 1 until n) b[k] = sqrt(k / 2.0)
                mu0 = sqrt(PI)
            }
            PesoGauss.JACOBI -> {
                val s = alfa + beta
                for (k in 0 until n) {
                    val d = 2.0 * k + s
                    a[k] = if (k == 0) (beta - alfa) / (s + 2) else (beta * beta - alfa * alfa) / (d * (d + 2))
                }
                for (k in 1 until n) {
                    val d = 2.0 * k + s
                    // k = 1: el factor (k + α + β) del numerador se cancela con (2k + α + β − 1) del denominador (que vale 0 si α + β = −1)
                    b[k] = if (k == 1) sqrt(4 * (1 + alfa) * (1 + beta) / ((2 + s) * (2 + s) * (3 + s)))
                    else sqrt(4.0 * k * (k + alfa) * (k + beta) * (k + s) / (d * d * (d + 1) * (d - 1)))
                }
                mu0 = exp((s + 1) * ln(2.0) + Gamma.lgamma(alfa + 1) + Gamma.lgamma(beta + 1) - Gamma.lgamma(s + 2))
            }
        }
        val x = valoresPropios(a, b) ?: return null
        val w = DoubleArray(n)
        for (i in 0 until n) {
            repeat(2) {
                val (p, dp) = ortonormal(a, b, x[i], n)
                if (dp != 0.0 && dp.isFinite() && p.isFinite()) {
                    val nuevo = x[i] - p / dp
                    if (abs(nuevo - x[i]) <= 1e-8 * max(1.0, abs(x[i]))) x[i] = nuevo
                }
            }
            var suma = 0.0
            var anterior = 0.0
            var actual = 1.0 // p̂₀ = 1 (con el peso normalizado a μ₀ = 1)
            for (k in 0 until n) {
                suma += actual * actual
                if (k == n - 1) break
                val siguiente = ((x[i] - a[k]) * actual - (if (k > 0) b[k] * anterior else 0.0)) / b[k + 1]
                anterior = actual
                actual = siguiente
            }
            w[i] = mu0 / suma
        }
        return ReglaGaussiana(x, w)
    }

    /** p̂ₙ(x) y su derivada (salvo un factor común, que Newton no necesita) por la recurrencia de tres términos. */
    private fun ortonormal(a: DoubleArray, b: DoubleArray, x: Double, n: Int): Pair<Double, Double> {
        var p0 = 0.0
        var p1 = 1.0
        var d0 = 0.0
        var d1 = 0.0
        for (k in 0 until n) {
            val bk = if (k > 0) b[k] else 0.0
            val bk1 = if (k + 1 < n) b[k + 1] else 1.0 // el último paso, mónico: el factor no cambia el cero
            val p2 = ((x - a[k]) * p1 - bk * p0) / bk1
            val d2 = ((x - a[k]) * d1 + p1 - bk * d0) / bk1
            p0 = p1
            p1 = p2
            d0 = d1
            d1 = d2
        }
        return p1 to d1
    }

    /** Valores propios de la tridiagonal simétrica (diagonal [diag], subdiagonal b[1..n−1]) por QL implícito; ordenados; `null` si no converge. */
    private fun valoresPropios(diag: DoubleArray, sub: DoubleArray): DoubleArray? {
        val n = diag.size
        val d = diag.copyOf()
        val e = DoubleArray(n)
        for (i in 0 until n - 1) e[i] = sub[i + 1]
        for (l in 0 until n) {
            var iter = 0
            while (true) {
                var m = l
                while (m < n - 1) {
                    val dd = abs(d[m]) + abs(d[m + 1])
                    if (abs(e[m]) <= EPS * dd) break
                    m++
                }
                if (m == l) break
                if (iter++ == 60) return null
                var g = (d[l + 1] - d[l]) / (2.0 * e[l])
                var r = hypot(g, 1.0)
                g = d[m] - d[l] + e[l] / (g + if (g >= 0) r else -r)
                var s = 1.0
                var c = 1.0
                var p = 0.0
                var i = m - 1
                var cortado = false
                while (i >= l) {
                    val f = s * e[i]
                    val bb = c * e[i]
                    r = hypot(f, g)
                    e[i + 1] = r
                    if (r == 0.0) {
                        d[i + 1] -= p
                        e[m] = 0.0
                        cortado = true
                        break
                    }
                    s = f / r
                    c = g / r
                    g = d[i + 1] - p
                    r = (d[i] - g) * s + 2.0 * c * bb
                    p = s * r
                    d[i + 1] = g + p
                    g = c * r - bb
                    i--
                }
                if (cortado) continue
                d[l] -= p
                e[l] = g
                e[m] = 0.0
            }
        }
        d.sort()
        return d
    }

    /** Por qué α o β no valen, o `null`. */
    fun problema(peso: PesoGauss, alfa: Double, beta: Double): String? = when {
        peso == PesoGauss.HERMITE -> null
        !(alfa > -1) || !alfa.isFinite() -> "α debe ser un número mayor que −1 (si no, el peso no es integrable)"
        peso == PesoGauss.JACOBI && (!(beta > -1) || !beta.isFinite()) -> "β debe ser un número mayor que −1 (si no, el peso no es integrable)"
        else -> null
    }

    /** El peso w(x) en un punto (para la comprobación adaptativa). */
    fun w(peso: PesoGauss, alfa: Double, beta: Double, x: Double): Double = when (peso) {
        PesoGauss.LAGUERRE -> if (x <= 0) (if (alfa == 0.0 && x == 0.0) 1.0 else 0.0) else exp(alfa * ln(x) - x)
        PesoGauss.HERMITE -> exp(-x * x)
        PesoGauss.JACOBI -> (1 - x).pow(alfa) * (1 + x).pow(beta)
    }

    /** ∫ w(x)·f(x) dx con la regla de [n] puntos (con la de 2n se estima el error). */
    fun integrar(f: FuncionEscalar, peso: PesoGauss, n: Int, alfa: Double, beta: Double, ctx: ContextoCalculo): Resultado<IntegralConPeso> {
        if (n !in 1..N_MAXIMO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "el número de nodos debe estar entre 1 y $N_MAXIMO"))
        problema(peso, alfa, beta)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido(if (it.startsWith("β")) "β" else "α", it)) }
        val rn = regla(peso, n, alfa, beta) ?: return Resultado.fallo(ErrorNumerico.NoConverge(60, 60, "los valores propios de la matriz de Jacobi no convergieron"))
        val r2 = regla(peso, minOf(2 * n, 2 * N_MAXIMO), alfa, beta)
            ?: return Resultado.fallo(ErrorNumerico.NoConverge(60, 60, "los valores propios de la matriz de Jacobi no convergieron"))
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val valores = DoubleArray(n)
            fun aplicar(r: ReglaGaussiana, guardar: Boolean): DoubleArray {
                var s = 0.0
                var absoluta = 0.0
                for (i in r.nodos.indices) {
                    ctx.punto()
                    if (r.pesos[i] == 0.0) continue // un peso que se ha ido a 0 (nodos muy alejados de Laguerre o Hermite) no aporta nada
                    val fx = c.en(r.nodos[i])
                    if (guardar) valores[i] = fx
                    val v = r.pesos[i] * fx
                    s += v
                    absoluta += abs(v)
                }
                return doubleArrayOf(s, absoluta)
            }
            val qn = aplicar(rn, true)
            val q2 = aplicar(r2, false)
            // |Qₙ − I| ≤ |Qₙ − Q₂ₙ| + |Q₂ₙ − I| ≤ 2·|Qₙ − Q₂ₙ| mientras Q₂ₙ sea al menos el doble de precisa que Qₙ (más el redondeo)
            val error = 2 * abs(q2[0] - qn[0]) + 4 * EPS * max(qn[1], q2[1])
            val avisos = ArrayList<Aviso>()
            if (abs(q2[0] - qn[0]) > 1e-6 * max(abs(q2[0]), qn[1] * 1e-3)) {
                avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La regla de $n puntos y la de ${2 * n} difieren mucho: f no se parece a un polinomio en la zona donde pesa w(x). Aumenta n o usa un método adaptativo."))
            }
            val comprobacion = comprobar(f, peso, alfa, beta, qn[0], error, qn[1], ctx, avisos)
            val traza = Traza(listOf("i", "xᵢ", "wᵢ", "f(xᵢ)"), rn.nodos.indices.map { i -> doubleArrayOf(i + 1.0, rn.nodos[i], rn.pesos[i], valores[i]) })
            return Resultado.exito(
                IntegralConPeso(qn[0], q2[0], rn),
                CriterioParada.PasosFijos(n.toLong()),
                MetodoId.INTEG_GAUSS_PESO,
                errorEstimado = ErrorEstimado(error, if (qn[0] != 0.0) error / abs(qn[0]) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
                residuo = null,
                iteraciones = n,
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = traza,
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }

    /**
     * ∫₋₁¹ (1 − x)^α(1 + x)^β f(x) dx sin las singularidades de los extremos: en [0, 1], 1 − x = t^(1/(α+1)) convierte (1 − x)^α dx en dt/(α + 1),
     * y en [−1, 0], 1 + x = s^(1/(β+1)) hace lo mismo con (1 + x)^β; las dos integrales en [0, 1] se hacen con Gauss-Kronrod global.
     */
    private fun jacobiSinSingularidades(f: FuncionEscalar, alfa: Double, beta: Double, ctx: ContextoCalculo): Resultado<Integral> {
        val pa = 1 / (alfa + 1)
        val pb = 1 / (beta + 1)
        val derecha = FuncionEscalar { t -> val x = 1 - t.pow(pa); pa * (1 + x).pow(beta) * f.evaluar(x) }
        val izquierda = FuncionEscalar { t -> val x = -1 + t.pow(pb); pb * (1 - x).pow(alfa) * f.evaluar(x) }
        val p = ParametrosIntegral(0.0, 1e-12, 2000)
        val d = GaussKronrodGlobal.integrar(derecha, 0.0, 1.0, p, ctx) as? Resultado.Exito ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "en [0, 1]"))
        val i = GaussKronrodGlobal.integrar(izquierda, 0.0, 1.0, p, ctx) as? Resultado.Exito ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "en [−1, 0]"))
        val e = (d.errorEstimado?.absoluto ?: 0.0) + (i.errorEstimado?.absoluto ?: 0.0)
        return Resultado.exito(Integral(d.valor.valor + i.valor.valor), CriterioParada.ToleranciaRelativa(1e-12), MetodoId.INTEG_GK_GLOBAL, errorEstimado = ErrorEstimado(e, null, OrigenError.EMBEBIDO))
    }

    /** Contraste con un método adaptativo sobre w(x)·f(x). */
    private fun comprobar(
        f: FuncionEscalar, peso: PesoGauss, alfa: Double, beta: Double, valor: Double, error: Double, escala: Double, ctx: ContextoCalculo, avisos: MutableList<Aviso>,
    ): Comprobacion? {
        val g = FuncionEscalar { x -> w(peso, alfa, beta, x) * f.evaluar(x) }
        val (nombre, r) = when (peso) {
            PesoGauss.LAGUERRE -> "Límites infinitos" to LimitesInfinitos.integrar(g, 0.0, Double.POSITIVE_INFINITY, ParametrosIntegral(0.0, 1e-10, 5000), ctx)
            PesoGauss.HERMITE -> "Límites infinitos" to LimitesInfinitos.integrar(g, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, ParametrosIntegral(0.0, 1e-10, 5000), ctx)
            PesoGauss.JACOBI -> "Gauss-Kronrod con cambio de variable" to jacobiSinSingularidades(f, alfa, beta, ctx)
        }
        if (r !is Resultado.Exito) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comprobar con $nombre: no convergió sobre w(x)·f(x)."))
            return null
        }
        val otro = r.valor.valor
        val errOtro = r.errorEstimado?.absoluto ?: 0.0
        val discrepancia = abs(valor - otro)
        val superada = discrepancia <= 5 * (error + errOtro) + 1e-9 * max(escala, abs(otro))
        if (!superada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "$nombre da ${"%.15g".formatearRaiz(otro)} sobre w(x)·f(x): la regla gaussiana no es fiable para este f (aumenta n)."))
        }
        return Comprobacion(nombre, superada, discrepancia)
    }
}
