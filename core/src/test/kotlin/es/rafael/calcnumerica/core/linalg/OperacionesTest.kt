package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OperacionesTest {
    private val a = m(listOf(1.0, 2.0), listOf(3.0, 4.0))
    private val b = m(listOf(5.0, 6.0), listOf(7.0, 8.0))

    private fun matriz(r: Resultado<ResultadoOperacion>): Valor.Matriz = ((assertIs<Resultado.Exito<ResultadoOperacion>>(r, r.toString())).valor.valor as Valor.Matriz)
    private fun fila(m: Valor.Matriz, i: Int) = (0 until m.columnas).map { m[i, it] }

    @Test
    fun `suma resta y producto`() {
        assertEquals(listOf(6.0, 8.0), fila(matriz(Operaciones.suma(a, b)), 0))
        assertEquals(listOf(-4.0, -4.0), fila(matriz(Operaciones.resta(a, b)), 1))
        val p = matriz(Operaciones.producto(a, b))
        assertEquals(listOf(19.0, 22.0), fila(p, 0)); assertEquals(listOf(43.0, 50.0), fila(p, 1))
        val rect = matriz(Operaciones.producto(m(listOf(1.0, 2.0, 3.0)), m(listOf(1.0), listOf(2.0), listOf(3.0))))
        assertEquals(14.0, rect[0, 0])
    }

    @Test
    fun `las dimensiones incompatibles dicen cuales son`() {
        val e = assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Operaciones.suma(a, m(listOf(1.0, 2.0, 3.0)))).error)
        assertTrue("2×2" in e.mensaje && "1×3" in e.mensaje, e.mensaje)
        val p = assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Operaciones.producto(m(listOf(1.0, 2.0, 3.0)), m(listOf(1.0, 2.0, 3.0)))).error)
        assertTrue("columnas" in p.mensaje, p.mensaje)
    }

    @Test
    fun `transpuesta potencia y traza`() {
        val t = matriz(Operaciones.transpuesta(m(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0))))
        assertEquals(3, t.filas); assertEquals(listOf(2.0, 5.0), fila(t, 1))
        assertEquals(listOf(7.0, 10.0), fila(matriz(Operaciones.potencia(a, 2)), 0))
        assertEquals(listOf(1.0, 0.0), fila(matriz(Operaciones.potencia(a, 0)), 0))
        val cubo = matriz(Operaciones.potencia(a, 5))
        assertEquals(1069.0, cubo[0, 0], 0.0); assertEquals(1558.0, cubo[0, 1], 0.0) // A⁵ = [[1069,1558],[2337,3406]]
        assertEquals(5.0, (assertIs<Resultado.Exito<ResultadoOperacion>>(Operaciones.traza(a)).valor.valor as Valor.Escalar).valor)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Operaciones.traza(m(listOf(1.0, 2.0, 3.0)))).error)
    }

    @Test
    fun `la potencia negativa es la inversa elevada y una singular da error`() {
        val inv2 = matriz(Operaciones.potencia(a, -2))
        val directo = matriz(Operaciones.producto(matriz(Operaciones.potencia(a, -1)), matriz(Operaciones.potencia(a, -1))))
        for (i in 0..1) for (j in 0..1) assertEquals(directo[i, j], inv2[i, j], 1e-13)
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(Operaciones.potencia(m(listOf(1.0, 2.0), listOf(2.0, 4.0)), -1)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Operaciones.potencia(a, 2_000_000)).error)
        // una potencia que desborda es un error tipado, no un infinito
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(Operaciones.potencia(m(listOf(1e100, 0.0), listOf(0.0, 1e100)), 10)).error)
    }

    @Test
    fun `normas 1 infinito y Frobenius sin desbordar`() {
        val x = m(listOf(1.0, -2.0), listOf(3.0, 4.0))
        assertEquals(6.0, Normas.norma1(x), 0.0); assertEquals(7.0, Normas.normaInf(x), 0.0); assertEquals(sqrt(30.0), Normas.normaFrobenius(x), 1e-15)
        assertEquals(1e200 * sqrt(2.0), Normas.normaFrobenius(m(listOf(1e200, 1e200))), 1e186)
        assertEquals(1e-200 * sqrt(2.0), Normas.normaFrobenius(m(listOf(1e-200, 1e-200))), 1e-214)
        assertEquals(5.0, Normas.norma2(doubleArrayOf(3.0, 4.0)), 0.0)
        assertEquals(6.0, ((Operaciones.norma(x, TipoNorma.UNO) as Resultado.Exito).valor.valor as Valor.Escalar).valor)
    }
}
