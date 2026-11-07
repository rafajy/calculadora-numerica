package es.rafael.calcnumerica.core.sparse

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Generadores
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Matrices dispersas (SPEC §10): COO, tridiagonal, CSR y los generadores; la memoria es proporcional a los no nulos. */
class CsrTest {
    private fun csr(c: Construccion): Csr = assertNotNull(c.csr, c.error?.mensaje)

    @Test
    fun `COO suma los duplicados, ordena las columnas y da el producto de la matriz densa`() {
        val coo = Coo(3, 3, intArrayOf(0, 2, 1, 0, 2, 1), intArrayOf(2, 2, 1, 0, 0, 1), doubleArrayOf(3.0, 5.0, 1.0, 4.0, -1.0, 6.0))
        val a = csr(coo.aCsr())
        assertEquals(5, a.nnz, "(1,2) está repetido y se suma")
        assertEquals(7.0, a[1, 1], 0.0)
        assertEquals(4.0, a[0, 0], 0.0); assertEquals(3.0, a[0, 2], 0.0); assertEquals(-1.0, a[2, 0], 0.0); assertEquals(5.0, a[2, 2], 0.0)
        assertEquals(0.0, a[0, 1], 0.0, "lo que no está guardado es 0")
        val x = doubleArrayOf(1.0, 2.0, 3.0)
        assertEquals(listOf(13.0, 14.0, 14.0), a.multiplicar(x).toList())
        val d = a.aDensa()
        assertEquals(listOf(4.0, 0.0, 3.0, 0.0, 7.0, 0.0, -1.0, 0.0, 5.0), d.aArray().toList())
    }

