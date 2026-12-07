package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SchurReal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

/** Cómo se comporta xₙ cuando n → ∞, según el radio espectral ρ (fase 28E). */
enum class ComportamientoRecurrencia { CONVERGE_A_CERO, DIVERGE, ACOTADA, CRECE_POLINOMICAMENTE }

/** Un término de la fórmula cerrada xₙ[j] = Σ wᵢⱼ·λᵢⁿ: el valor propio y sus coeficientes por componente (complejos: (re, im)). */
class TerminoCerrado(val lambdaRe: Double, val lambdaIm: Double, val coefRe: DoubleArray, val coefIm: DoubleArray)

/**
 * Una recurrencia lineal iterada: la órbita x₀…x_N (filas: n y las componentes), el espectro, ρ, el comportamiento y, si la matriz es
 * diagonalizable, la fórmula cerrada (y su texto, con los pares conjugados escritos como rⁿ(a·cos nθ + b·sin nθ)).
 */
class Recurrencia internal constructor(
    val orbita: List<DoubleArray>,
    val valoresPropios: Valor.VectorComplejo,
    val radio: Double,
    val comportamiento: ComportamientoRecurrencia,
    val terminos: List<TerminoCerrado>?,
    val formula: List<String>,
) : ConSalidas {
    val dimension: Int get() = orbita.first().size

    /** La fórmula cerrada evaluada en n (componente [j]); `null` si no hay fórmula. */
    fun cerrada(n: Int, j: Int = 0): Double? {
        val t = terminos ?: return null
        var s = 0.0
        for (k in t) {
            // w·λⁿ en polares: |λ|ⁿ·(cos nθ, sin nθ)
            val r = hypot(k.lambdaRe, k.lambdaIm).pow(n)
            val th = n * atan2(k.lambdaIm, k.lambdaRe)
            val pr = if (k.lambdaIm == 0.0) k.lambdaRe.pow(n) else r * Math.cos(th)
            val pi = if (k.lambdaIm == 0.0) 0.0 else r * Math.sin(th)
            s += k.coefRe[j] * pr - k.coefIm[j] * pi
        }
        return s
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("ρ (radio espectral)", Valor.Escalar(radio)),
        Salida("valores propios", valoresPropios),
        Salida("x final", if (dimension == 1) Valor.Escalar(orbita.last()[0]) else Valor.Vector(orbita.last())),
    )

    override fun toString() = "Recurrencia(ρ = $radio, $comportamiento)"
}

/**
 * **Recurrencias lineales** xₙ₊₁ = A·xₙ y xₙ₊ₖ = c₁xₙ₊ₖ₋₁ + … + cₖxₙ (fase 28E; Elaydi, *An Introduction to Difference Equations*, 3.ª ed., 2005, cap. 2
 * y 3). La escalar de orden k es la matricial con la matriz compañera.
 * - La órbita, iterando (exacta con enteros mientras quepan en un double).
 * - El espectro por la forma de Schur real (6C) y el radio espectral ρ = máx|λ|: ρ < 1 → xₙ → 0; ρ > 1 → crece como ρⁿ; ρ = 1 → acotada si
 *   los valores propios de módulo 1 no son defectivos.
 * - La fórmula cerrada xₙ = Σ wᵢ·λᵢⁿ (los λᵢ distintos): si A es diagonalizable, x₀…x_{m−1} determinan los wᵢ por un sistema de Vandermonde
 *   (complejo), sin calcular vectores propios. Se COMPRUEBA contra la órbita entera; si no cuadra (A no diagonalizable: términos n·λⁿ), no se da.
 *   Con Fibonacci es la fórmula de Binet, Fₙ = (φⁿ − ψⁿ)/√5.
 */
object Recurrencias {
    const val MAX_PASOS = 100_000
    const val MAX_DIMENSION = 12
    private const val EPS = 2.220446049250313e-16

