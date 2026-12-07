package es.rafael.calcnumerica.core.deriv

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.DerivadaReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasDerivadas
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)

@RunWith(Parameterized::class)
class RichardsonReferenciasTest(private val caso: DerivadaReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<DerivadaReferencia> = ReferenciasDerivadas.todas()
    }

    @Test
    fun `Richardson da la derivada de referencia con un error pequeno y lo estima`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val r = Richardson.derivar(FuncionEscalar { fr.evaluar(it) }, caso.x, caso.orden, null, Richardson.NIVELES_PREDETERMINADOS, ctx())
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(r, "$caso: $r")
        val tolerancia = when (caso.orden) { 1 -> 1e-8; 2 -> 1e-6; 3 -> 1e-4; else -> 1e-3 } * maxOf(1.0, abs(caso.valor))
        assertEquals(caso.valor, e.valor.valor, tolerancia, "$caso")
        val real = abs(e.valor.valor - caso.valor)
        assertTrue(real <= 20 * e.errorEstimado!!.absoluto!! + 1e-12 * maxOf(1.0, abs(caso.valor)), "$caso: error real $real frente a estimado ${e.errorEstimado.absoluto}")
    }
}

class RichardsonTest {
    @Test
    fun `la extrapolacion gana varios ordenes de magnitud sobre la diferencia centrada con el mismo paso`() {
        val g = FuncionEscalar { exp(it) }
        val h0 = 0.5
        val simple = abs((exp(1.0 + h0) - exp(1.0 - h0)) / (2 * h0) - exp(1.0))
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Richardson.derivar(g, 1.0, 1, h0, 8, ctx()))
        val extrapolado = abs(e.valor.valor - exp(1.0))
        assertTrue(simple > 1e-2, "la diferencia centrada con h = 0,5 tiene un error de $simple")
        assertTrue(extrapolado < 1e-11, "el tablero llega a $extrapolado")
    }

    @Test
    fun `el tablero se devuelve como traza y la diagonal converge`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Richardson.derivar(FuncionEscalar { sin(it) }, 1.0, 1, 0.5, 8, ctx()))
        val t = e.traza!!
        assertEquals(listOf("k", "h", "T(k,0)"), t.columnas.take(3))
        assertEquals(0.5, t.filas[0][1])
        assertEquals(0.25, t.filas[1][1])
        assertTrue(t.filas[0][3].isNaN(), "T(0,1) no existe")
        assertEquals(MetodoId.DERIV_RICHARDSON, e.metodo)
        assertTrue(e.comprobacion!!.superada)
    }

    @Test
    fun `una funcion no derivable no se da por comprobada`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Richardson.derivar(FuncionEscalar { abs(it) }, 0.0, 1, null, 10, ctx()))
        assertTrue(!e.comprobacion!!.superada)
    }

    @Test
    fun `los primeros pasos fuera del dominio se saltan`() {
        // ln x en x = 0,1: con h = 0,25 el nodo x − h es negativo
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Richardson.derivar(FuncionEscalar { Math.log(it) }, 0.1, 1, 0.25, 12, ctx()))
        assertEquals(10.0, e.valor.valor, 1e-8)
    }

    @Test
    fun `valida los parametros y respeta los fallos de dominio`() {
        val g = FuncionEscalar { it }
        for (r in listOf(Richardson.derivar(g, Double.NaN, 1, null, 8, ctx()), Richardson.derivar(g, 1.0, 5, null, 8, ctx()), Richardson.derivar(g, 1.0, 1, -1.0, 8, ctx()), Richardson.derivar(g, 1.0, 1, null, 1, ctx()))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(Richardson.derivar(FuncionEscalar { Math.sqrt(it) }, -3.0, 1, null, 8, ctx())).error)
    }
}
