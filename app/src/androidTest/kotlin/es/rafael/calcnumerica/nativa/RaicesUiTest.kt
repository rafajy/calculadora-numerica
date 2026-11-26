package es.rafael.calcnumerica.nativa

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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.raices.METODOS_RAICES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Raíces en la interfaz real (fase 3A). */
@RunWith(AndroidJUnit4::class)
class RaicesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun irARaices() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
    }

    private fun abrirRaices() = irARaices()

    private fun elegir(metodo: MetodoId) {
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("rz_metodo_${metodo.name.lowercase()}").performClick()
    }

    private fun calcular() {
        // fase 29A: con el formulario plegado, el «Calcular» que queda es el de la cabecera
        if (existe("rz_calcular")) regla.onNodeWithTag("rz_calcular").performScrollTo().performClick() else regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") || existe("rz_error_entrada") }
    }

    @Test
    fun elEjemploCalculaLaRaizYMuestraTablaYGraficas() {
        abrirRaices()
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        calcular()
        regla.onNodeWithTag("texto_valor_rz").performScrollTo().assertTextContains("2,0945514815", substring = true)
        regla.onNodeWithTag("texto_valor_rz_1").assertTextContains("f(raíz)", substring = true)
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_grafica_residuo").performScrollTo().assertIsDisplayed()
        regla.verGrafica("rz_grafica_funcion") // fase 29A: van en un carrusel
        regla.waitForIdle()
        regla.onNodeWithTag("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
        // todo resultado tiene su informe PDF (el selector de documentos del sistema no se puede manejar aquí)
        regla.onNodeWithTag("boton_pdf_rz").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elMenuOfreceLosDoceMetodosYCadaUnoDeshabilitaLoQueNoUsa() {
        abrirRaices()
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        assertEquals(12, METODOS_RAICES.size)
        for (m in METODOS_RAICES) regla.onNodeWithTag("rz_metodo_${m.name.lowercase()}").assertExists()
        regla.onNodeWithTag("rz_metodo_newton").performClick()
        regla.onNodeWithTag("rz_a").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("rz_a_motivo").assertTextContains("no se usa", substring = true, ignoreCase = true)
        regla.onNodeWithTag("rz_x0").assertIsEnabled()
        regla.onNodeWithTag("rz_derivada").assertIsEnabled()
        regla.onNodeWithTag("rz_x1").assertIsNotEnabled()
        elegir(MetodoId.BISECCION)
        regla.onNodeWithTag("rz_a").assertIsEnabled()
        regla.onNodeWithTag("rz_x0").assertIsNotEnabled()
        regla.onNodeWithTag("rz_x0_motivo").assertTextContains("intervalo", substring = true)
        regla.onNodeWithTag("rz_derivada_motivo").assertIsDisplayed()
        elegir(MetodoId.SECANTE)
        regla.onNodeWithTag("rz_x1").assertIsEnabled()
        elegir(MetodoId.NEWTON_MODIFICADO)
        regla.onNodeWithTag("rz_multiplicidad").assertIsEnabled()
        regla.onNodeWithTag("rz_segunda").assertIsEnabled()
        elegir(MetodoId.HALLEY)
        regla.onNodeWithTag("rz_multiplicidad").assertIsNotEnabled()
    }

    @Test
    fun unCampoQueFaltaOUnErrorDeSintaxisSeSenalanSinCalcular() {
        abrirRaices()
        calcular()
        regla.onNodeWithTag("rz_error_entrada").performScrollTo().assertTextContains("falta", substring = true)
        regla.onNodeWithTag("rz_funcion").performTextReplacement("x^2-")
        calcular()
        regla.onNodeWithTag("rz_error_entrada").assertTextContains("carácter", substring = true)
        assertEquals(0, regla.onAllNodesWithTag("tarjeta_resultado_rz").fetchSemanticsNodes().size)
    }

    @Test
    fun unPoloNoSePresentaComoRaiz() {
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performTextReplacement("tan(x)")
        elegir(MetodoId.BRENT)
        regla.onNodeWithTag("rz_a").performTextReplacement("1")
        regla.onNodeWithTag("rz_b").performTextReplacement("2")
        calcular()
        regla.onNodeWithTag("texto_error_rz").performScrollTo().assertTextContains("discontinuidad", substring = true)
    }

    @Test
    fun laRaizSeGuardaEnUnaVariableYSeUsaEnLaCalculadora() {
        abrirRaices()
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        calcular()
        // fase 29A: con dos salidas (la raíz y f(raíz)) «Guardar» es un menú
        regla.onNodeWithTag("boton_guardar_rz").performScrollTo().performClick()
        regla.onNodeWithTag("boton_guardar_rz_0").performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("r1")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.contexto.esDefinidoPublico("r1") }
        val r1 = (sesion.interprete.valorDe("r1") as Valor.Escalar).valor
        assertEquals(2.0945514815423265, r1, 1e-9)
        // ... y «f(raíz)» también se puede guardar, es un número pequeño
        regla.onNodeWithTag("boton_guardar_rz").performScrollTo().performClick()
        regla.onNodeWithTag("boton_guardar_rz_1").assertIsDisplayed()
    }

    @Test
    fun puntoFijoUsaGYLoDice() {
        abrirRaices()
        elegir(MetodoId.PUNTO_FIJO)
        regla.onNodeWithTag("rz_funcion").performTextReplacement("cos(x)")
        regla.onNodeWithTag("rz_x0").performTextReplacement("1")
        calcular()
        regla.onNodeWithTag("texto_valor_rz").performScrollTo().assertTextContains("0,7390851", substring = true)
    }

    @Test
    fun usaLasVariablesYFuncionesDeLaSesionYLaUnidadDeAngulo() {
        kotlinx.coroutines.runBlocking {
            sesion.definir("k=0.5")
            sesion.cambiarModoAngulo(es.rafael.calcnumerica.core.expr.ModoAngulo.GRADOS)
        }
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performTextReplacement("sin(x)-k")
        elegir(MetodoId.BRENT)
        regla.onNodeWithTag("rz_a").performTextReplacement("0")
        regla.onNodeWithTag("rz_b").performTextReplacement("90")
        calcular()
        regla.onNodeWithTag("texto_valor_rz").performScrollTo().assertTextContains("30", substring = true)
    }

    // ---------- 3B ----------

    @Test
    fun todasLasRaicesDaLasCuatroRaicesDeSenoYLaGraficaConMarcas() {
        abrirRaices()
        elegir(MetodoId.TODAS_LAS_RAICES)
        regla.onNodeWithTag("rz_ayuda_todas").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_funcion").performTextReplacement("sin(x)")
        regla.onNodeWithTag("rz_a").performTextReplacement("0")
        regla.onNodeWithTag("rz_b").performTextReplacement("10")
        calcular()
        for (k in 1..4) regla.onNodeWithTag("texto_valor_rz_$k").performScrollTo().assertTextContains("Raíz $k", substring = true)
        assertEquals(false, existe("texto_valor_rz_5"))
        regla.onNodeWithTag("rz_tabla_traza").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_tipo_leyenda").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
        assertEquals("no hay gráfica del residuo con varias raíces", false, existe("rz_grafica_residuo"))
    }

    @Test
    fun todasLasRaicesSinRaicesDiceQueNoEncontroNingunaYPorQueSeDescartoElPolo() {
        abrirRaices()
        elegir(MetodoId.TODAS_LAS_RAICES)
        regla.onNodeWithTag("rz_funcion").performTextReplacement("tan(x)")
        regla.onNodeWithTag("rz_a").performTextReplacement("1")
        regla.onNodeWithTag("rz_b").performTextReplacement("2")
        calcular()
        regla.onNodeWithTag("texto_error_rz").performScrollTo().assertTextContains("No se encontró ninguna raíz", substring = true)
        regla.onNodeWithTag("rz_grafica_funcion").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unMetodoIterativoMuestraElOrdenDeConvergenciaObservado() {
        abrirRaices()
        elegir(MetodoId.NEWTON)
        regla.onNodeWithTag("rz_funcion").performTextReplacement("x^3-2*x-5")
        regla.onNodeWithTag("rz_x0").performTextReplacement("3")
        regla.onNodeWithTag("rz_derivada").performTextReplacement("3*x^2-2")
        regla.opcion("rz_tol_abs").performTextReplacement("1e-300")
        regla.opcion("rz_tol_rel").performTextReplacement("4e-16")
        calcular()
        regla.onNodeWithTag("rz_orden").performScrollTo().assertTextContains("Orden de convergencia observado", substring = true)
    }

    @Test
    fun trasCalcularElFormularioSigueVisibleNoLoTapaElGrafico() {
        // regresión de la 3A: el fondo del gráfico se pintaba sobre toda la pantalla (la semántica no lo veía, los píxeles sí)
        assumeTrue(PUEDE_CAPTURAR)
        abrirRaices()
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        calcular()
        regla.abrirFormulario() // fase 29A: tras calcular se pliega
        regla.onNodeWithTag("rz_funcion").performScrollTo()
        assertTrue("el campo f(x) quedó tapado", regla.onNodeWithTag("rz_funcion").coloresVisibles() > 2)
    }

    @Test
    fun elBotonLaboratorioAbreElLaboratorio() {
        abrirRaices()
        regla.onNodeWithTag("rz_laboratorio").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_laboratorio").assertIsDisplayed()
    }
}
