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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «EDO de valor inicial» (fase 10A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class EdoUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_edo").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.enFormulario("ed_metodo").performScrollTo().performClick()
        regla.enFormulario("ed_metodo_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun resolver(listo: String = "tarjeta_resultado_ed") {
        regla.enFormulario("ed_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ed_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun elOsciladorConRk45LlegaAMenosUnoEnPiConTablaYGrafica() {
        abrir()
        regla.elegirEjemplo("ed_ej_oscilador")
        resolver()
        assertTrue(textoDe("texto_valor_ed"), Regex("""\[(−1|-1|−0,99999999\d*|-0,99999999\d*|−1,0000000\d*|-1,0000000\d*),""").containsMatchIn(textoDe("texto_valor_ed")))
        regla.enFormulario("ed_grafica").performScrollTo().assertIsDisplayed()
        regla.enFormulario("ed_tabla").performScrollTo().assertIsDisplayed()
        regla.enFormulario("ed_pasos", useUnmergedTree = true).performScrollTo().assertTextContains("aceptados", substring = true)
    }

    @Test
    fun losDePasoFijoPidenHYLosEstadosSeMuestranAlEscribir() {
        abrir()
        regla.abrirOpciones()
        assertTrue("RK45: tolerancias y puntos, sin h", existe("ed_rtol") && existe("ed_puntos") && !existe("ed_paso"))
        elegir(MetodoId.EDO_RK4)
        assertTrue("RK4: h, sin tolerancias", existe("ed_paso") && !existe("ed_rtol"))
        regla.enFormulario("ed_ecuaciones").performScrollTo().performTextReplacement("y'' = -y")
        regla.enFormulario("ed_iniciales").performScrollTo().performTextReplacement("1, 0")
        regla.waitUntil(5_000) { regla.onAllNodesWithTag("ed_iniciales", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        regla.enFormulario("ed_t1").performScrollTo().performTextReplacement("1")
        regla.enFormulario("ed_paso").performScrollTo().performTextReplacement("0.1")
        resolver()
        regla.enFormulario("ed_pasos", useUnmergedTree = true).performScrollTo().assertTextContains("10 pasos", substring = true)
    }

    @Test
    fun unaSolucionQueExplotaEsUnErrorConSuInstante() {
        abrir()
        regla.enFormulario("ed_ecuaciones").performScrollTo().performTextReplacement("y' = y^2")
        regla.enFormulario("ed_iniciales").performScrollTo().performTextReplacement("1")
        regla.enFormulario("ed_t1").performScrollTo().performTextReplacement("2")
        resolver("texto_error_ed")
        regla.onNodeWithTag("texto_error_ed", useUnmergedTree = true).performScrollTo().assertTextContains("singularidad", substring = true)
    }

    @Test
    fun elEventoDelEjemploYLaRigidaConBdf2YElDiagramaDeFases() {
        abrir()
        regla.elegirEjemplo("ed_ej_exponencial")
        resolver()
        regla.enFormulario("ed_eventos").performScrollTo().assertIsDisplayed()
        regla.elegirEjemplo("ed_ej_rigida")
        resolver()
        assertTrue(textoDe("texto_valor_ed"), textoDe("texto_valor_ed").contains("2,2635"))
        regla.elegirEjemplo("ed_ej_lotka_volterra")
        elegir(MetodoId.EDO_RK45)
        resolver()
        regla.enFormulario("ed_fases").performScrollTo().assertIsDisplayed()
        regla.enFormulario("ed_fases_x_1").performScrollTo().performClick()
        regla.enFormulario("ed_fases").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laComparativaYElRefinamientoMuestranSusTablas() {
        abrir()
        regla.elegirEjemplo("ed_ej_oscilador")
        elegir(MetodoId.EDO_COMPARATIVA)
        resolver("ed_comparativa")
        regla.enFormulario("ed_comparativa").performScrollTo().assertIsDisplayed()
        elegir(MetodoId.EDO_REFINAMIENTO)
        regla.enFormulario("ed_niveles").performScrollTo().performTextReplacement("4")
        resolver("ed_refinamiento")
        regla.enFormulario("ed_refinamiento").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elPenduloDaSusEquilibriosYAlTocarLaGraficaSeTrazaLaTrayectoria() {
        // fase 19I
        abrir()
        regla.elegirEjemplo("ed_ej_pendulo")
        assertTrue("sin condiciones iniciales ni intervalo", !existe("ed_iniciales") && !existe("ed_t1") && existe("ed_x_desde") && existe("ed_tiempo"))
        resolver("ed_campo")
        assertTrue(textoDe("ed_equilibrio_1"), textoDe("ed_equilibrio_1").contains("foco estable"))
        assertTrue(textoDe("ed_equilibrio_0"), textoDe("ed_equilibrio_0").contains("silla"))
        assertTrue(textoDe("ed_trayectorias"), textoDe("ed_trayectorias").endsWith("0"))
        regla.enFormulario("ed_campo").performScrollTo().performTouchInput { click(Offset(width * 0.6f, height * 0.4f)) }
        regla.waitUntil(30_000) { textoDe("ed_trayectorias").endsWith("1") }
        // también escribiendo el punto
        regla.enFormulario("ed_punto").performScrollTo().performTextReplacement("-1, 1")
        regla.enFormulario("ed_trazar").performScrollTo().performClick()
        regla.waitUntil(30_000) { textoDe("ed_trayectorias").endsWith("2") }
        regla.enFormulario("ed_borrar_trayectorias").performScrollTo().performClick()
        regla.waitUntil(5_000) { textoDe("ed_trayectorias").endsWith("0") }
    }

    @Test
    fun lasPendientesDeUnaEcuacionPidenIsoclinasYUnSistemaConTNoSeAdmite() {
        abrir()
        regla.elegirEjemplo("ed_ej_pendientes")
        regla.waitUntil(5_000) { existe("ed_isoclinas") && !existe("ed_tiempo") }
        resolver("ed_campo")
        regla.enFormulario("ed_campo_leyenda", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        regla.enFormulario("ed_ecuaciones").performScrollTo().performTextReplacement("x' = y\ny' = -x + cos(t)")
        resolver()
        assertTrue(existe("ed_error_entrada"))
    }
}
