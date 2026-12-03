package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.nativa.dominio.Exponente
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.ui.componentes.MedidasBarra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lo que vio el usuario al probar la 30E en el móvil (2026-12-03):
 * - con «Exponentes: 1,5×10⁻⁸», la opción «1,5E-8» de Ajustes también salía como potencia de 10;
 * - con la escala de la interfaz al 115 % o al 130 %, Inicio salía de la barra (pasaba al ⋮) en un móvil de 375 dp.
 */
class CorreccionesTras30ETest {
    @Test
    fun laOpcionEDelAjusteSeEscribeTalCualConPotenciasElegidas() {
        val antes = FormatoActual.formato
        try {
            FormatoActual.formato = FormatoNumeros(exponente = Exponente.POTENCIA)
            // el texto normal sigue convirtiéndose (es lo que pide el ajuste)…
            assertTrue("1,5E-8".conIndices().text.startsWith("1,5×10"))
            // …pero la etiqueta de la opción E dice lo que elige
            assertEquals("1,5E-8", "1,5E-8".conIndices(potencias = false).text)
        } finally {
            FormatoActual.formato = antes
        }
    }

    @Test
    fun inicioCabeEnLaBarraSegunElTamanoReal() {
        // 375 dp (el móvil del usuario) menos los 16 dp de margen: con 100 %, 115 % y 130 % (que se queda en 375/320) Inicio va en la barra
        for (escala in listOf(1f, 1.15f, 375f / 320f)) assertTrue("escala $escala", MedidasBarra.inicioCabe(359f / escala, escala))
        // en un móvil de 320 dp, con su escala 1, sigue pasando al ⋮ (cada botón mediría menos de 44 dp de verdad)
        assertFalse(MedidasBarra.inicioCabe(304f, 1f))
    }
}
