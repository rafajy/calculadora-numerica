package es.rafael.calcnumerica.core.expr

import java.lang.Math
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 1): la vista previa en vivo de la calculadora («= 2,828427…» mientras se escribe). Sin efectos (no crea eN ni
 * toca ans ni asigna) y sin errores: lo que no se puede calcular, lo que no es una expresión, un número suelto o algo con azar no da vista previa.
 */
class VistaPreviaExpresionTest {
    private val ctx = Contexto()

    private fun previa(t: String) = VistaPreviaExpresion.preparar(t, ctx)?.invoke()

    @Test
    fun `una expresion constante da su valor`() {
        assertEquals(2 * kotlin.math.sin(Math.PI / 4) + kotlin.math.sqrt(2.0), previa("2*sin(pi/4)+sqrt(2)")!!, 1e-15)
        assertEquals(7.0, previa("3+4")!!, 0.0)
    }

    @Test
    fun `sin vista previa`() {
        assertNull(previa(""))
        assertNull(previa("5"), "un número suelto: repetiría lo escrito")
        assertNull(previa("2+"), "a medio escribir")
        assertNull(previa("a=3"), "una asignación no se hace al escribir")
        assertNull(previa("f(x)=x^2"))
        assertNull(previa("rand()+1"), "el azar cambiaría en cada tecla")
        assertNull(previa("1/0"), "infinito: no es un valor")
        assertNull(previa("x+1"), "x sin definir")
    }

    @Test
    fun `no cambia la sesion`() {
        val antes = ctx.numeroResultados
        previa("1+1")
        assertEquals(antes, ctx.numeroResultados)
        assertNull(ctx.variable("a"))
        previa("a=3")
        assertNull(ctx.variable("a"))
    }
}
