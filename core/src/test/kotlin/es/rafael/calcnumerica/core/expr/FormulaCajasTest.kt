package es.rafael.calcnumerica.core.expr

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 15): la expresión que se escribe, en notación matemática encima del campo. [FormulaCajas] convierte el árbol en
 * cajas (fila, fracción, potencia, raíz, delimitadores…) que la app dibuja. Los paréntesis solo donde la precedencia los exige (como en
 * [LatexExpresion]); lo que no se puede leer (a medio escribir) no da fórmula.
 */
class FormulaCajasTest {
    private fun f(t: String) = FormulaCajas.deTexto(t)?.describir()

    @Test
    fun `operaciones basicas`() {
        assertEquals("2 · sin(frac(π,4)) + raiz(2)", f("2*sin(pi/4)+sqrt(2)"))
        assertEquals("pot(x,2) − 2x − 5", f("x^2-2x-5"))
        assertEquals("frac(a + b,c − d)", f("(a+b)/(c-d)"))
        assertEquals("pot((a + b),2)", f("(a+b)^2"))
        assertEquals("−pot(x,2)", f("-x^2"))
        assertEquals("a − (b + c)", f("a-(b+c)"))
        assertEquals("a · (b + c)", f("a*(b+c)"))
    }

    @Test
    fun `funciones con su forma`() {
        assertEquals("|x − 1|", f("abs(x-1)"))
        assertEquals("raiz[3](x)", f("root(x,3)"))
        assertEquals("pot(e,x)", f("exp(x)"))
        assertEquals("sub(log,2)(8)", f("log(8,2)"))
        assertEquals("n!", f("n!"))
        assertEquals("pot(sin(x),2)", f("sin(x)^2"))
    }

    @Test
    fun `numeros nombres y sentencias`() {
        assertEquals("1.5 × pot(10,−8)", f("1.5e-8"))
        assertEquals("α + sub(x,1)", f("alpha+x_1"))
        assertEquals("f(x) = pot(x,2)", f("f(x)=x^2"))
        assertEquals("a = 3", f("a=3"))
        assertEquals("x ≤ 2", f("x<=2"))
    }

    @Test
    fun `lo que no se puede leer no da formula`() {
        assertNull(f("x+"))
        assertNull(f("(2"))
        assertNull(f(""))
        assertNull(f("1;2"), "varias sentencias")
    }
}
