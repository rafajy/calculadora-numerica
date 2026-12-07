package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** El paquete gaussiano inicial ψ₀ ∝ exp(−(x − x₀)²/(4σ₀²) + i·k₀x): centro, anchura (desviación típica de |ψ|²) y número de onda. */
data class PaqueteGaussiano(val x0: Double, val sigma0: Double, val k0: Double)

/**
 * La evolución: la malla y V, unos fotogramas de |ψ|² y Re ψ, y las series de la norma, ⟨x⟩, ⟨p⟩, σₓ y la probabilidad a la derecha de
 * [umbralTransmision] en cada instante guardado.
 */
class EvolucionSchrodinger internal constructor(
    val x: DoubleArray,
    val v: DoubleArray,
    val tiemposFotograma: DoubleArray,
    val densidades: List<DoubleArray>,
    val reales: List<DoubleArray>,
    val t: DoubleArray,
    val norma: DoubleArray,
    val posicion: DoubleArray,
    val momento: DoubleArray,
    val anchura: DoubleArray,
    val derecha: DoubleArray,
    val umbralTransmision: Double,
    val absorbente: Boolean,
) : ConSalidas {
    val transmitida: Double get() = derecha.last()

    override fun salidas(): List<Salida> = listOf(
        Salida("probabilidad a la derecha", Valor.Escalar(transmitida)), Salida("norma final", Valor.Escalar(norma.last())),
        Salida("⟨x⟩ final", Valor.Escalar(posicion.last())), Salida("⟨p⟩ final", Valor.Escalar(momento.last())),
        Salida("observables", Valor.Tabla(listOf("t", "norma", "⟨x⟩", "⟨p⟩", "σx", "P derecha"), t.indices.map { doubleArrayOf(t[it], norma[it], posicion[it], momento[it], anchura[it], derecha[it]) })),
        Salida("|ψ|² final", Valor.FuncionTabulada(x, densidades.last())),
    )
}

/**
 * **Ecuación de Schrödinger dependiente del tiempo en 1D** (fase 26J, PF03) en unidades adimensionales (ħ = 1): i·∂ψ/∂t = Hψ, H = −(1/2m)∂²ₓ + V(x),
 * con ψ = 0 en los extremos (paredes reflectantes) o con un **potencial absorbente complejo** −iW(x) en el 10 % de cada borde (W cuadrático;
 * Muga et al., *Phys. Rep.* 395, 2004), que se lleva lo que llega sin reflejarlo apenas.
 * - **Crank–Nicolson**: (I + iΔt·H/2)ψⁿ⁺¹ = (I − iΔt·H/2)ψⁿ, con el hamiltoniano de diferencias de orden 2 de la 23C; es la transformada de Cayley
 *   de H, **unitaria** (conserva la norma hasta el redondeo) y de orden 2 en Δt y en Δx (Goldberg, Schey y Schwartz, *Am. J. Phys.* 35, 1967).
 *   Cada paso es un sistema tridiagonal complejo resuelto por Thomas (O(N)).
 * - Observables por la regla del trapecio en la malla: norma, ⟨x⟩, ⟨p⟩ = ∫(Re ψ·∂ₓIm ψ − Im ψ·∂ₓRe ψ) dx (derivadas centradas de orden 4), σₓ y la
 *   probabilidad a la derecha de un punto (la transmitida por una barrera, cuando el paquete ya la ha pasado).
 */
object SchrodingerTiempo {
    const val MAX_NODOS = 8000
    const val MAX_PASOS = 200_000
    const val MAX_FOTOGRAMAS = 150
    const val MAX_SERIE = 2000

