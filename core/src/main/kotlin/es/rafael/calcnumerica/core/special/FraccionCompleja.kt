package es.rafael.calcnumerica.core.special

import kotlin.math.abs

/**
 * Fracciones continuas h = 1/(b₁ + a₂/(b₂ + a₃/(b₃ + …))) con bₖ = (re₀ + paso·(k − 1)) + i·im y aₖ reales (las de E₁(ix) y de Fresnel,
 * Numerical Recipes 3.ª ed. §6.8). El método de Lentz modificado (NR §5.2) decide cuántos términos hacen falta; el valor se calcula después de
 * atrás hacia delante, que acumula muchos menos redondeos que el producto de Lentz.
 */
internal object FraccionCompleja {
    private const val EPS = 1e-17
    private const val DIMINUTO = 1e-300
    private const val MAX_ITER = 2000

    /** [Re h, Im h]. */
    fun evaluar(re0: Double, im: Double, paso: Double, a: (Int) -> Double): DoubleArray {
        var bRe = re0
        var cRe = 1 / DIMINUTO
        var cIm = 0.0
        var den = bRe * bRe + im * im
        var dRe = bRe / den
        var dIm = -im / den
        var n = MAX_ITER
        for (k in 2..MAX_ITER) {
            val ak = a(k)
            bRe += paso
            val tRe = ak * dRe + bRe
            val tIm = ak * dIm + im
            den = tRe * tRe + tIm * tIm
            dRe = tRe / den
            dIm = -tIm / den
            val cden = cRe * cRe + cIm * cIm
            val nRe = bRe + ak * cRe / cden
            val nIm = im - ak * cIm / cden
            cRe = nRe
            cIm = nIm
            val delRe = cRe * dRe - cIm * dIm
            val delIm = cRe * dIm + cIm * dRe
            if (abs(delRe - 1) + abs(delIm) < EPS) {
                n = minOf(k + 2, MAX_ITER)
                break
            }
        }
        // T = b_n; T = b_{k−1} + a_k/T para k = n…2; h = 1/T
        var tRe = re0 + paso * (n - 1)
        var tIm = im
        for (k in n downTo 2) {
            val ak = a(k)
            val d2 = tRe * tRe + tIm * tIm
            tRe = re0 + paso * (k - 2) + ak * tRe / d2
            tIm = im - ak * tIm / d2
        }
        val d2 = tRe * tRe + tIm * tIm
        return doubleArrayOf(tRe / d2, -tIm / d2)
    }
}
