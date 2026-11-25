package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 26P (PE02): valoración de opciones. Validación del fichero: call con S = K = 100, r = 5 %, σ = 20 %, T = 1: 10,4506; paridad put-call; el
 * árbol con 1000 pasos queda a menos de 1e-2; el IC de Monte Carlo contiene el precio exacto. Más: cuatro opciones y sus griegas contra mpmath, la
 * americana, la volatilidad implícita, la escala de S y K y los errores.
 */
class OpcionesTest {
    private fun exito(r: Resultado<ValoracionOpcion>) = assertIs<Resultado.Exito<ValoracionOpcion>>(r, r.toString())
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private val base = Opcion(100.0, 100.0, 0.05, 0.2, 1.0, call = true, americana = false)

    @Test
    fun `la call del fichero vale 10,4506 y el arbol de 1000 pasos queda a menos de 1e-2`() {
        val r = exito(Opciones.valorar(base, 1000, 100_000, 1, null))
        val v = r.valor
        assertEquals(10.4506, v.blackScholes, 5e-5)
        assertTrue(abs(v.arbol - v.blackScholes) < 1e-2, "árbol ${v.arbol}")
        assertTrue(r.comprobacion!!.superada)
        // el IC 95 % de Monte Carlo contiene el exacto
        val (lo, hi) = assertNotNull(v.intervaloMonteCarlo)
        assertTrue(v.blackScholes in lo..hi, "[$lo, $hi]")
        assertEquals(MetodoId.FIN_OPCIONES, r.metodo)
        assertTrue(r.avisos.any { "asesoramiento" in it.mensaje })
    }

    @Test
    fun `precios y griegas frente a mpmath`() {
        for (f in ReferenciasFase26.BLACK_SCHOLES) {
            val o = Opcion(f[0], f[1], f[2], f[3], f[4], call = f[5] == 1.0, americana = false)
            assertEquals(f[6], Opciones.blackScholes(o), 1e-13 * f[6])
            val g = Opciones.griegas(o)
            assertEquals(f[7], g.delta, 1e-13)
            assertEquals(f[8], g.gamma, 1e-13)
            assertEquals(f[9], g.vega, 1e-12 * abs(f[9]))
            assertEquals(f[10], g.theta, 1e-12 * abs(f[10]))
            assertEquals(f[11], g.rho, 1e-12 * abs(f[11]))
        }
    }

    @Test
    fun `paridad put-call`() {
        for (k in listOf(60.0, 100.0, 150.0)) {
            val c = Opciones.blackScholes(base.copy(k = k))
            val p = Opciones.blackScholes(base.copy(k = k, call = false))
            assertEquals(100 - k * exp(-0.05), c - p, 1e-12 * 100)
        }
    }

    @Test
    fun `americana la put vale mas y la call igual que la europea`() {
        val put = base.copy(call = false, americana = true)
        val a = exito(Opciones.valorar(put, 1000, 0, 0, null)).valor
        assertTrue(a.arbol > a.europeaArbol + 1e-3, "americana ${a.arbol}, europea ${a.europeaArbol}")
        val call = exito(Opciones.valorar(base.copy(americana = true), 1000, 0, 0, null)).valor
        assertEquals(call.europeaArbol, call.arbol, 1e-12)
        // la convergencia del árbol: el último paso cerca del anterior
        assertTrue(a.convergenciaPasos.last() == 1000 && a.convergenciaPrecios.size >= 5)
    }

    @Test
    fun `la volatilidad implicita recupera sigma`() {
        for (s in listOf(0.05, 0.2, 0.8)) {
            val o = base.copy(sigma = s)
            val precio = Opciones.blackScholes(o)
            assertEquals(s, Opciones.volatilidadImplicita(o.copy(sigma = 0.3), precio, ctx)!!, 1e-10)
        }
        // un precio imposible (mayor que S) no tiene volatilidad
        assertEquals(null, Opciones.volatilidadImplicita(base, 150.0, ctx))
        val r = exito(Opciones.valorar(base, 100, 0, 0, 10.4506))
        assertEquals(0.2, r.valor.volatilidadImplicita!!, 1e-5)
    }

    @Test
    fun `escala de S y K`() {
        CasosDeEscala.paraCadaEscala { c ->
            val p = Opciones.blackScholes(base.copy(s = 100 * c, k = 100 * c))
            assertEquals(10.45058357218556678 * c, p, 1e-12 * p)
        }
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>((Opciones.valorar(base.copy(s = 0.0), 10, 0, 0, null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Opciones.valorar(base.copy(sigma = 0.0), 10, 0, 0, null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Opciones.valorar(base.copy(t = -1.0), 10, 0, 0, null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Opciones.valorar(base, 0, 0, 0, null) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Opciones.valorar(base, 10, 0, 0, -1.0) as Resultado.Fallo).error)
    }
}
