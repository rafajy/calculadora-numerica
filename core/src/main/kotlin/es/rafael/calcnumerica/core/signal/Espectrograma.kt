package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max

/** El espectrograma: [db][j][k] = nivel en dB (relativo al máximo) del tramo j en la frecuencia k; [tiempos] = centro de cada tramo. */
class ResultadoEspectrograma internal constructor(val tiempos: DoubleArray, val frecuencias: DoubleArray, val db: Array<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("tramos", Valor.Escalar(tiempos.size.toDouble())),
        Salida("niveles (dB)", Valor.Matriz(db.size, frecuencias.size, DoubleArray(db.size * frecuencias.size) { db[it / frecuencias.size][it % frecuencias.size] })),
    )
}

/**
 * **Espectrograma por transformada de Fourier de tiempo corto** (fase 25H; Allen y Rabiner, Proc. IEEE 65, 1977): tramos de [longitud] muestras
 * con ventana de Hann que avanzan [salto] muestras; de cada uno, |FFT| en dB relativos al máximo global (suelo de −120 dB).
 */
object Espectrograma {
    const val MAX_CELDAS = 2_000_000

    fun calcular(y: DoubleArray, fs: Double, longitud: Int, salto: Int): Resultado<ResultadoEspectrograma> {
        if (!(fs > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fs", "debe ser positiva"))
        if (longitud !in 8..8192) return Resultado.fallo(ErrorNumerico.ParametroInvalido("longitud", "entre 8 y 8192 muestras"))
        if (salto !in 1..longitud) return Resultado.fallo(ErrorNumerico.ParametroInvalido("salto", "entre 1 y la longitud del tramo"))
        if (y.size < longitud) return Resultado.fallo(ErrorNumerico.ParametroInvalido("señal", "tiene ${y.size} muestras y el tramo $longitud"))
        val tramos = (y.size - longitud) / salto + 1
        val nf = longitud / 2 + 1
        if (tramos.toLong() * nf > MAX_CELDAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("salto", "demasiados tramos: aumente el salto"))
        val w = DoubleArray(longitud) { Ventana.HANN.peso(it, longitud) }
        val mag = Array(tramos) { DoubleArray(nf) }
        var maximo = 0.0
        for (j in 0 until tramos) {
            val (re, im) = Fft.transformar(DoubleArray(longitud) { y[j * salto + it] * w[it] }, DoubleArray(longitud))
            for (k in 0 until nf) { mag[j][k] = hypot(re[k], im[k]); maximo = max(maximo, mag[j][k]) }
        }
        val db = Array(tramos) { j -> DoubleArray(nf) { k -> if (maximo == 0.0) -120.0 else max(-120.0, 20 * log10(mag[j][k] / maximo + 1e-300)) } }
        val tiempos = DoubleArray(tramos) { (it * salto + longitud / 2.0) / fs }
        val frec = DoubleArray(nf) { it * fs / longitud }
        return Resultado.exito(ResultadoEspectrograma(tiempos, frec, db), CriterioParada.MetodoDirecto, MetodoId.SENAL_ESPECTROGRAMA, iteraciones = tramos)
    }
}
