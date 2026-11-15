package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.quad.GaussKronrodAdaptativo
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.roots.Biseccion
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fase 19B: el error real frente al valor exacto, junto al estimado, y si la estimación es honesta. */
class ComparacionExactaTest {
    private fun exacto(texto: String): Valor = (Interprete().evaluar(texto) as Resultado.Exito).valor

    private fun ok(salidas: List<Salida>, exacto: Valor, estimado: ErrorEstimado?): ComparacionExacta.Comparada {
        val c = ComparacionExacta.comparar(salidas, exacto, estimado)
        assertIs<ComparacionExacta.Comparada>(c, "$c")
        return c
    }

    @Test
    fun `el error real es la diferencia con el exacto, absoluto y relativo`() {
        val raiz = Biseccion.resolver({ it * it - 2 }, 1.0, 2.0, ParametrosRaiz(1e-6, 0.0, 200), ContextoLimitado(Limites.Predeterminados))
        assertIs<Resultado.Exito<*>>(raiz)
        val salidas = raiz.valor.salidas()
        val x = (salidas[0].valor as Valor.Escalar).valor
        val c = ok(salidas, exacto("sqrt(2)"), raiz.errorEstimado)
        assertEquals(abs(x - sqrt(2.0)), c.absoluto)
        assertEquals(abs(x - sqrt(2.0)) / sqrt(2.0), assertNotNull(c.relativo))
        assertEquals(salidas[0].nombre, c.salida)
        // la bisección acota el error: honesta, y el cociente es real / estimado
        val est = assertNotNull(c.estimado)
        assertEquals(c.absoluto / est, assertNotNull(c.cociente), 1e-15)
        assertEquals(ComparacionExacta.Veredicto.HONESTA, c.veredicto)
    }

    @Test
    fun `una estimacion optimista se dice, y el redondeo no cuenta como deshonestidad`() {
        // el trapecio con pocos subintervalos y una estimación inventada diez veces menor que el error real
        val r = Compuestas.integrar(MetodoId.INTEG_TRAPECIO, { sin(it) }, 0.0, PI, 4, ContextoLimitado(Limites.Predeterminados))
        assertIs<Resultado.Exito<*>>(r)
        val salidas = r.valor.salidas()
        val real = abs((salidas[0].valor as Valor.Escalar).valor - 2.0)
        val c = ok(salidas, Valor.Escalar(2.0), ErrorEstimado(real / 10, null, OrigenError.DIFERENCIA_ENTRE_MALLAS))
        assertEquals(ComparacionExacta.Veredicto.OPTIMISTA, c.veredicto)
        assertEquals(10.0, assertNotNull(c.cociente), 1e-9)
        // algo por encima del estimado (menos del doble): cercana, sin aviso
        assertEquals(ComparacionExacta.Veredicto.CERCANA, ok(salidas, Valor.Escalar(2.0), ErrorEstimado(real / 1.5, null, OrigenError.EMBEBIDO)).veredicto)
        // error real del orden del redondeo del exacto con un estimado 0: no es optimista
        val gk = GaussKronrodAdaptativo.integrar({ it * it }, 0.0, 1.0, ParametrosIntegral(0.0, 1e-13), ContextoLimitado(Limites.Predeterminados))
        assertIs<Resultado.Exito<*>>(gk)
        val alRedondeo = ok(gk.valor.salidas(), exacto("1/3"), ErrorEstimado(0.0, null, OrigenError.DIFERENCIA_ENTRE_METODOS))
        assertEquals(ComparacionExacta.Veredicto.HONESTA, alRedondeo.veredicto)
        // y un estimado 0 con un error real grande es optimista, sin cociente
        val cero = ok(salidas, Valor.Escalar(2.0), ErrorEstimado(0.0, null, OrigenError.EMBEBIDO))
        assertEquals(ComparacionExacta.Veredicto.OPTIMISTA, cero.veredicto)
        assertNull(cero.cociente)
    }

    @Test
    fun `sin estimacion solo hay error real, y con estimacion relativa se pasa a absoluta`() {
        val salidas = listOf(Salida("x", Valor.Escalar(1.001)))
        val sin = ok(salidas, Valor.Escalar(1.0), null)
        assertNull(sin.estimado)
        assertNull(sin.veredicto)
        assertEquals(0.001, sin.absoluto, 1e-15)
        val rel = ok(salidas, Valor.Escalar(1.0), ErrorEstimado(null, 0.002, OrigenError.PASO_SUCESIVO))
        assertEquals(0.002, assertNotNull(rel.estimado), 1e-15)
        assertEquals(ComparacionExacta.Veredicto.HONESTA, rel.veredicto)
        // exacto 0: sin error relativo
        assertNull(ok(listOf(Salida("x", Valor.Escalar(1e-9))), Valor.Escalar(0.0), null).relativo)
    }

