package es.rafael.calcnumerica.core.signal

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transformada rápida de Fourier para CUALQUIER número de puntos.
 *
 * - n potencia de 2: Cooley-Tukey de base 2 iterativa, con inversión de bits y factores de giro calculados uno a uno con `cos`/`sin`
 *   (no por recurrencia, que acumula redondeo). Cooley y Tukey (1965).
 * - Cualquier otro n (también primo): algoritmo de Bluestein (1970) o «chirp z»: nk = (n² + k² − (k − n)²)/2 convierte la DFT en una
 *   convolución que se hace con FFT de base 2 de tamaño m ≥ 2n − 1. El ángulo πk²/n se reduce con k² mod 2n en enteros, para que no
 *   pierda cifras con k grande.
 *
 * Convenio: X_k = Σ_j x_j·e^(−2πi·jk/n); la inversa divide por n.
 */
object Fft {
    /** DFT (o su inversa) de la señal compleja ([re], [im]); no modifica las entradas. */
    fun transformar(re: DoubleArray, im: DoubleArray, inversa: Boolean = false): Pair<DoubleArray, DoubleArray> {
        require(re.size == im.size) { "Las partes real e imaginaria deben tener la misma longitud" }
        val n = re.size
        val r = re.copyOf()
        val i = im.copyOf()
        if (n <= 1) return r to i
        // la inversa: conj(DFT(conj(x)))/n
        if (inversa) for (k in 0 until n) i[k] = -i[k]
        val (xr, xi) = if (n and (n - 1) == 0) { base2(r, i); r to i } else bluestein(r, i)
        if (inversa) for (k in 0 until n) { xr[k] /= n; xi[k] = -xi[k] / n }
        return xr to xi
    }

    /** Memoria (en números) que necesita una transformada de n puntos, para declararla antes de empezar. */
    fun celdas(n: Int): Long = if (n and (n - 1) == 0) 3L * n else 7L * siguientePotencia(2 * n - 1)

    internal fun siguientePotencia(n: Int): Int {
        var m = 1
        while (m < n) m = m shl 1
        return m
    }

    /** Cooley-Tukey de base 2, en sitio, sentido directo. */
    private fun base2(r: DoubleArray, i: DoubleArray) {
        val n = r.size
        // inversión de bits
        var j = 0
        for (k in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (k < j) {
                var t = r[k]; r[k] = r[j]; r[j] = t
                t = i[k]; i[k] = i[j]; i[j] = t
            }
        }
        val c = DoubleArray(n / 2) { cos(2 * PI * it / n) }
        val s = DoubleArray(n / 2) { -sin(2 * PI * it / n) }
        var largo = 2
        while (largo <= n) {
            val mitad = largo / 2
            val salto = n / largo
            var inicio = 0
            while (inicio < n) {
                for (k in 0 until mitad) {
                    val wr = c[k * salto]
                    val wi = s[k * salto]
                    val a = inicio + k
                    val b = a + mitad
                    val tr = r[b] * wr - i[b] * wi
                    val ti = r[b] * wi + i[b] * wr
                    r[b] = r[a] - tr; i[b] = i[a] - ti
                    r[a] += tr; i[a] += ti
                }
                inicio += largo
            }
            largo = largo shl 1
        }
    }

    /** Bluestein: X_k = w_k·Σ_j (x_j·w_j)·conj(w_{k−j}), con w_k = e^(−πi·k²/n). */
    private fun bluestein(xr: DoubleArray, xi: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = xr.size
        val m = siguientePotencia(2 * n - 1)
        val dosN = 2L * n
        val wr = DoubleArray(n)
        val wi = DoubleArray(n)
        for (k in 0 until n) {
            val ang = PI * ((k.toLong() * k) % dosN) / n
            wr[k] = cos(ang); wi[k] = -sin(ang)
        }
        val ar = DoubleArray(m)
        val ai = DoubleArray(m)
        for (k in 0 until n) {
            ar[k] = xr[k] * wr[k] - xi[k] * wi[k]
            ai[k] = xr[k] * wi[k] + xi[k] * wr[k]
        }
        val br = DoubleArray(m)
        val bi = DoubleArray(m)
        br[0] = wr[0]; bi[0] = -wi[0]
        for (k in 1 until n) {
            br[k] = wr[k]; bi[k] = -wi[k]
            br[m - k] = wr[k]; bi[m - k] = -wi[k]
        }
        base2(ar, ai)
        base2(br, bi)
        // producto y convolución inversa (conj, DFT, conj, /m)
        for (k in 0 until m) {
            val pr = ar[k] * br[k] - ai[k] * bi[k]
            val pi = ar[k] * bi[k] + ai[k] * br[k]
            ar[k] = pr; ai[k] = -pi
        }
        base2(ar, ai)
        val rr = DoubleArray(n)
        val ri = DoubleArray(n)
        for (k in 0 until n) {
            val cr = ar[k] / m
            val ci = -ai[k] / m
            rr[k] = cr * wr[k] - ci * wi[k]
            ri[k] = cr * wi[k] + ci * wr[k]
        }
        return rr to ri
    }
}
