package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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

/** «Sistemas no lineales» (fase 7C) en la interfaz real, alcanzado desde el módulo Sistemas de ecuaciones. */
@RunWith(AndroidJUnit4::class)
class NoLinealesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_sistemas").performScrollTo().performClick()
        regla.onNodeWithTag("ss_ir_no_lineales").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_no_lineales").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("nl_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("nl_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun resolver(listo: String = "tarjeta_resultado_nl") {
        regla.onNodeWithTag("nl_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("nl_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun elEjemploDelCirculoYLaRectaDaRaizDeDosConCadaMetodo() {
        abrir()
        assertTrue("Newton no pide el parámetro de la continuación", !existe("nl_parametro"))
        for (m in listOf(MetodoId.NOLINEAL_NEWTON, MetodoId.NOLINEAL_BROYDEN, MetodoId.NOLINEAL_LM, MetodoId.NOLINEAL_DOGLEG)) {
            elegir(m)
            resolver()
            assertTrue("$m: ${textoDe("texto_valor_nl")}", textoDe("texto_valor_nl").contains("1,414213562"))
            regla.onNodeWithTag("tarjeta_resultado_nl").assertIsDisplayed()
        }
    }

    @Test
    fun laRaizDobleAvisaDeQueNoSeCertificaYSinRaizEsUnFallo() {
        abrir()
        regla.onNodeWithTag("nl_ej_doble").performScrollTo().performClick()
        resolver()
        regla.onAllNodesWithText("NO certifica una raíz", substring = true, useUnmergedTree = true)[0].performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("nl_ej_sin_raiz").performScrollTo().performClick()
        resolver("texto_error_nl")
        regla.onNodeWithTag("texto_error_nl", useUnmergedTree = true).performScrollTo().assertTextContains("converge", substring = true)
    }

    @Test
    fun laContinuacionMuestraLaRamaYUnPuntoDeRetornoLaDetieneConSuMotivo() {
        abrir()
        regla.onNodeWithTag("nl_ej_continuacion").performScrollTo().performClick()
        assertTrue("la continuación pide λ₀, λ₁, el parámetro y los pasos", existe("nl_parametro") && existe("nl_lambda0") && existe("nl_lambda1") && existe("nl_pasos"))
        resolver()
        regla.onNodeWithTag("nl_rama").performScrollTo().assertIsDisplayed()
        assertTrue("x(4) = 2: ${textoDe("texto_valor_nl")}", textoDe("texto_valor_nl").contains("[2]"))
        regla.onNodeWithTag("nl_lambda1").performScrollTo().performTextReplacement("-1")
        resolver("texto_error_nl")
        regla.onNodeWithTag("texto_error_nl", useUnmergedTree = true).performScrollTo().assertTextContains("retorno", substring = true)
    }

    @Test
    fun compararMuestraLosCuatroMetodosYUnCampoMalEscritoSeSenala() {
        abrir()
        elegir(MetodoId.NOLINEAL_COMPARAR)
        resolver("nl_tabla")
        regla.onNodeWithTag("nl_tabla").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.NOLINEAL_NEWTON, MetodoId.NOLINEAL_BROYDEN, MetodoId.NOLINEAL_LM, MetodoId.NOLINEAL_DOGLEG)) assertTrue("fila de $m", existe("nl_fila_${m.name.lowercase()}"))
        regla.onNodeWithTag("nl_punto").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("nl_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("nl_error_entrada") }
        regla.onNodeWithTag("nl_error_entrada").performScrollTo().assertTextContains("Punto inicial", substring = true)
    }
}
