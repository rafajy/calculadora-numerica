package es.rafael.calcnumerica.core.bvp

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.interp.FormulaLegible
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * **Diferencias finitas** para y″ = p(t)·y′ + q(t)·y + r(t) en [a, b] con N subintervalos (SPEC §14; LeVeque, *Finite Difference Methods for
 * ODEs and PDEs*, cap. 2): diferencias centradas de orden 2 en los nodos interiores y, en un extremo con Neumann o Robin, el **punto fantasma**
 * y₋₁ = y₁ − 2h(γ − cy·y₀)/cd, que mantiene el orden 2. El sistema es tridiagonal y se resuelve con el **algoritmo de Thomas**: O(N)
 * operaciones y memoria lineal. Se detectan Neumann-Neumann incompatible o sin unicidad (q ≡ 0) y, en general, un problema homogéneo con
 * soluciones no nulas (valor propio), estimando el menor autovalor del sistema por iteración inversa.
 */
object DiferenciasFinitas {
    const val MAX_SUBINTERVALOS = 1_000_000

    fun resolver(
        ecuacion: EcuacionLineal,
        problema: ProblemaContorno,
        n: Int,
        evaluarEn: DoubleArray = DoubleArray(0),
        comprobar: Boolean = true,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SolucionContorno> {
        problema.problema()?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("problema", it)) }
        if (n !in 2..MAX_SUBINTERVALOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("subintervalos", "N debe estar entre 2 y $MAX_SUBINTERVALOS"))
        evaluarEn.firstOrNull { !(it >= problema.a && it <= problema.b) }?.let {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "t = ${FormulaLegible.corto(it)} está fuera de [a, b]"))
        }
        return try {
            Compatibilidad.neumannNeumann(ecuacion, problema)?.let { return Resultado.fallo(it) }
            val s = resolverMalla(ecuacion, problema, n, ctx) ?: return Resultado.fallo(ErrorNumerico.SinUnicidad(VALOR_PROPIO))
            var errorEstimado: ErrorEstimado? = null
            var comprobacion: Comprobacion? = null
            if (comprobar && 2L * n <= MAX_SUBINTERVALOS) {
                val fino = resolverMalla(ecuacion, problema, 2 * n, ctx)
                if (fino != null) {
                    var dif = 0.0
                    var escala = 0.0
                    for (i in 0..n) { dif = max(dif, abs(s.y[i] - fino.y[2 * i])); escala = max(escala, abs(fino.y[2 * i])) }
                    val absoluto = dif * 4 / 3
                    val relativo = if (escala > 0) absoluto / escala else null
                    errorEstimado = ErrorEstimado(absoluto, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
                    val rel = relativo ?: absoluto
                    comprobacion = Comprobacion("repetir con 2N subintervalos (Richardson con orden 2)", rel <= 1e-4, rel)
                }
            }
            val sol = s.solucion(evaluarEn)
            Resultado.exito(sol, CriterioParada.MetodoDirecto, MetodoId.BVP_DIFERENCIAS, errorEstimado = errorEstimado, iteraciones = 1, evaluaciones = 3L * (n + 1), comprobacion = comprobacion)
        } catch (e: NoDefinida) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.t, "p, q o r no están definidas (o no son finitas) en t = ${FormulaLegible.corto(e.t)}"))
        }
    }

    internal const val VALOR_PROPIO = "el problema homogéneo tiene soluciones no nulas (es un valor propio), así que hay infinitas soluciones o ninguna; cambia las condiciones o el intervalo"

    internal class NoDefinida(val t: Double) : ExcepcionLigera(null)

    internal class Malla(val t: DoubleArray, val y: DoubleArray, val dy: DoubleArray, val d2y: DoubleArray) {
        fun solucion(puntos: DoubleArray): SolucionContorno {
            val provisional = SolucionContorno(MetodoId.BVP_DIFERENCIAS, t, y, dy, d2y, DoubleArray(0), DoubleArray(0))
            val f = provisional.comoTabulada()
            return SolucionContorno(MetodoId.BVP_DIFERENCIAS, t, y, dy, d2y, puntos, DoubleArray(puntos.size) { f.evaluar(puntos[it]) ?: Double.NaN })
        }
    }

    internal fun evaluar(f: (Double) -> Double, t: Double): Double {
        val v = f(t)
        if (!v.isFinite()) throw NoDefinida(t)
        return v
    }

    /** Monta y resuelve el sistema; `null` si es singular o casi (valor propio). */
    private fun resolverMalla(ec: EcuacionLineal, pr: ProblemaContorno, n: Int, ctx: ContextoCalculo): Malla? {
        ctx.reservarCeldas(10L * (n + 1))
        val h = (pr.b - pr.a) / n
        val t = DoubleArray(n + 1) { if (it == n) pr.b else pr.a + it * h }
        val p = DoubleArray(n + 1)
        val q = DoubleArray(n + 1)
        val r = DoubleArray(n + 1)
        for (i in 0..n) {
            if (i % 4096 == 0) ctx.punto()
            p[i] = evaluar(ec.p, t[i]); q[i] = evaluar(ec.q, t[i]); r[i] = evaluar(ec.r, t[i])
        }
        ctx.contarEvaluaciones(3 * (n + 1))
        val inf = DoubleArray(n + 1) // inf[i]: coeficiente de y_{i−1} en la fila i
        val diag = DoubleArray(n + 1)
        val sup = DoubleArray(n + 1) // sup[i]: coeficiente de y_{i+1} en la fila i
        val rhs = DoubleArray(n + 1)
        val h2 = h * h
        for (i in 1 until n) {
            inf[i] = 1 + h * p[i] / 2
            diag[i] = -2 - h2 * q[i]
            sup[i] = 1 - h * p[i] / 2
            rhs[i] = h2 * r[i]
        }
        val ca = pr.izquierda
        if (ca.cd == 0.0) { diag[0] = 1.0; rhs[0] = ca.gamma / ca.cy } else {
            val k = 1 + h * p[0] / 2
            diag[0] = -2 - h2 * q[0] + k * 2 * h * ca.cy / ca.cd
            sup[0] = 2.0
            rhs[0] = h2 * r[0] + k * 2 * h * ca.gamma / ca.cd
        }
        val cb = pr.derecha
        if (cb.cd == 0.0) { diag[n] = 1.0; rhs[n] = cb.gamma / cb.cy } else {
            val k = 1 - h * p[n] / 2
            inf[n] = 2.0
            diag[n] = -2 - h2 * q[n] - k * 2 * h * cb.cy / cb.cd
            rhs[n] = h2 * r[n] - k * 2 * h * cb.gamma / cb.cd
        }
        val y = thomas(inf, diag, sup, rhs, ctx) ?: return null
        if (valorPropio(inf, diag, sup, h, q, pr, ctx)) return null
        val dy = DoubleArray(n + 1)
        for (i in 1 until n) dy[i] = (y[i + 1] - y[i - 1]) / (2 * h)
        dy[0] = if (ca.cd != 0.0) (ca.gamma - ca.cy * y[0]) / ca.cd else (-3 * y[0] + 4 * y[1] - y[2]) / (2 * h)
        dy[n] = if (cb.cd != 0.0) (cb.gamma - cb.cy * y[n]) / cb.cd else (3 * y[n] - 4 * y[n - 1] + y[n - 2]) / (2 * h)
        val d2y = DoubleArray(n + 1) { p[it] * dy[it] + q[it] * y[it] + r[it] }
        return Malla(t, y, dy, d2y)
    }

    /** Thomas sin pivoteo (Press et al., §2.4); `null` si un pivote es ≈ 0 relativo a la escala. */
    internal fun thomas(inf: DoubleArray, diag: DoubleArray, sup: DoubleArray, d: DoubleArray, ctx: ContextoCalculo): DoubleArray? {
        val n = diag.size
        var escala = 0.0
        for (i in 0 until n) escala = max(escala, max(abs(diag[i]), max(abs(inf[i]), abs(sup[i]))))
        val umbral = 4 * 2.220446049250313E-16 * escala
        val cp = DoubleArray(n)
        val dp = DoubleArray(n)
        for (i in 0 until n) {
            if (i % 8192 == 0) ctx.punto()
            val pivote = diag[i] - (if (i > 0) inf[i] * cp[i - 1] else 0.0)
            if (!(abs(pivote) > umbral)) return null
            cp[i] = sup[i] / pivote
            dp[i] = (d[i] - (if (i > 0) inf[i] * dp[i - 1] else 0.0)) / pivote
        }
        val x = DoubleArray(n)
        x[n - 1] = dp[n - 1]
        for (i in n - 2 downTo 0) x[i] = dp[i] - cp[i] * x[i + 1]
        return if (x.all { it.isFinite() }) x else null
    }

    /**
     * ¿Es el problema (casi) un valor propio? Se estima el menor |λ| del sistema por iteración inversa (8 pasos de Thomas): el del operador
     * continuo es μ ≈ λ/h². En un valor propio verdadero, μ no es 0 sino el error de discretización del autovalor, ≈ μₖ²h²/12 con
     * μₖ ≲ máx|q| + (π/(b − a))²; se declara valor propio si μ < h²·(máx|q| + (π/(b − a))²)²/4 (un margen de 3 sobre ese error).
     */
    private fun valorPropio(inf: DoubleArray, diag: DoubleArray, sup: DoubleArray, h: Double, q: DoubleArray, pr: ProblemaContorno, ctx: ContextoCalculo): Boolean {
        val n = diag.size
        var x = DoubleArray(n) { 1.0 + 0.01 * (it % 7) }
        var lambda = Double.POSITIVE_INFINITY
        repeat(8) {
            val norma = sqrt(x.sumOf { it * it })
            for (i in 0 until n) x[i] /= norma
            val z = thomas(inf, diag, sup, x, ctx) ?: return true
            val nz = sqrt(z.sumOf { it * it })
            if (nz == 0.0) return false
            lambda = 1 / nz
            x = z
        }
        val mu = lambda / (h * h)
        val l = pr.b - pr.a
        val escala = q.maxOf { abs(it) } + (Math.PI / l) * (Math.PI / l)
        return mu < h * h * escala * escala / 4
    }
}

