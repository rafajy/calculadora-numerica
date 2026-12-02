package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
import es.rafael.calcnumerica.nativa.ui.comoExpresion
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FormatoNumeroTest {
    /** Auditoría 2026-11-29, BUG-007: nCr(60,30) se mostraba «1,18264581564861424E17»; un entero exacto se escribe entero. */
    @Test
    fun `un entero grande con etiqueta exacta se muestra entero y sin etiqueta en notacion E`() {
        val ncr = (es.rafael.calcnumerica.core.expr.Interprete().ejecutar("nCr(60,30)") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        assertEquals("118264581564861424", ncr.comoTexto())
        assertEquals("118264581564861424", Valor.Escalar(118264581564861424.0, Exacto.Racional(118264581564861424L, 1L)).comoTexto())
        // sin etiqueta exacta, un double tan grande no se puede escribir entero sin inventar cifras: sigue en notación E
        assertEquals("1,2345678901234568E18", Valor.Escalar(1.2345678901234568E18).comoTexto())
        assertEquals("1E-20", Valor.Escalar(1e-20).comoTexto())
    }

    @Test
    fun `un complejo se muestra con su signo y coma decimal`() {
        assertEquals("3 + 4i", Valor.Complejo(3.0, 4.0).comoTexto())
        assertEquals("-1,5 − 0,5i", Valor.Complejo(-1.5, -0.5).comoTexto())
    }

    @Test
    fun `un vector complejo omite la parte imaginaria de los elementos reales`() {
        val v = Valor.VectorComplejo(doubleArrayOf(3.0, 1.0, 0.5), doubleArrayOf(0.0, -0.0, -2.0))
        assertEquals("[3, 1, 0,5 − 2i]", v.comoTexto())
        assertEquals("[1 + 1i, 1 − 1i]", Valor.VectorComplejo(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, -1.0)).comoTexto())
    }

    @Test
    fun `un vector largo se resume con sus primeros y ultimos elementos y uno corto se muestra entero`() {
        val largo = Valor.Vector(DoubleArray(100) { it + 1.0 })
        assertEquals("[1, 2, 3, 4, 5, 6, …, 95, 96, 97, 98, 99, 100] (100 elementos)", largo.comoTextoResumido())
        assertEquals("[1, 2, 3]", Valor.Vector(doubleArrayOf(1.0, 2.0, 3.0)).comoTextoResumido())
    }

    @Test
    fun `el valor exacto solo se muestra si anade algo`() {
        assertEquals("π/6", Valor.Escalar(0.5235987755982988, Exacto.MultiploDePi(1, 6)).exactoComoTexto())
        assertEquals("3/10", Valor.Escalar(0.30000000000000004, Exacto.Racional(3, 10)).exactoComoTexto())
        assertNull(Valor.Escalar(5.0, Exacto.Racional(5, 1)).exactoComoTexto(), "un 5 exacto es «5»")
        assertNull(Valor.Escalar(5.0).exactoComoTexto())
        assertEquals("0 + 2i", Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)).comoTexto())
        assertNull(Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)).exactoComoTexto())
        assertEquals("1/2 − π/3i", Valor.Complejo(0.5, -1.0471975511965976, Exacto.Racional(1, 2), Exacto.MultiploDePi(-1, 3)).exactoComoTexto())
    }

    private fun incierto(texto: String): Valor.Incierto {
        val r = es.rafael.calcnumerica.core.expr.Interprete().ejecutar(texto)
        return (r as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as Valor.Incierto
    }

    @Test
    fun `un valor con incertidumbre con 2 cifras y en su unidad`() {
        // fase 19G (GUM §7.2.6)
        assertEquals("9,810 ± 0,020", incierto("9.81±0.02").comoTexto())
        assertEquals("100,02147 ± 0,00035", incierto("100.02147±0.00035").comoTexto())
        assertEquals("(9,810 ± 0,020) m/s^2", incierto("(9.81±0.02){m/s^2}").comoTexto())
        assertEquals("(27,78 ± 0,56) m/s", incierto("(100±2){km/h} → {m/s}").comoTexto())
        // una temperatura: el valor en su escala y la incertidumbre como diferencia (0,5 K = 0,9 °F)
        assertEquals("(77,00 ± 0,90) °F", incierto("(25±0.5){°C} → {°F}").comoTexto())
        assertEquals("(6,67430 ± 0,00015)E-11", incierto("6.6743e-11±1.5e-15").comoTexto())
        assertEquals("0 ± 0", incierto("x = 2±0.1; x - x").comoTexto())
        // como expresión, a precisión completa (al insertarlo es una entrada nueva)
        assertEquals("(9.81±0.02)", incierto("9.81±0.02").comoExpresion())
        assertEquals("((9.81±0.02){m/s^2})", incierto("(9.81±0.02){m/s^2}").comoExpresion())
    }
}
