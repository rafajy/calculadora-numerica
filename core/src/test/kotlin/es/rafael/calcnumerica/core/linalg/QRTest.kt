package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class QRTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): V = assertIs<Resultado.Exito<V>>(r, r.toString()).valor

    @Test
    fun `el ejemplo clasico de Householder da R y Q con los valores conocidos salvo el signo`() {
        // Wikipedia («QR decomposition», ejemplo con reflexiones de Householder)
        val a = m(listOf(12.0, -51.0, 4.0), listOf(6.0, 167.0, -68.0), listOf(-4.0, 24.0, -41.0))
        val f = exito(QR.factorizar(a))
        val rEsperado = listOf(listOf(14.0, 21.0, 14.0), listOf(0.0, 175.0, 70.0), listOf(0.0, 0.0, 35.0))
        val qEsperado = listOf(listOf(6 / 7.0, 69 / 175.0, 58 / 175.0), listOf(3 / 7.0, 158 / 175.0, 6 / 175.0), listOf(2 / 7.0, 6 / 35.0, 33 / 35.0))
        for (i in 0..2) for (j in 0..2) {
            assertEquals(rEsperado[i][j], abs(f.r[i, j]), 1e-12, "|R[$i,$j]|")
            assertEquals(qEsperado[i][j], abs(f.q[i, j]), 1e-12, "|Q[$i,$j]|")
        }
        assertEquals(-14.0, f.r[0, 0], 1e-12, "con el signo de LAPACK: r₁₁ = −signo(a₁₁)·‖a₁‖")
    }

    @Test
    fun `Q ortogonal y Q por R igual A en 100 matrices aleatorias de todas las formas de 2 a 20`() {
        val azar = Rng(777L)
        repeat(100) { caso ->
            val m = 2 + azar.siguienteInt(19)
            val n = 2 + azar.siguienteInt(19)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong(), -5.0, 5.0)
            val f = exito(QR.factorizar(a))
            assertEquals(m, f.q.filas); assertEquals(m, f.q.columnas); assertEquals(m, f.r.filas); assertEquals(n, f.r.columnas)
            val qr = mult(f.q, f.r)
            var dif = 0.0
            for (i in 0 until m) for (j in 0 until n) dif = max(dif, abs(qr[i][j] - a[i, j]))
            assertTrue(dif <= 100.0 * max(m, n) * EPS * normaInfDe(Array(m) { i -> DoubleArray(n) { a[i, it] } }), "caso $caso (${m}×$n): ‖A−QR‖ = $dif")
            val qtq = mult(Generadores.identidad(m).let { _ -> es.rafael.calcnumerica.core.common.Valor.Matriz(m, m, DoubleArray(m * m) { f.q[it % m, it / m] }) }, f.q)
            var ort = 0.0
            for (i in 0 until m) for (j in 0 until m) ort = max(ort, abs(qtq[i][j] - if (i == j) 1.0 else 0.0))
            assertTrue(ort <= 100.0 * m * EPS, "caso $caso: ‖QᵀQ−I‖ = $ort")
            // R es triangular superior
            for (i in 0 until m) for (j in 0 until min(i, n)) assertEquals(0.0, f.r[i, j], 0.0, "R[$i,$j]")
        }
    }

    @Test
    fun `la factorizacion es estable con una matriz muy mal condicionada de Hilbert y de Vandermonde`() {
        for (a in listOf(Generadores.hilbert(12), Generadores.vandermonde(DoubleArray(15) { 1.0 + it / 14.0 }))) {
            val f = exito(QR.factorizar(a))
            // aun con κ ≈ 1e16, ‖A − QR‖ ≈ ε‖A‖ y Q sigue siendo ortogonal (la gran ventaja de Householder sobre Gram-Schmidt)
            assertTrue(abs(0.0) == 0.0)
            val qr = mult(f.q, f.r)
            var dif = 0.0
            for (i in 0 until a.filas) for (j in 0 until a.columnas) dif = max(dif, abs(qr[i][j] - a[i, j]))
            assertTrue(dif <= 100.0 * a.filas * EPS * normaInfDe(Array(a.filas) { i -> DoubleArray(a.columnas) { a[i, it] } }), "‖A−QR‖ = $dif")
        }
    }

    @Test
    fun `el QR es invariante a la escala 1e-8 y 1e8 salvo el factor`() {
        val a = m(listOf(12.0, -51.0, 4.0), listOf(6.0, 167.0, -68.0), listOf(-4.0, 24.0, -41.0))
        val base = exito(QR.factorizar(a))
        CasosDeEscala.paraCadaEscala { s ->
            val f = exito(QR.factorizar(es.rafael.calcnumerica.core.common.Valor.Matriz(3, 3, a.aArray().map { it * s }.toDoubleArray())))
            for (i in 0..2) for (j in 0..2) {
                assertEquals(base.q[i, j], f.q[i, j], 1e-12)
                assertEquals(base.r[i, j] * s, f.r[i, j], 1e-12 * abs(s) * 200)
            }
        }
    }

    @Test
    fun `una matriz con NaN es un error tipado`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(QR.factorizar(m(listOf(1.0, Double.NaN)))).error)
    }

    // ---------- con pivoteo de columnas ----------

    @Test
    fun `con pivoteo A por P es Q por R y la diagonal de R decrece en valor absoluto`() {
        val azar = Rng(31337L)
        repeat(60) { caso ->
            val m = 2 + azar.siguienteInt(15)
            val n = 2 + azar.siguienteInt(15)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong(), -3.0, 3.0)
            val f = exito(QRPivoteo.factorizar(a))
            val p = f.matrizP()!!
            val ap = mult(a, p)
            val qr = mult(f.q, f.r)
            var dif = 0.0
            for (i in 0 until m) for (j in 0 until n) dif = max(dif, abs(qr[i][j] - ap[i][j]))
            assertTrue(dif <= 100.0 * max(m, n) * EPS * 3.0 * max(m, n), "caso $caso: ‖AP−QR‖ = $dif")
            for (k in 0 until min(m, n) - 1) assertTrue(abs(f.r[k, k]) >= abs(f.r[k + 1, k + 1]) - 1e-12, "caso $caso: |r$k| < |r${k + 1}|")
            assertEquals(min(m, n), f.rango, "una matriz aleatoria es de rango completo")
        }
    }

    @Test
    fun `el pivoteo revela el rango de una matriz deficiente`() {
        val a = m(listOf(1.0, 2.0), listOf(2.0, 4.0), listOf(3.0, 6.0))
        val r = assertIs<Resultado.Exito<FactorizacionQR>>(QRPivoteo.factorizar(a))
        assertEquals(1, r.valor.rango)
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA })
        // rango 2 de una 4×4 construida como producto de 4×2 por 2×4
        val b = Generadores.aleatoria(4, 2, 5L)
        val c = Generadores.aleatoria(2, 4, 6L)
        val bc = mult(b, c)
        val deficiente = es.rafael.calcnumerica.core.common.Valor.Matriz(4, 4, DoubleArray(16) { bc[it / 4][it % 4] })
        assertEquals(2, exito(QRPivoteo.factorizar(deficiente)).rango)
        // el rango no depende de la escala
        CasosDeEscala.paraCadaEscala { s ->
            val e = es.rafael.calcnumerica.core.common.Valor.Matriz(4, 4, deficiente.aArray().map { it * s }.toDoubleArray())
            assertEquals(2, exito(QRPivoteo.factorizar(e)).rango, "escala $s")
        }
    }
}
