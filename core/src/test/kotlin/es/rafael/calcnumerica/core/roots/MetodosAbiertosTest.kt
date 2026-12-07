package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val PRECISA = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 200)

/** Los métodos abiertos (con derivada, numérica, de punto fijo, Halley, secante) frente a las mismas raíces de referencia. */
@RunWith(Parameterized::class)
class MetodosAbiertosTest(private val nombre: String, private val resolver: (Problema, ParametrosRaiz) -> Resultado<Raiz>) {
    class Problema(val f: (Double) -> Double, val df: (Double) -> Double, val ddf: (Double) -> Double, val x0: Double, val x1: Double)

    private val cubica = Problema({ it * it * it - 2 * it - 5 }, { 3 * it * it - 2 }, { 6 * it }, 2.0, 3.0)
    private val dottie = Problema({ cos(it) - it }, { -sin(it) - 1 }, { -cos(it) }, 1.0, 0.5)
    private val metodoEsperado get() = when (nombre) {
        "Newton" -> MetodoId.NEWTON
        "Newton numérico" -> MetodoId.NEWTON_NUMERICO
        "secante" -> MetodoId.SECANTE
        "Halley" -> MetodoId.HALLEY
        "Halley numérico" -> MetodoId.HALLEY
        else -> MetodoId.NEWTON_MODIFICADO
    }

    @Test
    fun `x cubo menos 2x menos 5 (Burden y Faires)`() {
        assertEnUlps(2.0945514815423265, resolver(cubica, PRECISA).raiz(), 16, "$nombre")
    }

    @Test
    fun `cos x menos x (punto de Dottie)`() {
        assertEnUlps(0.7390851332151607, resolver(dottie, PRECISA).raiz(), 16, nombre)
    }

    @Test
    fun `no depende de la escala de f (f por 1e-8 y por 1e8 con sus derivadas)`() {
        val x0 = resolver(cubica, PRECISA).raiz()
        for (k in listOf(1e-8, 1e8, 1e-150, 1e100)) {
            val escalado = Problema({ k * cubica.f(it) }, { k * cubica.df(it) }, { k * cubica.ddf(it) }, cubica.x0, cubica.x1)
            assertEnUlps(x0, resolver(escalado, PRECISA).raiz(), 32, "$nombre escalado por $k")
        }
    }

    @Test
    fun `devuelve error estimado, residuo, comprobacion y traza con k x f(x)`() {
        val e = resolver(cubica, ParametrosRaiz()).exito()
        assertNotNull(e.errorEstimado)
        assertTrue(e.residuo!!.relativo!! < 1e-6)
        assertTrue(e.comprobacion!!.superada)
        assertEquals(listOf("k", "x", "f(x)"), e.traza!!.columnas.take(3))
        assertEquals(metodoEsperado, e.metodo)
        assertTrue(e.iteraciones in 1..30, "iteraciones=${e.iteraciones}")
    }

    @Test
    fun `agotar las iteraciones es un fallo y nunca un exito`() {
        val fallo = resolver(cubica, ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 1)).fallo()
        assertIs<ErrorNumerico.NoConverge>(fallo.error)
        assertNotNull(fallo.mejorParcial)
    }

    @Test
    fun `una funcion no definida en el camino es un fallo tipado`() {
        val p = Problema({ ln(it) - 1.0 }, { 1 / it }, { -1 / (it * it) }, -1.0, -2.0)
        val fallo = resolver(p, ParametrosRaiz()).fallo()
        assertIs<ErrorNumerico.FuncionNoDefinida>(fallo.error)
    }

    @Test
    fun `parametros invalidos`() {
        assertIs<ErrorNumerico.ParametroInvalido>(resolver(cubica, ParametrosRaiz(maxIter = 0)).fallo().error)
        assertIs<ErrorNumerico.ParametroInvalido>(resolver(Problema(cubica.f, cubica.df, cubica.ddf, Double.NaN, Double.NaN), ParametrosRaiz()).fallo().error)
    }

    @Test
    fun `x0 ya en la raiz devuelve exacto`() {
        val e = resolver(Problema({ it - 2 }, { 1.0 }, { 0.0 }, 2.0, 2.5), ParametrosRaiz()).exito()
        assertEquals(2.0, e.valor.x)
        assertEquals(CriterioParada.Exacto, e.criterioParada)
    }

    companion object {
        private fun F(p: Problema) = FuncionEscalar { p.f(it) }
        private fun D(p: Problema) = FuncionEscalar { p.df(it) }
        private fun DD(p: Problema) = FuncionEscalar { p.ddf(it) }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun metodos(): List<Array<Any>> = listOf(
            arrayOf("Newton", { p: Problema, t: ParametrosRaiz -> Newton.resolver(F(p), D(p), p.x0, t, contexto()) }),
            arrayOf("Newton numérico", { p: Problema, t: ParametrosRaiz -> NewtonNumerico.resolver(F(p), p.x0, t, contexto()) }),
            arrayOf("secante", { p: Problema, t: ParametrosRaiz -> Secante.resolver(F(p), p.x0, p.x1, t, contexto()) }),
            arrayOf("Halley", { p: Problema, t: ParametrosRaiz -> Halley.resolver(F(p), D(p), DD(p), p.x0, t, contexto()) }),
            arrayOf("Halley numérico", { p: Problema, t: ParametrosRaiz -> Halley.resolver(F(p), null, null, p.x0, t, contexto()) }),
            arrayOf("Newton modificado", { p: Problema, t: ParametrosRaiz -> NewtonModificado.resolver(F(p), D(p), DD(p), null, p.x0, t, contexto()) }),
        )
    }
}

