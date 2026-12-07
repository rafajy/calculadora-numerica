package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.SoloJvm
import es.rafael.calcnumerica.core.testutil.RelojFalso
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EjecutarProtegidoTest {
    private fun ctx(
        limites: Limites = Limites(1_000_000L, 60_000L, 1_000_000L),
        reloj: Reloj = RelojFalso(),
        cancelado: () -> Boolean = { false },
    ) = ContextoLimitado(limites, reloj, cancelado, intervaloTiempo = 1)

    private fun ok(x: Double): Resultado<Valor.Escalar> =
        Resultado.exito(Valor.Escalar(x), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA)

    @Test
    fun `un trabajo correcto pasa tal cual`() {
        val r = ejecutarProtegido(Trabajo { ok(42.0) }, ctx())
        assertEquals(Valor.Escalar(42.0), assertIs<Resultado.Exito<Valor.Escalar>>(r).valor)
    }

    @Test
    fun `cancelacion en mitad del bucle da Fallo Cancelado con las evaluaciones hechas`() {
        var cancelar = false
        val trabajo = Trabajo<Valor.Escalar> { c ->
            var i = 0
            while (true) {
                c.contarEvaluaciones()
                c.punto()
                if (++i == 25) cancelar = true
            }
            @Suppress("UNREACHABLE_CODE") ok(0.0)
        }
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(trabajo, ctx(cancelado = { cancelar })))
        assertEquals(ErrorNumerico.Cancelado, f.error)
        assertEquals(26L, f.evaluaciones, "la 25.ª pasada pide cancelar y la 26.ª lo detecta")
    }

    @Test
    fun `limite de tiempo con reloj falso`() {
        val reloj = RelojFalso(pasoMs = 10L) // cada lectura "cuesta" 10 ms
        val trabajo = Trabajo<Valor.Escalar> { c ->
            while (true) c.punto()
            @Suppress("UNREACHABLE_CODE") ok(0.0)
        }
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(trabajo, ctx(Limites(1_000_000L, 100L, 10L), reloj)))
        assertEquals(ErrorNumerico.LimiteTiempo(100L), f.error)
    }

    @Test
    fun `limite de evaluaciones`() {
        val trabajo = Trabajo<Valor.Escalar> { c ->
            while (true) {
                c.contarEvaluaciones()
                c.punto()
            }
            @Suppress("UNREACHABLE_CODE") ok(0.0)
        }
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(trabajo, ctx(Limites(1_000L, 60_000L, 10L))))
        assertEquals(ErrorNumerico.LimiteEvaluaciones(1_000L), f.error)
        assertEquals(1_001L, f.evaluaciones)
    }

    @Test
    fun `OutOfMemoryError simulado se convierte en MemoriaInsuficiente`() {
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo<Valor.Escalar> { throw OutOfMemoryError("simulado") }, ctx()))
        assertIs<ErrorNumerico.MemoriaInsuficiente>(f.error)
    }

    @Test
    fun `una excepcion inesperada es un ErrorInterno que conserva la causa`() {
        val causa = IllegalStateException("bug")
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo<Valor.Escalar> { throw causa }, ctx()))
        val e = assertIs<ErrorNumerico.ErrorInterno>(f.error)
        assertEquals(causa, e.causa)
        assertTrue("bug" in e.mensaje)
    }

    @Test
    // en la web un desbordamiento de la pila no llega como excepción de Kotlin: el motor no puede contenerlo
    @SoloJvm
    fun `un desbordamiento de pila tambien se contiene`() {
        fun recursivo(n: Int): Int = recursivo(n + 1) + 1
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo<Valor.Escalar> { recursivo(0); ok(0.0) }, ctx()))
        assertNotNull(assertIs<ErrorNumerico.ErrorInterno>(f.error).mensaje)
    }

    @Test
    fun `un trabajo que atrapa Exception no puede tragarse la cancelacion`() {
        val trabajo = Trabajo<Valor.Escalar> { c ->
            try {
                c.punto()
            } catch (_: Exception) {
                // un módulo que "protege" una evaluación no debe impedir cancelar
            }
            ok(1.0)
        }
        val f = assertIs<Resultado.Fallo>(ejecutarProtegido(trabajo, ctx(cancelado = { true })))
        assertEquals(ErrorNumerico.Cancelado, f.error)
    }
}
