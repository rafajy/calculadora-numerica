package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * **Integrales oscilatorias en [a, ∞)**: ∫ₐ^∞ f(x)·sin(ωx) dx o ∫ₐ^∞ f(x)·cos(ωx) dx (fase 28C), por el método de Longman (*Proc. Cambridge
 * Philos. Soc.* 52, 1956): se integra entre ceros consecutivos del factor oscilante (cada media onda, con Gauss-Kronrod adaptativo) y las sumas
 * parciales, que forman una serie casi alternada, se extrapolan con el algoritmo ε de Wynn (*MTAC* 10, 1956; el de QUADPACK QAWF, Piessens y
 * otros, 1983). Filon (4C) solo cubre intervalos finitos.
 *
 * - El error estimado es la diferencia entre las dos últimas extrapolaciones más la suma de los errores de cada media onda.
 * - Si las medias ondas no decrecen (f no tiende a 0), la integral no converge y se da un error tipado: el ε de Wynn «sumaría» una serie
 *   divergente como 1 − 1 + 1 − … (daría ½), y eso no es una integral.
 */
object OscilatoriaInfinita {
    const val MAX_ONDAS = 400
    private const val MIN_ONDAS = 16

    fun integrar(f: FuncionEscalar, a: Double, omega: Double, seno: Boolean, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        if (!a.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("a", "el límite inferior debe ser un número finito (el superior es ∞)"))
        if (!omega.isFinite() || omega == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ω", "la frecuencia debe ser un número distinto de 0"))
        p.problema()?.let { return Resultado.fallo(it) }
        // sin(−ωx) = −sin(ωx), cos(−ωx) = cos(ωx)
        val signo = if (omega < 0 && seno) -1.0 else 1.0
        val w = abs(omega)
        val semiperiodo = PI / w
        // ceros del factor: x = kπ/ω (seno) o (k + ½)π/ω (coseno); el primero estrictamente mayor que a
        val desfase = if (seno) 0.0 else 0.5
        val k0 = ceil(a / semiperiodo - desfase).let { if ((it + desfase) * semiperiodo <= a) it + 1 else it }
        fun cero(j: Int) = (k0 + j + desfase) * semiperiodo
        val inicio = ctx.evaluaciones
        val g = FuncionContada(FuncionEscalar { x -> f.evaluar(x) * (if (seno) sin(w * x) else cos(w * x)) }, ctx)
        val tramo = ParametrosIntegral(0.0, minOf(p.tolRel, 1e-12).coerceAtLeast(1e-14), 2000)
        val parciales = ArrayList<Double>()
        val ondas = ArrayList<Double>()
        var errorOndas = 0.0
        var suma = 0.0
        var anterior = Double.NaN
        var estimacion = Double.NaN
        var cambio = Double.POSITIVE_INFINITY
        var seguidas = 0
        val filas = ArrayList<DoubleArray>()
        try {
            var izq = a
            for (j in 0 until MAX_ONDAS) {
                ctx.punto()
                val der = cero(j)
                val r = GaussKronrodAdaptativo.nucleo(g, izq, der, tramo, ctx)
                if (!r.cumplida) return Resultado.fallo(ErrorNumerico.NoConverge(j + 1, MAX_ONDAS, "Gauss-Kronrod no alcanzó la tolerancia en la media onda [$izq, $der]"))
                ondas.add(r.valor)
                errorOndas += r.error
                suma += r.valor
                parciales.add(suma)
                izq = der
                if (parciales.size >= 3) {
                    anterior = estimacion
                    estimacion = epsilonWynn(parciales.takeLast(50)) // como QUADPACK: una tabla corta acumula menos redondeo
                    cambio = abs(estimacion - anterior)
                    filas.add(doubleArrayOf(j + 1.0, der, suma, estimacion, if (anterior.isNaN()) Double.NaN else cambio))
                    val escala = max(abs(estimacion), ondas.maxOf { abs(it) } * 1e-3)
                    val objetivo = max(p.tolAbs, p.tolRel * escala)
                    seguidas = if (cambio <= objetivo) seguidas + 1 else 0
                    if (seguidas >= 2 && parciales.size >= MIN_ONDAS) break
                }
            }
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
        // ¿decrecen las medias ondas? Media de |Iₖ| en el último cuarto frente al segundo
        val m = ondas.size
        val ultimo = ondas.subList(3 * m / 4, m).map { abs(it) }.average()
        val segundo = ondas.subList(m / 4, m / 2).map { abs(it) }.average()
        if (!(ultimo <= 0.8 * segundo) && ultimo > 1e-14 * max(1.0, abs(suma))) {
            return Resultado.fallo(
                ErrorNumerico.NoConverge(m, MAX_ONDAS, "las medias ondas no decrecen (|Iₖ| ≈ ${"%.3g".formatearRaiz(ultimo)} al final): f(x) no tiende a 0 y la integral no converge"),
            )
        }
        if (seguidas < 2) {
            return Resultado.fallo(ErrorNumerico.NoConverge(m, MAX_ONDAS, "la extrapolación de Wynn no se estabilizó en $MAX_ONDAS medias ondas (f decrece demasiado despacio)"))
        }
        val error = cambio + errorOndas
        val avisos = listOf(Aviso(CodigoAviso.GENERAL, "$m medias ondas de longitud π/|ω| = ${"%.6g".formatearRaiz(semiperiodo)}, extrapoladas con el ε de Wynn."))
        return Resultado.exito(
            Integral(signo * estimacion),
            CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
            MetodoId.INTEG_OSCILATORIA_INFINITA,
            errorEstimado = ErrorEstimado(error, if (estimacion != 0.0) error / abs(estimacion) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            residuo = null,
            iteraciones = m,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = null,
            traza = Traza(listOf("onda", "x", "suma parcial", "Wynn", "cambio"), filas),
        )
    }

    /**
     * La extrapolación ε de Wynn de s₀…sₙ₋₁: ε₋₁ = 0, ε₀ = sₖ, ε_{k+1}^{(i)} = ε_{k−1}^{(i+1)} + 1/(ε_k^{(i+1)} − ε_k^{(i)}); el resultado es el último
     * elemento de la columna par más alta (si dos elementos coinciden, la sucesión ya es exacta en esa columna).
     */
    internal fun epsilonWynn(s: List<Double>): Double {
        var anterior = DoubleArray(s.size + 1)
        var actual = DoubleArray(s.size) { s[it] }
        var mejor = actual.last()
        var k = 0
        while (actual.size > 1) {
            val sig = DoubleArray(actual.size - 1)
            for (i in sig.indices) {
                val d = actual[i + 1] - actual[i]
                if (d == 0.0 || !d.isFinite()) return if (k % 2 == 0) actual.last() else mejor
                sig[i] = anterior[i + 1] + 1.0 / d
            }
            anterior = actual
            actual = sig
            k++
            if (k % 2 == 0) {
                if (!actual.last().isFinite()) return mejor
                mejor = actual.last()
            }
        }
        return mejor
    }
}
