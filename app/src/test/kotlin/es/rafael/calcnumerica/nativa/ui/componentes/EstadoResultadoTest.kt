package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Test

/** El estado que encabeza la tarjeta de resultado (fase 16C): un resultado sin respaldo nunca se anuncia como correcto. */
class EstadoResultadoTest {
    private fun exito(comprobacion: Comprobacion? = null, avisos: List<Aviso> = emptyList()) =
        Resultado.exito(Valor.Escalar(2.0), CriterioParada.ToleranciaAbsoluta(1e-12), MetodoId.BRENT, comprobacion = comprobacion, avisos = avisos)

    @Test
    fun cadaResultadoTieneSuEstado() {
        assertEquals(EstadoResultado.CORRECTO, estadoDe(exito()))
        assertEquals(EstadoResultado.CORRECTO, estadoDe(exito(Comprobacion("otra regla", true, 1e-15))))
        assertEquals(EstadoResultado.CON_AVISOS, estadoDe(exito(avisos = listOf(Aviso(CodigoAviso.GENERAL, "ojo")))))
        // la comprobación posterior no superada pesa más que cualquier aviso: el número existe pero no está respaldado
        assertEquals(EstadoResultado.SIN_CONFIRMAR, estadoDe(exito(Comprobacion("otra regla", false, 0.1), listOf(Aviso(CodigoAviso.GENERAL, "ojo")))))
        assertEquals(EstadoResultado.FALLO, estadoDe(Resultado.fallo(ErrorNumerico.NoConverge(100, 100), Valor.Escalar(1.9))))
    }
}
