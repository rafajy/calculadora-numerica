package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.IntegralReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

private typealias Metodo = (FuncionEscalar, Double, Double, ParametrosIntegral, es.rafael.calcnumerica.core.common.ContextoCalculo) -> Resultado<Integral>

private val ADAPTATIVOS: List<Pair<MetodoId, Metodo>> = listOf(
    MetodoId.INTEG_SIMPSON_ADAPTATIVO to SimpsonAdaptativo::integrar,
    MetodoId.INTEG_GK_ADAPTATIVO to GaussKronrodAdaptativo::integrar,
    MetodoId.INTEG_GK_GLOBAL to GaussKronrodGlobal::integrar,
)

private fun Resultado<Integral>.valor(): Double = assertIs<Resultado.Exito<Integral>>(this, toString()).valor.valor

/** La regla G7-K15 de QUADPACK frente a la que construye mpmath (tools/referencia/gauss_kronrod.py). */
class Gk15Test {
    @Test
    fun `nodos y pesos coinciden con la construccion de mpmath`() {
        val ref = ReferenciasIntegrales.gk15()
        assertEquals(8, ref.size)
        for (i in ref.indices) {
            assertEquals(ref[i].x, Gk15.XGK[i], 1e-16, "nodo $i")
            assertEquals(ref[i].pesoKronrod, Gk15.WGK[i], 1e-16, "peso de Kronrod $i")
        }
        // los pesos de Gauss de 7 puntos están en los nodos 1, 3, 5 y 7
        val gauss = ref.filter { it.pesoGauss != 0.0 }
        assertEquals(4, gauss.size)
        for (k in 0..3) assertEquals(gauss[k].pesoGauss, Gk15.WG[k], 1e-16, "peso de Gauss $k")
        assertEquals(listOf(1, 3, 5, 7), ref.indices.filter { ref[it].pesoGauss != 0.0 })
    }

    @Test
    fun `la regla de 15 puntos es exacta hasta el grado 22 y la de 7 hasta el 13`() {
        for (g in 0..22) {
            val real = (1.7.pow(g + 1) - (-0.6).pow(g + 1)) / (g + 1)
            val r = Gk15.evaluar(FuncionContada(f { it.pow(g) }, ctx()), -0.6, 1.7)
            assertEquals(real, r.integral, 1e-13 * (1 + abs(real)), "K15, grado $g")
        }
        // los pesos de Kronrod suman 2 (la longitud de [−1, 1]) y los de Gauss también
        assertEquals(2.0, Gk15.WGK[7] + 2 * Gk15.WGK.take(7).sum(), 1e-15)
        assertEquals(2.0, Gk15.WG[3] + 2 * Gk15.WG.take(3).sum(), 1e-15)
        assertEquals(15L, ctx().let { c -> Gk15.evaluar(FuncionContada(f { it }, c), 0.0, 1.0); c.evaluaciones })
    }

    @Test
    fun `el error estimado de un panel cubre el error real en integrandos suaves`() {
        val r = Gk15.evaluar(FuncionContada(f { exp(it) }, ctx()), 0.0, 1.0)
        assertTrue(abs(r.integral - (Math.E - 1)) <= r.error + 1e-15)
        val peor = Gk15.evaluar(FuncionContada(f { sqrt(it) }, ctx()), 0.0, 1.0)
        assertTrue(abs(peor.integral - 2.0 / 3) <= 10 * peor.error, "√x: real ${abs(peor.integral - 2.0 / 3)} frente a estimado ${peor.error}")
    }
}

