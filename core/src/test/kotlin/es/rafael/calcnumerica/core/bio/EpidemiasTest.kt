package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 24F (B03): modelos epidemiológicos. Validación del fichero: SIR cerrado con S + I + R = N, y con R₀ < 1 e I₀ pequeño no hay crecimiento
 * inicial. Más: el pico cuando S = N/R₀, el tamaño final de Kermack–McKendrick (ecuación resuelta aparte), el R₀ del SEIR con nacimientos y su
 * equilibrio endémico S* = N/R₀, las intervenciones, la probabilidad de un brote menor ≈ 1/R₀ (proceso de ramificación) con Gillespie, el
 * barrido, el modelo personalizado, la escala de N y los errores.
 */
class EpidemiasTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val ctx = Contexto()

    private fun sir(beta: Double, gamma: Double, n: Double = 1000.0, i0: Double = 1.0, intervenciones: List<Intervencion> = emptyList()) =
        ProblemaEpidemia(ModeloEpidemia.SIR, false, mapOf("beta" to beta, "gamma" to gamma), n, doubleArrayOf(n - i0, i0, 0.0), intervenciones)

    @Test
    fun `SIR cerrado - S + I + R = N, R0, pico cuando S = N entre R0 y aviso didactico`() {
        val r = exito(Epidemias.simular(sir(0.3, 0.1), 300.0, ctx))
        assertEquals(MetodoId.BIO_EPIDEMIA, r.metodo)
        assertTrue(r.avisos.any { "no es una herramienta clínica" in it.mensaje })
        val s = r.valor
        assertEquals(3.0, s.r0!!, 1e-15)
        for (y in s.solucion.y) assertEquals(1000.0, y.sum(), 1e-8)
        assertTrue(s.conservadas.any { it.contentEquals(intArrayOf(1, 1, 1)) })
        val pico = assertNotNull(s.pico)
        // en el pico dI/dt = 0 ⇒ S = γN/β
        assertEquals(1000.0 / 3, pico.estado[0], 1e-6)
        assertTrue(pico.valor > 290 && pico.valor < 310, "pico ${pico.valor}")
        // Rₜ = R₀·S/N vale 1 en el pico
        val k = s.solucion.t.indices.minBy { abs(s.solucion.t[it] - pico.t) }
        assertEquals(1.0, s.rt!![k], 2e-2)
        // incidencia = βSI/N
        val y = s.solucion.y[10]
        assertEquals(0.3 * y[0] * y[1] / 1000, s.incidencia[10], 1e-12)
    }

    @Test
    fun `tamano final de Kermack-McKendrick resuelto aparte`() {
        val r0 = 2.5
        val s0 = 999.0 / 1000
        // s∞ = s0·exp(−R0(1 − s∞)) por bisección (independiente del motor)
        var a = 1e-12
        var b = s0
        repeat(200) { val m = 0.5 * (a + b); if (m - s0 * exp(-r0 * (1 - m)) > 0) b = m else a = m }
        val sInf = 0.5 * (a + b)
        val s = exito(Epidemias.simular(sir(0.25, 0.1), 600.0, ctx)).valor
        assertEquals(1 - sInf, s.tamanoFinal, 1e-6)
        assertEquals(1 - sInf, s.tamanoFinalTeorico!!, 1e-10)
        // SEIR sin nacimientos tiene el mismo tamaño final
        val seir = ProblemaEpidemia(ModeloEpidemia.SEIR, false, mapOf("beta" to 0.25, "gamma" to 0.1, "sigma" to 0.2), 1000.0, doubleArrayOf(999.0, 0.0, 1.0, 0.0), emptyList())
        val se = exito(Epidemias.simular(seir, 900.0, ctx)).valor
        assertEquals(1 - sInf, se.tamanoFinal, 1e-5)
    }

    @Test
    fun `R0 menor que 1 con I0 pequeno - I decrece desde el principio`() {
        val s = exito(Epidemias.simular(sir(0.08, 0.1, i0 = 5.0), 100.0, ctx)).valor
        assertEquals(0.8, s.r0!!, 1e-15)
        val i = s.solucion.y.map { it[1] }
        for (k in 1 until i.size) assertTrue(i[k] <= i[k - 1] + 1e-12, "I crece en el instante $k")
        assertNull(s.pico) // el máximo es el valor inicial: no hay pico interior
    }

    @Test
    fun `SEIR con nacimientos - R0 = beta sigma entre (sigma + mu)(gamma + mu) y equilibrio endemico S = N entre R0`() {
        val b = 0.5
        val g = 0.1
        val sg = 0.2
        val mu = 0.05
        val p = ProblemaEpidemia(ModeloEpidemia.SEIR, true, mapOf("beta" to b, "gamma" to g, "sigma" to sg, "mu" to mu), 1000.0, doubleArrayOf(990.0, 0.0, 10.0, 0.0), emptyList())
        val s = exito(Epidemias.simular(p, 3000.0, ctx)).valor
        val r0 = b * sg / ((sg + mu) * (g + mu))
        assertEquals(r0, s.r0!!, 1e-14)
        assertEquals(1000.0 / r0, s.solucion.final()[0], 1e-4)
        // nacimientos = muertes: N constante
        for (y in s.solucion.y) assertEquals(1000.0, y.sum(), 1e-7)
    }

    @Test
    fun `intervenciones - beta por un factor en un intervalo`() {
        // factor 0,5 en todo el intervalo = SIR con β/2
        val con = exito(Epidemias.simular(sir(0.3, 0.1, intervenciones = listOf(Intervencion(0.0, 1e9, 0.5))), 300.0, ctx)).valor
        val mitad = exito(Epidemias.simular(sir(0.15, 0.1), 300.0, ctx)).valor
        assertEquals(mitad.pico!!.valor, con.pico!!.valor, 1e-6)
        assertEquals(mitad.tamanoFinal, con.tamanoFinal, 1e-8)
        // un confinamiento temporal baja el pico y lo retrasa
        val sin = exito(Epidemias.simular(sir(0.3, 0.1), 300.0, ctx)).valor
        val conf = exito(Epidemias.simular(sir(0.3, 0.1, intervenciones = listOf(Intervencion(30.0, 60.0, 0.3))), 300.0, ctx)).valor
        assertTrue(conf.pico!!.valor < sin.pico!!.valor)
        assertTrue(conf.pico.t > sin.pico.t)
        // sin intervenciones no hay tamaño final teórico «con intervenciones»
        assertNull(conf.tamanoFinalTeorico)
        // Rₜ refleja el factor: en t = 45 es 0,3·R0·S/N
        val k = conf.solucion.t.indices.minBy { abs(conf.solucion.t[it] - 45.0) }
        assertEquals(0.3 * 3 * conf.solucion.y[k][0] / 1000, conf.rt!![k], 1e-9)
        assertTrue("if(" in Epidemias.reacciones(ModeloEpidemia.SIR, false, listOf(Intervencion(30.0, 60.0, 0.3))))
    }

    @Test
    fun `variantes SIS, SIRS y SIRD`() {
        // SIS: equilibrio endémico I* = N(1 − 1/R0)
        val sis = exito(Epidemias.simular(ProblemaEpidemia(ModeloEpidemia.SIS, false, mapOf("beta" to 0.3, "gamma" to 0.1), 1000.0, doubleArrayOf(990.0, 10.0), emptyList()), 400.0, ctx)).valor
        assertEquals(1000 * (1 - 1 / 3.0), sis.solucion.final()[1], 1e-5)
        // SIRS: I* = (N − N/R0)·ω/(γ + ω) con S* = N/R0
        val om = 0.02
        val sirs = exito(Epidemias.simular(ProblemaEpidemia(ModeloEpidemia.SIRS, false, mapOf("beta" to 0.3, "gamma" to 0.1, "omega" to om), 1000.0, doubleArrayOf(990.0, 10.0, 0.0), emptyList()), 4000.0, ctx)).valor
        assertEquals(1000 / 3.0, sirs.solucion.final()[0], 1e-3)
        assertEquals((1000 - 1000 / 3.0) * om / (0.1 + om), sirs.solucion.final()[1], 1e-3)
        // SIRD: R0 = β/(γ + α); las muertes son la fracción α/(γ + α) de los que salen de I
        val sird = exito(Epidemias.simular(ProblemaEpidemia(ModeloEpidemia.SIRD, false, mapOf("beta" to 0.3, "gamma" to 0.09, "alfa" to 0.01), 1000.0, doubleArrayOf(999.0, 1.0, 0.0, 0.0), emptyList()), 600.0, ctx)).valor
        assertEquals(3.0, sird.r0!!, 1e-14)
        val f = sird.solucion.final()
        assertEquals(0.01 / 0.1, f[3] / (f[2] + f[3]), 1e-6)
    }

    @Test
    fun `estocastico - la probabilidad de un brote menor con un infectado es 1 entre R0`() {
        val p = sir(0.2, 0.1, n = 1000.0, i0 = 1.0)
        val r = exito(Epidemias.estocastico(p, 300.0, 400, 2024, tauLeaping = false, ctx = ctx))
        assertEquals(MetodoId.REAC_GILLESPIE, r.metodo)
        val e = r.valor
        // proceso de ramificación: P(extinción) = 1/R0 = 0,5 (con N finito, algo más)
        assertEquals(0.5, e.fraccionSinBrote, 0.08)
        // la media de los brotes grandes se parece a la determinista en el tamaño final
        assertTrue(e.tamanoFinalMedioBrotes > 0.6 && e.tamanoFinalMedioBrotes < 0.9, "tamaño ${e.tamanoFinalMedioBrotes}")
        // tau-leaping también funciona y conserva N
        val t = exito(Epidemias.estocastico(sir(0.3, 0.1, n = 5000.0, i0 = 50.0), 200.0, 20, 7, tauLeaping = true, ctx = ctx))
        assertEquals(MetodoId.REAC_TAU_LEAPING, t.metodo)
        for (y in t.valor.ensayo.finales) assertEquals(5000.0, y.sum(), 0.0)
        // N no entero o enorme: error
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.estocastico(sir(0.3, 0.1, n = 1000.5, i0 = 1.0), 100.0, 10, 1, false, ctx)))
    }

    @Test
    fun `barrido del pico frente a beta y modelo personalizado`() {
        val b = exito(Epidemias.barrer(sir(0.3, 0.1), "beta", 0.15, 0.45, 4, MedidaEpidemia.PICO, 400.0, ctx))
        assertEquals(MetodoId.BIO_EPIDEMIA_BARRIDO, b.metodo)
        val v = b.valor.puntos.map { it.valor!! }
        for (k in 1 until v.size) assertTrue(v[k] > v[k - 1])
        // personalizado: un SIR escrito por el usuario da lo mismo que el predefinido
        val per = ProblemaEpidemia(null, false, mapOf("b" to 0.3, "g" to 0.1), 1000.0, doubleArrayOf(999.0, 1.0, 0.0), emptyList(), "S + I -> 2 I : b*S*I/1000\nI -> R : g*I")
        val sp = exito(Epidemias.simular(per, 300.0, ctx)).valor
        val sd = exito(Epidemias.simular(sir(0.3, 0.1), 300.0, ctx)).valor
        assertEquals(sd.pico!!.valor, sp.pico!!.valor, 1e-6)
        assertNull(sp.r0) // sin R0 en un modelo escrito
        assertEquals(listOf("S", "I", "R"), sp.compartimentos)
    }

    @Test
    fun `escala de N`() {
        CasosDeEscala.paraCadaEscala { s ->
            val n = 1000.0 * s
            val r = exito(Epidemias.simular(ProblemaEpidemia(ModeloEpidemia.SIR, false, mapOf("beta" to 0.3, "gamma" to 0.1), n, doubleArrayOf(n * 0.999, n * 0.001, 0.0), emptyList()), 300.0, ctx)).valor
            assertEquals(n / 3, r.pico!!.estado[0], 1e-6 * n)
            for (y in r.solucion.y) assertEquals(n, y.sum(), 1e-9 * n)
        }
    }

    @Test
    fun `errores`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1).copy(iniciales = doubleArrayOf(1.0, 2.0)), 10.0, ctx)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1).copy(iniciales = doubleArrayOf(990.0, 20.0, 0.0)), 10.0, ctx))) // no suman N
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1).copy(parametros = mapOf("beta" to 0.3)), 10.0, ctx)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(-0.3, 0.1), 10.0, ctx)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1, intervenciones = listOf(Intervencion(10.0, 5.0, 0.5))), 10.0, ctx)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1, intervenciones = listOf(Intervencion(0.0, 5.0, -1.0))), 10.0, ctx)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Epidemias.simular(sir(0.3, 0.1), 0.0, ctx)))
        val r = exito(Epidemias.simular(sir(0.3, 0.1), 10.0, ctx))
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.GENERAL })
        assertTrue(sqrt(4.0) == 2.0)
    }
}

class GraficosEpidemiasTest {
    @Test
    fun `las escenas de las epidemias`() {
        val p = ProblemaEpidemia(ModeloEpidemia.SIR, false, mapOf("beta" to 0.3, "gamma" to 0.1), 200.0, doubleArrayOf(195.0, 5.0, 0.0), emptyList())
        val s = (Epidemias.simular(p, 100.0, Contexto()) as Resultado.Exito).valor
        assertEquals(4, es.rafael.calcnumerica.core.plot.GraficosBio.compartimentos(s)!!.primitivas.size)
        assertEquals(1, es.rafael.calcnumerica.core.plot.GraficosBio.incidencia(s)!!.primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosBio.rt(s)!!.primitivas.size)
        val e = (Epidemias.estocastico(p, 100.0, 7, 1, false, Contexto()) as Resultado.Exito).valor
        assertEquals(1 + 5 + 1, es.rafael.calcnumerica.core.plot.GraficosBio.estocastico(e.ensayo, 1).primitivas.size)
    }
}
