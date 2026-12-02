package es.rafael.calcnumerica.nativa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** La escala de la interfaz nunca deja menos espacio que los tamaños de las pruebas de diseño (320 × 640 y 640 × 360 dp). */
class EscalaUiTest {
    @Test
    fun unaEscalaMenorQueUnoSeAplicaSiempre() {
        assertEquals(0.85f, EscalaUi.efectiva(0.85f, 320f, 640f))
        assertEquals(1f, EscalaUi.efectiva(1f, 300f, 500f))
    }

    @Test
    fun unaEscalaMayorSeLimitaParaQueQuepaElTeclado() {
        assertEquals(1f, EscalaUi.efectiva(1.3f, 320f, 640f)) // el móvil más pequeño: nada
        assertEquals(1.125f, EscalaUi.efectiva(1.3f, 360f, 780f), 1e-6f) // 360/320
        assertEquals(1.15f, EscalaUi.efectiva(1.15f, 411f, 914f)) // cabe entera
        assertEquals(1.3f, EscalaUi.efectiva(1.3f, 800f, 1280f)) // tableta
        assertEquals(1f, EscalaUi.efectiva(1.3f, 640f, 360f)) // horizontal mínimo
        assertEquals(1.1f, EscalaUi.efectiva(1.3f, 914f, 396f), 1e-6f) // horizontal: 396/360
        assertEquals(1f, EscalaUi.efectiva(1.3f, 0f, 0f)) // aún sin medir
    }

    /** Auditoría 2026-11-29, BUG-002: con la letra del sistema al 200 % se cortaban la barra y los botones; la app la limita a 130 % y lo dice. */
    @Test
    fun laLetraDelSistemaSeLimitaA130PorCiento() {
        assertEquals(1f, EscalaUi.letra(1f))
        assertEquals(0.85f, EscalaUi.letra(0.85f))
        assertEquals(1.3f, EscalaUi.letra(1.3f))
        assertEquals(1.3f, EscalaUi.letra(1.5f))
        assertEquals(1.3f, EscalaUi.letra(2f))
        assertEquals(EscalaUi.LETRA_MAXIMA, 1.3f)
    }
}
