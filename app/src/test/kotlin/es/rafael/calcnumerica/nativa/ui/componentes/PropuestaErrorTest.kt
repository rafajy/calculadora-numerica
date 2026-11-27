package es.rafael.calcnumerica.nativa.ui.componentes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fase 29E: los errores de entrada con un arreglo evidente proponen el cambio. */
class PropuestaErrorTest {
    @Test
    fun elProductoSugeridoSeCambiaComoPalabraEntera() {
        val m = "La función: «xy» no está definido (carácter 1). ¿Quisiste decir x*y?"
        assertEquals("x*y + 1", PropuestaError.para("xy + 1", m))
        assertEquals("sin(x*y)", PropuestaError.para("sin(xy)", m))
        // no toca otro nombre que lo contenga
        assertEquals("x*y + xyz", PropuestaError.para("xy + xyz", m))
    }

    @Test
    fun laComaDecimalPasaAPunto() {
        assertEquals("2.5", PropuestaError.para("2,5", "El extremo a: no es un número"))
        assertEquals("-0.75", PropuestaError.para(" -0,75 ", "…"))
        // una lista con comas no es una coma decimal
        assertNull(PropuestaError.para("1, 2, 3", "…"))
        assertNull(PropuestaError.para("x^2", "falta un operador"))
    }
}
