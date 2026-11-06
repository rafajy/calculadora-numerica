package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GeneradoresTest {
    @Test
    fun `identidad diagonal y tridiagonal`() {
        val i = Generadores.identidad(3)
        for (r in 0 until 3) for (c in 0 until 3) assertEquals(if (r == c) 1.0 else 0.0, i[r, c])
        val d = Generadores.diagonal(doubleArrayOf(2.0, -1.0, 5.0))
        assertEquals(-1.0, d[1, 1]); assertEquals(0.0, d[0, 2])
        val t = Generadores.tridiagonal(4, -1.0, 2.0, -1.0)
        assertEquals(listOf(2.0, -1.0, 0.0, 0.0), (0 until 4).map { t[0, it] })
        assertEquals(listOf(-1.0, 2.0, -1.0, 0.0), (0 until 4).map { t[1, it] })
        assertEquals(listOf(0.0, 0.0, -1.0, 2.0), (0 until 4).map { t[3, it] })
        val g = Generadores.tridiagonal(doubleArrayOf(1.0, 2.0), doubleArrayOf(5.0, 6.0, 7.0), doubleArrayOf(3.0, 4.0))
        assertEquals(1.0, g[1, 0]); assertEquals(2.0, g[2, 1]); assertEquals(3.0, g[0, 1]); assertEquals(4.0, g[1, 2])
    }

    @Test
    fun `Hilbert y Vandermonde`() {
        val h = Generadores.hilbert(4)
        assertEquals(1.0, h[0, 0]); assertEquals(1.0 / 7.0, h[3, 3], 0.0); assertEquals(h[1, 2], h[2, 1], 0.0)
        val v = Generadores.vandermonde(doubleArrayOf(1.0, 2.0, 3.0))
        assertEquals(listOf(1.0, 1.0, 1.0), (0 until 3).map { v[0, it] })
        assertEquals(listOf(1.0, 2.0, 4.0), (0 until 3).map { v[1, it] })
        assertEquals(listOf(1.0, 3.0, 9.0), (0 until 3).map { v[2, it] })
        val alta = Generadores.vandermonde(doubleArrayOf(1.0, 2.0, 3.0, 4.0), columnas = 2)
        assertEquals(4, alta.filas); assertEquals(2, alta.columnas); assertEquals(4.0, alta[3, 1])
    }

    @Test
    fun `la aleatoria con semilla es reproducible y esta en su rango`() {
        val a = Generadores.aleatoria(5, 4, 99L)
        val b = Generadores.aleatoria(5, 4, 99L)
        assertEquals(a, b)
        assertTrue(a != Generadores.aleatoria(5, 4, 100L))
        assertTrue(a.aArray().all { it >= -1.0 && it < 1.0 })
        val c = Generadores.aleatoria(3, 3, 1L, 10.0, 20.0)
        assertTrue(c.aArray().all { it >= 10.0 && it < 20.0 })
        // los valores de la secuencia son los de SplitMix64, iguales en la JVM y en ART
        assertEquals(Generadores.aleatoria(1, 1, 0L, 0.0, 1.0)[0, 0], (-0x1DDF57C684E23251L ushr 11) * (1.0 / (1L shl 53)), 0.0)
    }

    @Test
    fun `la simetrica definida positiva es simetrica exacta y admite Cholesky`() {
        for (n in listOf(1, 2, 5, 20, 60)) {
            val a = Generadores.spd(n, 2026L + n)
            for (i in 0 until n) for (j in 0 until n) assertEquals(a[i, j], a[j, i], 0.0)
            assertIs<Resultado.Exito<*>>(Cholesky.factorizar(a), "n=$n")
        }
    }

    @Test
    fun `dimensiones fuera de rango lanzan un error de programacion con mensaje`() {
        assertFailsWith<IllegalArgumentException> { Generadores.identidad(0) }
        assertFailsWith<IllegalArgumentException> { Generadores.hilbert(Generadores.MAX_LADO + 1) }
        assertFailsWith<IllegalArgumentException> { Generadores.tridiagonal(doubleArrayOf(1.0), doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(1.0, 1.0)) }
        assertFailsWith<IllegalArgumentException> { Generadores.aleatoria(2, 2, 1L, 5.0, 1.0) }
        assertEquals(Valor.Matriz(1, 1, doubleArrayOf(1.0)), Generadores.identidad(1))
    }
}
