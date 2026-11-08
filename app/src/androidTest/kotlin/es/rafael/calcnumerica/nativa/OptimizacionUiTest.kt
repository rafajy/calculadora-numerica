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

/** El módulo «Optimización» (fase 8A, sin restricciones) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class OptimizacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_optimizacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_optimizacion").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("ot_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("ot_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun minimizar(listo: String = "tarjeta_resultado_ot") {
        regla.onNodeWithTag("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ot_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun rosenbrockConCadaMetodoLlegaAUnoUnoYSeClasificaComoMinimoLocalCandidato() {
        abrir()
        for (m in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS)) {
            elegir(m)
            regla.onNodeWithTag("ot_max_iter").performScrollTo().performTextReplacement("5000")
            minimizar()
            assertTrue("$m: ${textoDe("texto_valor_ot")}", Regex("""\[(1|0,9999\d*|1,0000\d*), (1|0,9999\d*|1,0000\d*)]""").containsMatchIn(textoDe("texto_valor_ot")))
            regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("Mínimo local candidato", substring = true)
        }
    }

    @Test
    fun laSillaSeAvisaYLaNoAcotadaEsUnFallo() {
        abrir()
        regla.onNodeWithTag("ot_ej_silla").performScrollTo().performClick()
        minimizar()
        regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("silla", substring = true, ignoreCase = true)
        regla.onNodeWithTag("ot_ej_no_acotada").performScrollTo().performClick()
        minimizar("texto_error_ot")
        regla.onNodeWithTag("texto_error_ot", useUnmergedTree = true).performScrollTo().assertTextContains("acotada", substring = true)
    }

    @Test
    fun unaVariablePideElIntervaloYNoLasVariablesNiElPuntoYCompararMuestraCincoFilas() {
        abrir()
        assertTrue("varias variables: variables y punto, sin intervalo", existe("ot_variables") && existe("ot_punto") && !existe("ot_a"))
        regla.onNodeWithTag("ot_ej_una_variable").performScrollTo().performClick()
        assertTrue("una variable: intervalo, sin variables ni punto", existe("ot_a") && existe("ot_b") && !existe("ot_variables") && !existe("ot_punto"))
        minimizar()
        assertTrue("x = 2: ${textoDe("texto_valor_ot")}", textoDe("texto_valor_ot").contains("2"))
        regla.onNodeWithTag("ot_ej_rosenbrock").performScrollTo().performClick()
        elegir(MetodoId.OPT_COMPARAR)
        regla.onNodeWithTag("ot_max_iter").performScrollTo().performTextReplacement("5000")
        minimizar("ot_tabla")
        regla.onNodeWithTag("ot_tabla").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS)) assertTrue("fila de $m", existe("ot_fila_${m.name.lowercase()}"))
    }

    @Test
    fun unCampoMalEscritoSeSenalaPorSuNombre() {
        abrir()
        regla.onNodeWithTag("ot_punto").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ot_error_entrada") }
        regla.onNodeWithTag("ot_error_entrada").performScrollTo().assertTextContains("Punto inicial", substring = true)
    }
}
