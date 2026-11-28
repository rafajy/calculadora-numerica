package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 26C (PB03): cinética enzimática y dosis-respuesta. Validación del fichero: datos sintéticos recuperan Vmax y Km; Hill con n = 1 coincide
 * con Michaelis–Menten; con ruido de semilla fija, en 200 réplicas, Lineweaver–Burk se aleja más de los parámetros verdaderos que el ajuste
 * directo; la EC50 de un 4PL sintético. Más: las tres inhibiciones recuperan Ki, los IC contienen el valor verdadero, la escala de S y de v, la
 * IC50 de un 4PL decreciente y los errores.
 */
class EnzimasTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private val s = doubleArrayOf(0.25, 0.5, 1.0, 2.0, 4.0, 8.0, 16.0)

    private fun datos(m: ModeloEnzima, p: DoubleArray, s: DoubleArray, i: DoubleArray? = null) = DoubleArray(s.size) { Enzimas.velocidad(m, p, s[it], i?.get(it) ?: 0.0) }

    @Test
    fun `datos sinteticos de Michaelis-Menten recuperan Vmax y Km`() {
        val v = datos(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), s)
        val r = exito(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, s, v, null))
        assertEquals(MetodoId.BIO_ENZIMA, r.metodo)
        assertEquals(10.0, r.valor.parametros[0], 1e-9)
        assertEquals(2.0, r.valor.parametros[1], 1e-9)
        // los linealizados, con datos exactos, también son exactos
        assertEquals(10.0, r.valor.lineweaverBurk!![0], 1e-9)
        assertEquals(2.0, r.valor.lineweaverBurk!![1], 1e-9)
        assertEquals(10.0, r.valor.eadieHofstee!![0], 1e-9)
        assertEquals(2.0, r.valor.eadieHofstee!![1], 1e-9)
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `Hill con n igual a 1 coincide con Michaelis-Menten`() {
        val v = datos(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), s)
        val h = exito(Enzimas.ajustar(ModeloEnzima.HILL, s, v, null)).valor
        assertEquals(10.0, h.parametros[0], 1e-8)
        assertEquals(2.0, h.parametros[1], 1e-8)
        assertEquals(1.0, h.parametros[2], 1e-8)
        for (x in s) assertEquals(Enzimas.velocidad(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), x), Enzimas.velocidad(ModeloEnzima.HILL, doubleArrayOf(10.0, 2.0, 1.0), x), 1e-14)
        // y la cooperatividad (n = 2,5) se recupera
        val v2 = datos(ModeloEnzima.HILL, doubleArrayOf(3.0, 1.5, 2.5), s)
        val h2 = exito(Enzimas.ajustar(ModeloEnzima.HILL, s, v2, null)).valor
        assertEquals(2.5, h2.parametros[2], 1e-8)
        assertNull(h2.lineweaverBurk)
    }

    @Test
    fun `las tres inhibiciones recuperan Ki`() {
        val ss = s + s + s
        val ii = DoubleArray(s.size) { 0.0 } + DoubleArray(s.size) { 1.0 } + DoubleArray(s.size) { 3.0 }
        for (m in listOf(ModeloEnzima.COMPETITIVA, ModeloEnzima.NO_COMPETITIVA, ModeloEnzima.ACOMPETITIVA)) {
            val v = datos(m, doubleArrayOf(10.0, 2.0, 0.8), ss, ii)
            val r = exito(Enzimas.ajustar(m, ss, v, ii)).valor
            assertEquals(10.0, r.parametros[0], 1e-8, "$m")
            assertEquals(2.0, r.parametros[1], 1e-8, "$m")
            assertEquals(0.8, r.parametros[2], 1e-8, "$m")
        }
        // la competitiva sube el Km aparente y deja la Vmax; la acompetitiva baja las dos
        assertEquals(Enzimas.velocidad(ModeloEnzima.COMPETITIVA, doubleArrayOf(10.0, 2.0, 1.0), 1e9, 1.0), 10.0, 1e-6)
        assertEquals(Enzimas.velocidad(ModeloEnzima.ACOMPETITIVA, doubleArrayOf(10.0, 2.0, 1.0), 1e9, 1.0), 5.0, 1e-6)
    }

    @Test
    fun `con ruido el ajuste directo se acerca mas que Lineweaver-Burk en 200 replicas`() {
        val rng = Rng(26)
        var errorDirecto = 0.0
        var errorLb = 0.0
        var dentro = 0
        repeat(200) {
            val v = DoubleArray(s.size) { Enzimas.velocidad(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), s[it]) + 0.25 * rng.siguienteNormal() }
            val r = exito(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, s, v, null)).valor
            // una réplica en la que la recta de Lineweaver–Burk sale con intercepto ≤ 0 no da estimación: cuenta como error 1 (100 %)
            val lb = r.lineweaverBurk
            errorDirecto += (r.parametros[0] / 10 - 1).pow(2) + (r.parametros[1] / 2 - 1).pow(2)
            errorLb += if (lb == null) 1.0 else (lb[0] / 10 - 1).pow(2) + (lb[1] / 2 - 1).pow(2)
            val (a, b) = r.intervalos!![1]
            if (2.0 in a..b) dentro++
        }
        assertTrue(errorLb > 1.5 * errorDirecto, "Lineweaver–Burk $errorLb, directo $errorDirecto")
        // el IC 95 % de Km contiene el verdadero en la mayoría de las réplicas (asintótico: entre el 88 y el 99 %)
        assertTrue(dentro in 176..199, "cobertura $dentro/200")
    }

    @Test
    fun `la EC50 de un 4PL sintetico y la IC50 de uno decreciente`() {
        val dosis = doubleArrayOf(0.01, 0.03, 0.1, 0.3, 1.0, 3.0, 10.0, 30.0, 100.0)
        val y = DoubleArray(dosis.size) { Enzimas.logistica4(doubleArrayOf(5.0, 95.0, 1.7, 1.3), dosis[it]) }
        val r = exito(Enzimas.dosisRespuesta(dosis, y))
        assertEquals(MetodoId.BIO_DOSIS_RESPUESTA, r.metodo)
        assertEquals(1.7, r.valor.parametros[2], 1e-8)
        assertEquals(1.3, r.valor.parametros[3], 1e-8)
        assertEquals(5.0, r.valor.parametros[0], 1e-7)
        assertEquals(95.0, r.valor.parametros[1], 1e-7)
        assertTrue(r.valor.creciente)
        // a la EC50, la respuesta está a medio camino
        assertEquals(50.0, Enzimas.logistica4(r.valor.parametros, r.valor.parametros[2]), 1e-8)
        val yd = DoubleArray(dosis.size) { Enzimas.logistica4(doubleArrayOf(2.0, 100.0, 0.4, -0.9), dosis[it]) }
        val d = exito(Enzimas.dosisRespuesta(dosis, yd)).valor
        assertEquals(0.4, d.parametros[2], 1e-8)
        assertEquals(-0.9, d.parametros[3], 1e-8)
        assertTrue(!d.creciente)
    }

    @Test
    fun `la escala de S y de v`() {
        CasosDeEscala.paraCadaEscala { e ->
            val se = DoubleArray(s.size) { s[it] * e }
            val v = datos(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0 * e, 2.0 * e), se)
            val r = exito(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, se, v, null)).valor
            assertEquals(1.0, r.parametros[0] / (10.0 * e), 1e-9)
            assertEquals(1.0, r.parametros[1] / (2.0 * e), 1e-9)
            val dosis = doubleArrayOf(0.01, 0.1, 1.0, 10.0, 100.0, 1000.0).map { it * e }.toDoubleArray()
            val y = DoubleArray(dosis.size) { Enzimas.logistica4(doubleArrayOf(0.0, e, 3.0 * e, 1.0), dosis[it]) }
            val d = exito(Enzimas.dosisRespuesta(dosis, y)).valor
            assertEquals(1.0, d.parametros[2] / (3.0 * e), 1e-8)
            assertEquals(1.0, d.parametros[1] / e, 1e-8)
        }
    }

    @Test
    fun `las replicas se usan tal cual`() {
        val sr = s + s
        val rng = Rng(3)
        val v = DoubleArray(sr.size) { Enzimas.velocidad(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), sr[it]) + 0.1 * rng.siguienteNormal() }
        val r = exito(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, sr, v, null)).valor
        assertEquals(sr.size, r.ajustados.size)
        assertEquals(sr.size - 2, r.gradosLibertad)
    }

    @Test
    fun `errores tipados`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0), null)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Enzimas.ajustar(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(1.0, -2.0, 3.0), doubleArrayOf(1.0, 2.0, 3.0), null)))
        // inhibición sin ninguna medida con inhibidor: Ki no se puede determinar
        val v = datos(ModeloEnzima.MICHAELIS_MENTEN, doubleArrayOf(10.0, 2.0), s)
        val e = error(Enzimas.ajustar(ModeloEnzima.COMPETITIVA, s, v, DoubleArray(s.size)))
        assertTrue("inhibidor" in e.mensaje, e.mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>(error(Enzimas.dosisRespuesta(doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0), doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Enzimas.dosisRespuesta(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(1.0, 2.0, 3.0))))
        // respuesta constante: sin información sobre la EC50
        assertIs<Resultado.Fallo>(Enzimas.dosisRespuesta(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), doubleArrayOf(7.0, 7.0, 7.0, 7.0, 7.0)))
    }
}
