package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27F (PM18): optimización global (evolución diferencial, recocido simulado, enjambre de partículas) y combinatoria (húngaro,
 * transporte), QP y NNLS con sus KKT. Referencias: Rastrigin 2D → 0 en el origen; el 4×4 clásico del húngaro → 140; Powerco (Winston) → 1020.
 */
class GlobalTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private val rastrigin = FuncionMultivariable { x -> 20 + x.sumOf { it * it - 10 * cos(2 * PI * it) } }
    private val l = doubleArrayOf(-5.12, -5.12)
    private val u = doubleArrayOf(5.12, 5.12)

    @Test
    fun `rastrigin con los tres metodos globales`() {
        for (m in listOf(MetodoGlobal.EVOLUCION_DIFERENCIAL, MetodoGlobal.RECOCIDO, MetodoGlobal.ENJAMBRE)) {
            val r = assertIs<Resultado.Exito<ResultadoGlobal>>(Global.minimizar(rastrigin, l, u, m, OpcionesGlobal(semilla = 42), ctx), m.name)
            assertEquals(m.metodo, r.metodo)
            assertTrue(r.valor.f < 1e-10, "${m.name}: f = ${r.valor.f} en ${r.valor.x.toList()}")
            for (xi in r.valor.x) assertEquals(0.0, xi, 1e-6)
            // nunca se afirma que es el global
            assertTrue(r.avisos.any { "no se garantiza" in it.mensaje }, m.name)
            // la historia del mejor valor no sube
            val h = r.valor.historia
            assertTrue(h.size > 3 && (1 until h.size).all { h[it] <= h[it - 1] }, m.name)
            assertTrue(r.comprobacion!!.superada, m.name)
            // reproducible
            val r2 = Global.minimizar(rastrigin, l, u, m, OpcionesGlobal(semilla = 42), ctx) as Resultado.Exito
            assertEquals(r.valor.x.toList(), r2.valor.x.toList())
        }
    }

    @Test
    fun `escala y errores de los globales`() {
        // f·1e8 desplazada al punto (1e-8·…): mismo minimizador
        val f8 = FuncionMultivariable { x -> 1e8 * ((x[0] - 1) * (x[0] - 1) + (x[1] + 2) * (x[1] + 2)) }
        val r = Global.minimizar(f8, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), MetodoGlobal.EVOLUCION_DIFERENCIAL, OpcionesGlobal(semilla = 1), ctx) as Resultado.Exito
        assertEquals(1.0, r.valor.x[0], 1e-6); assertEquals(-2.0, r.valor.x[1], 1e-6)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Global.minimizar(rastrigin, u, l, MetodoGlobal.ENJAMBRE, OpcionesGlobal(), ctx)).error)
        assertIs<Resultado.Fallo>(Global.minimizar(FuncionMultivariable { Double.NaN }, l, u, MetodoGlobal.RECOCIDO, OpcionesGlobal(), ctx))
    }

    @Test
    fun `hungaro 4x4 conocido`() {
        val c = arrayOf(doubleArrayOf(82.0, 83.0, 69.0, 92.0), doubleArrayOf(77.0, 37.0, 49.0, 92.0), doubleArrayOf(11.0, 69.0, 5.0, 86.0), doubleArrayOf(8.0, 9.0, 98.0, 23.0))
        val r = assertIs<Resultado.Exito<Asignacion>>(Combinatoria.asignar(c, maximizar = false, ctx))
        assertEquals(MetodoId.OPT_HUNGARO, r.metodo)
        assertEquals(140.0, r.valor.coste, 0.0)
        assertEquals(listOf(2, 1, 0, 3), r.valor.columnaDeFila.toList())
        assertTrue(r.comprobacion!!.superada) // potenciales duales: certificado de optimalidad
        // maximizar y rectangular (3 trabajadores, 4 tareas)
        val m = (Combinatoria.asignar(arrayOf(doubleArrayOf(1.0, 2.0, 3.0, 4.0), doubleArrayOf(2.0, 4.0, 6.0, 8.0), doubleArrayOf(3.0, 6.0, 9.0, 12.0)), maximizar = true, ctx) as Resultado.Exito).valor
        assertEquals(12.0 + 6.0 + 2.0, m.coste, 0.0) // 3·4 + 2·3 + 1·2
        // aleatorias pequeñas frente a fuerza bruta
        val rng = es.rafael.calcnumerica.core.common.Rng(5)
        repeat(20) {
            val n = 2 + rng.siguienteInt(5)
            val a = Array(n) { DoubleArray(n) { (rng.siguienteInt(50)).toDouble() } }
            val h = (Combinatoria.asignar(a, false, ctx) as Resultado.Exito).valor.coste
            assertEquals(fuerzaBruta(a), h, 0.0)
        }
    }

    private fun fuerzaBruta(a: Array<DoubleArray>): Double {
        val n = a.size
        var mejor = Double.POSITIVE_INFINITY
        fun rec(i: Int, usadas: Int, s: Double) {
            if (i == n) { mejor = minOf(mejor, s); return }
            for (j in 0 until n) if (usadas and (1 shl j) == 0) rec(i + 1, usadas or (1 shl j), s + a[i][j])
        }
        rec(0, 0, 0.0)
        return mejor
    }

    @Test
    fun `transporte de Powerco`() {
        val c = arrayOf(doubleArrayOf(8.0, 6.0, 10.0, 9.0), doubleArrayOf(9.0, 12.0, 13.0, 7.0), doubleArrayOf(14.0, 9.0, 16.0, 5.0))
        val r = assertIs<Resultado.Exito<PlanTransporte>>(Combinatoria.transporte(c, doubleArrayOf(35.0, 50.0, 40.0), doubleArrayOf(45.0, 20.0, 30.0, 30.0), ctx))
        assertEquals(MetodoId.OPT_TRANSPORTE, r.metodo)
        assertEquals(1020.0, r.valor.coste, 1e-9)
        // filas y columnas cuadran
        for (i in 0..2) assertEquals(doubleArrayOf(35.0, 50.0, 40.0)[i], r.valor.envios[i].sum(), 1e-9)
        assertTrue(r.comprobacion!!.superada)
        // oferta mayor que demanda: sobra en origen; menor: infactible
        val sobra = (Combinatoria.transporte(c, doubleArrayOf(50.0, 50.0, 40.0), doubleArrayOf(45.0, 20.0, 30.0, 30.0), ctx) as Resultado.Exito).valor
        assertTrue(sobra.coste <= 1020.0)
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(Combinatoria.transporte(c, doubleArrayOf(10.0, 10.0, 10.0), doubleArrayOf(45.0, 20.0, 30.0, 30.0), ctx)).error)
    }

    @Test
    fun `nnls con sus kkt`() {
        val a = arrayOf(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 1.0))
        val r = assertIs<Resultado.Exito<SolucionCuadratica>>(Combinatoria.nnls(a, doubleArrayOf(2.0, -1.0, 1.0), ctx))
        assertEquals(MetodoId.OPT_NNLS, r.metodo)
        assertEquals(1.5, r.valor.x[0], 1e-14); assertEquals(0.0, r.valor.x[1], 0.0)
        assertTrue(r.comprobacion!!.superada, "${r.comprobacion}")
        // multiplicador de la cota activa: −w₂ = 1,5
        assertEquals(1.5, r.valor.multiplicadores[1], 1e-12)
    }

    @Test
    fun `qp con sus kkt`() {
        val g = doubleArrayOf(2.0, 0.0, 0.0, 2.0)
        val e = assertIs<Resultado.Exito<SolucionCuadratica>>(Combinatoria.qp(g, doubleArrayOf(0.0, 0.0), listOf(doubleArrayOf(1.0, 1.0)), doubleArrayOf(1.0), emptyList(), DoubleArray(0), ctx))
        assertEquals(MetodoId.OPT_QP, e.metodo)
        assertEquals(0.5, e.valor.x[0], 1e-12); assertEquals(0.5, e.valor.x[1], 1e-12)
        assertTrue(e.comprobacion!!.superada)
        val d = (Combinatoria.qp(g, doubleArrayOf(-2.0, -4.0), emptyList(), DoubleArray(0), listOf(doubleArrayOf(1.0, 1.0), doubleArrayOf(-1.0, 0.0), doubleArrayOf(0.0, -1.0)), doubleArrayOf(2.0, 0.0, 0.0), ctx) as Resultado.Exito)
        assertEquals(0.5, d.valor.x[0], 1e-10); assertEquals(1.5, d.valor.x[1], 1e-10)
        assertTrue(d.comprobacion!!.superada)
        assertEquals(1.0, d.valor.multiplicadores[0], 1e-9) // la de x + y ≤ 2, activa
        // infactible
        assertIs<Resultado.Fallo>(Combinatoria.qp(g, doubleArrayOf(0.0, 0.0), emptyList(), DoubleArray(0), listOf(doubleArrayOf(1.0, 0.0), doubleArrayOf(-1.0, 0.0)), doubleArrayOf(-1.0, -1.0), ctx))
        // G no definida positiva
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Combinatoria.qp(doubleArrayOf(1.0, 0.0, 0.0, -1.0), doubleArrayOf(0.0, 0.0), emptyList(), DoubleArray(0), emptyList(), DoubleArray(0), ctx)).error)
    }
}
