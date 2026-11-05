package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** SPEC §3: «Guardar en variable» en CUALQUIER resultado de CUALQUIER módulo (escalares, vectores, matrices, tablas). */
@RunWith(AndroidJUnit4::class)
class ResultadoCardGuardarTest {
    @get:Rule
    val regla = createComposeRule()

    private fun resultado(v: Valor) = Resultado.exito(v, CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION, evaluaciones = 1)

    private fun probar(valor: Valor) {
        val guardados = ArrayList<Pair<String, Valor>>()
        regla.setContent {
            CalculadoraTheme {
                ResultadoCard(
                    resultado(valor),
                    duracionMs = null,
                    sufijo = "_t",
                    guardar = AccionGuardar({ "r" }) { nombre, v, alTerminar ->
                        guardados.add(nombre to v)
                        alTerminar(if (nombre == "malo") ErrorNumerico.ExpresionInvalida(0, "nombre no válido") else null)
                    },
                )
            }
        }
        regla.onNodeWithTag("boton_guardar_t_0").assertIsDisplayed().performClick()
        regla.onNodeWithTag("campo_nombre_variable").assertIsDisplayed()
        // un nombre rechazado deja el diálogo abierto con el motivo
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("malo")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.onNodeWithTag("texto_error_guardar").assertIsDisplayed()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("res")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitForIdle()
        assertEquals(listOf("malo" to valor, "res" to valor), guardados)
        assertTrue("el diálogo se cierra al guardar", regla.onAllNodesWithTagCount("dialogo_guardar") == 0)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(etiqueta: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(etiqueta)).fetchSemanticsNodes().size

    @Test
    fun guardaUnEscalar() = probar(Valor.Escalar(0.1 + 0.2))

    @Test
    fun guardaUnVector() = probar(Valor.Vector(doubleArrayOf(1.0, 2.5, -3.0)))

    @Test
    fun guardaUnaMatriz() = probar(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0)))

    @Test
    fun guardaUnaTabla() = probar(Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.5, 1.6487212707001282))))

    @Test
    fun sinAccionNoHayBotonYUnFalloNuncaSePresentaComoResultadoGuardable() {
        regla.setContent {
            CalculadoraTheme {
                ResultadoCard(Resultado.fallo(ErrorNumerico.LimiteTiempo(100L)), duracionMs = null, sufijo = "_f", guardar = AccionGuardar({ "r" }) { _, _, _ -> })
            }
        }
        assertEquals(0, regla.onAllNodesWithTagCount("boton_guardar_f_0"))
    }
}
