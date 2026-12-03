package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Inicio
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 30A (piloto de usabilidad) en la app real: Inicio, Raíces (tarea, ejemplos arriba, datos no usados plegados, minigráfica, cifras dudosas,
 * glosario, fallos en tres partes, «Paso a paso» y «Cómo funciona») y la calculadora (vista previa, fórmula y un solo Calcular). Tras probarla en
 * el móvil: ejemplos plegados, minigráfica y vista previa apagadas por omisión, y la tolerancia en la frase del resultado.
 */
@RunWith(AndroidJUnit4::class)
class Fase30AUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun activar(cambio: (es.rafael.calcnumerica.nativa.datos.AjustesApp) -> es.rafael.calcnumerica.nativa.datos.AjustesApp) {
        regla.runOnIdle { kotlinx.coroutines.runBlocking { sesion.cambiarAjustes(cambio) } }
        regla.waitForIdle()
    }

    /** Deja pasar [ms] de tiempo real (lo que tarda en llegar algo que NO debe llegar). */
    private fun esperar(ms: Long) {
        Thread.sleep(ms)
        regla.waitForIdle()
    }

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrirRaices() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
    }

    private fun calcularRaiz() {
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.waitForIdle()
    }

    @Test
    fun inicioEsLaPrimeraPestanaYSusTareasAbrenSuModulo() {
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.onNodeWithTag("pantalla_inicio").assertIsDisplayed()
        regla.onNodeWithTag("ini_tarea_ecuacion").performScrollTo().assertTextContains("Newton", substring = true).performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
    }

    @Test
    fun pruebaEstoAbreSuModuloConLaFuncionPuesta() {
        val prueba = Inicio.pruebaDelDia(System.currentTimeMillis() / 86_400_000L)
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.onNodeWithTag("ini_prueba_abrir").performScrollTo().performClick()
        regla.waitUntil(10_000) { regla.onAllNodes(hasText(prueba.funcion, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun conElFormularioVacioLosEjemplosVanArribaPlegadosYSeDiceLaTarea() {
        abrirRaices()
        regla.onNodeWithTag("tarea_modulo").assertIsDisplayed()
        assertTrue("los ejemplos no están arriba", existe("ejemplos_arriba"))
        // pedido al probar la 30A: «Empieza con un ejemplo» sale plegado; se despliega al tocarlo
        assertFalse("los ejemplos no deben salir desplegados", existe("rz_ej_kepler"))
        regla.onNodeWithTag("seccion_ejemplos").performClick()
        val ejemplo = regla.onNodeWithTag("rz_ej_kepler").getUnclippedBoundsInRoot()
        val funcion = regla.onNodeWithTag("rz_funcion").getUnclippedBoundsInRoot()
        assertTrue("el ejemplo destacado no va antes que el formulario: $ejemplo, $funcion", ejemplo.bottom <= funcion.top)
        // al escribir, los ejemplos vuelven a su sitio de siempre (debajo de Calcular, plegados)
        regla.onNodeWithTag("rz_funcion").performTextReplacement("x^2-2")
        regla.waitForIdle()
        assertFalse(existe("ejemplos_arriba"))
    }

    @Test
    fun losDatosQueElMetodoNoUsaVanPlegadosYLaMinigraficaSoloSiSeActiva() {
        abrirRaices()
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("rz_metodo_newton").performClick()
        assertFalse("x₁ no debería estar a la vista con Newton", existe("rz_x1"))
        regla.onNodeWithTag("otros_datos").performScrollTo().performClick()
        regla.onNodeWithTag("rz_x1").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("rz_funcion").performScrollTo().performTextReplacement("x^2-2")
        regla.onNodeWithTag("rz_x0").performScrollTo().performTextReplacement("1")
        // pedido al probar la 30A: apagada por omisión; se enciende en Ajustes
        esperar(1_000)
        assertFalse("la minigráfica no debe salir sin activarla", existe("rz_minigrafica"))
        activar { it.copy(minigrafica = true) }
        regla.waitUntil(10_000) { existe("rz_minigrafica") }
    }

    @Test
    fun elResultadoMarcaLasCifrasDudosasExplicaLosTerminosYCuentaLosPasos() {
        abrirRaices()
        regla.tocarEjemplo("rz_ej_kepler")
        calcularRaiz()
        assertTrue("falta la nota de las cifras en gris", existe("cifras_nota_rz"))
        // pedido al probar la 30A: además del gris, el error estimado (±) y la tolerancia pedida, con palabras
        regla.onNodeWithTag("interpretacion_rz").assertTextContains("Precisión: ±", substring = true).assertTextContains("tolerancia 1e-12", substring = true)
        // el glosario: el primer término subrayado («residuo») abre su explicación
        regla.onNodeWithTag("interpretacion_rz").performScrollTo().performFirstLinkClick()
        regla.onNodeWithTag("glosario_def").assertIsDisplayed()
        regla.onNodeWithTag("glosario_cerrar").performClick()
        // paso a paso: plegado al empezar; se abre y avanza
        regla.onNodeWithTag("rz_seccion_pasos").performScrollTo().performClick()
        regla.onNodeWithTag("rz_paso_numero").performScrollTo().assertTextContains("Paso 1 de", substring = true)
        regla.onNodeWithTag("rz_paso_siguiente").performClick()
        regla.onNodeWithTag("rz_paso_numero").assertTextContains("Paso 2 de", substring = true)
        regla.onNodeWithTag("rz_paso_texto").assertTextContains("tangente", substring = true)
        assertTrue(existe("rz_paso_grafica"))
    }

    @Test
    fun unFalloSeCuentaEnTresPartesYComoFuncionaTieneSuDibujo() {
        abrirRaices()
        regla.tocarEjemplo("rz_ej_sin_signo")
        calcularRaiz()
        assertTrue("falta el «por qué»", existe("error_porque_rz"))
        assertTrue("falta el «qué puedes hacer»", existe("error_hacer_rz"))
        regla.enFormulario("rz_como_funciona").performScrollTo().performClick()
        regla.onNodeWithTag("rz_como_funciona_dialogo").assertIsDisplayed()
        regla.onNodeWithTag("rz_como_funciona_texto").assertIsDisplayed()
    }

    @Test
    fun laCalculadoraMuestraLaFormulaYLaVistaPreviaSoloSiSeActivaYTieneUnSoloCalcular() {
        assertFalse("ya no hay «Calcular» arriba", existe("boton_calcular_arriba"))
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.waitUntil(10_000) { existe("editor_sistema") }
        regla.onNodeWithTag("editor_sistema").performTextInput("1+1")
        // pedido al probar la 30A: sin activarla en Ajustes, nada de valor mientras se escribe
        esperar(1_000)
        assertFalse("la vista previa no debe salir sin activarla", existe("vista_previa"))
        assertTrue("falta la fórmula", existe("formula_calculadora"))
        activar { it.copy(vistaPrevia = true) }
        regla.onNodeWithTag("editor_sistema").performTextReplacement("sqrt(2)+pi^2/4-1/3")
        regla.waitUntil(10_000) { existe("vista_previa") }
        regla.onNodeWithTag("vista_previa").assertTextContains("= 3,5482813", substring = true)
        regla.onNodeWithTag("boton_teclado_sistema").performClick()
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(10_000) { existe("salida_simple") }
        regla.onNodeWithTag("salida_simple").assert(hasText("3,5482813", substring = true))
    }
}
