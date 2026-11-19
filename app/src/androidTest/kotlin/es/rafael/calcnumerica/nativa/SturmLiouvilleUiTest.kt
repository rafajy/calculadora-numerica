package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Sturm–Liouville» (fase 23B) en la interfaz real: se abre desde el catálogo en nivel Avanzado y el ejemplo del fichero da π² y 4π². */
@RunWith(AndroidJUnit4::class)
class SturmLiouvilleUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun elEjemploDelFicheroDaPiCuadradoYCuatroPiCuadrado() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_sturm_liouville").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_sturm_liouville").assertIsDisplayed()
        regla.onNodeWithTag("sl_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("esp_tabla") || existe("sl_error_entrada") }
        regla.onNodeWithTag("esp_fila_1").performScrollTo()
        // λ₁ = π² − O(h²) con N = 200: 9,8694…; λ₂ = 4π² ≈ 39,47…
        assertTrue(regla.onAllNodesWithText("9,869", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(regla.onAllNodesWithText("39,47", substring = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("sl_grafica").performScrollTo().assertIsDisplayed()
    }
}
