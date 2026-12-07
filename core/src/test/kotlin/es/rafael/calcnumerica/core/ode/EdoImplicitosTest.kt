package es.rafael.calcnumerica.core.ode

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EdoImplicitosTest {

    private fun exito(r: Resultado<SolucionEdo>): SolucionEdo {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun sistema(texto: String): SistemaEdo = (ParserSistema.analizar(texto, Contexto()) as Analizado.Ok).valor

    /** La rígida del plan: y′ = −1000y + 3000 − 2000e^(−t), y(0) = 0. */
    private val rigida = SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = -1000 * y[0] + 3000 - 2000 * exp(-t) }
    private val exactaRigida = 3 - 2000.0 / 999 * exp(-1.0) - 997.0 / 999 * exp(-1000.0)
    private val expSin = SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = y[0] * cos(t) }

    // ---------- rigidez: referencia del plan ----------

    @Test
    fun `la rigida del plan con los implicitos llega a 2,26350 y RK4 con el mismo paso explota`() {
        assertCercano(2.26350, exactaRigida, tolRel = 1e-5)
        for ((m, tol) in listOf(MetodoId.EDO_EULER_IMPLICITO to 5e-3, MetodoId.EDO_TRAPECIO_IMPLICITO to 1e-4, MetodoId.EDO_BDF2 to 1e-4)) {
            val r = exito(Integrador.resolver(m, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(paso = 0.01)))
            assertCercano(exactaRigida, r.final()[0], tolRel = tol, mensaje = "$m")
        }
        for (m in listOf(MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO)) {
            val r = exito(Integrador.resolver(m, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-8)))
            assertCercano(exactaRigida, r.final()[0], tolRel = 1e-6, mensaje = "$m")
            assertTrue(r.pasosAceptados < 2000, "$m: ${r.pasosAceptados} pasos")
        }
        // explícito con hλ = −10: fuera de su región de estabilidad
        assertIs<Resultado.Fallo>(Integrador.resolver(MetodoId.EDO_RK4, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(paso = 0.01)))
    }

    @Test
    fun `RK45 avisa de rigidez en la rigida y no en una suave`() {
        val r = assertIs<Resultado.Exito<SolucionEdo>>(Integrador.resolver(MetodoId.EDO_RK45, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-6)))
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.RIGIDEZ }, r.avisos.toString())
        assertCercano(exactaRigida, r.valor.final()[0], tolRel = 1e-5)
        // en un intervalo largo RK45 sigue limitado por la estabilidad (h ≈ 3/1000) y BDF2 alarga el paso en cuanto la solución es suave
        val rk45Largo = exito(Integrador.resolver(MetodoId.EDO_RK45, rigida, 0.0, 10.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-6, comprobar = false)))
        val bdf = exito(Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, rigida, 0.0, 10.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-6, comprobar = false)))
        assertTrue(bdf.pasosAceptados * 3 < rk45Largo.pasosAceptados, "BDF2 ${bdf.pasosAceptados} pasos, RK45 ${rk45Largo.pasosAceptados}")
        val suave = assertIs<Resultado.Exito<SolucionEdo>>(Integrador.resolver(MetodoId.EDO_RK45, expSin, 0.0, 10.0, doubleArrayOf(1.0)))
        assertTrue(suave.avisos.none { it.codigo == CodigoAviso.RIGIDEZ }, suave.avisos.toString())
    }

    // ---------- órdenes y adaptativos ----------

    @Test
    fun `el orden observado de los implicitos de paso fijo es el teorico`() {
        val exacta = exp(sin(2.0))
        for ((m, p) in listOf(MetodoId.EDO_EULER_IMPLICITO to 1, MetodoId.EDO_TRAPECIO_IMPLICITO to 2, MetodoId.EDO_BDF2 to 2)) {
            val n = if (p == 1) 256 else 64
            fun error(pasos: Int) = abs(exito(Integrador.resolver(m, expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 2.0 / pasos, comprobar = false))).final()[0] - exacta)
            val orden = ln(error(n) / error(2 * n)) / ln(2.0)
            assertTrue(abs(orden - p) < 0.25, "$m: orden observado $orden, teórico $p")
            assertEquals(p, Integrador.orden(m))
        }
    }

    @Test
    fun `los implicitos adaptativos llegan a la tolerancia y gastan menos pasos con menos exigencia`() {
        for (m in listOf(MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO)) {
            for (rtol in doubleArrayOf(1e-4, 1e-7)) {
                val r = exito(Integrador.resolver(m, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = rtol)))
                var peor = 0.0
                for (k in r.t.indices) peor = maxOf(peor, abs(r.y[k][0] - exp(sin(r.t[k]))))
                // control del error POR PASO: en un método de orden 2 el error global va como rtol^(2/3), no como rtol
                assertTrue(peor < 10 * rtol.pow(2.0 / 3), "$m rtol $rtol: error $peor")
            }
            val grueso = exito(Integrador.resolver(m, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = 1e-4))).pasosAceptados
            val fino = exito(Integrador.resolver(m, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = 1e-7))).pasosAceptados
            assertTrue(fino > 4 * grueso, "$m: $grueso pasos con 1e-4 y $fino con 1e-7")
        }
    }

    @Test
    fun `los implicitos escalan con y`() {
        val base = exito(Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-6)))
        CasosDeEscala.paraCadaEscala { e ->
            val s = SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = -1000 * y[0] + e * (3000 - 2000 * exp(-t)) }
            for (m in listOf(MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO)) {
                val r = exito(Integrador.resolver(m, s, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-6)))
                assertCercano(exactaRigida * e, r.final()[0], tolRel = 1e-5, mensaje = "$m, escala $e")
                if (m == MetodoId.EDO_BDF2_ADAPTATIVO) assertEquals(base.pasosAceptados, r.pasosAceptados, "escala $e")
            }
            val f = exito(Integrador.resolver(MetodoId.EDO_BDF2, s, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(paso = 0.01, comprobar = false)))
            assertCercano(exactaRigida * e, f.final()[0], tolRel = 1e-4)
        }
    }

    @Test
    fun `un sistema con el Newton interno y el oscilador con BDF2`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, sistema("y'' = -y"), 0.0, Math.PI, doubleArrayOf(1.0, 0.0), OpcionesEdo(rtol = 1e-8)))
        assertCercano(-1.0, r.final()[0], tolRel = 1e-5)
        // Van der Pol rígido (μ = 1000) hasta t = 3000 con BDF2: lo que un explícito no puede en un tiempo razonable
        val vdp = exito(Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, sistema("x'' = 1000*(1 - x^2)*x' - x"), 0.0, 3000.0, doubleArrayOf(2.0, 0.0), OpcionesEdo(rtol = 1e-5)))
        assertTrue(vdp.final()[0] in -2.1..2.1)
        assertTrue(vdp.pasosAceptados < 20_000, "${vdp.pasosAceptados} pasos")
    }

    @Test
    fun `si el Newton interno no converge es un fallo tipado`() {
        // y = 1 + 0,6·y² no tiene solución real: Euler implícito con h = 0,6 desde y = 1 no puede dar el paso
        val r = Integrador.resolver(MetodoId.EDO_EULER_IMPLICITO, sistema("y' = y^2"), 0.0, 0.6, doubleArrayOf(1.0), OpcionesEdo(paso = 0.6))
        val f = assertIs<Resultado.Fallo>(r)
        assertTrue(f.error.mensaje.contains("Newton"), f.error.mensaje)
    }

    // ---------- eventos: referencia del plan ----------

    @Test
    fun `el evento y = 2 de y' = y esta en ln 2 con el residuo de g`() {
        val g = FuncionEvento { _, y -> y[0] - 2 }
        for ((m, opciones, tol) in listOf(
            Triple(MetodoId.EDO_RK45, OpcionesEdo(evento = g), 1e-8),
            Triple(MetodoId.EDO_RK4, OpcionesEdo(paso = 0.01, evento = g), 1e-7),
            Triple(MetodoId.EDO_TRAPECIO_ADAPTATIVO, OpcionesEdo(rtol = 1e-9, evento = g), 1e-6),
            Triple(MetodoId.EDO_BDF2, OpcionesEdo(paso = 0.001, evento = g), 1e-5),
        )) {
            val r = exito(Integrador.resolver(m, sistema("y' = y"), 0.0, 1.0, doubleArrayOf(1.0), opciones))
            val e = r.eventos.single()
            assertEquals(ln(2.0), e.t, tol, "$m")
            assertTrue(e.residuo <= 1e-9, "$m: residuo ${e.residuo}")
            assertEquals(2.0, e.y[0], 1e-8)
            assertEquals(1.0, r.t.last(), 0.0) // no terminal: sigue hasta t₁
        }
    }

    @Test
    fun `un evento terminal detiene la integracion y los repetidos se encuentran todos`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = y"), 0.0, 5.0, doubleArrayOf(1.0), OpcionesEdo(evento = FuncionEvento { _, y -> y[0] - 2 }, eventoTerminal = true)))
        assertEquals(ln(2.0), r.t.last(), 1e-8)
        assertEquals(2.0, r.final()[0], 1e-8)
        val o = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y'' = -y"), 0.0, 8.0, doubleArrayOf(1.0, 0.0), OpcionesEdo(evento = FuncionEvento { _, y -> y[0] })))
        assertEquals(3, o.eventos.size)
        for ((k, e) in o.eventos.withIndex()) assertEquals((2 * k + 1) * Math.PI / 2, e.t, 1e-8)
        assertTrue(o.salidas().any { it.nombre.contains("eventos") && it.valor is Valor.Tabla })
    }

    // ---------- refinamiento, comparativa, fases y tabulada ----------

    @Test
    fun `el refinamiento de malla da el orden observado de cada nivel`() {
        val r = assertIs<Resultado.Exito<RefinamientoEdo>>(Refinamiento.refinar(MetodoId.EDO_RK4, expSin, 0.0, 2.0, doubleArrayOf(1.0), 0.2, 6))
        val ordenes = r.valor.filas.mapNotNull { it.orden }
        assertEquals(4, ordenes.size)
        for (o in ordenes.drop(1)) assertEquals(4.0, o, 0.3)
        assertNotNull(r.traza)
        assertNotNull(r.errorEstimado)
        val be = assertIs<Resultado.Exito<RefinamientoEdo>>(Refinamiento.refinar(MetodoId.EDO_EULER_IMPLICITO, expSin, 0.0, 2.0, doubleArrayOf(1.0), 0.05, 5))
        assertEquals(1.0, be.valor.filas.last().orden!!, 0.15)
    }

    @Test
    fun `la comparativa pone de 2 a 4 esquemas lado a lado con su discrepancia`() {
        val r = assertIs<Resultado.Exito<ComparativaEdo>>(Comparativa.comparar(listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_RK45), expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.01)))
        val filas = r.valor.comparacion.filas
        assertEquals(3, filas.size)
        val euler = filas.first { it.metodo == MetodoId.EDO_EULER }
        val rk4 = filas.first { it.metodo == MetodoId.EDO_RK4 }
        assertTrue(euler.discrepancia!! > 100 * rk4.discrepancia!!, "Euler ${euler.discrepancia}, RK4 ${rk4.discrepancia}")
        assertIs<ErrorNumerico.ParametroInvalido>((Comparativa.comparar(listOf(MetodoId.EDO_RK4), expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.01)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Comparativa.comparar(Integrador.METODOS.take(5), expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.01)) as Resultado.Fallo).error)
    }

    @Test
    fun `la solucion se guarda como funcion tabulada que sigue a la solucion`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y'' = -y"), 0.0, 6.0, doubleArrayOf(1.0, 0.0)))
        val tabuladas = r.salidas().map { it.valor }.filterIsInstance<Valor.FuncionTabulada>()
        assertEquals(2, tabuladas.size)
        for (k in 0..60) assertEquals(cos(k * 0.1), tabuladas[0].evaluar(k * 0.1)!!, 1e-6)
        // hacia atrás: las abscisas se dan la vuelta
        val atras = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = y"), 1.0, 0.0, doubleArrayOf(Math.E)))
        val f = atras.salidas().map { it.valor }.filterIsInstance<Valor.FuncionTabulada>().single()
        assertEquals(exp(0.5), f.evaluar(0.5)!!, 1e-6)
    }

    @Test
    fun `el diagrama de fases dibuja un estado frente a otro`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y'' = -y"), 0.0, 2 * Math.PI, doubleArrayOf(1.0, 0.0)))
        val e = assertNotNull(es.rafael.calcnumerica.core.plot.GraficosEdo.fases(r, 0, 1))
        val p = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Polilinea>().single()
        for (k in p.xs.indices) assertEquals(1.0, p.xs[k] * p.xs[k] + p.ys[k] * p.ys[k], 1e-6) // la circunferencia
    }
}
