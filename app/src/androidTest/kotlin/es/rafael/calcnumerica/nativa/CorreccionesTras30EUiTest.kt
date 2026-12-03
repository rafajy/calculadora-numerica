package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Exponente
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Lo que vio el usuario al probar la 30E en el móvil (2026-12-03), en la app real: la opción «1,5E-8» de Ajustes no cambia al elegir la potencia de
 * 10, e Inicio sigue en la barra con la interfaz al 115 % y al 130 %.
 */
@RunWith(AndroidJUnit4::class)
class CorreccionesTras30EUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun conPotenciasLaOpcionEDiceE() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_exponente_potencia").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.formato.exponente == Exponente.POTENCIA }
        regla.onNodeWithTag("aj_exponente_e", useUnmergedTree = true).performScrollTo()
        regla.onNodeWithTag("aj_exponente_e").assertTextEquals("1,5E-8")
        regla.onNodeWithTag("aj_exponente_potencia").assertTextEquals("1,5×10−8")
    }

    @Test
    fun conLaInterfazMasGrandeInicioSigueEnLaBarra() {
        for (escala in listOf(1.15f, 1.3f)) {
            regla.runOnIdle { runBlocking { sesion.cambiarAjustes { it.copy(escala = escala) } } }
            regla.waitForIdle()
            assertTrue("con la escala $escala, Inicio no está en la barra", existe("barra_inicio"))
        }
    }
}
