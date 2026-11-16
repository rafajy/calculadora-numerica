package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo «Interpolación» (fase 9A) en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class InterpolacionUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_interpolacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_interpolacion").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("ip_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ip_metodo_${m.name.lowercase()}").performClick()
    }

    private fun interpolar(listo: String = "tarjeta_resultado_ip") {
        regla.onNodeWithTag("ip_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe(listo) || existe("ip_error_entrada") }
    }

    private fun textoDe(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta, useUnmergedTree = true).performScrollTo()
        return regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    private fun guardarComoFuncion(nombre: String) {
        regla.onNodeWithTag("ip_guardar_funcion").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement(nombre)
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico(nombre) }
    }

    private fun valor(expresion: String): Double = ((sesion.interprete.ejecutar(expresion) as Resultado.Exito).valor as Valor.Escalar).valor

    @Test
    fun elEjemploDeNewtonDa475ConSuFormulaYSeGuardaComoFuncion() {
        abrir()
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        assertTrue(textoDe("texto_valor_ip"), textoDe("texto_valor_ip").contains("4,75"))
        regla.onNodeWithTag("ip_formula").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ip_grafica").performScrollTo().assertIsDisplayed()
        guardarComoFuncion("p")
        assertEquals(4.75, valor("p(1.5)"), 0.0)
        regla.onNodeWithTag("ip_copiar").performScrollTo().performClick()
        regla.onNodeWithTag("ip_copiado", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elSplineMuestraSusTramosYSeGuardaComoFuncionTabulada() {
        abrir()
        elegir(MetodoId.INTERP_SPLINE)
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithTag("ip_formula").performScrollTo()
        // los índices se dibujan como letras pequeñas desplazadas (TextoMatematico): «S₁(x)» se lee «S1(x)»
        regla.onNodeWithText("S1(x)", substring = true, useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        guardarComoFuncion("s")
        assertTrue((sesion.interprete.valorDe("s") as Valor.FuncionTabulada).esSpline)
        assertEquals(textoDe("texto_valor_ip").substringAfterLast("\n").replace(',', '.').toDouble(), valor("s(2.5)"), 1e-15)
    }

    @Test
    fun hermiteConSuEjemploYErroresDeEntradaConLaLinea() {
        abrir()
        elegir(MetodoId.INTERP_HERMITE)
        regla.onNodeWithTag("ip_puntos").performScrollTo().performTextReplacement("0, 0\n1, 1")
        interpolar()
        regla.onNodeWithTag("ip_error_entrada", useUnmergedTree = true).performScrollTo().assertTextContains("línea 1", substring = true)
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        assertTrue(textoDe("texto_valor_ip"), textoDe("texto_valor_ip").contains("0,125"))
    }

    @Test
    fun losDatosDeUnaVariableYUnSplineFueraDeSuDominioEsUnError() {
        runBlocking { sesion.esperarCarga(); sesion.definir("tab = [[0, 1], [1, 3], [2, 7]]") }
        abrir()
        regla.onNodeWithTag("ip_fuente_variable").performScrollTo().performClick()
        regla.onNodeWithTag("ip_variable").performScrollTo().performTextReplacement("tab")
        regla.onNodeWithTag("ip_evaluar").performScrollTo().performTextReplacement("1.5")
        interpolar()
        assertTrue(textoDe("texto_valor_ip"), textoDe("texto_valor_ip").contains("4,75"))
        elegir(MetodoId.INTERP_SPLINE)
        regla.onNodeWithTag("ip_evaluar").performScrollTo().performTextReplacement("3")
        interpolar("texto_error_ip")
        regla.onNodeWithTag("texto_error_ip", useUnmergedTree = true).performScrollTo().assertTextContains("dominio", substring = true)
        regla.onNodeWithTag("ip_importar_csv").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun laRegresionPolinomicaMuestraParametrosConErrorYSusTablasYSeGuardaComoFuncion() {
        abrir()
        elegir(MetodoId.AJUSTE_POLINOMICO)
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithText("a1 = 1,99394 ±", substring = true, useUnmergedTree = true).assertExists()
        regla.onNodeWithTag("ip_estadisticos", useUnmergedTree = true).performScrollTo().assertTextContains("R2 = ", substring = true) // «R²», con el 2 dibujado como superíndice
        regla.onNodeWithTag("ip_tabla_coeficientes").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ip_grafica_residuos").performScrollTo().assertIsDisplayed()
        guardarComoFuncion("recta")
        assertEquals(1.0733333333333333 + 1.9939393939393939 * 11, valor("recta(11)"), 1e-12)
    }

    @Test
    fun elAjusteNoLinealDelEjemploYLaRobustaConSusCampos() {
        abrir()
        elegir(MetodoId.AJUSTE_NO_LINEAL)
        regla.abrirOpciones()
        assertTrue(existe("ip_modelo") && existe("ip_parametros") && existe("ip_tolerancia") && !existe("ip_grado"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithTag("ip_formula").performScrollTo()
        regla.onNodeWithText("y(x) = 1,99572*exp(0,500892*x)", useUnmergedTree = true).assertExists()
        elegir(MetodoId.AJUSTE_ROBUSTO)
        assertTrue(existe("ip_grado") && existe("ip_perdida_huber") && existe("ip_perdida_soft_l1") && !existe("ip_modelo"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag("ip_perdida_soft_l1").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithTag("ip_tabla_residuos").performScrollTo().assertIsDisplayed()
        val linea = regla.onNodeWithText("a1 = ", substring = true, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        val a1 = linea.substringAfter("a1 = ").substringBefore(" ").replace(',', '.').toDouble()
        assertEquals("la pendiente robusta ($linea)", 3.0, a1, 0.05)
    }

    @Test
    fun elAjusteConFuncionesBaseDelEjemploSeGuardaComoFuncionYLaRobustaPideTolerancia() {
        abrir()
        elegir(MetodoId.AJUSTE_BASES)
        assertTrue(existe("ip_bases") && existe("ip_perdida_cuadratica") && !existe("ip_grado") && !existe("ip_modelo") && !existe("ip_tolerancia"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithTag("ip_formula").performScrollTo()
        regla.onNodeWithText("y(x) = 2,06761·sin(x) + 0,5031·exp(x) − 1,07102", useUnmergedTree = true).assertExists()
        regla.onNodeWithText("a1 (sin(x)) = 2,06761 ±", substring = true, useUnmergedTree = true).assertExists()
        guardarComoFuncion("fb")
        assertEquals(6.295390146270688, valor("fb(2.5)"), 1e-11)
        // con Huber aparecen la tolerancia y las iteraciones
        regla.onNodeWithTag("ip_perdida_huber").performScrollTo().performClick()
        regla.abrirOpciones()
        assertTrue(existe("ip_tolerancia") && existe("ip_iteraciones"))
        // una base que sobra se explica
        regla.onNodeWithTag("ip_perdida_cuadratica").performScrollTo().performClick()
        regla.onNodeWithTag("ip_bases").performScrollTo().performTextReplacement("x\n2*x")
        interpolar("texto_error_ip")
        regla.onNodeWithTag("texto_error_ip", useUnmergedTree = true).performScrollTo().assertTextContains("«2*x»", substring = true)
    }

    @Test
    fun losTresSuavizadosConSuEjemploSeccionTablaGraficasYGuardadoComoFuncion() {
        abrir()
        regla.onNodeWithTag("ip_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ip_seccion_suavizado").assertExists()
        regla.onNodeWithTag("ip_metodo_suavizado_savitzky_golay").performClick()
        assertTrue(existe("ip_ventana") && existe("ip_grado") && !existe("ip_evaluar") && !existe("ip_lambda_gcv"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar()
        regla.onNodeWithTag("ip_tabla_suavizado").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ip_grafica").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ip_grafica_residuos").performScrollTo().assertIsDisplayed()
        guardarComoFuncion("sg")
        assertTrue(sesion.interprete.valorDe("sg") is Valor.FuncionTabulada)
        // el spline por GCV dice su λ y se guarda como spline
        elegir(MetodoId.SUAVIZADO_SPLINE)
        assertTrue(existe("ip_lambda_gcv") && !existe("ip_ventana") && !existe("ip_lambda"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar("ip_estadisticos")
        assertTrue(textoDe("ip_estadisticos"), textoDe("ip_estadisticos").contains("(GCV)"))
        guardarComoFuncion("ss")
        assertTrue((sesion.interprete.valorDe("ss") as Valor.FuncionTabulada).esSpline)
        // λ a mano: el campo aparece y vacío es un error de entrada
        regla.onNodeWithTag("ip_lambda_manual").performScrollTo().performClick()
        interpolar()
        assertTrue(existe("ip_error_entrada"))
        // la media móvil
        elegir(MetodoId.SUAVIZADO_MEDIA_MOVIL)
        assertTrue(existe("ip_ventana") && !existe("ip_grado"))
        regla.onNodeWithTag("ip_ejemplo").performScrollTo().performClick()
        interpolar("ip_tabla_suavizado")
        regla.onNodeWithTag("ip_tabla_suavizado").performScrollTo().assertIsDisplayed()
    }
}
