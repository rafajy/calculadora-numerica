package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal
import es.rafael.calcnumerica.nativa.ui.nolineales.InterpreteNoLineales
import es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.InterpreteOptimizacion
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 22D: con «Derivada: automática», Newton (Raíces), BFGS (Optimización) y Newton amortiguado (Sistemas) usan las derivadas exactas. */
class DerivadaAutomaticaModulosTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `Newton sin derivada escrita usa la exacta - es Newton, no Newton numerico, y gasta menos`() {
        val e = EntradaRaices(funcion = "x^3 - 2x - 5", metodo = MetodoId.NEWTON, x0 = "2")
        val auto = InterpreteRaices.planear(e, Contexto()).first!!.resolver(ctx) as Resultado.Exito<*>
        val num = InterpreteRaices.planear(e.copy(derivadaAutomatica = false), Contexto()).first!!.resolver(ctx) as Resultado.Exito<*>
        assertEquals(MetodoId.NEWTON, auto.metodo)
        assertEquals(MetodoId.NEWTON_NUMERICO, num.metodo)
        assertEquals(2.0945514815423265, (auto.valor as es.rafael.calcnumerica.core.roots.Raiz).x, 1e-15)
        assertTrue("${auto.evaluaciones} frente a ${num.evaluaciones}", auto.evaluaciones < num.evaluaciones)
    }

    @Test
    fun `BFGS y Newton amortiguado con derivadas exactas gastan menos evaluaciones`() {
        val o = EntradaOptimizacion(operacion = MetodoId.OPT_BFGS)
        val oa = InterpreteOptimizacion.planear(o, Contexto()).first!!.ejecutar(ctx) as Resultado.Exito<*>
        val on = InterpreteOptimizacion.planear(o.copy(derivadaAutomatica = false), Contexto()).first!!.ejecutar(ctx) as Resultado.Exito<*>
        assertTrue("${oa.evaluaciones} frente a ${on.evaluaciones}", oa.evaluaciones < on.evaluaciones)
        val n = EntradaNoLineal()
        val na = InterpreteNoLineales.planear(n, Contexto()).first!!.ejecutar(ctx) as Resultado.Exito<*>
        val nn = InterpreteNoLineales.planear(n.copy(derivadaAutomatica = false), Contexto()).first!!.ejecutar(ctx) as Resultado.Exito<*>
        assertTrue("${na.evaluaciones} frente a ${nn.evaluaciones}", na.evaluaciones < nn.evaluaciones)
        // una función sin derivada simbólica sigue con diferencias (no falla)
        val z = InterpreteOptimizacion.planear(o.copy(funcion = "(x - 1)^2 + gamma(y + 3)"), Contexto()).first!!.ejecutar(ctx)
        assertTrue(z is Resultado.Exito)
    }
}
