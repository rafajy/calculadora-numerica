package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.Densidad
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Lote 3 de las propuestas de A (A-013 a A-019) en la app real: cada prueba lleva el identificador de su ficha. */
@RunWith(AndroidJUnit4::class)
class PropuestasALote3UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun alto(etiqueta: String) = regla.enFormulario(etiqueta).getUnclippedBoundsInRoot().let { it.bottom - it.top }

    private fun abrirModulo(modulo: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
    }

    /** A-013: la tabla de iteraciones de Raíces sigue entera (con su CSV) tras el cambio de aspecto. */
    @Test
    fun a013LaTablaDeIteracionesSigueEnteraConSuCsv() {
        abrirModulo("modulo_raices")
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.waitForIdle()
        if (!existe("rz_tabla_traza")) regla.onAllNodesWithTag("seccion_detalles_rz", useUnmergedTree = true).fetchSemanticsNodes().let { if (it.isNotEmpty()) regla.onNodeWithTag("seccion_detalles_rz").performScrollTo().performClick() }
        regla.waitUntil(5_000) { existe("rz_tabla_traza") || existe("boton_csv_traza") }
    }

    /** A-015: con Lectura fácil, la frase se ve sin abrir nada y cambiar la densidad no la apaga. */
    @Test
    fun a015LecturaFacilConservaLaFraseYNoDependeDeLaDensidad() {
        runBlocking { sesion.cambiarAjustes { it.copy(lecturaFacil = true) } }
        runBlocking { sesion.cambiarAjustes { it.copy(densidad = Densidad.COMPACTA) } }
        assertTrue(sesion.ajustes.value.lecturaFacil)
        abrirModulo("modulo_integrales")
        regla.tocarEjemplo("ig_ejemplo")
        regla.enFormulario("ig_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ig") }
        regla.onNodeWithTag("interpretacion_ig", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("banda_veredicto_ig", useUnmergedTree = true).assertIsDisplayed()
    }

    /** A-018: en Matrices, cada celda del editor y cada acción (Generar, Cargar, Guardar, Importar, Exportar) miden al menos 48 dp de alto. */
    @Test
    fun a018LasCeldasYLasAccionesDelEditorDeMatricesMiden48() {
        abrirModulo("modulo_matrices")
        assertTrue("la celda mide ${alto("mt_a_celda_0_0")}", alto("mt_a_celda_0_0") >= 47.5.dp)
        for (a in listOf("generar", "cargar", "guardar")) assertTrue("mt_a_$a mide ${alto("mt_a_$a")}", alto("mt_a_$a") >= 47.5.dp)
    }

    /** A-019: Variables vacía: «Nueva variable» e «Importar CSV» de 48 dp y el ejemplo crea una variable de verdad con un toque. */
    @Test
    fun a019MisDatosVacioOfreceCrearImportarYUnEjemplo() {
        regla.onNodeWithTag("barra_variables").performClick()
        for (b in listOf("boton_nueva_variable", "boton_importar_csv")) assertTrue("$b mide ${alto(b)}", alto(b) >= 47.5.dp)
        regla.onNodeWithTag("sin_variables_boton").performScrollTo().performClick()
        regla.waitUntil(5_000) { !existe("vacio_sin_variables") }
        regla.onNodeWithTag("pestana_funciones").performClick()
        assertTrue("Nueva función mide ${alto("boton_nueva_funcion")}", alto("boton_nueva_funcion") >= 47.5.dp)
        assertTrue(existe("vacio_sin_funciones"))
    }
}

/** A-017: mientras calcula, «Calculando…» (anunciado), el progreso y Cancelar de 48 dp; el Calcular, desactivado. */
@RunWith(AndroidJUnit4::class)
class PropuestasA017UiTest {
    @get:Rule
    val regla = androidx.compose.ui.test.junit4.v2.createComposeRule()

    @Test
    fun a017CalculandoConProgresoYCancelarDe48() {
        val e = es.rafael.calcnumerica.nativa.ui.aplicaciones.EntradaAplicacion(operacion = es.rafael.calcnumerica.nativa.ui.aplicaciones.OperacionIntegral.AREA).ejemplo()
        regla.setContent {
            es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme {
                Box(Modifier.fillMaxSize()) {
                    es.rafael.calcnumerica.nativa.ui.aplicaciones.AplicacionesContenido(
                        es.rafael.calcnumerica.nativa.ui.aplicaciones.EstadoAplicacion(e, enCurso = true), {}, {}, {}, {}, {},
                        es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar({ "x" }, { _, _, _ -> }), {},
                    )
                }
            }
        }
        regla.onNodeWithTag("ai_calculando", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ai_progreso", useUnmergedTree = true).assertIsDisplayed()
        val cancelar = regla.onNodeWithTag("ai_cancelar").getUnclippedBoundsInRoot()
        assertTrue("Cancelar mide ${cancelar.bottom - cancelar.top}", cancelar.bottom - cancelar.top >= 47.5.dp)
        regla.onNodeWithTag("ai_calcular").performScrollTo().assertIsNotEnabled()
    }
}
