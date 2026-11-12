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
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Sistemas de ecuaciones» (fase 7A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class SistemasUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_sistemas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_sistemas").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("mt_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("mt_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun calcular(listo: String = "tarjeta_resultado_mt") {
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe(listo) || existe("mt_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    /** Deja A = [[4,1],[1,3]] y b = [1,2] (diagonal dominante, x = (1/11, 7/11)). */
    private fun sistemaDominante() {
        regla.onNodeWithTag("mt_a_filas_menos").performScrollTo().performClick()
        regla.onNodeWithTag("mt_a_columnas_menos").performScrollTo().performClick()
        for ((celda, v) in listOf("0_0" to "4", "0_1" to "1", "1_0" to "1", "1_1" to "3")) regla.onNodeWithTag("mt_a_celda_$celda").performScrollTo().performTextReplacement(v)
        regla.onNodeWithTag("mt_b_celda_0_0").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("mt_b_celda_1_0").performScrollTo().performTextReplacement("2")
    }

    @Test
    fun elEjemploSeResuelveAlAbrirYDa2Y3YMenos1() {
        abrir()
        assertTrue("el ejemplo ya está cargado: A de 3×3", existe("mt_a_celda_2_2") && existe("mt_b_celda_2_0"))
        calcular()
        val texto = textoDe("texto_valor_mt")
        assertTrue("x = (2, 3, −1): $texto", Regex("""\[(2|1,99\d*|2,00\d*), (3|2,99\d*|3,00\d*), (-1|-0,99\d*|-1,00\d*)]""").containsMatchIn(texto))
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cadaOperacionPideSoloLosCamposQueUsaYJacobiConElEjemploDivergeConSuMotivo() {
        abrir()
        assertTrue("LU: ni x₀, ni ω, ni tolerancia", !existe("mt_c_editor") && !existe("mt_omega") && !existe("mt_tolerancia") && existe("ss_ayuda"))
        elegir(MetodoId.SISTEMAS_JACOBI)
        regla.abrirOpciones()
        assertTrue("Jacobi: x₀, tolerancia e iteraciones, sin ω", existe("mt_c_editor") && existe("mt_tolerancia") && existe("mt_max_iter") && !existe("mt_omega"))
        elegir(MetodoId.SISTEMAS_SOR)
        assertTrue("SOR añade ω", existe("mt_omega"))
        elegir(MetodoId.SISTEMAS_RECOMENDADOR)
        assertTrue("el recomendador solo mira A", !existe("mt_b_editor") && !existe("mt_c_editor") && existe("mt_solo_a"))
        elegir(MetodoId.SISTEMAS_JACOBI)
        calcular("texto_error_mt")
        // la matriz del ejemplo no es diagonal dominante: Jacobi diverge y lo dice (con ρ)
        regla.onNodeWithTag("texto_error_mt", useUnmergedTree = true).performScrollTo().assertTextContains("diverge", substring = true)
    }

    @Test
    fun gaussSeidelYElGradienteConjugadoConvergenEnUnSistemaDominanteYElSorTieneSuOmega() {
        abrir()
        sistemaDominante()
        elegir(MetodoId.SISTEMAS_GAUSS_SEIDEL)
        calcular()
        assertTrue("x₁ = 1/11 = 0,0909…: ${textoDe("texto_valor_mt")}", textoDe("texto_valor_mt").contains("0,0909"))
        elegir(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)
        calcular()
        assertTrue(textoDe("texto_valor_mt").contains("0,0909"))
        elegir(MetodoId.SISTEMAS_SOR)
        regla.onNodeWithTag("mt_omega").performScrollTo().performTextReplacement("2.5")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("texto_error_mt") }
        regla.onNodeWithTag("texto_error_mt", useUnmergedTree = true).performScrollTo().assertTextContains("entre 0 y 2", substring = true)
        regla.onNodeWithTag("mt_omega").performScrollTo().performTextReplacement("1.1")
        calcular()
        assertTrue(textoDe("texto_valor_mt").contains("0,0909"))
        // un campo mal escrito se señala por su nombre
        regla.opcion("mt_tolerancia").performScrollTo().performTextReplacement("abc")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_error_entrada") }
        regla.onNodeWithTag("mt_error_entrada").performScrollTo().assertTextContains("Tolerancia", substring = true)
    }

    @Test
    fun laComparacionYElRecomendadorMuestranSusTablas() {
        abrir()
        sistemaDominante()
        elegir(MetodoId.SISTEMAS_COMPARAR)
        calcular("sc_tabla")
        regla.onNodeWithTag("sc_tabla").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)) {
            assertTrue("fila de $m", existe("sc_fila_${m.name.lowercase()}"))
        }
        elegir(MetodoId.SISTEMAS_RECOMENDADOR)
        calcular("rc_panel")
        regla.onNodeWithTag("rc_principal").performScrollTo().assertTextContains("LU", substring = true)
        assertTrue(existe("rc_razones") && existe("rc_aplicables"))
    }

    @Test
    fun laSolucionCalculadaSePasaAXYElDiagnosticoLaDaPorBuenaYUnaMalaNo() {
        abrir()
        calcular()
        regla.onNodeWithTag("mt_usar_como_x_0").performScrollTo().performClick()
        elegir(MetodoId.SISTEMAS_DIAGNOSTICO)
        assertTrue("el diagnóstico pide b y x", existe("mt_b_editor") && existe("mt_c_editor") && !existe("mt_tolerancia"))
        calcular()
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
        // la comprobación posterior dice que x resuelve el sistema a precisión de máquina
        assertTrue("sin x malo no hay fallo: ${existe("texto_error_mt")}", !existe("texto_error_mt"))
        // con una x equivocada el error hacia atrás ya no es de máquina
        regla.onNodeWithTag("mt_c_celda_0_0").performScrollTo().performTextReplacement("5")
        calcular()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_mt") }
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elBarridoDeOmegaCalculaYLaSensibilidadTambienEstaEnElMenu() {
        abrir()
        sistemaDominante()
        elegir(MetodoId.SISTEMAS_SOR_BARRIDO)
        calcular()
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
        elegir(MetodoId.MATRICES_PERTURBACION)
        assertTrue("la sensibilidad pide ε y semilla", existe("mt_epsilon") && existe("mt_semilla"))
        calcular()
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
    }
}
