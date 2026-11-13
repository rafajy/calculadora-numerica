package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class TipoFiltro { PASO_BAJO, PASO_ALTO, PASO_BANDA }

/** Señal filtrada con su original; [energiaRetenida] es la fracción de la energía (sin la continua, si se quitó) que deja pasar el filtro. */
class SenalFiltrada internal constructor(
    val t0: Double,
    val fs: Double,
    original: DoubleArray,
    filtrada: DoubleArray,
    val tipo: TipoFiltro,
    val energiaRetenida: Double,
) : ConSalidas {
    val original: DoubleArray = original.copyOf()
    val filtrada: DoubleArray = filtrada.copyOf()

    override fun salidas() = listOf(
        Salida("señal filtrada", Valor.Vector(filtrada)),
        Salida("tabla (t, original, filtrada)", Valor.Tabla(listOf("t", "original", "filtrada"), filtrada.indices.map { doubleArrayOf(t0 + it / fs, original[it], filtrada[it]) })),
    )
}

/**
 * Filtros IDEALES en el dominio de la frecuencia: DFT, se anulan los coeficientes fuera de la banda (con su simétrico, para que la señal
 * siga siendo real) y DFT inversa. Paso bajo deja f ≤ f₁, paso alto f ≥ f₁ y paso banda f₁ ≤ f ≤ f₂ (la continua solo la deja el paso
 * bajo). Supone la señal periódica con periodo n/fs: si sus extremos no empalman aparecen oscilaciones de Gibbs cerca de ellos.
 * Oppenheim y Schafer, «Discrete-Time Signal Processing», cap. 8.
 */
object Filtros {
    fun filtrar(
        y: DoubleArray, fs: Double, tipo: TipoFiltro, f1: Double, f2: Double?, t0: Double = 0.0, ctx: ContextoCalculo = contextoPorOmision(),
    ): Resultado<SenalFiltrada> {
        Espectros.validar(y, fs)?.let { return Resultado.fallo(it) }
        val nyquist = fs / 2
        fun corte(nombre: String, f: Double): ErrorNumerico? =
            if (!(f.isFinite() && f > 0 && f < nyquist)) ErrorNumerico.ParametroInvalido(nombre, "debe estar entre 0 y la frecuencia de Nyquist fs/2 = $nyquist (es $f)") else null
        val nombre1 = if (tipo == TipoFiltro.PASO_BANDA) "frecuencia inferior" else "frecuencia de corte"
        corte(nombre1, f1)?.let { return Resultado.fallo(it) }
        if (tipo == TipoFiltro.PASO_BANDA) {
            val sup = f2 ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia superior", "el paso banda necesita las dos frecuencias"))
            corte("frecuencia superior", sup)?.let { return Resultado.fallo(it) }
            if (sup <= f1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia superior", "debe ser mayor que la inferior ($f1)"))
        }
        val n = y.size
        ctx.reservarCeldas(2 * Fft.celdas(n) + 6L * n)
        ctx.punto()
        val (fr, fi) = Fft.transformar(y, DoubleArray(n))
        ctx.punto()
        // la frecuencia del coeficiente k es min(k, n − k)·fs/n; un margen relativo evita que el redondeo decida un punto que cae justo en el corte
        val tolF = 1e-9 * fs / n
        fun pasa(k: Int): Boolean {
            val f = min(k, n - k) * fs / n
            return when (tipo) {
                TipoFiltro.PASO_BAJO -> f <= f1 + tolF
                TipoFiltro.PASO_ALTO -> k != 0 && f >= f1 - tolF
                TipoFiltro.PASO_BANDA -> f >= f1 - tolF && f <= f2!! + tolF
            }
        }
        val gr = DoubleArray(n)
        val gi = DoubleArray(n)
        var eTotal = 0.0
        var eDeja = 0.0
        for (k in 0 until n) {
            val e = fr[k] * fr[k] + fi[k] * fi[k]
            if (k != 0) eTotal += e
            if (pasa(k)) { gr[k] = fr[k]; gi[k] = fi[k]; if (k != 0) eDeja += e }
        }
        val (zr, zi) = Fft.transformar(gr, gi, inversa = true)
        // comprobación: la energía de la señal filtrada es la de los coeficientes que pasan (Parseval) y la parte imaginaria es ruido
        val par = Espectros.parseval(zr, zi, gr, gi)
        val escala = max(y.maxOf { abs(it) }, Double.MIN_VALUE)
        val imMax = zi.maxOf { abs(it) } / escala
        val disc = max(par.discrepancia, imMax)
        val avisos = ArrayList<Aviso>()
        // la extensión periódica salta de yₙ a y₁: si ese salto es mucho mayor que el paso típico entre muestras, hay una discontinuidad
        val rango = y.max() - y.min()
        val salto = abs(y[0] - y[n - 1])
        val pasoMedio = (1 until n).sumOf { abs(y[it] - y[it - 1]) } / (n - 1)
        if (n > 2 && salto > 0.05 * rango && salto > 3 * pasoMedio) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "El filtro por FFT trata la señal como periódica y sus extremos no empalman (y₁ = ${y[0]}, yₙ = ${y[n - 1]}): cerca de los bordes aparecen oscilaciones (fenómeno de Gibbs)."))
        }
        val fraccion = if (eTotal > 0) eDeja / eTotal else 0.0
        if (eTotal > 0 && fraccion < 1e-12) avisos.add(Aviso(CodigoAviso.GENERAL, "Ninguna componente de la señal está en la banda que deja pasar el filtro: la salida es (casi) nula."))
        return Resultado.exito(
            SenalFiltrada(t0, fs, y, zr, tipo, fraccion),
            CriterioParada.MetodoDirecto, MetodoId.SENAL_FILTRO,
            evaluaciones = n.toLong(),
            avisos = avisos,
            comprobacion = Comprobacion("Parseval en la banda y parte imaginaria nula", disc <= 1e-10, disc),
        )
    }
}
