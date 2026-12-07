package es.rafael.calcnumerica.core.quad

import java.lang.Math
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
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.IntegralReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasIntegrales
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

private val REGLAS = listOf(
    MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO,
    MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_GAUSS_LEGENDRE5,
)

private fun integrar(m: MetodoId, g: FuncionEscalar, a: Double, b: Double, n: Int) = Compuestas.integrar(m, g, a, b, n, ctx())

private fun Resultado<Integral>.valor(): Double = assertIs<Resultado.Exito<Integral>>(this, toString()).valor.valor

/** SPEC §6: reglas simples y compuestas (rectángulos, punto medio, trapecio, Simpson 1/3 y 3/8, Gauss-Legendre 5). */
class CompuestasTest {
    @Test
    fun `valores a mano de x cuadrado en 0 a 1`() {
        val x2 = f { it * it }
        assertEquals(0.5, integrar(MetodoId.INTEG_TRAPECIO, x2, 0.0, 1.0, 1).valor(), 1e-16)
        assertEquals(0.375, integrar(MetodoId.INTEG_TRAPECIO, x2, 0.0, 1.0, 2).valor(), 1e-16)
        assertEquals(0.25, integrar(MetodoId.INTEG_PUNTO_MEDIO, x2, 0.0, 1.0, 1).valor(), 1e-16)
        assertEquals(14.0 / 64, integrar(MetodoId.INTEG_RECT_IZQUIERDO, x2, 0.0, 1.0, 4).valor(), 1e-16)
        assertEquals(30.0 / 64, integrar(MetodoId.INTEG_RECT_DERECHO, x2, 0.0, 1.0, 4).valor(), 1e-16)
        assertEquals(1.0 / 3, integrar(MetodoId.INTEG_SIMPSON_13, x2, 0.0, 1.0, 2).valor(), 1e-16)
        assertEquals(1.0 / 3, integrar(MetodoId.INTEG_SIMPSON_38, x2, 0.0, 1.0, 3).valor(), 1e-16)
        assertEquals(1.0 / 3, integrar(MetodoId.INTEG_GAUSS_LEGENDRE5, x2, 0.0, 1.0, 1).valor(), 1e-16)
    }

    @Test
    fun `cada regla es exacta hasta su grado de exactitud`() {
        // grado de exactitud: rectángulos 0, punto medio y trapecio 1, Simpson 3, Gauss-Legendre de 5 puntos 9
        val grados = mapOf(
            MetodoId.INTEG_RECT_IZQUIERDO to 0, MetodoId.INTEG_RECT_DERECHO to 0, MetodoId.INTEG_PUNTO_MEDIO to 1, MetodoId.INTEG_TRAPECIO to 1,
            MetodoId.INTEG_SIMPSON_13 to 3, MetodoId.INTEG_SIMPSON_38 to 3, MetodoId.INTEG_GAUSS_LEGENDRE5 to 9,
        )
        for ((m, grado) in grados) {
            val n = if (m == MetodoId.INTEG_SIMPSON_13) 2 else if (m == MetodoId.INTEG_SIMPSON_38) 3 else 1
            for (g in 0..grado) {
                val a = -0.4
                val b = 1.7
                val esperado = (b.pow(g + 1) - a.pow(g + 1)) / (g + 1)
                assertEquals(esperado, integrar(m, f { it.pow(g) }, a, b, n).valor(), 1e-13 * (1 + abs(esperado)), "$m grado $g")
            }
        }
    }

    @Test
    fun `el orden observado de cada regla es el teorico (e^x en 0 a 1, n y 2n)`() {
        val orden = mapOf(
            MetodoId.INTEG_RECT_IZQUIERDO to 1.0, MetodoId.INTEG_RECT_DERECHO to 1.0, MetodoId.INTEG_PUNTO_MEDIO to 2.0, MetodoId.INTEG_TRAPECIO to 2.0,
            MetodoId.INTEG_SIMPSON_13 to 4.0, MetodoId.INTEG_SIMPSON_38 to 4.0,
        )
        val exacto = Math.E - 1
        for ((m, p) in orden) {
            val n = if (m == MetodoId.INTEG_SIMPSON_38) 6 else 8
            val e1 = abs(integrar(m, f { exp(it) }, 0.0, 1.0, n).valor() - exacto)
            val e2 = abs(integrar(m, f { exp(it) }, 0.0, 1.0, 2 * n).valor() - exacto)
            assertEquals(p, ln(e1 / e2) / ln(2.0), 0.1, "$m")
        }
        // Gauss-Legendre de 5 puntos: orden 10 (con e^(5x) para que el error se vea sobre el redondeo)
        val g = f { exp(5 * it) }
        val ex = (exp(5.0) - 1) / 5
        val e1 = abs(integrar(MetodoId.INTEG_GAUSS_LEGENDRE5, g, 0.0, 1.0, 1).valor() - ex)
        val e2 = abs(integrar(MetodoId.INTEG_GAUSS_LEGENDRE5, g, 0.0, 1.0, 2).valor() - ex)
        assertEquals(10.0, ln(e1 / e2) / ln(2.0), 1.0, "GL5: $e1 → $e2")
    }

