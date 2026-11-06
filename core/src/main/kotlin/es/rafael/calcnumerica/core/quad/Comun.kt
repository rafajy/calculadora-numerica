package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.max

/** El valor de una integral y, en los métodos adaptativos, los extremos de los subintervalos finales (para dibujar la partición). */
class Integral(val valor: Double, val bordes: DoubleArray = DoubleArray(0)) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("Integral", Valor.Escalar(valor)))
    override fun toString() = "Integral($valor)"
}

/**
 * Tolerancias y límites de un método adaptativo (SPEC §6). El error pedido es `max(tolAbs, tolRel·|I|, 100·ε·∫|f|)`: la tolerancia relativa
 * es a la integral, y el último término (100·ε por la escala ∫|f|, estimada con las propias evaluaciones) evita pedir una precisión imposible cuando la
 * integral casi se anula (∫ sin en [0, 2π]) y hace que el método dé lo mismo con f de 1e-8 que de 1e8.
 */
data class ParametrosIntegral(
    val tolAbs: Double = 0.0,
    val tolRel: Double = 1e-10,
    val maxSubdivisiones: Int = 20_000,
    val niveles: Int = 15,
) {
    fun problema(): ErrorNumerico.ParametroInvalido? = when {
        !tolAbs.isFinite() || tolAbs < 0.0 -> ErrorNumerico.ParametroInvalido("tolerancia absoluta", "debe ser un número no negativo")
        !tolRel.isFinite() || tolRel < 0.0 || tolRel >= 1.0 -> ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe ser un número en [0, 1)")
        maxSubdivisiones !in 1..MAX_SUBDIVISIONES -> ErrorNumerico.ParametroInvalido("máximo de subdivisiones", "debe estar entre 1 y $MAX_SUBDIVISIONES")
        niveles !in 2..MAX_NIVELES -> ErrorNumerico.ParametroInvalido("niveles", "deben estar entre 2 y $MAX_NIVELES")
        else -> null
    }

    companion object {
        const val MAX_SUBDIVISIONES = 1_000_000
        const val MAX_NIVELES = 25
    }
}

internal const val EPS = 2.220446049250313E-16

/** Los extremos de integración ya ordenados: [signo] = −1 si venían al revés. */
internal class Limites(val a: Double, val b: Double, val signo: Double) {
    val longitud: Double get() = b - a
}

/** El mensaje de por qué los extremos no valen, o los extremos ordenados. */
internal fun ordenarLimites(a: Double, b: Double): Pair<Limites?, ErrorNumerico.ParametroInvalido?> = when {
    !a.isFinite() || !b.isFinite() -> null to ErrorNumerico.ParametroInvalido("intervalo", "los extremos deben ser números finitos (las integrales impropias llegan en la fase 4C)")
    a <= b -> Limites(a, b, 1.0) to null
    else -> Limites(b, a, -1.0) to null
}

/** Estimación de una regla: la integral y la escala ∫|f| (la misma regla con |f|), que mide el redondeo. */
internal class Estimacion(val valor: Double, val absoluto: Double)

/** Suma de dos acumuladores de Neumaier: el valor y el valor absoluto de una regla. */
internal class Sumas {
    private val v = AcumuladorNeumaier()
    private val a = AcumuladorNeumaier()
    fun sumar(peso: Double, f: Double) {
        v.sumar(peso * f)
        a.sumar(abs(peso * f))
    }
    fun estimacion(factor: Double) = Estimacion(factor * v.total(), abs(factor) * a.total())
}

/** El paso largo de un bucle de evaluaciones: se mira la cancelación y los límites cada [CADA] evaluaciones. */
internal const val CADA = 2048

internal fun noDefinida(e: FuncionIndefinida) = Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "el integrando no es un número real finito en este punto (¿una singularidad en el intervalo o en un extremo?)"))

/** El mínimo error que se puede pedir: 100·ε·∫|f| (los errores estimados de Gauss-Kronrod ya tienen un suelo propio de 50·ε·∫|f|). */
internal fun floorDe(escala: Double) = 100.0 * EPS * escala

internal fun tolerancia(p: ParametrosIntegral, integral: Double, escala: Double) = max(max(p.tolAbs, p.tolRel * abs(integral)), floorDe(escala))
