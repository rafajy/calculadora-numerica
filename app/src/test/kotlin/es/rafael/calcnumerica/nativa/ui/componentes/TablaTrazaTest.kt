package es.rafael.calcnumerica.nativa.ui.componentes

import org.junit.Assert.assertEquals
import org.junit.Test

class TablaTrazaTest {
    @Test
    fun `diez cifras significativas con coma decimal`() {
        assertEquals("2,094551482", 2.0945514815423265.cifras())
        assertEquals("0,7390851332", 0.7390851332151607.cifras())
        assertEquals("1", 1.0.cifras())
        assertEquals("-3", (-3.0).cifras())
        assertEquals("0", 0.0.cifras())
        assertEquals("0,5", 0.5.cifras())
    }

    @Test
    fun `numeros muy grandes o pequenos en notacion cientifica y valores no finitos`() {
        assertEquals("1e-12", 1e-12.cifras())
        assertEquals("1,234567891e-8", 1.234567891234e-8.cifras())
        assertEquals("1e20", 1e20.cifras())
        assertEquals("NaN", Double.NaN.cifras())
        assertEquals("∞", Double.POSITIVE_INFINITY.cifras())
        assertEquals("−∞", Double.NEGATIVE_INFINITY.cifras())
    }

    @Test
    fun `una constante de 10 cifras no pierde ceros utiles`() {
        assertEquals("1000", 1000.0.cifras())
        assertEquals("123456", 123456.0.cifras())
        assertEquals("0,001", 0.001.cifras())
    }
}
