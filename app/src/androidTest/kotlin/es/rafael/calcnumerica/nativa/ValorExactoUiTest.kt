package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Fase 19B: «Comparar con el valor exacto» en la tarjeta del resultado (aquí, en Raíces). */
@RunWith(AndroidJUnit4::class)
class ValorExactoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun calcular() {
        // fase 29A: con el formulario plegado, el «Calcular» que queda es el de la cabecera
        if (existe("rz_calcular")) regla.onNodeWithTag("rz_calcular").performScrollTo().performClick() else regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
    }

    private fun comparar(exacto: String) {
        regla.onNodeWithTag("campo_exacto_rz").performScrollTo().performTextReplacement(exacto)
        regla.onNodeWithTag("boton_exacto_rz").performScrollTo().performClick()
        regla.waitForIdle()
    }

    @Test
    fun elValorExactoDaElErrorRealJuntoAlEstimadoYAvisaSiElEstimadoEsOptimista() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        calcular()
        assertFalse("sin valor exacto no hay comparación", existe("dato_error_real_rz"))
        // fase 29A: la comparación está en «¿Cuánto me fío?», que se despliega desde el veredicto
        regla.onNodeWithTag("veredicto_rz").performScrollTo().performClick()
        regla.onNodeWithTag("comparar_exacto_rz").performScrollTo().performClick()
        // x³ − 2x − 5 = 0 por la fórmula de Cardano
        comparar("cbrt(5/2+sqrt(643/108))+cbrt(5/2-sqrt(643/108))")
        regla.waitUntil(10_000) { existe("dato_error_real_rz") }
        assertTrue(texto("veredicto_exacto_rz"), "honesta" in texto("veredicto_exacto_rz") || "redondeo" in texto("veredicto_exacto_rz"))
        assertFalse(existe("aviso_exacto_rz"))
        // un exacto que no lo es: el error real supera con mucho al estimado
        comparar("2.1")
        regla.waitUntil(10_000) { existe("aviso_exacto_rz") }
        assertTrue(texto("aviso_exacto_rz"), "optimista" in texto("aviso_exacto_rz"))
        // al recalcular se vuelve a comparar con el mismo exacto
        calcular()
        regla.waitUntil(10_000) { existe("aviso_exacto_rz") }
        // otra forma: un error claro
        comparar("[1, 2]")
        regla.waitUntil(10_000) { existe("error_exacto_rz") }
        assertTrue(texto("error_exacto_rz"), "vector de 2" in texto("error_exacto_rz"))
        // «Quitar» deja la tarjeta como estaba
        regla.onNodeWithTag("quitar_exacto_rz").performScrollTo().performClick()
        regla.waitForIdle()
        assertFalse(existe("dato_error_real_rz") || existe("error_exacto_rz") || existe("campo_exacto_rz"))
    }
}
