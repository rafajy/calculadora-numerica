package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.datos.Paleta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Propuestas de interfaz del agente A («Atlas», `respuestas/A/entrega/cambios_A.md`), en la app real. Cada prueba lleva el identificador de su
 * ficha y comprueba sus criterios de aceptación que se pueden medir.
 */
@RunWith(AndroidJUnit4::class)
class PropuestasAUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirAjustes() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
    }

    /** A-001: «Estilo: Actual / Atlas» en Aspecto; Atlas trae «Azul mineral» y volver a Actual la devuelve; las demás paletas siguen ahí. */
    @Test
    fun a001ElEstiloAtlasSeEligeYSeDeshace() {
        abrirAjustes()
        regla.onNodeWithTag("aj_estilo_atlas").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ATLAS }
        assertEquals(Paleta.AZUL_MINERAL, sesion.ajustes.value.paleta)
        for (p in Paleta.entries) assertTrue("falta la paleta $p", existe("aj_paleta_${p.name.lowercase()}"))
        regla.onNodeWithTag("aj_estilo_actual").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ACTUAL }
        assertEquals(Paleta.AZUL_PIZARRA, sesion.ajustes.value.paleta)
    }
}