    @Test
    fun `vectores con la norma infinito, y se elige la salida del mismo tamano`() {
        // como la optimización: x del mínimo (vector) y f(mínimo) (escalar)
        val salidas = listOf(Salida("x del mínimo", Valor.Vector(doubleArrayOf(1.0 + 1e-6, 1.0 - 3e-6))), Salida("f(mínimo)", Valor.Escalar(1e-11)))
        val x = ok(salidas, exacto("[1, 1]"), null)
        assertEquals("x del mínimo", x.salida)
        assertEquals(3e-6, x.absoluto, 1e-15)
        assertEquals(3e-6, assertNotNull(x.relativo), 1e-15)
        val f = ok(salidas, exacto("0"), null)
        assertEquals("f(mínimo)", f.salida)
        // el estado final de una EDO (vector de 2) con el exacto (cos π, −sin π)
        val edo = listOf(Salida("estado en t = π", Valor.Vector(doubleArrayOf(-1.0000001, 2e-7))), Salida("solución", Valor.Tabla(listOf("t"), emptyList())))
        assertEquals(2e-7, ok(edo, exacto("[cos(pi), -sin(pi)]"), null).absoluto, 1e-12)
        // matrices del mismo tamaño
        val m = listOf(Salida("A⁻¹", Valor.Matriz(2, 2, doubleArrayOf(-2.0, 1.0, 1.5, -0.5 + 1e-12))))
        assertEquals(1e-12, ok(m, exacto("[[-2,1],[1.5,-0.5]]"), null).absoluto, 1e-16)
        // un vector de 1 vale como escalar
        assertEquals(1e-6, ok(listOf(Salida("x", Valor.Vector(doubleArrayOf(2.000001)))), Valor.Escalar(2.0), null).absoluto, 1e-12)
    }

    @Test
    fun `un exacto de otro tamano o tipo da un error claro`() {
        val salidas = listOf(Salida("x", Valor.Vector(doubleArrayOf(1.0, 2.0, 3.0))))
        val c = ComparacionExacta.comparar(salidas, exacto("[1, 2]"), null)
        assertIs<ComparacionExacta.NoComparable>(c)
        assertTrue("vector de 2" in c.mensaje && "3" in c.mensaje, c.mensaje)
        val escalar = ComparacionExacta.comparar(salidas, Valor.Escalar(1.0), null)
        assertIs<ComparacionExacta.NoComparable>(escalar)
        assertTrue("número" in escalar.mensaje, escalar.mensaje)
        val complejo = ComparacionExacta.comparar(listOf(Salida("x", Valor.Escalar(1.0))), exacto("1+2i"), null)
        assertIs<ComparacionExacta.NoComparable>(complejo)
        val noFinito = ComparacionExacta.comparar(listOf(Salida("x", Valor.Escalar(1.0))), Valor.Escalar(Double.POSITIVE_INFINITY), null)
        assertIs<ComparacionExacta.NoComparable>(noFinito)
    }

    @Test
    fun `escala 1e-8 y 1e8`() {
        for (s in listOf(1e-8, 1.0, 1e8)) {
            val salidas = listOf(Salida("x", Valor.Escalar(s * (1 + 1e-10))))
            val c = ok(salidas, Valor.Escalar(s), ErrorEstimado(s * 2e-10, null, OrigenError.PASO_SUCESIVO))
            assertEquals(1e-10, assertNotNull(c.relativo), 1e-15)
            assertEquals(0.5, assertNotNull(c.cociente), 1e-5)
            assertEquals(ComparacionExacta.Veredicto.HONESTA, c.veredicto)
        }
    }

    @Test
    fun `el valor del contorno en el punto pedido`() {
        // y'' = −y, y(0) = 0, y(π/2) = 1 en π/4: sin(π/4)
        val salidas = listOf(Salida("valor de y en el punto pedido", Valor.Escalar(0.70710678)), Salida("solución (t, y, y′)", Valor.Tabla(listOf("t"), emptyList())))
        val c = ok(salidas, exacto("sin(pi/4)"), ErrorEstimado(1e-8, null, OrigenError.DIFERENCIA_ENTRE_MALLAS))
        assertEquals(abs(0.70710678 - sqrt(0.5)), c.absoluto, 1e-16)
        assertEquals(ComparacionExacta.Veredicto.HONESTA, c.veredicto)
    }
}
