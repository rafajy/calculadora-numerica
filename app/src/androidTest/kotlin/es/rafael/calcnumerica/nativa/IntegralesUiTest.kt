package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.integrales.METODOS_INTEGRACION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Integrales 1D en la interfaz real (fase 4B). */
@RunWith(AndroidJUnit4::class)
class IntegralesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_integrales").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("ig_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ig_metodo_${m.name.lowercase()}").performClick()
    }

    private fun calcular() {
        regla.onNodeWithTag("ig_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ig") || existe("ig_error_entrada") }
    }

    @Test
    fun elEjemploDaLaIntegralDeLaGaussianaYMuestraTablaYGraficas() {
        abrir()
        regla.onNodeWithTag("ig_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_ig").performScrollTo().assertTextContains("0,746824132812", substring = true)
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ig_grafica_funcion").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaMetodoCalculaSuEjemplo() {
        abrir()
        for (m in METODOS_INTEGRACION) {
            elegir(m)
            regla.onNodeWithTag("ig_ejemplo").performScrollTo().performClick()
            regla.waitForIdle()
            calcular()
            regla.onNodeWithTag("tarjeta_resultado_ig").performScrollTo().assertIsDisplayed()
            assertEquals("${m.name}: sin error de entrada", false, existe("ig_error_entrada"))
        }
    }

    @Test
    fun cadaMetodoHabilitaSoloLoQueUsaYDiceElMotivo() {
        abrir()
        // adaptativo: tolerancias y subdivisiones sí; n y niveles no
        regla.onNodeWithTag("ig_tol_rel").performScrollTo().assertIsEnabled()
        regla.onNodeWithTag("ig_max_sub").performScrollTo().assertIsEnabled()
        regla.onNodeWithTag("ig_n").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("ig_n_motivo").assertIsDisplayed()
        regla.onNodeWithTag("ig_niveles").performScrollTo().assertIsNotEnabled()
        // regla compuesta: n sí; tolerancias, subdivisiones y niveles no
        elegir(MetodoId.INTEG_TRAPECIO)
        regla.onNodeWithTag("ig_n").performScrollTo().assertIsEnabled()
        for (tag in listOf("ig_tol_abs", "ig_tol_rel", "ig_max_sub", "ig_niveles")) {
            regla.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled()
            regla.onNodeWithTag("${tag}_motivo").performScrollTo().assertIsDisplayed()
        }
        // Romberg: tolerancias y niveles sí; n y subdivisiones no
        elegir(MetodoId.INTEG_ROMBERG)
        regla.onNodeWithTag("ig_niveles").performScrollTo().assertIsEnabled()
        regla.onNodeWithTag("ig_tol_rel").assertIsEnabled()
        regla.onNodeWithTag("ig_max_sub").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("ig_n").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun simpsonConNImparSeSenalaYNoSeCalcula() {
        abrir()
        elegir(MetodoId.INTEG_SIMPSON_13)
        regla.onNodeWithTag("ig_funcion").performTextReplacement("x^2")
        regla.onNodeWithTag("ig_a").performTextReplacement("0")
        regla.onNodeWithTag("ig_b").performTextReplacement("1")
        regla.onNodeWithTag("ig_n").performTextReplacement("5")
        calcular()
        regla.onNodeWithTag("ig_error_entrada").performScrollTo().assertTextContains("par", substring = true)
        assertEquals(false, existe("tarjeta_resultado_ig"))
    }

    @Test
    fun unaFuncionOUnLimiteQueFaltanSeSenalan() {
        abrir()
        calcular()
        regla.onNodeWithTag("ig_error_entrada").performScrollTo().assertTextContains("falta", substring = true)
    }

    @Test
    fun cosDe100xEnRombergDaElValorExactoYElTableroSeMuestra() {
        abrir()
        elegir(MetodoId.INTEG_ROMBERG)
        regla.onNodeWithTag("ig_funcion").performTextReplacement("cos(100*x)")
        regla.onNodeWithTag("ig_a").performTextReplacement("0")
        regla.onNodeWithTag("ig_b").performTextReplacement("1")
        calcular()
        regla.onNodeWithTag("texto_valor_ig").performScrollTo().assertTextContains("-0,0050636564", substring = true)
        regla.onNodeWithTag("ig_grafica_convergencia").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unaIntegralQueNoConvergeSeMuestraComoFalloNoComoResultado() {
        abrir()
        elegir(MetodoId.INTEG_GK_GLOBAL)
        regla.onNodeWithTag("ig_funcion").performTextReplacement("cos(1/(x+1e-9))")
        regla.onNodeWithTag("ig_a").performTextReplacement("0")
        regla.onNodeWithTag("ig_b").performTextReplacement("1")
        regla.onNodeWithTag("ig_max_sub").performTextReplacement("10")
        calcular()
        regla.onNodeWithTag("texto_error_ig").performScrollTo().assertTextContains("no converge", substring = true, ignoreCase = true)
    }

    @Test
    fun guardarLaIntegralEnUnaVariable() {
        abrir()
        regla.onNodeWithTag("ig_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("boton_guardar_ig_0").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("I1")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico("I1") }
        assertEquals(0.7468241328124270, (sesion.interprete.valorDe("I1") as Valor.Escalar).valor, 1e-9)
    }

    @Test
    fun trasCalcularElFormularioSigueVisibleNoLoTapaElGrafico() {
        assumeTrue(PUEDE_CAPTURAR)
        abrir()
        regla.onNodeWithTag("ig_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("ig_funcion").performScrollTo()
        assertTrue("el campo f(x) quedó tapado", regla.onNodeWithTag("ig_funcion").coloresVisibles() > 2)
    }
}
