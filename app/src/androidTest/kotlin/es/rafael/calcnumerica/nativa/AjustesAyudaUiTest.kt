package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.ui.EscalaUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Ajustes y Ayuda en la app real (PLAN 15A): desde el menú ⋮ de la calculadora y desde el catálogo. */
@RunWith(AndroidJUnit4::class)
class AjustesAyudaUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()
    private val sesion get() = app.sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun menu(item: String) {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag(item).performClick()
    }

    @Test
    fun losAjustesSeCambianSeGuardanYSeRestablecen() {
        menu("menu_ajustes")
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
        regla.onNodeWithTag("aj_tema_oscuro").performScrollTo().performClick()
        regla.onNodeWithTag("aj_tiempo_120").performScrollTo().performClick()
        regla.onNodeWithTag("aj_evaluaciones_100000000").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.evaluacionesMaximas == 100_000_000L && sesion.ajustes.value.tema == Tema.OSCURO }
        assertEquals(Tema.OSCURO, sesion.ajustes.value.tema)
        assertEquals(120_000L, sesion.limites.maxTiempoMs)
        // el nivel del proyecto también se cambia aquí
        regla.onNodeWithTag("nivel_intermedio").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.proyectoActivo.value.nivel == Nivel.INTERMEDIO }
        // se guardan: al «reabrir la app» siguen ahí
        val reabierta = app.reabrirSesionParaPruebas()
        regla.waitUntil(5_000) { reabierta.ajustes.value.tema == Tema.OSCURO }
        assertEquals(100_000_000L, reabierta.ajustes.value.evaluacionesMaximas)
        assertEquals(Nivel.INTERMEDIO, reabierta.proyectoActivo.value.nivel)
    }

    @Test
    fun restablecerVuelveALoDeSiempreSinTocarElTeclado() {
        menu("menu_ajustes")
        regla.onNodeWithTag("aj_tema_claro").performScrollTo().performClick()
        regla.onNodeWithTag("aj_tiempo_10").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.tiempoMaximoS == 10 }
        regla.onNodeWithTag("aj_restablecer").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value == AjustesApp() }
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_modulos").assertIsDisplayed()
    }

    @Test
    fun laEscalaAgrandaLaInterfazYElTecladoSigueCabiendo() {
        val antes = regla.onNodeWithTag("boton_calcular_abajo").fetchSemanticsNode().size
        menu("menu_ajustes")
        regla.onNodeWithTag("aj_escala_115").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.escala == 1.15f }
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("tecla_6_0").assertIsDisplayed()
        val despues = regla.onNodeWithTag("boton_calcular_abajo").fetchSemanticsNode().size
        val factor = despues.height.toFloat() / antes.height
        val vista = regla.activity.window.decorView
        val d = regla.activity.resources.displayMetrics.density
        val esperado = EscalaUi.efectiva(1.15f, vista.width / d, vista.height / d)
        assertTrue("el botón «= Calcular» (44 dp) debería crecer ≈ $esperado veces y crece $factor", kotlin.math.abs(factor - esperado) < 0.05f)
        // con la mayor escala el teclado sigue entero: las 42 teclas se ven
        menu("menu_ajustes")
        regla.onNodeWithTag("aj_escala_130").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.escala == 1.3f }
        regla.onNodeWithTag("boton_volver").performClick()
        for (i in 0 until 7) for (j in 0 until 6) regla.onNodeWithTag("tecla_${i}_$j").assertIsDisplayed()
        regla.onNodeWithTag("boton_calcular_abajo").assertIsDisplayed()
    }

    @Test
    fun probarUnEjemploDeLaAyudaLoEscribeEnLaCalculadora() {
        menu("menu_ayuda")
        regla.onNodeWithTag("pantalla_ayuda").assertIsDisplayed()
        regla.onNodeWithTag("ay_seccion_operadores").performScrollTo().performClick()
        regla.onNodeWithTag("ay_ejemplo_operadores_0_resultado").performScrollTo().assertTextEquals("= 512")
        regla.onNodeWithTag("ay_ejemplo_operadores_0_probar").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("2^3^2")
        regla.onNodeWithTag("boton_calcular_abajo").performClick()
        regla.waitUntil(5_000) { existe("salida_simple") }
        regla.onNodeWithTag("salida_simple").assertTextContains("512", substring = true)
    }

    @Test
    fun desdeElCatalogoLaAyudaAbreLosModulos() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("boton_ayuda").performClick()
        regla.onNodeWithTag("ay_seccion_modulos").performScrollTo().performClick()
        regla.onNodeWithTag("ay_abrir_derivadas").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_derivadas").assertIsDisplayed()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_ajustes").performClick()
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
    }

    /** Fase 20B: un módulo desactivado en Ajustes no sale en el catálogo ni en Buscar; la lista compacta y el buscador del catálogo. */
    @Test
    fun losModulosSeDesactivanLaListaSeCompactaYSeBuscan() {
        menu("menu_ajustes")
        regla.onNodeWithTag("aj_modulos_abrir").performScrollTo().performClick()
        assertTrue("la calculadora no se puede desactivar", !existe("aj_modulo_calculadora"))
        regla.onNodeWithTag("aj_modulo_raices").performScrollTo().performClick()
        regla.waitUntil(5_000) { "RAICES" in sesion.ajustes.value.modulosOcultos }
        regla.onNodeWithTag("aj_lista_compacta").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.catalogoCompacto }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("pantalla_catalogo").assertIsDisplayed()
        assertTrue("Raíces desactivado sigue en el catálogo", !existe("modulo_raices"))
        regla.onNodeWithTag("modulo_derivadas").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("cat_ocultos").performScrollTo().assertIsDisplayed()
        // el buscador del catálogo
        regla.onNodeWithTag("cat_buscar").performClick()
        regla.onNodeWithTag("cat_buscar").performTextReplacement("integrales")
        regla.waitForIdle()
        regla.onNodeWithTag("modulo_integrales").assertIsDisplayed()
        assertTrue(!existe("modulo_derivadas"))
        regla.onNodeWithTag("cat_buscar").performTextReplacement("zzzz")
        regla.onNodeWithTag("cat_sin_resultados").assertIsDisplayed()
        // en Buscar tampoco sale el módulo desactivado
        regla.onNodeWithTag("barra_buscar").performClick()
        regla.onNodeWithTag("bus_campo").performTextReplacement("raices de ecuaciones")
        regla.waitForIdle()
        assertTrue("Buscar ofrece un módulo desactivado", regla.onAllNodes(androidx.compose.ui.test.hasText("Raíces de ecuaciones")).fetchSemanticsNodes().none { n ->
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("bus_resultado_") == true
        })
        // y al reactivarlo vuelve
        regla.runOnIdle { kotlinx.coroutines.runBlocking { sesion.cambiarAjustes { it.copy(modulosOcultos = emptySet()) } } }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("cat_buscar").performTextReplacement("")
        regla.onNodeWithTag("modulo_raices").performScrollTo().assertIsDisplayed()
    }
}
