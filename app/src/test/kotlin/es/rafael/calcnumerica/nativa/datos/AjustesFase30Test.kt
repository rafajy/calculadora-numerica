package es.rafael.calcnumerica.nativa.datos

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** Fase 30A: los ajustes nuevos del piloto de usabilidad se guardan, vuelven y, si el valor es raro, quedan con el de por omisión. */
class AjustesFase30Test {
    @Test
    fun `por omision`() {
        val a = AjustesApp()
        assertEquals(CifrasResultado.DUDOSAS_EN_GRIS, a.cifrasResultado)
        // pedido al probar la 30A: la minigráfica y la vista previa de la calculadora, apagadas hasta que se activen en Ajustes
        assertFalse(a.minigrafica)
        assertFalse(a.vistaPrevia)
        assertTrue(a.formulaBonita)
        assertTrue(a.vibracion)
        assertFalse(a.bienvenidaVista)
    }

    @Test
    fun `ida y vuelta`() {
        for (c in CifrasResultado.entries) {
            val a = AjustesApp(cifrasResultado = c, minigrafica = true, vistaPrevia = true, formulaBonita = false, vibracion = false, bienvenidaVista = true)
            assertEquals(a, AjustesApp.desde(a.aClaves()))
        }
    }

    @Test
    fun `un valor raro queda con el de por omision`() {
        val raro = AjustesApp.desde(
            mapOf(
                AjustesApp.CIFRAS_RESULTADO to "muchas", AjustesApp.MINIGRAFICA to "quizá", AjustesApp.VISTA_PREVIA to "tal vez", AjustesApp.FORMULA_BONITA to "",
                AjustesApp.VIBRACION to "2", AjustesApp.BIENVENIDA to "x",
            ),
        )
        assertEquals(AjustesApp(), raro)
    }

    @Test
    fun `las claves nuevas son de la app`() {
        for (k in listOf(AjustesApp.CIFRAS_RESULTADO, AjustesApp.MINIGRAFICA, AjustesApp.VISTA_PREVIA, AjustesApp.FORMULA_BONITA, AjustesApp.VIBRACION, AjustesApp.BIENVENIDA)) {
            assertTrue(k in AjustesApp.CLAVES, k)
            assertTrue(k in AjustesApp().aClaves(), k)
        }
    }
}
