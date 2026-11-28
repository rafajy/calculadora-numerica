package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26A (PB01): farmacocinética de compartimentos. Validación del fichero: bolo IV C = (D/V)e^(−kt); oral Tmax = ln(ka/k)/(ka − k);
 * acumulación 1/(1 − e^(−kτ)); AUC = D/(V·k); la solución cerrada y la EDO coinciden a 1e-8; datos sintéticos recuperan ka, k y V; escala de la
 * dosis. Más: la infusión y los dos compartimentos (biexponencial), las dosis múltiples, el estado estacionario y los errores.
 */
class FarmacocineticaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private val uno = ParametrosPK(k10 = 0.2, v = 40.0)
    private val oral = ParametrosPK(k10 = 0.15, v = 30.0, ka = 1.2, f = 0.8)
    private val dos = ParametrosPK(k10 = 0.3, v = 10.0, k12 = 0.5, k21 = 0.2)

    @Test
    fun `bolo IV una dosis C igual a D sobre V por e a la menos kt`() {
        val d = PautaPK(ViaPK.BOLO, 500.0)
        for (t in doubleArrayOf(0.0, 0.5, 3.0, 12.0, 40.0)) assertEquals(500.0 / 40 * exp(-0.2 * t), Farmacocinetica.concentracion(uno, d, t), 1e-13 * 12.5)
        val r = exito(Farmacocinetica.simular(uno, d, 48.0))
        assertEquals(MetodoId.BIO_FARMACO_SIMULACION, r.metodo)
        assertEquals(ln(2.0) / 0.2, r.valor.semivida, 1e-12)
        assertEquals(12.5, r.valor.cmax, 1e-12)
        assertEquals(0.0, r.valor.tmax, 1e-12)
        // AUC 0–∞ = D/(V·k) (exacta) y el trapecio lineal-logarítmico con su extrapolación la reproduce
        assertEquals(500.0 / (40 * 0.2), r.valor.aucInfinito, 1e-10)
        assertEquals(500.0 / (40 * 0.2), r.valor.aucTrapecio + r.valor.extrapolacion, 1e-9)
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
    }

    @Test
    fun `oral Tmax igual a ln ka sobre k entre ka menos k`() {
        val r = exito(Farmacocinetica.simular(oral, PautaPK(ViaPK.ORAL, 200.0), 48.0)).valor
        val tmax = ln(1.2 / 0.15) / (1.2 - 0.15)
        assertEquals(tmax, r.tmax, 1e-8)
        val cmax = 0.8 * 200 * 1.2 / (30 * (1.2 - 0.15)) * (exp(-0.15 * tmax) - exp(-1.2 * tmax))
        assertEquals(cmax, r.cmax, 1e-12 * cmax)
        assertEquals(0.8 * 200 / (30 * 0.15), r.aucInfinito, 1e-10)
        // ka = k: el límite F·D·k·t·e^(−kt)/V
        val igual = ParametrosPK(k10 = 0.3, v = 20.0, ka = 0.3)
        assertEquals(100 * 0.3 * 2 * exp(-0.6) / 20, Farmacocinetica.concentracion(igual, PautaPK(ViaPK.ORAL, 100.0), 2.0), 1e-12)
    }

    @Test
    fun `acumulacion y estado estacionario con dosis repetidas`() {
        val tau = 8.0
        val p = PautaPK(ViaPK.BOLO, 500.0, dosis = 12, intervalo = tau)
        val r = exito(Farmacocinetica.simular(uno, p, 12 * tau)).valor
        val acum = 1 / (1 - exp(-0.2 * tau))
        assertEquals(acum, r.acumulacion!!, 1e-12)
        val ss = r.estacionario!!
        assertEquals(12.5 * acum, ss.cmax, 1e-10)
        assertEquals(12.5 * acum * exp(-0.2 * tau), ss.cmin, 1e-10)
        // Cmedia = D/(CL·τ)
        assertEquals(500.0 / (0.2 * 40 * tau), ss.cmedia, 1e-10)
        // tras 12 dosis el máximo se acerca al estacionario: Cmax,12 = Cmax,ss·(1 − e^(−12kτ))
        assertEquals(12.5 * acum * (1 - exp(-12 * 0.2 * tau)), r.cmax, 1e-9)
    }

    @Test
    fun `solucion cerrada y EDO coinciden a 1e-8 en todas las vias y modelos`() {
        val pautas = listOf(
            PautaPK(ViaPK.BOLO, 500.0, dosis = 3, intervalo = 6.0),
            PautaPK(ViaPK.INFUSION, 500.0, duracion = 1.5, dosis = 4, intervalo = 6.0),
            PautaPK(ViaPK.ORAL, 500.0, dosis = 3, intervalo = 8.0),
        )
        for (pk in listOf(uno, oral.copy(ka = 0.9), dos, dos.copy(ka = 1.5, f = 0.6))) for (p in pautas) {
            if (p.via == ViaPK.ORAL && pk.ka == null) continue
            val r = exito(Farmacocinetica.simular(pk, p, 36.0))
            val c = r.valor.concentraciones
            val e = r.valor.concentracionesEdo
            val escala = c.max()
            var dif = 0.0
            for (i in c.indices) dif = max(dif, abs(c[i] - e[i]))
            assertTrue(dif <= 1e-8 * escala, "$pk $p: diferencia ${dif / escala}")
            assertTrue(r.comprobacion!!.superada)
        }
    }

    @Test
    fun `dos compartimentos biexponencial con alfa y beta`() {
        // α + β = k10 + k12 + k21 y α·β = k10·k21
        val r = exito(Farmacocinetica.simular(dos, PautaPK(ViaPK.BOLO, 100.0), 60.0)).valor
        val (alfa, beta) = Farmacocinetica.exponentes(dos)
        assertEquals(1.0, alfa + beta, 1e-14)
        assertEquals(0.06, alfa * beta, 1e-14)
        assertEquals(ln(2.0) / beta, r.semivida, 1e-12)
        assertEquals(100.0 / (10 * 0.3), r.aucInfinito, 1e-10)
        // en t = 0 la concentración es D/V₁
        assertEquals(10.0, Farmacocinetica.concentracion(dos, PautaPK(ViaPK.BOLO, 100.0), 0.0), 1e-13)
    }

    @Test
    fun `infusion meseta R0 sobre CL`() {
        val p = PautaPK(ViaPK.INFUSION, 1000.0, duracion = 200.0)
        // en una infusión larga la concentración tiende a R₀/CL = (1000/200)/(0,2·40)
        assertEquals(5.0 / 8.0, Farmacocinetica.concentracion(uno, p, 199.0), 1e-12)
        assertEquals(5.0 / 8.0 * (1 - exp(-0.2 * 3.0)), Farmacocinetica.concentracion(uno, p, 3.0), 1e-14)
    }

    @Test
    fun `datos sinteticos recuperan ka k y V`() {
        val t = doubleArrayOf(0.25, 0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0, 12.0, 16.0, 24.0)
        val pk = ParametrosPK(k10 = 0.15, v = 30.0, ka = 1.2, f = 1.0)
        val d = PautaPK(ViaPK.ORAL, 200.0)
        val c = DoubleArray(t.size) { Farmacocinetica.concentracion(pk, d, t[it]) }
        val r = exito(Farmacocinetica.ajustar(ModeloPK.UN_COMPARTIMENTO, d, 1.0, t, c))
        assertEquals(MetodoId.BIO_FARMACO_AJUSTE, r.metodo)
        val q = r.valor.parametros
        assertEquals(listOf("ka", "k", "V"), r.valor.nombres)
        assertEquals(1.2, q[0], 1e-8)
        assertEquals(0.15, q[1], 1e-8)
        assertEquals(30.0, q[2], 1e-7)
        // con ruido del 5 %, los IC 95 % contienen los valores verdaderos
        val rng = Rng(7)
        val cr = DoubleArray(c.size) { c[it] * (1 + 0.05 * rng.siguienteNormal()) }
        val a = exito(Farmacocinetica.ajustar(ModeloPK.UN_COMPARTIMENTO, d, 1.0, t, cr)).valor
        for ((k, v) in listOf(1.2, 0.15, 30.0).withIndex()) assertTrue(v in a.intervalos!![k].first..a.intervalos[k].second, "${a.nombres[k]}: ${a.intervalos[k]}")
        // bolo: k y V; dos compartimentos: k10, k12, k21 y V₁
        val tb = doubleArrayOf(0.1, 0.25, 0.5, 1.0, 2.0, 3.0, 4.0, 6.0, 8.0, 12.0, 16.0, 24.0, 36.0)
        val cb = DoubleArray(tb.size) { Farmacocinetica.concentracion(dos, PautaPK(ViaPK.BOLO, 100.0), tb[it]) }
        val b = exito(Farmacocinetica.ajustar(ModeloPK.DOS_COMPARTIMENTOS, PautaPK(ViaPK.BOLO, 100.0), 1.0, tb, cb)).valor
        assertEquals(listOf("k10", "k12", "k21", "V1"), b.nombres)
        for ((k, v) in listOf(0.3, 0.5, 0.2, 10.0).withIndex()) assertEquals(v, b.parametros[k], 1e-7 * v)
    }

    @Test
    fun `escala de la dosis`() {
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(Farmacocinetica.simular(oral, PautaPK(ViaPK.ORAL, 200.0 * s, dosis = 2, intervalo = 12.0), 48.0)).valor
            val base = exito(Farmacocinetica.simular(oral, PautaPK(ViaPK.ORAL, 200.0, dosis = 2, intervalo = 12.0), 48.0)).valor
            assertEquals(1.0, r.cmax / (base.cmax * s), 1e-12)
            assertEquals(base.tmax, r.tmax, 1e-9)
            assertEquals(1.0, r.aucInfinito / (base.aucInfinito * s), 1e-12)
        }
    }

    @Test
    fun `aviso fijo y errores`() {
        val r = exito(Farmacocinetica.simular(uno, PautaPK(ViaPK.BOLO, 100.0), 24.0))
        assertTrue(r.avisos.any { "No es una herramienta clínica" in it.mensaje })
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.simular(ParametrosPK(k10 = -1.0, v = 1.0), PautaPK(ViaPK.BOLO, 1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.simular(uno, PautaPK(ViaPK.INFUSION, 1.0, duracion = 0.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.simular(uno, PautaPK(ViaPK.BOLO, 1.0, dosis = 3), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.simular(uno, PautaPK(ViaPK.ORAL, 1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.simular(oral.copy(f = 1.5), PautaPK(ViaPK.ORAL, 1.0), 10.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Farmacocinetica.ajustar(ModeloPK.UN_COMPARTIMENTO, PautaPK(ViaPK.BOLO, 1.0), 1.0, doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 0.5))))
    }
}
