package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26b as ref
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 26L (PF05): termodinámica de gases reales y ciclos. Validación del fichero: Carnot η = 1 − T_f/T_c; Otto η = 1 − r^(1−γ); Diesel con su
 * fórmula; punto crítico de Van der Waals V_c = 3b, P_c = a/(27b²), T_c = 8a/(27Rb); trabajo isotermo nRT·ln(V₂/V₁); Maxwell da áreas iguales a
 * 1e-10 y la presión de vapor del CO₂ con los a y b de tabla, contrastada con mpmath. Más: Brayton, Redlich–Kwong, los volúmenes de la cúbica,
 * un ciclo escrito, la escala y los errores.
 */
class TermodinamicaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val r = Termodinamica.R
    private val co2 = Gas(EcuacionEstado.VAN_DER_WAALS, 3.640, 0.04267)

    @Test
    fun `punto critico de Van der Waals y de Redlich-Kwong`() {
        val c = Termodinamica.critico(co2)!!
        assertEquals(3 * 0.04267, c.v, 1e-15)
        assertEquals(3.640 / (27 * 0.04267 * 0.04267), c.p, 1e-12)
        assertEquals(8 * 3.640 / (27 * r * 0.04267), c.t, 1e-11)
        // en el punto crítico, dP/dV = d²P/dV² = 0 y Z = 3/8
        assertEquals(0.375, c.p * c.v / (r * c.t), 1e-14)
        val rk = Gas(EcuacionEstado.REDLICH_KWONG, 64.6, 0.02968)
        val k = Termodinamica.critico(rk)!!
        assertEquals(1.0 / 3, k.p * k.v / (r * k.t), 1e-13)
        val h = 1e-6 * k.v
        val d1 = (Termodinamica.presion(rk, k.v + h, k.t) - Termodinamica.presion(rk, k.v - h, k.t)) / (2 * h)
        assertTrue(abs(d1) < 1e-4 * k.p / k.v, "dP/dV = $d1")
        assertNull(Termodinamica.critico(Gas(EcuacionEstado.IDEAL)))
    }

    @Test
    fun `volumenes de la cubica con raices protegidas`() {
        val v = Termodinamica.volumenes(co2, 52.0, 280.0)
        assertEquals(3, v.size)
        for (x in v) assertEquals(52.0, Termodinamica.presion(co2, x, 280.0), 1e-10 * 52)
        // por encima de T_c, una sola raíz; un gas ideal, RT/P
        assertEquals(1, Termodinamica.volumenes(co2, 52.0, 400.0).size)
        assertEquals(r * 300 / 2, Termodinamica.volumenes(Gas(EcuacionEstado.IDEAL), 2.0, 300.0).single(), 1e-15)
    }

    @Test
    fun `Maxwell areas iguales y la presion de vapor del CO2 frente a mpmath`() {
        val m = exito(Termodinamica.isotermas(co2, doubleArrayOf(280.0), 0.06, 1.5, 401))
        assertEquals(MetodoId.FIS_TERMO_GAS, m.metodo)
        val s = m.valor.saturacion[0]!!
        assertEquals(ref.MAXWELL_CO2[0], s.presion, 1e-10 * ref.MAXWELL_CO2[0])
        assertEquals(ref.MAXWELL_CO2[1], s.vLiquido, 1e-10)
        assertEquals(ref.MAXWELL_CO2[2], s.vGas, 1e-10)
        assertTrue(abs(s.area1 - s.area2) <= 1e-10 * s.area1, "${s.area1} ${s.area2}")
        assertTrue(m.comprobacion!!.superada)
        // por encima de T_c no hay saturación
        assertNull(exito(Termodinamica.isotermas(co2, doubleArrayOf(320.0), 0.06, 1.5, 101)).valor.saturacion[0])
    }

    @Test
    fun `Carnot Otto Diesel y Brayton con sus rendimientos`() {
        val gamma = 1.4
        val car = exito(Termodinamica.ciclo(Ciclos.carnot(600.0, 300.0, 1.0, 1.0, 3.0), gamma, 1.0))
        assertEquals(MetodoId.FIS_TERMO_CICLO, car.metodo)
        assertEquals(1 - 300.0 / 600, car.valor.rendimiento!!, 1e-12)
        // trabajo isotermo nRT ln(V₂/V₁) en la expansión a 600 K
        assertEquals(100 * r * 600 * ln(3.0), car.valor.procesos[0].trabajo, 1e-9)
        assertTrue(car.comprobacion!!.superada)
        val otto = exito(Termodinamica.ciclo(Ciclos.otto(1.0, 300.0, 8.0, 1500.0), gamma, 1.0)).valor
        assertEquals(1 - 8.0.pow(1 - gamma), otto.rendimiento!!, 1e-12)
        val (rr, rc) = 18.0 to 2.0
        val diesel = exito(Termodinamica.ciclo(Ciclos.diesel(1.0, 300.0, rr, rc), gamma, 1.0)).valor
        assertEquals(1 - (rc.pow(gamma) - 1) / (gamma * rr.pow(gamma - 1) * (rc - 1)), diesel.rendimiento!!, 1e-12)
        val bray = exito(Termodinamica.ciclo(Ciclos.brayton(1.0, 300.0, 10.0, 1400.0), gamma, 1.0)).valor
        assertEquals(1 - 10.0.pow((1 - gamma) / gamma), bray.rendimiento!!, 1e-12)
        // en un ciclo cerrado ΔU = 0: trabajo neto = calor neto
        for (c in listOf(otto, diesel, bray)) assertEquals(c.procesos.sumOf { it.calor }, c.trabajoNeto, 1e-9 * abs(c.trabajoNeto))
    }

    @Test
    fun `ciclo escrito por estados`() {
        // un rectángulo en el diagrama P–V: isobaro, isócoro, isobaro, isócoro; trabajo = ΔP·ΔV
        val pasos = exito(Termodinamica.leerCiclo("isobaro V = 3\nisocoro P = 1\nisobaro V = 1\nisocoro P = 2")).valor.pasos
        val c = exito(Termodinamica.ciclo(EstadoInicial(2.0, 1.0) to pasos, 5.0 / 3, 1.0)).valor
        // 1 bar·L = 100 J
        assertEquals((2.0 - 1.0) * (3.0 - 1.0) * 100.0, c.trabajoNeto, 1e-9)
        assertTrue(c.cerrado)
        // si no vuelve al inicio, se avisa
        val abierto = exito(Termodinamica.leerCiclo("isotermo V = 2\nadiabatico V = 4")).valor.pasos
        assertTrue(!exito(Termodinamica.ciclo(EstadoInicial(1.0, 1.0) to abierto, 1.4, 1.0)).valor.cerrado)
    }

    @Test
    fun `escala de la cantidad de sustancia`() {
        CasosDeEscala.paraCadaEscala { n ->
            val c = exito(Termodinamica.ciclo(Ciclos.carnot(600.0, 300.0, n, 1.0 * n, 3.0 * n), 1.4, n)).valor
            assertEquals(1 - 0.5, c.rendimiento!!, 1e-12)
            assertEquals(1.0, c.procesos[0].trabajo / (100 * n * r * 600 * ln(3.0)), 1e-12)
        }
    }

    @Test
    fun `errores tipados`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.isotermas(co2, doubleArrayOf(-1.0), 0.06, 1.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.isotermas(co2, doubleArrayOf(300.0), 0.01, 1.0, 101)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.leerCiclo("calentar V = 2")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.leerCiclo("isotermo P = -1")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.ciclo(Ciclos.otto(1.0, 300.0, 8.0, 1500.0), 1.0, 1.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Termodinamica.leerCiclo("isocoro V = 2")))
    }
}
