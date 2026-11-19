package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 23E (F09): osciladores acoplados. Validación del fichero: dos masas idénticas (ω analíticas) y la ortogonalidad modal respecto de M. Más: la
 * cadena de n masas (ωⱼ = 2√(k/m)·sin(jπ/(2(n + 1)))), la energía constante con C = 0, la respuesta forzada amortiguada frente a la solución analítica
 * de un grado de libertad, la curva de resonancia y la escala.
 */
class OsciladoresTest {
    private fun m(vararg filas: DoubleArray) = Valor.Matriz(filas.size, filas[0].size, DoubleArray(filas.size * filas[0].size) { filas[it / filas[0].size][it % filas[0].size] })
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    @Test
    fun `dos masas iguales con tres resortes iguales - raiz de k entre m y raiz de 3k entre m, con modos M-ortonormales`() {
        val masa = 2.0
        val k = 5.0
        val cad = assertNotNull(Osciladores.cadena(doubleArrayOf(masa, masa), doubleArrayOf(k, k, k), null, izquierdaFija = true, derechaFija = true).sistema)
        assertEquals(listOf(masa, 0.0, 0.0, masa), cad.m.aArray().toList())
        assertEquals(listOf(2 * k, -k, -k, 2 * k), cad.k.aArray().toList())
        val r = exito(Osciladores.modos(cad.m, cad.k))
        assertEquals(MetodoId.FIS_MODOS_NORMALES, r.metodo)
        val e = r.valor
        assertEquals(sqrt(k / masa), e.omegas[0], 1e-14)
        assertEquals(sqrt(3 * k / masa), e.omegas[1], 1e-14)
        assertEquals(e.omegas[0] / (2 * PI), e.frecuencias[0], 1e-15)
        assertEquals(2 * PI / e.omegas[1], e.periodos[1], 1e-14)
        // modo 1 en fase (φ₁ = φ₂), modo 2 en contrafase; φᵀMφ = I
        assertEquals(e.modos[0, 0], e.modos[1, 0], 1e-14)
        assertEquals(e.modos[0, 1], -e.modos[1, 1], 1e-14)
        assertTrue(e.ortogonalidad < 1e-14)
        // masa efectiva (dirección de todas las masas): el modo en fase se lleva el 100 %
        assertEquals(1.0, e.masaEfectiva[0], 1e-14)
        assertEquals(0.0, e.masaEfectiva[1], 1e-14)
    }

    @Test
    fun `cadena de n masas con extremos fijos y otras condiciones de extremo`() {
        val n = 8
        val cad = Osciladores.cadena(DoubleArray(n) { 1.5 }, DoubleArray(n + 1) { 6.0 }, null, true, true).sistema!!
        val e = exito(Osciladores.modos(cad.m, cad.k)).valor
        for (j in 1..n) assertEquals(2 * sqrt(6.0 / 1.5) * sin(j * PI / (2 * (n + 1))), e.omegas[j - 1], 1e-13)
        // un extremo libre: ωⱼ = 2√(k/m)·sin((2j − 1)π/(2(2n + 1)))
        val libre = Osciladores.cadena(DoubleArray(n) { 1.0 }, DoubleArray(n) { 1.0 }, null, true, false).sistema!!
        val el = exito(Osciladores.modos(libre.m, libre.k)).valor
        for (j in 1..n) assertEquals(2 * sin((2 * j - 1) * PI / (2 * (2 * n + 1))), el.omegas[j - 1], 1e-13)
        // los dos libres: un modo de sólido rígido (ω = 0) y ωⱼ = 2√(k/m)·sin(jπ/(2n))
        val ambos = Osciladores.cadena(DoubleArray(n) { 1.0 }, DoubleArray(n - 1) { 1.0 }, null, false, false).sistema!!
        val ea = exito(Osciladores.modos(ambos.m, ambos.k)).valor
        assertTrue(abs(ea.omegas[0]) < 1e-7, "modo rígido ${ea.omegas[0]}")
        for (j in 1 until n) assertEquals(2 * sin(j * PI / (2 * n)), ea.omegas[j], 1e-13)
        // número de resortes que no cuadra: error
        assertTrue(Osciladores.cadena(DoubleArray(3) { 1.0 }, DoubleArray(3) { 1.0 }, null, true, true).error != null)
    }

