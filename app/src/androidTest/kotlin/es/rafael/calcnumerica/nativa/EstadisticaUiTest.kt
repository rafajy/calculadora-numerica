package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Estadística y probabilidad en la interfaz real (fase 17C). */
@RunWith(AndroidJUnit4::class)
class EstadisticaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_estadistica").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_estadistica").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_st") || existe("st_error_entrada") }
    }

    @Test
    fun laDescriptivaDelEjemploDaLaMediaYElHistograma() {
        abrir()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("estado_resultado_st").assertIsDisplayed()
        regla.onNodeWithTag("texto_valor_st").performScrollTo().assertTextContains("3,6", substring = true)
        regla.onNodeWithTag("st_grafica_histograma").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaOperacionMuestraSoloSusCampos() {
        abrir()
        assertTrue(existe("st_datos") && !existe("st_nivel") && !existe("st_a"))
        regla.onNodeWithTag("st_op_intervalo_proporcion").performScrollTo().performClick()
        assertTrue(existe("st_exitos") && existe("st_n") && existe("st_nivel") && !existe("st_datos"))
        regla.onNodeWithTag("st_op_distribucion").performScrollTo().performClick()
        assertTrue(existe("st_a") && existe("st_b") && existe("st_x") && existe("st_p"))
        regla.onNodeWithTag("st_dist_poisson").performScrollTo().performClick()
        assertFalse("la Poisson solo tiene λ", existe("st_b"))
    }

    @Test
    fun laNormalDaSuProbabilidadYSuCuantilYUnContrasteSeExplica() {
        abrir()
        regla.onNodeWithTag("st_op_distribucion").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_st").performScrollTo().assertTextContains("0,975002104851", substring = true)
        regla.onNodeWithTag("st_grafica_distribucion").performScrollTo().assertIsDisplayed()
        // contraste t de dos muestras: la conclusión al 5 % en palabras
        regla.onNodeWithTag("st_op_t_dos").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("st_conclusion").performScrollTo().assertTextContains("< 0,05", substring = true) // Welch del ejemplo: p ≈ 0,0085
        // un nivel mal escrito se señala en su campo
        regla.onNodeWithTag("st_op_intervalo_media").performScrollTo().performClick()
        regla.onNodeWithTag("st_nivel").performScrollTo().performTextReplacement("95")
        calcular()
        regla.onNodeWithTag("st_error_entrada").performScrollTo().assertTextContains("nivel", substring = true)
    }

    @Test
    fun lasFuncionesDeEstadisticaEstanEnElTecladoYEnLaCalculadora() {
        regla.onNodeWithTag("familia_estad").performClick()
        regla.onNodeWithTag("tecla_0_0").assertTextContains("mean")
        regla.onNodeWithTag("familia_enteros").performClick()
        val (i, j) = DisposicionTeclado.filas(FamiliaTeclas.ENTEROS).withIndex().firstNotNullOf { (i, fila) -> fila.indexOfFirst { it.etiqueta == "nCr" }.takeIf { it >= 0 }?.let { i to it } }
        regla.onNodeWithTag("tecla_${i}_$j").assertTextContains("nCr", substring = true)
        val r = sesion.interprete.ejecutar("normcdf(0)")
        assertEquals(0.5, ((r as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
    }

    /** Fase 21J: la pestaña «Varias variables» con los tres ejemplos (Longley, correlación exacta y SiRstv del NIST). */
    @Test
    fun variasVariablesCalculaLosTresEjemplos() {
        abrir()
        regla.onNodeWithTag("st_pestana_varias").performScrollTo().performClick()
        assertTrue(existe("st_tabla") && existe("st_op_regresion") && !existe("st_op_descriptiva") && !existe("st_datos"))
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        // Longley: la constante certificada −3482258,63459582
        regla.onNodeWithTag("st_tabla_coeficientes").performScrollTo().assertTextContains("3482258,63", substring = true)
        regla.onNodeWithTag("st_grafica_residuos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("st_op_correlacion").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("st_tabla_correlaciones").performScrollTo().assertTextContains("exacta", substring = true)
        regla.onNodeWithTag("st_op_anova").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("st_tabla_anova").performScrollTo().assertTextContains("1,1804623744", substring = true)
        regla.onNodeWithTag("st_conclusion").performScrollTo().assertTextContains("≥ 0,05", substring = true)
        // una columna que no existe se señala
        regla.onNodeWithTag("st_grupos").performScrollTo().performTextReplacement("lote")
        calcular()
        regla.onNodeWithTag("st_error_entrada").performScrollTo().assertTextContains("lote", substring = true)
    }

    /** Fase 21K: una distribución nueva con su tercer parámetro, Wilcoxon exacto, bootstrap con su histograma y el Q–Q. */
    @Test
    fun distribucionesNuevasContrastesDeRangosBootstrapYQq() {
        abrir()
        regla.onNodeWithTag("st_op_distribucion").performScrollTo().performClick()
        regla.onNodeWithTag("st_dist_hipergeometrica").performScrollTo().performClick()
        assertTrue(existe("st_c"))
        regla.onNodeWithTag("st_x").performScrollTo().performTextReplacement("2")
        regla.onNodeWithTag("st_p").performScrollTo().performTextReplacement("0.5")
        calcular()
        regla.onNodeWithTag("estado_resultado_st").assertIsDisplayed()
        // F de Snedecor: el cuantil 0,95 de F(3, 10) = 3,7082648190468…
        regla.onNodeWithTag("st_dist_f").performScrollTo().performClick()
        regla.onNodeWithTag("st_x").performScrollTo().performTextReplacement("")
        regla.onNodeWithTag("st_p").performScrollTo().performTextReplacement("0.95")
        calcular()
        regla.onNodeWithTag("texto_valor_st").performScrollTo().assertTextContains("3,70826481904", substring = true)
        // Wilcoxon pareado de Hollander y Wolfe: p = 5/128 exacta
        regla.onNodeWithTag("st_op_wilcoxon").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_st").performScrollTo().assertTextContains("0,0390625", substring = true)
        regla.onNodeWithTag("st_tipo_p").performScrollTo().assertTextContains("exacta", substring = true)
        // bootstrap y Q–Q con su gráfica
        regla.onNodeWithTag("st_op_bootstrap").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("st_grafica_bootstrap").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("st_op_qq").performScrollTo().performClick()
        regla.onNodeWithTag("st_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("st_grafica_qq").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("texto_valor_st").performScrollTo().assertTextContains("0,98938979", substring = true)
    }
}
