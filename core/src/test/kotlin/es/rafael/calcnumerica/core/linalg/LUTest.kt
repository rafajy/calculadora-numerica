package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal fun matriz(vararg filas: DoubleArray): Valor.Matriz = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())

internal fun m(vararg filas: List<Double>): Valor.Matriz = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it }.toDoubleArray())

/** Producto de matrices con bucles simples, independiente de la implementación bajo prueba. */
internal fun mult(a: Valor.Matriz, b: Valor.Matriz): Array<DoubleArray> = Array(a.filas) { i -> DoubleArray(b.columnas) { j -> (0 until a.columnas).sumOf { k -> a[i, k] * b[k, j] } } }

internal fun normaInfDe(x: Array<DoubleArray>) = x.maxOf { fila -> fila.sumOf { abs(it) } }

class LUTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): Resultado.Exito<V> = assertIs<Resultado.Exito<V>>(r, r.toString())

    private val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))

    @Test
    fun `el determinante de 1 2 3 4 es exactamente menos 2`() {
        val r = exito(LU.determinante(a))
        assertEquals(-2.0, r.valor.valor, 0.0)
        assertTrue(r.valor.exacto, "salió de aritmética entera (Bareiss), no de la eliminación gaussiana (que da −2,0000000000000004)")
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `la inversa de 1 2 3 4 es menos 2 1 1,5 menos 0,5`() {
        val inv = exito(LU.inversa(a)).valor.inversa
        val esperado = listOf(listOf(-2.0, 1.0), listOf(1.5, -0.5))
        for (i in 0..1) for (j in 0..1) assertEquals(esperado[i][j], inv[i, j], 1e-14)
        assertEquals(21.0, exito(LU.inversa(a)).valor.condicion1, 1e-12, "κ₁ = ‖A‖₁‖A⁻¹‖₁ = 6·3,5")
    }

    @Test
    fun `una matriz singular da MatrizSingular al invertir y determinante 0`() {
        val s = m(listOf(1.0, 2.0), listOf(2.0, 4.0))
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(LU.inversa(s)).error)
        assertEquals(0.0, exito(LU.determinante(s)).valor.valor, 0.0)
        val c = m(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0), listOf(7.0, 8.0, 9.0))
        assertEquals(0.0, exito(LU.determinante(c)).valor.valor, 0.0, "singular de enteros: Bareiss da 0 exacto (la eliminación daría ≈ 6e-16)")
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(LU.inversa(c)).error)
        val f = exito(LU.factorizar(c))
        assertTrue(f.valor.singular)
        assertTrue(f.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA })
    }

    @Test
    fun `la singularidad es relativa a la escala y no cambia con 1e-8 ni 1e8`() {
        CasosDeEscala.paraCadaEscala { s ->
            val sing = m(listOf(s, 2 * s), listOf(2 * s, 4 * s))
            assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(LU.inversa(sing)).error)
            // numéricamente singular (no exacta): la segunda fila es 3× la primera con un ruido de 1e-17
            val casi = m(listOf(1.0 * s, 1.0 / 3.0 * s), listOf(3.0 * s, 1.0 * s))
            assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(LU.inversa(casi)).error)
            val buena = m(listOf(1.0 * s, 2.0 * s), listOf(3.0 * s, 4.0 * s))
            val inv = exito(LU.inversa(buena)).valor.inversa
            assertEquals(-2.0 / s, inv[0, 0], 1e-12 * abs(2.0 / s))
            assertEquals(-0.5 / s, inv[1, 1], 1e-12 * abs(0.5 / s))
            assertEquals(s * s * -2.0, exito(LU.determinante(buena)).valor.valor, 1e-12 * s * s * 2.0)
        }
    }

    @Test
    fun `el determinante de Hilbert de orden 5 es 1 entre 266716800000`() {
        val d = exito(LU.determinante(Generadores.hilbert(5))).valor
        assertEquals(1.0 / 266716800000.0, d.valor, 1e-9 * d.valor)
        assertTrue(!d.exacto)
    }

    @Test
    fun `P por A es L por U en 100 matrices aleatorias de 2 a 20 y A por su inversa es la identidad`() {
        val azar = Rng(20261106L)
        repeat(100) { caso ->
            val n = 2 + azar.siguienteInt(19)
            val a = Generadores.aleatoria(n, n, azar.siguienteLong(), -10.0, 10.0)
            val f = exito(LU.factorizar(a)).valor
            val pa = Array(n) { i -> DoubleArray(n) { j -> a[f.permutacion[i], j] } }
            val lu = mult(f.l, f.u)
            var dif = 0.0
            for (i in 0 until n) for (j in 0 until n) dif = max(dif, abs(pa[i][j] - lu[i][j]))
            assertTrue(dif <= 100.0 * n * EPS * normaInfDe(pa), "caso $caso (n=$n): ‖PA−LU‖ = $dif")
            // L es triangular inferior con diagonal 1 y U triangular superior; los multiplicadores caben en [−1, 1] (pivoteo parcial)
            for (i in 0 until n) for (j in 0 until n) {
                if (j > i) assertEquals(0.0, f.l[i, j]); if (j < i) assertEquals(0.0, f.u[i, j])
                if (i == j) assertEquals(1.0, f.l[i, i])
                if (j < i) assertTrue(abs(f.l[i, j]) <= 1.0 + 1e-15)
            }
            val inv = exito(LU.inversa(a)).valor
            val prod = mult(a, inv.inversa)
            var res = 0.0
            for (i in 0 until n) for (j in 0 until n) res = max(res, abs(prod[i][j] - if (i == j) 1.0 else 0.0))
            assertTrue(res <= 50.0 * n * EPS * inv.condicion1, "caso $caso (n=$n, κ₁=${inv.condicion1}): ‖A·A⁻¹−I‖ = $res")
        }
    }

    @Test
    fun `resolver da la solucion de A x igual b`() {
        val f = exito(LU.factorizar(m(listOf(2.0, 1.0, -1.0), listOf(-3.0, -1.0, 2.0), listOf(-2.0, 1.0, 2.0)))).valor
        val x = LU.resolver(f, doubleArrayOf(8.0, -11.0, -3.0))
        assertEquals(listOf(2.0, 3.0, -1.0), x.map { Math.round(it * 1e12) / 1e12 })
    }

    @Test
    fun `la matriz del determinante por Bareiss con pivote cero y signo de la permutacion`() {
        // pivote cero en la diagonal: hay que intercambiar filas (signo −)
        val p = m(listOf(0.0, 1.0), listOf(1.0, 0.0))
        assertEquals(-1.0, exito(LU.determinante(p)).valor.valor, 0.0)
        val g = m(listOf(0.0, 2.0, 1.0), listOf(1.0, 0.0, 3.0), listOf(4.0, 1.0, 0.0))
        // det = 0·(0−3) − 2·(0−12) + 1·(1−0) = 25
        assertEquals(25.0, exito(LU.determinante(g)).valor.valor, 0.0)
    }

    @Test
    fun `el determinante no entero va por LU con su comprobacion y un determinante enorme no desborda a medias`() {
        val b = m(listOf(2.5, 1.0), listOf(1.0, 4.0))
        val r = exito(LU.determinante(b))
        assertEquals(9.0, r.valor.valor, 1e-14); assertTrue(!r.valor.exacto)
        // diag(1e200, 1e200, 1e-300): el producto 1e100 no pasa por un desbordamiento intermedio
        val d = Generadores.diagonal(doubleArrayOf(1e200, 1e200, 1e-300))
        assertEquals(1e100, exito(LU.determinante(d)).valor.valor, 1e100 * 1e-14)
        // diag(1e200, 1e200): 1e400 desborda de verdad: error tipado, no un infinito
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(LU.determinante(Generadores.diagonal(doubleArrayOf(1e200, 1e200)))).error)
    }

    @Test
    fun `una matriz no cuadrada o con NaN es un error tipado y una mal condicionada avisa`() {
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(LU.factorizar(m(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0)))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(LU.determinante(m(listOf(1.0, Double.NaN), listOf(0.0, 1.0)))).error)
        val h = exito(LU.inversa(Generadores.hilbert(10)))
        assertTrue(h.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA }, "κ₁(H₁₀) ≈ 3,5e13")
    }
}