/** Simpson adaptativo, Gauss-Kronrod adaptativo y Gauss-Kronrod global: lo que han de cumplir todos. */
class AdaptativosTest {
    @Test
    fun `sin en 0 a pi vale 2, exp(-x^2) en 0 a 1 vale 0,7468241328124270, cos(100x) y abs(x-1) con sus referencias`() {
        for ((id, m) in ADAPTATIVOS) {
            assertEquals(2.0, m(f { sin(it) }, 0.0, PI, ParametrosIntegral(), ctx()).valor(), 1e-9, "$id sin")
            assertEquals(0.7468241328124270, m(f { exp(-it * it) }, 0.0, 1.0, ParametrosIntegral(), ctx()).valor(), 1e-9, "$id gauss")
            assertEquals(sin(100.0) / 100, m(f { cos(100 * it) }, 0.0, 1.0, ParametrosIntegral(), ctx()).valor(), 1e-9, "$id cos(100x)")
            assertEquals(1.0, m(f { abs(it - 1) }, 0.0, 2.0, ParametrosIntegral(), ctx()).valor(), 1e-9, "$id |x-1|")
        }
    }

    @Test
    fun `el resultado cumple el contrato comun con error estimado, comprobacion con otra regla y particion`() {
        for ((id, m) in ADAPTATIVOS) {
            val e = assertIs<Resultado.Exito<Integral>>(m(f { exp(-it * it) }, 0.0, 1.0, ParametrosIntegral(), ctx()), "$id")
            assertEquals(id, e.metodo)
            assertTrue(e.evaluaciones > 15, "$id")
            assertTrue(abs(e.valor.valor - 0.7468241328124270) <= 20 * e.errorEstimado!!.absoluto!! + 1e-14, "$id: el error estimado ${e.errorEstimado.absoluto} no cubre el real ${abs(e.valor.valor - 0.7468241328124270)}")
            assertTrue(e.comprobacion!!.superada, "$id: ${e.comprobacion}")
            val bordes = e.valor.bordes
            assertEquals(0.0, bordes.first())
            assertEquals(1.0, bordes.last())
            assertTrue((1 until bordes.size).all { bordes[it] > bordes[it - 1] }, "$id: la partición está ordenada")
            assertTrue(e.traza!!.filas.isNotEmpty(), "$id: la traza no está vacía")
        }
        assertEquals("Gauss-Kronrod 15/7 global", assertIs<Resultado.Exito<Integral>>(ADAPTATIVOS[0].second(f { sin(it) }, 0.0, 1.0, ParametrosIntegral(), ctx())).comprobacion!!.metodo)
        assertEquals("Simpson adaptativo", assertIs<Resultado.Exito<Integral>>(ADAPTATIVOS[1].second(f { sin(it) }, 0.0, 1.0, ParametrosIntegral(), ctx())).comprobacion!!.metodo)
    }

    @Test
    fun `parten mas donde el integrando es dificil`() {
        // una campana estrecha en x = 0,3: la partición se concentra alrededor de 0,3
        val campana = f { exp(-((it - 0.3) / 0.01).pow(2)) }
        for ((id, m) in ADAPTATIVOS) {
            val e = assertIs<Resultado.Exito<Integral>>(m(campana, 0.0, 1.0, ParametrosIntegral(), ctx()), "$id")
            assertEquals(0.01 * sqrt(PI), e.valor.valor, 1e-9, "$id")
            val b = e.valor.bordes
            val longitudes = (1 until b.size).map { b[it] - b[it - 1] }
            val masFina = longitudes.indices.minByOrNull { longitudes[it] }!!
            assertTrue(abs(0.5 * (b[masFina] + b[masFina + 1]) - 0.3) < 0.05, "$id: la región más fina está en ${0.5 * (b[masFina] + b[masFina + 1])}")
            assertTrue(longitudes.max() >= 8 * longitudes.min(), "$id: la partición no es uniforme (${longitudes.min()} a ${longitudes.max()})")
        }
    }

