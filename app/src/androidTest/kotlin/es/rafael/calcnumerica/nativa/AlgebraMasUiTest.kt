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
import es.rafael.calcnumerica.core.common.MetodoId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Valores propios en Matrices y el módulo «Álgebra +» (fase 6C) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class AlgebraMasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("mt_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("mt_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun calcular(listo: String) {
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe(listo) || existe("mt_error_entrada") }
    }

    @Test
    fun losValoresPropiosDeUnaSimetricaSonUnoYTresYLosDeLaRotacionSonComplejos() {
        abrir("modulo_matrices", "pantalla_matrices")
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performTextReplacement("2")
        regla.onNodeWithTag("mt_a_celda_0_1").performTextReplacement("1")
        regla.onNodeWithTag("mt_a_celda_1_0").performTextReplacement("1")
        regla.onNodeWithTag("mt_a_celda_1_1").performTextReplacement("2")
        elegir(MetodoId.MATRICES_EIG_SIMETRICA)
        calcular("tarjeta_resultado_mt")
        // λ = 1 y 3 hasta el redondeo (Jacobi da, por ejemplo, 0,9999999999999999 o 1): se acepta cualquiera de las formas
        regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).performScrollTo()
        val texto = regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
        assertTrue("valores propios 1 y 3: $texto", Regex("""\[(1|0,99\d*|1,00\d*), (3|2,99\d*|3,00\d*)]""").containsMatchIn(texto))
        // una no simétrica con Jacobi: error tipado y explicación
        regla.onNodeWithTag("mt_a_celda_1_0").performScrollTo().performTextReplacement("7")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("texto_error_mt") }
        regla.onNodeWithTag("texto_error_mt", useUnmergedTree = true).assertTextContains("simétrica", substring = true)
        // el caso general con valores complejos: rotación de 90°
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("mt_a_celda_0_1").performTextReplacement("-1")
        regla.onNodeWithTag("mt_a_celda_1_0").performTextReplacement("1")
        regla.onNodeWithTag("mt_a_celda_1_1").performTextReplacement("0")
        elegir(MetodoId.MATRICES_EIG_GENERAL)
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("texto_valor_mt") }
        regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).performScrollTo().assertTextContains("i", substring = true)
    }

    @Test
    fun losEspaciosFundamentalesDan4MatricesYLaProyeccionPideUnVectorB() {
        abrir("modulo_algebra_mas", "pantalla_algebra_mas")
        regla.onNodeWithTag("mt_a_celda_1_0").performScrollTo().performTextReplacement("2") // A = [[1,2],[2,4]]: rango 1
        regla.onNodeWithTag("mt_a_celda_1_1").performTextReplacement("4")
        calcular("mt_res_1_rejilla") // Col(A)
        regla.onNodeWithTag("mt_res_4_rejilla").performScrollTo().assertIsDisplayed() // Nul(A)
        // proyección: B es un vector (sin contador de columnas) con las filas de A
        elegir(MetodoId.MATRICES_PROYECCION)
        regla.onNodeWithTag("mt_b_editor").performScrollTo().assertIsDisplayed()
        assertTrue("el vector b no tiene contador de columnas", !existe("mt_b_columnas_valor"))
        regla.onNodeWithTag("mt_b_celda_0_0").performTextReplacement("1")
        regla.onNodeWithTag("mt_b_celda_1_0").performTextReplacement("0")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_res_0_rejilla") } // P
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laPerturbacionMuestraLaCondicionYValidaSusCampos() {
        abrir("modulo_algebra_mas", "pantalla_algebra_mas")
        elegir(MetodoId.MATRICES_PERTURBACION)
        regla.onNodeWithTag("mt_epsilon").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("mt_semilla").performScrollTo().assertIsDisplayed()
        calcular("tarjeta_resultado_mt")
        regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).performScrollTo().assertTextContains("14,93", substring = true)
        regla.onNodeWithTag("mt_epsilon").performScrollTo().performTextReplacement("abc")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_error_entrada") }
        regla.onNodeWithTag("mt_error_entrada").performScrollTo().assertTextContains("ε", substring = true)
    }

    @Test
    fun elMapaDeCalorYElPatronDibujanLaMatrizYSusEstadisticas() {
        abrir("modulo_algebra_mas", "pantalla_algebra_mas")
        regla.onNodeWithTag("mt_a_generar").performScrollTo().performClick()
        regla.onNodeWithTag("mt_gen_tipo").performClick()
        regla.onNodeWithTag("mt_gen_tipo_tridiagonal").performClick()
        regla.onNodeWithTag("mt_gen_n").performTextReplacement("8")
        regla.onNodeWithTag("mt_gen_aplicar").performClick()
        elegir(MetodoId.MATRICES_MAPA_CALOR)
        calcular("mt_mapa_lienzo")
        regla.onNodeWithTag("mt_mapa_lienzo").performScrollTo().assertIsDisplayed()
        if (PUEDE_CAPTURAR) assertTrue("el mapa de calor tiene varios colores", regla.onNodeWithTag("mt_mapa_lienzo").coloresVisibles() >= 3)
        elegir(MetodoId.MATRICES_PATRON)
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_patron_lienzo") }
        regla.onNodeWithTag("mt_patron_leyenda").performScrollTo().assertTextContains("22 no nulos de 64", substring = true)
        if (PUEDE_CAPTURAR) assertTrue("el patrón dibuja puntos", regla.onNodeWithTag("mt_patron_lienzo").coloresVisibles() >= 2)
    }

    @Test
    fun elMapaDeCalorAceptaUnaVariableDeCualquierTamanoYSenalaUnaQueNoLoEs() {
        sesion.interprete.ejecutar("G=[[1,0,0,0,0,0,0,0,0,0,0,5],[0,2,0,0,0,0,0,0,0,0,0,0]]")
        sesion.interprete.ejecutar("k=3")
        abrir("modulo_algebra_mas", "pantalla_algebra_mas")
        elegir(MetodoId.MATRICES_PATRON)
        regla.onNodeWithTag("mt_variable_fuente").performScrollTo().performTextReplacement("G")
        calcular("mt_patron_lienzo") // una 2×12: más de 10 columnas, no cabe en el editor
        regla.onNodeWithTag("mt_patron_leyenda").performScrollTo().assertTextContains("3 no nulos de 24", substring = true)
        regla.onNodeWithTag("mt_variable_fuente").performScrollTo().performTextReplacement("k")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_error_entrada") }
        regla.onNodeWithTag("mt_error_entrada").performScrollTo().assertTextContains("no es una variable de tipo matriz", substring = true)
    }

    @Test
    fun compararDescomposicionesMuestraLaTablaDeComparacion() {
        abrir("modulo_algebra_mas", "pantalla_algebra_mas")
        elegir(MetodoId.MATRICES_COMPARAR)
        calcular("cmp_tabla")
        regla.onNodeWithTag("cmp_tabla").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("cmp_fila_matrices_svd").assertExists()
        regla.onNodeWithTag("cmp_fila_matrices_cholesky").assertExists() // la de 1 2 3 4 no es simétrica: fila con su motivo
    }
}
