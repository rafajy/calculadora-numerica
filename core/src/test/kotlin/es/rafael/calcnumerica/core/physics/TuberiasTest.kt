package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26N (PF07): fluidos en tuberías. Validación del fichero: laminar f = 64/Re; Haaland se separa de Colebrook menos de un 2 %; la red cumple
 * la continuidad en cada nudo y la suma de pérdidas nula en cada malla. Más: Colebrook contra mpmath, el caudal de un tramo entre dos depósitos
 * contra mpmath, Newton frente a Cross, la escala y los errores.
 */
class TuberiasTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `laminar 64 entre Re`() {
        // agua a 1 mm/s en 1 cm: Re = 10
        val r = exito(Tuberias.tuberia(0.01, 0.0, 1e-3 * PI * 0.01 * 0.01 / 4, 1e-6, 1.0, 1000.0))
        assertEquals(RegimenFlujo.LAMINAR, r.valor.regimen)
        assertEquals(64 / r.valor.reynolds, r.valor.friccion, 0.0)
        // Hagen–Poiseuille: h = 32νLV/(gD²)
        assertEquals(32 * 1e-6 * 1.0 * 1e-3 / (Tuberias.G * 1e-4), r.valor.perdidaCarga, 1e-15)
        assertEquals(MetodoId.FIS_TUBERIA, r.metodo)
    }

    @Test
    fun `Colebrook frente a mpmath`() {
        for (f in ReferenciasFase26.COLEBROOK) assertEquals(f[2], Tuberias.colebrook(f[0], f[1], ctx)!!, 1e-14 * f[2], "Re = ${f[0]}, ε/D = ${f[1]}")
    }

    @Test
    fun `Haaland se separa de Colebrook menos de un 2 por ciento`() {
        var peor = 0.0
        for (e in -6..0) for (k in 0..40) {
            val re = 4e3 * (1e8 / 4e3).pow(k / 40.0)
            val rug = if (e == 0) 0.05 else 10.0.pow(e)
            val c = Tuberias.colebrook(re, rug, ctx)!!
            peor = maxOf(peor, abs(Tuberias.haaland(re, rug) - c) / c)
        }
        assertTrue(peor < 0.02, "máx desviación $peor")
    }

    @Test
    fun `una tuberia turbulenta y la escala del caudal`() {
        val r = exito(Tuberias.tuberia(0.2, 5e-5, 0.05, 1e-6, 1000.0, 1000.0))
        assertEquals(RegimenFlujo.TURBULENTO, r.valor.regimen)
        assertTrue(r.comprobacion!!.superada)
        assertEquals(1000 * Tuberias.G * r.valor.perdidaCarga, r.valor.caidaPresion, 1e-9)
        // h_f ∝ L y ρ·g·h_f ∝ ρ
        CasosDeEscala.paraCadaEscala(doubleArrayOf(1e-3, 1.0, 1e3)) { c ->
            val s = exito(Tuberias.tuberia(0.2, 5e-5, 0.05, 1e-6, 1000.0 * c, 1000.0))
            assertEquals(r.valor.perdidaCarga * c, s.valor.perdidaCarga, 1e-12 * s.valor.perdidaCarga)
        }
    }

    @Test
    fun `el caudal entre dos depositos frente a mpmath`() {
        val nudos = listOf(NudoRed("A", 100.0, 0.0), NudoRed("B", 80.0, 0.0))
        val tramos = listOf(TramoRed(0, 1, 1000.0, 0.2, 5e-5))
        val r = exito(Tuberias.red(nudos, tramos, 1e-6))
        assertEquals(ReferenciasFase26.CAUDAL_TRAMO, r.valor.caudales[0], 1e-12)
        assertEquals(20.0, r.valor.perdidas[0], 1e-9)
        assertEquals(MetodoId.FIS_RED_TUBERIAS, r.metodo)
    }

    @Test
    fun `una red con mallas cumple continuidad y mallas y Newton coincide con Cross`() {
        // dos depósitos (A a 100 m, E a 90 m), tres nudos de demanda y dos mallas
        val nudos = listOf(NudoRed("A", 100.0, 0.0), NudoRed("B", null, 0.03), NudoRed("C", null, 0.02), NudoRed("D", null, 0.04), NudoRed("E", 90.0, 0.0))
        val tramos = listOf(
            TramoRed(0, 1, 500.0, 0.3, 5e-5), TramoRed(1, 2, 400.0, 0.2, 5e-5), TramoRed(2, 3, 300.0, 0.2, 5e-5),
            TramoRed(1, 3, 600.0, 0.25, 5e-5), TramoRed(4, 3, 800.0, 0.2, 5e-5), TramoRed(0, 2, 900.0, 0.15, 5e-5),
        )
        val r = exito(Tuberias.red(nudos, tramos, 1e-6))
        val v = r.valor
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        // dos mallas del grafo y una más entre los dos depósitos (a través de la tierra: su diferencia de alturas)
        assertEquals(3, v.numeroMallas)
        assertTrue(v.continuidad < 1e-10 * 0.09, "continuidad ${v.continuidad}")
        assertTrue(v.mallas < 1e-8, "mallas ${v.mallas}")
        assertTrue(v.discrepanciaCross < 1e-7, "Newton–Cross ${v.discrepanciaCross}")
        // la demanda total sale de los depósitos (A por los tramos 1 y 6, E por el 5)
        assertEquals(0.09, v.caudales[0] + v.caudales[5] + v.caudales[4], 1e-12)
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>((Tuberias.tuberia(0.0, 0.0, 1.0, 1e-6, 1.0, 1000.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Tuberias.tuberia(0.1, 0.5, 1.0, 1e-6, 1.0, 1000.0) as Resultado.Fallo).error)
        val n = listOf(NudoRed("A", null, 0.1), NudoRed("B", null, 0.0))
        assertIs<ErrorNumerico.ParametroInvalido>((Tuberias.red(n, listOf(TramoRed(0, 1, 1.0, 0.1, 0.0)), 1e-6) as Resultado.Fallo).error)
        val n2 = listOf(NudoRed("A", 10.0, 0.0), NudoRed("B", null, 0.0), NudoRed("C", null, 0.1))
        assertIs<ErrorNumerico.ParametroInvalido>((Tuberias.red(n2, listOf(TramoRed(0, 1, 1.0, 0.1, 0.0)), 1e-6) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Tuberias.red(n2, listOf(TramoRed(0, 0, 1.0, 0.1, 0.0)), 1e-6) as Resultado.Fallo).error)
    }
}
