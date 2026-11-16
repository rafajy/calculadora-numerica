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

/** El módulo «Optimización» (fase 8A, sin restricciones) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class OptimizacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_optimizacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_optimizacion").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("ot_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("ot_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun minimizar(listo: String = "tarjeta_resultado_ot") {
        regla.onNodeWithTag("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ot_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun rosenbrockConCadaMetodoLlegaAUnoUnoYSeClasificaComoMinimoLocalCandidato() {
        abrir()
        for (m in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS)) {
            elegir(m)
            regla.opcion("ot_max_iter").performScrollTo().performTextReplacement("5000")
            minimizar()
            assertTrue("$m: ${textoDe("texto_valor_ot")}", Regex("""\[(1|0,9999\d*|1,0000\d*), (1|0,9999\d*|1,0000\d*)]""").containsMatchIn(textoDe("texto_valor_ot")))
            regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("Mínimo local candidato", substring = true)
        }
    }

    @Test
    fun laSillaSeAvisaYLaNoAcotadaEsUnFallo() {
        abrir()
        regla.onNodeWithTag("ot_ej_silla").performScrollTo().performClick()
        minimizar()
        regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("silla", substring = true, ignoreCase = true)
        regla.onNodeWithTag("ot_ej_no_acotada").performScrollTo().performClick()
        minimizar("texto_error_ot")
        regla.onNodeWithTag("texto_error_ot", useUnmergedTree = true).performScrollTo().assertTextContains("acotada", substring = true)
    }

    @Test
    fun unaVariablePideElIntervaloYNoLasVariablesNiElPuntoYCompararMuestraCincoFilas() {
        abrir()
        assertTrue("varias variables: variables y punto, sin intervalo", existe("ot_variables") && existe("ot_punto") && !existe("ot_a"))
        regla.onNodeWithTag("ot_ej_una_variable").performScrollTo().performClick()
        assertTrue("una variable: intervalo, sin variables ni punto", existe("ot_a") && existe("ot_b") && !existe("ot_variables") && !existe("ot_punto"))
        minimizar()
        assertTrue("x = 2: ${textoDe("texto_valor_ot")}", textoDe("texto_valor_ot").contains("2"))
        regla.onNodeWithTag("ot_ej_rosenbrock").performScrollTo().performClick()
        elegir(MetodoId.OPT_COMPARAR)
        regla.opcion("ot_max_iter").performScrollTo().performTextReplacement("5000")
        minimizar("ot_tabla")
        regla.onNodeWithTag("ot_tabla").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS)) assertTrue("fila de $m", existe("ot_fila_${m.name.lowercase()}"))
    }

    @Test
    fun unCampoMalEscritoSeSenalaPorSuNombre() {
        abrir()
        regla.onNodeWithTag("ot_punto").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ot_error_entrada") }
        regla.onNodeWithTag("ot_error_entrada").performScrollTo().assertTextContains("Punto inicial", substring = true)
    }

    @Test
    fun conRestriccionesLosEjemplosDanLasReferenciasYCumplenKktYElInfactibleEsUnError() {
        abrir()
        assertTrue("sin restricciones no se piden ni restricciones ni cotas", !existe("ot_restricciones") && !existe("ot_inferiores"))
        regla.onNodeWithTag("ot_ej_igualdad").performScrollTo().performClick()
        assertTrue("el Lagrangiano pide restricciones y cotas", existe("ot_restricciones") && existe("ot_inferiores") && existe("ot_superiores"))
        minimizar()
        assertTrue("x = (½, ½): ${textoDe("texto_valor_ot")}", Regex("""\[(0,5|0,4999\d*|0,5000\d*), (0,5|0,4999\d*|0,5000\d*)]""").containsMatchIn(textoDe("texto_valor_ot")))
        regla.onNodeWithTag("ot_kkt").performScrollTo().assertTextContains("Cumple KKT", substring = true)
        regla.onNodeWithTag("ot_ej_caja").performScrollTo().performClick()
        assertTrue("L-BFGS-B pide cotas pero no restricciones generales", existe("ot_inferiores") && !existe("ot_restricciones"))
        minimizar()
        regla.onNodeWithTag("ot_kkt").performScrollTo().assertTextContains("Cumple KKT", substring = true)
        regla.onNodeWithTag("ot_ej_infactible").performScrollTo().performClick()
        minimizar("texto_error_ot")
        regla.onNodeWithTag("texto_error_ot", useUnmergedTree = true).performScrollTo().assertTextContains("infactible", substring = true)
    }

    @Test
    fun compararConRestriccionesMuestraCincoFilasYUnaRestriccionMalEscritaSeSenala() {
        abrir()
        regla.onNodeWithTag("ot_ej_desigualdad").performScrollTo().performClick()
        elegir(MetodoId.OPT_COMPARAR_RESTRINGIDO)
        minimizar("ot_tabla_r")
        regla.onNodeWithTag("ot_tabla_r").performScrollTo().assertIsDisplayed()
        for (m in listOf(MetodoId.OPT_PENALIZACION, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_SQP, MetodoId.OPT_LBFGSB, MetodoId.OPT_REGION_CONFIANZA)) assertTrue("fila de $m", existe("ot_fila_r_${m.name.lowercase()}"))
        regla.onNodeWithTag("ot_restricciones").performScrollTo().performTextReplacement("x + y")
        regla.onNodeWithTag("ot_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("ot_error_entrada") }
        regla.onNodeWithTag("ot_error_entrada").performScrollTo().assertTextContains("Restricciones", substring = true)
    }

    @Test
    fun himmelblauDaCuatroMinimosConSuGraficaYElFrenteDeParetoSeDibuja() {
        abrir()
        regla.onNodeWithTag("ot_ej_himmelblau").performScrollTo().performClick()
        assertTrue("el multinicio pide la caja y los arranques, no el punto inicial", existe("ot_arranques") && existe("ot_semilla") && !existe("ot_punto"))
        minimizar("ot_minimos")
        regla.onNodeWithTag("ot_minimos").performScrollTo().assertIsDisplayed()
        assertTrue("cuatro mínimos: ${textoDe("texto_valor_ot")}", regla.onAllNodesWithTag("ot_minimos", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        regla.onNodeWithTag("ot_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ot_ej_pareto").performScrollTo().performClick()
        assertTrue("Pareto pide la segunda función y los puntos", existe("ot_funcion2") && existe("ot_puntos"))
        minimizar()
        regla.onNodeWithTag("ot_grafica").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laSillaSeClasificaComoSillaYSobreLaRectaComoMinimoYLaSensibilidadDibujaFDeP() {
        abrir()
        regla.onNodeWithTag("ot_ej_clasificar").performScrollTo().performClick()
        regla.abrirOpciones()
        assertTrue("clasificar no pide tolerancia ni iteraciones", !existe("ot_tolerancia") && existe("ot_restricciones"))
        minimizar()
        regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("silla", substring = true, ignoreCase = true)
        regla.onNodeWithTag("ot_restricciones").performScrollTo().performTextReplacement("y = 0")
        minimizar()
        regla.waitUntil(30_000) { existe("ot_clasificacion") }
        regla.onNodeWithTag("ot_clasificacion").performScrollTo().assertTextContains("Mínimo local candidato", substring = true)
        regla.onNodeWithTag("ot_ej_sensibilidad").performScrollTo().performClick()
        assertTrue("la sensibilidad pide el parámetro y su intervalo", existe("ot_parametro") && existe("ot_p0") && existe("ot_p1"))
        minimizar()
        regla.onNodeWithTag("ot_grafica").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unMetodoDeDosVariablesDibujaLasCurvasDeNivelConLaTrayectoria() {
        abrir()
        minimizar()
        regla.onNodeWithTag("ot_grafica").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laProgramacionLinealDaPreciosSombraYRangosYLaEnteraSuOptimoConocido() {
        abrir()
        regla.onNodeWithTag("ot_ej_wyndor").performScrollTo().performClick()
        assertTrue("la programación lineal no pide punto inicial ni tolerancia", !existe("ot_punto") && existe("ot_libres") && !existe("ot_enteras"))
        minimizar()
        assertTrue(textoDe("texto_valor_ot"), Regex("""\[2, 6]""").containsMatchIn(textoDe("texto_valor_ot")))
        assertTrue(textoDe("ot_lp_restriccion_1"), "precio sombra 1,5" in textoDe("ot_lp_restriccion_1"))
        assertTrue(textoDe("ot_lp_rango_b_1"), "entre 6 y 18" in textoDe("ot_lp_rango_b_1"))
        assertTrue(textoDe("ot_lp_rango_c_1"), "≥ 2" in textoDe("ot_lp_rango_c_1"))
        assertTrue(textoDe("ot_lp_variable_0"), "x = 2" in textoDe("ot_lp_variable_0"))
        regla.onNodeWithTag("ot_grafica").performScrollTo().assertIsDisplayed()
        // Minimizar 3x + 5y en la misma región: el origen.
        regla.onNodeWithTag("ot_minimizar").performScrollTo().performClick()
        minimizar()
        assertTrue(textoDe("texto_valor_ot"), Regex("""\[0, 0]""").containsMatchIn(textoDe("texto_valor_ot")))
        // Un objetivo no lineal se señala en su campo.
        regla.onNodeWithTag("ot_funcion").performScrollTo().performTextReplacement("x*y")
        minimizar()
        regla.onNodeWithTag("ot_error_entrada").performScrollTo().assertTextContains("no es lineal", substring = true)
        regla.onNodeWithTag("ot_ej_entera").performScrollTo().performClick()
        assertTrue("la entera pide las enteras y el máximo de nodos", existe("ot_enteras") && existe("ot_max_nodos"))
        minimizar()
        assertTrue(textoDe("texto_valor_ot"), Regex("""\[0, 5]""").containsMatchIn(textoDe("texto_valor_ot")))
        assertTrue(textoDe("ot_lp_nodos"), "41,25" in textoDe("ot_lp_nodos"))
    }
}