    /** xₙ₊ₖ = c₁xₙ₊ₖ₋₁ + … + cₖxₙ con x₀…x_{k−1} = [iniciales], hasta x_N con N = [pasos]. La salida es la componente escalar. */
    fun escalar(coeficientes: DoubleArray, iniciales: DoubleArray, pasos: Int, ctx: ContextoCalculo): Resultado<Recurrencia> {
        val k = coeficientes.size
        if (k == 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coeficientes", "hace falta al menos un coeficiente"))
        if (k > MAX_DIMENSION) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coeficientes", "como mucho $MAX_DIMENSION (el orden de la recurrencia)"))
        if (iniciales.size != k) return Resultado.fallo(ErrorNumerico.ParametroInvalido("valores iniciales", "una recurrencia de orden $k necesita $k valores iniciales (x₀ … x${k - 1})"))
        if (coeficientes[k - 1] == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coeficientes", "el último, cₖ, no puede ser 0 (la recurrencia sería de orden menor)"))
        if (pasos !in 1..MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "de 1 a $MAX_PASOS"))
        // la órbita escalar
        val xs = DoubleArray(pasos + 1)
        for (i in 0 until minOf(k, pasos + 1)) xs[i] = iniciales[i]
        for (n in k..pasos) {
            if (n % 1024 == 0) ctx.punto()
            var s = 0.0
            for (j in 1..k) s += coeficientes[j - 1] * xs[n - j]
            xs[n] = s
        }
        // la matriz compañera (filas: x_{n+k−1}…x_n)
        val a = DoubleArray(k * k)
        for (j in 0 until k) a[j] = coeficientes[j]
        for (i in 1 until k) a[i * k + i - 1] = 1.0
        return cerrar(Valor.Matriz(k, k, a), xs.map { doubleArrayOf(it) }, MetodoId.ITERACION_RECURRENCIA, ctx)
    }

    /** xₙ₊₁ = A·xₙ desde [x0], hasta x_N. */
    fun matricial(a: Valor.Matriz, x0: DoubleArray, pasos: Int, ctx: ContextoCalculo): Resultado<Recurrencia> {
        val n = a.filas
        if (a.columnas != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("A", "debe ser cuadrada (es ${a.filas}×${a.columnas})"))
        if (n > MAX_DIMENSION) return Resultado.fallo(ErrorNumerico.ParametroInvalido("A", "como mucho $MAX_DIMENSION×$MAX_DIMENSION"))
        if (x0.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x₀", "debe tener $n componentes, como A"))
        if (pasos !in 1..MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "de 1 a $MAX_PASOS"))
        if (!a.esFinito() || x0.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("A", "tiene elementos que no son números finitos"))
        val orbita = ArrayList<DoubleArray>(pasos + 1)
        orbita.add(x0.copyOf())
        var x = x0.copyOf()
        for (p in 1..pasos) {
            if (p % 256 == 0) ctx.punto()
            val y = DoubleArray(n)
            for (i in 0 until n) {
                var s = 0.0
                for (j in 0 until n) s += a[i, j] * x[j]
                y[i] = s
            }
            orbita.add(y)
            x = y
        }
        return cerrar(a, orbita, MetodoId.ITERACION_RECURRENCIA, ctx)
    }

    private fun cerrar(a: Valor.Matriz, orbita: List<DoubleArray>, metodo: MetodoId, ctx: ContextoCalculo): Resultado<Recurrencia> {
        val schur = SchurReal.factorizar(a, ctx) as? Resultado.Exito ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudieron calcular los valores propios"))
        val v = schur.valor.valores
        val m = v.tamano
        val re = DoubleArray(m) { v.re(it) }
        val im = DoubleArray(m) { v.im(it) }
        val radio = (0 until m).maxOf { hypot(re[it], im[it]) }
        val avisos = ArrayList<Aviso>()
        // λ distintos (se agrupan los que coinciden a 1e-9 relativo)
        val escalaL = max(radio, Double.MIN_VALUE)
        val distintos = ArrayList<Pair<Double, Double>>()
        for (i in 0 until m) if (distintos.none { hypot(it.first - re[i], it.second - im[i]) <= 1e-9 * escalaL }) distintos.add(re[i] to im[i])
        val dim = orbita.first().size
        var terminos = vandermonde(distintos, orbita, dim)
        // la fórmula se comprueba con la órbita entera (hasta 500 términos), con la tolerancia que da el tamaño de los términos
        var discrepancia = 0.0
        var cumple = false
        if (terminos != null) {
            val rec = Recurrencia(orbita, v, radio, ComportamientoRecurrencia.ACOTADA, terminos, emptyList())
            cumple = true
            val ultimo = minOf(orbita.size - 1, 500)
            for (n in 0..ultimo) for (j in 0 until dim) {
                val c = rec.cerrada(n, j) ?: 0.0
                val tamano = terminos.sumOf { t -> hypot(t.coefRe[j], t.coefIm[j]) * hypot(t.lambdaRe, t.lambdaIm).pow(n) }
                val d = abs(c - orbita[n][j])
                discrepancia = max(discrepancia, d / max(tamano, Double.MIN_VALUE))
                if (d > 1e-8 * max(tamano, abs(orbita[n][j])) + 1e-300) cumple = false
            }
            if (!cumple) terminos = null
        }
        if (terminos == null) avisos.add(Aviso(CodigoAviso.GENERAL, "Sin fórmula cerrada Σ wᵢλᵢⁿ: la matriz no es diagonalizable (hay un valor propio repetido con un solo vector propio), así que aparecen términos n·λⁿ."))
        val tolRadio = 1e-10
        val comportamiento = when {
            radio < 1 - tolRadio -> ComportamientoRecurrencia.CONVERGE_A_CERO
            radio > 1 + tolRadio -> ComportamientoRecurrencia.DIVERGE
            terminos != null -> ComportamientoRecurrencia.ACOTADA
            else -> ComportamientoRecurrencia.CRECE_POLINOMICAMENTE
        }
        val formula = terminos?.let { t -> (0 until dim).map { j -> texto(t, j, dim) } } ?: emptyList()
        val traza = Traza(listOf("n") + (if (dim == 1) listOf("xₙ") else (1..dim).map { "x$it" }), orbita.mapIndexed { n, x -> doubleArrayOf(n.toDouble(), *x) }.take(2001))
        return Resultado.exito(
            Recurrencia(orbita, v, radio, comportamiento, terminos, formula), CriterioParada.Exacto, metodo,
            iteraciones = orbita.size - 1, avisos = avisos,
            comprobacion = if (terminos != null) Comprobacion("la fórmula cerrada reproduce la órbita", true, discrepancia) else null,
            traza = traza,
        )
    }

    /** Resuelve Σᵢ wᵢ·λᵢᵗ = x_t (t = 0…m−1) por componentes (eliminación de Gauss compleja con pivoteo); `null` si es singular o no hay términos. */
    private fun vandermonde(lambdas: List<Pair<Double, Double>>, orbita: List<DoubleArray>, dim: Int): List<TerminoCerrado>? {
        val m = lambdas.size
        if (orbita.size < m) return null
        // matriz V (m×m) y m×dim términos independientes, en complejos
        val vr = Array(m) { DoubleArray(m) }
        val vi = Array(m) { DoubleArray(m) }
        for (i in 0 until m) {
            var pr = 1.0
            var pi = 0.0
            for (t in 0 until m) {
                vr[t][i] = pr
                vi[t][i] = pi
                val (lr, li) = lambdas[i]
                val nr = pr * lr - pi * li
                pi = pr * li + pi * lr
                pr = nr
            }
        }
        val br = Array(m) { t -> DoubleArray(dim) { orbita[t][it] } }
        val bi = Array(m) { DoubleArray(dim) }
        for (c in 0 until m) {
            var p = c
            for (r in c + 1 until m) if (hypot(vr[r][c], vi[r][c]) > hypot(vr[p][c], vi[p][c])) p = r
            if (hypot(vr[p][c], vi[p][c]) == 0.0) return null
            if (p != c) {
                vr[p] = vr[c].also { vr[c] = vr[p] }; vi[p] = vi[c].also { vi[c] = vi[p] }
                br[p] = br[c].also { br[c] = br[p] }; bi[p] = bi[c].also { bi[c] = bi[p] }
            }
            val dr = vr[c][c]
            val di = vi[c][c]
            val d2 = dr * dr + di * di
            for (r in c + 1 until m) {
                // f = V[r][c]/V[c][c]
                val fr = (vr[r][c] * dr + vi[r][c] * di) / d2
                val fi = (vi[r][c] * dr - vr[r][c] * di) / d2
                for (k in c until m) {
                    val ar = vr[c][k]
                    val ai = vi[c][k]
                    vr[r][k] -= fr * ar - fi * ai
                    vi[r][k] -= fr * ai + fi * ar
                }
                for (k in 0 until dim) {
                    val ar = br[c][k]
                    val ai = bi[c][k]
                    br[r][k] -= fr * ar - fi * ai
                    bi[r][k] -= fr * ai + fi * ar
                }
            }
        }
        val wr = Array(m) { DoubleArray(dim) }
        val wi = Array(m) { DoubleArray(dim) }
        for (c in m - 1 downTo 0) {
            for (k in 0 until dim) {
                var sr = br[c][k]
                var si = bi[c][k]
                for (j in c + 1 until m) {
                    sr -= vr[c][j] * wr[j][k] - vi[c][j] * wi[j][k]
                    si -= vr[c][j] * wi[j][k] + vi[c][j] * wr[j][k]
                }
                val dr = vr[c][c]
                val di = vi[c][c]
                val d2 = dr * dr + di * di
                wr[c][k] = (sr * dr + si * di) / d2
                wi[c][k] = (si * dr - sr * di) / d2
            }
        }
        if (wr.any { r -> r.any { !it.isFinite() } } || wi.any { r -> r.any { !it.isFinite() } }) return null
        return lambdas.indices.map { i -> TerminoCerrado(lambdas[i].first, lambdas[i].second, wr[i], wi[i]) }
    }

    private fun num(x: Double): String {
        val s = "%.10g".formatearRaiz(x).replace(Regex("(\\.\\d*?)0+(e|$)"), "$1$2").replace(Regex("\\.(e|$)"), "$1")
        return s.replace('.', ',').replace("-", "−")
    }

    /** El texto de xₙ[j]: los reales como w·λⁿ y cada par conjugado como rⁿ·(a·cos(nθ) + b·sin(nθ)). */
    private fun texto(t: List<TerminoCerrado>, j: Int, dim: Int): String {
        val partes = ArrayList<String>()
        val hechos = BooleanArray(t.size)
        for (i in t.indices) {
            if (hechos[i]) continue
            hechos[i] = true
            val k = t[i]
            val escala = max(hypot(k.lambdaRe, k.lambdaIm), 1.0)
            if (abs(k.lambdaIm) <= 1e-12 * escala) {
                if (abs(k.coefRe[j]) <= 1e-14) continue
                partes.add("${num(k.coefRe[j])}·(${num(k.lambdaRe)})ⁿ")
            } else {
                // su conjugado (si está) se suma con él: 2·Re(w·λⁿ) = rⁿ(2Re w·cos nθ − 2Im w·sin nθ)
                val par = t.indices.firstOrNull { q -> !hechos[q] && abs(t[q].lambdaRe - k.lambdaRe) <= 1e-9 * escala && abs(t[q].lambdaIm + k.lambdaIm) <= 1e-9 * escala }
                if (par != null) hechos[par] = true
                val f = if (par != null) 2.0 else 1.0
                val r = hypot(k.lambdaRe, k.lambdaIm)
                val th = atan2(k.lambdaIm, k.lambdaRe)
                partes.add("${num(r)}ⁿ·(${num(f * k.coefRe[j])}·cos(${num(th)}·n) + ${num(-f * k.coefIm[j])}·sin(${num(th)}·n))")
            }
        }
        val nombre = if (dim == 1) "xₙ" else "x${j + 1}(n)"
        return "$nombre = " + (if (partes.isEmpty()) "0" else partes.joinToString(" + ").replace("+ −", "− "))
    }
}
