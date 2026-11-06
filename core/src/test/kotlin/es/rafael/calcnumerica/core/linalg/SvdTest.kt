package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal fun deArray(f: Array<DoubleArray>): Valor.Matriz = Valor.Matriz(f.size, f[0].size, f.flatMap { it.toList() }.toDoubleArray())

internal fun transpuesta(m: Valor.Matriz): Valor.Matriz = Valor.Matriz(m.columnas, m.filas, DoubleArray(m.filas * m.columnas) { m[it % m.filas, it / m.filas] })

/** SVD de Jacobi unilateral: valores singulares de mpmath, reconstrucción y ortogonalidad en todas las formas, deficientes y escalas. */
class SvdTest {
    private fun svd(a: Valor.Matriz): FactorizacionSVD = (assertIs<Resultado.Exito<FactorizacionSVD>>(SVD.factorizar(a), SVD.factorizar(a).toString())).valor

    private fun reconstruccion(a: Valor.Matriz, f: FactorizacionSVD): Double {
        val k = f.k
        var dif = 0.0
        for (i in 0 until a.filas) for (j in 0 until a.columnas) {
            var t = 0.0
            for (l in 0 until k) t += f.u[i, l] * f.s[l] * f.v[j, l]
            dif = max(dif, abs(t - a[i, j]))
        }
        return dif
    }

    private fun ortogonalidad(x: Valor.Matriz): Double {
        val g = mult(transpuesta(x), x)
        var d = 0.0
        for (i in g.indices) for (j in g.indices) d = max(d, abs(g[i][j] - if (i == j) 1.0 else 0.0))
        return d
    }

    private fun normaInfA(a: Valor.Matriz) = (0 until a.filas).maxOf { i -> (0 until a.columnas).sumOf { j -> abs(a[i, j]) } }

    @Test
    fun `los valores singulares coinciden con los de mpmath en Hilbert, una 5 por 3, una deficiente y una escalada`() {
        for ((nombre, esperados) in ReferenciasMatrices.SINGULARES) {
            val a = deArray(ReferenciasMatrices.ENTRADAS_SINGULARES.getValue(nombre))
            val f = svd(a)
            assertEquals(esperados.size, f.k, nombre)
            for (i in esperados.indices) {
                val s = f.s[i]
                // precisión absoluta ε·σ₁ en todos y relativa de 1e-9 en los que no son «ruido» frente a σ₁
                assertEquals(esperados[i], s, 1e-15 * esperados[0] + 1e-9 * esperados[i], "$nombre σ${i + 1}")
            }
        }
    }

