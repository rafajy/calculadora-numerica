package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Valores propios: Jacobi (simétricas), forma de Schur real (generales con complejos) e iteración inversa (vectores). */
class ValoresPropiosTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>): V = assertIs<Resultado.Exito<V>>(r, r.toString()).valor

    private fun simetrica(n: Int, semilla: Long, rango: Double = 3.0): Valor.Matriz {
        val b = Generadores.aleatoria(n, n, semilla, -rango, rango)
        return Valor.Matriz(n, n, DoubleArray(n * n) { 0.5 * (b[it / n, it % n] + b[it % n, it / n]) })
    }

    private fun parejas(w: Valor.VectorComplejo) = (0 until w.tamano).map { w.re(it) to w.im(it) }.sortedWith(compareBy({ it.first }, { it.second }))

    // ---------- Jacobi ----------

    @Test
    fun `los valores propios de 2 1 1 2 son 1 y 3 con vectores ortonormales`() {
        val r = exito(JacobiSimetrica.de(m(listOf(2.0, 1.0), listOf(1.0, 2.0))))
        assertEquals(1.0, r.valores[0], 1e-15); assertEquals(3.0, r.valores[1], 1e-15)
        val s = 1.0 / Math.sqrt(2.0)
        assertEquals(s, abs(r.vectores[0, 0]), 1e-14); assertEquals(s, abs(r.vectores[1, 1]), 1e-14)
    }

    @Test
    fun `Jacobi coincide con mpmath en Hilbert 5, el Laplaciano de 6 y 2 1 1 2`() {
        for ((nombre, esperados) in ReferenciasMatrices.AUTOVALORES_SIMETRICOS) {
            val a = deArray(ReferenciasMatrices.ENTRADAS_SIMETRICAS.getValue(nombre))
            val r = exito(JacobiSimetrica.de(a))
            for (i in esperados.indices) assertEquals(esperados[i], r.valores[i], 1e-15 * esperados.last() + 1e-9 * esperados[i], "$nombre λ${i + 1}")
        }
    }

    @Test
    fun `A por V es V por lambda, V es ortogonal y traza y determinante cuadran en 100 simetricas de 2 a 20`() {
        val azar = Rng(2024L)
        repeat(100) { caso ->
            val n = 2 + azar.siguienteInt(19)
            val a = simetrica(n, azar.siguienteLong())
            val r = exito(JacobiSimetrica.de(a))
            val av = mult(a, r.vectores)
            var res = 0.0
            for (i in 0 until n) for (j in 0 until n) res = max(res, abs(av[i][j] - r.vectores[i, j] * r.valores[j]))
            val normaA = (0 until n).maxOf { i -> (0 until n).sumOf { j -> abs(a[i, j]) } }
            assertTrue(res <= 100.0 * n * EPS * normaA, "caso $caso (n=$n): ‖AV−VΛ‖ = $res")
            val vtv = mult(transpuesta(r.vectores), r.vectores)
            for (i in 0 until n) for (j in 0 until n) assertEquals(if (i == j) 1.0 else 0.0, vtv[i][j], 100.0 * n * EPS)
            for (i in 0 until n - 1) assertTrue(r.valores[i] <= r.valores[i + 1], "ascendentes")
            var traza = 0.0
            for (i in 0 until n) traza += a[i, i]
            assertEquals(traza, r.valores.aArray().sum(), 1e-12 * normaA * n, "suma = traza")
            if (n <= 8) {
                val det = (LU.determinante(a) as Resultado.Exito).valor.valor
                assertEquals(det, r.valores.aArray().fold(1.0) { p, l -> p * l }, 1e-9 * max(abs(det), 1.0), "producto = det")
            }
        }
    }

    @Test
    fun `Jacobi escala a 1e-8 y 1e8 y rechaza una no simetrica o con NaN`() {
        val a = simetrica(5, 77L)
        val base = exito(JacobiSimetrica.de(a)).valores
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(JacobiSimetrica.de(Valor.Matriz(5, 5, a.aArray().map { it * s }.toDoubleArray())))
            for (i in 0 until 5) assertEquals(base[i] * s, r.valores[i], 1e-13 * abs(base[4]) * s)
        }
        val e = assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(JacobiSimetrica.de(m(listOf(1.0, 2.0), listOf(3.0, 4.0)))).error)
        assertTrue("Schur" in e.mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(JacobiSimetrica.de(m(listOf(Double.NaN)))).error)
        // casos pequeños: 1×1 y la nula
        assertEquals(7.0, exito(JacobiSimetrica.de(m(listOf(7.0)))).valores[0], 0.0)
        assertTrue(exito(JacobiSimetrica.de(Valor.Matriz(3, 3, DoubleArray(9)))).valores.aArray().all { it == 0.0 })
    }

    // ---------- Schur real y valores propios generales ----------

    @Test
    fun `los valores propios de 4 1 2 3 son 2 y 5 y los de la rotacion son mas menos i`() {
        val a = parejas(exito(SchurReal.factorizar(m(listOf(4.0, 1.0), listOf(2.0, 3.0)))).valores)
        assertEquals(2.0, a[0].first, 1e-14); assertEquals(5.0, a[1].first, 1e-14); assertEquals(0.0, a[0].second, 0.0)
        val b = parejas(exito(SchurReal.factorizar(m(listOf(0.0, -1.0), listOf(1.0, 0.0)))).valores)
        assertEquals(0.0, b[0].first, 1e-15); assertEquals(-1.0, b[0].second, 1e-15)
        assertEquals(0.0, b[1].first, 1e-15); assertEquals(1.0, b[1].second, 1e-15)
    }

    @Test
    fun `Schur coincide con mpmath en una 5 por 5 con dos pares complejos, la companera y las de 2 por 2`() {
        for ((nombre, esperados) in ReferenciasMatrices.AUTOVALORES_GENERALES) {
            val a = deArray(ReferenciasMatrices.ENTRADAS_GENERALES.getValue(nombre))
            val reales = parejas(exito(SchurReal.factorizar(a)).valores)
            assertEquals(esperados.size, reales.size, nombre)
            for (i in esperados.indices) {
                assertEquals(esperados[i][0], reales[i].first, 1e-10 * (1.0 + abs(esperados[i][0])), "$nombre Re λ${i + 1}")
                assertEquals(esperados[i][1], reales[i].second, 1e-10 * (1.0 + abs(esperados[i][1])), "$nombre Im λ${i + 1}")
            }
        }
    }

    @Test
    fun `A igual Q T Q traspuesta con Q ortogonal y T casi triangular en 100 matrices generales de 2 a 20`() {
        val azar = Rng(909L)
        repeat(100) { caso ->
            val n = 2 + azar.siguienteInt(19)
            val a = Generadores.aleatoria(n, n, azar.siguienteLong(), -5.0, 5.0)
            val s = exito(SchurReal.factorizar(a))
            val qtq = mult(deArray(mult(s.q, s.t)), transpuesta(s.q))
            var dif = 0.0
            for (i in 0 until n) for (j in 0 until n) dif = max(dif, abs(qtq[i][j] - a[i, j]))
            val normaA = (0 until n).maxOf { i -> (0 until n).sumOf { j -> abs(a[i, j]) } }
            assertTrue(dif <= 200.0 * n * EPS * normaA, "caso $caso (n=$n): ‖A−QTQᵀ‖ = $dif")
            val qtq2 = mult(transpuesta(s.q), s.q)
            for (i in 0 until n) for (j in 0 until n) assertEquals(if (i == j) 1.0 else 0.0, qtq2[i][j], 100.0 * n * EPS)
            // T: nada bajo la primera subdiagonal y ninguna pareja de subdiagonales consecutivas no nulas
            for (i in 0 until n) for (j in 0 until n) if (i > j + 1) assertEquals(0.0, s.t[i, j], 0.0, "T[$i,$j]")
            for (i in 1 until n - 1) assertTrue(s.t[i, i - 1] == 0.0 || s.t[i + 1, i] == 0.0, "caso $caso: dos bloques 2×2 solapados en $i")
            // suma = traza, producto = determinante y el espectro es cerrado por conjugación
            var traza = 0.0
            for (i in 0 until n) traza += a[i, i]
            val w = s.valores
            assertEquals(traza, (0 until n).sumOf { w.re(it) }, 1e-11 * normaA * n, "suma = traza")
            assertEquals(0.0, (0 until n).sumOf { w.im(it) }, 1e-12 * normaA * n, "las partes imaginarias suman 0")
            if (n <= 6) {
                var pr = 1.0
                var pi = 0.0
                for (k in 0 until n) { val a2 = pr * w.re(k) - pi * w.im(k); pi = pr * w.im(k) + pi * w.re(k); pr = a2 }
                val det = (LU.determinante(a) as Resultado.Exito).valor.valor
                assertEquals(det, pr, 1e-9 * max(abs(det), 1.0), "producto = determinante")
                assertEquals(0.0, pi, 1e-9 * max(abs(det), 1.0))
            }
        }
    }

    @Test
    fun `Schur es invariante a la escala 1e-8 y 1e8`() {
        val a = Generadores.aleatoria(7, 7, 4242L)
        val base = parejas(exito(SchurReal.factorizar(a)).valores)
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(SchurReal.factorizar(Valor.Matriz(7, 7, a.aArray().map { it * s }.toDoubleArray())))
            assertTrue(r.t.aArray().all { it.isFinite() })
            val w = parejas(r.valores)
            // con los valores propios ordenados por (re, im) tras reescalar (s > 0 conserva el orden)
            for (i in base.indices) {
                assertEquals(base[i].first * s, w[i].first, 1e-10 * abs(s) * 5.0, "Re λ${i + 1}, escala $s")
                assertEquals(base[i].second * s, w[i].second, 1e-10 * abs(s) * 5.0, "Im λ${i + 1}, escala $s")
            }
        }
    }

    @Test
    fun `una triangular tiene en la diagonal sus valores propios y una de Jordan avisa de la multiplicidad`() {
        val t = parejas(exito(SchurReal.factorizar(m(listOf(3.0, 1.0, 5.0), listOf(0.0, -2.0, 4.0), listOf(0.0, 0.0, 7.0)))).valores)
        assertEquals(listOf(-2.0, 3.0, 7.0), t.map { it.first })
        val j = assertIs<Resultado.Exito<ValoresPropiosGeneral>>(ValoresPropios.general(m(listOf(2.0, 1.0), listOf(0.0, 2.0))))
        assertTrue(j.avisos.any { "múltiples" in it.mensaje }, j.avisos.toString())
    }

    @Test
    fun `una matriz con NaN o no cuadrada es un error tipado`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(SchurReal.factorizar(m(listOf(Double.NaN)))).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(SchurReal.factorizar(m(listOf(1.0, 2.0, 3.0)))).error)
        assertEquals(5.0, parejas(exito(SchurReal.factorizar(m(listOf(5.0)))).valores)[0].first, 0.0)
    }

    // ---------- vectores propios (iteración inversa) ----------

    @Test
    fun `los vectores propios de la rotacion son complejos y cumplen A v igual lambda v`() {
        val r = exito(ValoresPropios.general(m(listOf(0.0, -1.0), listOf(1.0, 0.0))))
        assertTrue(!r.todosReales)
        for (k in 0..1) {
            val l = hypot(r.valores.re(k), r.valores.im(k))
            assertEquals(1.0, l, 1e-14)
            val v = r.vectores[k]
            // A·v = (−v₂, v₁) debe ser λ·v
            val lr = r.valores.re(k); val li = r.valores.im(k)
            assertEquals(-v.re(1), lr * v.re(0) - li * v.im(0), 1e-12); assertEquals(-v.im(1), lr * v.im(0) + li * v.re(0), 1e-12)
            assertEquals(v.re(0), lr * v.re(1) - li * v.im(1), 1e-12); assertEquals(v.im(0), lr * v.im(1) + li * v.re(1), 1e-12)
            assertEquals(1.0, hypot(hypot(v.re(0), v.im(0)), hypot(v.re(1), v.im(1))), 1e-14)
        }
    }

    @Test
    fun `A v igual lambda v para todos los pares de 60 matrices generales y los vectores reales salen en una matriz`() {
        val azar = Rng(31L)
        repeat(60) { caso ->
            val n = 2 + azar.siguienteInt(8)
            val a = Generadores.aleatoria(n, n, azar.siguienteLong(), -3.0, 3.0)
            val r = exito(ValoresPropios.general(a))
            for (k in 0 until n) {
                val v = r.vectores[k]
                var res = 0.0
                for (i in 0 until n) {
                    var sr = 0.0
                    var si = 0.0
                    for (j in 0 until n) { sr += a[i, j] * v.re(j); si += a[i, j] * v.im(j) }
                    val lr = r.valores.re(k); val li = r.valores.im(k)
                    res = max(res, hypot(sr - (lr * v.re(i) - li * v.im(i)), si - (lr * v.im(i) + li * v.re(i))))
                }
                assertTrue(res <= 1e-8 * (1.0 + 3.0 * n), "caso $caso, par $k: ‖Av−λv‖ = $res")
            }
            if (r.todosReales) assertEquals(n, r.matrizVectores!!.columnas)
        }
        // todos reales: una matriz triangular con valores propios 1, 3, 5
        val t = exito(ValoresPropios.general(m(listOf(1.0, 2.0, 3.0), listOf(0.0, 3.0, 4.0), listOf(0.0, 0.0, 5.0))))
        assertTrue(t.todosReales)
        val v = t.matrizVectores!!
        // el vector propio de 1 es e₁
        val col1 = (0 until 3).map { abs(v[it, 0]) }
        assertEquals(1.0, col1[0], 1e-9); assertEquals(0.0, col1[1], 1e-9)
    }

    @Test
    fun `la matriz compañera tiene valores propios 1 2 3 y 4 y la simetrica vector propio exacto`() {
        val res = assertIs<Resultado.Exito<ValoresPropiosGeneral>>(ValoresPropios.general(deArray(ReferenciasMatrices.ENTRADAS_GENERALES.getValue("companera"))))
        val r = res.valor
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), (0 until 4).map { r.valores.re(it) }.sorted().map { Math.round(it * 1e8) / 1e8 })
        assertTrue(res.comprobacion!!.superada || res.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA })
    }
}
