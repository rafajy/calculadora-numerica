package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.RelojFalso
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Referencias: S(N) = Σ 1/k², k=1..N = ζ(2) − ψ₁(N+1), calculada con mpmath 1.4.1 a 60 dígitos
 * (tools/referencia/basilea.py) y redondeada a double.
 */
class SumaCompensadaTest {
    private val holgados = Limites(Long.MAX_VALUE, Long.MAX_VALUE, 1_000_000L)

    @Test
    fun `Neumaier recupera lo que la suma ingenua pierde`() {
        val datos = doubleArrayOf(1.0, 1e100, 1.0, -1e100)
        assertEquals(0.0, datos.fold(0.0) { a, x -> a + x }, "la suma ingenua da 0 (el ejemplo es válido)")
        val acc = AcumuladorNeumaier()
        for (x in datos) acc.sumar(x)
        assertEquals(2.0, acc.total())
    }

    @Test
    fun `diez millones de 0_1 suman 1000000 con error de un ulp`() {
        val acc = AcumuladorNeumaier()
        repeat(10_000_000) { acc.sumar(0.1) }
        // 0.1 como double vale 0.1000000000000000055511151231257827…; la suma exacta es 1000000.0000000000555…
        assertCercano(1_000_000.0, acc.total(), tolRel = 2e-16)
    }

    @Test
    fun `serie de Basilea contra mpmath`() {
        val referencias = mapOf(
            10L to 1.5497677311665408,
            1_000L to 1.64393456668156,
            1_000_000L to 1.6449330668487265,
            10_000_000L to 1.6449339668482315,
        )
        for ((n, esperado) in referencias) {
            val r = assertIs<Resultado.Exito<Valor.Escalar>>(
                ejecutarProtegido(SumaCompensada.trabajoBasilea(n), ContextoLimitado(holgados, RelojFalso())),
            )
            assertCercano(esperado, r.valor.valor, tolRel = 4e-16, mensaje = "N=$n")
        }
    }

    @Test
    fun `la suma es lineal en la escala`() {
        val n = 100_000
        val base = 1.6449240668982263 // S(100000) = ζ(2) − ψ₁(100001), mpmath 1.4.1 (basilea.py)
        CasosDeEscala.paraCadaEscala { s ->
            val acc = AcumuladorNeumaier()
            for (k in n downTo 1) acc.sumar(s / (k.toDouble() * k))
            assertCercano(s * base, acc.total(), tolRel = 4e-16)
        }
    }

    @Test
    fun `el resultado cumple el formato comun`() {
        val r = assertIs<Resultado.Exito<Valor.Escalar>>(
            ejecutarProtegido(SumaCompensada.trabajoBasilea(1_000_000L, bloque = 100_000), ContextoLimitado(holgados, RelojFalso())),
        )
        assertEquals(MetodoId.SUMA_COMPENSADA, r.metodo)
        assertEquals(CriterioParada.PasosFijos(1_000_000L), r.criterioParada)
        assertEquals(1_000_000L, r.evaluaciones)
        assertEquals(10, r.iteraciones, "una iteración por bloque")
        val err = r.errorEstimado!!
        assertTrue(err.absoluto!! in 1e-17..1e-14, "cota ≈ 2·u·Σ|x| = ${err.absoluto}")
        assertEquals(OrigenError.COTA_TEORICA, err.origen)
        assertTrue(r.residuo == null)
    }

    @Test
    fun `el progreso es monotono y acaba en 1`() {
        val vistos = mutableListOf<Double?>()
        val ctx = ContextoLimitado(holgados, RelojFalso(), alProgreso = { f, _ -> vistos += f })
        ejecutarProtegido(SumaCompensada.trabajoBasilea(1_000_000L, bloque = 100_000), ctx)
        val fracciones = vistos.filterNotNull()
        assertTrue(fracciones.size >= 10, "se esperaban al menos 10 avisos, hubo ${fracciones.size}")
        assertEquals(fracciones.sorted(), fracciones, "progreso no decreciente")
        assertEquals(1.0, fracciones.last())
    }

    @Test
    fun `se puede cancelar entre bloques y se devuelve Fallo tipado`() {
        var cancelar = false
        val ctx = ContextoLimitado(holgados, RelojFalso(), cancelado = { cancelar }, alProgreso = { f, _ -> if ((f ?: 0.0) >= 0.3) cancelar = true })
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(SumaCompensada.trabajoBasilea(1_000_000L, bloque = 10_000), ctx))
        assertEquals(ErrorNumerico.Cancelado, f.error)
        assertTrue(f.evaluaciones in 300_000L..320_000L, "se debió parar justo tras el 30 %: ${f.evaluaciones}")
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        val ctx = ContextoLimitado(Limites(500_000L, 60_000L, 10L), RelojFalso())
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(SumaCompensada.trabajoBasilea(1_000_000L, bloque = 100_000), ctx))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(f.error)
    }

    @Test
    fun `numero de terminos no positivo es un parametro invalido`() {
        val f = assertIs<Resultado.Fallo>(
            ejecutarProtegido(SumaCompensada.trabajoBasilea(0L), ContextoLimitado(holgados, RelojFalso())),
        )
        assertIs<ErrorNumerico.ParametroInvalido>(f.error)
    }
}