/**
 * **Compatibilidad de Neumann-Neumann** (SPEC §14): con y′ fijada en los dos extremos y q ≡ 0, la ecuación (e^(−P)y′)′ = e^(−P)·r (P = ∫p)
 * exige W(b)·y′(b) − y′(a) = ∫ₐᵇ W·r con W = e^(−∫ₐᵗ p); si se cumple, y + C también es solución (sin unicidad); si no, no hay ninguna
 * (incompatible). Las integrales, por trapecios en una malla fina (≥ 4000 tramos).
 */
internal object Compatibilidad {
    fun neumannNeumann(ec: EcuacionLineal, pr: ProblemaContorno): ErrorNumerico? {
        if (!pr.izquierda.esNeumann || !pr.derecha.esNeumann) return null
        val m = 4000
        val l = pr.b - pr.a
        val h = l / m
        val t = DoubleArray(m + 1) { if (it == m) pr.b else pr.a + it * h }
        for (ti in t) if (abs(DiferenciasFinitas.evaluar(ec.q, ti)) * l * l > 1e-14) return null // q ≠ 0: el problema puede tener solución única
        val alfa = pr.izquierda.gamma / pr.izquierda.cd
        val beta = pr.derecha.gamma / pr.derecha.cd
        var integralP = 0.0
        var w = 1.0
        var pAnterior = DiferenciasFinitas.evaluar(ec.p, t[0])
        var wrAnterior = DiferenciasFinitas.evaluar(ec.r, t[0])
        var integral = 0.0
        var integralAbs = 0.0
        for (i in 1..m) {
            val pi = DiferenciasFinitas.evaluar(ec.p, t[i])
            integralP += 0.5 * h * (pAnterior + pi)
            pAnterior = pi
            w = exp(-integralP)
            val wr = w * DiferenciasFinitas.evaluar(ec.r, t[i])
            integral += 0.5 * h * (wrAnterior + wr)
            integralAbs += 0.5 * h * (abs(wrAnterior) + abs(wr))
            wrAnterior = wr
        }
        val lado = w * beta - alfa
        val escala = abs(w * beta) + abs(alfa) + integralAbs
        return if (abs(lado - integral) <= 1e-6 * max(escala, Double.MIN_VALUE) || escala == 0.0) {
            ErrorNumerico.SinUnicidad("con y′ fijada en los dos extremos y q ≡ 0, si y es solución también lo es y + C; fija y en algún extremo (Dirichlet o Robin)")
        } else {
            ErrorNumerico.ProblemaIncompatible(
                "con y′ fijada en los dos extremos y q ≡ 0 hace falta W(b)·y′(b) − y′(a) = ∫ W·r (W = e^(−∫p); si p = 0, y′(b) − y′(a) = ∫ r), " +
                    "y aquí el lado izquierdo es ${FormulaLegible.corto(lado)} y la integral ${FormulaLegible.corto(integral)}",
            )
        }
    }
}
