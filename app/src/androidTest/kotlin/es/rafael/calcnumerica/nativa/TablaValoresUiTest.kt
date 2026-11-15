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
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Tabla de valores en la interfaz real (fase 19C). */
@RunWith(AndroidJUnit4::class)
class TablaValoresUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_tabla_valores").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_tabla_valores").assertIsDisplayed()
    }

    private fun calcular() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_tv") || existe("tv_error_entrada") }
    }

    @Test
    fun elEjemploDaLaTablaConElHuecoYSuMotivoSeGuardaYSeAbreEnGraficos() {
        abrir()
        regla.onNodeWithTag("tv_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        // ln(x) de −1 a 0: un tramo sin definir con su motivo
        val hueco = texto("tv_hueco_0")
        assertTrue(hueco, "ln(x)" in hueco && "complejo" in hueco)
        regla.onNodeWithTag("tv_grafica").performScrollTo().assertIsDisplayed()
        // se guarda en una variable (las filas completas: de 0,25 a 2, 8 filas)
        regla.onNodeWithTag("boton_guardar_tv_0").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("tv1")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        regla.waitUntil(5_000) { sesion.interprete.valorDe("tv1") != null }
        val guardada = sesion.interprete.valorDe("tv1") as Valor.Tabla
        assertEquals(listOf("x", "x^2", "ln(x)"), guardada.columnas)
        assertEquals(8, guardada.numFilas)
        // «Abrir en Gráficos» lleva las dos funciones; Atrás vuelve a la tabla
        regla.onNodeWithTag("tv_abrir_graficos").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("pantalla_graficos") }
        regla.onNodeWithTag("grafico_curva_0").assertTextContains("x^2", substring = true)
        regla.onNodeWithTag("grafico_curva_1").assertTextContains("ln(x)", substring = true)
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onNodeWithTag("pantalla_tabla_valores").assertIsDisplayed()
    }

    @Test
    fun conNumeroDePuntosYConDemasiadasFilasDaUnErrorClaro() {
        abrir()
        regla.onNodeWithTag("tv_funcion_0").performTextReplacement("x/10")
        regla.onNodeWithTag("tv_paso").performScrollTo().performTextReplacement("1e-6")
        calcular()
        val error = texto("tv_error_entrada")
        assertTrue(error, "10 000" in error || "10000" in error)
        regla.onNodeWithTag("tv_modo_puntos").performScrollTo().performClick()
        regla.onNodeWithTag("tv_puntos").performScrollTo().performTextReplacement("4")
        calcular()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        assertTrue(!existe("tv_huecos"))
    }
}
