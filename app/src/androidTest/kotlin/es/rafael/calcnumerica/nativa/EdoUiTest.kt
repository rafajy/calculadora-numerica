package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «EDO de valor inicial» (fase 10A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class EdoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_edo").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("ed_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ed_metodo_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun resolver(listo: String = "tarjeta_resultado_ed") {
        regla.onNodeWithTag("ed_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ed_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun elOsciladorConRk45LlegaAMenosUnoEnPiConTablaYGrafica() {
        abrir()
        regla.onNodeWithTag("ed_ej_oscilador").performScrollTo().performClick()
        resolver()
        assertTrue(textoDe("texto_valor_ed"), Regex("""\[(−1|-1|−0,99999999\d*|-0,99999999\d*|−1,0000000\d*|-1,0000000\d*),""").containsMatchIn(textoDe("texto_valor_ed")))
        regla.onNodeWithTag("ed_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ed_tabla").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ed_pasos", useUnmergedTree = true).performScrollTo().assertTextContains("aceptados", substring = true)
    }

    @Test
    fun losDePasoFijoPidenHYLosEstadosSeMuestranAlEscribir() {
        abrir()
        regla.abrirOpciones()
        assertTrue("RK45: tolerancias y puntos, sin h", existe("ed_rtol") && existe("ed_puntos") && !existe("ed_paso"))
        elegir(MetodoId.EDO_RK4)
        assertTrue("RK4: h, sin tolerancias", existe("ed_paso") && !existe("ed_rtol"))
        regla.onNodeWithTag("ed_ecuaciones").performScrollTo().performTextReplacement("y'' = -y")
        regla.onNodeWithTag("ed_iniciales").performScrollTo().performTextReplacement("1, 0")
        regla.waitUntil(5_000) { regla.onAllNodesWithTag("ed_iniciales", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("ed_t1").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("ed_paso").performScrollTo().performTextReplacement("0.1")
        resolver()
        regla.onNodeWithTag("ed_pasos", useUnmergedTree = true).performScrollTo().assertTextContains("10 pasos", substring = true)
    }

    @Test
    fun unaSolucionQueExplotaEsUnErrorConSuInstante() {
        abrir()
        regla.onNodeWithTag("ed_ecuaciones").performScrollTo().performTextReplacement("y' = y^2")
        regla.onNodeWithTag("ed_iniciales").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("ed_t1").performScrollTo().performTextReplacement("2")
        resolver("texto_error_ed")
        regla.onNodeWithTag("texto_error_ed", useUnmergedTree = true).performScrollTo().assertTextContains("singularidad", substring = true)
    }

    @Test
    fun elEventoDelEjemploYLaRigidaConBdf2YElDiagramaDeFases() {
        abrir()
        regla.onNodeWithTag("ed_ej_exponencial").performScrollTo().performClick()
        resolver()
        regla.onNodeWithTag("ed_eventos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ed_ej_rigida").performScrollTo().performClick()
        resolver()
        assertTrue(textoDe("texto_valor_ed"), textoDe("texto_valor_ed").contains("2,2635"))
        regla.onNodeWithTag("ed_ej_lotka_volterra").performScrollTo().performClick()
        elegir(MetodoId.EDO_RK45)
        resolver()
        regla.onNodeWithTag("ed_fases").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ed_fases_x_1").performScrollTo().performClick()
        regla.onNodeWithTag("ed_fases").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laComparativaYElRefinamientoMuestranSusTablas() {
        abrir()
        regla.onNodeWithTag("ed_ej_oscilador").performScrollTo().performClick()
        elegir(MetodoId.EDO_COMPARATIVA)
        resolver("ed_comparativa")
        regla.onNodeWithTag("ed_comparativa").performScrollTo().assertIsDisplayed()
        elegir(MetodoId.EDO_REFINAMIENTO)
        regla.onNodeWithTag("ed_niveles").performScrollTo().performTextReplacement("4")
        resolver("ed_refinamiento")
        regla.onNodeWithTag("ed_refinamiento").performScrollTo().assertIsDisplayed()
    }
}
