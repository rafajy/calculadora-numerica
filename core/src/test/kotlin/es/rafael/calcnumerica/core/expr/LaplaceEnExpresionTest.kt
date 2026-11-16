package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 19L: `laplace(f, t, s)` e `ilaplace(F, s, t)` en la calculadora, con la variable ligada como en `integral`. */
class LaplaceEnExpresionTest {
    private fun exito(i: Interprete, texto: String): Resultado.Exito<Valor> {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r
    }

    private fun valor(texto: String, i: Interprete = Interprete()): Double = (exito(i, texto).valor as Valor.Escalar).valor

    private fun error(texto: String, i: Interprete = Interprete()): String {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun cerca(esperado: Double, real: Double, tolRel: Double, que: String) =
        assertTrue(abs(real - esperado) <= tolRel * maxOf(1.0, abs(esperado)), "$que: $real frente a $esperado")

    @Test
    fun `ilaplace con Talbot da las referencias del plan`() {
        cerca(exp(-1.0), valor("ilaplace(1/(s+1), s, 1)"), 1e-10, "1/(s+1)")
        cerca(sin(2.0), valor("ilaplace(1/(s^2+1), s, 2)"), 1e-10, "1/(s²+1)")
        cerca(3.0, valor("ilaplace(1/s^2, s, 3)"), 1e-10, "1/s²")
        cerca(1 / sqrt(PI * 0.5), valor("ilaplace(1/sqrt(s), s, 0.5)"), 1e-10, "1/√s")
        cerca(1.0, valor("ilaplace(exp(-s)/s, s, 3)"), 1e-8, "escalón después del salto")
        val r = exito(Interprete(), "ilaplace(1/(s+1), s, 1)")
        assertEquals(MetodoId.LAPLACE_TALBOT, r.metodo)
        assertTrue(assertNotNull(r.errorEstimado?.absoluto) < 1e-9)
    }

    @Test
    fun `laplace con la cuadratura da las transformadas conocidas`() {
        cerca(0.5, valor("laplace(exp(-t), t, 1)"), 1e-11, "e^(−t)")
        cerca(0.2, valor("laplace(sin(t), t, 2)"), 1e-11, "sin t")
        cerca(2.0, valor("laplace(t^2, t, 1)"), 1e-11, "t²")
        assertEquals(MetodoId.LAPLACE_DIRECTA, exito(Interprete(), "laplace(exp(-t), t, 1)").metodo)
        // la variable ligada no toca la del proyecto
        val i = Interprete()
        exito(i, "t = 100")
        cerca(0.5, valor("laplace(exp(-t), t, 1)", i), 1e-11, "con t del proyecto")
        cerca(100.0, valor("t", i), 0.0, "t sigue valiendo 100")
    }

    @Test
    fun `los errores se explican`() {
        assertTrue("analítica" in error("ilaplace(abs(s), s, 1)"))
        val salto = error("ilaplace(exp(-s)/s, s, 0.5)")
        assertTrue("salto" in salto || "retraso" in salto, salto)
        val diverge = error("laplace(exp(t), t, 0.5)")
        assertTrue("abscisa de convergencia" in diverge || "diverge" in diverge, diverge)
        assertTrue("mayor que 0" in error("ilaplace(1/s, s, 0)"))
        assertTrue("NOMBRE" in error("ilaplace(1/s, 2, 1)"))
        assertTrue("NOMBRE" in error("laplace(t, 2, 1)"))
    }

    @Test
    fun `en funciones de usuario y compiladas`() {
        val i = Interprete()
        exito(i, "g(x) = ilaplace(1/(s+x), s, 1)")
        cerca(exp(-2.0), valor("g(2)", i), 1e-10, "g(2) evaluada")
        val f = (CompiladorReal.compilar("ilaplace(1/(s+x), s, 1)", listOf("x"), i.contexto) as Analizado.Ok).valor
        cerca(exp(-2.0), f.evaluar(doubleArrayOf(2.0)), 1e-10, "compilada")
        cerca(exp(-0.5), f.evaluar(doubleArrayOf(0.5)), 1e-10, "compilada en 0,5")
        val l = (CompiladorReal.compilar("laplace(exp(-x*t), t, 1)", listOf("x"), i.contexto) as Analizado.Ok).valor
        cerca(0.5, l.evaluar(doubleArrayOf(1.0)), 1e-11, "laplace compilada")
        assertIs<Analizado.Error>(CompiladorReal.compilar("ilaplace(floor(s), s, x)", listOf("x"), i.contexto))
    }
}