    @Test
    fun `los indices fuera de rango, los no finitos y las dimensiones malas son errores tipados`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertNotNull(Coo(2, 2, intArrayOf(2), intArrayOf(0), doubleArrayOf(1.0)).aCsr().error))
        assertIs<ErrorNumerico.ParametroInvalido>(assertNotNull(Coo(2, 2, intArrayOf(0), intArrayOf(-1), doubleArrayOf(1.0)).aCsr().error))
        assertIs<ErrorNumerico.ParametroInvalido>(assertNotNull(Coo(2, 2, intArrayOf(0), intArrayOf(0), doubleArrayOf(Double.NaN)).aCsr().error))
        assertIs<ErrorNumerico.ParametroInvalido>(assertNotNull(Coo(0, 2, IntArray(0), IntArray(0), DoubleArray(0)).aCsr().error))
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertNotNull(Coo(2, 2, intArrayOf(0, 1), intArrayOf(0), doubleArrayOf(1.0)).aCsr().error))
    }

    @Test
    fun `una densa aleatoria pasa a CSR y vuelve igual, y el producto y la transpuesta coinciden`() {
        val rng = Rng(5L)
        repeat(20) { k ->
            val n = 3 + rng.siguienteInt(8)
            val m = Generadores.aleatoria(n, n + 1, 90L + k)
            val datos = m.aArray().mapIndexed { i, v -> if (i % 3 == 0) 0.0 else v }.toDoubleArray()
            val densa = Valor.Matriz(n, n + 1, datos)
            val a = Csr.deDensa(densa)
            assertEquals(datos.count { it != 0.0 }, a.nnz)
            assertEquals(datos.toList(), a.aDensa().aArray().toList())
            val x = DoubleArray(n + 1) { rng.siguienteDouble(-1.0, 1.0) }
            val y = a.multiplicar(x)
            for (i in 0 until n) assertEquals((0..n).sumOf { j -> datos[i * (n + 1) + j] * x[j] }, y[i], 1e-13)
            val t = a.transpuesta()
            assertEquals(n + 1, t.filas)
            for (i in 0..n) for (j in 0 until n) assertEquals(a[j, i], t[i, j], 0.0)
        }
    }

    @Test
    fun `diagonal, norma infinito y simetria`() {
        val a = csr(Dispersas.tridiagonal(5, -1.0, 2.0, -1.0))
        assertEquals(List(5) { 2.0 }, a.diagonal().toList())
        assertEquals(4.0, a.normaInf(), 0.0)
        assertTrue(a.esSimetrica(1e-12))
        assertTrue(!csr(Dispersas.convDifusion(5, 0.5)).esSimetrica(1e-12))
    }

    @Test
    fun `los generadores tienen la estructura esperada`() {
        val p1 = csr(Dispersas.poisson1D(6))
        assertEquals(16, p1.nnz, "3n − 2 no nulos")
        val p2 = csr(Dispersas.poisson2D(4))
        assertEquals(16, p2.filas)
        assertEquals(5 * 16 - 4 * 4, p2.nnz, "5 puntos: 5n − 4m no nulos")
        assertEquals(4.0, p2[5, 5], 0.0); assertEquals(-1.0, p2[5, 4], 0.0); assertEquals(-1.0, p2[5, 9], 0.0); assertEquals(0.0, p2[3, 4], 0.0, "no hay acoplo entre el final de una fila y el inicio de la siguiente")
        val t = csr(Dispersas.tridiagonal(doubleArrayOf(1.0, 2.0), doubleArrayOf(5.0, 6.0, 7.0), doubleArrayOf(3.0, 4.0)))
        assertEquals(listOf(5.0, 3.0, 0.0, 1.0, 6.0, 4.0, 0.0, 2.0, 7.0), t.aDensa().aArray().toList())
        assertNotNull(Dispersas.tridiagonal(doubleArrayOf(1.0), doubleArrayOf(5.0, 6.0, 7.0), doubleArrayOf(3.0, 4.0)).error)
    }

    @Test
    fun `la memoria es proporcional a los no nulos y una densa enorme se rechaza antes de reservarla`() {
        val grande = csr(Dispersas.tridiagonal(300_000, -1.0, 2.0, -1.0))
        assertEquals(3L * 300_000 - 2, grande.nnz.toLong())
        assertTrue(grande.celdas() < 3_000_000L, "celdas = ${grande.celdas()} para n = 300 000 (una densa serían 9·10¹⁰)")
        assertFailsWith<InterrupcionCalculo> { grande.aDensa() }
        assertFailsWith<InterrupcionCalculo> { Dispersas.tridiagonal(2_000_000, -1.0, 2.0, -1.0) }
    }

    // ---------- precondicionadores ----------

    @Test
    fun `ILU(0) y IC(0) de una tridiagonal son factorizaciones exactas`() {
        val spd = csr(Dispersas.poisson1D(40))
        val no = csr(Dispersas.convDifusion(40, 0.5))
        val rng = Rng(2L)
        val r = DoubleArray(40) { rng.siguienteDouble(-1.0, 1.0) }
        for ((a, tipo) in listOf(spd to TipoPrecondicionador.IC0, spd to TipoPrecondicionador.ILU0, no to TipoPrecondicionador.ILU0)) {
            val m = assertNotNull(Precondicionadores.construir(tipo, a).precondicionador, "$tipo")
            val z = DoubleArray(40)
            m.aplicar(r, z)
            val az = a.multiplicar(z)
            for (i in 0 until 40) assertEquals(r[i], az[i], 1e-12, "$tipo, componente $i: M⁻¹ = A⁻¹ si la matriz es tridiagonal")
        }
    }

    @Test
    fun `Jacobi divide por la diagonal y una diagonal nula es una ruptura`() {
        val a = csr(Dispersas.tridiagonal(4, -1.0, 4.0, -1.0))
        val z = DoubleArray(4)
        assertNotNull(Precondicionadores.construir(TipoPrecondicionador.JACOBI, a).precondicionador).aplicar(doubleArrayOf(4.0, 8.0, 12.0, 16.0), z)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), z.toList())
        val cero = csr(Coo(2, 2, intArrayOf(0, 1), intArrayOf(1, 0), doubleArrayOf(1.0, 1.0)).aCsr())
        assertIs<ErrorNumerico.RupturaMetodo>(assertNotNull(Precondicionadores.construir(TipoPrecondicionador.JACOBI, cero).error))
        assertIs<ErrorNumerico.RupturaMetodo>(assertNotNull(Precondicionadores.construir(TipoPrecondicionador.ILU0, cero).error))
    }

    @Test
    fun `IC(0) en una matriz que no es simetrica definida positiva es un error NoSPD`() {
        val indefinida = Csr.deDensa(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 2.0, 1.0)))
        assertIs<ErrorNumerico.NoSPD>(assertNotNull(Precondicionadores.construir(TipoPrecondicionador.IC0, indefinida).error))
        assertIs<ErrorNumerico.NoSPD>(assertNotNull(Precondicionadores.construir(TipoPrecondicionador.IC0, csr(Dispersas.convDifusion(5, 0.5))).error))
        assertNull(Precondicionadores.construir(TipoPrecondicionador.NINGUNO, indefinida).error)
    }
}
