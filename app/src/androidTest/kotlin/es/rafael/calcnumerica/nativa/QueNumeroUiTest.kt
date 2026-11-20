package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertTextEquals
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** «¿Qué número es?» (fase 25D) desde la calculadora: π²/6 calculado, el botón bajo el resultado y el módulo lo reconoce sobre Ans. */
@RunWith(AndroidJUnit4::class)
class QueNumeroUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun desdeLaCalculadoraReconocePiCuadradoSobreSeis() {
        runBlocking { sesion.cambiarNivel(Nivel.INTERMEDIO) }
        regla.waitForIdle()
        sesion.pedirInsercion("pi^2/6")
        regla.waitForIdle()
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(10_000) { existe("boton_que_numero") }
        regla.onNodeWithTag("boton_que_numero").performClick()
        regla.onNodeWithTag("pantalla_que_numero").assertIsDisplayed()
        regla.waitUntil(30_000) { existe("qn_texto_0") }
        regla.onNodeWithTag("qn_texto_0").performScrollTo().assertTextEquals("π²/6")
    }
}
