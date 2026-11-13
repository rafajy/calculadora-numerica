package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.componentes.ETIQUETA_OPCIONES
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Formularios más amables (fase 16D): Problema → Método → Opciones (plegadas), «Calcular» siempre a mano en la cabecera, la pantalla baja sola
 * hasta el resultado, los campos sin uso en una línea compacta, y en Integrales 1D la regla simple separada de la compuesta.
 */
@RunWith(AndroidJUnit4::class)
class FormulariosAmablesTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    @Test
    fun raicesSeOrdenaEnProblemaMetodoYOpcionesPlegadas() {
        abrir("modulo_raices", "pantalla_raices")
        val problema = regla.onNodeWithTag("parte_problema").performScrollTo().getBoundsInRoot().top
        val funcion = regla.onNodeWithTag("rz_funcion").performScrollTo().getBoundsInRoot().top
        val metodo = regla.onNodeWithTag("parte_metodo").performScrollTo().getBoundsInRoot().top
        val selector = regla.onNodeWithTag("rz_metodo").performScrollTo().getBoundsInRoot().top
        val opciones = regla.onNodeWithTag(ETIQUETA_OPCIONES).performScrollTo().getBoundsInRoot().top
        assertTrue("orden Problema < función < Método < selector", problema < funcion && funcion < metodo && metodo < selector)
        assertTrue("las opciones van después del método", selector < opciones)
        // plegadas: no se ven las tolerancias, pero el resumen dice cuáles son
        assertFalse(existe("rz_tol_abs"))
        regla.onNodeWithTag("opciones_resumen", useUnmergedTree = true).assertTextContains("Tolerancia absoluta", substring = true)
        regla.onNodeWithTag(ETIQUETA_OPCIONES).performClick()
        regla.onNodeWithTag("rz_tol_abs").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_max_iter").performScrollTo().assertIsDisplayed()
        assertFalse("abiertas ya no repiten el resumen", existe("opciones_resumen"))
    }

    @Test
    fun unErrorEnUnaOpcionPlegadaLaDespliegaParaVerlo() {
        abrir("modulo_raices", "pantalla_raices")
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        regla.opcion("rz_tol_rel").performTextReplacement("abc")
        regla.onNodeWithTag(ETIQUETA_OPCIONES).performScrollTo().performClick() // se pliega
        assertFalse(existe("rz_tol_rel"))
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(10_000) { existe("rz_error_entrada") }
        regla.onNodeWithTag("rz_tol_rel").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("rz_error_entrada").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun calcularDesdeLaCabeceraBajaSoloHastaElResultado() {
        abrir("modulo_raices", "pantalla_raices")
        regla.onNodeWithTag("rz_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag(ETIQUETA_OPCIONES).performScrollTo().performClick() // con las opciones abiertas el resultado queda aún más abajo
        regla.onNodeWithTag("parte_problema").performScrollTo() // arriba del todo
        regla.onNodeWithTag("cabecera_calcular").assertIsDisplayed().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.waitForIdle()
        // sin desplazar a mano: el estado y el valor ya están en pantalla
        regla.onNodeWithTag("estado_resultado_rz").assertIsDisplayed()
        regla.onNodeWithTag("texto_valor_rz").assertIsDisplayed().assertTextContains("2,0945514815", substring = true)
    }

    @Test
    fun unCampoQueElMetodoNoUsaEsUnaLineaCompactaConSuMotivo() {
        abrir("modulo_raices", "pantalla_raices")
        regla.onNodeWithTag("rz_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("rz_metodo_${MetodoId.BISECCION.name.lowercase()}").performClick()
        val x0 = regla.onNodeWithTag("rz_x0").performScrollTo()
        x0.assertIsNotEnabled().assert(hasSetTextAction().not())
        val alto = x0.getBoundsInRoot().let { it.bottom - it.top }
        assertTrue("una línea de texto, no un cuadro de 56 dp ($alto)", alto < 32.dp)
        regla.onNodeWithTag("rz_x0_motivo").assertIsDisplayed()
        regla.onNodeWithTag("rz_a").performScrollTo().assertIsEnabled().assert(hasSetTextAction())
    }

    @Test
    fun integralesSeparaLaReglaSimpleDeLaCompuesta() {
        abrir("modulo_integrales", "pantalla_integrales")
        // el menú agrupa los métodos
        regla.onNodeWithTag("ig_metodo").performScrollTo().performClick()
        for (g in listOf("reglas", "adaptativos", "especiales")) assertTrue(g, existe("ig_grupo_$g"))
        regla.onNodeWithTag("ig_metodo_${MetodoId.INTEG_TRAPECIO.name.lowercase()}").performScrollTo().performClick()
        regla.onNodeWithTag("ig_funcion").performTextReplacement("x^2")
        regla.onNodeWithTag("ig_a").performTextReplacement("0")
        regla.onNodeWithTag("ig_b").performTextReplacement("2")
        // compuesta: n sí
        regla.onNodeWithTag("ig_regla_compuesta").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("ig_n").performScrollTo().assertIsEnabled()
        // simple: n no, y el trapecio de un panel da (2 − 0)·(0 + 4)/2 = 4
        regla.onNodeWithTag("ig_regla_simple").performScrollTo().performClick()
        regla.onNodeWithTag("ig_n").performScrollTo().assertIsNotEnabled()
        regla.onNodeWithTag("ig_n_motivo").assertTextContains("simple", substring = true)
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ig") }
        regla.onNodeWithTag("texto_valor_ig").performScrollTo().assertTextEquals("4")
        // un método que no es una regla no ofrece la elección
        regla.onNodeWithTag("ig_metodo").performScrollTo().performClick()
        regla.onNodeWithTag("ig_metodo_${MetodoId.INTEG_ROMBERG.name.lowercase()}").performScrollTo().performClick()
        assertFalse(existe("ig_regla_simple"))
    }

    /**
     * En grados, sin(x) toma x en grados en todos los módulos: lim sin(x)/x en 0 daba π/180 sin que se viera por qué (hallado en el móvil tras la 17D).
     * La cabecera lo avisa y ofrece pasar a radianes; con radianes, el límite es 1.
     */
    @Test
    fun enGradosLaCabeceraLoAvisaYPasaARadianes() {
        val sesion = androidx.test.core.app.ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        kotlinx.coroutines.runBlocking { sesion.cambiarModoAngulo(es.rafael.calcnumerica.core.expr.ModoAngulo.GRADOS) }
        abrir("modulo_series", "pantalla_series")
        regla.onNodeWithTag("aviso_grados").assertIsDisplayed()
        regla.onNodeWithTag("aviso_grados_radianes").performClick()
        regla.waitUntil(5_000) { !existe("aviso_grados") }
        assertTrue(sesion.proyectoActivo.value.modoAngulo == es.rafael.calcnumerica.core.expr.ModoAngulo.RADIANES)
        regla.onNodeWithTag("sr_op_limite").performScrollTo().performClick()
        regla.onNodeWithTag("sr_ejemplo").performScrollTo().performClick()
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_sr") }
        regla.onNodeWithTag("texto_valor_sr").performScrollTo().assertTextEquals("límite\n1")
        // donde no hay ángulos (Estadística) no se avisa
        kotlinx.coroutines.runBlocking { sesion.cambiarModoAngulo(es.rafael.calcnumerica.core.expr.ModoAngulo.GRADOS) }
        abrir("modulo_estadistica", "pantalla_estadistica")
        assertFalse(existe("aviso_grados"))
    }
}