    @Test
    fun `los limites al reves cambian el signo y los iguales dan cero`() {
        for (m in REGLAS) {
            val n = if (m == MetodoId.INTEG_SIMPSON_13) 4 else if (m == MetodoId.INTEG_SIMPSON_38) 6 else 4
            val adelante = integrar(m, f { sin(it) }, 0.0, 2.0, n).valor()
            assertEquals(-adelante, integrar(m, f { sin(it) }, 2.0, 0.0, n).valor(), 1e-15, "$m")
            assertEquals(0.0, integrar(m, f { sin(it) }, 1.0, 1.0, n).valor(), 0.0, "$m")
        }
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8`() {
        for (m in REGLAS) {
            val n = if (m == MetodoId.INTEG_SIMPSON_38) 12 else 16
            val base = integrar(m, f { sin(it) }, 0.0, 3.0, n).valor()
            for (k in listOf(1e-8, 1e8)) assertEquals(k * base, integrar(m, f { k * sin(it) }, 0.0, 3.0, n).valor(), abs(k) * 1e-14, "$m k=$k")
        }
    }

    @Test
    fun `el resultado cumple el contrato comun con error estimado y tabla de convergencia`() {
        val e = assertIs<Resultado.Exito<Integral>>(integrar(MetodoId.INTEG_TRAPECIO, f { exp(it) }, 0.0, 1.0, 8))
        assertEquals(MetodoId.INTEG_TRAPECIO, e.metodo)
        assertTrue(e.evaluaciones >= 9 + 17)
        val real = abs(e.valor.valor - (Math.E - 1))
        val estimado = e.errorEstimado!!.absoluto!!
        assertTrue(estimado in real / 2..real * 2, "estimado $estimado, real $real")
        assertEquals(listOf("n", "I(n)", "diferencia", "orden"), e.traza!!.columnas)
        assertEquals(1.0, e.traza.filas[0][0])
        assertEquals(2.0, e.traza.filas[1][0])
        assertTrue(e.traza.filas.size >= 8)
        assertTrue(abs(e.traza.filas[6][3] - 2.0) < 0.1, "orden observado en la tabla: ${e.traza.filas[6][3]}")
        assertEquals("Integral", e.valor.salidas()[0].nombre)
    }

    @Test
    fun `un integrando poco suave se avisa porque el orden observado no es el teorico`() {
        val e = assertIs<Resultado.Exito<Integral>>(integrar(MetodoId.INTEG_TRAPECIO, f { it.pow(0.25) }, 0.0, 1.0, 16))
        assertTrue(e.avisos.any { "convergencia observado" in it.mensaje }, e.avisos.map { it.mensaje }.toString())
        val suave = assertIs<Resultado.Exito<Integral>>(integrar(MetodoId.INTEG_TRAPECIO, f { exp(it) }, 0.0, 1.0, 16))
        assertTrue(suave.avisos.none { "convergencia observado" in it.mensaje })
    }

    @Test
    fun `valida n los limites y los multiplos de cada regla`() {
        fun invalido(r: Resultado<Integral>) = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        val g = f { it }
        for (m in REGLAS) invalido(integrar(m, g, 0.0, 1.0, 0))
        invalido(integrar(MetodoId.INTEG_TRAPECIO, g, 0.0, 1.0, -3))
        invalido(integrar(MetodoId.INTEG_TRAPECIO, g, 0.0, 1.0, 20_000_000))
        assertTrue("par" in invalido(integrar(MetodoId.INTEG_SIMPSON_13, g, 0.0, 1.0, 3)).motivo)
        assertTrue("múltiplo de 3" in invalido(integrar(MetodoId.INTEG_SIMPSON_38, g, 0.0, 1.0, 4)).motivo)
        invalido(integrar(MetodoId.INTEG_TRAPECIO, g, Double.NaN, 1.0, 4))
        invalido(integrar(MetodoId.INTEG_TRAPECIO, g, 0.0, Double.POSITIVE_INFINITY, 4))
        assertIs<IllegalArgumentException>(runCatching { integrar(MetodoId.BRENT, g, 0.0, 1.0, 4) }.exceptionOrNull())
    }

    @Test
    fun `una funcion no definida en un nodo es un fallo tipado y los metodos abiertos no tocan los extremos`() {
        // 1/x en [0, 1]: los rectángulos y el trapecio evalúan en 0 (infinito); el punto medio y Gauss-Legendre no
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(integrar(MetodoId.INTEG_TRAPECIO, f { 1 / it }, 0.0, 1.0, 4)).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(integrar(MetodoId.INTEG_RECT_IZQUIERDO, f { 1 / it }, 0.0, 1.0, 4)).error)
        val e = integrar(MetodoId.INTEG_PUNTO_MEDIO, f { ln(it) }, 0.0, 1.0, 100).valor() // ∫ ln x = −1, converge lento
        assertEquals(-1.0, e, 0.05)
        assertEquals(-1.0, integrar(MetodoId.INTEG_GAUSS_LEGENDRE5, f { ln(it) }, 0.0, 1.0, 50).valor(), 0.02)
    }

    @Test
    fun `respeta el limite de evaluaciones y se puede cancelar`() {
        val c = ContextoLimitado(Limites(500L, 30_000L, 1_000_000L))
        val r = ejecutarProtegido(Trabajo { cc -> Compuestas.integrar(MetodoId.INTEG_TRAPECIO, f { sin(it) }, 0.0, 1.0, 100_000, cc) }, c)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `una integral con la regla compuesta de muchos paneles es exacta hasta el redondeo (suma compensada)`() {
        // ∫ sin en [0, π] con 1e6 trapecios: error de truncamiento ≈ π³/(12·1e12) = 2,6e-12; el redondeo no lo empeora
        val e = integrar(MetodoId.INTEG_TRAPECIO, f { sin(it) }, 0.0, Math.PI, 1_000_000).valor()
        assertEquals(2.0, e, 5e-12)
        assertNull(null)
    }
}

/** Las 25 integrales de referencia de mpmath con la regla de Gauss-Legendre de 5 puntos compuesta. */
@RunWith(Parameterized::class)
class CompuestasReferenciasTest(private val caso: IntegralReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<IntegralReferencia> = ReferenciasIntegrales.todas()
    }

    @Test
    fun `Gauss-Legendre 5 con 400 paneles da la integral de referencia`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val g = FuncionEscalar { fr.evaluar(it) }
        val e = assertIs<Resultado.Exito<Integral>>(Compuestas.integrar(MetodoId.INTEG_GAUSS_LEGENDRE5, g, caso.a, caso.b, 400, ctx()), "$caso")
        // √x tiene derivada infinita en 0: el orden se degrada a 1,5 (error ≈ h^1,5)
        val tolerancia = if (caso.expresion == "sqrt(x)") 1e-5 else 1e-9
        assertEquals(caso.valor, e.valor.valor, tolerancia * maxOf(1.0, abs(caso.valor)), "$caso")
    }

    @Test
    fun `la regla de Simpson compuesta con 2000 paneles da la integral con el orden esperado`() {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        val g = FuncionEscalar { fr.evaluar(it) }
        val r = Compuestas.integrar(MetodoId.INTEG_SIMPSON_13, g, caso.a, caso.b, 2000, ctx())
        val e = assertIs<Resultado.Exito<Integral>>(r, "$caso")
        val tolerancia = when (caso.expresion) { "sqrt(x)" -> 1e-4; "cos(100*x)", "sin(10*x)*exp(-x)" -> 1e-8; else -> 1e-9 }
        assertEquals(caso.valor, e.valor.valor, tolerancia * maxOf(1.0, abs(caso.valor)), "$caso")
        // el error estimado cubre el error real (con un margen)
        assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13 * maxOf(1.0, abs(caso.valor)), "$caso: real ${abs(e.valor.valor - caso.valor)} frente a estimado ${e.errorEstimado.absoluto}")
        assertNull(null)
        assertTrue(Valor.Escalar(1.0).esFinito())
    }
}
