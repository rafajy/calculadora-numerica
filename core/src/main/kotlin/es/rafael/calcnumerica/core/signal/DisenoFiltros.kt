package es.rafael.calcnumerica.core.signal

import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.core.poly.RaicesPolinomio
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

enum class TipoFiltroDigital { PASO_BAJO, PASO_ALTO, PASO_BANDA, BANDA_ELIMINADA }

enum class FamiliaIir { BUTTERWORTH, CHEBYSHEV_I }

/**
 * Fase 25H: un filtro digital H(z) = Σ bₖ z⁻ᵏ / Σ aₖ z⁻ᵏ (a₀ = 1) con sus polos y ceros en el plano z. [aplicar] filtra una señal (forma directa II
 * traspuesta).
 */
class FiltroDigital internal constructor(
    val b: DoubleArray,
    val a: DoubleArray,
    val polosRe: DoubleArray,
    val polosIm: DoubleArray,
    val cerosRe: DoubleArray,
    val cerosIm: DoubleArray,
) : ConSalidas {
    /** H(e^{iω}) con ω = 2πf/fs, como (re, im). */
    fun respuesta(f: Double, fs: Double): DoubleArray {
        val w = 2 * PI * f / fs
        fun evalua(c: DoubleArray): Pair<Double, Double> {
            var re = 0.0; var im = 0.0
            for (k in c.indices) { re += c[k] * cos(w * k); im -= c[k] * sin(w * k) }
            return re to im
        }
        val (nr, ni) = evalua(b)
        val (dr, di) = evalua(a)
        val d = dr * dr + di * di
        return doubleArrayOf((nr * dr + ni * di) / d, (ni * dr - nr * di) / d)
    }

    /** La respuesta en [n] frecuencias de 0 a fs/2: (frecuencias, |H| en dB, fase en grados desenrollada). */
    fun bode(fs: Double, n: Int = 400): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val f = DoubleArray(n) { fs / 2 * it / (n - 1) }
        val db = DoubleArray(n); val fase = DoubleArray(n)
        var anterior = 0.0; var vueltas = 0.0
        for (k in 0 until n) {
            val h = respuesta(f[k], fs)
            db[k] = 20 * log10(maxOf(hypot(h[0], h[1]), 1e-15))
            val ph = Math.toDegrees(kotlin.math.atan2(h[1], h[0]))
            if (k > 0) { val d = ph - anterior; if (d > 180) vueltas -= 360 else if (d < -180) vueltas += 360 }
            anterior = ph
            fase[k] = ph + vueltas
        }
        return Triple(f, db, fase)
    }

    fun aplicar(x: DoubleArray): DoubleArray {
        val n = maxOf(a.size, b.size)
        val bb = DoubleArray(n) { b.getOrElse(it) { 0.0 } }
        val aa = DoubleArray(n) { a.getOrElse(it) { 0.0 } }
        val z = DoubleArray(n)
        return DoubleArray(x.size) { i ->
            val y = bb[0] * x[i] + z[0]
            for (k in 1 until n) z[k - 1] = (if (k < n - 1) z[k] else 0.0) + bb[k] * x[i] - aa[k] * y
            y
        }
    }

    val estable: Boolean get() = polosRe.indices.all { hypot(polosRe[it], polosIm[it]) < 1 }

    override fun salidas(): List<Salida> = listOf(Salida("b", Valor.Vector(b)), Salida("a", Valor.Vector(a)))
}

/**
 * **Diseño de filtros digitales** (fase 25H, PM11; Oppenheim y Schafer, *Discrete-Time Signal Processing*, 3.ª ed., §7.2–7.5): FIR por el método
 * de la ventana (sinc ideal truncada y ponderada, fase lineal) e IIR Butterworth y Chebyshev I por la **transformación bilineal** con
 * predistorsión de la frecuencia de corte (así el corte digital es exacto: −3 dB en Butterworth, −rizado en Chebyshev).
 */
object DisenoFiltros {
    const val ORDEN_MAX_IIR = 20
    const val ORDEN_MAX_FIR = 2000

