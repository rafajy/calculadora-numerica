package es.rafael.calcnumerica.core.multi

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class IntegralMultipleTest {

    private fun exito(r: Resultado<ResultadoMultiple>): Resultado.Exito<ResultadoMultiple> {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r
    }

    private fun const(v: Double) = FuncionMultivariable { v }
    private fun limite(a: Double, b: Double) = Limite(const(a), const(b))
    private fun f(g: (DoubleArray) -> Double) = FuncionMultivariable { g(it) }

    // ---------- referencias del plan ----------

    @Test
    fun `xy en el cuadrado unidad vale 0,25`() {
        for (puntos in intArrayOf(3, 5)) {
            val r = exito(IntegralMultiple.integrar(f { it[0] * it[1] }, listOf(limite(0.0, 1.0), limite(0.0, 1.0)), Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = puntos)))
            assertEquals(0.25, r.valor.valor, 1e-15)
        }
    }

    @Test
    fun `el volumen de la bola en esfericas es 4pi-3`() {
        // θ ∈ [0, 2π], φ ∈ [0, π], ρ ∈ [0, 1]; el jacobiano ρ²·sin φ lo pone el cambio de coordenadas
        val r = exito(IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, Math.PI), limite(0.0, 1.0)), Coordenadas.ESFERICAS))
        assertCercano(4 * Math.PI / 3, r.valor.valor, tolRel = 1e-10)
    }

    /**
     * Auditoría 2026-11-29, BUG-003: la bola daba 4π/3 bien pero «sin confirmar», porque la regla de 3 puntos se evaluaba en la malla final de la de 5,
     * donde aún no había convergido. Con su propio refinamiento, los integrandos suaves quedan confirmados.
     */
    @Test
    fun `los integrandos suaves quedan confirmados por la otra regla con su propia malla`() {
        val casos = listOf(
            Triple(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, Math.PI), limite(0.0, 1.0)), Coordenadas.ESFERICAS),
            Triple(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, 1.0), limite(0.0, 2.0)), Coordenadas.CILINDRICAS),
            Triple(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, 1.0)), Coordenadas.POLARES),
            Triple(f { exp(it[0] + it[1]) }, listOf(limite(0.0, 1.0), limite(0.0, 1.0)), Coordenadas.CARTESIANAS),
        )
        for ((g, lim, coord) in casos) {
            val r = exito(IntegralMultiple.integrar(g, lim, coord))
            val c = assertNotNull(r.comprobacion, "$coord")
            assertTrue(c.superada, "$coord: discrepancia ${c.discrepancia}, avisos ${r.avisos}")
            assertTrue(r.avisos.none { it.mensaje.contains("no son suaves") }, "$coord: ${r.avisos}")
        }
    }

    @Test
    fun `la triple con limites variables vale 1-6`() {
        // ∫₀¹ ∫₀ˣ ∫₀ʸ 1 dz dy dx: el límite de y depende de x y el de z de y
        val limites = listOf(limite(0.0, 1.0), Limite(const(0.0), f { it[0] }), Limite(const(0.0), f { it[1] }))
        val r = exito(IntegralMultiple.integrar(const(1.0), limites, Coordenadas.CARTESIANAS))
        assertEquals(1.0 / 6, r.valor.valor, 1e-14)
    }

    @Test
    fun `el disco en polares es pi y el cilindro en cilindricas 2pi`() {
        val disco = exito(IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, 1.0)), Coordenadas.POLARES))
        assertEquals(Math.PI, disco.valor.valor, 1e-13)
        val cilindro = exito(IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, 1.0), limite(0.0, 2.0)), Coordenadas.CILINDRICAS))
        assertEquals(2 * Math.PI, cilindro.valor.valor, 1e-13)
    }

    @Test
    fun `los cambios de coordenadas llevan a cartesianas y tienen su jacobiano`() {
        val p = Coordenadas.ESFERICAS.aCartesianas(doubleArrayOf(0.3, 1.1, 2.0)) // θ, φ, ρ
        assertEquals(2 * sin(1.1) * kotlin.math.cos(0.3), p[0], 1e-15)
        assertEquals(2 * kotlin.math.cos(1.1), p[2], 1e-15)
        assertEquals(4 * sin(1.1), Coordenadas.ESFERICAS.jacobiano(doubleArrayOf(0.3, 1.1, 2.0)), 1e-15)
        assertEquals(2.0, Coordenadas.POLARES.jacobiano(doubleArrayOf(0.7, 2.0)), 0.0)
        assertEquals(listOf("theta", "r"), Coordenadas.POLARES.variables)
        assertEquals(listOf("x", "y", "z"), Coordenadas.CARTESIANAS.variables(3))
        // el integrando en x, y: x² + y² sobre el disco en polares = ∫ r²·r = π/2
        val r = exito(IntegralMultiple.integrar(f { v -> val c = Coordenadas.POLARES.aCartesianas(v); c[0] * c[0] + c[1] * c[1] }, listOf(limite(0.0, 2 * Math.PI), limite(0.0, 1.0)), Coordenadas.POLARES))
        assertEquals(Math.PI / 2, r.valor.valor, 1e-13)
    }

    // ---------- grado de exactitud y error entre mallas ----------

    @Test
    fun `grado de exactitud por variable 5 con 3 puntos y 9 con 5`() {
        val cuadrado = listOf(limite(0.0, 1.0), limite(0.0, 1.0))
        val g3 = IntegralMultiple.integrar(f { it[0].pow(5) * it[1].pow(5) }, cuadrado, Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = 3, subdivisiones = 1, maxNiveles = 1, comprobar = false))
        assertEquals(1.0 / 36, (g3 as Resultado.Exito).valor.valor, 1e-15)
        val no3 = IntegralMultiple.integrar(f { it[0].pow(6) }, cuadrado, Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = 3, subdivisiones = 1, maxNiveles = 1, comprobar = false, tolRel = 1e-3))
        assertTrue(abs((no3 as Resultado.Exito).valor.valor - 1.0 / 7) > 1e-6) // grado 6: ya no es exacta
        val g5 = IntegralMultiple.integrar(f { it[0].pow(9) * it[1].pow(9) }, cuadrado, Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = 5, subdivisiones = 1, maxNiveles = 1, comprobar = false))
        assertEquals(1.0 / 100, (g5 as Resultado.Exito).valor.valor, 1e-15)
    }

    @Test
    fun `el error entre mallas al duplicar acota el error real y baja con el orden de la regla`() {
        val exacta = (exp(1.0) - 1) * (exp(1.0) - 1) // ∫∫ e^(x+y) en [0, 1]²
        val g = f { exp(it[0] + it[1]) }
        val cuadrado = listOf(limite(0.0, 1.0), limite(0.0, 1.0))
        val r = exito(IntegralMultiple.integrar(g, cuadrado, Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = 3, tolRel = 1e-12)))
        val est = assertNotNull(r.errorEstimado?.absoluto)
        val real = abs(r.valor.valor - exacta)
        assertTrue(real <= 3 * est + 1e-15, "real $real, estimado $est")
        assertTrue(est <= 1e-12 * exacta * 10)
        val traza = assertNotNull(r.traza)
        assertTrue(traza.filas.size >= 2)
        // cada duplicación divide la diferencia por ≈ 2⁶ = 64 con 3 puntos
        val difs = traza.filas.map { it[3] }.filter { it > 1e-14 }
        if (difs.size >= 2) assertTrue(difs[0] / difs[1] > 30, "cocientes $difs")
    }

    @Test
    fun `una singularidad integrable converge despacio pero converge y se comprueba con la otra regla`() {
        val r = exito(IntegralMultiple.integrar(f { sqrt(it[0] * it[1]) }, listOf(limite(0.0, 1.0), limite(0.0, 1.0)), Coordenadas.CARTESIANAS, OpcionesMultiple(tolRel = 1e-6)))
        assertCercano(4.0 / 9, r.valor.valor, tolRel = 1e-5)
        assertNotNull(r.comprobacion)
    }

    // ---------- límites, escala y errores ----------

    @Test
    fun `el limite de celdas es un fallo tipado con la mejor aproximacion`() {
        val ctx = ContextoLimitado(Limites(maxEvaluaciones = 100_000_000L, maxTiempoMs = 60_000L, maxCeldas = 20_000L))
        val r = IntegralMultiple.integrar(f { sqrt(it[0] + it[1] + it[2]) }, listOf(limite(0.0, 1.0), limite(0.0, 1.0), limite(0.0, 1.0)), Coordenadas.CARTESIANAS, OpcionesMultiple(tolRel = 1e-14), ctx)
        val f = assertIs<Resultado.Fallo>(r)
        assertIs<ErrorNumerico.MemoriaInsuficiente>(f.error)
        assertNotNull(f.mejorParcial)
    }

    @Test
    fun `escala de f y de los limites`() {
        CasosDeEscala.paraCadaEscala { e ->
            val r = exito(IntegralMultiple.integrar(f { e * it[0] * it[1] }, listOf(limite(0.0, 1.0), limite(0.0, 1.0)), Coordenadas.CARTESIANAS))
            assertCercano(0.25 * e, r.valor.valor, tolRel = 1e-14)
            val s = exito(IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 2 * Math.PI), limite(0.0, e)), Coordenadas.POLARES))
            assertCercano(Math.PI * e * e, s.valor.valor, tolRel = 1e-13)
        }
    }

    @Test
    fun `datos no validos y funciones no definidas son errores tipados`() {
        val cuadrado = listOf(limite(0.0, 1.0), limite(0.0, 1.0))
        assertIs<ErrorNumerico.FuncionNoDefinida>((IntegralMultiple.integrar(f { ln(it[0] - 0.5) }, cuadrado, Coordenadas.CARTESIANAS) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 1.0)), Coordenadas.CARTESIANAS) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((IntegralMultiple.integrar(const(1.0), cuadrado, Coordenadas.ESFERICAS) as Resultado.Fallo).error) // esféricas son 3D
        assertIs<ErrorNumerico.ParametroInvalido>((IntegralMultiple.integrar(const(1.0), cuadrado, Coordenadas.CARTESIANAS, OpcionesMultiple(puntos = 4)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>((IntegralMultiple.integrar(const(1.0), listOf(limite(0.0, 1.0), Limite(const(0.0), f { ln(it[0] - 2) })), Coordenadas.CARTESIANAS) as Resultado.Fallo).error)
    }
}
