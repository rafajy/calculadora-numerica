package es.rafael.calcnumerica.core.sparse

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.SeleccionAutovalores
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 23A (T3): Lanczos con desplazamiento-inversión para K x = λ M x dispersas (CSR). Los valores más cercanos a σ, con vectores M-ortonormales, residuo
 * verdadero y la GARANTÍA del recuento de Sturm (la inercia de K − σM): un valor doble no se pierde.
 */
class LanczosTest {
    private fun csr(c: Construccion): Csr = assertNotNull(c.csr, c.error?.mensaje)
    /** 2 − 2cos(kπ/(n + 1)) escrito como 4·sin²(kπ/(2(n + 1))): sin la cancelación de la resta cuando k/n es pequeño. */
    private fun lambdaToeplitz(k: Int, n: Int) = 4.0 * Math.sin(k * PI / (2.0 * (n + 1))).let { it * it }

    private fun ortogonalidad(v: es.rafael.calcnumerica.core.common.Valor.Matriz, m: Csr?): Double {
        val cols = (0 until v.columnas).map { j -> DoubleArray(v.filas) { v[it, j] } }
        var peor = 0.0
        for (i in cols.indices) {
            val mi = m?.multiplicar(cols[i]) ?: cols[i]
            for (j in cols.indices) peor = max(peor, abs(cols[j].indices.sumOf { cols[j][it] * mi[it] } - if (i == j) 1.0 else 0.0))
        }
        return peor
    }

    @Test
    fun `Toeplitz 2 menos 1 con M igual a I - los 5 menores y los 4 mas cercanos a 1`() {
        val n = 500
        val k = csr(Dispersas.poisson1D(n))
        val r = Lanczos.resolver(k, null, SeleccionAutovalores.Menores(5))
        val e = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.linalg.AutoparesGeneralizados>>(r, r.toString())
        assertEquals(MetodoId.SPARSE_EIGS, e.metodo)
        for (j in 1..5) assertEquals(lambdaToeplitz(j, n), e.valor.valores[j - 1], 1e-12)
        assertTrue(e.valor.residuos.all { it < 1e-10 }, e.valor.residuos.toList().toString())
        assertTrue(ortogonalidad(e.valor.vectores, null) < 1e-10)
        val c = (Lanczos.resolver(k, null, SeleccionAutovalores.CercaDe(1.0, 4)) as Resultado.Exito).valor
        val cerca = (1..n).map { lambdaToeplitz(it, n) }.sortedBy { abs(it - 1.0) }.take(4).sorted()
        for (i in 0 until 4) assertEquals(cerca[i], c.valores[i], 1e-12)
        // σ = 1 es EXACTAMENTE un valor propio (k = 167: 167π/501 = π/3): K − σM es singular y se desplaza un poco sin perderlo
        assertTrue(c.valores.aArray().any { abs(it - 1.0) < 1e-12 })
        // el recuento de Sturm de σ = 0,9: cuántos hay por debajo
        val c9 = (Lanczos.resolver(k, null, SeleccionAutovalores.CercaDe(0.9, 3)) as Resultado.Exito).valor
        assertEquals((1..n).count { lambdaToeplitz(it, n) < 0.9 }, c9.recuento!!.porDebajo)
    }

    @Test
    fun `Poisson 2D con valores dobles - el recuento de Sturm no deja perder ninguno`() {
        val m = 20
        val k = csr(Dispersas.poisson2D(m))
        val todos = ArrayList<Double>()
        for (i in 1..m) for (j in 1..m) todos.add(4 - 2 * cos(i * PI / (m + 1)) - 2 * cos(j * PI / (m + 1)))
        todos.sort()
        val r = (Lanczos.resolver(k, null, SeleccionAutovalores.Menores(6)) as Resultado.Exito).valor
        // (1,1), (1,2)×2, (2,2), (1,3)×2
        for (i in 0 until 6) assertEquals(todos[i], r.valores[i], 1e-11, "λ${i + 1}: ${r.valores.aArray().toList()}")
        assertTrue(ortogonalidad(r.vectores, null) < 1e-9)
    }

    @Test
    fun `generalizado con la masa consistente de elementos finitos`() {
        val nEl = 200
        val h = 1.0 / nEl
        val n = nEl - 1
        val k = csr(Dispersas.tridiagonal(n, -1.0 / h, 2.0 / h, -1.0 / h))
        val m = csr(Dispersas.tridiagonal(n, h / 6, 4 * h / 6, h / 6))
        val r = (Lanczos.resolver(k, m, SeleccionAutovalores.Menores(6)) as Resultado.Exito).valor
        for (j in 1..6) {
            val th = j * PI * h
            val esperado = 6.0 / (h * h) * (2 * Math.sin(th / 2) * Math.sin(th / 2)) / (2 + cos(th))
            assertEquals(esperado, r.valores[j - 1], 1e-11 * esperado)
        }
        assertTrue(ortogonalidad(r.vectores, m) < 1e-10)
    }

    @Test
    fun `escala de K y de M y el tamano grande`() {
        val n = 300
        CasosDeEscala.paraCadaEscala { s ->
            val k = csr(Dispersas.tridiagonal(n, -s, 2 * s, -s))
            val m = csr(Dispersas.tridiagonal(n, 0.0, 1.0 / s, 0.0))
            val r = (Lanczos.resolver(k, m, SeleccionAutovalores.Menores(3)) as Resultado.Exito).valor
            for (j in 1..3) assertEquals(lambdaToeplitz(j, n) * s * s, r.valores[j - 1], 1e-11 * s * s)
        }
        // n = 20 000: los 3 menores en poco tiempo (la factorización en banda es O(n))
        val grande = csr(Dispersas.poisson1D(20000))
        val r = (Lanczos.resolver(grande, null, SeleccionAutovalores.Menores(3)) as Resultado.Exito).valor
        for (j in 1..3) assertEquals(lambdaToeplitz(j, 20000), r.valores[j - 1], 1e-9 * lambdaToeplitz(j, 20000))
    }

    @Test
    fun `entradas no validas son errores tipados`() {
        val k = csr(Dispersas.poisson1D(10))
        val noSim = csr(Dispersas.convDifusion(10, 0.3))
        assertIs<ErrorNumerico.ProblemaIncompatible>((Lanczos.resolver(noSim, null, SeleccionAutovalores.Menores(2)) as Resultado.Fallo).error)
        val mMala = csr(Dispersas.tridiagonal(10, 0.0, -1.0, 0.0))
        assertIs<ErrorNumerico.NoSPD>((Lanczos.resolver(k, mMala, SeleccionAutovalores.Menores(2)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Lanczos.resolver(k, null, SeleccionAutovalores.Menores(11)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Lanczos.resolver(k, null, SeleccionAutovalores.Todos) as Resultado.Fallo).error)
    }
}