    private fun validarFrecuencias(tipo: TipoFiltroDigital, f1: Double, f2: Double?, fs: Double): ErrorNumerico.ParametroInvalido? {
        if (!(fs > 0) || !fs.isFinite()) return ErrorNumerico.ParametroInvalido("fs", "la frecuencia de muestreo debe ser positiva")
        if (!(f1 > 0) || f1 >= fs / 2) return ErrorNumerico.ParametroInvalido("frecuencia de corte", "debe estar entre 0 y fs/2 = ${fs / 2}")
        if (tipo == TipoFiltroDigital.PASO_BANDA || tipo == TipoFiltroDigital.BANDA_ELIMINADA) {
            if (f2 == null || !(f2 > f1) || f2 >= fs / 2) return ErrorNumerico.ParametroInvalido("segunda frecuencia", "debe estar entre f1 y fs/2")
        }
        return null
    }

    /** Coeficientes reales del polinomio de raíces complejas (re, im) en z⁻¹: Π (1 − rₖ z⁻¹). */
    private fun desdeRaices(re: DoubleArray, im: DoubleArray): DoubleArray {
        var cr = doubleArrayOf(1.0); var ci = doubleArrayOf(0.0)
        for (k in re.indices) {
            val nr = DoubleArray(cr.size + 1); val ni = DoubleArray(cr.size + 1)
            for (j in cr.indices) {
                nr[j] += cr[j]; ni[j] += ci[j]
                nr[j + 1] -= re[k] * cr[j] - im[k] * ci[j]
                ni[j + 1] -= re[k] * ci[j] + im[k] * cr[j]
            }
            cr = nr; ci = ni
        }
        return cr
    }

