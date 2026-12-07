package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

enum class MetodoGlobal(val metodo: MetodoId) {
    EVOLUCION_DIFERENCIAL(MetodoId.OPT_EVOLUCION_DIFERENCIAL),
    RECOCIDO(MetodoId.OPT_RECOCIDO),
    ENJAMBRE(MetodoId.OPT_ENJAMBRE),
}

/** [maxEvaluaciones] para la búsqueda global (el pulido local final gasta como mucho 4000 más). */
data class OpcionesGlobal(val semilla: Long = 1, val maxEvaluaciones: Int = 30_000, val pulir: Boolean = true)

/** El mejor punto ENCONTRADO, su valor, la [historia] del mejor valor por generación (o por bloque de iteraciones) y las evaluaciones gastadas. */
class ResultadoGlobal internal constructor(x: DoubleArray, val f: Double, historia: DoubleArray, val evaluaciones: Long, val fAntesDePulir: Double) : ConSalidas {
    private val xx = x.copyOf()
    private val hh = historia.copyOf()
    val x: DoubleArray get() = xx.copyOf()
    val historia: DoubleArray get() = hh.copyOf()
    override fun salidas(): List<Salida> = listOf(
        Salida("x", Valor.Vector(xx)),
        Salida("f(x)", Valor.Escalar(f)),
        Salida("historia", Valor.Tabla(listOf("generación", "mejor f"), hh.indices.map { doubleArrayOf(it.toDouble(), hh[it]) })),
    )
}

/**
 * **Optimización global heurística en una caja** (fase 27F, PM18), siempre con semilla (reproducible) y con un pulido local final por búsqueda
 * por patrones (Hooke y Jeeves, 1961):
 * - **evolución diferencial** DE/rand/1/bin, F = 0,7, CR = 0,9, población máx(15n, 30) (Storn y Price, *J. Global Optim.* 11, 1997);
 * - **recocido simulado** con propuesta gaussiana cuyo tamaño baja con √T y enfriamiento geométrico hasta T₀·10⁻⁸ (Kirkpatrick, Gelatt y
 *   Vecchi, *Science* 220, 1983);
 * - **enjambre de partículas** con inercia 0,729 y c₁ = c₂ = 1,49445 (Clerc y Kennedy, *IEEE Trans. Evol. Comput.* 6, 2002).
 * Ninguno garantiza el óptimo global: el resultado es «el mejor encontrado» y el aviso lo dice siempre.
 */
object Global {
    private class Evaluador(val f: FuncionMultivariable, val ctx: ContextoCalculo) {
        var n = 0L
        fun eval(x: DoubleArray): Double {
            n++
            if (n % 256 == 0L) ctx.punto()
            ctx.contarEvaluaciones(1)
            val v = f.evaluar(x)
            return if (v.isNaN()) Double.POSITIVE_INFINITY else v
        }
    }