    @Test
    fun `sin amortiguamiento la energia se conserva y cada modo guarda la suya`() {
        val cad = Osciladores.cadena(doubleArrayOf(1.0, 2.0, 1.0), doubleArrayOf(3.0, 1.0, 1.0, 3.0), null, true, true).sistema!!
        val modos = exito(Osciladores.modos(cad.m, cad.k)).valor
        // condición inicial = el modo 2: toda la energía se queda en el modo 2
        val q0 = DoubleArray(3) { modos.modos[it, 1] }
        val r = exito(Osciladores.respuesta(cad.m, cad.k, null, null, q0, DoubleArray(3), 50.0, 0.005))
        assertEquals(MetodoId.EDO_VERLET, r.valor.integrador)
        val e = r.valor
        val e0 = e.energia[0]
        var peor = 0.0
        for (v in e.energia) peor = max(peor, abs(v - e0))
        assertTrue(peor < 1e-4 * e0, "deriva $peor")
        val modal = assertNotNull(e.energiaModal)
        for (k in e.t.indices) {
            assertTrue(modal[k][0] < 1e-6 * e0 && modal[k][2] < 1e-6 * e0, "energía fuera del modo 2 en t = ${e.t[k]}")
            assertEquals(e.energia[k], modal[k].sum(), 1e-9 * e0)
        }
    }

    @Test
    fun `respuesta forzada amortiguada de un grado de libertad frente a la solucion analitica`() {
        // m x″ + c x′ + k x = F₀ cos(ωt), x(0) = x′(0) = 0
        val ms = 2.0; val c = 0.4; val k = 8.0; val f0 = 3.0; val w = 1.7
        val r = exito(Osciladores.respuesta(m(doubleArrayOf(ms)), m(doubleArrayOf(k)), m(doubleArrayOf(c)), { t, f -> f[0] = f0 * cos(w * t) }, doubleArrayOf(0.0), doubleArrayOf(0.0), 30.0, 0.01))
        assertEquals(MetodoId.EDO_RK45, r.valor.integrador)
        val wn = sqrt(k / ms); val z = c / (2 * sqrt(k * ms)); val wd = wn * sqrt(1 - z * z)
        val amp = f0 / sqrt((k - ms * w * w) * (k - ms * w * w) + (c * w) * (c * w))
        val fase = atan2(c * w, k - ms * w * w)
        // x = X cos(ωt − φ) + e^(−ζωₙt)(A cos ωd t + B sin ωd t) con x(0) = 0, x′(0) = 0
        val a = -amp * cos(fase)
        val b = (-amp * w * sin(fase) + z * wn * a) / wd
        fun exacta(t: Double) = amp * cos(w * t - fase) + exp(-z * wn * t) * (a * cos(wd * t) + b * sin(wd * t))
        for ((i, t) in r.valor.t.withIndex()) assertEquals(exacta(t), r.valor.q[i][0], 1e-7, "t = $t")
        // la curva de resonancia en ω da la misma amplitud estacionaria
        val fr = exito(Osciladores.frecuencia(m(doubleArrayOf(ms)), m(doubleArrayOf(k)), m(doubleArrayOf(c)), doubleArrayOf(f0), w, w + 1, 2)).valor
        assertEquals(amp, fr.amplitud[0][0], 1e-12 * amp)
    }

    @Test
    fun `curva de resonancia con los picos en las frecuencias propias`() {
        val cad = Osciladores.cadena(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 1.0, 1.0), doubleArrayOf(0.01, 0.01, 0.01), true, true).sistema!!
        val r = exito(Osciladores.frecuencia(cad.m, cad.k, cad.c, doubleArrayOf(1.0, 0.0), 0.2, 2.5, 2301))
        val picos = r.valor.picos
        assertEquals(2, picos.size, picos.toList().toString())
        assertEquals(1.0, picos[0], 2e-3)
        assertEquals(sqrt(3.0), picos[1], 2e-3)
        assertEquals(MetodoId.FIS_RESPUESTA_FRECUENCIA, r.metodo)
    }

    @Test
    fun `escala de M y K y errores tipados`() {
        val cad = Osciladores.cadena(doubleArrayOf(1.0, 3.0), doubleArrayOf(2.0, 1.0, 4.0), null, true, true).sistema!!
        val base = exito(Osciladores.modos(cad.m, cad.k)).valor
        CasosDeEscala.paraCadaEscala { s ->
            val e = exito(Osciladores.modos(Valor.Matriz(2, 2, cad.m.aArray().map { it * s }.toDoubleArray()), Valor.Matriz(2, 2, cad.k.aArray().map { it * s }.toDoubleArray()))).valor
            for (j in 0 until 2) assertEquals(base.omegas[j], e.omegas[j], 1e-13 * base.omegas[j])
        }
        assertIs<ErrorNumerico.NoSPD>((Osciladores.modos(m(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, -1.0)), cad.k) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ProblemaIncompatible>((Osciladores.modos(cad.m, m(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 1.0))) as Resultado.Fallo).error)
        // K indefinida (un resorte negativo): ω² < 0, inestable
        assertIs<ErrorNumerico.ProblemaIncompatible>((Osciladores.modos(cad.m, m(doubleArrayOf(-1.0, 0.0), doubleArrayOf(0.0, 1.0))) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Osciladores.respuesta(cad.m, cad.k, null, null, doubleArrayOf(1.0), doubleArrayOf(0.0, 0.0), 1.0, 0.01) as Resultado.Fallo).error)
    }
}
