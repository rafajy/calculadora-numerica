package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Ventanas PERIÓDICAS (las de análisis espectral: w(0) = 0 y la ventana se repite con periodo n), que reducen la fuga espectral de una
 * señal cuyo trozo no contiene un número entero de periodos. Harris (1978).
 */
enum class Ventana {
    RECTANGULAR, HANN, HAMMING, BLACKMAN;

    /** Peso de la muestra [k] de [n]. */
    fun peso(k: Int, n: Int): Double {
        val a = 2 * PI * k / n
        return when (this) {
            RECTANGULAR -> 1.0
            HANN -> 0.5 - 0.5 * cos(a)
            HAMMING -> 0.54 - 0.46 * cos(a)
            BLACKMAN -> max(0.0, 0.42 - 0.5 * cos(a) + 0.08 * cos(2 * a))
        }
    }
}

/**
 * Espectro de una cara de una señal real de [n] muestras tomadas con frecuencia [fs]: frecuencias f_k = k·fs/n (k = 0…⌊n/2⌋), amplitud
 * (corregida por la ganancia de la ventana: un seno de amplitud A en una frecuencia de la malla da A) y fase en radianes (0 donde la
 * amplitud es ruido). La componente continua [media] se quita antes de aplicar la ventana y su valor es la amplitud en f = 0.
 */
class Espectro internal constructor(
    val fs: Double,
    val n: Int,
    val ventana: Ventana,
    val frecuencias: DoubleArray,
    val amplitud: DoubleArray,
    val fase: DoubleArray,
    val media: Double,
    val frecuenciaDominante: Double,
    val amplitudDominante: Double,
) : ConSalidas {
    /** Separación entre frecuencias de la malla: fs/n. */
    val resolucion: Double get() = fs / n

    override fun salidas() = listOf(
        Salida("espectro (f, amplitud, fase)", Valor.Tabla(listOf("f", "amplitud", "fase"), frecuencias.indices.map { doubleArrayOf(frecuencias[it], amplitud[it], fase[it]) })),
        Salida("frecuencia dominante", Valor.Escalar(frecuenciaDominante)),
        Salida("amplitud dominante", Valor.Escalar(amplitudDominante)),
    )
}

/** Los n coeficientes complejos X_k = Σ x_j·e^(−2πi·jk/n) de una señal real, sin ventana ni escala. */
class TransformadaDiscreta internal constructor(re: DoubleArray, im: DoubleArray) : ConSalidas {
    val re: DoubleArray = re.copyOf()
    val im: DoubleArray = im.copyOf()

    override fun salidas() = listOf(
        Salida("X (coeficientes de Fourier)", Valor.VectorComplejo(re, im)),
        Salida("tabla (k, Re X, Im X, |X|)", Valor.Tabla(listOf("k", "Re X", "Im X", "|X|"), re.indices.map { doubleArrayOf(it.toDouble(), re[it], im[it], hypot(re[it], im[it])) })),
    )
}

/** Espectro de amplitud y fase, frecuencia dominante y DFT completa. */
object Espectros {
    /** Comprueba las muestras y la frecuencia de muestreo; null si valen. */
    internal fun validar(y: DoubleArray, fs: Double, minimo: Int = 2): ErrorNumerico? {
        if (y.size < minimo) return ErrorNumerico.ParametroInvalido("señal", "hacen falta al menos $minimo muestras (hay ${y.size})")
        if (!(fs.isFinite() && fs > 0)) return ErrorNumerico.ParametroInvalido("frecuencia de muestreo", "debe ser un número positivo (es $fs)")
        val malo = y.indexOfFirst { !it.isFinite() }
        if (malo >= 0) return ErrorNumerico.ParametroInvalido("señal", "la muestra ${malo + 1} no es un número finito (${y[malo]})")
        return null
    }

    /** Comprobación de Parseval: Σ|x|² = (1/n)·Σ|X|². */
    internal fun parseval(xr: DoubleArray, xi: DoubleArray, fr: DoubleArray, fi: DoubleArray): Comprobacion {
        var et = 0.0
        var ef = 0.0
        for (k in xr.indices) {
            et += xr[k] * xr[k] + xi[k] * xi[k]
            ef += fr[k] * fr[k] + fi[k] * fi[k]
        }
        ef /= xr.size
        val disc = if (et == 0.0 && ef == 0.0) 0.0 else abs(et - ef) / max(et, ef)
        return Comprobacion("Parseval: Σ|x|² = (1/n)·Σ|X|²", disc <= 1e-10, disc)
    }

