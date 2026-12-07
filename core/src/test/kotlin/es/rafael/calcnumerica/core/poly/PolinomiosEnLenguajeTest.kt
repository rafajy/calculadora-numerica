package es.rafael.calcnumerica.core.poly

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Interprete
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Polinomios desde la calculadora (fase 17B): vectores de coeficientes de mayor a menor grado. */
class PolinomiosEnLenguajeTest {
    private val i = Interprete()

    private fun valor(texto: String): Valor = (assertIs<Resultado.Exito<Valor>>(i.ejecutar(texto), texto)).valor
    private fun vector(texto: String): DoubleArray = (assertIs<Valor.Vector>(valor(texto), texto)).let { v -> DoubleArray(v.tamano) { v[it] } }
    private fun escalar(texto: String) = (assertIs<Valor.Escalar>(valor(texto), texto)).valor
    private fun error(texto: String): ErrorNumerico = assertIs<Resultado.Fallo>(i.ejecutar(texto), texto).error

    @Test
    fun `roots da las raices reales como vector y las complejas como vector complejo`() {
        val r = vector("roots([1,-6,11,-6])")
        assertEquals(3, r.size)
        for ((k, x) in listOf(1.0, 2.0, 3.0).withIndex()) assertEquals(x, r[k], 1e-13)
        val c = assertIs<Valor.VectorComplejo>(valor("roots([1,0,1])"))
        assertEquals(-1.0, c.im(0), 0.0)
        assertEquals(1.0, c.im(1), 0.0)
        // con variables y repetidas según su multiplicidad
        valor("p=[1,-3,3,-1]")
        assertContentEquals(doubleArrayOf(1.0, 1.0, 1.0), vector("roots(p)").map { Math.round(it * 1e12) / 1e12 }.toDoubleArray())
    }

    @Test
    fun `polyval polyder polyint polyadd polymul polydiv y polyrem`() {
        assertEquals(5.0, escalar("polyval([2,-6,2,-1], 3)"), 0.0)
        // polyval de un vector de puntos da un vector
        assertContentEquals(doubleArrayOf(2.0, 0.0, 0.0), vector("polyval([1,-3,2], [0,1,2])"))
        // en un complejo: i² + 1 = 0
        val z = valor("polyval([1,0,1], i)")
        assertTrue(z is Valor.Escalar && z.valor == 0.0 || z is Valor.Complejo && z.re == 0.0 && z.im == 0.0, "$z")
        assertContentEquals(doubleArrayOf(2.0, -3.0), vector("polyder([1,-3,2])"))
        assertContentEquals(doubleArrayOf(1.0 / 3.0, -1.5, 2.0, 0.0), vector("polyint([1,-3,2])"))
        assertContentEquals(doubleArrayOf(1.0, -2.0, 1.0), vector("polyadd([1,-3,2], [1,-1])"))
        assertContentEquals(doubleArrayOf(1.0, -4.0, 5.0, -2.0), vector("polymul([1,-3,2], [1,-1])"))
        assertContentEquals(doubleArrayOf(1.0, 1.0), vector("polydiv([1,0,1], [1,-1])"))
        assertContentEquals(doubleArrayOf(2.0), vector("polyrem([1,0,1], [1,-1])"))
        // un escalar es un polinomio constante
        assertContentEquals(doubleArrayOf(6.0, -3.0), vector("polymul(3, [2,-1])"))
        assertEquals(7.0, escalar("polyval(7, 100)"), 0.0)
    }

    @Test
    fun `los errores se explican`() {
        assertTrue("constante" in error("roots([5])").mensaje)
        assertTrue("nulo" in error("polydiv([1,2],[0,0])").mensaje)
        assertTrue("vector" in error("roots([[1,2],[3,4]])").mensaje)
        assertTrue("complej" in error("polyder([1, i])").mensaje)
    }

    @Test
    fun `las funciones de polinomios no se compilan como funciones reales`() {
        for (f in listOf("roots([1,x])", "polyval([1,2], x)", "polyder([x,1])")) {
            assertIs<Analizado.Error>(CompiladorReal.compilar(f, listOf("x")), f)
        }
    }
}

/** `Interprete.evaluar` (fase 17B): una expresión sin efectos sobre `Ans` ni las definiciones. */
class EvaluarSinEfectosTest {
    @Test
    fun `evaluar no toca ans ni define nada y rechaza asignaciones`() {
        val i = Interprete()
        i.ejecutar("41+1")
        val v = assertIs<Resultado.Exito<Valor>>(i.evaluar("[1,2]*3")).valor
        assertIs<Valor.Vector>(v)
        assertEquals(42.0, (i.contexto.ans as Valor.Escalar).valor, 0.0)
        assertIs<Resultado.Fallo>(i.evaluar("a = 3"))
        assertEquals(null, i.valorDe("a"))
        assertIs<Resultado.Fallo>(i.evaluar("1+"))
    }
}
