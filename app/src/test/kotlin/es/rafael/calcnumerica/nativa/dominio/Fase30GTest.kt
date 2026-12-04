package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.ui.EscalaUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fase 30G (usabilidad): «¿Qué hago aquí?» en tres pasos por pantalla, la Ayuda con buscador y el ajuste «Lectura fácil».
 */
class Fase30GTest {
    @Test
    fun cadaPantallaTieneSusTresPasosConDibujo() {
        assertEquals(PantallaAyuda.MODULO, QueHagoAqui.pantalla("raices", esModulo = true))
        assertEquals(PantallaAyuda.CALCULADORA, QueHagoAqui.pantalla(RUTA_CALCULADORA, esModulo = false))
        assertEquals(PantallaAyuda.AJUSTES, QueHagoAqui.pantalla(RUTA_AJUSTES, esModulo = false))
        assertEquals(PantallaAyuda.AYUDA, QueHagoAqui.pantalla(RUTA_AYUDA, esModulo = false))
        assertEquals(PantallaAyuda.MIS_DATOS, QueHagoAqui.pantalla(RUTA_VARIABLES, esModulo = false))
        assertEquals(PantallaAyuda.INICIO, QueHagoAqui.pantalla("inicio", esModulo = false))
        assertEquals(PantallaAyuda.OTRA, QueHagoAqui.pantalla(null, esModulo = false))
        for (p in PantallaAyuda.entries) {
            val pasos = QueHagoAqui.pasos(p)
            assertEquals("$p", 3, pasos.size)
            assertEquals("$p repite un texto", 3, pasos.map { it.texto }.toSet().size)
        }
        // en un módulo: datos, método y Calcular, en ese orden
        assertEquals(listOf(DibujoPaso.ESCRIBIR, DibujoPaso.ELEGIR, DibujoPaso.CALCULAR), QueHagoAqui.pasos(PantallaAyuda.MODULO).map { it.dibujo })
    }

    @Test
    fun elBuscadorDeLaAyudaEncuentraSinTildesNiMayusculas() {
        val secciones = listOf(
            SeccionAyuda("a", "Números y operaciones", listOf("La coma decimal y las potencias."), listOf(EjemploAyuda("2^10", "1024"))),
            SeccionAyuda("b", "Funciones trigonométricas", listOf("En radianes o en grados."), listOf(EjemploAyuda("sin(pi/2)", "1", nota = "seno"))),
        )
        assertEquals(listOf("b"), Ayuda.filtrar(secciones, "TRIGONOMETRICAS").map { it.id })
        assertEquals(listOf("a"), Ayuda.filtrar(secciones, "numeros coma").map { it.id })
        // también en los ejemplos y sus notas
        assertEquals(listOf("b"), Ayuda.filtrar(secciones, "seno").map { it.id })
        assertEquals(listOf("a"), Ayuda.filtrar(secciones, "1024").map { it.id })
        assertTrue(Ayuda.filtrar(secciones, "integral").isEmpty())
        assertEquals(2, Ayuda.filtrar(secciones, "  ").size)
    }

    @Test
    fun lecturaFacilAgrandaLaLetraSinPasarDelLimiteProbadoYSeGuarda() {
        assertEquals(1.15f, EscalaUi.letra(1f, lecturaFacil = true), 1e-6f)
        assertEquals(1f, EscalaUi.letra(1f), 1e-6f)
        // con la letra del sistema ya grande, no pasa del 130 % que se ha probado en 320 dp
        assertEquals(EscalaUi.LETRA_MAXIMA, EscalaUi.letra(1.2f, lecturaFacil = true), 1e-6f)
        val a = AjustesApp(lecturaFacil = true)
        assertTrue(AjustesApp.desde(a.aClaves()).lecturaFacil)
        assertFalse(AjustesApp.desde(AjustesApp().aClaves()).lecturaFacil)
        assertTrue(AjustesApp.LECTURA_FACIL in AjustesApp.CLAVES)
    }
}
