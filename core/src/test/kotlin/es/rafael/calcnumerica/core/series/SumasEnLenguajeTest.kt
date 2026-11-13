package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.expr.Fusion
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.plot.ParametrosLibres
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** `sum(expr, k, a, b)` y `prod(...)` en la calculadora, en funciones de usuario y en funciones compiladas (fase 17D). */
class SumasEnLenguajeTest {
    private val i = Interprete()

    private fun valor(texto: String): Valor = (assertIs<Resultado.Exito<Valor>>(i.ejecutar(texto), texto)).valor
    private fun escalar(texto: String) = (assertIs<Valor.Escalar>(valor(texto), texto)).valor
    private fun error(texto: String): ErrorNumerico = assertIs<Resultado.Fallo>(i.ejecutar(texto), texto).error

    @Test
    fun `sumas y productos finitos`() {
        assertEquals(55.0, escalar("sum(k, k, 1, 10)"), 0.0)
        assertEquals(385.0, escalar("sum(k^2, k, 1, 10)"), 0.0)
        assertEquals(120.0, escalar("prod(j, j, 1, 5)"), 0.0)
        assertEquals(0.0, escalar("sum(k, k, 5, 4)"), 0.0) // vacía
        // el índice no pisa una variable de la sesión con su nombre, ni la cambia
        valor("k = 100")
        assertEquals(6.0, escalar("sum(k, k, 1, 3)"), 0.0)
        assertEquals(100.0, escalar("k"), 0.0)
        // anidadas y con complejos
        assertEquals(9.0, escalar("sum(sum(1, j, 1, 3), k, 1, 3)"), 0.0)
        // con complejos: i + i² + i³ = i − 1 − i = −1 (exacto: sale real)
        assertEquals(-1.0, escalar("sum(i^k, k, 1, 3)"), 1e-15)
        assertIs<Valor.Complejo>(valor("sum(i^k, k, 1, 2)"))
    }

    @Test
    fun `una suma hasta inf es una serie infinita acelerada`() {
        assertEquals(PI * PI / 6, escalar("sum(1/k^2, k, 1, inf)"), 1e-10)
        assertEquals(E, escalar("sum(1/fact(k), k, 0, inf)"), 1e-13)
        assertTrue("diverge" in error("sum(1/k, k, 1, inf)").mensaje || "no se estabiliza" in error("sum(1/k, k, 1, inf)").mensaje)
    }

    @Test
    fun `en funciones de usuario y en funciones compiladas`() {
        valor("f(x) = sum(x^k/fact(k), k, 0, 20)")
        assertEquals(exp(1.5), escalar("f(1.5)"), 1e-12)
        val fr = (assertIs<Analizado.Ok<FuncionReal>>(CompiladorReal.compilar("sum(x^k/fact(k), k, 0, 20)", listOf("x")))).valor
        assertEquals(exp(-0.5), fr.evaluar(doubleArrayOf(-0.5)), 1e-14)
        // el índice ligado no es un parámetro libre de una gráfica
        val d = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("sum(a*x^k, k, 0, 3)"), listOf("x"), i.contexto))
        assertEquals(listOf("a"), d.nombres)
        // ni se renombra al fusionar proyectos
        assertEquals("sum(k*b_2, k, 1, 3)", Fusion.renombrar("sum(k*b, k, 1, 3)", mapOf("k" to "k_2", "b" to "b_2"), emptySet()))
    }

    @Test
    fun `errores claros`() {
        assertTrue("índice" in error("sum(k, 2, 1, 3)").mensaje)
        assertTrue("entero" in error("sum(k, k, 1.5, 3)").mensaje)
        assertTrue("pi" in error("sum(pi, pi, 1, 3)").mensaje)
        assertTrue("argumentos" in error("sum(k, k, 1)").mensaje)
    }
}
