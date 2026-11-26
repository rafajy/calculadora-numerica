package es.rafael.calcnumerica.nativa

import android.content.Intent
import android.os.Build
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.plataforma.Atajos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 28 en la interfaz real: Gauss con peso y la oscilatoria en Integrales (B, C), sqrtm en Matrices (D), la recurrencia de Fibonacci (E),
 * el ejemplo de Leontief (F), «Abrir en…» de Interpolación a Integrales (G) y el acceso directo que abre un módulo (H).
 */
@RunWith(AndroidJUnit4::class)
class Fase28UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    private fun textoCampo(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun calcularIntegral() {
        regla.enFormulario("ig_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ig") || existe("ig_error_entrada") }
    }

    private fun elegirIntegral(m: MetodoId) {
        regla.enFormulario("ig_metodo").performScrollTo().performClick()
        regla.enFormulario("ig_metodo_${m.name.lowercase()}").performScrollTo().performClick()
    }

    @Test
    fun gaussConPesoYOscilatoriaEnIntegrales() {
        abrir("modulo_integrales", "pantalla_integrales")
        elegirIntegral(MetodoId.INTEG_GAUSS_PESO)
        // el intervalo lo fija el peso; β solo con Jacobi
        assertTrue(!existe("ig_a") && existe("ig_dominio_peso"))
        regla.enFormulario("ig_ejemplo").performScrollTo().performClick()
        regla.enFormulario("ig_beta").performScrollTo().assertIsNotEnabled()
        calcularIntegral()
        regla.onNodeWithTag("texto_valor_ig").performScrollTo().assertTextContains("1,38038844704314", substring = true) // √π·e^(−1/4)
        regla.enFormulario("ig_peso_jacobi").performScrollTo().performClick()
        regla.enFormulario("ig_beta").performScrollTo().assertIsEnabled()
        // la oscilatoria: ∫₀^∞ sin x/x = π/2
        elegirIntegral(MetodoId.INTEG_OSCILATORIA_INFINITA)
        regla.enFormulario("ig_ejemplo").performScrollTo().performClick()
        calcularIntegral()
        regla.onNodeWithTag("texto_valor_ig").performScrollTo().assertTextContains("1,5707963", substring = true)
        regla.enFormulario("ig_grafica_convergencia").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun sqrtmEnMatrices() {
        abrir("modulo_matrices", "pantalla_matrices")
        // A de 2×2 (si abre con otro tamaño, se deja en 2×2)
        while (existe("mt_a_celda_2_0")) regla.enFormulario("mt_a_filas_menos").performScrollTo().performClick()
        while (existe("mt_a_celda_0_2")) regla.enFormulario("mt_a_columnas_menos").performScrollTo().performClick()
        for ((celda, v) in listOf("0_0" to "4", "0_1" to "0", "1_0" to "0", "1_1" to "9")) regla.onNodeWithTag("mt_a_celda_$celda").performScrollTo().performTextReplacement(v)
        regla.enFormulario("mt_operacion").performScrollTo().performClick()
        regla.enFormulario("mt_op_${MetodoId.MATRICES_SQRTM.name.lowercase()}").performScrollTo().performClick()
        regla.enFormulario("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_mt") || existe("mt_error_entrada") }
        regla.onNodeWithTag("tarjeta_resultado_mt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leontiefConSuEjemploEnSistemas() {
        // el botón del ejemplo carga los tres sectores de Lay
        abrir("modulo_sistemas", "pantalla_sistemas")
        regla.enFormulario("mt_operacion").performScrollTo().performClick()
        regla.enFormulario("mt_op_${MetodoId.SISTEMAS_LEONTIEF.name.lowercase()}").performScrollTo().performClick()
        regla.enFormulario("ss_ayuda_leontief").performScrollTo().assertIsDisplayed()
        regla.enFormulario("ss_ejemplo_leontief").performScrollTo().performClick()
        regla.enFormulario("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_mt") || existe("mt_error_entrada") }
        assertTrue(textoDe("texto_valor_mt"), "225,925925" in textoDe("texto_valor_mt"))
    }

    @Test
    fun laRecurrenciaDeFibonacci() {
        abrir("modulo_iteraciones", "pantalla_iteraciones")
        regla.enFormulario("it_op_recurrencia").performScrollTo().performClick()
        assertTrue(!existe("it_funcion"))
        regla.enFormulario("it_ejemplo").performScrollTo().performClick()
        regla.enFormulario("it_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_it") || existe("it_error_entrada") }
        regla.enFormulario("it_radio").performScrollTo().assertTextContains("1,618", substring = true)
        regla.enFormulario("it_formula_0").performScrollTo().assertIsDisplayed()
        regla.enFormulario("it_grafica_recurrencia").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun abrirElSplineEnIntegralesSinCrearVariables() {
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        abrir("modulo_interpolacion", "pantalla_interpolacion")
        regla.enFormulario("ip_metodo").performScrollTo().performClick()
        regla.enFormulario("ip_metodo_${MetodoId.INTERP_SPLINE.name.lowercase()}").performClick()
        regla.enFormulario("ip_puntos").performScrollTo().performTextReplacement("0, 0\n1, 1\n2, 0\n3, 2")
        regla.enFormulario("ip_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ip") || existe("ip_error_entrada") }
        val antes = sesion.interprete.contexto.exportarDefiniciones().size
        regla.onNodeWithTag("abrir_en_ip").performScrollTo().performClick()
        regla.onNodeWithTag("abrir_en_integrales_ip").performClick()
        regla.onNodeWithTag("pantalla_integrales").assertIsDisplayed()
        regla.waitUntil(5_000) { "piecewise" in textoCampo("ig_funcion") }
        assertEquals("3.0", textoCampo("ig_b"))
        calcularIntegral()
        regla.onNodeWithTag("tarjeta_resultado_ig").performScrollTo().assertIsDisplayed()
        assertEquals("sin variables nuevas", antes, sesion.interprete.contexto.exportarDefiniciones().size)
    }

    @Test
    fun unAccesoDirectoAbreSuModuloYElUltimoSeRecuerda() {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        regla.onNodeWithTag("boton_modulos").assertIsDisplayed()
        // lo mismo que hace onNewIntent cuando el acceso llega con la app abierta
        regla.runOnUiThread { regla.activity.recibirAcceso(Atajos.intent(contexto, Modulo.INTEGRALES)) }
        regla.waitUntil(10_000) { existe("pantalla_integrales") }
        if (Build.VERSION.SDK_INT >= 25) {
            regla.waitUntil(10_000) { ShortcutManagerCompat.getDynamicShortcuts(contexto).any { it.id == Atajos.ID_ULTIMO } }
            val ultimo = ShortcutManagerCompat.getDynamicShortcuts(contexto).first { it.id == Atajos.ID_ULTIMO }
            assertEquals(Modulo.INTEGRALES.ruta, ultimo.intent.getStringExtra(Atajos.EXTRA_RUTA))
        }
        // una ruta que no es de un módulo no abre nada
        assertEquals(null, Atajos.rutaPedida(Intent().putExtra(Atajos.EXTRA_RUTA, "ajustes")))
    }
}
