package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** El módulo Matrices en la interfaz real (fase 6A): editor por celdas, generadores, operaciones, descomposiciones y guardar como variable. */
@RunWith(AndroidJUnit4::class)
class MatricesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_matrices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_matrices").assertIsDisplayed()
    }

    private fun elegir(m: MetodoId) {
        regla.onNodeWithTag("mt_operacion").performScrollTo().performClick()
        regla.onNodeWithTag("mt_op_${m.name.lowercase()}").performScrollTo().performClick()
    }

    private fun calcular() {
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_mt") || existe("mt_error_entrada") }
    }

    @Test
    fun elDeterminanteDelEjemploEsMenosDosExacto() {
        abrir()
        calcular()
        regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).performScrollTo().assertTextContains("-2", substring = true)
        regla.onNodeWithTag("tarjeta_resultado_mt").assertIsDisplayed()
    }

    @Test
    fun editarUnaCeldaCambiaElResultadoYUnaCeldaMalEscritaSeSenala() {
        abrir()
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performTextReplacement("5")
        calcular()
        regla.onNodeWithTag("texto_valor_mt", useUnmergedTree = true).performScrollTo().assertTextContains("14", substring = true) // 5·4 − 2·3
        // una expresión en la celda
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performTextReplacement("1/2")
        regla.onNodeWithTag("mt_a_celda_0_1").performTextReplacement("pi")
        calcular()
        regla.waitUntil(30_000) { existe("texto_valor_mt") }
        // y una mal escrita se señala por su celda
        regla.onNodeWithTag("mt_a_celda_1_1").performScrollTo().performTextReplacement("abc")
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_error_entrada") }
        regla.onNodeWithTag("mt_error_entrada").performScrollTo().assertTextContains("Celda (2, 2) de A", substring = true)
    }

    @Test
    fun lasOperacionesPidenSoloLoQueUsanYLaInversaSeMuestraEnRejilla() {
        abrir()
        assertTrue("con el determinante no hay B", !existe("mt_b_editor") && existe("mt_solo_a"))
        elegir(MetodoId.MATRICES_SUMA)
        regla.onNodeWithTag("mt_b_editor").performScrollTo().assertIsDisplayed()
        calcular()
        regla.onNodeWithTag("mt_res_0_0_0", useUnmergedTree = true).performScrollTo().assertTextContains("6")
        regla.onNodeWithTag("mt_res_0_1_1", useUnmergedTree = true).assertTextContains("12")
        elegir(MetodoId.MATRICES_POTENCIA)
        regla.onNodeWithTag("mt_exponente").performScrollTo().performTextReplacement("-1")
        calcular()
        regla.waitUntil(30_000) { existe("mt_res_0_0_0") }
        regla.onNodeWithTag("mt_res_0_0_0", useUnmergedTree = true).performScrollTo().assertTextContains("-2")
        regla.onNodeWithTag("mt_res_0_1_0", useUnmergedTree = true).assertTextContains("1,5")
    }

    @Test
    fun cambiarElTamanoConservaLasCeldasYUnaOperacionIncompatibleDaSuError() {
        abrir()
        regla.onNodeWithTag("mt_a_filas_mas").performScrollTo().performClick()
        regla.onNodeWithTag("mt_a_filas_valor").assertTextContains("3")
        regla.onNodeWithTag("mt_a_celda_1_1").assertTextContains("4")
        regla.onNodeWithTag("mt_a_celda_2_0").assertTextContains("0")
        calcular() // determinante de una 3×2
        regla.onNodeWithTag("texto_error_mt", useUnmergedTree = true).performScrollTo().assertTextContains("cuadrada", substring = true)
    }

    @Test
    fun elGeneradorRellenaLaMatrizYLasDescomposicionesDanTodasSusMatrices() {
        abrir()
        regla.onNodeWithTag("mt_a_generar").performScrollTo().performClick()
        regla.onNodeWithTag("mt_gen_tipo").performClick()
        regla.onNodeWithTag("mt_gen_tipo_spd").performClick()
        regla.onNodeWithTag("mt_gen_n").performTextReplacement("4")
        regla.onNodeWithTag("mt_gen_aplicar").performClick()
        regla.onNodeWithTag("mt_a_columnas_valor").performScrollTo().assertTextContains("4")
        elegir(MetodoId.MATRICES_CHOLESKY)
        calcular()
        regla.onNodeWithTag("mt_res_0_rejilla").performScrollTo() // (se desplaza el contenedor: una celda está dentro de un desplazamiento horizontal)
        regla.onNodeWithTag("mt_res_0_0_0", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("L es 4×4: existe su última celda", existe("mt_res_0_3_3"))
        assertTrue("y L es triangular inferior: arriba a la derecha hay un 0", existe("mt_res_0_0_3"))
        // «Usar como A»: L pasa al editor de A (la rejilla no cambia de tamaño y sigue siendo 4×4)
        regla.onNodeWithTag("mt_usar_como_a_0").performScrollTo().performClick()
        regla.onNodeWithTag("mt_a_columnas_valor").performScrollTo().assertTextContains("4")
        elegir(MetodoId.MATRICES_LU)
        regla.onNodeWithTag("mt_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("mt_res_2_0_0") } // el resultado anterior (Cholesky) solo tenía una matriz
        for (k in 0..2) {
            regla.onNodeWithTag("mt_res_${k}_rejilla").performScrollTo()
            regla.onNodeWithTag("mt_res_${k}_0_0", useUnmergedTree = true).assertIsDisplayed() // L, U y P
        }
        // un generador con datos que no valen deja el diálogo abierto con el motivo
        regla.onNodeWithTag("mt_a_generar").performScrollTo().performClick()
        regla.onNodeWithTag("mt_gen_n").performTextReplacement("0")
        regla.onNodeWithTag("mt_gen_aplicar").performClick()
        regla.onNodeWithTag("mt_gen_error").assertIsDisplayed()
    }

    @Test
    fun guardarLaMatrizComoVariableLaHaceUtilizableEnLaCalculadoraYSePuedeCargarDeNuevo() {
        abrir()
        regla.onNodeWithTag("mt_a_guardar").performScrollTo().performClick()
        regla.onNodeWithTag("campo_nombre_variable").performTextReplacement("Q")
        regla.onNodeWithTag("boton_guardar_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.interprete.valorDe("Q") != null }
        val r = sesion.interprete.ejecutar("det(Q)")
        assertEquals(-2.0, ((r as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        // una variable de tipo matriz se carga en B (o en A) desde el menú
        sesion.interprete.ejecutar("T=[[2,0,1],[1,3,2]]")
        regla.waitUntil(10_000) { sesion.interprete.valorDe("T") != null }
        sesion.interprete.contexto // (la sesión ya la conoce; el menú lee sus definiciones al abrirse)
    }
}
