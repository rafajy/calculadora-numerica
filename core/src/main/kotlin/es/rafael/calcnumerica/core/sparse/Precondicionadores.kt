package es.rafael.calcnumerica.core.sparse

import java.lang.System
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Los precondicionadores de SPEC §10. */
enum class TipoPrecondicionador { NINGUNO, JACOBI, ILU0, IC0 }

/** Un precondicionador M ≈ A: [aplicar] calcula z = M⁻¹·r. [simetricoDefinido] dice si M es simétrico definido positivo (lo que PCG y MINRES exigen). */
interface Precondicionador {
    val tipo: TipoPrecondicionador
    val simetricoDefinido: Boolean
    fun aplicar(r: DoubleArray, z: DoubleArray)
}

class ConstruccionPrec(val precondicionador: Precondicionador?, val error: ErrorNumerico?)

/**
 * **Precondicionadores** (Saad, *Iterative Methods for Sparse Linear Systems*, 2.ª ed., cap. 10; Meijerink y van der Vorst, 1977):
 *
 * - **Jacobi**: M = diag(A). Barato; solo ayuda si la diagonal varía mucho (con diagonal constante, como el Laplaciano, no cambia nada).
 * - **ILU(0)**: factorización LU incompleta SIN relleno (cero llenado): L y U tienen exactamente el patrón de A. Para una matriz tridiagonal es la LU exacta.
 *   No es simétrica: sirve a GMRES y BiCGSTAB, no a PCG ni MINRES.
 * - **IC(0)**: Cholesky incompleto sin relleno A ≈ L·Lᵀ, para A simétrica definida positiva. Puede romperse (pivote ≤ 0) incluso en una SPD que no sea una
 *   M-matriz: se informa como error, no como basura.
 */
object Precondicionadores {
    fun construir(tipo: TipoPrecondicionador, a: Csr, ctx: ContextoCalculo = contextoPorOmision()): ConstruccionPrec = when (tipo) {
        TipoPrecondicionador.NINGUNO -> ConstruccionPrec(Identidad, null)
        TipoPrecondicionador.JACOBI -> jacobi(a)
        TipoPrecondicionador.ILU0 -> ilu0(a, ctx)
        TipoPrecondicionador.IC0 -> ic0(a, ctx)
    }

    private object Identidad : Precondicionador {
        override val tipo get() = TipoPrecondicionador.NINGUNO
        override val simetricoDefinido get() = true
        override fun aplicar(r: DoubleArray, z: DoubleArray) { System.arraycopy(r, 0, z, 0, r.size) }
    }

    private fun jacobi(a: Csr): ConstruccionPrec {
        if (a.filas != a.columnas) return ConstruccionPrec(null, ErrorNumerico.ProblemaIncompatible("Jacobi pide una matriz cuadrada"))
        val d = a.diagonal()
        val umbral = 1e-14 * max(a.normaInf(), 1e-300)
        for (i in d.indices) {
            if (abs(d[i]) <= umbral) return ConstruccionPrec(null, ErrorNumerico.RupturaMetodo("el elemento diagonal a${i + 1}${i + 1} es 0 (o casi): el precondicionador de Jacobi divide por la diagonal"))
        }
        val positiva = d.all { it > 0.0 }
        return ConstruccionPrec(
            object : Precondicionador {
                override val tipo get() = TipoPrecondicionador.JACOBI
                override val simetricoDefinido get() = positiva
                override fun aplicar(r: DoubleArray, z: DoubleArray) { for (i in d.indices) z[i] = r[i] / d[i] }
            },
            null,
        )
    }

    private fun ilu0(a: Csr, ctx: ContextoCalculo): ConstruccionPrec {
        if (a.filas != a.columnas) return ConstruccionPrec(null, ErrorNumerico.ProblemaIncompatible("ILU(0) pide una matriz cuadrada"))
        val n = a.filas
        ctx.reservarCeldas(a.celdas() + n)
        val lu = a.valores.copyOf()
        val diag = IntArray(n) { -1 }
        for (i in 0 until n) for (k in a.ptrFila[i] until a.ptrFila[i + 1]) if (a.colInd[k] == i) diag[i] = k
        for (i in 0 until n) if (diag[i] < 0) return ConstruccionPrec(null, ErrorNumerico.RupturaMetodo("falta el elemento diagonal a${i + 1}${i + 1}: ILU(0) necesita la diagonal en el patrón de A"))
        val pos = IntArray(n) { -1 }
        val escala = max(a.valores.maxOfOrNull { abs(it) } ?: 0.0, 1e-300)
        for (i in 0 until n) {
            if (i % 1024 == 0) ctx.punto()
            for (k in a.ptrFila[i] until a.ptrFila[i + 1]) pos[a.colInd[k]] = k
            for (k in a.ptrFila[i] until diag[i]) {
                val j = a.colInd[k]
                lu[k] /= lu[diag[j]]
                val lik = lu[k]
                for (p in diag[j] + 1 until a.ptrFila[j + 1]) {
                    val q = pos[a.colInd[p]]
                    if (q >= 0) lu[q] -= lik * lu[p]
                }
            }
            for (k in a.ptrFila[i] until a.ptrFila[i + 1]) pos[a.colInd[k]] = -1
            if (!(abs(lu[diag[i]]) > 1e-14 * escala)) return ConstruccionPrec(null, ErrorNumerico.RupturaMetodo("el pivote ${i + 1} de ILU(0) es 0 (o casi): la factorización incompleta se rompe"))
        }
        return ConstruccionPrec(
            object : Precondicionador {
                override val tipo get() = TipoPrecondicionador.ILU0
                override val simetricoDefinido get() = false
                override fun aplicar(r: DoubleArray, z: DoubleArray) {
                    for (i in 0 until n) {
                        var s = r[i]
                        for (k in a.ptrFila[i] until diag[i]) s -= lu[k] * z[a.colInd[k]]
                        z[i] = s
                    }
                    for (i in n - 1 downTo 0) {
                        var s = z[i]
                        for (k in diag[i] + 1 until a.ptrFila[i + 1]) s -= lu[k] * z[a.colInd[k]]
                        z[i] = s / lu[diag[i]]
                    }
                }
            },
            null,
        )
    }

