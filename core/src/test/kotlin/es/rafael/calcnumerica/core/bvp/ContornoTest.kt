package es.rafael.calcnumerica.core.bvp

import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ContornoTest {

    private fun exito(r: Resultado<SolucionContorno>): SolucionContorno {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun lineal(p: (Double) -> Double, q: (Double) -> Double, r: (Double) -> Double) = EcuacionLineal({ p(it) }, { q(it) }, { r(it) })

    /** y″ = g(t, y, y′) como sistema, escrito con el analizador de EDO. */
    private fun g(texto: String) = (ParserSistema.analizar("y'' = $texto", Contexto()) as Analizado.Ok).valor

    private fun fallo(r: Resultado<SolucionContorno>) = assertIs<Resultado.Fallo>(r).error

    // ---------- referencias del plan ----------

    @Test
    fun `y'' = -y con y(0) = 0 e y(pi-2) = 1 vale 0,7071067812 en pi-4`() {
        val p = ProblemaContorno(0.0, Math.PI / 2, Condicion.dirichlet(0.0), Condicion.dirichlet(1.0))
        val df = exito(DiferenciasFinitas.resolver(lineal({ 0.0 }, { -1.0 }, { 0.0 }), p, 1000, doubleArrayOf(Math.PI / 4)))
        assertCercano(0.7071067812, df.valores[0], tolRel = 1e-6)
        val d = exito(Disparo.resolver(g("-y"), p, 200, doubleArrayOf(Math.PI / 4)))
        assertCercano(0.7071067812, d.valores[0], tolRel = 1e-8)
        assertCercano(1.0, d.parametroAjustado!!, tolRel = 1e-8) // y′(0) = 1 (y = sin t)
        assertEquals("y′(a)", d.nombreParametro)
    }

    @Test
    fun `y'' = 2 con y'(0) = 0 e y(1) = 1 vale 0,25 en 0,5`() {
        val p = ProblemaContorno(0.0, 1.0, Condicion.neumann(0.0), Condicion.dirichlet(1.0))
        // la solución es t²: las diferencias de 2.º orden la dan exacta (salvo redondeo)
        assertEquals(0.25, exito(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { 2.0 }), p, 10, doubleArrayOf(0.5))).valores[0], 1e-12)
        val d = exito(Disparo.resolver(g("2"), p, 100, doubleArrayOf(0.5)))
        assertEquals(0.25, d.valores[0], 1e-9)
        assertEquals(0.0, d.parametroAjustado!!, 1e-9) // y(0) = 0
        assertEquals("y(a)", d.nombreParametro)
    }

    @Test
    fun `y'' = 0 con y(0) = 0 e y(1) + y'(1) = 2 vale 0,5 en 0,5`() {
        val p = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.robin(1.0, 1.0, 2.0))
        assertEquals(0.5, exito(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { 0.0 }), p, 10, doubleArrayOf(0.5))).valores[0], 1e-12)
        assertEquals(0.5, exito(Disparo.resolver(g("0"), p, 100, doubleArrayOf(0.5))).valores[0], 1e-9)
    }

    @Test
    fun `Neumann-Neumann incompatible y sin unicidad se detectan en los dos metodos`() {
        val nn = ProblemaContorno(0.0, 1.0, Condicion.neumann(0.0), Condicion.neumann(0.0))
        val incompatible = listOf(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { 1.0 }), nn, 100), Disparo.resolver(g("1"), nn, 100))
        for (r in incompatible) {
            val e = fallo(r)
            assertIs<ErrorNumerico.ProblemaIncompatible>(e)
            assertTrue(e.mensaje.contains("incompatible"), e.mensaje)
        }
        val noUnica = listOf(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { 0.0 }), nn, 100), Disparo.resolver(g("0"), nn, 100))
        for (r in noUnica) {
            val e = fallo(r)
            assertIs<ErrorNumerico.SinUnicidad>(e)
            assertTrue(e.mensaje.contains("unicidad"), e.mensaje)
        }
        // compatible pero sin unicidad: y'' = 1 con y'(0) = 0, y'(1) = 1 (∫1 = 1)
        val e = fallo(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { 1.0 }), ProblemaContorno(0.0, 1.0, Condicion.neumann(0.0), Condicion.neumann(1.0)), 100))
        assertTrue(e.mensaje.contains("unicidad"), e.mensaje)
    }

    // ---------- las 9 combinaciones con solución fabricada ----------

    /** y = e^(t/2)·cos t + t en [0,2; 1,7] y y″ = t·y′ + 2y + r(t). */
    private fun y(t: Double) = exp(t / 2) * cos(t) + t
    private fun dy(t: Double) = exp(t / 2) * (0.5 * cos(t) - sin(t)) + 1
    private fun d2y(t: Double) = exp(t / 2) * (0.25 * cos(t) - sin(t) - cos(t))
    private val fabricada = lineal({ it }, { 2.0 }, { t -> d2y(t) - t * dy(t) - 2 * y(t) })
    private val a = 0.2
    private val b = 1.7

    private fun condicion(tipo: Int, t: Double): Condicion = when (tipo) {
        0 -> Condicion.dirichlet(y(t))
        1 -> Condicion.neumann(dy(t))
        else -> Condicion.robin(2.0, -1.5, 2 * y(t) - 1.5 * dy(t))
    }

    @Test
    fun `las 9 combinaciones de condiciones con diferencias finitas tienen orden 2`() {
        for (ia in 0..2) for (ib in 0..2) {
            val p = ProblemaContorno(a, b, condicion(ia, a), condicion(ib, b))
            fun error(n: Int): Double {
                val s = exito(DiferenciasFinitas.resolver(fabricada, p, n))
                return s.t.indices.maxOf { abs(s.y[it] - y(s.t[it])) }
            }
            val e1 = error(40)
            val e2 = error(80)
            val orden = ln(e1 / e2) / ln(2.0)
            assertTrue(abs(orden - 2) < 0.2, "condiciones ($ia, $ib): orden observado $orden")
            assertTrue(e2 < 1e-3, "condiciones ($ia, $ib): error $e2")
        }
    }

    @Test
    fun `las 9 combinaciones de condiciones con disparo`() {
        val sistema = es.rafael.calcnumerica.core.ode.SistemaEdo(listOf("y", "y′")) { t, v, d ->
            d[0] = v[1]
            d[1] = t * v[1] + 2 * v[0] + (d2y(t) - t * dy(t) - 2 * y(t))
        }
        for (ia in 0..2) for (ib in 0..2) {
            val p = ProblemaContorno(a, b, condicion(ia, a), condicion(ib, b))
            val s = exito(Disparo.resolver(sistema, p, 100))
            val peor = s.t.indices.maxOf { abs(s.y[it] - y(s.t[it])) }
            assertTrue(peor < 1e-7, "condiciones ($ia, $ib): error $peor")
            for (k in s.t.indices) assertEquals(dy(s.t[k]), s.dy[k], 1e-6)
        }
    }

    @Test
    fun `un disparo no lineal ajusta el parametro con la secante`() {
        // y'' = (3/2)·y², y(0) = 4, y(1) = 1: y = 4/(1 + t)²; tiene dos soluciones; desde y′(0) = −9 llega a la de −8
        val p = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(4.0), Condicion.dirichlet(1.0))
        val s = exito(Disparo.resolver(g("1.5*y^2"), p, 100, doubleArrayOf(0.5), estimacion = -9.0))
        assertCercano(4 / 2.25, s.valores[0], tolRel = 1e-7)
        assertCercano(-8.0, s.parametroAjustado!!, tolRel = 1e-7)
        assertTrue(s.iteraciones in 2..30)
    }

    // ---------- escala, memoria, tabla y errores ----------

    @Test
    fun `los dos metodos escalan con y`() {
        CasosDeEscala.paraCadaEscala { e ->
            val p = ProblemaContorno(0.0, Math.PI / 2, Condicion.dirichlet(0.0), Condicion.dirichlet(e))
            assertCercano(0.7071067812 * e, exito(DiferenciasFinitas.resolver(lineal({ 0.0 }, { -1.0 }, { 0.0 }), p, 1000, doubleArrayOf(Math.PI / 4))).valores[0], tolRel = 1e-6)
            assertCercano(0.7071067812 * e, exito(Disparo.resolver(g("-y"), p, 100, doubleArrayOf(Math.PI / 4))).valores[0], tolRel = 1e-8)
        }
    }

    @Test
    fun `diferencias finitas con 2e5 subintervalos en memoria lineal`() {
        val p = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(1.0))
        val t0 = System.nanoTime()
        val s = exito(DiferenciasFinitas.resolver(lineal({ 0.0 }, { -1.0 }, { 0.0 }), p, 200_000, doubleArrayOf(0.5), comprobar = false))
        assertTrue(System.nanoTime() - t0 < 3_000_000_000L)
        assertCercano(sin(0.5) / sin(1.0), s.valores[0], tolRel = 1e-7) // con N grande el redondeo crece como ε·N²
        assertEquals(200_001, s.t.size)
    }

    @Test
    fun `la solucion da tabla, funcion tabulada, el error estimado con 2N y avisa del valor propio`() {
        val p = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(1.0))
        val r = assertIs<Resultado.Exito<SolucionContorno>>(DiferenciasFinitas.resolver(lineal({ 0.0 }, { -1.0 }, { 0.0 }), p, 50))
        val est = assertNotNull(r.errorEstimado?.absoluto)
        val real = r.valor.t.indices.maxOf { abs(r.valor.y[it] - sin(r.valor.t[it]) / sin(1.0)) }
        assertTrue(est in real / 3..real * 3, "estimado $est, real $real")
        val salidas = r.valor.salidas()
        val tabla = salidas.map { it.valor }.filterIsInstance<Valor.Tabla>().first()
        assertEquals(listOf("t", "y", "y′"), tabla.columnas)
        val f = salidas.map { it.valor }.filterIsInstance<Valor.FuncionTabulada>().single()
        assertEquals(sin(0.37) / sin(1.0), f.evaluar(0.37)!!, 1e-5) // la del propio esquema con N = 50: O(h²)
        // y'' = −π²y con y(0) = y(1) = 0: valor propio, infinitas soluciones c·sin(πt)
        val propio = fallo(DiferenciasFinitas.resolver(lineal({ 0.0 }, { -Math.PI * Math.PI }, { 0.0 }), ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(0.0)), 1000))
        assertTrue(propio.mensaje.contains("unicidad") || propio.mensaje.contains("valor propio"), propio.mensaje)
    }

    @Test
    fun `datos no validos son errores tipados`() {
        val ok = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(1.0))
        val lin = lineal({ 0.0 }, { 0.0 }, { 0.0 })
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(DiferenciasFinitas.resolver(lin, ok, 1)))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(DiferenciasFinitas.resolver(lin, ProblemaContorno(1.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(1.0)), 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(DiferenciasFinitas.resolver(lin, ProblemaContorno(0.0, 1.0, Condicion.robin(0.0, 0.0, 1.0), Condicion.dirichlet(1.0)), 10)))
        assertIs<ErrorNumerico.FuncionNoDefinida>(fallo(DiferenciasFinitas.resolver(lineal({ 0.0 }, { 0.0 }, { t -> ln(t - 0.5) }), ok, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Disparo.resolver(g("y"), ok, 1)))
    }
}
