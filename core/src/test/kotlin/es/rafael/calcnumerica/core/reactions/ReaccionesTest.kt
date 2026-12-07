package es.rafael.calcnumerica.core.reactions

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 24D (T6): el motor de compartimentos y reacciones. Validación del fichero: SIR escrito como reacciones da las mismas ecuaciones que a mano;
 * detecta S + I + R = N sola; la media de 1000 trayectorias de Gillespie de un nacimiento y muerte lineal cae en el intervalo de la EDO; misma
 * semilla, misma trayectoria. Más: la acción de masas, el jacobiano analítico frente al numérico, las cantidades conservadas de una red enzimática,
 * el tau-leaping con la media estacionaria de inmigración y muerte, el muestreo de Poisson, la escala y los errores.
 */
class ReaccionesTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private fun red(t: String) = exito(Reacciones.leer(t)).valor
    private fun modelo(r: RedReacciones, p: Map<String, Double>) = (Reacciones.compilar(r, p, Contexto()) as Analizado.Ok).valor

    private val sir = "S + I -> 2 I : beta*S*I/N\nI -> R : gamma*I"

    @Test
    fun `lectura - especies, coeficientes, fuentes, sumideros y comentarios`() {
        val r = red("# un comentario\nA + 2B -> C : k1\nC → A + 2 B : k2*C\n-> A : mu   # fuente\nB -> ∅ : d\n2*C -> 0 : k3")
        assertEquals(listOf("A", "B", "C"), r.especies)
        assertEquals(5, r.reacciones.size)
        // matriz estequiométrica neta (especies × reacciones)
        assertContentEquals(intArrayOf(-1, 1, 1, 0, 0), r.estequiometria[0])
        assertContentEquals(intArrayOf(-2, 2, 0, -1, 0), r.estequiometria[1])
        assertContentEquals(intArrayOf(1, -1, 0, 0, -2), r.estequiometria[2])
        assertTrue(r.reacciones[0].accionMasas) // «k1» no contiene especies
        assertFalse(r.reacciones[1].accionMasas) // «k2*C» es la velocidad completa
        assertTrue(r.reacciones[4].accionMasas)
        assertEquals(2, r.reacciones[4].reactivos[2])
    }

    @Test
    fun `errores de lectura con su linea`() {
        fun motivo(t: String) = error(Reacciones.leer(t)).mensaje
        assertTrue("línea 2" in motivo("A -> B : k\nA B : k"), motivo("A -> B : k\nA B : k"))
        assertTrue("velocidad" in motivo("A -> B"))
        assertTrue("línea 1" in motivo("A + -> B : k"))
        assertTrue("línea 1" in motivo("2.5 A -> B : k"))
        assertTrue("vací" in motivo("# nada"))
        assertTrue("t" in motivo("t -> A : k"))
        assertTrue("nada" in motivo("-> : k"))
    }

    @Test
    fun `SIR escrito como reacciones da las mismas ecuaciones que a mano y detecta S + I + R`() {
        val r = red(sir)
        assertEquals(listOf("S", "I", "R"), r.especies)
        val beta = 0.3
        val gamma = 0.1
        val n = 1000.0
        val m = modelo(r, mapOf("beta" to beta, "gamma" to gamma, "N" to n))
        val rng = Rng(5)
        val dy = DoubleArray(3)
        repeat(20) {
            val x = DoubleArray(3) { rng.siguienteDouble(0.0, 1000.0) }
            m.sistema.campo.evaluar(0.0, x, dy)
            val inf = beta * x[0] * x[1] / n
            assertEquals(-inf, dy[0], 1e-12 * abs(inf))
            assertEquals(inf - gamma * x[1], dy[1], 1e-12 * (abs(inf) + gamma * x[1]))
            assertEquals(gamma * x[1], dy[2], 1e-12 * gamma * x[1])
        }
        val c = Reacciones.conservadas(r)
        assertEquals(1, c.size)
        assertContentEquals(intArrayOf(1, 1, 1), c[0])
        assertEquals(listOf("dS/dt = −beta*S*I/N", "dI/dt = beta*S*I/N − gamma*I", "dR/dt = gamma*I"), Reacciones.ecuaciones(r))
        // la misma red por acción de masas (b = β/N)
        val am = modelo(red("S + I -> 2 I : b\nI -> R : g"), mapOf("b" to beta / n, "g" to gamma))
        val x = doubleArrayOf(900.0, 80.0, 20.0)
        val d1 = DoubleArray(3)
        val d2 = DoubleArray(3)
        m.sistema.campo.evaluar(0.0, x, d1)
        am.sistema.campo.evaluar(0.0, x, d2)
        for (i in 0 until 3) assertEquals(d1[i], d2[i], 1e-12 * abs(d1[i]))
        assertEquals(listOf("dS/dt = −b*S*I", "dI/dt = b*S*I − g*I", "dR/dt = g*I"), Reacciones.ecuaciones(red("S + I -> 2 I : b\nI -> R : g")))
    }

    @Test
    fun `cantidades conservadas de la red enzimatica de Michaelis-Menten`() {
        // E + S ⇌ C → E + P: se conservan E + C (enzima) y S + C + P (sustrato)
        val r = red("E + S -> C : k1\nC -> E + S : km1\nC -> E + P : k2")
        val c = Reacciones.conservadas(r).map { v -> r.especies.indices.associate { r.especies[it] to v[it] } }
        assertEquals(2, c.size)
        // el espacio que generan contiene E + C y S + C + P
        fun enEspacio(objetivo: Map<String, Int>): Boolean {
            // con dos vectores enteros, objetivo = a·c0 + b·c1 para algún (a, b) racional: se comprueba con determinantes 2×2 en todas las parejas
            val esp = r.especies
            val m = listOf(esp.map { c[0][it]!!.toDouble() }, esp.map { c[1][it]!!.toDouble() }, esp.map { (objetivo[it] ?: 0).toDouble() })
            // rango 2 de la matriz 3 × n
            for (i in esp.indices) for (j in esp.indices) for (k in esp.indices) {
                val det = m[0][i] * (m[1][j] * m[2][k] - m[1][k] * m[2][j]) - m[0][j] * (m[1][i] * m[2][k] - m[1][k] * m[2][i]) + m[0][k] * (m[1][i] * m[2][j] - m[1][j] * m[2][i])
                if (abs(det) > 1e-9) return false
            }
            return true
        }
        assertTrue(enEspacio(mapOf("E" to 1, "C" to 1)))
        assertTrue(enEspacio(mapOf("S" to 1, "C" to 1, "P" to 1)))
        // una red abierta (con fuente) no conserva nada
        assertTrue(Reacciones.conservadas(red("-> A : k\nA -> : d")).isEmpty())
    }

    @Test
    fun `el jacobiano analitico coincide con el numerico`() {
        val r = red("A + 2 B -> C : k1\nC -> A + 2 B : k2*C^2/(1 + C)\n-> A : mu\nB -> : d*B*exp(-t)")
        val m = modelo(r, mapOf("k1" to 0.7, "k2" to 1.3, "mu" to 0.2, "d" to 0.4))
        assertTrue(m.jacobianoAnalitico)
        val x = doubleArrayOf(1.3, 0.8, 2.1)
        val t = 0.6
        val j = Array(3) { DoubleArray(3) }
        assertTrue(m.sistema.jacobiano!!.evaluar(t, x, j))
        val f0 = DoubleArray(3)
        val f1 = DoubleArray(3)
        for (k in 0 until 3) {
            val h = 1e-6
            val xp = x.copyOf().also { it[k] += h }
            val xm = x.copyOf().also { it[k] -= h }
            m.sistema.campo.evaluar(t, xp, f1)
            m.sistema.campo.evaluar(t, xm, f0)
            for (i in 0 until 3) assertEquals((f1[i] - f0[i]) / (2 * h), j[i][k], 1e-7)
        }
        // la rígida de Robertson con un implícito: con el jacobiano analítico el BDF2 adaptativo llega igual que RK45 a la conservación A + B + C = 1
        val rob = red("A -> B : 0.04\n2 B -> B + C : 3e7\nB + C -> A + C : 1e4")
        val mr = modelo(rob, emptyMap())
        val s = exito(Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, mr.sistema, 0.0, 40.0, doubleArrayOf(1.0, 0.0, 0.0), OpcionesEdo(rtol = 1e-6, comprobar = false))).valor
        val fin = s.final()
        assertEquals(1.0, fin.sum(), 1e-9)
        assertEquals(0.7158, fin[0], 2e-3) // A(40) ≈ 0,7158 (Hairer y Wanner, Solving ODE II, §IV.1)
    }

    @Test
    fun `muestreo de Poisson - media y varianza para lambda pequeno y grande`() {
        for ((lambda, n) in listOf(0.5 to 40_000, 5.0 to 40_000, 50.0 to 40_000, 2000.0 to 20_000)) {
            val rng = Rng(123)
            var s = 0.0
            var s2 = 0.0
            repeat(n) { val k = Estocastico.poisson(rng, lambda).toDouble(); s += k; s2 += k * k }
            val media = s / n
            val varianza = s2 / n - media * media
            assertEquals(lambda, media, 5 * sqrt(lambda / n), "λ = $lambda")
            assertEquals(lambda, varianza, 8 * lambda * sqrt(2.0 / n) + 1e-9, "λ = $lambda varianza")
        }
        assertEquals(0L, Estocastico.poisson(Rng(1), 0.0))
    }

    @Test
    fun `nacimiento y muerte lineal - la media de 1000 trayectorias de Gillespie cae en el intervalo de la EDO`() {
        val lambda = 1.0
        val mu = 0.5
        val x0 = 20L
        val t = 2.0
        val m = modelo(red("X -> 2 X : la\nX -> : mu"), mapOf("la" to lambda, "mu" to mu))
        val r = exito(Estocastico.gillespie(m, longArrayOf(x0), t, realizaciones = 1000, semilla = 2024, puntos = 21))
        assertEquals(MetodoId.REAC_GILLESPIE, r.metodo)
        val e = r.valor
        val k = e.t.size - 1
        val g = lambda - mu
        val mediaExacta = x0 * exp(g * t)
        val varExacta = x0 * (lambda + mu) / g * exp(g * t) * (exp(g * t) - 1)
        val se = sqrt(varExacta / 1000)
        assertEquals(mediaExacta, e.media[k][0], 4 * se)
        // la varianza muestral también
        val v = e.finales.map { it[0] }.let { xs -> val mm = xs.average(); xs.sumOf { (it - mm) * (it - mm) } / (xs.size - 1) }
        assertEquals(varExacta, v, 0.2 * varExacta)
        // bandas ordenadas
        assertTrue(e.p05[k][0] <= e.media[k][0] && e.media[k][0] <= e.p95[k][0])
    }

    @Test
    fun `misma semilla, misma trayectoria`() {
        val m = modelo(red(sir), mapOf("beta" to 0.3, "gamma" to 0.1, "N" to 200.0))
        val a = exito(Estocastico.gillespie(m, longArrayOf(195, 5, 0), 50.0, 3, 77, 51)).valor
        val b = exito(Estocastico.gillespie(m, longArrayOf(195, 5, 0), 50.0, 3, 77, 51)).valor
        for (r in 0 until 3) for (k in a.t.indices) assertContentEquals(a.trayectorias[r][k], b.trayectorias[r][k])
        val c = exito(Estocastico.gillespie(m, longArrayOf(195, 5, 0), 50.0, 3, 78, 51)).valor
        assertTrue((0 until 3).any { r -> a.t.indices.any { !a.trayectorias[r][it].contentEquals(c.trayectorias[r][it]) } })
        // S + I + R = N en cada instante de cada trayectoria
        for (r in 0 until 3) for (k in a.t.indices) assertEquals(200.0, a.trayectorias[r][k].sum(), 0.0)
        val tl = exito(Estocastico.tauLeaping(m, longArrayOf(195, 5, 0), 50.0, 3, 77, 51)).valor
        val tl2 = exito(Estocastico.tauLeaping(m, longArrayOf(195, 5, 0), 50.0, 3, 77, 51)).valor
        for (r in 0 until 3) for (k in tl.t.indices) assertContentEquals(tl.trayectorias[r][k], tl2.trayectorias[r][k])
        for (r in 0 until 3) for (k in tl.t.indices) assertEquals(200.0, tl.trayectorias[r][k].sum(), 0.0)
    }

    @Test
    fun `inmigracion y muerte con tau-leaping - media estacionaria k entre mu`() {
        val m = modelo(red("-> X : k\nX -> : mu"), mapOf("k" to 50.0, "mu" to 0.1))
        val r = exito(Estocastico.tauLeaping(m, longArrayOf(0), 100.0, realizaciones = 400, semilla = 9, puntos = 11))
        assertEquals(MetodoId.REAC_TAU_LEAPING, r.metodo)
        val e = r.valor
        val k = e.t.size - 1
        // estacionaria: Poisson de media k/μ = 500 (a t = 100, 1 − e^(−10) ≈ 1)
        val media = 500 * (1 - exp(-10.0))
        assertEquals(media, e.media[k][0], 4 * sqrt(media / 400) + 2.0)
        assertTrue(e.pasos < 400L * 100 * 50 / 10, "tau-leaping debe dar menos pasos que eventos: ${e.pasos}")
        // Gillespie da lo mismo
        val g = exito(Estocastico.gillespie(m, longArrayOf(0), 100.0, 200, 9, 11)).valor
        assertEquals(media, g.media[k][0], 4 * sqrt(media / 200))
    }

    @Test
    fun `la EDO de la red escalada y los errores del motor estocastico`() {
        // escala: concentraciones ×s con constantes de segundo orden ÷s dan la misma dinámica relativa
        CasosDeEscala.paraCadaEscala { s ->
            val m = modelo(red("A + B -> C : k"), mapOf("k" to 2.0 / s))
            val sol = exito(Integrador.resolver(MetodoId.EDO_RK45, m.sistema, 0.0, 1.0, doubleArrayOf(1.0 * s, 0.5 * s, 0.0), OpcionesEdo(rtol = 1e-11, comprobar = false))).valor.final()
            // A − B = 0,5·s se conserva; B(t) = 0,5·0,5/(e^(0,5·2·t) − 0,5)·... (forma cerrada de A + B → C con A₀ ≠ B₀)
            val a0 = 1.0
            val b0 = 0.5
            val kk = 2.0
            val b = b0 * (a0 - b0) / (a0 * exp((a0 - b0) * kk) - b0)
            assertEquals(b * s, sol[1], 1e-9 * s)
            assertEquals(0.5 * s, sol[0] - sol[1], 1e-9 * s)
        }
        val m = modelo(red("A -> B : k*(A - 5)"), mapOf("k" to 1.0))
        assertTrue("negativa" in error(Estocastico.gillespie(m, longArrayOf(2, 0), 1.0, 1, 1, 11)).mensaje)
        val ok = modelo(red("A -> B : k"), mapOf("k" to 1.0))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Estocastico.gillespie(ok, longArrayOf(-1, 0), 1.0, 1, 1, 11)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Estocastico.gillespie(ok, longArrayOf(1), 1.0, 1, 1, 11)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Estocastico.gillespie(ok, longArrayOf(1, 0), 0.0, 1, 1, 11)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Estocastico.gillespie(ok, longArrayOf(1, 0), 1.0, 0, 1, 11)))
        // un parámetro sin valor: error al compilar con su nombre
        val falta = Reacciones.compilar(red("A -> B : k"), emptyMap(), Contexto())
        assertTrue("k" in assertIs<Analizado.Error>(falta).error.mensaje)
    }
}
