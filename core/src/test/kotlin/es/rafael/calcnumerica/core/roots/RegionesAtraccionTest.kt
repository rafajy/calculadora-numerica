package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.Puntos
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Laboratorio de raíces (SPEC §4): a qué raíz converge un método según el punto inicial. */
class RegionesAtraccionTest {
    private val cubica = f { it * it * it - it } // raíces -1, 0, 1
    private val derivada = f { 3 * it * it - 1 }
    private val p = ParametrosRaiz()

    private fun newton(g: FuncionEscalar, d: FuncionEscalar) = { x0: Double, c: ContextoCalculo -> Newton.resolver(g, d, x0, p, c) }

    private fun calcular(metodo: (Double, ContextoCalculo) -> Resultado<Raiz>, a: Double, b: Double, puntos: Int) =
        RegionesAtraccion.calcular(metodo, a, b, puntos, contexto(), "Newton")

    private fun Resultado<RegionesAtraccion>.regiones(): RegionesAtraccion = assertIs<Resultado.Exito<RegionesAtraccion>>(this, toString()).valor

    /** La raíz a la que llegó el punto inicial más cercano a [x0] (o null si no convergió). */
    private fun RegionesAtraccion.destino(x0: Double): Double? {
        val i = x0s.indices.minByOrNull { abs(x0s[it] - x0) }!!
        return indiceRaiz[i].takeIf { it >= 0 }?.let { raices[it] }
    }

    @Test
    fun `x^3 - x con Newton tiene tres raices y sus regiones de atraccion`() {
        val r = calcular(newton(cubica, derivada), -2.0, 2.0, 801).regiones()
        assertEquals(3, r.raices.size, "${r.raices.toList()}")
        assertEquals(listOf(-1.0, 0.0, 1.0), r.raices.map { Math.round(it * 1e6) / 1e6 + 0.0 })
        // |x0| < 1/√5 ≈ 0,447 converge a 0; |x0| > 1/√3 ≈ 0,577 al signo de x0
        for (x0 in listOf(-0.4, -0.2, 0.0, 0.2, 0.4)) assertEquals(0.0, r.destino(x0)!!, 1e-9, "x0=$x0")
        for (x0 in listOf(0.6, 0.8, 1.5, 2.0)) assertEquals(1.0, r.destino(x0)!!, 1e-9, "x0=$x0")
        for (x0 in listOf(-0.6, -0.8, -1.5, -2.0)) assertEquals(-1.0, r.destino(x0)!!, 1e-9, "x0=$x0")
        // desde 0,5 el primer paso cae exactamente en −1 (a mano: 0,5 − (−0,375)/(−0,25) = −1)
        assertEquals(-1.0, r.destino(0.5)!!, 1e-9)
    }

    @Test
    fun `de cada raiz se queda con el valor de menor residuo, asi el cero sale como cero`() {
        val r = calcular(newton(cubica, derivada), -2.0, 2.0, 801).regiones() // incluye x0 = 0
        assertEquals(0.0, r.raices[1], "no −1e-31")
    }

    @Test
    fun `las fracciones suman uno y son simetricas porque f es impar`() {
        val r = calcular(newton(cubica, derivada), -2.0, 2.0, 801).regiones()
        assertEquals(1.0, r.fraccionSinConvergencia + r.raices.indices.sumOf { r.fraccion(it) }, 1e-12)
        assertEquals(r.fraccion(0), r.fraccion(2), 1e-12, "−1 y 1")
        assertTrue(r.fraccion(1) in 0.2..0.3, "0 atrae ≈ 0,447·2/4 ≈ 22 %: ${r.fraccion(1)}")
    }