    fun minimizar(f: FuncionMultivariable, l: DoubleArray, u: DoubleArray, metodo: MetodoGlobal, op: OpcionesGlobal, ctx: ContextoCalculo): Resultado<ResultadoGlobal> {
        val n = l.size
        if (n < 1 || u.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cotas", "una cota inferior y una superior por variable"))
        for (i in 0 until n) if (!l[i].isFinite() || !u[i].isFinite() || !(l[i] < u[i])) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cotas", "la caja debe ser finita, con inferior < superior en cada variable (falla la ${i + 1})"))
        if (op.maxEvaluaciones < 100) return Resultado.fallo(ErrorNumerico.ParametroInvalido("evaluaciones", "al menos 100"))
        val ev = Evaluador(f, ctx)
        val rng = Rng(op.semilla)
        val historia = ArrayList<Double>()
        val (x0, f0) = when (metodo) {
            MetodoGlobal.EVOLUCION_DIFERENCIAL -> evolucion(ev, l, u, rng, op.maxEvaluaciones, historia)
            MetodoGlobal.RECOCIDO -> recocido(ev, l, u, rng, op.maxEvaluaciones, historia)
            MetodoGlobal.ENJAMBRE -> enjambre(ev, l, u, rng, op.maxEvaluaciones, historia)
        }
        if (!f0.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o es infinita) en todos los puntos probados de la caja"))
        var x = x0; var fx = f0
        if (op.pulir) { val p = pulir(ev, x, fx, l, u); x = p.first; fx = p.second; historia.add(fx) }
        for (i in 1 until historia.size) if (historia[i] > historia[i - 1]) historia[i] = historia[i - 1]
        // comprobación: ningún vecino a ±h por eje (h relativo a la caja) es menor
        var peorMejora = 0.0
        for (i in 0 until n) for (s in listOf(-1.0, 1.0)) {
            val y = x.copyOf(); y[i] = (y[i] + s * 1e-6 * (u[i] - l[i])).coerceIn(l[i], u[i])
            peorMejora = max(peorMejora, fx - ev.eval(y))
        }
        val tol = 1e-12 * max(1.0, abs(fx))
        val avisos = listOf(Aviso(CodigoAviso.GENERAL, "es el mejor punto encontrado con la semilla ${op.semilla} y ${ev.n} evaluaciones; no se garantiza que sea el mínimo global (pruebe otras semillas o más evaluaciones)"))
        return Resultado.exito(
            ResultadoGlobal(x, fx, historia.toDoubleArray(), ev.n, f0), CriterioParada.PasosFijos(ev.n), metodo.metodo, evaluaciones = ev.n, avisos = avisos,
            comprobacion = Comprobacion("ningún vecino a ±1e-6 de la caja por eje mejora f (mínimo local)", peorMejora <= tol, max(peorMejora, 0.0)),
        )
    }

    private fun aleatorio(l: DoubleArray, u: DoubleArray, rng: Rng) = DoubleArray(l.size) { rng.siguienteDouble(l[it], u[it]) }

    private fun evolucion(ev: Evaluador, l: DoubleArray, u: DoubleArray, rng: Rng, maxEv: Int, h: MutableList<Double>): Pair<DoubleArray, Double> {
        val n = l.size
        val np = max(15 * n, 30)
        val pob = Array(np) { aleatorio(l, u, rng) }
        val fp = DoubleArray(np) { ev.eval(pob[it]) }
        var mejor = fp.indices.minByOrNull { fp[it] }!!
        h.add(fp[mejor])
        while (ev.n + np <= maxEv) {
            for (i in 0 until np) {
                var a: Int; var b: Int; var c: Int
                do { a = rng.siguienteInt(np) } while (a == i)
                do { b = rng.siguienteInt(np) } while (b == i || b == a)
                do { c = rng.siguienteInt(np) } while (c == i || c == a || c == b)
                val jr = rng.siguienteInt(n)
                val prueba = DoubleArray(n) { j ->
                    if (j == jr || rng.siguienteDouble() < 0.9) {
                        val v = pob[a][j] + 0.7 * (pob[b][j] - pob[c][j])
                        // fuera de la caja: punto medio entre el padre y la cota (conserva la diversidad)
                        when { v < l[j] -> (l[j] + pob[i][j]) / 2; v > u[j] -> (u[j] + pob[i][j]) / 2; else -> v }
                    } else pob[i][j]
                }
                val fpr = ev.eval(prueba)
                if (fpr <= fp[i]) { pob[i] = prueba; fp[i] = fpr; if (fpr < fp[mejor]) mejor = i }
            }
            h.add(fp[mejor])
            // convergencia: la población se ha juntado en x y en f
            val fmax = fp.max(); val fmin = fp[mejor]
            val juntos = (0 until n).all { j -> (0 until np).maxOf { pob[it][j] } - (0 until np).minOf { pob[it][j] } <= 1e-12 * (u[j] - l[j]) }
            if (fmin.isFinite() && fmax - fmin <= 1e-14 * max(1.0, abs(fmin)) && juntos) break
        }
        return pob[mejor].copyOf() to fp[mejor]
    }

    private fun recocido(ev: Evaluador, l: DoubleArray, u: DoubleArray, rng: Rng, maxEv: Int, h: MutableList<Double>): Pair<DoubleArray, Double> {
        val n = l.size
        // T₀: dispersión de f en 20 puntos al azar
        val muestra = List(20) { aleatorio(l, u, rng).let { it to ev.eval(it) } }
        val finitos = muestra.map { it.second }.filter { it.isFinite() }
        var (x, fx) = muestra.minByOrNull { it.second }!!
        var mx = x.copyOf(); var mf = fx
        h.add(mf)
        val t0 = if (finitos.size >= 2) sqrt(finitos.sumOf { (it - finitos.average()).let { d -> d * d } } / (finitos.size - 1)).takeIf { it > 0 } ?: 1.0 else 1.0
        val pasos = maxEv - ev.n.toInt()
        val alfa = 1e-8.pow(1.0 / max(pasos, 1))
        var t = t0
        var k = 0
        while (ev.n < maxEv) {
            val escala = sqrt(t / t0).coerceAtLeast(1e-6)
            val y = DoubleArray(n) { j -> (x[j] + 0.2 * (u[j] - l[j]) * escala * rng.siguienteNormal()).let { v -> if (v < l[j]) l[j] + (l[j] - v).rem(u[j] - l[j]) else if (v > u[j]) u[j] - (v - u[j]).rem(u[j] - l[j]) else v } }
            val fy = ev.eval(y)
            if (fy <= fx || (fy.isFinite() && rng.siguienteDouble() < exp(-(fy - fx) / t))) { x = y; fx = fy }
            if (fx < mf) { mf = fx; mx = x.copyOf() }
            t *= alfa
            if (++k % 200 == 0) h.add(mf)
        }
        h.add(mf)
        return mx to mf
    }

    private fun enjambre(ev: Evaluador, l: DoubleArray, u: DoubleArray, rng: Rng, maxEv: Int, h: MutableList<Double>): Pair<DoubleArray, Double> {
        val n = l.size
        val s = max(30, 10 * n)
        val pos = Array(s) { aleatorio(l, u, rng) }
        val vel = Array(s) { DoubleArray(n) { j -> 0.1 * (u[j] - l[j]) * (rng.siguienteDouble() - 0.5) } }
        val bp = Array(s) { pos[it].copyOf() }
        val bf = DoubleArray(s) { ev.eval(pos[it]) }
        var g = bf.indices.minByOrNull { bf[it] }!!
        h.add(bf[g])
        while (ev.n + s <= maxEv) {
            for (i in 0 until s) {
                for (j in 0 until n) {
                    val vmax = 0.2 * (u[j] - l[j])
                    vel[i][j] = (0.729 * vel[i][j] + 1.49445 * rng.siguienteDouble() * (bp[i][j] - pos[i][j]) + 1.49445 * rng.siguienteDouble() * (bp[g][j] - pos[i][j])).coerceIn(-vmax, vmax)
                    pos[i][j] = (pos[i][j] + vel[i][j]).coerceIn(l[j], u[j])
                }
                val fi = ev.eval(pos[i])
                if (fi < bf[i]) { bf[i] = fi; bp[i] = pos[i].copyOf(); if (fi < bf[g]) g = i }
            }
            h.add(bf[g])
            val juntos = (0 until n).all { j -> (0 until s).maxOf { bp[it][j] } - (0 until s).minOf { bp[it][j] } <= 1e-12 * (u[j] - l[j]) }
            if (juntos) break
        }
        return bp[g].copyOf() to bf[g]
    }

    /** Búsqueda por patrones de Hooke y Jeeves dentro de la caja, hasta un paso de 1e-13 de la caja o 4000 evaluaciones. */
    private fun pulir(ev: Evaluador, x0: DoubleArray, f0: Double, l: DoubleArray, u: DoubleArray): Pair<DoubleArray, Double> {
        val n = x0.size
        var x = x0.copyOf(); var fx = f0
        val paso = DoubleArray(n) { 0.01 * (u[it] - l[it]) }
        val inicio = ev.n
        while (ev.n - inicio < 4000 && (0 until n).any { paso[it] > 1e-13 * (u[it] - l[it]) }) {
            var mejoro = false
            for (j in 0 until n) for (s in listOf(1.0, -1.0)) {
                val y = x.copyOf(); y[j] = (y[j] + s * paso[j]).coerceIn(l[j], u[j])
                val fy = ev.eval(y)
                if (fy < fx) { x = y; fx = fy; mejoro = true }
            }
            if (!mejoro) for (j in 0 until n) paso[j] /= 2
        }
        return x to fx
    }

}
