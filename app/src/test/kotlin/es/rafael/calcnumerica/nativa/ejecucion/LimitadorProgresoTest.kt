package es.rafael.calcnumerica.nativa.ejecucion

import es.rafael.calcnumerica.core.testutil.RelojFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitadorProgresoTest {
    @Test
    fun `deja pasar el primero y luego como mucho uno cada 100 ms`() {
        val reloj = RelojFalso()
        val limitador = LimitadorProgreso(reloj, intervaloMs = 100L)
        assertTrue(limitador.permitir(0.0, "a"))
        reloj.avanzar(99)
        assertFalse(limitador.permitir(0.1, "a"))
        reloj.avanzar(1)
        assertTrue(limitador.permitir(0.2, "a"))
        assertFalse(limitador.permitir(0.3, "a"))
    }

    @Test
    fun `un flujo de 1000 avisos en un segundo se reduce a unos 10`() {
        val reloj = RelojFalso()
        val limitador = LimitadorProgreso(reloj, intervaloMs = 100L)
        var pasados = 0
        for (i in 0 until 1000) {
            if (limitador.permitir(i / 1000.0, "a")) pasados++
            reloj.avanzar(1)
        }
        assertEquals(10, pasados)
    }

    @Test
    fun `cambiar de etapa y llegar al 100 por cien siempre se muestran`() {
        val reloj = RelojFalso()
        val limitador = LimitadorProgreso(reloj, intervaloMs = 100L)
        assertTrue(limitador.permitir(0.0, "a"))
        assertTrue(limitador.permitir(0.0, "b"))
        assertFalse(limitador.permitir(0.5, "b"))
        assertTrue(limitador.permitir(1.0, "b"))
    }
}
