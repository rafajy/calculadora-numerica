package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27B (PM14): integración simbólica con verificación. Validación del fichero: ∫x·eˣ = (x − 1)eˣ; ∫1/(1 + x²) = atan x;
 * ∫sin²x = x/2 − sin(2x)/4; ∫e^(x²) → «no encontrada» (nunca una respuesta falsa); Barrow coincide con la 4B a 1e-12. Más: las inmediatas con
 * argumento lineal, sustitución, partes, fracciones simples, potencias impares de seno y la escala de la integral definida.
 */
class IntegrarTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun primitiva(f: String, sup: Supuestos = Supuestos()): PrimitivaSimbolica {
        val r = exito(Integrar.primitiva(f, "x", sup, ModoAngulo.RADIANES, null, ctx))
        assertEquals(MetodoId.SIMB_PRIMITIVA, r.metodo)
        assertTrue(r.comprobacion!!.superada, "$f: ${r.comprobacion}")
        return r.valor
    }

    private fun equivale(a: Expr, b: String, sup: Supuestos = Supuestos()) {
        val eb = (Simbolico.leer(b) as Analizado.Ok).valor
        val c = Equivalencia.comprobar(Expr.resta(a, eb), Expr.CERO, sup)
        // una primitiva vale salvo constante: la diferencia debe ser constante (la derivada de la diferencia, 0)
        val d = Expr.resta(a, eb)
        val dd = (Derivar.derivar(d, "x", 1, sup, ModoAngulo.RADIANES, null, ctx) as Resultado.Exito).valor.resultado
        assertTrue(c.equivalentes || Equivalencia.comprobar(dd, Expr.CERO, sup).equivalentes, "${Simbolico.aTexto(a)} no equivale a $b (salvo constante)")
    }

    @Test
    fun `los ejemplos del fichero`() {
        equivale(primitiva("x*exp(x)").primitiva, "(x - 1)*exp(x)")
        assertEquals("atan(x)", primitiva("1/(1 + x^2)").texto)
        equivale(primitiva("sin(x)^2").primitiva, "x/2 - sin(2*x)/4")
        val f = assertIs<Resultado.Fallo>(Integrar.primitiva("exp(x^2)", "x", Supuestos(), ModoAngulo.RADIANES, null, ctx))
        assertTrue("no encontrada" in f.error.mensaje, f.error.mensaje)
    }

    @Test
    fun `inmediatas, sustitucion, partes y racionales`() {
        equivale(primitiva("x^3 + 2*x").primitiva, "x^4/4 + x^2")
        equivale(primitiva("cos(3*x + 1)").primitiva, "sin(3*x + 1)/3")
        equivale(primitiva("exp(2*x)").primitiva, "exp(2*x)/2")
        equivale(primitiva("2^x").primitiva, "2^x/ln(2)")
        equivale(primitiva("1/x").primitiva, "ln(abs(x))")
        equivale(primitiva("1/x", Supuestos(positivos = setOf("x"))).primitiva, "ln(x)", Supuestos(positivos = setOf("x")))
        equivale(primitiva("1/sqrt(1 - x^2)").primitiva, "asin(x)")
        equivale(primitiva("tan(x)").primitiva, "-ln(abs(cos(x)))")
        equivale(primitiva("1/cos(x)^2").primitiva, "tan(x)")
        // sustitución: g′(x)·F(g(x))
        equivale(primitiva("x*exp(x^2)").primitiva, "exp(x^2)/2")
        equivale(primitiva("cos(x)*sin(x)^4").primitiva, "sin(x)^5/5")
        equivale(primitiva("2*x/(x^2 + 1)").primitiva, "ln(x^2 + 1)")
        // partes (LIATE)
        equivale(primitiva("x*sin(x)").primitiva, "sin(x) - x*cos(x)")
        equivale(primitiva("ln(x)", Supuestos(positivos = setOf("x"))).primitiva, "x*ln(x) - x", Supuestos(positivos = setOf("x")))
        equivale(primitiva("x^2*exp(x)").primitiva, "(x^2 - 2*x + 2)*exp(x)")
        equivale(primitiva("atan(x)").primitiva, "x*atan(x) - ln(x^2 + 1)/2")
        // racionales por fracciones simples
        equivale(primitiva("1/(x^2 - 1)").primitiva, "ln(abs(x - 1))/2 - ln(abs(x + 1))/2")
        equivale(primitiva("(x^3 + 2)/((x - 1)^2*(x^2 + 1))").primitiva, "-3/2/(x - 1) + ln(x^2 + 1)/2 + atan(x)/2")
        equivale(primitiva("1/(x^2 + 2*x + 5)").primitiva, "atan((x + 1)/2)/2")
        // potencias impares de seno
        equivale(primitiva("sin(x)^3").primitiva, "cos(x)^3/3 - cos(x)")
        // los pasos se registran
        assertTrue(primitiva("x*exp(x)").pasos.any { "partes" in it })
    }

    @Test
    fun `nunca una respuesta falsa`() {
        for (f in listOf("exp(x^2)", "sin(x)/x", "exp(x)/x", "sqrt(1 + x^3)", "sin(x^2)")) {
            val r = Integrar.primitiva(f, "x", Supuestos(), ModoAngulo.RADIANES, null, ctx)
            assertIs<Resultado.Fallo>(r, "$f dio ${(r as? Resultado.Exito)?.valor?.texto}")
        }
    }

    @Test
    fun `Barrow contrastada con Gauss-Kronrod`() {
        val r = exito(Integrar.definida("x*exp(x)", "x", 0.0, 1.0, Supuestos(), ModoAngulo.RADIANES, null, ctx))
        assertEquals(1.0, r.valor.valor!!, 1e-12)
        assertTrue(r.comprobacion!!.superada)
        assertEquals(PI / 4, exito(Integrar.definida("1/(1 + x^2)", "x", 0.0, 1.0, Supuestos(), ModoAngulo.RADIANES, null, ctx)).valor.valor!!, 1e-12)
        assertEquals(E - 1, exito(Integrar.definida("exp(x)", "x", 0.0, 1.0, Supuestos(), ModoAngulo.RADIANES, null, ctx)).valor.valor!!, 1e-12)
        CasosDeEscala.paraCadaEscala { s ->
            val v = exito(Integrar.definida("x", "x", 0.0, s, Supuestos(), ModoAngulo.RADIANES, null, ctx)).valor.valor!!
            assertEquals(s * s / 2, v, 1e-12 * s * s)
        }
        // una primitiva que no está definida en todo el intervalo: no se aplica Barrow
        assertIs<Resultado.Fallo>(Integrar.definida("1/x", "x", -1.0, 1.0, Supuestos(), ModoAngulo.RADIANES, null, ctx))
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Integrar.primitiva("x", "2x", Supuestos(), ModoAngulo.RADIANES, null, ctx)).error)
        assertTrue(abs(1.0) > 0)
    }
}