    private fun ic0(a: Csr, ctx: ContextoCalculo): ConstruccionPrec {
        if (a.filas != a.columnas) return ConstruccionPrec(null, ErrorNumerico.ProblemaIncompatible("IC(0) pide una matriz cuadrada"))
        if (!a.esSimetrica(1e-10)) return ConstruccionPrec(null, ErrorNumerico.NoSPD("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): IC(0) necesita A = Aᵀ"))
        val n = a.filas
        // triángulo inferior (columnas ≤ i, ascendentes; la diagonal es el último elemento de cada fila)
        var cuenta = 0
        for (i in 0 until n) for (k in a.ptrFila[i] until a.ptrFila[i + 1]) if (a.colInd[k] <= i) cuenta++
        ctx.reservarCeldas(2L * cuenta + a.celdas() + n)
        val lptr = IntArray(n + 1)
        val lcol = IntArray(cuenta)
        val lval = DoubleArray(cuenta)
        var m = 0
        for (i in 0 until n) {
            for (k in a.ptrFila[i] until a.ptrFila[i + 1]) if (a.colInd[k] <= i) { lcol[m] = a.colInd[k]; lval[m] = a.valores[k]; m++ }
            lptr[i + 1] = m
            if (lptr[i + 1] == lptr[i] || lcol[m - 1] != i) return ConstruccionPrec(null, ErrorNumerico.NoSPD("a${i + 1}${i + 1} = 0: una matriz definida positiva tiene la diagonal positiva"))
        }
        val pos = IntArray(n) { -1 }
        for (i in 0 until n) {
            if (i % 1024 == 0) ctx.punto()
            for (k in lptr[i] until lptr[i + 1]) pos[lcol[k]] = k
            val fin = lptr[i + 1] - 1
            for (k in lptr[i] until fin) {
                val j = lcol[k]
                var s = lval[k]
                for (q in lptr[j] until lptr[j + 1] - 1) {
                    val p = pos[lcol[q]]
                    if (p >= 0 && lcol[q] < j) s -= lval[p] * lval[q]
                }
                lval[k] = s / lval[lptr[j + 1] - 1]
            }
            var d = lval[fin]
            for (k in lptr[i] until fin) d -= lval[k] * lval[k]
            for (k in lptr[i] until lptr[i + 1]) pos[lcol[k]] = -1
            if (!(d > 1e-14 * abs(lval[fin]))) {
                return ConstruccionPrec(null, ErrorNumerico.NoSPD("el pivote ${i + 1} de IC(0) es ${"%.3g".formatearRaiz(d)} (≤ 0 o casi): no es definida positiva o IC(0) se rompe en esta matriz (le pasa a algunas SPD que no son M-matrices; pruebe Jacobi)"))
            }
            lval[fin] = sqrt(d)
        }
        return ConstruccionPrec(
            object : Precondicionador {
                override val tipo get() = TipoPrecondicionador.IC0
                override val simetricoDefinido get() = true
                override fun aplicar(r: DoubleArray, z: DoubleArray) {
                    System.arraycopy(r, 0, z, 0, n)
                    for (i in 0 until n) {
                        var s = z[i]
                        for (k in lptr[i] until lptr[i + 1] - 1) s -= lval[k] * z[lcol[k]]
                        z[i] = s / lval[lptr[i + 1] - 1]
                    }
                    for (i in n - 1 downTo 0) {
                        val zi = z[i] / lval[lptr[i + 1] - 1]
                        z[i] = zi
                        for (k in lptr[i] until lptr[i + 1] - 1) z[lcol[k]] -= lval[k] * zi
                    }
                }
            },
            null,
        )
    }
}
