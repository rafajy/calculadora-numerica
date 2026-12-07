package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import kotlin.math.abs
import kotlin.math.max

/**
 * Acumulador de suma compensada de Neumaier (1974), variante de Kahan–Babuška que también compensa
 * cuando el sumando es mayor que la suma parcial. Error ≤ (2u + O(n·u²))·Σ|xᵢ| con u = 2⁻⁵³,
 * frente a O(n·u)·Σ|xᵢ| de la suma ingenua.
 *
 * Referencia: A. Neumaier, "Rundungsfehleranalyse einiger Verfahren zur Summation endlicher Summen",
 * ZAMM 54 (1974) 39–51; N. J. Higham, *Accuracy and Stability of Numerical Algorithms*, 2.ª ed., §4.3.
 *
 * Si algún sumando o la suma desborda a infinito, el total no es fiable (la compensación pasa a NaN).
 */
class AcumuladorNeumaier {
    private var suma = 0.0
    private var compensacion = 0.0

    fun sumar(x: Double) {
        val t = suma + x
        compensacion += if (abs(suma) >= abs(x)) (suma - t) + x else (x - t) + suma
        suma = t
    }

    fun total(): Double = suma + compensacion
}

/** Módulo de ejemplo de la fase 0: ejercita el contrato completo (resultado, progreso, cancelación, límites). */
object SumaCompensada {
    private const val U = 1.1102230246251565E-16 // 2⁻⁵³

    /**
     * Suma de Basilea parcial `Σ_{k=1}^{N} 1/k²` con suma compensada, de los términos pequeños a los
     * grandes (k = N … 1) por exactitud. Procesa [bloque] términos entre cada comprobación de
     * cancelación y aviso de progreso. Converge a ζ(2) = π²/6 cuando N → ∞.
     *
     * El error estimado es la cota teórica `(3u + N·u²)·Σ|xᵢ|`: 2u de la compensación de Neumaier más
     * u del redondeo de cada cociente `1/k²` (k² es exacto en double mientras k < 9,4·10⁷).
     */
    fun trabajoBasilea(terminos: Long, bloque: Int = 1 shl 20): Trabajo<Valor.Escalar> = Trabajo { ctx ->
        if (terminos <= 0L) {
            return@Trabajo Resultado.fallo(ErrorNumerico.ParametroInvalido("términos", "debe ser un entero positivo"))
        }
        if (bloque <= 0) {
            return@Trabajo Resultado.fallo(ErrorNumerico.ParametroInvalido("bloque", "debe ser un entero positivo"))
        }
        val acumulador = AcumuladorNeumaier()
        val evaluacionesIniciales = ctx.evaluaciones
        var k = terminos
        var hechos = 0L
        var bloques = 0
        while (k >= 1L) {
            ctx.punto()
            val primero = max(1L, k - bloque + 1)
            val enBloque = (k - primero + 1).toInt()
            while (k >= primero) {
                val kd = k.toDouble()
                acumulador.sumar(1.0 / (kd * kd))
                k--
            }
            hechos += enBloque
            bloques++
            ctx.contarEvaluaciones(enBloque)
            ctx.progreso(hechos.toDouble() / terminos, "Sumando términos")
        }
        val total = acumulador.total()
        val cota = (3 * U + terminos * U * U) * total
        Resultado.exito(
            valor = Valor.Escalar(total),
            criterioParada = CriterioParada.PasosFijos(terminos),
            metodo = MetodoId.SUMA_COMPENSADA,
            errorEstimado = ErrorEstimado(absoluto = cota, relativo = cota / total, origen = OrigenError.COTA_TEORICA),
            iteraciones = bloques,
            evaluaciones = ctx.evaluaciones - evaluacionesIniciales,
        )
    }
}
