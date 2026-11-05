package es.rafael.calcnumerica.nativa.ui.calculadora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeshacerRehacerTest {
    /** Escribe "0", "01", "012"… registrando cada paso, como hace el ViewModel. */
    private fun escribir(h: DeshacerRehacer<String>, pasos: Int): String {
        var actual = ""
        repeat(pasos) {
            h.registrar(actual)
            actual += (it % 10).toString()
        }
        return actual
    }

    @Test
    fun `se deshacen exactamente 80 pasos y el 81 ya no existe`() {
        val h = DeshacerRehacer<String>(80)
        var actual = escribir(h, 100)
        assertEquals(80, h.pasosDeshacibles)
        var deshechos = 0
        while (true) {
            val previo = h.deshacer(actual) ?: break
            actual = previo
            deshechos++
        }
        assertEquals(80, deshechos)
        assertEquals("se llega al estado de hace 80 pasos, no al inicial", 20, actual.length)
        assertFalse(h.puedeDeshacer)
        assertNull(h.deshacer(actual))
    }

    @Test
    fun `rehacer recorre los mismos 80 pasos hasta el estado final`() {
        val h = DeshacerRehacer<String>(80)
        val final = escribir(h, 80)
        var actual = final
        repeat(80) { actual = h.deshacer(actual)!! }
        assertEquals("", actual)
        repeat(80) { actual = h.rehacer(actual)!! }
        assertEquals(final, actual)
        assertFalse(h.puedeRehacer)
        assertNull(h.rehacer(actual))
    }

    @Test
    fun `un cambio nuevo despues de deshacer borra lo rehacible`() {
        val h = DeshacerRehacer<String>(80)
        var actual = escribir(h, 3)
        actual = h.deshacer(actual)!!
        assertTrue(h.puedeRehacer)
        h.registrar(actual)
        assertFalse(h.puedeRehacer)
    }

    @Test
    fun `vaciar borra los dos sentidos`() {
        val h = DeshacerRehacer<String>(80)
        val actual = escribir(h, 5)
        h.deshacer(actual)
        h.vaciar()
        assertFalse(h.puedeDeshacer)
        assertFalse(h.puedeRehacer)
    }
}
