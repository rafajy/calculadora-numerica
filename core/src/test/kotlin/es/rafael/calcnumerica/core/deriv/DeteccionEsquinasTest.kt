package es.rafael.calcnumerica.core.deriv

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC §5: detección de esquinas (y de saltos y derivadas infinitas, que también hacen que no haya derivada). */
class DeteccionEsquinasTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)
    private fun analizar(x: Double, g: (Double) -> Double): InformeEsquina {
        val r = DeteccionEsquinas.analizar(FuncionEscalar { g(it) }, x, ctx())
        return assertIs<Resultado.Exito<InformeEsquina>>(r, r.toString()).valor
    }

    @Test
    fun `abs(x) en 0 es una esquina con derivadas laterales 1 y -1`() {
        val i = analizar(0.0) { abs(it) }
        assertEquals(TipoPunto.ESQUINA, i.tipo)
        assertEquals(1.0, i.derivadaDerecha!!, 1e-6)
        assertEquals(-1.0, i.derivadaIzquierda!!, 1e-6)
    }

    @Test
    fun `la funcion rampa max(x, 0) tiene esquina en 0 y es derivable en 1 y -1`() {
        assertEquals(TipoPunto.ESQUINA, analizar(0.0) { max(it, 0.0) }.tipo)
        assertEquals(TipoPunto.DERIVABLE, analizar(1.0) { max(it, 0.0) }.tipo)
        assertEquals(TipoPunto.DERIVABLE, analizar(-1.0) { max(it, 0.0) }.tipo)
    }

    @Test
    fun `una esquina que no esta en el origen`() {
        val i = analizar(1.5) { abs(it - 1.5) + 0.3 * it }
        assertEquals(TipoPunto.ESQUINA, i.tipo)
        assertEquals(1.3, i.derivadaDerecha!!, 1e-6)
        assertEquals(-0.7, i.derivadaIzquierda!!, 1e-6)
    }

    @Test
    fun `las funciones suaves son derivables`() {
        for ((nombre, g, x) in listOf(
            Triple("sin", { v: Double -> sin(v) }, 1.0), Triple("exp", { v: Double -> Math.exp(v) }, 2.0), Triple("x³", { v: Double -> v * v * v }, 0.0),
            Triple("1/x", { v: Double -> 1 / v }, 1e-3), Triple("atan", { v: Double -> Math.atan(v) }, 100.0),
        )) {
            assertEquals(TipoPunto.DERIVABLE, analizar(x, g).tipo, nombre)
        }
    }

    @Test
    fun `x por abs(x) es derivable en 0 aunque su segunda derivada salta`() {
        val i = analizar(0.0) { it * abs(it) }
        assertEquals(TipoPunto.DERIVABLE, i.tipo)
        assertEquals(0.0, i.derivadaDerecha!!, 1e-6)
    }

    @Test
    fun `los saltos se detectan con su tamano`() {
        val s = analizar(0.0) { sign(it) }
        assertEquals(TipoPunto.SALTO, s.tipo)
        assertEquals(2.0, s.salto!!, 1e-9)
        assertEquals(TipoPunto.SALTO, analizar(1.0) { floor(it) }.tipo)
        assertEquals(TipoPunto.DERIVABLE, analizar(1.5) { floor(it) }.tipo)
        assertEquals(TipoPunto.SALTO, analizar(0.3) { if (it < 0.3) -1.0 else 5.0 }.tipo)
    }

    @Test
    fun `una derivada infinita (raiz cuadrada o cubica en 0) se distingue de una esquina`() {
        assertEquals(TipoPunto.DERIVADA_INFINITA, analizar(0.0) { sqrt(abs(it)) }.tipo)
        assertEquals(TipoPunto.DERIVADA_INFINITA, analizar(0.0) { cbrt(it) }.tipo)
    }

    @Test
    fun `en el borde del dominio solo hay derivada por un lado`() {
        val i = analizar(1.0) { sqrt(it - 1.0) + 2.0 * (it - 1.0) }
        assertEquals(TipoPunto.INDEFINIDA_A_UN_LADO, i.tipo)
        assertNull(i.derivadaIzquierda)
        // en un borde con derivada finita
        val j = analizar(0.0) { if (it < 0) Double.NaN else it * it + 3 * it }
        assertEquals(TipoPunto.INDEFINIDA_A_UN_LADO, j.tipo)
        assertEquals(3.0, j.derivadaDerecha!!, 1e-6)
    }

    @Test
    fun `da el mismo resultado con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) {
            assertEquals(TipoPunto.ESQUINA, analizar(0.0) { k * abs(it) }.tipo, "k=$k")
            assertEquals(TipoPunto.DERIVABLE, analizar(1.0) { k * sin(it) }.tipo, "k=$k")
            assertEquals(TipoPunto.SALTO, analizar(0.0) { k * sign(it) }.tipo, "k=$k")
        }
    }

    @Test
    fun `cumple el contrato comun y sus salidas no estan vacias`() {
        val r = DeteccionEsquinas.analizar(FuncionEscalar { abs(it) }, 0.0, ctx())
        val e = assertIs<Resultado.Exito<InformeEsquina>>(r)
        assertEquals(MetodoId.DERIV_ESQUINAS, e.metodo)
        assertTrue(e.evaluaciones > 20)
        val salidas = e.valor.salidas()
        assertEquals("Punto", salidas[0].nombre)
        assertEquals(listOf("Punto", "Derivada por la derecha", "Derivada por la izquierda"), salidas.map { it.nombre })
        assertTrue(e.avisos.any { "esquina" in it.mensaje })
        // un punto sin derivadas finitas también tiene salida
        val s = assertIs<Resultado.Exito<InformeEsquina>>(DeteccionEsquinas.analizar(FuncionEscalar { sign(it) }, 0.0, ctx()))
        assertEquals("Punto", s.valor.salidas()[0].nombre)
        assertNotNull(s.valor.salto)
    }

    @Test
    fun `una funcion no definida en el punto o un punto no finito es un fallo tipado`() {
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(DeteccionEsquinas.analizar(FuncionEscalar { 1 / it }, 0.0, ctx())).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(DeteccionEsquinas.analizar(FuncionEscalar { it }, Double.NaN, ctx())).error)
        assertTrue(cos(0.0) == 1.0 && Valor.Escalar(1.0).esFinito())
    }
}
