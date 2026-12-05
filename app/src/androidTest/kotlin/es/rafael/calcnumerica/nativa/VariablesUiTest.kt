package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.dominio.RUTA_VARIABLES
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Fase 2B en la interfaz real: guardar en variable, recientes, gestor de variables y funciones, y que todo sobreviva. */
@RunWith(AndroidJUnit4::class)
class VariablesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun pulsar(etiqueta: String) {
        for ((i, fila) in DisposicionTeclado.filas(FamiliaTeclas.TRIG).withIndex()) for ((j, t) in fila.withIndex()) {
            if (i >= DisposicionTeclado.FILAS_CIENTIFICAS && t.etiqueta == etiqueta) {
                regla.onNodeWithTag("tecla_${i}_$j").performClick()
                return
            }
        }
        throw AssertionError("no hay tecla fija «$etiqueta»")
    }

    private fun teclear(texto: String) = texto.forEach { pulsar(it.toString()) }

    private fun calcularYEsperarSalida(contiene: String) {
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(30_000) {
            try {
                regla.onNodeWithTag("salida_simple").assertTextContains(contiene, substring = true)
                true
            } catch (e: AssertionError) {
                false
            }
        }
    }

    private fun irAVariables() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_variables_funciones").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_variables").assertIsDisplayed()
    }

    // ---------- Guardar en variable ----------

    @Test
    fun elResultadoSeGuardaEnUnaVariableYSeUsa() {
        teclear("2+3")
        calcularYEsperarSalida("5")
        regla.onNodeWithTag("boton_guardar_salida").performClick()
        regla.onNodeWithTag("campo_nombre_variable").assertTextContains("r", substring = true) // sugiere «r»
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { !existe("dialogo_guardar") }
        pulsar("2")
        // «2*r»: la r se escribe con el teclado del sistema o por la familia Símbolos; aquí con inserción desde el gestor
        irAVariables()
        regla.onNodeWithTag("variable_insertar_r").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("2r") // 2 y r pegados = producto implícito
        calcularYEsperarSalida("10")
    }

    @Test
    fun unNombreNoValidoDejaElDialogoAbiertoConSuMotivo() {
        teclear("7")
        calcularYEsperarSalida("7")
        regla.onNodeWithTag("boton_guardar_salida").performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("pi")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.onNodeWithTag("texto_error_guardar").assertIsDisplayed()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("siete")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { !existe("dialogo_guardar") }
        assertTrue(app.sesion.interprete.contexto.esDefinidoPublico("siete"))
    }

    @Test
    fun unaEntradaDelHistorialSeGuardaConPulsacionLarga() {
        regla.onNodeWithTag("boton_modo").performClick()
        teclear("6")
        pulsar("×")
        teclear("7")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(30_000) { existe("historial_e1") }
        regla.onNodeWithTag("historial_e1", useUnmergedTree = true).performTouchInput { longClick() }
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("p")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { !existe("dialogo_guardar") }
        assertEquals(42.0, ((app.sesion.interprete.valorDe("p")) as Valor.Escalar).valor, 0.0)
    }

    // ---------- Recientes ----------

    @Test
    fun elPanelDeRecientesMuestraFijaInsertaYQuita() {
        for (n in listOf("1", "2", "3")) {
            teclear(n)
            calcularYEsperarSalida(n)
        }
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_recientes").performClick()
        regla.onNodeWithTag("panel_recientes").assertIsDisplayed()
        val ids = app.sesion.recientes.value.map { it.id }
        assertEquals(3, ids.size)
        // el más nuevo primero
        regla.onNodeWithTag("reciente_valor_${ids[0]}", useUnmergedTree = true).assertTextContains("3")
        regla.onNodeWithTag("reciente_fijar_${ids[2]}").performClick() // fija el «1»
        regla.waitUntil(10_000) { app.sesion.recientes.value.first().id == ids[2] }
        regla.onNodeWithTag("reciente_quitar_${ids[1]}").performClick()
        regla.waitUntil(10_000) { app.sesion.recientes.value.size == 2 }
        regla.onNodeWithTag("reciente_insertar_${ids[2]}").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("1.0")
    }

    // ---------- Gestor de variables y funciones ----------

    @Test
    fun elGestorCreaEditaDuplicaInsertaYEliminaVariables() {
        irAVariables()
        regla.onNodeWithTag("sin_variables").assertIsDisplayed()
        regla.onNodeWithTag("boton_nueva_variable").performClick()
        regla.onNodeWithTag("campo_variable_nombre").performTextReplacement("a")
        regla.onNodeWithTag("campo_variable_expresion").performTextReplacement("3")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("variable_texto_a") }
        regla.onNodeWithTag("variable_texto_a", useUnmergedTree = true).assertTextContains("a = 3", substring = true)
        // una expresión con error: el diálogo se queda con el mensaje
        regla.onNodeWithTag("boton_nueva_variable").performClick()
        regla.onNodeWithTag("campo_variable_nombre").performTextReplacement("b")
        regla.onNodeWithTag("campo_variable_expresion").performTextReplacement("a+*2")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.onNodeWithTag("texto_error_definicion").assertIsDisplayed()
        regla.onNodeWithTag("campo_variable_expresion").performTextReplacement("a*10")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("variable_texto_b") }
        regla.onNodeWithTag("variable_texto_b", useUnmergedTree = true).assertTextContains("30", substring = true)
        // editar a: b (viva) cambia con ella
        regla.onNodeWithTag("variable_editar_a").performClick()
        regla.onNodeWithTag("campo_variable_expresion").performTextReplacement("5")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { runCatching { regla.onNodeWithTag("variable_texto_b", useUnmergedTree = true).assertTextContains("50", substring = true) }.isSuccess }
        // duplicar
        regla.onNodeWithTag("variable_duplicar_a").performClick()
        regla.waitUntil(10_000) { existe("variable_texto_a_2") }
        // eliminar una usada por otra: se explica y no se borra
        regla.onNodeWithTag("variable_eliminar_a").performClick()
        regla.onNodeWithTag("boton_eliminar_confirmar").performClick()
        regla.onNodeWithTag("texto_error_eliminar").assertTextContains("b", substring = true)
        regla.onNodeWithTag("boton_eliminar_cancelar").performClick()
        // eliminar una libre
        regla.onNodeWithTag("variable_eliminar_a_2").performClick()
        regla.onNodeWithTag("boton_eliminar_confirmar").performClick()
        regla.waitUntil(10_000) { !existe("variable_texto_a_2") }
        // insertar vuelve a la calculadora con el nombre en el editor
        regla.onNodeWithTag("variable_insertar_b").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("b")
    }

    @Test
    fun elBotonGraficaDeUnaFuncionAbreElModuloGraficosConEllaYSusParametrosComoDeslizadores() {
        irAVariables()
        regla.onNodeWithTag("pestana_funciones").performClick()
        regla.onNodeWithTag("boton_nueva_funcion").performClick()
        regla.onNodeWithTag("campo_funcion_nombre").performTextReplacement("onda")
        regla.onNodeWithTag("campo_funcion_parametros").performTextReplacement("t, a")
        regla.onNodeWithTag("campo_funcion_cuerpo").performTextReplacement("a*sin(t)")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("funcion_texto_onda") }
        regla.onNodeWithTag("funcion_grafica_onda").performClick()
        regla.onNodeWithTag("pantalla_graficos").assertIsDisplayed()
        // entra con la gráfica a la vista y el formulario plegado en su resumen (armazón común de Gráficos 2D)
        regla.waitUntil(30_000) { existe("grafico_deslizador_a") }
        regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
        regla.onNodeWithTag("formulario_resumen").assertTextContains("onda(x, a)", substring = true)
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("pantalla_variables").assertIsDisplayed()
    }

    @Test
    fun elGestorCreaFuncionesConGraficaYLasInsertaEnLaCalculadora() {
        irAVariables()
        regla.onNodeWithTag("pestana_funciones").performClick()
        regla.onNodeWithTag("sin_funciones").assertIsDisplayed()
        regla.onNodeWithTag("boton_nueva_funcion").performClick()
        regla.onNodeWithTag("campo_funcion_nombre").performTextReplacement("area")
        regla.onNodeWithTag("campo_funcion_parametros").performTextReplacement("r")
        regla.onNodeWithTag("campo_funcion_cuerpo").performTextReplacement("pi*r^2")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("funcion_texto_area") }
        regla.onNodeWithTag("funcion_texto_area", useUnmergedTree = true).assertTextContains("area(r) = pi*r^2", substring = true)
        regla.onNodeWithTag("funcion_grafica_area").assertIsEnabled()
        regla.onNodeWithTag("funcion_editar_area").assertIsEnabled().performClick()
        regla.onNodeWithTag("campo_funcion_cuerpo").performTextReplacement("3*r^2")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { runCatching { regla.onNodeWithTag("funcion_texto_area", useUnmergedTree = true).assertTextContains("3*r^2", substring = true) }.isSuccess }
        regla.onNodeWithTag("funcion_duplicar_area").performClick()
        regla.waitUntil(10_000) { existe("funcion_texto_area_2") }
        regla.onNodeWithTag("funcion_insertar_area").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("area(")
        teclear("2")
        pulsar(")")
        calcularYEsperarSalida("12")
        // y la función aparece en la familia «Mis f/x»
        regla.onNodeWithTag("familia_mis_fx").performClick()
        regla.onNodeWithTag("tecla_0_0").assertTextEquals("area")
    }

    // ---------- Sobrevivir a cerrar la app ----------

    @Test
    fun lasVariablesYFuncionesSobrevivenACerrarYReabrirLaApp() {
        irAVariables()
        regla.onNodeWithTag("boton_nueva_variable").performClick()
        regla.onNodeWithTag("campo_variable_nombre").performTextReplacement("k")
        regla.onNodeWithTag("campo_variable_expresion").performTextReplacement("0.1+0.2")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("variable_texto_k") }
        regla.onNodeWithTag("pestana_funciones").performClick()
        regla.onNodeWithTag("boton_nueva_funcion").performClick()
        regla.onNodeWithTag("campo_funcion_nombre").performTextReplacement("g")
        regla.onNodeWithTag("campo_funcion_cuerpo").performTextReplacement("x*k")
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(10_000) { existe("funcion_texto_g") }
        // «cerrar y abrir»: una sesión nueva que lee de la base de datos (lo guardado es asíncrono: se espera a que esté)
        var reabierta = app.reabrirSesionParaPruebas()
        runBlocking {
            withTimeout(15_000) {
                while (true) {
                    reabierta.esperarCarga()
                    if (reabierta.interprete.valorDe("k") != null) break
                    kotlinx.coroutines.delay(100)
                    reabierta = app.reabrirSesionParaPruebas()
                }
            }
        }
        assertEquals(0.30000000000000004, (reabierta.interprete.valorDe("k") as Valor.Escalar).valor, 0.0)
        assertNotNull(reabierta.interprete.valorDe("g"))
        assertEquals(listOf("g"), reabierta.definiciones.value.funciones.map { it.nombre })
    }

    /** Fase 20C: la lista de funciones tiene un buscador (por nombre o cuerpo). */
    @Test
    fun laListaDeFuncionesTieneBuscador() {
        regla.runOnIdle {
            kotlinx.coroutines.runBlocking {
                app.sesion.definir("area(r) = pi*r^2")
                app.sesion.definir("onda(t) = sin(t)")
            }
        }
        regla.onNodeWithTag("barra_funciones").performClick()
        regla.waitUntil(5_000) { existe("funcion_texto_area") && existe("funcion_texto_onda") }
        regla.onNodeWithTag("funciones_buscar").performTextReplacement("ÁREA")
        regla.waitForIdle()
        assertTrue("al buscar «área» sale area y no onda", existe("funcion_texto_area") && !existe("funcion_texto_onda"))
        regla.onNodeWithTag("funciones_buscar").performTextReplacement("sin")
        regla.waitUntil(5_000) { existe("funcion_texto_onda") && !existe("funcion_texto_area") }
        regla.onNodeWithTag("funciones_buscar").performTextReplacement("zzz")
        regla.onNodeWithTag("funciones_sin_resultados").assertIsDisplayed()
    }
}
