package es.rafael.calcnumerica.core.symbolic

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.nonlinear.JacobianoCentral
import es.rafael.calcnumerica.core.nonlinear.NewtonAmortiguado
import es.rafael.calcnumerica.core.nonlinear.OpcionesNoLineales
import es.rafael.calcnumerica.core.opt.Bfgs
import es.rafael.calcnumerica.core.opt.NewtonHessiano
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.Newton
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 22D (T2): derivadas exactas en los métodos. Validación del fichero: Newton con derivada automática en x³ − 2x − 5 da la raíz de la 3A con
 * orden ≈ 2; el jacobiano exacto coincide con el central a 1e-7 y es exacto en polinomios; el gradiente de Rosenbrock es 0 EXACTO en (1, 1); las
 * referencias de la 7C y la 8A con menos evaluaciones.
 */
class DerivadaAutomaticaTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun funcion(t: String, vararg v: String) = (DerivadaAutomatica.funcion(t, v.toList(), Contexto()) as Analizado.Ok).valor
    private fun campo(vararg t: String, variables: List<String>) = (DerivadaAutomatica.campo(t.toList(), variables, Contexto()) as Analizado.Ok).valor

    @Test
    fun `Newton con la derivada automatica - la raiz de la 3A con orden 2`() {
        val f = funcion("x^3 - 2x - 5", "x")
        val r = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.roots.Raiz>>(Newton.resolver(FuncionEscalar { f.evaluar(doubleArrayOf(it)) }, f.derivada(0), 2.0, ParametrosRaiz(), ctx))
        assertEquals(2.0945514815423265, r.valor.x, 1e-15)
        // la derivada es la exacta: 3x² − 2 en 2 vale 10, sin redondeo de paso
        assertEquals(10.0, f.derivada(0).evaluar(2.0), 0.0)
        val traza = r.traza!!
        val errores = traza.filas.map { abs(it[1] - 2.0945514815423265) }.filter { it > 1e-15 }
        if (errores.size >= 3) {
            val n = errores.size
            val orden = kotlin.math.ln(errores[n - 1] / errores[n - 2]) / kotlin.math.ln(errores[n - 2] / errores[n - 3])
            assertEquals(2.0, orden, 0.3)
        }
    }

    @Test
    fun `gradiente y hessiana exactos - Rosenbrock tiene gradiente 0 exacto en 1, 1 y BFGS gasta menos`() {
        val ros = "100*(y - x^2)^2 + (1 - x)^2"
        val f = funcion(ros, "x", "y")
        assertEquals(listOf(0.0, 0.0), f.gradiente(doubleArrayOf(1.0, 1.0))!!.toList())
        // hessiana exacta en (1, 1): [[802, −400], [−400, 200]]
        assertEquals(listOf(802.0, -400.0, -400.0, 200.0), f.hessiana(doubleArrayOf(1.0, 1.0))!!.toList())
        val numerica = FuncionMultivariable { v -> 100 * (v[1] - v[0] * v[0]) * (v[1] - v[0] * v[0]) + (1 - v[0]) * (1 - v[0]) }
        val x0 = doubleArrayOf(-1.2, 1.0)
        val conNum = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.opt.ResultadoOptimizacion>>(Bfgs.minimizar(numerica, x0, ctx = ctx))
        val conExacta = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.opt.ResultadoOptimizacion>>(Bfgs.minimizar(f, x0, ctx = ctx))
        assertEquals(1.0, conExacta.valor.x[0], 1e-6)
        assertEquals(1.0, conExacta.valor.x[1], 1e-6)
        assertTrue(conExacta.evaluaciones < conNum.evaluaciones, "${conExacta.evaluaciones} frente a ${conNum.evaluaciones}")
        // Newton con la hessiana exacta, también
        val nh = assertIs<Resultado.Exito<es.rafael.calcnumerica.core.opt.ResultadoOptimizacion>>(NewtonHessiano.minimizar(f, x0, ctx = ctx))
        assertEquals(1.0, nh.valor.x[0], 1e-6)
    }

    @Test
    fun `jacobiano exacto - igual al central a 1e-7, exacto en polinomios, y la 7C con menos evaluaciones`() {
        val vars = listOf("x", "y")
        val c = campo("x^2 + y^2 - 4", "x - y", variables = vars)
        val p = doubleArrayOf(1.3, 0.7)
        val exacto = c.jacobiano(p)!!
        assertEquals(listOf(2.6, 1.4, 1.0, -1.0), exacto.aArray().toList())
        val central = JacobianoCentral.calcular(CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + v[1] * v[1] - 4, v[0] - v[1]) }, p)!!
        for (i in 0 until 4) assertEquals(central.aArray()[i], exacto.aArray()[i], 1e-7)
        // con funciones trascendentes, frente al central a 1e-7
        val t = campo("sin(x*y) + exp(y)", "x*ln(1 + y^2)", variables = vars)
        val ct = JacobianoCentral.calcular(CampoVectorial { v -> doubleArrayOf(Math.sin(v[0] * v[1]) + Math.exp(v[1]), v[0] * Math.log(1 + v[1] * v[1])) }, p)!!
        for (i in 0 until 4) assertEquals(ct.aArray()[i], t.jacobiano(p)!!.aArray()[i], 1e-7)
        // la 7C: x² + y² = 4, x = y desde (1; 0,5) → (√2, √2), con menos evaluaciones de F
        val num = CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + v[1] * v[1] - 4, v[0] - v[1]) }
        val rN = NewtonAmortiguado.resolver(num, doubleArrayOf(1.0, 0.5), OpcionesNoLineales(), ctx) as Resultado.Exito
        val rE = NewtonAmortiguado.resolver(c, doubleArrayOf(1.0, 0.5), OpcionesNoLineales(), ctx) as Resultado.Exito
        assertEquals(sqrt(2.0), rE.valor.x[0], 1e-12)
        assertTrue(rE.evaluaciones < rN.evaluaciones, "${rE.evaluaciones} frente a ${rN.evaluaciones}")
    }

    @Test
    fun `lo que no se deriva da un error y el metodo sigue con diferencias`() {
        assertIs<Analizado.Error>(DerivadaAutomatica.funcion("zeta(x) + x", listOf("x"), Contexto()))
        assertIs<Analizado.Error>(DerivadaAutomatica.campo(listOf("x", "gamma(y)"), listOf("x", "y"), Contexto()))
        // una función del usuario se deriva con su definición
        val c = Contexto()
        es.rafael.calcnumerica.core.expr.Interprete(c).ejecutar("g(t) = t^4")
        val f = (DerivadaAutomatica.funcion("g(x) + x", listOf("x"), c) as Analizado.Ok).valor
        assertEquals(33.0, f.gradiente(doubleArrayOf(2.0))!![0], 0.0)
    }
}
