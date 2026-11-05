package es.rafael.calcnumerica.nativa

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.SumaCompensada
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.testutil.assertCercano
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `:core` ejecutado en ART (móvil o emulador): las MISMAS referencias que en la JVM (riesgo R4 de PLAN.md).
 * Referencias de funciones elementales: tools/referencia/elementales.py (mpmath 1.4.1, correctamente redondeadas).
 */
@RunWith(AndroidJUnit4::class)
class CoreEnDispositivoTest {
    private val holgados = Limites(Long.MAX_VALUE, Long.MAX_VALUE, 1_000_000L)

    @Test
    fun funcionesElementalesAUnUlpDeLaReferencia() {
        val casos = listOf(
            Triple("sin(1)", 0.8414709848078965, Math.sin(1.0)),
            Triple("cos(1)", 0.5403023058681398, Math.cos(1.0)),
            Triple("tan(1)", 1.5574077246549023, Math.tan(1.0)),
            Triple("atan(1)", 0.7853981633974483, Math.atan(1.0)),
            Triple("exp(1)", 2.718281828459045, Math.exp(1.0)),
            Triple("exp(-20)", 2.061153622438558e-09, Math.exp(-20.0)),
            Triple("ln(2)", 0.6931471805599453, Math.log(2.0)),
            Triple("log10(3)", 0.47712125471966244, Math.log10(3.0)),
            Triple("pow(2, 0.5)", 1.4142135623730951, Math.pow(2.0, 0.5)),
            Triple("pow(10, -7.5)", 3.162277660168379e-08, Math.pow(10.0, -7.5)),
            Triple("sinh(1)", 1.1752011936438014, Math.sinh(1.0)),
            Triple("cbrt(2)", 1.2599210498948732, Math.cbrt(2.0)),
            Triple("sin(1e6)", -0.34999350217129294, Math.sin(1e6)),
        )
        for ((nombre, esperado, real) in casos) {
            Log.i("CoreEnDispositivo", "$nombre: ART=$real referencia=$esperado distancia=${(real - esperado) / Math.ulp(esperado)} ulp")
            assertEnUlps(esperado, real, maxUlps = 1, mensaje = nombre)
        }
    }

    @Test
    fun serieDeBasilea() {
        val referencias = mapOf(
            1_000L to 1.64393456668156,
            1_000_000L to 1.6449330668487265,
            10_000_000L to 1.6449339668482315,
        )
        for ((n, esperado) in referencias) {
            val r = assertIs<Resultado.Exito<Valor.Escalar>>(
                ejecutarProtegido(SumaCompensada.trabajoBasilea(n), ContextoLimitado(holgados)),
            )
            assertCercano(esperado, r.valor.valor, tolRel = 4e-16, mensaje = "N=$n")
        }
    }

    @Test
    fun cancelacionYLimitesFuncionanEnART() {
        var cancelar = false
        val cancelado = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000L, bloque = 10_000),
            ContextoLimitado(holgados, cancelado = { cancelar }, alProgreso = { f, _ -> if ((f ?: 0.0) >= 0.5) cancelar = true }),
        )
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(cancelado).error)

        val porTiempo = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000_000_000L),
            ContextoLimitado(Limites(Long.MAX_VALUE, 100L, 10L)),
        )
        assertEquals(ErrorNumerico.LimiteTiempo(100L), assertIs<Resultado.Fallo>(porTiempo).error)

        val porEvaluaciones = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000L, bloque = 100_000),
            ContextoLimitado(Limites(500_000L, 60_000L, 10L)),
        )
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(porEvaluaciones).error)
    }

    @Test
    fun unNaNNuncaEsUnExitoNiEnART() {
        val r = ejecutarProtegido(
            Trabajo<Valor.Escalar> { Resultado.exito(Valor.Escalar(Double.NaN), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA) },
            ContextoLimitado(holgados),
        )
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun rendimientoDeReferencia() {
        val t0 = System.nanoTime()
        val r = ejecutarProtegido(SumaCompensada.trabajoBasilea(10_000_000L), ContextoLimitado(holgados))
        val ms = (System.nanoTime() - t0) / 1e6
        Log.i("CoreEnDispositivo", "10^7 términos en ${ms.toLong()} ms (⇒ 10^9 en ~${(ms * 100 / 1000).toLong()} s)")
        assertTrue(r is Resultado.Exito)
    }
}
