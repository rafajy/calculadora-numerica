package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.testutil.DerivadaReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasDerivadas
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)

/** Paso complejo (SPEC §5) frente a las derivadas primeras de referencia: precisión de máquina. */
@RunWith(Parameterized::class)
class PasoComplejoReferenciasTest(private val caso: DerivadaReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<DerivadaReferencia> = ReferenciasDerivadas.todas().filter { it.orden == 1 }
    }

    @Test
    fun `da la derivada con error relativo de unas pocas ulp`() {
        val r = PasoComplejo.derivar(caso.expresion, listOf("x"), doubleArrayOf(caso.x), 0, Contexto(), ctx())
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(r, "$caso: $r")
        assertEquals(caso.valor, e.valor.valor, 1e-13 * maxOf(1.0, abs(caso.valor)), "$caso")
        assertTrue(e.comprobacion?.superada != false, "$caso: ${e.comprobacion}")
    }
}

class PasoComplejoTest {
    private fun derivar(fuente: String, x: Double, contexto: Contexto = Contexto()) = PasoComplejo.derivar(fuente, listOf("x"), doubleArrayOf(x), 0, contexto, ctx())

    private fun valor(r: Resultado<Valor.Escalar>): Double = assertIs<Resultado.Exito<Valor.Escalar>>(r, r.toString()).valor.valor

    @Test
    fun `sin' en 0 es 1 exacto y el resultado cumple el contrato comun`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(derivar("sin(x)", 0.0))
        assertEquals(1.0, e.valor.valor, 0.0)
        assertEquals(MetodoId.DERIV_PASO_COMPLEJO, e.metodo)
        assertTrue(e.errorEstimado!!.absoluto!! < 1e-15)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.evaluaciones > 0)
    }

    @Test
    fun `gana varios ordenes a las diferencias finitas`() {
        // eˣ·sin x en x = 1: la referencia es e·(sin 1 + cos 1)
        val esperado = Math.E * (Math.sin(1.0) + cos(1.0))
        val complejo = valor(derivar("exp(x)*sin(x)", 1.0))
        val fd = valor(Derivacion.derivar(es.rafael.calcnumerica.core.roots.FuncionEscalar { Math.exp(it) * Math.sin(it) }, 1.0, ParametrosDerivada(1, Esquema.CENTRADA, 2), ctx()))
        assertEquals(esperado, complejo, 4e-16 * abs(esperado))
        assertTrue(abs(fd - esperado) > 100 * abs(complejo - esperado) || abs(complejo - esperado) == 0.0, "diferencias finitas: ${abs(fd - esperado)}; complejo: ${abs(complejo - esperado)}")
    }

    @Test
    fun `rechaza las expresiones no analiticas y dice cual es la culpable`() {
        for ((fuente, culpable) in listOf("abs(x)" to "abs", "floor(x)*x" to "floor", "max(x, 1)" to "max", "x + mod(x, 2)" to "mod", "sign(x)" to "sign", "x!" to "!", "hypot(x, 1)" to "hypot", "atan2(x, 1)" to "atan2", "re(x)" to "re")) {
            val e = assertIs<Resultado.Fallo>(derivar(fuente, 0.7), fuente)
            val error = assertIs<ErrorNumerico.ParametroInvalido>(e.error, fuente)
            assertTrue(culpable in error.motivo, "$fuente: ${error.motivo}")
        }
    }

    @Test
    fun `las funciones con corte de rama valen donde f es real y se avisa`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(derivar("sqrt(x)*ln(x)", 4.0))
        assertEquals(Math.log(4.0) / (2 * Math.sqrt(4.0)) + Math.sqrt(4.0) / 4.0, e.valor.valor, 1e-14)
        assertTrue(e.avisos.any { "corte de rama" in it.mensaje })
        // ln en un punto negativo: f no es real ahí
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(derivar("ln(x)", -1.0)).error)
    }

    @Test
    fun `derivadas parciales de varias variables`() {
        val vars = listOf("x", "y")
        val p = doubleArrayOf(2.0, 1.0)
        assertEquals(4.0, valor(PasoComplejo.derivar("x^2*y + sin(y)", vars, p, 0, Contexto(), ctx())), 1e-14) // ∂/∂x = 2xy
        assertEquals(4.0 + cos(1.0), valor(PasoComplejo.derivar("x^2*y + sin(y)", vars, p, 1, Contexto(), ctx())), 1e-14) // ∂/∂y = x² + cos y
    }

    @Test
    fun `usa las variables y funciones de la sesion y la unidad de angulo`() {
        val i = Interprete()
        i.ejecutar("a = 3; g(x) = x^2 + 1")
        assertEquals(3.0 * 2.0 * 2.0, valor(derivar("a*x^2", 2.0, i.contexto)), 1e-13)
        assertEquals(2.0 * 2.0 * Math.sin(2.0) + 5.0 * cos(2.0), valor(derivar("g(x)*sin(x)", 2.0, i.contexto)), 1e-13)
        // en grados, sin(x)' en 0 vale π/180
        val r = PasoComplejo.derivar("sin(x)", listOf("x"), doubleArrayOf(0.0), 0, Contexto(), ctx(), ModoAngulo.GRADOS)
        assertEquals(Math.PI / 180, valor(r), 1e-17)
    }

    @Test
    fun `un nombre sin definir o una sintaxis mala se senalan y no se calcula`() {
        assertIs<ErrorNumerico.NombreNoDefinido>(assertIs<Resultado.Fallo>(derivar("qwerty*x", 1.0)).error) // «zeta» es una función desde la 19D: aquí hace falta un nombre sin definir
        assertIs<ErrorNumerico.ExpresionInvalida>(assertIs<Resultado.Fallo>(derivar("x^", 1.0)).error)
    }

    @Test
    fun `valida los argumentos`() {
        val c = Contexto()
        for (r in listOf(
            PasoComplejo.derivar("x", emptyList(), doubleArrayOf(), 0, c, ctx()),
            PasoComplejo.derivar("x", listOf("x"), doubleArrayOf(1.0, 2.0), 0, c, ctx()),
            PasoComplejo.derivar("x", listOf("x"), doubleArrayOf(Double.NaN), 0, c, ctx()),
            PasoComplejo.derivar("x", listOf("x"), doubleArrayOf(1.0), 3, c, ctx()),
            PasoComplejo.derivar("x", listOf("x", "x"), doubleArrayOf(1.0, 1.0), 0, c, ctx()),
        )) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf("1e-8", "1e8")) {
            assertEquals(k.toDouble() * cos(1.0), valor(derivar("$k*sin(x)", 1.0)), k.toDouble() * 1e-15)
        }
    }
}
