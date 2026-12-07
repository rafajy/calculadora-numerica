package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ThomasTest {
    private fun resolver(n: Int, inf: Double, dia: Double, sup: Double, d: DoubleArray) =
        Thomas.resolver(DoubleArray(n - 1) { inf }, DoubleArray(n) { dia }, DoubleArray(n - 1) { sup }, d)

    @Test
    fun `el Laplaciano 1D con solucion fabricada se recupera`() {
        val n = 1000
        val xs = DoubleArray(n) { sin((it + 1) * PI / (n + 1)) }
        val d = DoubleArray(n) { i -> 2 * xs[i] - (if (i > 0) xs[i - 1] else 0.0) - (if (i < n - 1) xs[i + 1] else 0.0) }
        val r = assertIs<Resultado.Exito<SolucionTridiagonal>>(resolver(n, -1.0, 2.0, -1.0, d))
        var error = 0.0
        for (i in 0 until n) error = max(error, abs(r.valor.x[i] - xs[i]))
        // κ₂ ≈ 4n²/π² ≈ 4e5: el error de la solución es ≈ κ·ε ≈ 1e-10
        assertTrue(error < 1e-9, "error máximo $error")
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.avisos.isEmpty(), "diagonalmente dominante (débilmente): sin aviso")
    }

    @Test
    fun `coincide con LU en un sistema tridiagonal de 50 ecuaciones`() {
        val n = 50
        val inf = DoubleArray(n - 1) { 1.0 + 0.1 * it }
        val dia = DoubleArray(n) { 4.0 + sin(it.toDouble()) }
        val sup = DoubleArray(n - 1) { -1.0 - 0.05 * it }
        val d = DoubleArray(n) { it * 0.5 - 3.0 }
        val x = assertIs<Resultado.Exito<SolucionTridiagonal>>(Thomas.resolver(inf, dia, sup, d)).valor.x
        val a = Generadores.tridiagonal(inf, dia, sup)
        val lu = (LU.factorizar(a) as Resultado.Exito).valor
        val y = LU.resolver(lu, d)
        for (i in 0 until n) assertEquals(y[i], x[i], 1e-12)
    }

    @Test
    fun `es lineal en memoria y tiempo con 200000 ecuaciones`() {
        val n = 200_000
        val r = assertIs<Resultado.Exito<SolucionTridiagonal>>(resolver(n, 1.0, 4.0, 1.0, DoubleArray(n) { 6.0 }))
        // 1, 4, 1 con segundo miembro 6: la solución es x = 1 en el interior
        assertEquals(1.0, r.valor.x[n / 2], 1e-12)
    }

    @Test
    fun `un pivote cero es MatrizSingular y la escala no cambia el veredicto`() {
        CasosDeEscala.paraCadaEscala { s ->
            // [[1,1],[1,1]]·s: el segundo pivote es 1 − 1·1 = 0
            val e = assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(Thomas.resolver(doubleArrayOf(s), doubleArrayOf(s, s), doubleArrayOf(s), doubleArrayOf(s, s))).error)
            assertTrue("pivote" in e.mensaje)
            val ok = assertIs<Resultado.Exito<SolucionTridiagonal>>(Thomas.resolver(doubleArrayOf(s), doubleArrayOf(2 * s, 2 * s), doubleArrayOf(s), doubleArrayOf(3 * s, 3 * s)))
            assertEquals(1.0, ok.valor.x[0], 1e-13); assertEquals(1.0, ok.valor.x[1], 1e-13)
        }
    }

    @Test
    fun `una matriz no dominante avisa y un tamano incoherente o un NaN son errores`() {
        val r = assertIs<Resultado.Exito<SolucionTridiagonal>>(Thomas.resolver(doubleArrayOf(3.0, 3.0), doubleArrayOf(1.0, 4.0, 1.0), doubleArrayOf(3.0, 3.0), doubleArrayOf(1.0, 1.0, 1.0)))
        assertTrue(r.avisos.any { "dominante" in it.mensaje })
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Thomas.resolver(doubleArrayOf(1.0), doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 1.0, 1.0))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Thomas.resolver(doubleArrayOf(), doubleArrayOf(Double.NaN), doubleArrayOf(), doubleArrayOf(1.0))).error)
        // n = 1: x = d/b
        assertEquals(2.5, (Thomas.resolver(doubleArrayOf(), doubleArrayOf(2.0), doubleArrayOf(), doubleArrayOf(5.0)) as Resultado.Exito).valor.x[0], 0.0)
    }
}
