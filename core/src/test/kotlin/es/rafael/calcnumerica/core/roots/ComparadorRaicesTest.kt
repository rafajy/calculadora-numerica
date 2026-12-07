package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Comparar métodos de raíces sobre la misma ecuación (SPEC §15: comparación; §4: laboratorio). */
class ComparadorRaicesTest {
    private val cubica = f { it * it * it - 2 * it - 5 }
    private val raiz = 2.0945514815423265

    private fun comparar(g: FuncionEscalar, a: Double, b: Double, x0: Double? = null) = ComparadorRaices.comparar(g, a, b, x0, ParametrosRaiz(), contexto())

    private fun Resultado<ComparacionRaices>.cmp(): ComparacionRaices = assertIs<Resultado.Exito<ComparacionRaices>>(this, toString()).valor

    @Test
    fun `x^3 - 2x - 5 en 2 a 3 da la misma raiz con todos los metodos`() {
        val c = comparar(cubica, 2.0, 3.0).cmp()
        val ids = c.comparacion.filas.map { it.metodo }
        assertEquals(
            listOf(MetodoId.BISECCION, MetodoId.ILLINOIS, MetodoId.BRENT, MetodoId.TOMS748, MetodoId.SECANTE, MetodoId.NEWTON_NUMERICO, MetodoId.HALLEY, MetodoId.NEWTON_MODIFICADO, MetodoId.RAICES_AUTOMATICO),
            ids,
        )
        assertTrue(c.comparacion.filas.all { it.exito }, c.comparacion.filas.filter { !it.exito }.joinToString { "${it.metodo}: ${it.mensaje}" })
        assertEquals(raiz, c.raizReferencia, 1e-14)
        for (fila in c.comparacion.filas) assertEquals(raiz, fila.valorPrincipal!!, 1e-9, "${fila.metodo}")
        assertTrue(c.comparacion.filas.all { it.discrepancia!! < 1e-9 })
    }

    @Test
    fun `la biseccion necesita mucho mas evaluaciones que Brent y TOMS 748`() {
        val c = comparar(cubica, 2.0, 3.0).cmp()
        fun evals(id: MetodoId) = c.comparacion.filas.single { it.metodo == id }.evaluaciones
        assertTrue(evals(MetodoId.BISECCION) > 3 * evals(MetodoId.BRENT), "${evals(MetodoId.BISECCION)} vs ${evals(MetodoId.BRENT)}")
        assertTrue(evals(MetodoId.BISECCION) > 3 * evals(MetodoId.TOMS748))
    }

    @Test
    fun `los ordenes observados distinguen lineal de superlineal y cuadratico`() {
        val c = comparar(cubica, 2.0, 3.0, x0 = 3.0).cmp()
        val bis = assertNotNull(c.ordenes[MetodoId.BISECCION]?.orden)
        assertEquals(1.0, bis, 0.2)
        val newton = assertNotNull(c.ordenes[MetodoId.NEWTON_NUMERICO]?.orden)
        assertTrue(newton in 1.6..2.5, "Newton numérico: $newton")
        val secante = assertNotNull(c.ordenes[MetodoId.SECANTE]?.orden)
        assertTrue(secante in 1.2..2.1, "secante: $secante")
    }

    @Test
    fun `si fallan los metodos de encierro sigue habiendo filas y la referencia es un metodo abierto`() {
        // x² − 2 en [0, 0,5]: sin cambio de signo; Newton desde 0,25 llega a √2 (fuera del intervalo)
        val c = comparar(f { it * it - 2 }, 0.0, 0.5, x0 = 0.25).cmp()
        val biseccion = c.comparacion.filas.single { it.metodo == MetodoId.BISECCION }
        assertEquals(false, biseccion.exito)
        assertTrue(biseccion.mensaje!!.contains("cambio de signo"))
        assertEquals(Math.sqrt(2.0), c.raizReferencia, 1e-9)
        assertTrue(c.comparacion.filas.any { it.exito })
    }

    @Test
    fun `sin ninguna raiz es un fallo tipado que dice por que fallo cada metodo`() {
        val e = assertIs<Resultado.Fallo>(comparar(f { it * it + 1 }, -1.0, 1.0))
        assertIs<ErrorNumerico.ProblemaIncompatible>(e.error)
        assertTrue("BISECCION" in e.error.mensaje, e.error.mensaje)
    }

    @Test
    fun `el punto inicial por omision es el medio del intervalo`() {
        val c = comparar(f { cos(it) - it }, 0.0, 1.0).cmp()
        assertEquals(0.7390851332151607, c.raizReferencia, 1e-14)
        assertTrue(c.comparacion.filas.all { it.exito })
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) {
            val c = comparar(f { k * (it * it * it - 2 * it - 5) }, 2.0, 3.0).cmp()
            assertEquals(raiz, c.raizReferencia, 1e-12, "k=$k")
            assertTrue(c.comparacion.filas.count { it.exito } >= 7, "k=$k: ${c.comparacion.filas.map { "${it.metodo}=${it.exito}" }}")
        }
    }

    @Test
    fun `cumple el contrato comun y valida el intervalo`() {
        val e = assertIs<Resultado.Exito<ComparacionRaices>>(comparar(cubica, 2.0, 3.0))
        assertEquals(MetodoId.COMPARACION_RAICES, e.metodo)
        assertEquals("Raíz de referencia", e.valor.salidas()[0].nombre)
        assertTrue(e.evaluaciones > 50)
        for (r in listOf(comparar(cubica, 1.0, 1.0), comparar(cubica, 0.0, Double.NaN))) assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        assertTrue(abs(e.valor.raizReferencia - raiz) < 1e-14)
    }
}