class RaicesMultiplesYPuntoFijoTest {
    private val triple = f { Math.pow(it - 1.0, 3.0) }
    private val dTriple = f { 3 * (it - 1.0) * (it - 1.0) }
    private val ddTriple = f { 6 * (it - 1.0) }

    // (x−1)³·eˣ: raíz triple en 1, pero NO un cubo puro (con un cubo puro el Newton modificado acierta en un solo paso y no hay orden que medir)
    private val tripleExp = f { Math.pow(it - 1.0, 3.0) * Math.exp(it) }
    private val dTripleExp = f { Math.exp(it) * (it - 1.0) * (it - 1.0) * (it + 2.0) }
    private val ddTripleExp = f { Math.exp(it) * (it - 1.0) * (it * it + 4.0 * it + 1.0) }

    /** Orden de convergencia observado p ≈ log(eₖ₊₁/eₖ) / log(eₖ/eₖ₋₁) con los errores respecto a la raíz [raiz]. */
    private fun ordenObservado(r: Resultado.Exito<Raiz>, raiz: Double): List<Double> {
        val e = r.traza!!.filas.map { abs(it[1] - raiz) }.filter { it > 1e-12 }
        return (2 until e.size).map { Math.log(e[it] / e[it - 1]) / Math.log(e[it - 1] / e[it - 2]) }
    }

    @Test
    fun `referencia del plan, (x-1)^3 con Newton modificado da 1 (de un solo paso, es un cubo puro)`() {
        val e = NewtonModificado.resolver(triple, dTriple, ddTriple, null, 2.0, ParametrosRaiz(), contexto()).exito()
        assertEquals(1.0, e.valor.x, 1e-12)
        assertTrue(e.iteraciones <= 3, "iteraciones=${e.iteraciones}")
    }

