package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 23A (T3): el autoproblema generalizado K x = λ M x, denso (Cholesky + Jacobi) y tridiagonal (bisección de Sturm + iteración inversa). Validación
 * del fichero: Toeplitz (2, −1) con λₖ = 2 − 2cos(kπ/(n + 1)); −y″ = λy Dirichlet en [0, 1] → n²π² con orden 2; ortogonalidad xᵢᵀMxⱼ ≈ δᵢⱼ; escala 1e-8
 * y 1e8 en K y en M. Más: el par denso de mpmath, los elementos finitos lineales (M tridiagonal) con su fórmula cerrada y el recuento de Sturm.
 */
class GeneralizadoTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): V = assertIs<Resultado.Exito<V>>(r, r.toString()).valor
    private fun matriz(a: Array<DoubleArray>) = Valor.Matriz(a.size, a[0].size, DoubleArray(a.size * a[0].size) { a[it / a[0].size][it % a[0].size] })
    private fun toeplitz(n: Int) = Valor.Matriz(n, n, DoubleArray(n * n) { val i = it / n; val j = it % n; if (i == j) 2.0 else if (abs(i - j) == 1) -1.0 else 0.0 })
    /** 2 − 2cos(kπ/(n + 1)) escrito como 4·sin²(kπ/(2(n + 1))): sin la cancelación de la resta cuando k/n es pequeño. */
    private fun lambdaToeplitz(k: Int, n: Int) = 4.0 * Math.sin(k * PI / (2.0 * (n + 1))).let { it * it }

    /** max |xᵢᵀ M xⱼ − δᵢⱼ| con M dada por su producto. */
    private fun ortogonalidad(v: Valor.Matriz, mPor: (DoubleArray) -> DoubleArray): Double {
        val cols = (0 until v.columnas).map { j -> DoubleArray(v.filas) { v[it, j] } }
        var peor = 0.0
        for (i in cols.indices) {
            val mi = mPor(cols[i])
            for (j in cols.indices) {
                val p = cols[j].indices.sumOf { cols[j][it] * mi[it] }
                peor = max(peor, abs(p - if (i == j) 1.0 else 0.0))
            }
        }
        return peor
    }

    @Test
    fun `Toeplitz 2 menos 1 - los tres caminos dan 2 menos 2 cos de k pi entre n mas 1`() {
        val n = 40
        val d = exito(Generalizado.denso(toeplitz(n), null))
        assertEquals(n, d.valores.tamano)
        for (k in 1..n) assertEquals(lambdaToeplitz(k, n), d.valores[k - 1], 1e-13)
        val t = exito(Generalizado.tridiagonal(DoubleArray(n) { 2.0 }, DoubleArray(n - 1) { -1.0 }, DoubleArray(n) { 1.0 }, null))
        for (k in 1..n) assertEquals(lambdaToeplitz(k, n), t.valores[k - 1], 1e-13)
        assertTrue(ortogonalidad(t.vectores) { it } < 1e-12, "vectores ortonormales")
        assertTrue(t.residuos.all { it < 1e-13 }, t.residuos.toList().toString())
        // solo los 5 menores
        val m5 = exito(Generalizado.tridiagonal(DoubleArray(n) { 2.0 }, DoubleArray(n - 1) { -1.0 }, DoubleArray(n) { 1.0 }, null, SeleccionAutovalores.Menores(5)))
        assertEquals(5, m5.valores.tamano)
        assertEquals(5, m5.vectores.columnas)
        for (k in 1..5) assertEquals(lambdaToeplitz(k, n), m5.valores[k - 1], 1e-14)
    }

    @Test
    fun `menos y segunda igual a lambda y en 0 1 con Dirichlet converge a n cuadrado pi cuadrado con orden 2`() {
        // diferencias centradas: K = tridiag(−1, 2, −1)/h, M = h·I (la forma conservativa de la 23B); λ ≈ n²π² con error O(h²)
        val errores = ArrayList<DoubleArray>()
        for (nInt in listOf(50, 100, 200, 400)) {
            val h = 1.0 / nInt
            val m = nInt - 1
            val r = exito(Generalizado.tridiagonal(DoubleArray(m) { 2.0 / h }, DoubleArray(m - 1) { -1.0 / h }, DoubleArray(m) { h }, null, SeleccionAutovalores.Menores(3)))
            errores.add(DoubleArray(3) { k -> abs(r.valores[k] - (k + 1.0) * (k + 1.0) * PI * PI) })
        }
        for (k in 0 until 3) for (i in 1 until errores.size) {
            val orden = ln(errores[i - 1][k] / errores[i][k]) / ln(2.0)
            assertEquals(2.0, orden, 0.05, "autovalor ${k + 1}, refinamiento $i")
        }
    }

    @Test
    fun `el par denso 5x5 de mpmath con vectores M-ortonormales y residuos pequenos`() {
        val k = matriz(ReferenciasEspectrales.K5)
        val m = matriz(ReferenciasEspectrales.M5)
        val r = Generalizado.denso(k, m)
        val e = exito(r)
        for (i in 0 until 5) assertEquals(ReferenciasEspectrales.LAMBDA5[i], e.valores[i], 1e-14 * max(1.0, abs(ReferenciasEspectrales.LAMBDA5[i])))
        val md = MatrizDensa.de(m)
        assertTrue(ortogonalidad(e.vectores) { x -> DoubleArray(5) { i -> (0 until 5).sumOf { md[i, it] * x[it] } } } < 1e-13)
        assertTrue(e.residuos.all { it < 1e-14 }, e.residuos.toList().toString())
        assertEquals(MetodoId.MATRICES_EIG_GENERALIZADA, (r as Resultado.Exito).metodo)
        assertTrue(r.comprobacion!!.superada)
        // el mismo par con el camino tridiagonal (M5 es tridiagonal, K5 no): solo se compara M5 con K = M5 → λ = 1
        val t = exito(Generalizado.tridiagonal(DoubleArray(5) { md[it, it] }, DoubleArray(4) { md[it + 1, it] }, DoubleArray(5) { md[it, it] }, DoubleArray(4) { md[it + 1, it] }))
        for (i in 0 until 5) assertEquals(1.0, t.valores[i], 1e-13)
    }

    @Test
    fun `elementos finitos lineales con la masa consistente tridiagonal - la formula cerrada y la M-ortogonalidad`() {
        // −y″ = λy en [0, 1], Dirichlet, P1 con N elementos: K = tridiag(−1, 2, −1)/h, M = h/6·tridiag(1, 4, 1); λₖ = (6/h²)(1 − cos θ)/(2 + cos θ), θ = kπh
        val nEl = 64
        val h = 1.0 / nEl
        val n = nEl - 1
        val mDiag = DoubleArray(n) { 4.0 * h / 6 }
        val mSub = DoubleArray(n - 1) { h / 6 }
        val r = exito(Generalizado.tridiagonal(DoubleArray(n) { 2.0 / h }, DoubleArray(n - 1) { -1.0 / h }, mDiag, mSub, SeleccionAutovalores.Menores(8)))
        for (k in 1..8) {
            val th = k * PI * h
            val esperado = 6.0 / (h * h) * (2 * Math.sin(th / 2) * Math.sin(th / 2)) / (2 + cos(th))
            assertEquals(esperado, r.valores[k - 1], 1e-12 * esperado)
        }
        val mPor = { x: DoubleArray -> DoubleArray(n) { i -> mDiag[i] * x[i] + (if (i > 0) mSub[i - 1] * x[i - 1] else 0.0) + (if (i < n - 1) mSub[i] * x[i + 1] else 0.0) } }
        assertTrue(ortogonalidad(r.vectores, mPor) < 1e-12)
    }

    @Test
    fun `el recuento de Sturm coincide con el numero real de valores por debajo de sigma`() {
        val n = 30
        val kd = DoubleArray(n) { 2.0 }
        val ks = DoubleArray(n - 1) { -1.0 }
        val md = DoubleArray(n) { 1.0 }
        for (sigma in listOf(-0.5, 0.0, 0.3, 1.0, 1.9999, 2.0001, 3.7, 4.5)) {
            val real = (1..n).count { lambdaToeplitz(it, n) < sigma }
            assertEquals(real, Generalizado.recuento(kd, ks, md, null, sigma), "σ = $sigma")
        }
        // intervalo: los valores en [1, 3]
        val r = exito(Generalizado.tridiagonal(kd, ks, md, null, SeleccionAutovalores.Intervalo(1.0, 3.0)))
        val esperados = (1..n).map { lambdaToeplitz(it, n) }.filter { it in 1.0..3.0 }
        assertEquals(esperados.size, r.valores.tamano)
        for (i in esperados.indices) assertEquals(esperados[i], r.valores[i], 1e-13)
        assertNotNull(r.recuento)
        // cerca de σ: los 4 más cercanos a 2
        val c = exito(Generalizado.tridiagonal(kd, ks, md, null, SeleccionAutovalores.CercaDe(2.0, 4)))
        val cerca = (1..n).map { lambdaToeplitz(it, n) }.sortedBy { abs(it - 2.0) }.take(4).sorted()
        for (i in 0 until 4) assertEquals(cerca[i], c.valores[i], 1e-13)
    }

    @Test
    fun `M no definida positiva y K no simetrica son errores tipados`() {
        assertIs<ErrorNumerico.NoSPD>((Generalizado.denso(toeplitz(3), Valor.Matriz(3, 3, doubleArrayOf(1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, 1.0))) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>((Generalizado.denso(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 0.0, 1.0)), null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.NoSPD>((Generalizado.tridiagonal(doubleArrayOf(2.0, 2.0), doubleArrayOf(-1.0), doubleArrayOf(1.0, 0.0), null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.NoSPD>((Generalizado.tridiagonal(doubleArrayOf(2.0, 2.0), doubleArrayOf(-1.0), doubleArrayOf(1.0, 1.0), doubleArrayOf(2.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>((Generalizado.denso(toeplitz(3), Valor.Matriz(2, 2, doubleArrayOf(1.0, 0.0, 0.0, 1.0))) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Generalizado.tridiagonal(doubleArrayOf(2.0, 2.0), doubleArrayOf(-1.0), doubleArrayOf(1.0, 1.0), null, SeleccionAutovalores.Menores(0)) as Resultado.Fallo).error)
    }

    @Test
    fun `escala 1e-8 y 1e8 en K y en M - lambda escala como K entre M y los vectores no cambian de direccion`() {
        val k = matriz(ReferenciasEspectrales.K5)
        val m = matriz(ReferenciasEspectrales.M5)
        val base = exito(Generalizado.denso(k, m))
        CasosDeEscala.paraCadaEscala { sk ->
            CasosDeEscala.paraCadaEscala { sm ->
                val r = exito(Generalizado.denso(Valor.Matriz(5, 5, k.aArray().map { it * sk }.toDoubleArray()), Valor.Matriz(5, 5, m.aArray().map { it * sm }.toDoubleArray())))
                for (i in 0 until 5) {
                    assertEquals(base.valores[i] * sk / sm, r.valores[i], 1e-13 * abs(sk / sm) * max(1.0, abs(base.valores[i])))
                    // x M-normalizado: x_s = x/√sm (con el mismo signo)
                    for (f in 0 until 5) assertEquals(base.vectores[f, i] / Math.sqrt(sm), r.vectores[f, i], 1e-12 / Math.sqrt(sm))
                }
                assertTrue(r.residuos.all { it < 1e-13 })
            }
        }
        // también el tridiagonal
        val n = 20
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(Generalizado.tridiagonal(DoubleArray(n) { 2.0 * s }, DoubleArray(n - 1) { -s }, DoubleArray(n) { 1.0 / s }, null, SeleccionAutovalores.Menores(3)))
            for (kk in 1..3) assertEquals(lambdaToeplitz(kk, n) * s * s, r.valores[kk - 1], 1e-13 * s * s)
        }
    }

    @Test
    fun `un valor propio multiple en el tridiagonal no repite el vector`() {
        // dos bloques desacoplados iguales (subdiagonal 0 en medio): cada λ es doble; los vectores deben salir M-ortonormales
        val kd = doubleArrayOf(2.0, 2.0, 2.0, 2.0, 2.0, 2.0)
        val ks = doubleArrayOf(-1.0, -1.0, 0.0, -1.0, -1.0)
        val r = exito(Generalizado.tridiagonal(kd, ks, DoubleArray(6) { 1.0 }, null))
        for (k in 1..3) {
            assertEquals(lambdaToeplitz(k, 3), r.valores[2 * k - 2], 1e-13)
            assertEquals(lambdaToeplitz(k, 3), r.valores[2 * k - 1], 1e-13)
        }
        assertTrue(ortogonalidad(r.vectores) { it } < 1e-12, "base ortonormal del subespacio doble")
    }
}
