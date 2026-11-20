package es.rafael.calcnumerica.nativa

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

/** El módulo Fourier y señales en la interfaz real (fase 17F). */
@RunWith(AndroidJUnit4::class)
class FourierUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_fourier").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_fourier").assertIsDisplayed()
    }

    private fun calcular(espera: String = "tarjeta_resultado_fo") {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe(espera) || existe("fo_error_entrada") }
    }

    @Test
    fun espectroDelEjemploConSuPicoEn5YSusGraficas() {
        abrir()
        regla.onNodeWithTag("fo_ejemplo").performScrollTo().performClick()
        calcular("fo_dominante")
        regla.onNodeWithTag("fo_dominante").performScrollTo().assertTextContains("5", substring = true)
        regla.onNodeWithTag("fo_tabla_picos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("fo_grafica_espectro").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("fo_grafica_senal").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun filtroPasoBajoYDatosEscritos() {
        abrir()
        regla.onNodeWithTag("fo_op_filtro").performScrollTo().performClick()
        regla.onNodeWithTag("fo_ejemplo").performScrollTo().performClick()
        calcular("fo_energia")
        regla.onNodeWithTag("fo_energia").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("fo_grafica_filtrada").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("fo_grafica_espectros").performScrollTo().assertIsDisplayed()
        // datos escritos sin frecuencia de muestreo: error en su campo; con ella, la DFT
        regla.onNodeWithTag("fo_fuente_datos").performScrollTo().performClick()
        regla.onNodeWithTag("fo_op_dft").performScrollTo().performClick()
        regla.onNodeWithTag("fo_datos").performScrollTo().performTextReplacement("1, 2, 3, 4")
        regla.onNodeWithTag("fo_fs_datos").performScrollTo().performTextReplacement("")
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("fo_error_entrada") }
        regla.onNodeWithTag("fo_fs_datos").performScrollTo().performTextReplacement("1")
        calcular("fo_grafica_dft")
        regla.onNodeWithTag("fo_grafica_dft").performScrollTo().assertIsDisplayed()
    }
    @Test
    fun elIirDelEjemploTieneBodePolosYCerosYEsEstable() {
        // fase 25H: Butterworth de orden 4 del ejemplo
        kotlinx.coroutines.runBlocking { androidx.test.core.app.ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion.cambiarNivel(es.rafael.calcnumerica.core.common.Nivel.AVANZADO) }
        abrir()
        regla.onNodeWithTag("fo_op_iir").performScrollTo().performClick()
        regla.onNodeWithTag("fo_ejemplo").performScrollTo().performClick()
        calcular("fo_resumen_filtro")
        regla.onNodeWithTag("fo_resumen_filtro").performScrollTo().assertTextContains("Estable", substring = true)
        regla.onNodeWithTag("fo_grafica_polos_ceros").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("fo_grafica_bode_mag").performScrollTo().assertIsDisplayed()
    }
}
