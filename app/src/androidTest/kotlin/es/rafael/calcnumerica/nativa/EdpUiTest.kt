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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Ecuaciones en derivadas parciales en la interfaz real (fase 17G). */
@RunWith(AndroidJUnit4::class)
class EdpUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edp").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_edp").assertIsDisplayed()
    }

    private fun calcular(espera: String) {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(60_000) { existe(espera) || existe("pd_error_entrada") || existe("texto_error_pd") }
    }

    private fun posicionDeslizador(): String =
        regla.onNodeWithTag("pd_deslizador").fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun calorConCrankNicolsonSeAnimaYTieneMapaXt() {
        abrir()
        regla.onNodeWithTag("pd_ejemplo").performScrollTo().performClick()
        calcular("pd_grafica_perfil")
        regla.onNodeWithTag("pd_resumen").performScrollTo().assertTextContains("r = ", substring = true)
        regla.onNodeWithTag("pd_grafica_perfil").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pd_instante").assertTextContains("0,1", substring = true) // empieza en el instante final
        // reproducir: vuelve al principio y avanza hasta el final
        regla.onNodeWithTag("pd_reproducir").performScrollTo().performClick()
        regla.waitUntil(10_000) { posicionDeslizador() != "40" }
        regla.waitUntil(20_000) { posicionDeslizador() == "40" }
        regla.onNodeWithTag("pd_grafica_xt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ondaConCourantMayorQueUnoAvisaYFallaYPoissonDaSuMapa() {
        abrir()
        regla.onNodeWithTag("pd_tipo_onda").performScrollTo().performClick()
        regla.onNodeWithTag("pd_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag("pd_nt").performScrollTo().performTextReplacement("60") // C = 2·50/60 > 1
        regla.onNodeWithTag("pd_estabilidad").performScrollTo().assertTextContains("> 1", substring = true)
        calcular("texto_error_pd")
        regla.onNodeWithTag("texto_error_pd").performScrollTo().assertTextContains("Courant", substring = true)
        // Poisson: el mapa de calor y el corte
        regla.onNodeWithTag("pd_tipo_poisson").performScrollTo().performClick()
        regla.onNodeWithTag("pd_ejemplo").performScrollTo().performClick()
        calcular("pd_grafica_mapa")
        regla.onNodeWithTag("pd_grafica_mapa").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("pd_grafica_corte").performScrollTo().assertIsDisplayed()
    }

    /** Fase 18C: Robin en un extremo, con su aviso de estabilidad del explícito y la solución con Crank–Nicolson. */
    @Test
    fun calorConRobinAvisaDelLimiteDelExplicitoYSeResuelve() {
        abrir()
        regla.onNodeWithTag("pd_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag("pd_der_tipo_robin").performScrollTo().performClick()
        regla.onNodeWithTag("pd_der_cu").performScrollTo().performTextReplacement("200")
        regla.onNodeWithTag("pd_der_cd").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("pd_der").performScrollTo().performTextReplacement("0")
        // explícito con r = 0,1·1600/400 = 0,4: valdría sin Robin, pero c_u/c_d = 200 con Δx = 1/40 lo baja a r ≤ 0,143
        regla.onNodeWithTag("pd_esquema_explicito").performScrollTo().performClick()
        regla.onNodeWithTag("pd_nt").performScrollTo().performTextReplacement("400")
        regla.onNodeWithTag("pd_estabilidad").performScrollTo().assertTextContains("Robin", substring = true)
        regla.onNodeWithTag("pd_esquema_crank_nicolson").performScrollTo().performClick()
        calcular("pd_grafica_perfil")
        regla.onNodeWithTag("pd_grafica_perfil").performScrollTo().assertIsDisplayed()
    }
}
