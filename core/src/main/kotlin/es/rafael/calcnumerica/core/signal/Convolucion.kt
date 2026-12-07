package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor

/** Una convolución o correlación: los [valores] y su retardo (índice desplazado) en [retardos]. */
class ResultadoConvolucion internal constructor(val valores: DoubleArray, val retardos: IntArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("valores", Valor.Vector(valores)),
        Salida("tabla", Valor.Tabla(listOf("k", "valor"), valores.indices.map { doubleArrayOf(retardos[it].toDouble(), valores[it]) })),
    )
}

/**
 * **Convolución y correlación por FFT** (fase 25H; Oppenheim y Schafer, §8.7): con relleno de ceros hasta n + m − 1 (la FFT del proyecto admite
 * cualquier longitud), la convolución lineal es la circular: IFFT(FFT(x)·FFT(h)). La correlación r[k] = Σ x[n + k]·y[n] es la convolución con y
 * invertida.
 */
object Convolucion {
    const val MAX_MUESTRAS = 1_000_000

    private fun validar(x: DoubleArray, h: DoubleArray): ErrorNumerico.ParametroInvalido? = when {
        x.isEmpty() || h.isEmpty() -> ErrorNumerico.ParametroInvalido("señales", "las dos señales necesitan al menos una muestra")
        x.size + h.size > MAX_MUESTRAS -> ErrorNumerico.ParametroInvalido("señales", "como mucho $MAX_MUESTRAS muestras entre las dos")
        x.any { !it.isFinite() } || h.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido("señales", "valores finitos")
        else -> null
    }

    private fun circular(x: DoubleArray, h: DoubleArray): DoubleArray {
        val l = x.size + h.size - 1
        val (xr, xi) = Fft.transformar(DoubleArray(l) { x.getOrElse(it) { 0.0 } }, DoubleArray(l))
        val (hr, hi) = Fft.transformar(DoubleArray(l) { h.getOrElse(it) { 0.0 } }, DoubleArray(l))
        val pr = DoubleArray(l) { xr[it] * hr[it] - xi[it] * hi[it] }
        val pi = DoubleArray(l) { xr[it] * hi[it] + xi[it] * hr[it] }
        return Fft.transformar(pr, pi, inversa = true).first
    }

    fun convolucion(x: DoubleArray, h: DoubleArray): Resultado<ResultadoConvolucion> {
        validar(x, h)?.let { return Resultado.fallo(it) }
        val c = circular(x, h)
        return Resultado.exito(ResultadoConvolucion(c, IntArray(c.size) { it }), CriterioParada.MetodoDirecto, MetodoId.SENAL_CONVOLUCION)
    }

    /** r[k] = Σₙ x[n + k]·y[n], k = −(m − 1)…n − 1. */
    fun correlacion(x: DoubleArray, y: DoubleArray): Resultado<ResultadoConvolucion> {
        validar(x, y)?.let { return Resultado.fallo(it) }
        val c = circular(x, y.reversedArray())
        return Resultado.exito(ResultadoConvolucion(c, IntArray(c.size) { it - (y.size - 1) }), CriterioParada.MetodoDirecto, MetodoId.SENAL_CONVOLUCION)
    }
}
