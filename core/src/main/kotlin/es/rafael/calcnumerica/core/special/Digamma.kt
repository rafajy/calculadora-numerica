package es.rafael.calcnumerica.core.special

import java.lang.Math
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * **Función digamma** ψ(x) = Γ′(x)/Γ(x) (fase 28A; Abramowitz y Stegun §6.3):
 * - x ≥ 10: el desarrollo asintótico ψ(x) = ln x − 1/(2x) − Σ B₂ₖ/(2k·x^(2k)) (A&S 6.3.18).
 * - 1 ≤ x ≤ 2: la serie de Taylor alrededor de la raíz positiva x₀ = 1,4616…, ψ(x) = Σ cₖ(x − x₀)ᵏ con cₖ = (−1)^(k+1)·ζ(k + 1, x₀) (ζ de Hurwitz;
 *   42 coeficientes calculados con mpmath por `tools/referencia/coef_digamma.py`) y x − x₀ con x₀ en dos partes: así el error es RELATIVO también
 *   junto a la raíz.
 * - 2 < x < 10 y 0 < x < 1: la recurrencia ψ(x + 1) = ψ(x) + 1/x hasta caer en [1, 2] (hacia abajo los sumandos son todos positivos).
 * - x < 0: la reflexión ψ(x) = ψ(1 − x) − π·cot(πx), con cot(πx) reducido a [−½, ½] sin perder cifras. Polos en 0, −1, −2…
 */
object Digamma {
    private const val RAIZ_ALTA = 1.4616321449683622
    private const val RAIZ_BAJA = 9.549995429965697e-17

    /** B₂ₖ/(2k) para k = 1…10. */
    private val BERNOULLI = doubleArrayOf(
        1.0 / 12, -1.0 / 120, 1.0 / 252, -1.0 / 240, 1.0 / 132, -691.0 / 32760, 1.0 / 12, -3617.0 / 8160, 43867.0 / 14364, -174611.0 / 6600,
    )

    private val TAYLOR = doubleArrayOf(
        0.96767224544762117043, -0.44276316898359210609, 0.25849976095565101062, -0.1639427054424065275, 0.10782405069126236576,
        -0.072199561256454710926, 0.048804288164143107225, -0.033161126474847359292, 0.02259764823221810466, -0.015424765904948959139,
        0.010538791616612175388, -0.007204534386356868241, 0.0049267813957298534464, -0.0033698016554393280828, 0.0023051263267349278369,
        -0.0015769367714301972593, 0.0010788252019162965807, -0.00073807093899600512957, 0.00050495326583460203518, -0.00034546802510630769956,
        0.00023635601564027052792, -0.00016170622091974803449, 0.00011063372768747410904, -0.000075691795821950659192, 0.00005178575795222080869,
        -0.000035430070947659606316, 0.000024240066118601317653, -0.000016584242271854133375, 0.000011346384584663849807, -7.7628176684620944253e-6,
        5.3110609208898633873e-6, -3.6336507898010456684e-6, 2.4860227331295379489e-6, -1.7008538854332606582e-6, 1.1636675363548842703e-6,
        -7.9614254312419704004e-7, 5.4469419306694452785e-7, -3.7266161283438229589e-7, 2.5496265520215542567e-7, -1.7443695117727745218e-7,
        1.1934394829830242779e-7, -8.1651151894884088408e-8,
    )

    fun esPolo(x: Double): Boolean = x <= 0 && x == floor(x)

    fun psi(x: Double): Double {
        if (x.isNaN() || x == Double.NEGATIVE_INFINITY) return Double.NaN
        if (x == Double.POSITIVE_INFINITY) return Double.POSITIVE_INFINITY
        if (esPolo(x)) return Double.NaN
        if (x < 0) {
            // cot(πx) con x reducido a [−½, ½] (periodo 1); si |r| > ¼, cot(πr) = ±tan(π(½ − |r|)), con ½ − |r| exacto (así no se pierden
            // cifras cerca de los ceros de cot, donde tan(πr) está mal condicionada)
            val r = x - Math.rint(x)
            val cot = if (abs(r) > 0.25) Math.copySign(tan(PI * (0.5 - abs(r))), r) else 1 / tan(PI * r)
            return positivo(1 - x) - PI * cot
        }
        return positivo(x)
    }

    private fun positivo(x: Double): Double {
        if (x < 1) return taylor(x + 1) - 1 / x // ψ(x) = ψ(x + 1) − 1/x
        if (x >= 10) return asintotica(x)
        // ψ(x) = ψ(y) + Σ 1/(y + k) con y = x − n en [1, 2): todos los sumandos son positivos (o ψ(y) es pequeño junto a la raíz)
        var y = x
        var suma = 0.0
        while (y >= 2) {
            y -= 1
            suma += 1 / y
        }
        return taylor(y) + suma
    }

    /** ψ en [1, 2] por su serie de Taylor alrededor de la raíz (|x − x₀| ≤ 0,54; el radio de convergencia es x₀ = 1,46). */
    private fun taylor(x: Double): Double {
        val h = (x - RAIZ_ALTA) - RAIZ_BAJA
        var suma = 0.0
        for (k in TAYLOR.indices.reversed()) suma = (suma + TAYLOR[k]) * h
        return suma
    }

    private fun asintotica(y: Double): Double {
        val inv2 = 1 / (y * y)
        var serie = 0.0
        for (k in BERNOULLI.indices.reversed()) serie = (serie + BERNOULLI[k]) * inv2
        return ln(y) - 0.5 / y - serie
    }
}
