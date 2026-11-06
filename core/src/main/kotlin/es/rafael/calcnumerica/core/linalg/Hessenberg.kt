package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs

/**
 * **Reducción a la forma de Hessenberg superior** H = Qᵀ·A·Q por reflexiones de Householder (Golub y Van Loan, *Matrix Computations*, alg. 7.4.2):
 * H es cero por debajo de la primera subdiagonal y tiene los mismos valores propios que A; es el paso previo del algoritmo QR de Francis (una
 * iteración QR cuesta O(n²) sobre Hessenberg y O(n³) sobre una matriz llena).
 */
internal object Hessenberg {
    class Resultado(val h: MatrizDensa, val q: MatrizDensa)

    fun reducir(a: MatrizDensa, ctx: ContextoCalculo): Resultado {
        val n = a.filas
        val h = a.copia()
        val q = MatrizDensa.identidad(n)
        for (k in 0 until n - 2) {
            ctx.punto()
            // reflexión que anula h[k+2.., k]
            val x = DoubleArray(n - k - 1) { h[k + 1 + it, k] }
            val norma = Normas.norma2(x)
            if (norma == 0.0) continue
            val alfa = if (x[0] >= 0.0) -norma else norma
            x[0] -= alfa
            var vv = 0.0
            for (c in x) vv += c * c
            if (vv == 0.0) continue
            val beta = 2.0 / vv
            // H ← P·H (filas k+1..n-1)
            for (j in 0 until n) {
                var s = 0.0
                for (i in k + 1 until n) s += x[i - k - 1] * h[i, j]
                s *= beta
                for (i in k + 1 until n) h[i, j] -= s * x[i - k - 1]
            }
            // H ← H·P (columnas k+1..n-1)
            for (i in 0 until n) {
                var s = 0.0
                for (j in k + 1 until n) s += h[i, j] * x[j - k - 1]
                s *= beta
                for (j in k + 1 until n) h[i, j] -= s * x[j - k - 1]
            }
            // Q ← Q·P
            for (i in 0 until n) {
                var s = 0.0
                for (j in k + 1 until n) s += q[i, j] * x[j - k - 1]
                s *= beta
                for (j in k + 1 until n) q[i, j] -= s * x[j - k - 1]
            }
            for (i in k + 2 until n) h[i, k] = 0.0
        }
        return Resultado(h, q)
    }

    /** El mayor |h_ij| bajo la primera subdiagonal (debe ser 0). */
    fun fueraDeHessenberg(h: MatrizDensa): Double {
        var m = 0.0
        for (i in 2 until h.filas) for (j in 0 until i - 1) m = maxOf(m, abs(h[i, j]))
        return m
    }
}
