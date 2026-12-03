package es.rafael.calcnumerica.nativa.dominio

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisión 7): la cifra principal se escribe con las cifras que el error estimado no avala en gris. [CifrasFiables] dice
 * cuántas cifras significativas son fiables (la misma cuenta que la frase «Cifras correctas según el error estimado: unas N» de Raíces) y parte
 * el número ya escrito en lo fiable, lo dudoso y la cola (el exponente), sin cambiar ni un carácter.
 */
class CifrasFiablesTest {
    @Test
    fun `cuantas cifras avala el error`() {
        assertEquals(10, CifrasFiables.cuantas(1.2880913132118377, 1.17e-10)) // Kepler: «unas 10»
        assertEquals(3, CifrasFiables.cuantas(123.456, 0.05))
        assertEquals(16, CifrasFiables.cuantas(1.0, 1e-30)) // como mucho las de un double
        assertEquals(1, CifrasFiables.cuantas(1.0, 0.9)) // al menos una
        assertNull(CifrasFiables.cuantas(1.0, null)) // sin error estimado no se marca nada
        assertNull(CifrasFiables.cuantas(1.0, 0.0)) // error cero: exacto, todo fiable
        assertNull(CifrasFiables.cuantas(0.0, 1e-12)) // en el cero no hay cifras significativas que contar
        assertNull(CifrasFiables.cuantas(Double.NaN, 1e-3))
    }

    @Test
    fun `parte sin cambiar el texto`() {
        val p = CifrasFiables.partir("1,2880913132118377", 10)
        assertEquals("1,288091313", p.fiable)
        assertEquals("2118377", p.dudosa)
        assertEquals("", p.cola)
        assertEquals("1,2880913132118377", p.fiable + p.dudosa + p.cola)
    }

    @Test
    fun `los ceros de delante no cuentan y el exponente va aparte`() {
        val p = CifrasFiables.partir("-0,000123456", 3)
        assertEquals("-0,000123", p.fiable)
        assertEquals("456", p.dudosa)
        val e = CifrasFiables.partir("1,5E-8", 1)
        assertEquals("1", e.fiable)
        assertEquals(",5", e.dudosa)
        assertEquals("E-8", e.cola)
        val pot = CifrasFiables.partir("2,25×10⁻⁸", 2)
        assertEquals("2,2", pot.fiable)
        assertEquals("5", pot.dudosa)
        assertEquals("×10⁻⁸", pot.cola)
    }

    @Test
    fun `si todas son fiables no hay parte dudosa`() {
        val p = CifrasFiables.partir("2,5", 10)
        assertEquals("2,5", p.fiable)
        assertEquals("", p.dudosa)
        val q = CifrasFiables.partir("1234", 4)
        assertEquals("1234", q.fiable)
        assertEquals("", q.dudosa)
    }

    @Test
    fun `cuantas quedan por ver`() {
        assertEquals(7, CifrasFiables.partir("1,2880913132118377", 10).dudosasCifras)
        assertEquals(0, CifrasFiables.partir("2,5", 10).dudosasCifras)
    }
}
