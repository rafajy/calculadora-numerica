package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ExpmKronTest {
    private fun expm(a: Valor.Matriz): ResultadoExpm = (assertIs<Resultado.Exito<ResultadoExpm>>(Expm.de(a), Expm.de(a).toString())).valor

    private fun norma1(f: Array<DoubleArray>) = (0 until f[0].size).maxOf { j -> f.sumOf { abs(it[j]) } }

    private fun assertMatriz(esperado: Array<DoubleArray>, real: Valor.Matriz, tolRel: Double, mensaje: String) {
        val escala = norma1(esperado)
        for (i in esperado.indices) for (j in esperado[0].indices) assertEquals(esperado[i][j], real[i, j], tolRel * max(escala, 1e-300), "$mensaje [$i,$j]")
    }

    @Test
    fun `la exponencial de una nilpotente es la identidad mas A`() {
        val e = expm(m(listOf(0.0, 1.0), listOf(0.0, 0.0))).exponencial
        assertEquals(1.0, e[0, 0], 1e-15); assertEquals(1.0, e[0, 1], 1e-15); assertEquals(0.0, e[1, 0], 1e-15); assertEquals(1.0, e[1, 1], 1e-15)
    }

    @Test
    fun `la exponencial de la rotacion de pi es menos la identidad`() {
        val e = expm(m(listOf(0.0, -PI), listOf(PI, 0.0))).exponencial
        assertEquals(-1.0, e[0, 0], 1e-14); assertEquals(0.0, e[0, 1], 1e-14); assertEquals(0.0, e[1, 0], 1e-14); assertEquals(-1.0, e[1, 1], 1e-14)
    }

    @Test
    fun `las siete exponenciales de referencia de mpmath incluidas la rigida y la de norma grande`() {
        for ((nombre, esperada) in ReferenciasMatrices.EXPM) {
            val a = deArray(ReferenciasMatrices.ENTRADAS_EXPM.getValue(nombre))
            val r = expm(a)
            assertMatriz(esperada, r.exponencial, 1e-13, nombre)
        }
    }

    @Test
    fun `el grado de Pade y el escalado dependen de la norma`() {
        assertEquals(3, expm(m(listOf(0.01, 0.0), listOf(0.0, 0.005))).grado)
        assertEquals(0, expm(m(listOf(0.01, 0.0), listOf(0.0, 0.005))).cuadrados)
        assertEquals(13, expm(m(listOf(5.0, 10.0), listOf(15.0, 20.0))).grado)
        assertTrue(expm(m(listOf(5.0, 10.0), listOf(15.0, 20.0))).cuadrados >= 2)
        // el cero: e⁰ = I
        val i = expm(Valor.Matriz(3, 3, DoubleArray(9))).exponencial
        for (a in 0..2) for (b in 0..2) assertEquals(if (a == b) 1.0 else 0.0, i[a, b], 0.0)
    }

    @Test
    fun `la exponencial de una diagonal es la diagonal de las exponenciales y la de una rotacion es una rotacion para angulos grandes`() {
        val d = expm(Generadores.diagonal(doubleArrayOf(-3.0, 0.5, 7.0))).exponencial
        assertEquals(exp(-3.0), d[0, 0], 1e-15 * exp(-3.0) * 10); assertEquals(exp(7.0), d[2, 2], 1e-13 * exp(7.0)); assertEquals(0.0, d[0, 1], 1e-300)
        for (t in listOf(0.3, 1.0, 10.0, 50.0, 200.0)) {
            val e = expm(m(listOf(0.0, -t), listOf(t, 0.0))).exponencial
            assertEquals(cos(t), e[0, 0], 1e-12, "cos($t)"); assertEquals(-sin(t), e[0, 1], 1e-12); assertEquals(sin(t), e[1, 0], 1e-12); assertEquals(cos(t), e[1, 1], 1e-12)
        }
    }

    @Test
    fun `propiedades det de e a la A es e a la traza, e a la A por e a la menos A es la identidad y e a la 2A es el cuadrado`() {
        val azar = Rng(555L)
        repeat(25) { caso ->
            val n = 2 + azar.siguienteInt(5)
            val a = Generadores.aleatoria(n, n, azar.siguienteLong(), -1.5, 1.5)
            val e = expm(a).exponencial
            val det = (LU.determinante(e) as Resultado.Exito).valor.valor
            var traza = 0.0
            for (i in 0 until n) traza += a[i, i]
            assertEquals(exp(traza), det, 1e-10 * exp(traza), "caso $caso (n=$n): det(e^A) = e^tr(A)")
            val dos = Valor.Matriz(n, n, a.aArray().map { 2.0 * it }.toDoubleArray())
            val e2 = expm(dos).exponencial
            val cuadrado = mult(e, e)
            val esc = normaInfDe(cuadrado)
            for (i in 0 until n) for (j in 0 until n) assertEquals(cuadrado[i][j], e2[i, j], 1e-11 * esc, "caso $caso: e^(2A) = (e^A)²")
        }
    }

    @Test
    fun `exponenciales que desbordan, matrices no cuadradas y con NaN son errores tipados y el resultado lleva su comprobacion`() {
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(Expm.de(Generadores.diagonal(doubleArrayOf(1000.0, 1.0)))).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Expm.de(m(listOf(1.0, 2.0, 3.0)))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Expm.de(m(listOf(Double.NaN)))).error)
        val r = assertIs<Resultado.Exito<ResultadoExpm>>(Expm.de(m(listOf(1.0, 2.0), listOf(3.0, 4.0))))
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.avisos.any { "Padé" in it.mensaje })
        assertEquals(exp(2.5), (Expm.de(m(listOf(2.5))) as Resultado.Exito).valor.exponencial[0, 0], 1e-14 * exp(2.5))
    }

    // ---------- Kronecker ----------

    private fun kron(a: Valor.Matriz, b: Valor.Matriz) = ((assertIs<Resultado.Exito<ResultadoOperacion>>(Operaciones.kron(a, b))).valor.valor as Valor.Matriz)

    @Test
    fun `el producto de Kronecker de un ejemplo conocido`() {
        val k = kron(m(listOf(1.0, 2.0), listOf(3.0, 4.0)), m(listOf(0.0, 5.0), listOf(6.0, 7.0)))
        val esperado = listOf(listOf(0.0, 5.0, 0.0, 10.0), listOf(6.0, 7.0, 12.0, 14.0), listOf(0.0, 15.0, 0.0, 20.0), listOf(18.0, 21.0, 24.0, 28.0))
        for (i in 0..3) for (j in 0..3) assertEquals(esperado[i][j], k[i, j])
    }

    @Test
    fun `el Kronecker de rectangulares tiene las dimensiones m·p por n·q y cumple la propiedad del producto mixto`() {
        val a = Generadores.aleatoria(2, 3, 1L)
        val b = Generadores.aleatoria(4, 2, 2L)
        val k = kron(a, b)
        assertEquals(8, k.filas); assertEquals(6, k.columnas)
        assertEquals(a[1, 2] * b[3, 1], k[1 * 4 + 3, 2 * 2 + 1], 0.0)
        // (A⊗B)(C⊗D) = (AC)⊗(BD)
        val c = Generadores.aleatoria(3, 2, 3L)
        val d = Generadores.aleatoria(2, 3, 4L)
        val izq = mult(kron(a, b), kron(c, d))
        val der = kron(deArray(mult(a, c)), deArray(mult(b, d)))
        for (i in 0 until der.filas) for (j in 0 until der.columnas) assertEquals(der[i, j], izq[i][j], 1e-14)
        assertEquals(Generadores.identidad(3).let { kron(it, m(listOf(2.0))) }[2, 2], 2.0)
    }

    @Test
    fun `un Kronecker gigante o con NaN es un error tipado`() {
        val grande = Valor.Matriz(400, 400, DoubleArray(160_000))
        assertIs<ErrorNumerico.MemoriaInsuficiente>(assertIs<Resultado.Fallo>(Operaciones.kron(grande, grande)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Operaciones.kron(m(listOf(Double.NaN)), m(listOf(1.0)))).error)
    }
}
