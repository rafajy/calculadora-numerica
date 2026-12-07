package es.rafael.calcnumerica.core.common

import java.lang.Math
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.ode.CampoEdo
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.opt.Bfgs
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.quad.TanhSinh
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.Newton
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Secante
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 21L: el asistente «¿qué método uso?». Referencias del plan: ∫₀¹ 1/√x → tanh-sinh; la rígida de la 10B → un implícito; x² sin cambio de
 * signo → Newton o secante; Rosenbrock → BFGS. Cada hoja del árbol da un método del nivel actual, y cada recomendación resuelve su ejemplo.
 */
class AsistenteTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun respuestas(area: AreaAsistente, codigo: Int): Map<PreguntaAsistente, Respuesta> {
        var c = codigo
        return Asistente.preguntas(area).associateWith { Respuesta.entries[(c % 3).also { c /= 3 }] }
    }

    @Test
    fun `cada hoja del arbol da un metodo del nivel actual, y nombra los mejores de un nivel superior`() {
        for (area in AreaAsistente.entries) {
            val preguntas = Asistente.preguntas(area)
            assertTrue(preguntas.size in 3..5, "$area: ${preguntas.size} preguntas")
            var total = 1
            repeat(preguntas.size) { total *= 3 }
            // el módulo del área ya pide un nivel (EDO y Optimización son de Intermedio): por debajo, el asistente ni se ve
            val minimo = Asistente.metodos(area).minOf { it.nivelMinimo }
            for (codigo in 0 until total) for (nivel in Nivel.entries.filter { it >= minimo }) {
                val r = Asistente.recomendar(area, respuestas(area, codigo), nivel)
                assertTrue(r.metodo.nivelMinimo <= nivel, "$area $nivel ${respuestas(area, codigo)}: ${r.metodo} es de ${r.metodo.nivelMinimo}")
                assertTrue(r.metodo in Asistente.metodos(area), "$area: ${r.metodo}")
                for (o in r.alternativas) {
                    assertTrue(o.metodo in Asistente.metodos(area) && o.metodo != r.metodo, "$area: alternativa ${o.metodo}")
                    assertEquals(o.metodo.nivelMinimo > nivel, o.nivelSuperior, "$area $nivel: ${o.metodo}")
                }
                assertEquals(r.alternativas.size, r.alternativas.map { it.metodo }.toSet().size)
            }
        }
    }

    @Test
    fun `integral de 1 entre raiz de x - el sondeo ve la singularidad y tanh-sinh la resuelve`() {
        val f = FuncionEscalar { 1 / sqrt(it) }
        val s = Asistente.sondearIntegral(f, 0.0, 1.0, ctx)
        assertEquals(Respuesta.SI, s.respuesta(PreguntaAsistente.QD_SINGULAR_EXTREMO))
        assertEquals(Respuesta.NO, s.respuesta(PreguntaAsistente.QD_INFINITO))
        val r = Asistente.recomendar(AreaAsistente.INTEGRALES, s.respuestas(), Nivel.AVANZADO)
        assertEquals(MetodoId.INTEG_TANH_SINH, r.metodo)
        val i = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.quad.Integral>>(TanhSinh.integrar(f, 0.0, 1.0, ParametrosIntegral(), ctx))
        assertEquals(2.0, i.valor.valor, 1e-12)
        // con el nivel Simple no se recomienda (no se ve): se nombra como alternativa de un nivel superior
        val simple = Asistente.recomendar(AreaAsistente.INTEGRALES, s.respuestas(), Nivel.SIMPLE)
        assertTrue(simple.metodo.nivelMinimo == Nivel.SIMPLE)
        assertTrue(simple.alternativas.any { it.metodo == MetodoId.INTEG_TANH_SINH && it.nivelSuperior })
        // un integrando suave no tiene nada de eso, y un límite infinito se ve en el propio intervalo
        val suave = Asistente.sondearIntegral(FuncionEscalar { exp(-it * it) }, 0.0, 1.0, ctx)
        assertEquals(Respuesta.NO, suave.respuesta(PreguntaAsistente.QD_SINGULAR_EXTREMO))
        assertEquals(Respuesta.NO, suave.respuesta(PreguntaAsistente.QD_OSCILA))
        assertEquals(MetodoId.INTEG_GK_ADAPTATIVO, Asistente.recomendar(AreaAsistente.INTEGRALES, suave.respuestas(), Nivel.SIMPLE).metodo)
        val inf = Asistente.sondearIntegral(FuncionEscalar { exp(-it) }, 0.0, Double.POSITIVE_INFINITY, ctx)
        assertEquals(MetodoId.INTEG_INFINITOS, Asistente.recomendar(AreaAsistente.INTEGRALES, inf.respuestas(), Nivel.SIMPLE).metodo)
        // muchas oscilaciones
        val osc = Asistente.sondearIntegral(FuncionEscalar { Math.cos(500 * it) }, 0.0, 1.0, ctx)
        assertEquals(Respuesta.SI, osc.respuesta(PreguntaAsistente.QD_OSCILA))
        assertEquals(MetodoId.INTEG_FILON, Asistente.recomendar(AreaAsistente.INTEGRALES, osc.respuestas(), Nivel.AVANZADO).metodo)
    }

    @Test
    fun `la rigida de la 10B - el sondeo la ve rigida y el implicito adaptativo la resuelve`() {
        val rigida = SistemaEdo(listOf("y"), campo = CampoEdo { t, y, dy -> dy[0] = -1000 * y[0] + 3000 - 2000 * exp(-t) })
        val s = Asistente.sondearEdo(rigida, 0.0, 1.0, doubleArrayOf(0.0), ctx)
        assertEquals(Respuesta.SI, s.respuesta(PreguntaAsistente.EDO_RIGIDA))
        val r = Asistente.recomendar(AreaAsistente.EDO, s.respuestas(), Nivel.INTERMEDIO)
        assertTrue(r.metodo in setOf(MetodoId.EDO_BDF2_ADAPTATIVO, MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2, MetodoId.EDO_EULER_IMPLICITO, MetodoId.EDO_TRAPECIO_IMPLICITO))
        val sol = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.ode.SolucionEdo>>(Integrador.resolver(r.metodo, rigida, 0.0, 1.0, doubleArrayOf(0.0), OpcionesEdo(rtol = 1e-8), ctx))
        assertEquals(3 - 2000.0 / 999 * exp(-1.0) - 997.0 / 999 * exp(-1000.0), sol.valor.final()[0], 1e-5)
        // una no rígida: RK45
        val suave = SistemaEdo(listOf("y"), campo = CampoEdo { _, y, dy -> dy[0] = y[0] })
        val s2 = Asistente.sondearEdo(suave, 0.0, 1.0, doubleArrayOf(1.0), ctx)
        assertEquals(Respuesta.NO, s2.respuesta(PreguntaAsistente.EDO_RIGIDA))
        assertEquals(MetodoId.EDO_RK45, Asistente.recomendar(AreaAsistente.EDO, s2.respuestas(), Nivel.INTERMEDIO).metodo)
        // la escala del intervalo cuenta: la misma ecuación en [0, 0,001] no es rígida
        assertEquals(Respuesta.NO, Asistente.sondearEdo(rigida, 0.0, 0.001, doubleArrayOf(0.0), ctx).respuesta(PreguntaAsistente.EDO_RIGIDA))
    }

    @Test
    fun `x cuadrado sin cambio de signo - secante o Newton, y resuelven`() {
        val f = FuncionEscalar { it * it }
        val s = Asistente.sondearRaices(f, -1.0, 2.0, ctx)
        assertEquals(Respuesta.NO, s.respuesta(PreguntaAsistente.RZ_CAMBIO_SIGNO))
        val sin = Asistente.recomendar(AreaAsistente.RAICES, s.respuestas() + (PreguntaAsistente.RZ_DERIVADA to Respuesta.NO), Nivel.SIMPLE)
        assertEquals(MetodoId.SECANTE, sin.metodo)
        val con = Asistente.recomendar(AreaAsistente.RAICES, s.respuestas() + (PreguntaAsistente.RZ_DERIVADA to Respuesta.SI), Nivel.SIMPLE)
        assertEquals(MetodoId.NEWTON, con.metodo)
        // raíz doble: convergen linealmente, pero convergen
        val p = ParametrosRaiz(tolAbs = 1e-8, tolRel = 0.0, maxIter = 200)
        assertTrue(abs((Secante.resolver(f, 1.0, 0.9, p, ctx) as Resultado.Exito).valor.x) < 1e-6)
        assertTrue(abs((Newton.resolver(f, FuncionEscalar { 2 * it }, 1.0, p, ctx) as Resultado.Exito).valor.x) < 1e-6)
        // con cambio de signo, Brent; y si se buscan todas, todas
        val c = Asistente.sondearRaices(FuncionEscalar { it * it * it - 2 * it - 5 }, 2.0, 3.0, ctx)
        assertEquals(Respuesta.SI, c.respuesta(PreguntaAsistente.RZ_CAMBIO_SIGNO))
        assertEquals(MetodoId.BRENT, Asistente.recomendar(AreaAsistente.RAICES, c.respuestas(), Nivel.SIMPLE).metodo)
        assertEquals(MetodoId.TODAS_LAS_RAICES, Asistente.recomendar(AreaAsistente.RAICES, mapOf(PreguntaAsistente.RZ_TODAS to Respuesta.SI), Nivel.SIMPLE).metodo)
        // sin intervalo no hay sondeo de signo
        assertEquals(Respuesta.NO_SE, Asistente.sondearRaices(f, null, null, ctx).respuesta(PreguntaAsistente.RZ_CAMBIO_SIGNO))
    }

    @Test
    fun `Rosenbrock - derivable, sin restricciones y de dos variables, BFGS, que llega a (1, 1)`() {
        val f = FuncionMultivariable { v -> 100 * (v[1] - v[0] * v[0]) * (v[1] - v[0] * v[0]) + (1 - v[0]) * (1 - v[0]) }
        val x0 = doubleArrayOf(-1.2, 1.0)
        val s = Asistente.sondearOptimizacion(f, x0, restricciones = false, cotas = false, ctx = ctx)
        assertEquals(Respuesta.SI, s.respuesta(PreguntaAsistente.OPT_DERIVABLE))
        assertEquals(Respuesta.NO, s.respuesta(PreguntaAsistente.OPT_UNA_VARIABLE))
        assertEquals(Respuesta.NO, s.respuesta(PreguntaAsistente.OPT_RESTRICCIONES))
        val r = Asistente.recomendar(AreaAsistente.OPTIMIZACION, s.respuestas(), Nivel.INTERMEDIO)
        assertEquals(MetodoId.OPT_BFGS, r.metodo)
        val m = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.opt.ResultadoOptimizacion>>(Bfgs.minimizar(f, x0, ctx = ctx))
        assertEquals(1.0, m.valor.x[0], 1e-4)
        assertEquals(1.0, m.valor.x[1], 1e-4)
        // |x| + |y| no es derivable: Nelder-Mead
        val esquina = Asistente.sondearOptimizacion(FuncionMultivariable { v -> abs(v[0]) + abs(v[1]) }, doubleArrayOf(0.0, 0.0), false, false, ctx)
        assertEquals(Respuesta.NO, esquina.respuesta(PreguntaAsistente.OPT_DERIVABLE))
        assertEquals(MetodoId.OPT_NELDER_MEAD, Asistente.recomendar(AreaAsistente.OPTIMIZACION, esquina.respuestas(), Nivel.INTERMEDIO).metodo)
        // con restricciones: SQP en Avanzado; en Intermedio el Lagrangiano, y SQP como alternativa de nivel superior
        val conR = Asistente.sondearOptimizacion(f, x0, restricciones = true, cotas = false, ctx = ctx)
        assertEquals(MetodoId.OPT_SQP, Asistente.recomendar(AreaAsistente.OPTIMIZACION, conR.respuestas(), Nivel.AVANZADO).metodo)
        val inter = Asistente.recomendar(AreaAsistente.OPTIMIZACION, conR.respuestas(), Nivel.INTERMEDIO)
        assertEquals(MetodoId.OPT_LAGRANGIANO, inter.metodo)
        assertTrue(inter.alternativas.first().let { it.metodo == MetodoId.OPT_SQP && it.nivelSuperior })
    }

    @Test
    fun `los sondeos son cancelables`() {
        val cancelado = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        assertFailsWith<InterrupcionCalculo> { Asistente.sondearRaices(FuncionEscalar { it }, -1.0, 1.0, cancelado) }
        assertFailsWith<InterrupcionCalculo> { Asistente.sondearIntegral(FuncionEscalar { it }, 0.0, 1.0, cancelado) }
        assertFailsWith<InterrupcionCalculo> { Asistente.sondearEdo(SistemaEdo(listOf("y"), campo = CampoEdo { _, y, dy -> dy[0] = y[0] }), 0.0, 1.0, doubleArrayOf(1.0), cancelado) }
        assertFailsWith<InterrupcionCalculo> { Asistente.sondearOptimizacion(FuncionMultivariable { it[0] * it[0] }, doubleArrayOf(1.0), false, false, cancelado) }
    }
}
