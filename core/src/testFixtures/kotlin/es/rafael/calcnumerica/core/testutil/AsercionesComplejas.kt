package es.rafael.calcnumerica.core.testutil

import java.lang.Math
import kotlin.math.abs

/**
 * Error por componente en ulps de ESA componente: una parte imaginaria diminuta también debe ser exacta.
 *
 * Única excepción, solo para la parte REAL de ln ([sueloAbsolutoLn]): ln|z| con |z| a menos de ~1e-16 de 1
 * (los puntos (±0.6, 0.8): los dobles 0.6 y 0.8 no suman exactamente 1) vale ~2e-17 y está mal condicionado
 * respecto a las partes de z; acertarlo en ulps exigiría doble-doble. Se admite un error absoluto de 2 ε.
 */
fun componenteCorrecta(esperado: Double, real: Double, ulps: Int, sueloAbsolutoLn: Boolean = false): Boolean {
    if (esperado == 0.0) return real == 0.0
    val dif = abs(real - esperado)
    if (sueloAbsolutoLn && abs(esperado) < 1e-15 && dif <= 4.5e-16) return true
    return dif <= ulps * Math.ulp(esperado)
}
