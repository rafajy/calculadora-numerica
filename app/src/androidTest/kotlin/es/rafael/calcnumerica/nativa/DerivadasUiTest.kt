package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.derivadas.METODOS_DERIVACION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Derivadas en la interfaz real (fase 4A). */
@RunWith(AndroidJUnit4::class)
class DerivadasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_derivadas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_derivadas").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("dv_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("dv_metodo_${m.name.lowercase()}").performClick()
    }

    private fun calcular() {
        regla.onNodeWithTag("dv_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_dv") || existe("dv_error_entrada") }
    }

    @Test
    fun laDerivadaDeSenoEnUnoEsElCosenoDeUno() {
        abrir()
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_dv").performScrollTo().assertTextContains("0,540302", substring = true)
        regla.onNodeWithTag("dv_grafica_tangente").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaMetodoCalculaSuEjemplo() {
        abrir()
        for (m in METODOS_DERIVACION) {
            elegir(m)
            regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
            if (m == MetodoId.DERIV_DATOS) regla.waitUntil(10_000) { sesion.interprete.valorDe("datos_ejemplo") != null }
            regla.waitForIdle()
            calcular()
            regla.onNodeWithTag("tarjeta_resultado_dv").performScrollTo().assertIsDisplayed()
            assertEquals("${m.name}: no debe haber error de entrada", false, existe("dv_error_entrada"))
        }
    }

    @Test
    fun cadaMetodoDeshabilitaLoQueNoUsaYDiceElMotivo() {
        abrir()
        elegir(MetodoId.DERIV_PASO_COMPLEJO)
        regla.abrirOpciones()
        for (tag in listOf("dv_orden", "dv_precision", "dv_h", "dv_niveles")) {
            regla.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled()
            regla.onNodeWithTag("${tag}_motivo").performScrollTo().assertIsDisplayed()
        }
        regla.onNodeWithTag("dv_esquema").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("dv_respecto").assertIsEnabled()
        elegir(MetodoId.DERIV_RICHARDSON)
        regla.opcion("dv_niveles").performScrollTo().assertIsEnabled()
        regla.onNodeWithTag("dv_orden").assertIsEnabled()
        regla.onNodeWithTag("dv_precision").assertIsNotEnabled()
        elegir(MetodoId.DERIV_DIFERENCIAS)
        regla.onNodeWithTag("dv_precision").performScrollTo().assertIsEnabled()
        regla.onNodeWithTag("dv_esquema").assertIsEnabled()
        regla.opcion("dv_niveles").assertIsNotEnabled()
        elegir(MetodoId.DERIV_JACOBIANO)
        regla.onNodeWithTag("dv_respecto").performScrollTo().assertIsNotEnabled()
        elegir(MetodoId.DERIV_DATOS)
        regla.onNodeWithTag("dv_tabla").performScrollTo().assertIsDisplayed()
        assertEquals(false, existe("dv_funcion"))
    }

    @Test
    fun elPasoComplejoRechazaAbsYLoExplica() {
        abrir()
        elegir(MetodoId.DERIV_PASO_COMPLEJO)
        regla.onNodeWithTag("dv_funcion").performTextReplacement("abs(x)")
        regla.onNodeWithTag("dv_punto").performTextReplacement("0.5")
        calcular()
        regla.onNodeWithTag("texto_error_dv").performScrollTo().assertTextContains("no es analítica", substring = true)
    }

    @Test
    fun abs0EsUnaEsquinaYSeDice() {
        abrir()
        elegir(MetodoId.DERIV_ESQUINAS)
        regla.onNodeWithTag("dv_funcion").performTextReplacement("abs(x)")
        regla.onNodeWithTag("dv_punto").performTextReplacement("0")
        calcular()
        regla.onNodeWithText("f tiene una esquina en x", substring = true, useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("dv_grafica_esquina").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unaFuncionOUnPuntoQueFaltanSeSenalan() {
        abrir()
        calcular()
        regla.onNodeWithTag("dv_error_entrada").performScrollTo().assertTextContains("falta", substring = true)
        regla.onNodeWithTag("dv_funcion").performTextReplacement("sin(x)")
        regla.onNodeWithTag("dv_punto").performTextReplacement("1, 2")
        calcular()
        regla.onNodeWithTag("dv_error_entrada").performScrollTo().assertTextContains("hace falta un valor", substring = true)
        assertEquals(false, existe("tarjeta_resultado_dv"))
    }

    @Test
    fun elBarridoDeHMuestraLaTablaYLaGraficaEnV() {
        abrir()
        elegir(MetodoId.DERIV_BARRIDO_H)
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("dv_grafica_barrido").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun jacobianoYHessianaMuestranUnaMatriz() {
        abrir()
        elegir(MetodoId.DERIV_JACOBIANO)
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        elegir(MetodoId.DERIV_HESSIANA)
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laDerivadaDeDatosDeUnaVariableDeLaSesion() {
        abrir()
        elegir(MetodoId.DERIV_DATOS)
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        regla.waitUntil(10_000) { sesion.interprete.valorDe("datos_ejemplo") is Valor.Matriz }
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("dv_grafica_datos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("dv_grafica_derivada").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun guardarLaDerivadaEnUnaVariableYUsarlaEnLaCalculadora() {
        abrir()
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("boton_guardar_dv_0").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("d1")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico("d1") }
        assertEquals(Math.cos(1.0), (sesion.interprete.valorDe("d1") as Valor.Escalar).valor, 1e-8)
    }

    @Test
    fun trasCalcularElFormularioSigueVisibleNoLoTapaElGrafico() {
        assumeTrue(PUEDE_CAPTURAR)
        abrir()
        regla.onNodeWithTag("dv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("dv_funcion").performScrollTo()
        assertTrue("el campo f(x) quedó tapado", regla.onNodeWithTag("dv_funcion").coloresVisibles() > 2)
    }
}
