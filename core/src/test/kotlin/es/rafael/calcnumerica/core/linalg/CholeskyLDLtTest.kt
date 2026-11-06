package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CholeskyLDLtTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): V = assertIs<Resultado.Exito<V>>(r, r.toString()).valor

    @Test
    fun `Cholesky de 4 2 2 3 es 2 0 1 raiz de 2`() {
        val l = exito(Cholesky.factorizar(m(listOf(4.0, 2.0), listOf(2.0, 3.0)))).l
        assertEquals(2.0, l[0, 0], 0.0); assertEquals(0.0, l[0, 1], 0.0)
        assertEquals(1.0, l[1, 0], 0.0); assertEquals(sqrt(2.0), l[1, 1], 1e-15)
    }

    @Test
    fun `el ejemplo clasico de Cholesky de orden 3 es exacto`() {
        // Wikipedia: [[25,15,-5],[15,18,0],[-5,0,11]] = L·Lᵀ con L = [[5,0,0],[3,3,0],[-1,1,3]]
        val l = exito(Cholesky.factorizar(m(listOf(25.0, 15.0, -5.0), listOf(15.0, 18.0, 0.0), listOf(-5.0, 0.0, 11.0)))).l
        val esperado = listOf(listOf(5.0, 0.0, 0.0), listOf(3.0, 3.0, 0.0), listOf(-1.0, 1.0, 3.0))
        for (i in 0..2) for (j in 0..2) assertEquals(esperado[i][j], l[i, j], 1e-14)
    }

    @Test
    fun `una matriz que no es definida positiva da NoSPD con su motivo`() {
        // indefinida (valores propios 3 y −1), semidefinida singular y no simétrica
        val e1 = assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(Cholesky.factorizar(m(listOf(1.0, 2.0), listOf(2.0, 1.0)))).error)
        assertTrue("definida positiva" in e1.mensaje, e1.mensaje)
        assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(Cholesky.factorizar(m(listOf(1.0, 1.0), listOf(1.0, 1.0)))).error)
        val e3 = assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(Cholesky.factorizar(m(listOf(1.0, 2.0), listOf(3.0, 4.0)))).error)
        assertTrue("simétrica" in e3.mensaje, e3.mensaje)
        // negativa definida: tampoco
        assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(Cholesky.factorizar(m(listOf(-1.0, 0.0), listOf(0.0, -1.0)))).error)
    }

    @Test
    fun `A igual L por L traspuesta en 100 matrices simetricas definidas positivas y vale a cualquier escala`() {
        val azar = Rng(4242L)
        repeat(100) { caso ->
            val n = 2 + azar.siguienteInt(19)
            val a = Generadores.spd(n, azar.siguienteLong())
            val l = exito(Cholesky.factorizar(a)).l
            val llt = mult(l, es.rafael.calcnumerica.core.common.Valor.Matriz(n, n, DoubleArray(n * n) { l[it % n, it / n] }))
            var dif = 0.0
            for (i in 0 until n) for (j in 0 until n) dif = max(dif, abs(llt[i][j] - a[i, j]))
            assertTrue(dif <= 100.0 * n * EPS * normaInfDe(llt), "caso $caso (n=$n): ‖A−LLᵀ‖ = $dif")
            for (i in 0 until n) for (j in i + 1 until n) assertEquals(0.0, l[i, j], 0.0)
            for (i in 0 until n) assertTrue(l[i, i] > 0.0)
        }
        CasosDeEscala.paraCadaEscala { s ->
            val a = Generadores.spd(6, 9L)
            val l = exito(Cholesky.factorizar(es.rafael.calcnumerica.core.common.Valor.Matriz(6, 6, a.aArray().map { it * s }.toDoubleArray()))).l
            val base = exito(Cholesky.factorizar(a)).l
            for (i in 0 until 6) for (j in 0 until 6) assertEquals(base[i, j] * sqrt(s), l[i, j], 1e-12 * sqrt(s) * 3)
        }
    }

    @Test
    fun `Hilbert de orden 8 es definida positiva y Cholesky la factoriza con residuo pequeno`() {
        val r = assertIs<Resultado.Exito<FactorizacionCholesky>>(Cholesky.factorizar(Generadores.hilbert(8)))
        assertTrue(r.comprobacion!!.superada)
    }

    // ---------- LDLt ----------

    @Test
    fun `LDLt de 4 2 2 3 es L con 0,5 y D igual 4 2`() {
        val f = exito(LDLt.factorizar(m(listOf(4.0, 2.0), listOf(2.0, 3.0))))
        assertEquals(1.0, f.l[0, 0], 0.0); assertEquals(0.5, f.l[1, 0], 0.0); assertEquals(1.0, f.l[1, 1], 0.0)
        assertEquals(listOf(4.0, 2.0), listOf(f.d[0], f.d[1]))
    }

    @Test
    fun `LDLt admite una simetrica indefinida y lo avisa`() {
        val r = assertIs<Resultado.Exito<FactorizacionLDLt>>(LDLt.factorizar(m(listOf(1.0, 2.0), listOf(2.0, 1.0))))
        assertEquals(1.0, r.valor.d[0], 0.0); assertEquals(-3.0, r.valor.d[1], 1e-15)
        assertTrue(r.avisos.any { "indefinida" in it.mensaje })
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `sin pivoteo LDLt se rompe con un pivote cero aunque la matriz sea no singular`() {
        val e = assertIs<ErrorNumerico.RupturaMetodo>(assertIs<Resultado.Fallo>(LDLt.factorizar(m(listOf(0.0, 1.0), listOf(1.0, 0.0)))).error)
        assertTrue("pivote" in e.mensaje)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(LDLt.factorizar(m(listOf(1.0, 2.0), listOf(3.0, 4.0)))).error)
    }

    @Test
    fun `A igual L D L traspuesta en 60 simetricas aleatorias bien condicionadas`() {
        val azar = Rng(2718L)
        repeat(60) { caso ->
            val n = 2 + azar.siguienteInt(12)
            // simétrica dominante en la diagonal (con signos mezclados): LDLᵀ sin pivoteo es estable
            val b = Generadores.aleatoria(n, n, azar.siguienteLong(), -1.0, 1.0)
            val a = es.rafael.calcnumerica.core.common.Valor.Matriz(
                n, n,
                DoubleArray(n * n) { k ->
                    val i = k / n; val j = k % n
                    if (i == j) (if ((i + caso) % 3 == 0) -1 else 1) * (n + 2.0 + abs(b[i, i])) else 0.5 * (b[i, j] + b[j, i])
                },
            )
            val f = exito(LDLt.factorizar(a))
            val ld = es.rafael.calcnumerica.core.common.Valor.Matriz(n, n, DoubleArray(n * n) { f.l[it / n, it % n] * f.d[it % n] })
            val lt = es.rafael.calcnumerica.core.common.Valor.Matriz(n, n, DoubleArray(n * n) { f.l[it % n, it / n] })
            val prod = mult(ld, lt)
            var dif = 0.0
            for (i in 0 until n) for (j in 0 until n) dif = max(dif, abs(prod[i][j] - a[i, j]))
            assertTrue(dif <= 1000.0 * n * EPS * normaInfDe(prod), "caso $caso (n=$n): ‖A−LDLᵀ‖ = $dif")
        }
    }
}
