package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 24E (B02): ecología. Validación del fichero: Lotka–Volterra con su equilibrio (γ/δ, α/β) y la conservación del invariante. Más: el centro
 * del linealizado, el periodo de las órbitas pequeñas 2π/√(αγ), las EDO legibles, la competencia con coexistencia (fórmula) y exclusión, el ciclo
 * de Rosenzweig–MacArthur, el barrido de un parámetro, un modelo escrito a mano, la escala de las poblaciones y los errores.
 */
class EcologiaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val lv = mapOf("alfa" to 1.0, "beta" to 0.5, "gamma" to 0.75, "delta" to 0.25)

    private fun simular(m: ModeloEcologico, p: Map<String, Double>, x0: DoubleArray, t1: Double) =
        exito(Ecologia.simular(Ecologia.preparar(m, p, Contexto()).let { assertIs<es.rafael.calcnumerica.core.expr.Analizado.Ok<ProblemaEcologico>>(it).valor }, x0, t1))

    @Test
    fun `Lotka-Volterra - equilibrio, centro, invariante y ecuaciones legibles`() {
        val r = simular(ModeloEcologico.LOTKA_VOLTERRA, lv, doubleArrayOf(4.0, 1.0), 40.0)
        assertEquals(MetodoId.BIO_ECOLOGIA, r.metodo)
        val s = r.valor
        assertEquals(listOf("dx/dt = alfa*x − beta*x*y", "dy/dt = delta*x*y − gamma*y"), s.ecuaciones)
        val plano = assertNotNull(s.plano)
        val interior = plano.equilibrios.first { it.x > 0.1 && it.y > 0.1 }
        assertEquals(0.75 / 0.25, interior.x, 1e-8)
        assertEquals(1.0 / 0.5, interior.y, 1e-8)
        assertEquals(TipoEquilibrio.CENTRO, interior.tipo)
        assertTrue(plano.equilibrios.any { abs(it.x) < 1e-8 && abs(it.y) < 1e-8 && it.tipo == TipoEquilibrio.SILLA })
        // invariante V = δx − γ ln x + βy − α ln y
        val deriva = assertNotNull(s.derivaInvariante)
        assertTrue(deriva < 1e-8, "deriva $deriva")
        // órbita cerrada: los máximos de la presa son iguales
        assertTrue(s.maximos.size >= 3)
        assertTrue(s.periodica)
    }

    @Test
    fun `Lotka-Volterra - el periodo de las orbitas pequenas es 2 pi entre raiz de alfa por gamma`() {
        // muy cerca del equilibrio (3, 2)
        val s = simular(ModeloEcologico.LOTKA_VOLTERRA, lv, doubleArrayOf(3.0 * 1.001, 2.0), 60.0).valor
        val periodo = assertNotNull(s.periodo)
        assertEquals(2 * PI / sqrt(1.0 * 0.75), periodo, 1e-4)
        // lejos del equilibrio el periodo es mayor (no es lineal)
        val lejos = simular(ModeloEcologico.LOTKA_VOLTERRA, lv, doubleArrayOf(8.0, 1.0), 60.0).valor
        assertTrue(lejos.periodo!! > periodo + 0.1)
    }

    @Test
    fun `competencia - coexistencia con a12 a21 menor que 1 y exclusion si no`() {
        val p = mapOf("r1" to 1.0, "r2" to 0.8, "K1" to 100.0, "K2" to 80.0, "a12" to 0.5, "a21" to 0.4)
        val s = simular(ModeloEcologico.COMPETENCIA, p, doubleArrayOf(10.0, 10.0), 200.0).valor
        val den = 1 - 0.5 * 0.4
        val xs = (100 - 0.5 * 80) / den
        val ys = (80 - 0.4 * 100) / den
        val interior = s.plano!!.equilibrios.first { it.x > 1 && it.y > 1 }
        assertEquals(xs, interior.x, 1e-6)
        assertEquals(ys, interior.y, 1e-6)
        assertEquals(TipoEquilibrio.NODO_ESTABLE, interior.tipo)
        assertEquals(xs, s.final[0], 1e-4)
        assertEquals(ys, s.final[1], 1e-4)
        // a12 = 1,5 y a21 = 0,5 con K1 = K2: y excluye a x
        val ex = simular(ModeloEcologico.COMPETENCIA, mapOf("r1" to 1.0, "r2" to 1.0, "K1" to 100.0, "K2" to 100.0, "a12" to 1.5, "a21" to 0.5), doubleArrayOf(50.0, 50.0), 400.0).valor
        assertEquals(0.0, ex.final[0], 1e-3)
        assertEquals(100.0, ex.final[1], 1e-3)
        assertTrue(ex.plano!!.equilibrios.none { it.x > 1 && it.y > 1 })
    }

    @Test
    fun `Rosenzweig-MacArthur - foco inestable y ciclo limite (la paradoja del enriquecimiento)`() {
        val p = mapOf("r" to 1.0, "K" to 10.0, "a" to 1.0, "h" to 1.0, "e" to 0.5, "m" to 0.2)
        val s = simular(ModeloEcologico.HOLLING, p, doubleArrayOf(2.0, 1.0), 400.0).valor
        // equilibrio interior x* = m/(a(e − m h)) = 0,2/0,3
        val interior = s.plano!!.equilibrios.first { it.x > 0.1 && it.y > 0.1 }
        assertEquals(0.2 / 0.3, interior.x, 1e-7)
        assertEquals(TipoEquilibrio.FOCO_INESTABLE, interior.tipo)
        assertTrue(s.periodica, "el ciclo límite tiene máximos iguales al final")
        assertNotNull(s.periodo)
        assertNull(s.derivaInvariante) // solo Lotka–Volterra tiene el invariante
    }

    @Test
    fun `mutualismo y presa logistica`() {
        val mu = simular(ModeloEcologico.MUTUALISMO, mapOf("r1" to 1.0, "r2" to 1.0, "K1" to 50.0, "K2" to 40.0, "b12" to 0.5, "b21" to 0.25), doubleArrayOf(5.0, 5.0), 200.0).valor
        // x* = K1(1 + b12 K2/K1)/(1 − b12 b21)… = (K1 + b12 K2)/(1 − b12 b21)
        val den = 1 - 0.5 * 0.25
        assertEquals((50 + 0.5 * 40) / den, mu.final[0], 1e-4)
        assertEquals((40 + 0.25 * 50) / den, mu.final[1], 1e-4)
        val pl = simular(ModeloEcologico.PRESA_LOGISTICA, lv + ("K" to 20.0), doubleArrayOf(4.0, 1.0), 300.0).valor
        // con K la presa se estabiliza: x* = γ/δ = 3, y* = (α/β)(1 − x*/K)
        assertEquals(3.0, pl.final[0], 1e-4)
        assertEquals(2.0 * (1 - 3.0 / 20), pl.final[1], 1e-4)
        assertTrue(!pl.periodica)
    }

    @Test
    fun `modelo escrito a mano y barrido de un parametro`() {
        val p = exito(Ecologia.simular(assertIs<es.rafael.calcnumerica.core.expr.Analizado.Ok<ProblemaEcologico>>(Ecologia.escrito("x' = x - 0.5*x*y\ny' = 0.25*x*y - 0.75*y", Contexto())).valor, doubleArrayOf(3.003, 2.0), 60.0)).valor
        assertEquals(2 * PI / sqrt(0.75), p.periodo!!, 1e-3)
        assertEquals(listOf("x′ = x - 0.5*x*y", "y′ = 0.25*x*y - 0.75*y"), p.ecuaciones)
        // barrido de γ: el periodo de las órbitas pequeñas 2π/√(αγ)
        val b = exito(Ecologia.barrer(ModeloEcologico.LOTKA_VOLTERRA, lv, "gamma", 0.5, 1.0, 3, MedidaEcologica.PERIODO, null, 60.0, Contexto()))
        assertEquals(MetodoId.BIO_ECOLOGIA_BARRIDO, b.metodo)
        // en cada γ se parte del equilibrio desplazado un 0,1 %
        for (q in b.valor.puntos) assertEquals(2 * PI / sqrt(q.p), q.valor!!, 1e-3)
    }

    @Test
    fun `escala de las poblaciones - las interacciones entre s dan lo mismo escalado`() {
        CasosDeEscala.paraCadaEscala { s ->
            val p = mapOf("alfa" to 1.0, "beta" to 0.5 / s, "gamma" to 0.75, "delta" to 0.25 / s)
            val r = simular(ModeloEcologico.LOTKA_VOLTERRA, p, doubleArrayOf(4.0 * s, 1.0 * s), 30.0).valor
            val e = r.plano!!.equilibrios.first { it.x > 0.1 * s && it.y > 0.1 * s }
            assertEquals(3.0 * s, e.x, 1e-7 * s)
            assertEquals(2.0 * s, e.y, 1e-7 * s)
            val r1 = simular(ModeloEcologico.LOTKA_VOLTERRA, lv, doubleArrayOf(4.0, 1.0), 30.0).valor
            assertEquals(r1.periodo!!, r.periodo!!, 1e-6)
        }
    }

    @Test
    fun `errores`() {
        assertIs<es.rafael.calcnumerica.core.expr.Analizado.Error>(Ecologia.preparar(ModeloEcologico.LOTKA_VOLTERRA, mapOf("alfa" to 1.0), Contexto()))
        val pr = (Ecologia.preparar(ModeloEcologico.LOTKA_VOLTERRA, lv, Contexto()) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        assertIs<ErrorNumerico.ParametroInvalido>(error(Ecologia.simular(pr, doubleArrayOf(1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Ecologia.simular(pr, doubleArrayOf(1.0, -1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Ecologia.simular(pr, doubleArrayOf(1.0, 1.0), 0.0)))
        assertIs<es.rafael.calcnumerica.core.expr.Analizado.Error>(Ecologia.escrito("x' = x +", Contexto()))
    }
}

class GraficosEcologiaTest {
    @Test
    fun `las escenas de la ecologia`() {
        val pr = (Ecologia.preparar(ModeloEcologico.LOTKA_VOLTERRA, mapOf("alfa" to 1.0, "beta" to 0.5, "gamma" to 0.75, "delta" to 0.25), Contexto()) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        val s = (Ecologia.simular(pr, doubleArrayOf(4.0, 1.0), 20.0) as Resultado.Exito).valor
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosBio.series(s)!!.primitivas.size)
        assertTrue(es.rafael.calcnumerica.core.plot.GraficosBio.fases(s)!!.primitivas.size >= 5)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosBio.invariante(s)!!.primitivas.size)
    }
}
