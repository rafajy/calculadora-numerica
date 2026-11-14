package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 19A: `solve`, `integral` y `deriv` en la calculadora, con la variable local como en `sum`. Referencias: las de las fases 3A, 4A, 4B y 4C
 * (valores de `mpmath`).
 */
class MetodosEnExpresionTest {
    private fun exito(i: Interprete, texto: String): Resultado.Exito<Valor> {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r
    }

    private fun valor(i: Interprete, texto: String): Double = (exito(i, texto).valor as Valor.Escalar).valor
    private fun valor(texto: String): Double = valor(Interprete(), texto)

    private fun error(texto: String, i: Interprete = Interprete()): String {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun cerca(esperado: Double, real: Double, tolRel: Double, que: String) =
        assertTrue(abs(real - esperado) <= tolRel * maxOf(1.0, abs(esperado)), "$que: $real frente a $esperado")

    @Test
    fun `referencias del plan`() {
        cerca(2.0945514815423265, valor("solve(x^3-2x-5, x, 2, 3)"), 1e-15, "solve")
        cerca(0.7468241328124270, valor("integral(exp(-x^2), x, 0, 1)"), 1e-15, "integral")
        cerca(PI, valor("integral(1/(1+x^2), x, -inf, inf)"), 1e-10, "integral en ℝ")
        cerca(1.0, valor("deriv(sin(x), x, 0)"), 1e-10, "deriv")
        cerca(24.0, valor("deriv(x^4, x, 1, 4)"), 1e-6, "deriv de orden 4")
        cerca(0.125, valor("integral(integral(x*y, y, 0, x), x, 0, 1)"), 1e-13, "doble anidada")
        val sin = error("solve(x^2+1, x, 0, 1)")
        assertTrue("signo" in sin || "encierro" in sin, sin)
    }

    @Test
    fun `solve desde un punto, integral con un limite infinito y deriv de orden 2`() {
        cerca(0.7390851332151607, valor("solve(cos(x)-x, x, 1)"), 1e-15, "solve desde x0")
        cerca(sqrt(2.0), valor("solve(x^2-2, x, 1)"), 1e-15, "√2")
        cerca(1.0, valor("integral(exp(-x), x, 0, inf)"), 1e-10, "[0, ∞)")
        cerca(sqrt(PI), valor("integral(exp(-x^2), x, -inf, inf)"), 1e-10, "gaussiana")
        cerca(1.0, valor("integral(exp(x), x, -inf, 0)"), 1e-10, "(−∞, 0]")
        cerca(12.0, valor("deriv(x^3, x, 2, 2)"), 1e-7, "(x³)″(2)")
        cerca(-1e6, valor("deriv(1/x, x, 1e-3)"), 1e-7, "(1/x)′(10⁻³)")
        // límites al revés: cambia el signo
        cerca(-2.0, valor("integral(sin(x), x, pi, 0)"), 1e-14, "al revés")
    }

    @Test
    fun `la variable es local y no cambia la del proyecto`() {
        val i = Interprete()
        exito(i, "x = 5")
        cerca(2.0, valor(i, "integral(x, x, 0, 2)"), 1e-15, "x local")
        assertEquals(5.0, valor(i, "x"))
        // y los demás nombres son los del proyecto
        exito(i, "a = 3")
        cerca(1.5, valor(i, "integral(a*t, t, 0, 1)"), 1e-15, "a del proyecto")
        cerca(3.0, valor(i, "deriv(a*t, t, 7)"), 1e-9, "deriv con a")
        cerca(-1.0, valor(i, "solve(a*t+3, t, -5, 5)"), 1e-14, "solve con a")
        // una variable viva que depende de a (no de t) se recalcula al cambiar a
        exito(i, "m = integral(a*t^2, t, 0, 1)")
        exito(i, "a = 6")
        cerca(2.0, valor(i, "m"), 1e-14, "m viva")
    }

    @Test
    fun `en funciones de usuario, anidadas y compiladas para graficas y metodos`() {
        val i = Interprete()
        exito(i, "f(a) = integral(exp(-a*t^2), t, 0, 1)")
        cerca(0.7468241328124270, valor(i, "f(1)"), 1e-15, "f(1)")
        // compilada (lo que usan las gráficas y los métodos)
        val compilada = (CompiladorReal.compilarFuncion("f", i.contexto) as Analizado.Ok).valor
        cerca(0.7468241328124270, compilada.evaluar(1.0), 1e-15, "f compilada")
        val g = (CompiladorReal.compilar("deriv(sin(t)*s, t, 0) + solve(t^2-s, t, 0, 10)", listOf("s"), i.contexto) as Analizado.Ok).valor
        cerca(4.0 + 2.0, g.evaluar(4.0), 1e-12, "compilada con deriv y solve")
        // un método sobre una función que contiene otro: la raíz de f(a) = 0,5
        val raiz = valor(i, "solve(f(a)-0.5, a, 0.1, 10)")
        cerca(0.5, valor(i, "f($raiz)"), 1e-12, "solve de f")
        // donde el método falla, la compilada no está definida (NaN), nunca un número dudoso
        val h = (CompiladorReal.compilar("solve(t^2+s, t, 0, 1)", listOf("s"), i.contexto) as Analizado.Ok).valor
        assertTrue(h.evaluar(1.0).isNaN())
    }

    @Test
    fun `el resultado lleva el error estimado y el metodo, y cuenta las evaluaciones`() {
        val i = Interprete()
        val r = exito(i, "integral(exp(-x^2), x, 0, 1)")
        assertEquals(MetodoId.INTEG_GK_ADAPTATIVO, r.metodo)
        val e = assertNotNull(r.errorEstimado)
        assertTrue((e.absoluto ?: 0.0) < 1e-12, "error estimado: $e")
        assertTrue(r.evaluaciones > 0)
        assertEquals(MetodoId.TOMS748, exito(i, "solve(x^3-2x-5, x, 2, 3)").metodo)
        assertEquals(MetodoId.RAICES_AUTOMATICO, exito(i, "solve(cos(x)-x, x, 1)").metodo)
        assertEquals(MetodoId.INTEG_INFINITOS, exito(i, "integral(exp(-x), x, 0, inf)").metodo)
        val d = exito(i, "deriv(sin(x), x, 0)")
        assertEquals(MetodoId.DERIV_RICHARDSON, d.metodo)
        assertNotNull(d.errorEstimado)
        // también en una asignación
        assertEquals(MetodoId.TOMS748, exito(i, "r = solve(x^3-2x-5, x, 2, 3)").metodo)
        // si el método es solo una parte de la expresión, no se atribuye su error al total
        val parte = exito(i, "1 + integral(x, x, 0, 1)")
        assertEquals(MetodoId.EVALUAR_EXPRESION, parte.metodo)
        assertEquals(null, parte.errorEstimado)
    }

    @Test
    fun `errores claros en lugar de numeros dudosos`() {
        assertTrue("NOMBRE" in error("integral(x^2, 2, 0, 1)"))
        assertTrue("NOMBRE" in error("solve(x, x+1, 0)"))
        assertTrue("orden" in error("deriv(x^5, x, 1, 5)"))
        assertTrue("orden" in error("deriv(x^2, x, 1, 1.5)"))
        // una integral divergente o una función no definida en el intervalo
        val divergente = error("integral(1/x, x, 1, inf)")
        assertTrue("integral" in divergente, divergente)
        val noDefinida = error("integral(sqrt(x), x, -1, 1)")
        assertTrue("integral" in noDefinida, noDefinida)
        assertTrue("integral" in error("integral(x, x, 0, [1,2])"))
        assertTrue("argumento" in error("integral(x, x, 0)"))
        assertTrue("solve" in error("solve(x^2+1, x, 0)"))
        // el índice no puede ser una constante
        assertTrue("pi" in error("integral(pi, pi, 0, 1)"))
        // donde f no es derivable no hay número (las diferencias centradas darían 0 en |x|): esquina, salto, tangente vertical
        assertTrue("esquina" in error("deriv(abs(x), x, 0)"))
        assertTrue("salto" in error("deriv(sign(x), x, 0)"))
        assertTrue("deriv" in error("deriv(cbrt(x), x, 0)"))
        cerca(1.0, valor("deriv(abs(x), x, 2)"), 1e-10, "|x| lejos de 0")
        // un nombre que no existe se dice tal cual; un punto fuera del dominio, con el método
        assertTrue("«q» no está definido" in error("integral(q*x, x, 0, 1)"))
        assertTrue("integral" in error("integral(1/x, x, -1, 1)"))
        assertTrue("integral" in error("integral(sin(x)/x, x, 0, inf)"))
        // sin «..» al final
        assertTrue(!error("solve(x^2+1, x, 0, 1)").endsWith(".."))
    }

    @Test
    fun `escala 1e-8 y 1e8`() {
        for (s in listOf(1e-8, 1.0, 1e8)) {
            cerca(0.7468241328124270 * s, valor("integral($s*exp(-x^2), x, 0, 1)"), 1e-14, "integral × $s")
            cerca(2.0945514815423265, valor("solve($s*(x^3-2x-5), x, 2, 3)"), 1e-15, "solve × $s")
            cerca(s, valor("deriv($s*sin(x), x, 0)"), 1e-9, "deriv × $s")
            // la variable escalada: raíz en s·2,0945…
            cerca(2.0945514815423265 * s, valor("solve((x/$s)^3-2(x/$s)-5, x, ${2 * s}, ${3 * s})"), 1e-14, "solve en x × $s")
        }
    }

    @Test
    fun `se cancela y respeta el limite de evaluaciones`() {
        val cancelado = Interprete().ejecutar("integral(integral(sin(x*y), y, 0, x), x, 0, 100)", ContextoLimitado(Limites.Predeterminados, cancelado = { true }))
        assertIs<Resultado.Fallo>(cancelado)
        assertEquals(ErrorNumerico.Cancelado, cancelado.error)
        val pocas = Interprete().ejecutar("integral(integral(sin(x*y), y, 0, x), x, 0, 100)", ContextoLimitado(Limites(1000, 30_000, 1_000_000)))
        assertIs<Resultado.Fallo>(pocas)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(pocas.error)
    }

    @Test
    fun `las referencias de una definicion no incluyen la variable ligada`() {
        val n = (Parser.parsear("integral(a*x, x, 0, b) + solve(t-c, t, d) + deriv(u^2, u, e1)") as Parseo.Ok).sentencias.single() as SentenciaExpresion
        val refs = n.nodo.referencias()
        assertTrue(refs.containsAll(listOf("a", "b", "c", "d", "e1")), "$refs")
        assertTrue(refs.none { it in listOf("x", "t", "u") }, "$refs")
    }
}
