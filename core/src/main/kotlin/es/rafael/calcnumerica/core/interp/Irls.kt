package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Opciones de los ajustes iterativos (IRLS y Levenberg-Marquardt): tolerancia RELATIVA del cambio de los coeficientes e iteraciones. */
data class OpcionesAjuste(val tolerancia: Double = 1e-10, val maxIteraciones: Int = 200) {
    init {
        require(tolerancia > 0 && tolerancia < 1) { "la tolerancia debe estar en (0, 1)" }
        require(maxIteraciones >= 1) { "hace falta al menos una iteración" }
    }
}

/**
 * La pérdida de la regresión robusta, con u = r/σ̂ (σ̂ = 1,4826·mediana|rᵢ|, la escala robusta MAD):
 * - [HUBER]: ρ cuadrática hasta |u| = k = 1,345 y lineal después (Huber, 1964); peso w = mín(1, k/|u|). 95 % de eficiencia con errores normales.
 * - [SOFT_L1]: ρ = 2(√(1 + u²) − 1), suave, casi cuadrática cerca de 0 y lineal lejos; peso w = 1/√(1 + u²).
 */
enum class Perdida { HUBER, SOFT_L1 }

/**
 * **Regresión polinómica robusta por mínimos cuadrados iterativamente reponderados** (IRLS; Holland y Welsch, 1977; Huber y Ronchetti,
 * *Robust Statistics*, 2.ª ed., §7.8): se parte de los mínimos cuadrados ordinarios y en cada iteración se resuelve por QR el problema
 * ponderado con wᵢ = w(rᵢ/σ̂), hasta que los coeficientes cambian menos que la tolerancia. Los valores atípicos acaban con peso pequeño.
 * Los errores estándar son los de los mínimos cuadrados ponderados finales (aproximados: no incluyen la corrección de Huber).
 */
object RegresionRobusta {
    const val K_HUBER = 1.345

    fun ajustar(
        x: DoubleArray,
        y: DoubleArray,
        grado: Int,
        perdida: Perdida,
        pesos: DoubleArray? = null,
        evaluarEn: DoubleArray = DoubleArray(0),
        opciones: OpcionesAjuste = OpcionesAjuste(),
        ctx: ContextoCalculo = ComunInterpolacion.porOmision(),
    ): Resultado<ResultadoAjuste> {
        RegresionPolinomica.validar(x, y, grado, pesos)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val singular = { Resultado.fallo(ErrorNumerico.MatrizSingular("los datos con los pesos robustos no determinan un polinomio de grado $grado")) }
        val inicial = RegresionPolinomica.ajustePonderado(x, y, grado, pesos, ctx) ?: return singular()
        return when (val fin = iterar(x, y, pesos, perdida, opciones, ctx, inicial, { w -> RegresionPolinomica.ajustePonderado(x, y, grado, w, ctx) }, { a, i -> a.polinomio.evaluar(x[i]) }, { it.polinomio.coeficientesReescalados() })) {
            is FinIrls.Convergido -> RegresionPolinomica.cerrar(MetodoId.AJUSTE_ROBUSTO, fin.ajuste, x, y, pesos, fin.pesos, evaluarEn, fin.iteraciones, fin.avisos, CriterioParada.ToleranciaRelativa(opciones.tolerancia))
            FinIrls.Singular -> singular()
            is FinIrls.SinConvergencia -> Resultado.fallo(ErrorNumerico.NoConverge(opciones.maxIteraciones, opciones.maxIteraciones), Valor.Vector(fin.ultimo.polinomio.enPotencias()), opciones.maxIteraciones)
        }
    }

    /** Cómo acaba IRLS: convergido (con los pesos robustos finales y los avisos), con un ajuste ponderado singular o sin converger. */
    internal sealed interface FinIrls<out T> {
        class Convergido<T>(val ajuste: T, val pesos: DoubleArray, val iteraciones: Int, val avisos: List<Aviso>) : FinIrls<T>
        data object Singular : FinIrls<Nothing>
        class SinConvergencia<T>(val ultimo: T) : FinIrls<T>
    }

    /**
     * El bucle de IRLS, común a la regresión polinómica robusta y al ajuste con funciones base: desde el ajuste [inicial], recalcula los pesos
     * robustos con la escala MAD de los residuos (y − [ajustado] en cada punto) y vuelve a ajustar con [ajustar] (los pesos dados por los robustos) hasta que los
     * [coeficientes] cambian menos que la tolerancia relativa.
     */
    internal fun <T> iterar(
        x: DoubleArray,
        y: DoubleArray,
        pesos: DoubleArray?,
        perdida: Perdida,
        opciones: OpcionesAjuste,
        ctx: ContextoCalculo,
        inicial: T,
        ajustar: (DoubleArray?) -> T?,
        ajustado: (T, Int) -> Double,
        coeficientes: (T) -> DoubleArray,
    ): FinIrls<T> {
        var ajuste = inicial
        val wRob = DoubleArray(x.size) { 1.0 }
        val usados = x.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }
        var escalaY = 0.0
        for (i in usados) escalaY = max(escalaY, abs(y[i]))
        for (iter in 1..opciones.maxIteraciones) {
            ctx.punto()
            val anterior = coeficientes(ajuste)
            val r = DoubleArray(x.size) { y[it] - ajustado(ajuste, it) }
            val sigma = max(1.4826 * mediana(usados.map { abs(r[it]) }), 1e-12 * max(escalaY, Double.MIN_VALUE))
            for (i in x.indices) {
                val u = abs(r[i]) / sigma
                wRob[i] = when (perdida) {
                    Perdida.HUBER -> if (u <= K_HUBER) 1.0 else K_HUBER / u
                    Perdida.SOFT_L1 -> 1.0 / sqrt(1.0 + u * u)
                }
            }
            ajuste = ajustar(RegresionPolinomica.combinar(pesos, wRob)) ?: return FinIrls.Singular
            val nuevo = coeficientes(ajuste)
            var escalaC = 0.0
            var cambio = 0.0
            for (k in nuevo.indices) { escalaC = max(escalaC, abs(nuevo[k])); cambio = max(cambio, abs(nuevo[k] - anterior[k])) }
            if (cambio <= opciones.tolerancia * max(escalaC, 1e-300)) {
                val atipicos = wRob.count { it < 0.5 }
                val avisos = listOf(
                    Aviso(CodigoAviso.GENERAL, "errores estándar e intervalos aproximados: los de los mínimos cuadrados con los pesos robustos finales"),
                ) + if (atipicos > 0) listOf(Aviso(CodigoAviso.GENERAL, "$atipicos ${if (atipicos == 1) "punto pesa" else "puntos pesan"} menos de la mitad (posibles valores atípicos): ver «peso final» en los residuos")) else emptyList()
                return FinIrls.Convergido(ajuste, wRob.copyOf(), iter, avisos)
            }
        }
        return FinIrls.SinConvergencia(ajuste)
    }

    private fun mediana(v: List<Double>): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else 0.5 * (s[n / 2 - 1] + s[n / 2])
    }
}