    /**
     * Espectro de amplitud y fase de la señal [y] muestreada con frecuencia [fs], con la [ventana] dada.
     *
     * La frecuencia dominante (sin contar la continua) se afina entre las de la malla: con la ventana rectangular por el estimador de
     * Jacobsen (2007) sobre los valores complejos; con las demás, por la parábola que pasa por el logaritmo de las tres amplitudes del
     * pico (interpolación gaussiana). Su amplitud es la de la transformada evaluada en esa frecuencia (no la del punto de la malla, que
     * pierde hasta un 36 % con la rectangular).
     */
    fun calcular(y: DoubleArray, fs: Double, ventana: Ventana, ctx: ContextoCalculo = contextoPorOmision()): Resultado<Espectro> {
        validar(y, fs)?.let { return Resultado.fallo(it) }
        val n = y.size
        ctx.reservarCeldas(Fft.celdas(n) + 4L * n)
        ctx.punto()
        val w = DoubleArray(n) { ventana.peso(it, n) }
        val suma = w.sum()
        var media = 0.0
        for (k in 0 until n) media += w[k] * y[k]
        media /= suma
        val xr = DoubleArray(n) { w[it] * (y[it] - media) }
        val xi = DoubleArray(n)
        val (fr, fi) = Fft.transformar(xr, xi)
        ctx.punto()
        val nf = n / 2 + 1
        val frec = DoubleArray(nf) { it * fs / n }
        val amp = DoubleArray(nf)
        val fase = DoubleArray(nf)
        amp[0] = abs(media)
        fase[0] = if (media < 0) PI else 0.0
        for (k in 1 until nf) amp[k] = (if (2 * k == n) 1.0 else 2.0) * hypot(fr[k], fi[k]) / suma
        val maxAmp = amp.max()
        for (k in 1 until nf) fase[k] = if (amp[k] > 1e-12 * maxAmp) atan2(fi[k], fr[k]) else 0.0
        // frecuencia dominante sin la continua
        var kMax = 0
        for (k in 1 until nf) if (amp[k] > amp[kMax] || kMax == 0 && amp[k] > 0) kMax = k
        var fDom = 0.0
        var aDom = amp[0]
        val avisos = ArrayList<Aviso>()
        if (kMax > 0 && amp[kMax] > 1e-14 * max(amp[0], 1e-300)) {
            var delta = 0.0
            if (kMax - 1 >= 1 && kMax + 1 <= nf - 1) {
                delta = if (ventana == Ventana.RECTANGULAR) jacobsen(fr, fi, kMax) else gaussiana(amp[kMax - 1], amp[kMax], amp[kMax + 1])
            }
            fDom = (kMax + delta) * fs / n
            val (dr, di) = dtft(xr, fDom / fs)
            aDom = (if (2 * kMax == n && delta == 0.0) 1.0 else 2.0) * hypot(dr, di) / suma
        }
        // aliasing: componentes apreciables en el 10 % más alto de la banda
        val desdeAlto = (0.9 * (nf - 1)).toInt().coerceAtLeast(1)
        if (nf > 4 && (desdeAlto until nf).any { amp[it] > 1e-3 * maxAmp }) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Hay componentes cerca de la frecuencia de Nyquist (fs/2 = ${fs / 2}): si la señal tenía frecuencias mayores, aparecen dobladas (aliasing). Muestree más deprisa si es posible."))
        }
        return Resultado.exito(
            Espectro(fs, n, ventana, frec, amp, fase, media, fDom, aDom),
            CriterioParada.MetodoDirecto, MetodoId.SENAL_ESPECTRO,
            errorEstimado = if (kMax > 0) ErrorEstimado(0.5 * fs / n, null, OrigenError.COTA_TEORICA) else null,
            evaluaciones = n.toLong(),
            avisos = avisos,
            comprobacion = parseval(xr, xi, fr, fi),
        )
    }

    /** DFT completa de una señal real. */
    fun dft(y: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<TransformadaDiscreta> {
        validar(y, 1.0, minimo = 1)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(Fft.celdas(y.size) + 2L * y.size)
        ctx.punto()
        val xi = DoubleArray(y.size)
        val (fr, fi) = Fft.transformar(y, xi)
        return Resultado.exito(TransformadaDiscreta(fr, fi), CriterioParada.MetodoDirecto, MetodoId.SENAL_DFT, evaluaciones = y.size.toLong(), comprobacion = parseval(y, xi, fr, fi))
    }

    /** Estimador de Jacobsen: δ = −Re[(X_{k+1} − X_{k−1})/(2X_k − X_{k−1} − X_{k+1})], en |δ| ≤ ½. */
    private fun jacobsen(fr: DoubleArray, fi: DoubleArray, k: Int): Double {
        val nr = fr[k + 1] - fr[k - 1]
        val ni = fi[k + 1] - fi[k - 1]
        val dr = 2 * fr[k] - fr[k - 1] - fr[k + 1]
        val di = 2 * fi[k] - fi[k - 1] - fi[k + 1]
        val den = dr * dr + di * di
        if (den == 0.0) return 0.0
        val d = -(nr * dr + ni * di) / den
        return if (d.isFinite()) d.coerceIn(-0.5, 0.5) else 0.0
    }

    /** Vértice de la parábola por (−1, ln a), (0, ln b), (1, ln c). */
    private fun gaussiana(a: Double, b: Double, c: Double): Double {
        if (a <= 0 || b <= 0 || c <= 0) return 0.0
        val la = ln(a)
        val lb = ln(b)
        val lc = ln(c)
        val den = la - 2 * lb + lc
        if (den >= 0) return 0.0
        return (0.5 * (la - lc) / den).coerceIn(-0.5, 0.5)
    }

    /** Transformada de Fourier en tiempo discreto de x en la frecuencia normalizada ν (ciclos por muestra). */
    private fun dtft(x: DoubleArray, nu: Double): Pair<Double, Double> {
        var sr = 0.0
        var si = 0.0
        for (j in x.indices) {
            // reducción del ángulo: ν·j mod 1, para que no pierda cifras con j grande
            val giro = nu * j
            val a = -2 * PI * (giro - Math.floor(giro))
            sr += x[j] * cos(a)
            si += x[j] * sin(a)
        }
        return sr to si
    }
}
