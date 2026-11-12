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

/** El módulo «Álgebra dispersa» (fase 7B) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class DispersosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_algebra_dispersa").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_dispersos").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("dp_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("dp_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun resolver(listo: String = "tarjeta_resultado_dp") {
        regla.onNodeWithTag("dp_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("dp_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun elEjemploPoisson2DSeResuelveYElVectorLargoSeResumeConSuInfoYSuErrorReal() {
        abrir()
        resolver()
        regla.onNodeWithTag("tarjeta_resultado_dp").performScrollTo().assertIsDisplayed()
        assertTrue("el vector de 2500 componentes se resume: ${textoDe("texto_valor_dp")}", textoDe("texto_valor_dp").contains("2500 elementos"))
        assertTrue(textoDe("dp_info").contains("2500×2500"))
        assertTrue("error real frente a x = (1, …, 1): ${textoDe("dp_error_conocido")}", existe("dp_error_conocido"))
    }

    @Test
    fun elPrecondicionadorYElMetodoCambianLosCamposYIlu0NoVaConElGradienteConjugado() {
        abrir()
        regla.abrirOpciones()
        assertTrue("PCG no pide el reinicio", !existe("dp_reinicio"))
        elegir(MetodoId.SPARSE_GMRES)
        regla.abrirOpciones()
        assertTrue("GMRES sí", existe("dp_reinicio"))
        elegir(MetodoId.SPARSE_PCG)
        regla.onNodeWithTag("dp_prec_ilu0").performScrollTo().performClick()
        resolver("texto_error_dp")
        regla.onNodeWithTag("texto_error_dp", useUnmergedTree = true).performScrollTo().assertTextContains("simétrico", substring = true)
        regla.onNodeWithTag("dp_prec_ic0").performScrollTo().performClick()
        resolver()
        assertTrue(!existe("texto_error_dp"))
        elegir(MetodoId.SPARSE_COMPARAR_PREC)
        assertTrue("al comparar precondicionadores se elige el método y no el precondicionador", existe("dp_metodo_base") && !existe("dp_prec_ic0"))
    }

    @Test
    fun laTridiagonalYLaListaCooSeResuelvenYUnaLineaMalEscritaSeSenala() {
        abrir()
        regla.onNodeWithTag("dp_entrada_tridiagonal").performScrollTo().performClick()
        regla.onNodeWithTag("dp_n").performScrollTo().performTextReplacement("200")
        resolver()
        assertTrue(textoDe("dp_info").contains("200×200"))
        regla.onNodeWithTag("dp_entrada_coo").performScrollTo().performClick()
        resolver()
        assertTrue(textoDe("dp_info").contains("3×3"))
        regla.onNodeWithTag("dp_coo").performScrollTo().performTextReplacement("1 1 4, 2 2")
        regla.onNodeWithTag("dp_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("dp_error_entrada") }
        regla.onNodeWithTag("dp_error_entrada").performScrollTo().assertTextContains("Línea 1", substring = true)
    }

    @Test
    fun laComparacionDeMetodosYDePrecondicionadoresMuestraSusFilas() {
        abrir()
        regla.onNodeWithTag("dp_tamano").performScrollTo().performTextReplacement("15")
        elegir(MetodoId.SPARSE_COMPARAR)
        regla.opcion("dp_reinicio").performScrollTo().performTextReplacement("225")
        resolver("dp_tabla")
        regla.onNodeWithTag("dp_tabla").performScrollTo().assertIsDisplayed()
        assertTrue((1..4).all { existe("dp_fila_$it") })
        elegir(MetodoId.SPARSE_COMPARAR_PREC)
        resolver("dp_tabla")
        assertTrue((1..4).all { existe("dp_fila_$it") })
    }

    @Test
    fun unaMatrizEnormeSeRechazaPorLaMemoriaSinCaerse() {
        abrir()
        regla.onNodeWithTag("dp_entrada_tridiagonal").performScrollTo().performClick()
        regla.onNodeWithTag("dp_n").performScrollTo().performTextReplacement("2000000")
        resolver("texto_error_dp")
        regla.onNodeWithTag("texto_error_dp", useUnmergedTree = true).performScrollTo().assertTextContains("celdas", substring = true)
    }
}
