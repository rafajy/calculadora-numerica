package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25B (PM05): cálculo vectorial. Validación del fichero: longitud de la circunferencia unidad 2π; trabajo de (−y, x) en ella 2π = ∬ 2 dA;
 * área de la esfera unidad 4π; flujo de (x, y, z) a través de ella 4π = ∭ 3 dV; en un campo conservativo la integral no depende del camino. Más:
 * gradiente, divergencia y rotacional conocidos, Stokes en la semiesfera, la integral de línea escalar, el detector de campos no conservativos,
 * la escala y los errores.
 */
class CalculoVectorialTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private val circulo = { t: Double -> doubleArrayOf(cos(t), sin(t)) }
    private val esfera = { u: Double, v: Double -> doubleArrayOf(sin(u) * cos(v), sin(u) * sin(v), cos(u)) }
    private val disco = listOf(Limite({ _ -> 0.0 }, { _ -> 2 * PI }), Limite({ _ -> 0.0 }, { _ -> 1.0 }))
    private val bola = listOf(Limite({ _ -> 0.0 }, { _ -> 2 * PI }), Limite({ _ -> 0.0 }, { _ -> PI }), Limite({ _ -> 0.0 }, { _ -> 1.0 }))

    @Test
    fun `operadores diferenciales de campos conocidos`() {
        val f = FuncionMultivariable { x -> x[0] * x[0] * x[1] + x[2] }
        val g = CalculoVectorial.gradiente(f, doubleArrayOf(1.0, 2.0, 3.0))
        assertEquals(4.0, g[0], 1e-9); assertEquals(1.0, g[1], 1e-9); assertEquals(1.0, g[2], 1e-9)
        val campo = CampoVectorial { x -> doubleArrayOf(x[0] * x[1], x[1] * x[2], x[2] * x[0]) }
        // div = y + z + x; rot = (−y, −z, −x)
        val p = doubleArrayOf(1.0, 2.0, 3.0)
        assertEquals(6.0, CalculoVectorial.divergencia(campo, p), 1e-9)
        val r = CalculoVectorial.rotacional(campo, p)
        assertEquals(-2.0, r[0], 1e-9); assertEquals(-3.0, r[1], 1e-9); assertEquals(-1.0, r[2], 1e-9)
        // en 2D, el rotacional escalar ∂Q/∂x − ∂P/∂y de (−y, x) es 2
        assertEquals(2.0, CalculoVectorial.rotacional(CampoVectorial { x -> doubleArrayOf(-x[1], x[0]) }, doubleArrayOf(0.3, -0.7)).single(), 1e-9)
    }

    @Test
    fun `longitud de la circunferencia, trabajo de (-y, x) y Green`() {
        val l = exito(CalculoVectorial.longitud(circulo, 0.0, 2 * PI))
        assertEquals(MetodoId.CALC_VECTORIAL_LINEA, l.metodo)
        assertEquals(2 * PI, l.valor.valor, 1e-10)
        val giro = CampoVectorial { x -> doubleArrayOf(-x[1], x[0]) }
        assertEquals(2 * PI, exito(CalculoVectorial.trabajo(giro, circulo, 0.0, 2 * PI)).valor.valor, 1e-10)
        // Green: ∮ F·dr = ∬ (∂Q/∂x − ∂P/∂y) dA = ∬ 2 dA en el disco (en polares)
        val g = exito(CalculoVectorial.green(giro, circulo, 0.0, 2 * PI, disco, Coordenadas.POLARES))
        assertEquals(MetodoId.CALC_VECTORIAL_TEOREMA, g.metodo)
        assertEquals(2 * PI, g.valor.frontera, 1e-10)
        assertEquals(2 * PI, g.valor.interior, 1e-9)
        assertTrue(g.comprobacion!!.superada)
        // integral de línea escalar: ∫ (x² + y²) ds en la circunferencia = 2π
        assertEquals(2 * PI, exito(CalculoVectorial.lineaEscalar(FuncionMultivariable { x -> x[0] * x[0] + x[1] * x[1] }, circulo, 0.0, 2 * PI)).valor.valor, 1e-10)
    }

    @Test
    fun `area de la esfera, flujo radial y Gauss`() {
        val a = exito(CalculoVectorial.area(esfera, 0.0, PI, 0.0, 2 * PI))
        assertEquals(MetodoId.CALC_VECTORIAL_SUPERFICIE, a.metodo)
        assertEquals(4 * PI, a.valor.valor, 1e-9)
        assertTrue(a.comprobacion!!.superada, a.comprobacion.toString())
        val radial = CampoVectorial { x -> x.copyOf() }
        assertEquals(4 * PI, exito(CalculoVectorial.flujo(radial, esfera, 0.0, PI, 0.0, 2 * PI)).valor.valor, 1e-9)
        // Gauss: ∯ F·n dS = ∭ div F dV = ∭ 3 dV en la bola (esféricas)
        val g = exito(CalculoVectorial.gauss(radial, esfera, 0.0, PI, 0.0, 2 * PI, bola, Coordenadas.ESFERICAS)).valor
        assertEquals(4 * PI, g.frontera, 1e-9)
        assertEquals(4 * PI, g.interior, 1e-8)
    }

    @Test
    fun `Stokes en la semiesfera superior con (-y, x, 0)`() {
        val giro = CampoVectorial { x -> doubleArrayOf(-x[1], x[0], 0.0) }
        val circulo3 = { t: Double -> doubleArrayOf(cos(t), sin(t), 0.0) }
        val s = exito(CalculoVectorial.stokes(giro, esfera, 0.0, PI / 2, 0.0, 2 * PI, circulo3, 0.0, 2 * PI)).valor
        assertEquals(2 * PI, s.frontera, 1e-10)
        assertEquals(2 * PI, s.interior, 1e-8)
    }

    @Test
    fun `campo conservativo - la integral no depende del camino y el detector`() {
        // F = ∇(x²y + z) = (2xy, x², 1): de (0,0,0) a (1,1,1) vale 1·1 + 1 = 2 por cualquier camino
        val campo = CampoVectorial { x -> doubleArrayOf(2 * x[0] * x[1], x[0] * x[0], 1.0) }
        val recto = { t: Double -> doubleArrayOf(t, t, t) }
        val curvo = { t: Double -> doubleArrayOf(t * t, t * t * t, sin(PI * t / 2)) }
        assertEquals(2.0, exito(CalculoVectorial.trabajo(campo, recto, 0.0, 1.0)).valor.valor, 1e-10)
        assertEquals(2.0, exito(CalculoVectorial.trabajo(campo, curvo, 0.0, 1.0)).valor.valor, 1e-10)
        val c = exito(CalculoVectorial.conservativo(campo, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0))).valor
        assertTrue(c.conservativo, "rotacional relativo ${c.rotacionalRelativo}")
        // el potencial desde el centro de la caja: φ(p) = x²y + z
        assertEquals(1.0 * 1.0 + 1.0, c.potencial(doubleArrayOf(1.0, 1.0, 1.0))!!, 1e-10)
        assertEquals(4.0 * -1.0 + 0.5, c.potencial(doubleArrayOf(2.0, -1.0, 0.5))!!, 1e-10)
        val giro = CampoVectorial { x -> doubleArrayOf(-x[1], x[0], 0.0) }
        assertFalse(exito(CalculoVectorial.conservativo(giro, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0))).valor.conservativo)
    }

    @Test
    fun `escala - longitud y flujo de una esfera de radio s`() {
        CasosDeEscala.paraCadaEscala { s ->
            assertEquals(2 * PI * s, exito(CalculoVectorial.longitud({ t -> doubleArrayOf(s * cos(t), s * sin(t)) }, 0.0, 2 * PI)).valor.valor, 1e-10 * s)
            val esf = { u: Double, v: Double -> doubleArrayOf(s * sin(u) * cos(v), s * sin(u) * sin(v), s * cos(u)) }
            assertEquals(4 * PI * s * s, exito(CalculoVectorial.area(esf, 0.0, PI, 0.0, 2 * PI)).valor.valor, 1e-9 * s * s)
        }
    }

    @Test
    fun `errores`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(CalculoVectorial.longitud(circulo, 1.0, 1.0)).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(CalculoVectorial.longitud({ t -> doubleArrayOf(kotlin.math.ln(t), 0.0) }, -1.0, 1.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(CalculoVectorial.trabajo(CampoVectorial { x -> doubleArrayOf(x[0]) }, circulo, 0.0, 1.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(CalculoVectorial.flujo(CampoVectorial { x -> x }, { u, v -> doubleArrayOf(u, v) }, 0.0, 1.0, 0.0, 1.0)).error)
    }
}