    @Test
    fun `Newton modificado converge cuadraticamente a una raiz triple (orden observado 2)`() {
        val e = NewtonModificado.resolver(tripleExp, dTripleExp, ddTripleExp, null, 2.0, ParametrosRaiz(tolAbs = 1e-13, tolRel = 1e-13), contexto()).exito()
        assertTrue(abs(e.valor.x - 1.0) < 1e-9, "x=${e.valor.x}")
        val orden = ordenObservado(e, 1.0)
        assertTrue(orden.isNotEmpty() && orden.all { it in 1.7..2.4 }, "orden observado $orden")
        assertTrue(e.iteraciones <= 10, "iteraciones=${e.iteraciones}")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA })
    }

    @Test
    fun `Newton clasico en la misma raiz triple es lineal (orden 1) y lo avisa`() {
        val e = Newton.resolver(tripleExp, dTripleExp, 2.0, ParametrosRaiz(tolAbs = 1e-10, tolRel = 1e-10), contexto()).exito()
        val orden = ordenObservado(e, 1.0)
        assertTrue(orden.takeLast(5).all { it in 0.85..1.15 }, "orden observado $orden")
        assertTrue(e.iteraciones > 25, "Newton necesita muchas más iteraciones: ${e.iteraciones}")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA }, "avisa de raíz múltiple")
    }

    @Test
    fun `con la multiplicidad conocida tambien es cuadratico y se puede dar numerica la derivada`() {
        val conocida = NewtonModificado.resolver(triple, dTriple, null, 3, 2.0, ParametrosRaiz(tolAbs = 1e-12, tolRel = 1e-12), contexto()).exito()
        assertTrue(abs(conocida.valor.x - 1.0) < 1e-9)
        assertTrue(conocida.iteraciones <= 8, "iteraciones=${conocida.iteraciones}")
        val numerico = NewtonModificado.resolver(triple, null, null, null, 2.0, ParametrosRaiz(tolAbs = 1e-6, tolRel = 1e-6), contexto()).exito()
        assertTrue(abs(numerico.valor.x - 1.0) < 1e-4)
        assertIs<ErrorNumerico.ParametroInvalido>(NewtonModificado.resolver(triple, dTriple, null, 0, 2.0, ParametrosRaiz(), contexto()).fallo().error)
    }

    @Test
    fun `punto fijo cos x converge a la raiz y su error estimado es honesto`() {
        val e = PuntoFijo.resolver(f { cos(it) }, 1.0, ParametrosRaiz(tolAbs = 1e-12, tolRel = 1e-12), contexto()).exito()
        assertTrue(abs(e.valor.x - 0.7390851332151607) < 1e-11, "x=${e.valor.x}")
        assertTrue(e.errorEstimado!!.absoluto!! >= abs(e.valor.x - 0.7390851332151607) * 0.5, "el error estimado no es optimista")
        assertEquals(MetodoId.PUNTO_FIJO, e.metodo)
        assertTrue(e.iteraciones in 20..80)
    }

    @Test
    fun `punto fijo no contractivo es un fallo, no una raiz`() {
        val fallo = PuntoFijo.resolver(f { 2 * it - 1 }, 1.1, ParametrosRaiz(maxIter = 200), contexto()).fallo()
        val e = assertIs<ErrorNumerico.NoConverge>(fallo.error)
        assertTrue("contractiva" in e.mensaje || "infinito" in e.mensaje, e.mensaje)
    }

    @Test
    fun `punto fijo de una g que cae fuera del dominio da un fallo tipado`() {
        val fallo = PuntoFijo.resolver(f { Math.sqrt(it - 2) }, 1.0, ParametrosRaiz(), contexto()).fallo()
        assertIs<ErrorNumerico.FuncionNoDefinida>(fallo.error)
    }

    @Test
    fun `Newton con derivada nula y secante horizontal dan una ruptura tipada`() {
        val sinPendiente = Newton.resolver(f { it * it - 2 }, f { 2 * it }, 0.0, ParametrosRaiz(), contexto()).fallo()
        assertIs<ErrorNumerico.RupturaMetodo>(sinPendiente.error)
        val horizontal = Secante.resolver(f { 1.0 + it * 0 }, 0.0, 1.0, ParametrosRaiz(), contexto()).fallo()
        assertIs<ErrorNumerico.RupturaMetodo>(horizontal.error)
        assertIs<ErrorNumerico.ParametroInvalido>(Secante.resolver(f { it }, 1.0, 1.0, ParametrosRaiz(), contexto()).fallo().error)
    }

    @Test
    fun `Newton divergente (atan desde x0=2) es un fallo y nunca un exito`() {
        val fallo = Newton.resolver(f { atan(it) }, f { 1 / (1 + it * it) }, 2.0, ParametrosRaiz(maxIter = 100), contexto()).fallo()
        assertTrue(fallo.error is ErrorNumerico.NoConverge || fallo.error is ErrorNumerico.FuncionNoDefinida || fallo.error is ErrorNumerico.RaizNoVerificada, "${fallo.error}")
    }

    @Test
    fun `la derivada se cuenta como evaluaciones`() {
        val g = Contada { it * it * it - 2 * it - 5 }
        val dg = Contada { 3 * it * it - 2 }
        val e = Newton.resolver(g, dg, 2.0, ParametrosRaiz(), contexto()).exito()
        assertEquals((g.llamadas + dg.llamadas).toLong(), e.evaluaciones)
    }
}
