package es.rafael.calcnumerica.core.reactions

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26O (PQ03): cinética química sobre el motor de reacciones (T6). Validación del fichero: A → B da [A] = [A]₀e^(−kt); A → B → C con su
 * solución cerrada; Robertson hasta t = 4e10 (y 1e11) con la masa conservada a 1e-10 y contrastado con los valores de referencia (Hairer y Wanner;
 * «Test Set for IVP Solvers», ROBER); Michaelis–Menten por estado estacionario frente al mecanismo completo cuando E₀ ≪ S₀; datos sintéticos
 * recuperan k. Más: la simulación estocástica frente a la determinista, la escala y los errores.
 */
class CineticaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private fun red(texto: String) = exito(Reacciones.leer(texto)).valor

    @Test
    fun `A da B decae como exponencial`() {
        val r = exito(Cinetica.simular(red("A -> B : k"), mapOf("k" to 0.7), doubleArrayOf(2.0, 0.0), 5.0, Contexto()))
        assertEquals(MetodoId.REAC_CINETICA, r.metodo)
        val s = r.valor
        for ((i, t) in s.t.withIndex()) {
            assertEquals(2 * exp(-0.7 * t), s.y[i][0], 1e-7 * 2)
            assertEquals(2.0, s.y[i][0] + s.y[i][1], 1e-12)
        }
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `A da B da C con su solucion cerrada`() {
        val (k1, k2) = 1.3 to 0.4
        val s = exito(Cinetica.simular(red("A -> B : k1\nB -> C : k2"), mapOf("k1" to k1, "k2" to k2), doubleArrayOf(1.0, 0.0, 0.0), 10.0, Contexto())).valor
        for ((i, t) in s.t.withIndex()) {
            val b = k1 / (k2 - k1) * (exp(-k1 * t) - exp(-k2 * t))
            assertEquals(b, s.y[i][1], 2e-7)
            assertEquals(1 - exp(-k1 * t) - b, s.y[i][2], 2e-7)
        }
        // con RK45 (no rígido) también
        val e = exito(Cinetica.simular(red("A -> B : k1\nB -> C : k2"), mapOf("k1" to k1, "k2" to k2), doubleArrayOf(1.0, 0.0, 0.0), 10.0, Contexto(), metodo = MetodoId.EDO_RK45)).valor
        assertEquals(k1 / (k2 - k1) * (exp(-k1 * 10) - exp(-k2 * 10)), e.y.last()[1], 1e-9)
    }

    @Test
    fun `Robertson hasta 1e11 conserva la masa y coincide con la referencia`() {
        val rob = red("A -> B : 0.04\n2 B -> B + C : 3e7\nB + C -> A + C : 1e4")
        val r = exito(Cinetica.simular(rob, emptyMap(), doubleArrayOf(1.0, 0.0, 0.0), 1e11, Contexto(), puntos = 161, logaritmico = true))
        val s = r.valor
        assertTrue(s.derivaConservadas <= 1e-10, "deriva ${s.derivaConservadas}")
        assertTrue(r.comprobacion!!.superada)
        // «Test Set for IVP Solvers» (Mazzia y Magherini), ROBER en t = 1e11
        val fin = s.y.last()
        assertEquals(0.2083340149701255e-07, fin[0], 2e-3 * 0.2083340149701255e-07)
        assertEquals(0.8333360770334713e-13, fin[1], 2e-3 * 0.8333360770334713e-13)
        assertEquals(0.9999999791665050, fin[2], 1e-9)
        // Hairer y Wanner (1996), tabla de ROBER en t = 40
        val en40 = exito(Cinetica.simular(rob, emptyMap(), doubleArrayOf(1.0, 0.0, 0.0), 40.0, Contexto())).valor.y.last()
        assertEquals(0.7158270687193941, en40[0], 1e-5)
        assertEquals(0.9185534764557e-5, en40[1], 1e-5 * 0.9185534764557e-5 * 1e2)
        assertEquals(0.2841637457458, en40[2], 1e-5)
        // hasta 4e10 (lo que pide el fichero), la masa también se conserva
        val r4 = exito(Cinetica.simular(rob, emptyMap(), doubleArrayOf(1.0, 0.0, 0.0), 4e10, Contexto(), puntos = 81, logaritmico = true)).valor
        assertTrue(r4.derivaConservadas <= 1e-10)
    }

    @Test
    fun `Michaelis-Menten por estado estacionario frente al mecanismo completo`() {
        val mm = red("E + S -> C : k1\nC -> E + S : km1\nC -> E + P : k2")
        val par = mapOf("k1" to 10.0, "km1" to 5.0, "k2" to 2.0)
        // E₀ ≪ S₀: la aproximación de estado estacionario sobre E y C se pega al mecanismo
        val pequena = exito(Cinetica.simular(mm, par, doubleArrayOf(0.01, 10.0, 0.0, 0.0), 800.0, Contexto(), intermedias = listOf("E", "C"))).valor
        val qss = pequena.aproximacion!!
        assertTrue(qss.diferencia < 2e-3, "diferencia ${qss.diferencia}")
        // con E₀ comparable a S₀ ya no vale
        val grande = exito(Cinetica.simular(mm, par, doubleArrayOf(5.0, 10.0, 0.0, 0.0), 10.0, Contexto(), intermedias = listOf("E", "C"))).valor
        assertTrue(grande.aproximacion!!.diferencia > 10 * qss.diferencia, "${grande.aproximacion.diferencia}")
        // dP/dt por estado estacionario es Vmax·S/(Km + S) con Vmax = k₂E₀ y Km = (k₋₁ + k₂)/k₁
        val i = qss.t.indices.first { qss.t[it] > 100 }
        val sS = qss.y[i][1]
        val c = qss.y[i][2]
        assertEquals(0.01 * sS / (0.7 + sS), c, 1e-9)
    }

    @Test
    fun `datos sinteticos recuperan k`() {
        val r = red("A -> B : k1\nB -> C : k2")
        val t = doubleArrayOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0, 10.0)
        val exacto = exito(Cinetica.simular(r, mapOf("k1" to 1.3, "k2" to 0.4), doubleArrayOf(1.0, 0.0, 0.0), 10.0, Contexto(), tiempos = t, rtol = 1e-12)).valor
        val datos = Array(t.size) { doubleArrayOf(exacto.y[it][1], exacto.y[it][2]) }
        val a = exito(Cinetica.ajustar(r, mapOf("k1" to 0.5, "k2" to 1.0), listOf("k1", "k2"), doubleArrayOf(1.0, 0.0, 0.0), t, listOf("B", "C"), datos, Contexto()))
        assertEquals(MetodoId.REAC_AJUSTE_K, a.metodo)
        assertEquals(1.3, a.valor.parametros[0], 1e-6)
        assertEquals(0.4, a.valor.parametros[1], 1e-6)
        // con ruido, el IC 95 % contiene los verdaderos
        val rng = Rng(5)
        val ruido = Array(t.size) { k -> DoubleArray(2) { datos[k][it] + 0.005 * rng.siguienteNormal() } }
        val b = exito(Cinetica.ajustar(r, mapOf("k1" to 0.5, "k2" to 1.0), listOf("k1", "k2"), doubleArrayOf(1.0, 0.0, 0.0), t, listOf("B", "C"), ruido, Contexto())).valor
        for ((k, v) in listOf(1.3, 0.4).withIndex()) assertTrue(v in b.intervalos!![k].first..b.intervalos[k].second, "${b.intervalos[k]}")
    }

    @Test
    fun `la estocastica se acerca a la determinista con muchas moleculas`() {
        val r = exito(Cinetica.estocastico(red("A -> B : k"), mapOf("k" to 0.5), longArrayOf(1000, 0), 4.0, 200, 11, 41, Contexto()))
        assertEquals(MetodoId.REAC_CINETICA_ESTOCASTICA, r.metodo)
        val v = r.valor
        for (k in v.ensayo.t.indices) {
            val p = exp(-0.5 * v.ensayo.t[k])
            val sigma = sqrt(1000 * p * (1 - p) / 200)
            assertEquals(1000 * p, v.ensayo.media[k][0], 5 * sigma + 1e-9)
            assertEquals(1000 * p, v.determinista[k][0], 1e-4)
        }
    }

    @Test
    fun `escala de las concentraciones en segundo orden`() {
        CasosDeEscala.paraCadaEscala { s ->
            val r = exito(Cinetica.simular(red("A + B -> C : k"), mapOf("k" to 2.0 / s), doubleArrayOf(1.0 * s, 0.5 * s, 0.0), 3.0, Contexto())).valor
            val base = exito(Cinetica.simular(red("A + B -> C : k"), mapOf("k" to 2.0), doubleArrayOf(1.0, 0.5, 0.0), 3.0, Contexto())).valor
            var d = 0.0
            for (i in r.t.indices) for (j in 0..2) d = max(d, abs(r.y[i][j] / s - base.y[i][j]))
            assertTrue(d < 1e-8, "escala $s: $d")
        }
    }

    @Test
    fun `errores tipados`() {
        val r = red("A -> B : k")
        assertIs<ErrorNumerico.ParametroInvalido>(error(Cinetica.simular(r, mapOf("k" to 1.0), doubleArrayOf(1.0), 1.0, Contexto())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Cinetica.simular(r, mapOf("k" to 1.0), doubleArrayOf(-1.0, 0.0), 1.0, Contexto())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Cinetica.simular(r, mapOf("k" to 1.0), doubleArrayOf(1.0, 0.0), 1.0, Contexto(), intermedias = listOf("X"))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Cinetica.ajustar(r, mapOf("k" to 1.0), listOf("q"), doubleArrayOf(1.0, 0.0), doubleArrayOf(1.0, 2.0), listOf("B"), arrayOf(doubleArrayOf(0.5), doubleArrayOf(0.7)), Contexto())))
    }
}
