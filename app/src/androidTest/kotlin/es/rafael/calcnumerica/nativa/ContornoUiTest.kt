package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** La página «Problemas de contorno» (fase 11) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class ContornoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_contorno").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_contorno").assertIsDisplayed()
    }

    private fun resolver(listo: String = "tarjeta_resultado_ct") {
        regla.onNodeWithTag("ct_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ct_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun elSenoConLosDosMetodosDa0707ConTablaYGrafica() {
        abrir()
        regla.onNodeWithTag("ct_ej_seno").performScrollTo().performClick()
        resolver()
        assertTrue(textoDe("texto_valor_ct"), textoDe("texto_valor_ct").contains("0,7071"))
        regla.onNodeWithTag("ct_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ct_tabla").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ct_metodo_bvp_disparo").performScrollTo().performClick()
        regla.abrirOpciones()
        assertTrue(existe("ct_g") && existe("ct_estimacion") && !existe("ct_p"))
        resolver()
        assertTrue(textoDe("texto_valor_ct"), textoDe("texto_valor_ct").contains("0,7071"))
    }

    @Test
    fun robinConSusTresCoeficientesYNeumannIncompatibleEsUnError() {
        abrir()
        regla.onNodeWithTag("ct_ej_robin").performScrollTo().performClick()
        assertTrue(existe("ct_b_cond_cy") && existe("ct_b_cond_cd") && existe("ct_b_cond_gamma"))
        resolver()
        val y = textoDe("texto_valor_ct").substringAfterLast("\n").replace(',', '.').toDouble()
        assertEquals(0.5, y, 1e-9)
        regla.onNodeWithTag("ct_ej_incompatible").performScrollTo().performClick()
        resolver("texto_error_ct")
        regla.onNodeWithTag("texto_error_ct", useUnmergedTree = true).performScrollTo().assertTextContains("incompatible", substring = true)
        regla.onNodeWithTag("ct_ej_sin_unicidad").performScrollTo().performClick()
        resolver("texto_error_ct")
        regla.onNodeWithTag("texto_error_ct", useUnmergedTree = true).performScrollTo().assertTextContains("unicidad", substring = true)
    }
}
