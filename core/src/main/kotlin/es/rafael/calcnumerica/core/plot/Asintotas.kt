package es.rafael.calcnumerica.core.plot

import kotlin.math.abs

/**
 * Cuándo dos muestras consecutivas NO se unen con un trazo. Se aplica a las hojas del muestreo adaptativo, es decir, cuando el intervalo ya es
 * tan estrecho que una función continua y de pendiente razonable apenas cambia: si aun así `y` salta una fracción apreciable de la altura de la
 * ventana, hay un salto (`floor`, `sign`) o un polo (`tan x`, `1/x`) y unir los puntos dibujaría una vertical que no pertenece a la gráfica.
 */
object Asintotas {
    /** Fracción de la altura de la ventana a partir de la cual el salto entre dos muestras de un intervalo agotado corta la línea. */
    const val UMBRAL_SALTO = 0.02

    /** `true` si el salto de [y0] a [y1] debe cortar la línea en una ventana vertical [yMin], [yMax]. */
    fun hayCorte(y0: Double, y1: Double, yMin: Double, yMax: Double): Boolean {
        if (!y0.isFinite() || !y1.isFinite()) return false
        return abs(y1 - y0) > UMBRAL_SALTO * (yMax - yMin)
    }

    /** `true` si el corte es un polo: las dos muestras quedan fuera de la ventana y en lados opuestos (`tan x` en π/2); un salto como el de `floor` no lo es. */
    fun esAsintota(y0: Double, y1: Double, yMin: Double, yMax: Double): Boolean {
        if (!y0.isFinite() || !y1.isFinite()) return false
        val arriba0 = y0 > yMax
        val abajo0 = y0 < yMin
        val arriba1 = y1 > yMax
        val abajo1 = y1 < yMin
        return (arriba0 && abajo1) || (abajo0 && arriba1)
    }

    /** La altura efectiva de una ventana (nunca cero ni no finita, para no dividir por ella). */
    internal fun altura(yMin: Double, yMax: Double): Double {
        val h = yMax - yMin
        return if (h.isFinite() && h > 0.0) h else 1.0
    }
}
