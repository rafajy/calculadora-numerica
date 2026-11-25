package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27C (PM15): EDO con solución exacta. Validación del fichero: y″ + y = 0, y(0) = 1, y′(0) = 0 → cos t; y″ − 3y′ + 2y = 0 → c₁eᵗ + c₂e²ᵗ;
 * y′ = −2ty → Ce^(−t²); la solución exacta satisface la EDO al sustituirla. Más: raíces dobles y complejas con parte real, forzamientos
 * polinómicos, exponenciales y trigonométricos (también resonantes), lineales de primer orden con factor integrante y los errores.
 */
class EdoExactaTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun resolver(eq: String, t0: Double? = null, valores: List<Double> = emptyList()): SolucionEdoExacta {
        val r = exito(EdoExacta.resolver(eq, "t", "y", t0, valores, ctx))
        assertEquals(MetodoId.EDO_EXACTA, r.metodo)
        assertTrue(r.comprobacion!!.superada, "$eq: ${r.comprobacion}")
        return r.valor
    }

    private fun valor(e: Expr, t: Double): Double {
        val f = (CompiladorReal.compilar(Simbolico.aTexto(e), listOf("t"), Contexto()) as Analizado.Ok).valor
        return f.evaluar(doubleArrayOf(t))
    }

    @Test
    fun `los ejemplos del fichero`() {
        val a = resolver("y'' + y = 0", 0.0, listOf(1.0, 0.0))
        for (t in listOf(0.0, 0.7, 2.0, 5.0)) assertEquals(cos(t), valor(a.particular!!, t), 1e-14)
        assertEquals("cos(t)", Simbolico.aTexto(a.particular!!))
        val b = resolver("y'' - 3*y' + 2*y = 0")
        assertEquals(setOf("exp(t)", "exp(2*t)"), b.base.map { Simbolico.aTexto(it) }.toSet())
        val c = resolver("y' = -2*t*y")
        assertEquals(1, c.base.size)
        assertEquals(exp(-1.0), valor(c.base[0], 1.0), 1e-15)
    }

    @Test
    fun `raices dobles y complejas`() {
        // y″ + 2y′ + y = 0: (C1 + C2 t)e^(−t)
        val d = resolver("y'' + 2*y' + y = 0", 0.0, listOf(1.0, 0.0))
        for (t in listOf(0.0, 1.0, 3.0)) assertEquals((1 + t) * exp(-t), valor(d.particular!!, t), 1e-14)
        // y″ + 2y′ + 5y = 0: e^(−t)(C1 cos 2t + C2 sin 2t), y(0) = 0, y′(0) = 2 → e^(−t) sin 2t
        val e = resolver("y'' + 2*y' + 5*y = 0", 0.0, listOf(0.0, 2.0))
        for (t in listOf(0.0, 0.5, 2.0)) assertEquals(exp(-t) * sin(2 * t), valor(e.particular!!, t), 1e-14)
        // tercer orden: y‴ − y = 0
        assertEquals(3, resolver("y''' - y = 0").base.size)
    }

    @Test
    fun `coeficientes indeterminados`() {
        // y″ + y = t: y = t + C1 cos t + C2 sin t
        val a = resolver("y'' + y = t", 0.0, listOf(0.0, 1.0))
        for (t in listOf(0.0, 1.3, 4.0)) assertEquals(t, valor(a.particular!!, t), 1e-13)
        // y′ − y = e^(2t): y = e^(2t) + C e^t; y(0) = 1 → e^(2t)
        val b = resolver("y' - y = exp(2*t)", 0.0, listOf(1.0))
        for (t in listOf(0.0, 1.0)) assertEquals(exp(2 * t), valor(b.particular!!, t), 1e-13)
        // resonancia: y″ + y = cos t → y_p = t sin(t)/2
        val c = resolver("y'' + y = cos(t)", 0.0, listOf(0.0, 0.0))
        for (t in listOf(0.0, 1.0, 3.0)) assertEquals(t * sin(t) / 2, valor(c.particular!!, t), 1e-13)
        // forzamiento mixto: y″ − y = t² + sin(2t)
        resolver("y'' - y = t^2 + sin(2*t)", 0.0, listOf(0.0, 0.0))
        // resonancia exponencial doble: y″ − 2y′ + y = e^t → y_p = t² e^t/2
        val d = resolver("y'' - 2*y' + y = exp(t)", 0.0, listOf(0.0, 0.0))
        for (t in listOf(0.0, 1.0, 2.0)) assertEquals(t * t * exp(t) / 2, valor(d.particular!!, t), 1e-12)
    }

    @Test
    fun `lineales de primer orden con factor integrante`() {
        // y′ + y = t: y = t − 1 + C e^(−t)
        val a = resolver("y' + y = t", 0.0, listOf(0.0))
        for (t in listOf(0.0, 1.0, 2.0)) assertEquals(t - 1 + exp(-t), valor(a.particular!!, t), 1e-13)
        // y′ = cos(t)·y (coeficiente variable): y = C e^(sin t)
        val b = resolver("y' = cos(t)*y", 0.0, listOf(2.0))
        for (t in listOf(0.0, 1.0, 2.5)) assertEquals(2 * exp(sin(t)), valor(b.particular!!, t), 1e-13)
        // y′ + y/t = 1 para t > 0: y = t/2 + C/t
        resolver("y' + y/t = 1")
    }

    @Test
    fun `errores y casos no cubiertos`() {
        assertIs<Resultado.Fallo>(EdoExacta.resolver("y' = y^2", "t", "y", null, emptyList(), ctx)) // no lineal
        assertIs<Resultado.Fallo>(EdoExacta.resolver("y'' + t*y = 0", "t", "y", null, emptyList(), ctx)) // Airy: coeficientes variables de orden 2
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(EdoExacta.resolver("y'' + y = 0", "t", "y", 0.0, listOf(1.0), ctx)).error) // faltan condiciones
        assertIs<Resultado.Fallo>(EdoExacta.resolver("y'' + y = tan(t)", "t", "y", null, emptyList(), ctx)) // forzamiento no cubierto
    }
}
