package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.nombreRes
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Fase 21L: el asistente «¿qué método uso?» y el enlace «Ficha del método» en la interfaz real. */
@RunWith(AndroidJUnit4::class)
class AsistenteUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun nombre(m: MetodoId) = regla.activity.getString(m.nombreRes())

    @Test
    fun elAsistenteDeRaicesRecomiendaBrentConCambioDeSignoYSeUsa() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("rz_funcion").performTextReplacement("x^3 - 2x - 5")
        regla.onNodeWithTag("rz_metodo").performScrollTo()
        // con el método automático no se ven a y b: se elige la bisección para escribirlos, y luego se pregunta
        regla.onNodeWithTag("rz_metodo").performClick()
        regla.onNodeWithTag("rz_metodo_${MetodoId.BISECCION.name.lowercase()}").performClick()
        regla.onNodeWithTag("rz_a").performScrollTo().performTextReplacement("2")
        regla.onNodeWithTag("rz_b").performScrollTo().performTextReplacement("3")
        regla.onNodeWithTag("asistente_boton").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("asistente_recomendado") && !existe("asistente_examinando") }
        regla.onNodeWithTag("asistente_recomendado").assertTextContains(nombre(MetodoId.BRENT))
        // la pregunta del cambio de signo viene contestada por el sondeo
        regla.onNodeWithTag("asistente_pregunta_rz_cambio_signo").assertIsDisplayed()
        regla.onNodeWithTag("asistente_usar").performScrollTo().performClick()
        regla.waitUntil(5_000) { !existe("asistente_dialogo") }
        regla.onNodeWithTag("rz_metodo").assertTextContains(nombre(MetodoId.BRENT), substring = true)
    }

    @Test
    fun laFichaDelMetodoSeAbreDesdeElModuloYAtrasVuelveAEl() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales").performScrollTo().performClick()
        regla.onNodeWithTag("enlace_ficha").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("pantalla_docente") }
        // la ficha del método elegido (Gauss–Kronrod adaptativo, el de por omisión), abierta directamente
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("pantalla_docente").fetchSemanticsNodes().isNotEmpty() && !existe("doc_cargando") }
        regla.onNodeWithTag("pantalla_docente").assertIsDisplayed()
        regla.waitUntil(10_000) { existe("doc_ejemplo") || existe("doc_formula") || existe("doc_idea") }
        Espresso.pressBack()
        regla.waitUntil(10_000) { existe("pantalla_integrales") }
        regla.onNodeWithTag("pantalla_integrales").assertIsDisplayed()
    }

    @Test
    fun elAsistenteDeIntegralesNombraTanhSinhComoDeNivelSuperiorConElNivelSimple() {
        kotlinx.coroutines.runBlocking { androidx.test.core.app.ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion.cambiarNivel(es.rafael.calcnumerica.core.common.Nivel.SIMPLE) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_integrales").performScrollTo().performClick()
        regla.onNodeWithTag("ig_funcion").performTextReplacement("1/sqrt(x)")
        regla.onNodeWithTag("ig_a").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("ig_b").performScrollTo().performTextReplacement("1")
        regla.onNodeWithTag("asistente_boton").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("asistente_recomendado") && !existe("asistente_examinando") }
        // con Simple se recomienda uno visible (Gauss–Kronrod adaptativo) y tanh-sinh sale como alternativa de nivel superior
        regla.onNodeWithTag("asistente_recomendado").assertTextContains(regla.activity.getString(MetodoId.INTEG_GK_ADAPTATIVO.nombreRes()))
        regla.onNodeWithTag("asistente_alternativa_${MetodoId.INTEG_TANH_SINH.name.lowercase()}").performScrollTo().assertIsDisplayed()
        org.junit.Assert.assertTrue("se dice de qué nivel es", existe("asistente_nivel_superior"))
        regla.onNodeWithTag("asistente_cerrar").performClick()
    }
}