    @Test
    fun `un punto inicial donde el metodo se rompe cuenta como sin convergencia`() {
        val g = f { it * it - 2 }
        val r = calcular({ x0, c -> NewtonNumerico.resolver(g, x0, p, c) }, -3.0, 3.0, 61).regiones() // incluye x0 = 0 (f' = 0)
        assertEquals(2, r.raices.size)
        assertEquals(-sqrt(2.0), r.raices[0], 1e-9)
        assertEquals(sqrt(2.0), r.raices[1], 1e-9)
        assertEquals(null, r.destino(0.0), "en x0 = 0 la derivada es 0")
        assertTrue(r.fraccionSinConvergencia > 0.0)
        assertEquals(1.0 / 61, r.fraccionSinConvergencia, 1e-12)
        // por simetría de x² − 2
        assertEquals(-sqrt(2.0), r.destino(-1.0)!!, 1e-9)
        assertEquals(sqrt(2.0), r.destino(1.0)!!, 1e-9)
    }

    @Test
    fun `con una sola raiz todo converge a ella`() {
        val g = f { it - 1 }
        val r = calcular({ x0, c -> Newton.resolver(g, f { 1.0 }, x0, p, c) }, -5.0, 5.0, 50).regiones()
        assertEquals(listOf(1.0), r.raices.toList())
        assertEquals(1.0, r.fraccion(0))
        assertEquals(0.0, r.fraccionSinConvergencia)
    }

    @Test
    fun `si ningun punto converge es un fallo tipado`() {
        val g = f { it * it + 1 } // sin raíces reales
        val fallo = assertIs<Resultado.Fallo>(calcular({ x0, c -> NewtonNumerico.resolver(g, x0, ParametrosRaiz(maxIter = 20), c) }, -3.0, 3.0, 40))
        assertIs<ErrorNumerico.SinRaices>(fallo.error)
    }

    @Test
    fun `cumple el contrato comun y sus salidas son guardables`() {
        val e = assertIs<Resultado.Exito<RegionesAtraccion>>(calcular(newton(cubica, derivada), -2.0, 2.0, 101))
        assertEquals(MetodoId.REGIONES_ATRACCION, e.metodo)
        assertTrue(e.evaluaciones > 101)
        val salidas = e.valor.salidas()
        assertEquals("Raíces alcanzadas", salidas[0].nombre)
        assertEquals(3, (salidas[0].valor as Valor.Vector).tamano)
        assertEquals(e.valor.puntos, 101)
        assertEquals(listOf("x₀", "raíz", "iteraciones"), e.traza!!.columnas)
        assertEquals(101, e.traza.filas.size)
        assertTrue(e.avisos.any { "Newton" in it.mensaje })
    }

    @Test
    fun `es determinista y valida los parametros`() {
        val a = calcular(newton(cubica, derivada), -2.0, 2.0, 101).regiones()
        val b = calcular(newton(cubica, derivada), -2.0, 2.0, 101).regiones()
        assertTrue(a.indiceRaiz.contentEquals(b.indiceRaiz))
        for (r in listOf(calcular(newton(cubica, derivada), 1.0, 1.0, 50), calcular(newton(cubica, derivada), 0.0, Double.NaN, 50), calcular(newton(cubica, derivada), -1.0, 1.0, 1), calcular(newton(cubica, derivada), -1.0, 1.0, 10_000_000))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
    }

    @Test
    fun `respeta el limite de evaluaciones y se puede cancelar`() {
        val ctx = ContextoLimitado(Limites(300L, 30_000L, 1_000_000L))
        val r = ejecutarProtegido(Trabajo { c -> RegionesAtraccion.calcular(newton(cubica, derivada), -2.0, 2.0, 1000, c, "Newton") }, ctx)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `el grafico tiene un grupo de puntos por raiz y otro para lo que no converge`() {
        val r = calcular({ x0, c -> NewtonNumerico.resolver(f { it * it - 2 }, x0, p, c) }, -3.0, 3.0, 61).regiones()
        val escena = assertNotNull(GraficosRaiz.regiones(r))
        val puntos = escena.primitivas.filterIsInstance<Puntos>()
        assertEquals(3, puntos.size, "dos raíces y los que no convergen")
        assertEquals(61, puntos.sumOf { it.xs.size })
    }
}
