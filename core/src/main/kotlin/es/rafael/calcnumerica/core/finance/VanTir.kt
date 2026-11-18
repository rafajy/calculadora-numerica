package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.TodasLasRaices
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln1p

/** Las TIR halladas (ordenadas), el VAN en cada una, la cota de Descartes y la escala Σ|flujos| con la que se juzga el VAN. */
class ResultadoTir(val tirs: List<Double>, val vanEnTir: List<Double>, val cotaDescartes: Int, val escala: Double)

/**
 * VAN y TIR (fase 21F). El flujo t (t = 0, 1, …) se descuenta t periodos: VAN(r) = Σ CFₜ/(1 + r)ᵗ.
 *
 * Las TIR son TODAS las raíces del VAN en (−99 %, 1000 %] por periodo, con «Todas las raíces» (3B) sobre el VAN normalizado
 * g(r) = Σ CFₜ wₜ / Σ |CFₜ| wₜ, wₜ = (1 + r)⁻ᵗ escalados en logaritmos: tiene las mismas raíces y no desborda aunque haya 360 flujos
 * cerca de r = −99 %. Por la regla de los signos de Descartes, el VAN, polinomio en 1/(1 + r), tiene como mucho tantas raíces con r > −1
 * como cambios de signo hay en los flujos.
 */
object VanTir {
    const val TIR_MINIMA = -0.99
    const val TIR_MAXIMA = 10.0
    private const val MALLA = 20_000

    fun van(flujos: DoubleArray, r: Double): Double {
        require(r > -1.0) { "el tipo debe ser mayor que −100 %" }
        val s = AcumuladorNeumaier()
        val l = ln1p(r)
        for ((t, cf) in flujos.withIndex()) if (cf != 0.0) s.sumar(cf * exp(-t * l))
        return s.total()
    }

    /** Cambios de signo de los flujos (sin contar los ceros): la cota de Descartes del número de TIR. */
    fun cambiosDeSigno(flujos: DoubleArray): Int {
        var anterior = 0.0
        var cambios = 0
        for (cf in flujos) {
            if (cf == 0.0) continue
            if (anterior != 0.0 && (cf > 0) != (anterior > 0)) cambios++
            anterior = cf
        }
        return cambios
    }

    private fun normalizado(flujos: DoubleArray, r: Double): Double {
        val l = ln1p(r)
        var m = Double.NEGATIVE_INFINITY
        for ((t, cf) in flujos.withIndex()) if (cf != 0.0) m = maxOf(m, -t * l)
        var num = 0.0
        var den = 0.0
        for ((t, cf) in flujos.withIndex()) {
            if (cf == 0.0) continue
            val w = exp(-t * l - m)
            num += cf * w
            den += abs(cf) * w
        }
        return num / den
    }

    fun tir(flujos: DoubleArray, ctx: ContextoCalculo): ResultadoTir {
        require(flujos.size >= 2) { "hacen falta al menos dos flujos" }
        require(flujos.all { it.isFinite() }) { "los flujos deben ser números finitos" }
        val escala = flujos.sumOf { abs(it) }
        val cota = cambiosDeSigno(flujos)
        if (cota == 0) return ResultadoTir(emptyList(), emptyList(), 0, escala)
        val g = FuncionEscalar { r -> normalizado(flujos, r) }
        val tirs = when (val r = TodasLasRaices.buscar(g, TIR_MINIMA, TIR_MAXIMA, ParametrosRaiz(tolAbs = 1e-15, tolRel = 1e-15, maxIter = 500), ctx, MALLA)) {
            is Resultado.Exito -> r.valor.raices.map { it.x }.sorted()
            is Resultado.Fallo -> if (r.error is ErrorNumerico.SinRaices) emptyList() else throw InterrupcionCalculo(r.error)
        }
        return ResultadoTir(tirs, tirs.map { van(flujos, it) }, cota, escala)
    }
}
