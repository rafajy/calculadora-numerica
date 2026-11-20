package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25F (PM09): ecuaciones con retardo y estocásticas. Validación del fichero: y′ = −y(t − 1) con historia 1 da 1 − t en [0, 1] y
 * 1 − t + (t − 1)²/2 en [1, 2]; Ornstein–Uhlenbeck con varianza estacionaria σ²/(2θ); browniano geométrico con E[X] = X₀e^(μt); orden fuerte 0,5
 * (Euler–Maruyama) y 1 (Milstein). Más: las discontinuidades propagadas, dos retardos, la reproducibilidad con semilla y los errores.
 */
class RetardoEstocasticasTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private val decaimiento = ProblemaRetardo(
        f = { _, _, r -> doubleArrayOf(-r[0][0]) }, retardos = doubleArrayOf(1.0), historia = { doubleArrayOf(1.0) }, t0 = 0.0, t1 = 3.0,
    )

    @Test
    fun `y prima igual a menos y retardada por el metodo de los pasos`() {
        val s = exito(Retardo.resolver(decaimiento))
        assertEquals(MetodoId.DDE_PASOS, s.metodo)
        for (t in listOf(0.25, 0.5, 1.0)) assertEquals(1 - t, s.valor.valor(t)[0], 1e-10, "t = $t")
        for (t in listOf(1.25, 1.5, 2.0)) assertEquals(1 - t + (t - 1) * (t - 1) / 2, s.valor.valor(t)[0], 1e-10, "t = $t")
        val t = 2.5
        assertEquals(1 - t + (t - 1) * (t - 1) / 2 - (t - 2) * (t - 2) * (t - 2) / 6, s.valor.valor(t)[0], 1e-9)
        // los saltos de la derivada en t = 1, 2 (y 0) son extremos de paso
        assertTrue(s.valor.discontinuidades.any { abs(it - 1.0) < 1e-15 } && s.valor.discontinuidades.any { abs(it - 2.0) < 1e-15 })
        assertTrue(s.comprobacion!!.superada)
        // escala: s·y con historia s
        CasosDeEscala.paraCadaEscala { k ->
            val p = ProblemaRetardo({ _, _, r -> doubleArrayOf(-r[0][0]) }, doubleArrayOf(1.0), { doubleArrayOf(k) }, 0.0, 2.0)
            assertEquals(-0.5 * k, exito(Retardo.resolver(p)).valor.valor(2.0)[0], 1e-10 * k)
        }
    }

    @Test
    fun `dos retardos y una historia no constante`() {
        // y′ = y(t − 1) − y(t − 0,5) con y = t en t ≤ 0: en [0, 0,5], y′ = (t − 1) − (t − 0,5) = −0,5 → y = −t/2
        val p = ProblemaRetardo({ _, _, r -> doubleArrayOf(r[0][0] - r[1][0]) }, doubleArrayOf(1.0, 0.5), { t -> doubleArrayOf(t) }, 0.0, 2.0)
        val s = exito(Retardo.resolver(p)).valor
        assertEquals(-0.2, s.valor(0.4)[0], 1e-10)
        // las discontinuidades combinan los dos retardos: 0,5, 1, 1,5, 2
        for (d in listOf(0.5, 1.0, 1.5)) assertTrue(s.discontinuidades.any { abs(it - d) < 1e-14 }, "falta $d en ${s.discontinuidades.toList()}")
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Retardo.resolver(p.copy(retardos = doubleArrayOf(0.0)))).error)
    }

    @Test
    fun `Ornstein-Uhlenbeck tiene varianza estacionaria sigma cuadrado entre 2 theta`() {
        val theta = 1.0; val sigma = 1.0
        val p = ProblemaEstocastico({ _, x -> doubleArrayOf(-theta * x[0]) }, { _, _ -> doubleArrayOf(sigma) }, doubleArrayOf(0.0), 0.0, 10.0)
        val r = exito(Estocasticas.simular(p, EsquemaEde.EULER_MARUYAMA, pasos = 1000, trayectorias = 4000, semilla = 7))
        assertEquals(MetodoId.EDE_EULER_MARUYAMA, r.metodo)
        val f = r.valor.finales.map { it[0] }
        val media = f.average()
        val varianza = f.sumOf { (it - media) * (it - media) } / (f.size - 1)
        assertEquals(sigma * sigma / (2 * theta), varianza, 0.05)
        assertEquals(0.0, media, 0.05)
        // la banda del 90 % contiene ±1,645·√0,5 al final
        val k = r.valor.ts.size - 1
        assertEquals(-1.645 * sqrt(0.5), r.valor.p05[k][0], 0.08)
        assertEquals(1.645 * sqrt(0.5), r.valor.p95[k][0], 0.08)
        // misma semilla, mismo resultado
        val r2 = exito(Estocasticas.simular(p, EsquemaEde.EULER_MARUYAMA, pasos = 1000, trayectorias = 4000, semilla = 7))
        assertContentEquals(r.valor.finales[17], r2.valor.finales[17])
    }

    @Test
    fun `browniano geometrico con E de X igual a X0 por e elevado a mu t`() {
        val mu = 0.5; val sigma = 0.3
        val gbm = ProblemaEstocastico({ _, x -> doubleArrayOf(mu * x[0]) }, { _, x -> doubleArrayOf(sigma * x[0]) }, doubleArrayOf(1.0), 0.0, 1.0)
        for (esquema in EsquemaEde.entries) {
            val r = exito(Estocasticas.simular(gbm, esquema, pasos = 500, trayectorias = 10_000, semilla = 11))
            val k = r.valor.ts.size - 1
            assertEquals(exp(mu), r.valor.media[k][0], 0.02, "$esquema")
            if (esquema == EsquemaEde.MILSTEIN) assertEquals(MetodoId.EDE_MILSTEIN, r.metodo)
        }
    }

    @Test
    fun `orden fuerte 0,5 y 1`() {
        val gbm = ProblemaEstocastico({ _, x -> doubleArrayOf(0.5 * x[0]) }, { _, x -> doubleArrayOf(0.8 * x[0]) }, doubleArrayOf(1.0), 0.0, 1.0)
        val o = exito(Estocasticas.ordenes(gbm, trayectorias = 1000, semilla = 3))
        assertEquals(MetodoId.EDE_ORDEN, o.metodo)
        assertEquals(0.5, o.valor.ordenFuerte[EsquemaEde.EULER_MARUYAMA]!!, 0.15)
        assertEquals(1.0, o.valor.ordenFuerte[EsquemaEde.MILSTEIN]!!, 0.15)
        // el error fuerte de Milstein es menor que el de Euler–Maruyama con el paso más fino
        assertTrue(o.valor.errores[EsquemaEde.MILSTEIN]!!.last() < o.valor.errores[EsquemaEde.EULER_MARUYAMA]!!.last())
    }

    @Test
    fun `errores`() {
        val p = ProblemaEstocastico({ _, x -> x }, { _, _ -> doubleArrayOf(1.0) }, doubleArrayOf(1.0), 0.0, 1.0)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Estocasticas.simular(p, EsquemaEde.EULER_MARUYAMA, 0, 10, 1)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Estocasticas.simular(p.copy(t1 = -1.0), EsquemaEde.EULER_MARUYAMA, 10, 10, 1)).error)
        // una trayectoria que explota: fallo tipado, no NaN
        val explota = ProblemaEstocastico({ _, x -> doubleArrayOf(x[0] * x[0] * x[0]) }, { _, _ -> doubleArrayOf(0.1) }, doubleArrayOf(10.0), 0.0, 10.0)
        assertIs<Resultado.Fallo>(Estocasticas.simular(explota, EsquemaEde.EULER_MARUYAMA, 100, 5, 1))
    }
}
