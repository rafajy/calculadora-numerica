package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 26 en la interfaz real: Leslie en «Crecimiento poblacional» (B), los seis módulos nuevos desde el catálogo con un ejemplo cada uno
 * (D, E, G, H, J, N) y las opciones en «Finanzas» (P).
 */
@RunWith(AndroidJUnit4::class)
class Fase26UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    /** El texto de [etiqueta] (en el árbol fusionado: una loseta de la fase 29A junta su nombre y su valor en un nodo). */
    private fun texto(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta).performScrollTo()
        return regla.onNodeWithTag(etiqueta).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    /** Pulsa el ejemplo [ejemplo] (y la operación [op] si se da), calcula y espera la tarjeta. */
    private fun calcular(prefijo: String, ejemplo: String, op: String? = null) {
        regla.abrirFormulario() // fase 29A: tras calcular, el formulario del armazón queda plegado
        op?.let { regla.onNodeWithTag(it).performScrollTo().performClick() }
        // los ejemplos van en una sección plegable (o, con el armazón de la fase 29A, en la fila de arriba)
        if (!existe(ejemplo)) regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.tocarEjemplo(ejemplo)
        regla.onNodeWithTag("${prefijo}_calcular").performScrollTo().performClick()
        regla.waitUntil(120_000) { existe("tarjeta_resultado_$prefijo") || existe("${prefijo}_error_entrada") }
        regla.onNodeWithTag("tarjeta_resultado_$prefijo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lesliePorLaRazonAurea() {
        abrir("modulo_crecimiento", "pantalla_crecimiento")
        calcular("cr", "cr_ej_leslie_aurea", "cr_op_bio_leslie")
        assertTrue(texto("cr_leslie_lambda"), "1,61803398" in texto("cr_leslie_lambda"))
        regla.onNodeWithTag("cr_grafica_proporciones").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mecanicaElPenduloA90Grados() {
        abrir("modulo_mecanica", "pantalla_mecanica")
        calcular("me", "me_ej_pendulo_90")
        assertTrue(texto("me_res_periodo"), "1,18034" in texto("me_res_periodo"))
        // el doble péndulo con su animación
        calcular("me", "me_ej_doble_caotico")
        regla.onNodeWithTag("me_reproducir").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun electrostaticaGaussConHilos() {
        abrir("modulo_electrostatica", "pantalla_electrostatica")
        calcular("el", "el_ej_gauss")
        assertTrue(texto("el_res_ley"), "112,94" in texto("el_res_ley"))
        regla.onNodeWithTag("el_grafica").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun geneticaDerivaNeutral() {
        abrir("modulo_genetica", "pantalla_genetica")
        calcular("ge", "ge_ej_mn")
        regla.onNodeWithTag("ge_res_veredicto").performScrollTo().assertIsDisplayed()
        calcular("ge", "ge_ej_deriva")
        regla.onNodeWithTag("ge_grafica_2").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun neuronasTrenDePotenciales() {
        abrir("modulo_neuronas", "pantalla_neuronas")
        calcular("ne", "ne_ej_hh_tren")
        regla.onNodeWithTag("ne_res_pico").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ne_grafica_2").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun schrodingerEfectoTunel() {
        abrir("modulo_schrodinger_tiempo", "pantalla_schrodinger_tiempo")
        calcular("st", "st_ej_tunel")
        regla.onNodeWithTag("st_reproducir").performScrollTo().performClick()
        regla.onNodeWithTag("st_animacion").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tuberiasLaRedConDosDepositos() {
        abrir("modulo_tuberias", "pantalla_tuberias")
        calcular("tu", "tu_ej_red")
        regla.onNodeWithTag("tu_res_red").performScrollTo().assertIsDisplayed()
        calcular("tu", "tu_ej_agua", "tu_op_fis_tuberia")
        regla.onNodeWithTag("tu_grafica").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun opcionesEnFinanzas() {
        abrir("modulo_finanzas", "pantalla_finanzas")
        regla.onNodeWithTag("fi_op_opciones").performScrollTo().performClick()
        regla.onNodeWithTag("fi_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag("fi_calcular").performScrollTo().performClick()
        regla.waitUntil(120_000) { existe("fi_opcion_precio") || existe("fi_interrumpido") }
        assertTrue(texto("fi_opcion_bs"), "10,45058357" in texto("fi_opcion_bs"))
        regla.onNodeWithTag("fi_grafica_convergencia").performScrollTo().assertIsDisplayed()
    }
}