    fun evolucionar(
        v: (Double) -> Double, masa: Double, a: Double, b: Double, n: Int, paquete: PaqueteGaussiano, dt: Double, tFinal: Double,
        absorbente: Boolean, umbralTransmision: Double, fotogramas: Int = 100, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<EvolucionSchrodinger> {
        if (!(masa > 0) || !masa.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("masa", "debe ser positiva"))
        if (!(b > a) || !a.isFinite() || !b.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dominio", "a < b"))
        if (n !in 50..MAX_NODOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("N", "entre 50 y $MAX_NODOS nodos"))
        if (!(dt > 0) || !(tFinal > 0) || !dt.isFinite() || !tFinal.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo", "Δt y t final positivos"))
        val pasos = Math.ceil(tFinal / dt - 1e-9).toLong()
        if (pasos > MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Δt", "hacen falta $pasos pasos (más de $MAX_PASOS)"))
        if (!(paquete.sigma0 > 0) || !paquete.x0.isFinite() || !paquete.k0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paquete", "σ₀ > 0 y x₀, k₀ finitos"))
        if (paquete.x0 - 3 * paquete.sigma0 < a || paquete.x0 + 3 * paquete.sigma0 > b) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paquete", "debe caber en el dominio (x₀ ± 3σ₀ dentro de [a, b])"))
        val h = (b - a) / (n + 1)
        if (paquete.sigma0 < 3 * h) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paquete", "σ₀ debe ser al menos 3·Δx = ${"%.3g".formatearRaiz(3 * h)}: aumente N"))
        ctx.reservarCeldas(12L * n + 2L * fotogramas * n)
        val paso = tFinal / pasos
        val x = DoubleArray(n) { a + (it + 1) * h }
        val vx = DoubleArray(n)
        for (i in 0 until n) {
            vx[i] = v(x[i])
            if (!vx[i].isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x[i], "V no está definido en x = ${x[i]}"))
        }
        // potencial absorbente: W = η·s² en el 10 % de cada borde (s de 0 a 1 hacia el extremo)
        val w = DoubleArray(n)
        val borde = 0.1 * (b - a)
        if (absorbente) {
            val eta = 5.0 * (1 + paquete.k0 * paquete.k0 / (2 * masa))
            for (i in 0 until n) {
                val s = max(max(a + borde - x[i], x[i] - (b - borde)), 0.0) / borde
                w[i] = eta * s * s
            }
        }
        // ψ₀
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (i in 0 until n) {
            val g = exp(-(x[i] - paquete.x0).let { it * it } / (4 * paquete.sigma0 * paquete.sigma0))
            re[i] = g * cos(paquete.k0 * x[i])
            im[i] = g * sin(paquete.k0 * x[i])
        }
        val n0 = sqrt(normaCuadrado(re, im, h))
        for (i in 0 until n) { re[i] /= n0; im[i] /= n0 }
        // H tridiagonal: diagonal d_i = 1/(m h²) + V_i − i·W_i, fuera de la diagonal e = −1/(2 m h²)
        val e = -1 / (2 * masa * h * h)
        val dReal = DoubleArray(n) { 1 / (masa * h * h) + vx[it] }
        // A = I + iΔt/2·H: diagonal 1 + (Δt/2)W + i(Δt/2)d, fuera iΔt/2·e; B = I − iΔt/2·H: diagonal 1 − (Δt/2)W − i(Δt/2)d, fuera −iΔt/2·e
        val c = paso / 2
        val aDiagRe = DoubleArray(n) { 1 + c * w[it] }
        val aDiagIm = DoubleArray(n) { c * dReal[it] }
        val aOffIm = c * e
        // factorización de Thomas de A (compleja), una sola vez: A = L·U con U de diagonal 1
        val gRe = DoubleArray(n)
        val gIm = DoubleArray(n)
        val pivRe = DoubleArray(n)
        val pivIm = DoubleArray(n)
        // piv_0 = a_0; g_i = off/piv_i; piv_{i+1} = a_{i+1} − off·g_i (off·off = −(aOffIm)²)
        pivRe[0] = aDiagRe[0]; pivIm[0] = aDiagIm[0]
        for (i in 0 until n - 1) {
            val den = pivRe[i] * pivRe[i] + pivIm[i] * pivIm[i]
            // g = (i·aOffIm)/piv
            gRe[i] = aOffIm * pivIm[i] / den
            gIm[i] = aOffIm * pivRe[i] / den
            // off·g = i·aOffIm·g
            val ogRe = -aOffIm * gIm[i]
            val ogIm = aOffIm * gRe[i]
            pivRe[i + 1] = aDiagRe[i + 1] - ogRe
            pivIm[i + 1] = aDiagIm[i + 1] - ogIm
        }
        val rhsRe = DoubleArray(n)
        val rhsIm = DoubleArray(n)
        val cada = max(1L, pasos / MAX_SERIE)
        val cadaFoto = max(1L, pasos / (fotogramas.coerceIn(2, MAX_FOTOGRAMAS) - 1))
        val ts = ArrayList<Double>()
        val nor = ArrayList<Double>()
        val pos = ArrayList<Double>()
        val mom = ArrayList<Double>()
        val anc = ArrayList<Double>()
        val der = ArrayList<Double>()
        val tf = ArrayList<Double>()
        val dens = ArrayList<DoubleArray>()
        val reales = ArrayList<DoubleArray>()
        fun observar(t: Double) {
            var s0 = 0.0
            var s1 = 0.0
            var s2 = 0.0
            var sp = 0.0
            var sd = 0.0
            for (i in 0 until n) {
                val p = re[i] * re[i] + im[i] * im[i]
                s0 += p
                s1 += p * x[i]
                s2 += p * x[i] * x[i]
                if (x[i] > umbralTransmision) sd += p
                // derivada centrada de orden 4 (ψ = 0 fuera del dominio)
                fun r(j: Int) = if (j in 0 until n) re[j] else 0.0
                fun m(j: Int) = if (j in 0 until n) im[j] else 0.0
                val dre = (-r(i + 2) + 8 * r(i + 1) - 8 * r(i - 1) + r(i - 2)) / (12 * h)
                val dim = (-m(i + 2) + 8 * m(i + 1) - 8 * m(i - 1) + m(i - 2)) / (12 * h)
                sp += re[i] * dim - im[i] * dre
            }
            val norma = s0 * h
            val media = if (norma > 0) s1 * h / norma else 0.0
            ts.add(t); nor.add(norma); pos.add(media); mom.add(if (norma > 0) sp * h / norma else 0.0)
            anc.add(if (norma > 0) sqrt(max(s2 * h / norma - media * media, 0.0)) else 0.0)
            der.add(sd * h)
        }
        fun foto(t: Double) {
            tf.add(t)
            dens.add(DoubleArray(n) { re[it] * re[it] + im[it] * im[it] })
            reales.add(re.copyOf())
        }
        observar(0.0)
        foto(0.0)
        for (k in 1..pasos) {
            if (k % 64 == 0L) {
                ctx.punto()
                ctx.progreso(k.toDouble() / pasos, null)
            }
            // rhs = B·ψ: diagonal (1 − cW) − i·c·d; fuera −i·c·e
            for (i in 0 until n) {
                val dRe = 1 - c * w[i]
                val dIm = -c * dReal[i]
                var sRe = dRe * re[i] - dIm * im[i]
                var sIm = dRe * im[i] + dIm * re[i]
                val vecRe = (if (i > 0) re[i - 1] else 0.0) + (if (i + 1 < n) re[i + 1] else 0.0)
                val vecIm = (if (i > 0) im[i - 1] else 0.0) + (if (i + 1 < n) im[i + 1] else 0.0)
                // (−i·c·e)·vec = c·e·vecIm − i·c·e·vecRe
                sRe += c * e * vecIm
                sIm -= c * e * vecRe
                rhsRe[i] = sRe
                rhsIm[i] = sIm
            }
            // sustitución hacia delante: y_i = (rhs_i − off·y_{i−1})/piv_i
            for (i in 0 until n) {
                var yRe = rhsRe[i]
                var yIm = rhsIm[i]
                if (i > 0) {
                    // off·y_{i−1} = i·aOffIm·y
                    yRe -= -aOffIm * rhsIm[i - 1]
                    yIm -= aOffIm * rhsRe[i - 1]
                }
                val den = pivRe[i] * pivRe[i] + pivIm[i] * pivIm[i]
                rhsRe[i] = (yRe * pivRe[i] + yIm * pivIm[i]) / den
                rhsIm[i] = (yIm * pivRe[i] - yRe * pivIm[i]) / den
            }
            // hacia atrás: ψ_i = y_i − g_i·ψ_{i+1}
            re[n - 1] = rhsRe[n - 1]
            im[n - 1] = rhsIm[n - 1]
            for (i in n - 2 downTo 0) {
                re[i] = rhsRe[i] - (gRe[i] * re[i + 1] - gIm[i] * im[i + 1])
                im[i] = rhsIm[i] - (gRe[i] * im[i + 1] + gIm[i] * re[i + 1])
            }
            if (k % cada == 0L || k == pasos) observar(k * paso)
            if (k % cadaFoto == 0L || k == pasos) foto(k * paso)
        }
        if (re.any { !it.isFinite() } || im.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("ψ dejó de ser finita"))
        val normas = nor.toDoubleArray()
        val avisos = ArrayList<Aviso>()
        val derivaNorma = normas.maxOf { abs(it - 1) }
        // con paredes, el paquete no debe llegar a los extremos (se reflejaría)
        if (!absorbente) {
            val bordeDens = dens.maxOf { d -> max(d.take(max(1, n / 50)).max(), d.takeLast(max(1, n / 50)).max()) }
            val pico = dens.maxOf { it.max() }
            if (bordeDens > 1e-6 * pico) avisos.add(Aviso(CodigoAviso.GENERAL, "El paquete llega a los extremos del dominio y se refleja en ellos: amplíe el dominio o use el borde absorbente."))
        }
        // resolución: k₀·Δx y el número de onda más rápido del paquete
        val kmax = abs(paquete.k0) + 3 / (2 * paquete.sigma0)
        if (kmax * h > 0.5) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La malla es basta para el paquete (k·Δx = ${"%.2f".formatearRaiz(kmax * h)} > 0,5): la dispersión numérica falsea la velocidad; aumente N."))
        val comp = if (absorbente) {
            val crece = (1 until normas.size).maxOfOrNull { normas[it] - normas[it - 1] } ?: 0.0
            Comprobacion("con borde absorbente la norma no crece (solo puede bajar al absorber)", crece <= 1e-12, max(0.0, crece))
        } else {
            Comprobacion("Crank–Nicolson es unitario: la norma se conserva a 1e-10", derivaNorma <= 1e-10, derivaNorma)
        }
        return Resultado.exito(
            EvolucionSchrodinger(x, vx, tf.toDoubleArray(), dens, reales, ts.toDoubleArray(), normas, pos.toDoubleArray(), mom.toDoubleArray(), anc.toDoubleArray(), der.toDoubleArray(), umbralTransmision, absorbente),
            CriterioParada.MetodoDirecto, MetodoId.FIS_SCHRODINGER_TIEMPO,
            iteraciones = pasos.toInt(),
            avisos = avisos, comprobacion = comp,
        )
    }

    private fun normaCuadrado(re: DoubleArray, im: DoubleArray, h: Double): Double {
        var s = 0.0
        for (i in re.indices) s += re[i] * re[i] + im[i] * im[i]
        return s * h
    }

    /**
     * La transmisión de una barrera rectangular de altura [v0] y anchura [w] para una partícula de energía E = k²/2m (Griffiths, ec. 2.169 y
     * problema 2.33): T = 1/(1 + V₀²·sinh²(κw)/(4E(V₀ − E))) bajo la barrera y con sin² encima.
     */
    fun transmisionBarrera(e: Double, v0: Double, w: Double, masa: Double): Double = when {
        e <= 0 -> 0.0
        abs(e - v0) < 1e-12 * v0 -> 1 / (1 + masa * v0 * w * w / 2)
        e < v0 -> { val k = sqrt(2 * masa * (v0 - e)); val s = Math.sinh(k * w); 1 / (1 + v0 * v0 * s * s / (4 * e * (v0 - e))) }
        else -> { val q = sqrt(2 * masa * (e - v0)); val s = sin(q * w); 1 / (1 + v0 * v0 * s * s / (4 * e * (e - v0))) }
    }
}
