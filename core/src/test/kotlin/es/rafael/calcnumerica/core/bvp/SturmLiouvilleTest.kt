package es.rafael.calcnumerica.core.bvp

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 23B (M15): −(p y′)′ + q y = λ w y con diferencias conservativas y el motor de la 23A. Validación del fichero: −y″ = λy en [0, 1] Dirichlet →
 * λₙ = n²π², residuo y ortogonalidad. Más: Neumann (λ₀ = 0), Robin en cada extremo, coeficientes variables (Bessel, mpmath), el error estimado por
 * refinamiento (h, h/2, h/4) frente al real y la escala de p, q y w.
 */
class SturmLiouvilleTest {
    private val uno = { _: Double -> 1.0 }
    private val cero = { _: Double -> 0.0 }
    private fun resolver(p: ProblemaSturmLiouville, n: Int = 200, k: Int = 4) = SturmLiouville.resolver(p, n, k)
    private fun exito(r: Resultado<AutovaloresSturmLiouville>) = assertIs<Resultado.Exito<AutovaloresSturmLiouville>>(r, r.toString()).valor

    @Test
    fun `menos y segunda Dirichlet en 0 1 - n cuadrado pi cuadrado, n menos 1 nodos, raiz de 2 por seno y orden 2`() {
        val r = SturmLiouville.resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(0.0)), 400, 4)
        val e = assertIs<Resultado.Exito<AutovaloresSturmLiouville>>(r).valor
        assertEquals(MetodoId.SL_DIFERENCIAS, r.metodo)
        for (n in 1..4) {
            val exacto = n * n * PI * PI
            val real = abs(e.valores[n - 1] - exacto)
            assertTrue(real < 1e-4 * exacto, "λ$n = ${e.valores[n - 1]}")
            // el error estimado (Richardson con h, h/2, h/4) acota el real a un factor 3 de distancia
            assertTrue(real <= 3 * e.errores[n - 1] && real >= e.errores[n - 1] / 3, "λ$n: real $real, estimado ${e.errores[n - 1]}")
            assertEquals(2.0, e.ordenes[n - 1]!!, 0.05)
            assertTrue(abs(e.extrapolados[n - 1] - exacto) < real / 50, "extrapolado ${e.extrapolados[n - 1]}")
            assertEquals(n - 1, e.nodos[n - 1])
            // autofunción normalizada ∫ y² = 1, con y′(0) > 0: √2·sin(nπx)
            val y = e.funciones[n - 1]
            for (i in e.x.indices step 37) assertEquals(sqrt(2.0) * sin(n * PI * e.x[i]), y[i], 2e-4)
        }
        assertTrue(e.ortogonalidad < 1e-12)
        assertTrue(r.comprobacion!!.superada)
        // las salidas: los valores, la tabla y cada autofunción como función tabulada
        val nombres = e.salidas().map { it.nombre }
        assertTrue("valores propios" in nombres && "tabla" in nombres && "y1" in nombres && "y4" in nombres, nombres.toString())
        assertIs<Valor.FuncionTabulada>(e.salidas().first { it.nombre == "y2" }.valor)
    }

    @Test
    fun `Neumann en los dos extremos - lambda cero con autofuncion constante y luego n cuadrado pi cuadrado`() {
        val e = exito(resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, Condicion.neumann(0.0), Condicion.neumann(0.0)), 400, 3))
        assertTrue(abs(e.valores[0]) < 1e-9, "λ₀ = ${e.valores[0]}")
        assertEquals(0, e.nodos[0])
        for (v in e.funciones[0]) assertEquals(1.0, v, 1e-8)
        assertEquals(PI * PI, e.valores[1], 1e-4 * PI * PI)
        assertEquals(4 * PI * PI, e.valores[2], 1e-4 * 4 * PI * PI)
        assertEquals(1, e.nodos[1])
    }

    @Test
    fun `Robin en cada extremo frente a las raices de mpmath`() {
        // y′(0) = 0, y(1) + y′(1) = 0: √λ·tan√λ = 1
        val d = exito(resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, Condicion.neumann(0.0), Condicion.robin(1.0, 1.0, 0.0)), 400, 4))
        for (i in 0 until 4) {
            val ref = ReferenciasEspectrales.ROBIN[i]
            val real = abs(d.valores[i] - ref)
            assertTrue(real < 1e-4 * ref, "λ${i + 1} = ${d.valores[i]} frente a $ref")
            assertTrue(real <= 3 * d.errores[i], "λ${i + 1}: real $real, estimado ${d.errores[i]}")
        }
        // y′(0) = y(0) (−y + y′ = 0), y(1) = 0: tan√λ = −√λ
        val iz = exito(resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, Condicion.robin(-1.0, 1.0, 0.0), Condicion.dirichlet(0.0)), 400, 4))
        for (i in 0 until 4) assertEquals(ReferenciasEspectrales.ROBIN_IZQUIERDA[i], iz.valores[i], 1e-4 * ReferenciasEspectrales.ROBIN_IZQUIERDA[i])
    }

    @Test
    fun `coeficientes variables p igual a w igual a 1 mas x frente al cruce de Bessel`() {
        val p = { x: Double -> 1 + x }
        val e = exito(resolver(ProblemaSturmLiouville(p, cero, p, 0.0, 1.0, Condicion.dirichlet(0.0), Condicion.dirichlet(0.0)), 400, 4))
        for (i in 0 until 4) {
            val ref = ReferenciasEspectrales.BESSEL[i]
            assertEquals(ref, e.valores[i], 1e-4 * ref)
            assertTrue(abs(e.extrapolados[i] - ref) < 1e-7 * ref, "extrapolado ${e.extrapolados[i]} frente a $ref")
        }
        // ortogonalidad con el peso w: ∫ w·yᵢ·yⱼ ≈ δᵢⱼ (por la regla del trapecio, la de la discretización)
        assertTrue(e.ortogonalidad < 1e-12)
    }

    @Test
    fun `otro intervalo y la escala de p q y w`() {
        // [2, 5]: λₙ = (nπ/3)²
        val e = exito(resolver(ProblemaSturmLiouville(uno, cero, uno, 2.0, 5.0, Condicion.dirichlet(0.0), Condicion.dirichlet(0.0)), 400, 2))
        assertEquals(PI * PI / 9, e.valores[0], 1e-4)
        // p·s y q·s → λ·s; w·s → λ/s (con q ≠ 0)
        val base = exito(resolver(ProblemaSturmLiouville({ 1 + it * it }, { 3 * it }, { 2 - it }, 0.0, 1.0, Condicion.dirichlet(0.0), Condicion.robin(1.0, 2.0, 0.0)), 200, 3))
        CasosDeEscala.paraCadaEscala { s ->
            val pq = exito(resolver(ProblemaSturmLiouville({ s * (1 + it * it) }, { s * 3 * it }, { 2 - it }, 0.0, 1.0, Condicion.dirichlet(0.0), Condicion.robin(1.0, 2.0, 0.0)), 200, 3))
            val ww = exito(resolver(ProblemaSturmLiouville({ 1 + it * it }, { 3 * it }, { s * (2 - it) }, 0.0, 1.0, Condicion.dirichlet(0.0), Condicion.robin(1.0, 2.0, 0.0)), 200, 3))
            for (i in 0 until 3) {
                assertEquals(base.valores[i] * s, pq.valores[i], 1e-11 * base.valores[i] * s)
                assertEquals(base.valores[i] / s, ww.valores[i], 1e-11 * base.valores[i] / s)
                assertEquals(base.nodos[i], pq.nodos[i])
            }
        }
    }

    @Test
    fun `entradas no validas son errores tipados`() {
        val dir = Condicion.dirichlet(0.0)
        fun error(r: Resultado<AutovaloresSturmLiouville>) = (r as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver(ProblemaSturmLiouville({ it - 0.5 }, cero, uno, 0.0, 1.0, dir, dir))), "p cambia de signo")
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver(ProblemaSturmLiouville(uno, cero, { -1.0 }, 0.0, 1.0, dir, dir))), "w negativa")
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, Condicion.dirichlet(1.0), dir))), "condición no homogénea")
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver(ProblemaSturmLiouville(uno, cero, uno, 1.0, 0.0, dir, dir))), "a > b")
        assertIs<ErrorNumerico.ParametroInvalido>(error(resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, dir, dir), 16, 10)), "más autovalores que incógnitas en la malla gruesa")
        assertIs<ErrorNumerico.FuncionNoDefinida>(error(resolver(ProblemaSturmLiouville(uno, { if (it > 0.5) Double.NaN else 0.0 }, uno, 0.0, 1.0, dir, dir))))
        // N que no es múltiplo de 4: se redondea con un aviso
        val r = resolver(ProblemaSturmLiouville(uno, cero, uno, 0.0, 1.0, dir, dir), 101, 2)
        assertTrue((r as Resultado.Exito).avisos.isNotEmpty())
        assertEquals(PI * PI, r.valor.valores[0], 1e-3 * PI * PI)
        assertEquals(105, r.valor.x.size)
    }
}
