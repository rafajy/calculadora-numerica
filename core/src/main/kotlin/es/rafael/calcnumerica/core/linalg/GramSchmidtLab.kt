package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.sqrt

/** Q (columnas ortonormales), R (triangular superior) y la pérdida de ortogonalidad ‖QᵀQ − I‖₂. */
class ResultadoGramSchmidt(val q: Valor.Matriz, val r: Valor.Matriz, val perdida: Double)

/**
 * Laboratorio de Gram–Schmidt (fase 21H) en coma flotante: el clásico proyecta cada columna sobre las q ya halladas con la columna ORIGINAL; el
 * modificado, con la que va quedando. En aritmética exacta son iguales; en coma flotante el clásico pierde la ortogonalidad cuando A está mal
 * condicionada (Björck, «Solving linear least squares problems by Gram–Schmidt orthogonalization», *BIT* 7, 1967; Trefethen y Bau, lección 8).
 */
object GramSchmidtLab {
    fun ortogonalizar(a: Valor.Matriz, modificado: Boolean): ResultadoGramSchmidt {
        val m = a.filas
        val n = a.columnas
        require(n <= m) { "Gram–Schmidt necesita al menos tantas filas como columnas" }
        val q = Array(n) { DoubleArray(m) }
        val r = Array(n) { DoubleArray(n) }
        for (j in 0 until n) {
            val v = DoubleArray(m) { a[it, j] }
            for (i in 0 until j) {
                val base = if (modificado) v else DoubleArray(m) { a[it, j] }
                val rij = (0 until m).sumOf { q[i][it] * base[it] }
                r[i][j] = rij
                for (k in 0 until m) v[k] -= rij * q[i][k]
            }
            val norma = sqrt(v.sumOf { it * it })
            require(norma > 0.0) { "las columnas son linealmente dependientes (la columna ${j + 1} se anula)" }
            r[j][j] = norma
            for (k in 0 until m) q[j][k] = v[k] / norma
        }
        val e = Array(n) { i -> DoubleArray(n) { j -> (0 until m).sumOf { q[i][it] * q[j][it] } - if (i == j) 1.0 else 0.0 } }
        return ResultadoGramSchmidt(
            Valor.Matriz(m, n, DoubleArray(m * n) { q[it % n][it / n] }),
            Valor.Matriz(n, n, DoubleArray(n * n) { r[it / n][it % n] }),
            normaEspectralSimetrica(e),
        )
    }

    /** ‖E‖₂ de una E simétrica: el mayor |λ|, por el método de la potencia (200 pasos; E es pequeña). */
    private fun normaEspectralSimetrica(e: Array<DoubleArray>): Double {
        val n = e.size
        var v = DoubleArray(n) { 1.0 + 0.1 * it }
        var estimacion = 0.0
        repeat(200) {
            val w = DoubleArray(n) { i -> (0 until n).sumOf { e[i][it] * v[it] } }
            val norma = sqrt(w.sumOf { it * it })
            if (norma == 0.0) return 0.0
            estimacion = norma / sqrt(v.sumOf { it * it })
            v = DoubleArray(n) { w[it] / norma }
        }
        return abs(estimacion)
    }
}