    /** FIR de [orden] (orden + 1 coeficientes) por la ventana [ventana]. */
    fun fir(tipo: TipoFiltroDigital, orden: Int, f1: Double, f2: Double?, fs: Double, ventana: Ventana): Resultado<FiltroDigital> {
        validarFrecuencias(tipo, f1, f2, fs)?.let { return Resultado.fallo(it) }
        if (orden !in 2..ORDEN_MAX_FIR) return Resultado.fallo(ErrorNumerico.ParametroInvalido("orden", "entre 2 y $ORDEN_MAX_FIR"))
        if ((tipo == TipoFiltroDigital.PASO_ALTO || tipo == TipoFiltroDigital.BANDA_ELIMINADA) && orden % 2 != 0) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("orden", "un paso alto o una banda eliminada de fase lineal necesitan un orden par"))
        }
        val m = orden + 1
        val centro = orden / 2.0
        fun bajo(fc: Double, n: Int): Double {
            val wc = 2 * fc / fs
            val x = n - centro
            return if (x == 0.0) wc else sin(PI * wc * x) / (PI * x)
        }
        val ideal = DoubleArray(m) { n ->
            val delta = if (n - centro == 0.0) 1.0 else 0.0
            when (tipo) {
                TipoFiltroDigital.PASO_BAJO -> bajo(f1, n)
                TipoFiltroDigital.PASO_ALTO -> delta - bajo(f1, n)
                TipoFiltroDigital.PASO_BANDA -> bajo(f2!!, n) - bajo(f1, n)
                TipoFiltroDigital.BANDA_ELIMINADA -> delta - (bajo(f2!!, n) - bajo(f1, n))
            }
        }
        val h = DoubleArray(m) { ideal[it] * ventana.peso(it, orden) }
        // ganancia 1 en el centro de la banda de paso
        val ref = when (tipo) { TipoFiltroDigital.PASO_BAJO, TipoFiltroDigital.BANDA_ELIMINADA -> 0.0; TipoFiltroDigital.PASO_ALTO -> fs / 2; TipoFiltroDigital.PASO_BANDA -> (f1 + f2!!) / 2 }
        val prov = FiltroDigital(h, doubleArrayOf(1.0), DoubleArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0))
        val g = prov.respuesta(ref, fs).let { hypot(it[0], it[1]) }
        for (k in h.indices) h[k] /= g
        // los ceros: raíces de b₀zᴹ + … + b_M
        val (zr, zi) = when (val r = RaicesPolinomio.calcular(Polinomio.de(h.reversedArray()))) {
            is Resultado.Exito -> r.valor.re to r.valor.im
            is Resultado.Fallo -> DoubleArray(0) to DoubleArray(0)
        }
        return Resultado.exito(FiltroDigital(h, doubleArrayOf(1.0), DoubleArray(0), DoubleArray(0), zr, zi), CriterioParada.MetodoDirecto, MetodoId.SENAL_FIR)
    }

    /** IIR de [orden] por la transformación bilineal (paso bajo o alto); [rizadoDb] solo en Chebyshev I. */
    fun iir(familia: FamiliaIir, tipo: TipoFiltroDigital, orden: Int, fc: Double, fs: Double, rizadoDb: Double = 1.0): Resultado<FiltroDigital> {
        if (tipo != TipoFiltroDigital.PASO_BAJO && tipo != TipoFiltroDigital.PASO_ALTO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tipo", "los IIR son paso bajo o paso alto"))
        validarFrecuencias(tipo, fc, null, fs)?.let { return Resultado.fallo(it) }
        if (orden !in 1..ORDEN_MAX_IIR) return Resultado.fallo(ErrorNumerico.ParametroInvalido("orden", "entre 1 y $ORDEN_MAX_IIR"))
        if (familia == FamiliaIir.CHEBYSHEV_I && !(rizadoDb > 0 && rizadoDb < 20)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("rizado", "entre 0 y 20 dB"))
        val n = orden
        val wc = 2 * fs * tan(PI * fc / fs) // predistorsión
        // polos del prototipo analógico de corte 1 rad/s
        val qr = DoubleArray(n); val qi = DoubleArray(n)
        val eps = sqrt(10.0.pow(rizadoDb / 10) - 1)
        val mu = asinh(1 / eps) / n
        for (k in 0 until n) {
            val th = PI * (2 * k + 1) / (2 * n)
            if (familia == FamiliaIir.BUTTERWORTH) { qr[k] = -sin(th); qi[k] = cos(th) }
            else { qr[k] = -sinh(mu) * sin(th); qi[k] = cosh(mu) * cos(th) }
        }
        // polos analógicos del filtro: s = wc·q (bajo) o s = wc/q (alto); bilineal z = (2fs + s)/(2fs − s)
        val pr = DoubleArray(n); val pi = DoubleArray(n)
        for (k in 0 until n) {
            var sr: Double; var si: Double
            if (tipo == TipoFiltroDigital.PASO_BAJO) { sr = wc * qr[k]; si = wc * qi[k] }
            else { val d = qr[k] * qr[k] + qi[k] * qi[k]; sr = wc * qr[k] / d; si = -wc * qi[k] / d }
            val nr = 2 * fs + sr; val ni = si
            val dr = 2 * fs - sr; val di = -si
            val dd = dr * dr + di * di
            pr[k] = (nr * dr + ni * di) / dd; pi[k] = (ni * dr - nr * di) / dd
        }
        val cero = if (tipo == TipoFiltroDigital.PASO_BAJO) -1.0 else 1.0
        val zr = DoubleArray(n) { cero }; val zi = DoubleArray(n)
        val b = desdeRaices(zr, zi)
        val a = desdeRaices(pr, pi)
        // ganancia: 1 en el centro de la banda (−rizado en Chebyshev de orden par)
        val prov = FiltroDigital(b, a, pr, pi, zr, zi)
        val ref = if (tipo == TipoFiltroDigital.PASO_BAJO) 0.0 else fs / 2
        val objetivo = if (familia == FamiliaIir.CHEBYSHEV_I && n % 2 == 0) 1 / sqrt(1 + eps * eps) else 1.0
        val g = objetivo / prov.respuesta(ref, fs).let { hypot(it[0], it[1]) }
        val bf = DoubleArray(b.size) { b[it] * g }
        val avisos = if (n > 10) listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "con orden $n los coeficientes en forma directa pierden precisión; los polos y ceros son exactos")) else emptyList()
        return Resultado.exito(FiltroDigital(bf, a, pr, pi, zr, zi), CriterioParada.MetodoDirecto, MetodoId.SENAL_IIR, avisos = avisos)
    }
}