    @Test
    fun `no pasa por A traspuesta A y por eso recupera un valor singular pequeno que ese camino pierde`() {
        // A = R(θ)·diag(1, 1e-10)·R(φ): κ = 1e10. AᵀA tendría λ_mín = 1e-20, por debajo del redondeo (1e-16): σ_mín saldría ≈ 1e-8.
        val t = 0.7
        val p = 1.9
        val r1 = arrayOf(doubleArrayOf(cos(t), -sin(t)), doubleArrayOf(sin(t), cos(t)))
        val r2 = arrayOf(doubleArrayOf(cos(p), -sin(p)), doubleArrayOf(sin(p), cos(p)))
        val d = arrayOf(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1e-10))
        val a = deArray(mult(deArray(mult(deArray(r1), deArray(d))), deArray(r2)))
        val f = svd(a)
        assertEquals(1.0, f.s[0], 1e-15)
        assertEquals(1e-10, f.s[1], 1e-14, "σ_mín = ${f.s[1]}")
    }

    @Test
    fun `U por S por V traspuesta es A y U y V son ortonormales en 100 matrices altas anchas y cuadradas de 2 a 20`() {
        val azar = Rng(8080L)
        repeat(100) { caso ->
            val m = 2 + azar.siguienteInt(19)
            val n = 2 + azar.siguienteInt(19)
            val a = Generadores.aleatoria(m, n, azar.siguienteLong(), -4.0, 4.0)
            val f = svd(a)
            assertEquals(min(m, n), f.k)
            assertEquals(m, f.u.filas); assertEquals(f.k, f.u.columnas); assertEquals(n, f.v.filas); assertEquals(f.k, f.v.columnas)
            val tol = 100.0 * max(m, n) * EPS
            assertTrue(reconstruccion(a, f) <= tol * normaInfA(a), "caso $caso (${m}×$n): ‖A−UΣVᵀ‖ = ${reconstruccion(a, f)}")
            assertTrue(ortogonalidad(f.u) <= tol, "caso $caso: ‖UᵀU−I‖ = ${ortogonalidad(f.u)}")
            assertTrue(ortogonalidad(f.v) <= tol, "caso $caso: ‖VᵀV−I‖ = ${ortogonalidad(f.v)}")
            for (i in 0 until f.k) assertTrue(f.s[i] >= 0.0)
            for (i in 0 until f.k - 1) assertTrue(f.s[i] >= f.s[i + 1], "caso $caso: σ no decrece en $i")
        }
    }

    @Test
    fun `las matrices muy altas y muy anchas funcionan y la deficiente de rango completa U y V`() {
        for ((m, n) in listOf(200 to 5, 5 to 200, 1 to 6, 6 to 1, 1 to 1)) {
            val a = Generadores.aleatoria(m, n, 99L + m * 7 + n)
            val f = svd(a)
            assertTrue(reconstruccion(a, f) <= 100.0 * max(m, n) * EPS * normaInfA(a), "${m}×$n")
            assertTrue(ortogonalidad(f.u) <= 100.0 * max(m, n) * EPS && ortogonalidad(f.v) <= 100.0 * max(m, n) * EPS, "${m}×$n")
        }
        // rango 2 de una 6×5: el producto de una 6×2 por una 2×5
        val b = mult(Generadores.aleatoria(6, 2, 1L), Generadores.aleatoria(2, 5, 2L))
        val def = deArray(b)
        val f = svd(def)
        assertTrue(f.s[2] <= 1e-14 * f.s[0], "σ₃ = ${f.s[2]}")
        assertTrue(ortogonalidad(f.u) <= 1e-13 && ortogonalidad(f.v) <= 1e-13, "U y V completadas: ${ortogonalidad(f.u)}, ${ortogonalidad(f.v)}")
        assertTrue(reconstruccion(def, f) <= 1e-13 * normaInfA(def))
        // la matriz nula: σ = 0 y bases ortonormales igualmente
        val cero = Valor.Matriz(3, 3, DoubleArray(9))
        val z = svd(cero)
        assertTrue(z.s.aArray().all { it == 0.0 })
        assertTrue(ortogonalidad(z.u) <= 1e-15 && ortogonalidad(z.v) <= 1e-15)
    }

    @Test
    fun `los valores singulares escalan con la matriz a 1e-8 y 1e8`() {
        val a = Generadores.aleatoria(6, 4, 31L)
        val base = svd(a).s
        CasosDeEscala.paraCadaEscala { s ->
            val f = svd(Valor.Matriz(6, 4, a.aArray().map { it * s }.toDoubleArray()))
            for (i in 0 until 4) assertEquals(base[i] * s, f.s[i], 1e-13 * base[0] * s)
        }
    }

    @Test
    fun `una matriz con NaN es un error tipado y la comprobacion posterior pasa`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(SVD.factorizar(m(listOf(1.0, Double.NaN)))).error)
        val r = assertIs<Resultado.Exito<FactorizacionSVD>>(SVD.factorizar(Generadores.hilbert(6)))
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.iteraciones in 1..30, "barridos: ${r.iteraciones}")
    }

    @Test
    fun `solo los valores singulares y la norma 2 son sigma uno`() {
        val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))
        val s = (assertIs<Resultado.Exito<Valor.Vector>>(SVD.valoresSingulares(a))).valor
        assertEquals(5.464985704219043, s[0], 1e-14); assertEquals(0.3659661906262578, s[1], 1e-14)
        assertEquals(5.464985704219043, ((Operaciones.norma(a, TipoNorma.DOS) as Resultado.Exito).valor.valor as Valor.Escalar).valor, 1e-14)
    }
}
