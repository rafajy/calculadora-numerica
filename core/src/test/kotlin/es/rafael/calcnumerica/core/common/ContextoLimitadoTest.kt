package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.testutil.RelojFalso
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ContextoLimitadoTest {
    private val holgados = Limites(maxEvaluaciones = 1_000_000L, maxTiempoMs = 60_000L, maxCeldas = 1_000_000L)

    @Test
    fun `punto no lanza dentro de los limites`() {
        val ctx = ContextoLimitado(holgados, RelojFalso())
        repeat(1000) { ctx.punto() }
    }

    @Test
    fun `punto lanza Cancelado cuando se pide cancelar`() {
        var cancelar = false
        val ctx = ContextoLimitado(holgados, RelojFalso(), cancelado = { cancelar })
        ctx.punto()
        cancelar = true
        val e = assertFailsWith<InterrupcionCalculo> { ctx.punto() }
        assertEquals(ErrorNumerico.Cancelado, e.error)
    }

    @Test
    fun `el limite de tiempo se mide con el reloj inyectado`() {
        val reloj = RelojFalso()
        val ctx = ContextoLimitado(Limites(1_000_000L, 1_000L, 1_000L), reloj, intervaloTiempo = 1)
        ctx.punto()
        reloj.avanzar(1_000) // justo en el límite: todavía vale
        ctx.punto()
        reloj.avanzar(1) // lo supera
        val e = assertFailsWith<InterrupcionCalculo> { ctx.punto() }
        assertEquals(ErrorNumerico.LimiteTiempo(1_000L), e.error)
    }

    @Test
    fun `el tiempo se comprueba cada intervaloTiempo puntos para no frenar los bucles`() {
        val reloj = RelojFalso(pasoMs = 0L)
        val ctx = ContextoLimitado(Limites(1_000_000L, 10L, 1_000L), reloj, intervaloTiempo = 8)
        reloj.avanzar(100) // ya vencido, pero aún no toca mirar el reloj
        repeat(7) { ctx.punto() }
        assertFailsWith<InterrupcionCalculo> { ctx.punto() } // el 8.º punto sí lo mira
    }

    @Test
    fun `el limite de evaluaciones salta al superarlo`() {
        val ctx = ContextoLimitado(Limites(100L, 60_000L, 1_000L), RelojFalso())
        ctx.contarEvaluaciones(100)
        ctx.punto() // 100 es el máximo permitido
        assertEquals(100L, ctx.evaluaciones)
        ctx.contarEvaluaciones(1)
        val e = assertFailsWith<InterrupcionCalculo> { ctx.punto() }
        assertEquals(ErrorNumerico.LimiteEvaluaciones(100L), e.error)
    }

    @Test
    fun `contarEvaluaciones acumula`() {
        val ctx = ContextoLimitado(holgados, RelojFalso())
        ctx.contarEvaluaciones()
        ctx.contarEvaluaciones(4)
        assertEquals(5L, ctx.evaluaciones)
        assertFailsWith<IllegalArgumentException> { ctx.contarEvaluaciones(-1) }
    }

    @Test
    fun `reservarCeldas rechaza problemas demasiado grandes antes de calcular`() {
        val ctx = ContextoLimitado(Limites(1_000L, 60_000L, 5_000L), RelojFalso())
        ctx.reservarCeldas(5_000L)
        val e = assertFailsWith<InterrupcionCalculo> { ctx.reservarCeldas(5_001L) }
        assertIs<ErrorNumerico.MemoriaInsuficiente>(e.error)
        assertTrue("5001" in e.error.mensaje.replace(".", "").replace(" ", ""), e.error.mensaje)
    }

    @Test
    fun `progreso se reenvia acotado a 0 y 1 y descarta NaN`() {
        val recibidos = mutableListOf<Pair<Double?, String?>>()
        val ctx = ContextoLimitado(holgados, RelojFalso(), alProgreso = { f, e -> recibidos += f to e })
        ctx.progreso(0.5, "mitad")
        ctx.progreso(-3.0, null)
        ctx.progreso(7.0, null)
        ctx.progreso(Double.NaN, "?")
        ctx.progreso(null, "indeterminado")
        assertEquals(
            listOf<Pair<Double?, String?>>(0.5 to "mitad", 0.0 to null, 1.0 to null, null to "?", null to "indeterminado"),
            recibidos,
        )
    }

    @Test
    fun `la interrupcion no la captura un catch de Exception`() {
        var capturada = false
        val ctx = ContextoLimitado(holgados, RelojFalso(), cancelado = { true })
        assertFailsWith<InterrupcionCalculo> {
            try {
                ctx.punto()
            } catch (_: Exception) {
                capturada = true
            }
        }
        assertEquals(false, capturada)
    }

    @Test
    fun `limites predeterminados son los acordados`() {
        assertEquals(10_000_000L, Limites.Predeterminados.maxEvaluaciones)
        assertEquals(30_000L, Limites.Predeterminados.maxTiempoMs)
        assertTrue(Limites.Predeterminados.maxCeldas > 0)
    }
}