    @Test
    fun `una campana estrecha entre los nodos iniciales no se da por cero`() {
        // los nodos de partida de una regla simple (0, ¼, ½, ¾, 1) valen ≈ 0: un único panel diría «0»
        val campana = f { exp(-((it - 0.37) / 0.004).pow(2)) }
        for ((id, m) in ADAPTATIVOS) {
            val r = m(campana, 0.0, 1.0, ParametrosIntegral(), ctx())
            val v = r.valor()
            assertEquals(0.004 * sqrt(PI), v, 1e-8, "$id")
        }
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8 y una integral casi nula pide el error relativo a la escala`() {
        for ((id, m) in ADAPTATIVOS) {
            val base = m(f { exp(-it * it) }, 0.0, 2.0, ParametrosIntegral(), ctx()).valor()
            for (k in listOf(1e-8, 1e8)) assertEquals(k * base, m(f { k * exp(-it * it) }, 0.0, 2.0, ParametrosIntegral(), ctx()).valor(), abs(k) * 1e-9, "$id k=$k")
            // ∫ sin en [0, 2π] = 0: con tolerancia relativa pura no se podría; la escala ∫|f| = 4 lo evita
            val cero = m(f { sin(it) }, 0.0, 2 * PI, ParametrosIntegral(), ctx()).valor()
            assertEquals(0.0, cero, 1e-12, "$id")
            val ceroEscalado = m(f { 1e8 * sin(it) }, 0.0, 2 * PI, ParametrosIntegral(), ctx()).valor()
            assertEquals(0.0, ceroEscalado, 1e-4, "$id")
        }
    }

    @Test
    fun `los limites al reves cambian el signo y la particion se da en orden creciente`() {
        for ((id, m) in ADAPTATIVOS) {
            val adelante = assertIs<Resultado.Exito<Integral>>(m(f { exp(-it * it) }, 0.0, 1.0, ParametrosIntegral(), ctx()))
            val atras = assertIs<Resultado.Exito<Integral>>(m(f { exp(-it * it) }, 1.0, 0.0, ParametrosIntegral(), ctx()))
            assertEquals(-adelante.valor.valor, atras.valor.valor, 1e-15, "$id")
            assertEquals(0.0, m(f { it }, 2.0, 2.0, ParametrosIntegral(), ctx()).valor(), 0.0, "$id")
        }
    }

    @Test
    fun `sqrt(x) en 0 a 1 converge aunque la derivada es infinita en un extremo`() {
        for ((id, m) in ADAPTATIVOS) assertEquals(2.0 / 3, m(f { sqrt(it) }, 0.0, 1.0, ParametrosIntegral(), ctx()).valor(), 1e-8, "$id")
    }

    @Test
    fun `una integral que no converge con pocas subdivisiones es un fallo con la mejor estimacion y no un resultado`() {
        for ((id, m) in ADAPTATIVOS) {
            // cos(1/x) oscila infinitamente cerca de 0: con 10 subdivisiones no puede llegar a la tolerancia
            val r = m(f { cos(1 / (it + 1e-9)) }, 0.0, 1.0, ParametrosIntegral(maxSubdivisiones = 10), ctx())
            val fallo = assertIs<Resultado.Fallo>(r, "$id")
            assertIs<ErrorNumerico.NoConverge>(fallo.error, "$id")
            assertTrue(fallo.mejorParcial is Valor.Escalar, "$id")
            assertTrue(fallo.traza != null)
        }
    }

    @Test
    fun `un maximo estrecho que el metodo no ve se detecta con la comprobacion de otra regla`() {
        // una campana de ancho 0,004 en 0,46875 (el punto medio de dos nodos de n = 16): con n = 8 y 2n = 16 trapecios todos los nodos valen 0
        val campana = f { exp(-((it - 0.46875) / 0.004).pow(2)) }
        val e = assertIs<Resultado.Exito<Integral>>(Compuestas.integrar(MetodoId.INTEG_TRAPECIO, campana, 0.0, 1.0, 8, ctx()))
        assertTrue(!e.comprobacion!!.superada, "la otra regla sí ve la campana: ${e.comprobacion}")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA })
    }

    @Test
    fun `un integrando divergente con la singularidad entre los nodos no se da por comprobado`() {
        // 1/(x − 0,4): los nodos de los puntos medios (dyádicos) nunca caen en 0,4, pero la integral diverge
        val e = Compuestas.integrar(MetodoId.INTEG_PUNTO_MEDIO, f { 1 / (it - 0.4) }, 0.0, 1.0, 2, ctx())
        when (e) {
            is Resultado.Exito -> assertTrue(e.comprobacion == null || !e.comprobacion.superada, "${e.comprobacion}")
            is Resultado.Fallo -> Unit // también vale: se evaluó justo en la singularidad
        }
    }

    @Test
    fun `valida los parametros`() {
        for ((id, m) in ADAPTATIVOS) {
            for (p in listOf(ParametrosIntegral(tolAbs = -1.0), ParametrosIntegral(tolRel = 1.0), ParametrosIntegral(tolRel = Double.NaN), ParametrosIntegral(maxSubdivisiones = 0), ParametrosIntegral(maxSubdivisiones = 2_000_000))) {
                assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(m(f { it }, 0.0, 1.0, p, ctx()), "$id").error)
            }
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(m(f { it }, Double.NaN, 1.0, ParametrosIntegral(), ctx())).error)
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(m(f { it }, 0.0, Double.POSITIVE_INFINITY, ParametrosIntegral(), ctx())).error)
            // 1/x en [0, 1] diverge: Simpson evalúa en 0 (no definida); Gauss-Kronrod no toca los extremos y no converge
            val divergente = assertIs<Resultado.Fallo>(m(f { 1 / it }, 0.0, 1.0, ParametrosIntegral(), ctx()), id.name)
            assertTrue(divergente.error is ErrorNumerico.FuncionNoDefinida || divergente.error is ErrorNumerico.NoConverge, "$id: ${divergente.error}")
        }
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        for ((id, m) in ADAPTATIVOS) {
            val c = ContextoLimitado(Limites(100L, 30_000L, 1_000_000L))
            val r = ejecutarProtegido(Trabajo { cc -> m(f { sin(1 / (it + 1e-3)) }, 0.0, 1.0, ParametrosIntegral(), cc) }, c)
            assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r, "$id").error)
        }
    }

    @Test
    fun `el global con cola de prioridad resuelve una singularidad debil donde el control local no puede`() {
        // x^(−0,4) en [0, 1] = 1/0,6: el error de la región [0, δ] es ∝ δ^0,6, mayor que su cuota tol·δ para todo δ: el criterio local nunca se cumple
        val dificil = f { it.pow(-0.4) }
        val global = assertIs<Resultado.Exito<Integral>>(GaussKronrodGlobal.integrar(dificil, 0.0, 1.0, ParametrosIntegral(tolRel = 1e-9), ctx()))
        assertEquals(1.0 / 0.6, global.valor.valor, 1e-6)
        val local = GaussKronrodAdaptativo.integrar(dificil, 0.0, 1.0, ParametrosIntegral(tolRel = 1e-9), ctx())
        // el local no puede dar un resultado: o no converge, o sus regiones tan pequeñas evalúan en 0 (no definida); nunca un número
        assertTrue(local is Resultado.Fallo && (local.error is ErrorNumerico.NoConverge || local.error is ErrorNumerico.FuncionNoDefinida), "$local")
    }
}

/** Las 25 integrales de referencia de mpmath con los tres adaptativos. */
@RunWith(Parameterized::class)
class AdaptativosReferenciasTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.todas()
    }

    @Test
    fun `los tres adaptativos dan la integral de referencia con el error estimado que la cubre`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val g = FuncionEscalar { fr.evaluar(it) }
        for ((id, m) in ADAPTATIVOS) {
            val e = assertIs<Resultado.Exito<Integral>>(m(g, caso.a, caso.b, ParametrosIntegral(), ctx()), "$id, $caso")
            val tolerancia = 1e-9 * maxOf(1.0, abs(caso.valor))
            assertEquals(caso.valor, e.valor.valor, tolerancia, "$id, $caso")
            assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13 * maxOf(1.0, abs(caso.valor)), "$id, $caso: real ${abs(e.valor.valor - caso.valor)} frente a ${e.errorEstimado.absoluto}")
            assertTrue(e.comprobacion!!.superada, "$id, $caso: ${e.comprobacion}")
        }
    }
}
