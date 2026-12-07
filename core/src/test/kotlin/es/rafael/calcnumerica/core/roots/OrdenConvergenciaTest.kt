package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Traza
import org.junit.Test
import kotlin.math.exp
import kotlin.math.pow
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El orden de convergencia observado (SPEC §4: laboratorio de raíces). */
class OrdenConvergenciaTest {
    private val raiz = 2.0945514815423265
    private val cubica = f { it * it * it - 2 * it - 5 }
    private val derivadaCubica = f { 3 * it * it - 2 }
    private val segundaCubica = f { 6 * it }
    private val precisa = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 300)

    /** Iterados cuyo error es la sucesión dada (raíz en 1, error siempre por encima). */
    private fun conErrores(vararg e: Double) = DoubleArray(e.size) { 1.0 + e[it] }

    private fun orden(r: es.rafael.calcnumerica.core.common.Resultado<Raiz>, referencia: Double = raiz): OrdenObservado =
        OrdenConvergencia.desdeTraza(r.traza!!, referencia)

    @Test
    fun `sucesiones sinteticas dan su orden exacto`() {
        val cuadratica = OrdenConvergencia.estimar(conErrores(1e-1, 1e-2, 1e-4, 1e-8, 1e-16), 1.0)
        assertEquals(2.0, cuadratica.orden!!, 1e-6)
        assertEquals(1.0, cuadratica.constante!!, 1e-6)
        assertEquals(TipoConvergencia.CUADRATICA, cuadratica.tipo)

        val lineal = OrdenConvergencia.estimar(DoubleArray(30) { 1.0 + 0.5.pow(it + 1) }, 1.0)
        assertEquals(1.0, lineal.orden!!, 1e-9)
        assertEquals(0.5, lineal.constante!!, 1e-9)
        assertEquals(TipoConvergencia.LINEAL, lineal.tipo)

        val cubica3 = OrdenConvergencia.estimar(conErrores(1e-1, 1e-3, 1e-9), 1.0)
        assertEquals(3.0, cubica3.orden!!, 1e-6)
        assertEquals(TipoConvergencia.CUBICA_O_MAS, cubica3.tipo)
    }

    @Test
    fun `sin al menos dos pares utilizables no se inventa un orden`() {
        assertNull(OrdenConvergencia.estimar(conErrores(1e-1, 1e-2), 1.0).orden)
        assertNull(OrdenConvergencia.estimar(DoubleArray(0), 1.0).orden)
        assertNull(OrdenConvergencia.estimar(doubleArrayOf(1.0, 1.0, 1.0, 1.0), 1.0).orden, "iterados ya en la raíz")
        assertNull(OrdenConvergencia.estimar(conErrores(1e-1, Double.NaN, 1e-3), 1.0).orden)
        assertNull(OrdenConvergencia.estimar(conErrores(1e-15, 1e-16, 1e-17), 1.0).orden, "todo por debajo del ruido")
    }

    @Test
    fun `una sucesion que no converge no tiene orden`() {
        val diverge = OrdenConvergencia.estimar(conErrores(1e-3, 1e-2, 1e-1, 1.0), 1.0)
        assertTrue(diverge.orden == null || diverge.orden < 1.0, "orden=${diverge.orden}")
        assertEquals(TipoConvergencia.NO_CONVERGE, diverge.tipo)
    }

    @Test
    fun `Newton es cuadratico`() {
        val o = orden(Newton.resolver(cubica, derivadaCubica, 3.0, precisa, contexto()))
        assertEquals(2.0, o.orden!!, 0.25, "orden=${o.orden}")
        assertEquals(TipoConvergencia.CUADRATICA, o.tipo)
        // λ = f''(r) / (2 f'(r)) para Newton
        val lambda = 6 * raiz / (2 * (3 * raiz * raiz - 2))
        assertEquals(lambda, o.constante!!, 0.4 * lambda)
    }

    @Test
    fun `la secante tiene orden de la razon aurea`() {
        val o = orden(Secante.resolver(cubica, 2.0, 3.0, precisa, contexto()))
        assertEquals(1.618, o.orden!!, 0.2, "orden=${o.orden}")
        assertEquals(TipoConvergencia.SUPERLINEAL, o.tipo)
    }

    @Test
    fun `Halley es cubico`() {
        val o = orden(Halley.resolver(cubica, derivadaCubica, segundaCubica, 3.0, precisa, contexto()))
        assertEquals(3.0, o.orden!!, 0.5, "orden=${o.orden}")
    }

    @Test
    fun `la biseccion es lineal con razon un medio`() {
        val o = orden(Biseccion.resolver(cubica, 2.0, 3.0, precisa, contexto()))
        assertEquals(1.0, o.orden!!, 0.15, "orden=${o.orden}")
        assertEquals(TipoConvergencia.LINEAL, o.tipo)
    }

    @Test
    fun `Illinois es superlineal de orden cercano a 1,44`() {
        val o = orden(Illinois.resolver(cubica, 2.0, 3.0, precisa, contexto()))
        assertTrue(o.orden!! in 1.15..1.75, "orden=${o.orden}")
    }

    @Test
    fun `Brent y TOMS 748 son al menos superlineales`() {
        for ((nombre, r) in listOf("Brent" to Brent.resolver(cubica, 2.0, 3.0, precisa, contexto()), "TOMS 748" to Toms748.resolver(cubica, 2.0, 3.0, precisa, contexto()))) {
            val o = orden(r)
            // pocos iterados antes del ruido: se acepta que no haya estimación, pero si la hay no puede ser lineal ni absurda
            o.orden?.let { assertTrue(it in 1.2..4.5, "$nombre: orden=$it") }
        }
    }

    @Test
    fun `en una raiz triple Newton ordinario es lineal y el modificado vuelve a ser cuadratico`() {
        val g = f { (it - 1) * (it - 1) * (it - 1) * exp(it) } // raíz triple en 1
        val dg = f { (3 * (it - 1) * (it - 1) + (it - 1) * (it - 1) * (it - 1)) * exp(it) }
        val ordinario = orden(Newton.resolver(g, dg, 2.0, precisa, contexto()), 1.0)
        assertEquals(1.0, ordinario.orden!!, 0.2, "orden=${ordinario.orden}")
        val modificado = orden(NewtonModificado.resolver(g, dg, null, 3, 2.0, precisa, contexto()), 1.0)
        assertTrue(modificado.orden == null || modificado.orden > 1.6, "orden=${modificado.orden}")
    }

    @Test
    fun `desdeTraza usa la columna x y exige que exista`() {
        val t = Traza(listOf("k", "x", "f(x)"), List(6) { k -> doubleArrayOf(k.toDouble(), 1.0 + 10.0.pow(-(1 shl k).toDouble() / 2), 0.0) })
        assertNotNull(OrdenConvergencia.desdeTraza(t, 1.0).orden)
        val sinX = Traza(listOf("k", "y"), listOf(doubleArrayOf(0.0, 1.0)))
        assertNull(OrdenConvergencia.desdeTraza(sinX, 1.0).orden)
    }
}
