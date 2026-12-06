package es.rafael.calcnumerica.nativa

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.dominio.Recorrido
import es.rafael.calcnumerica.nativa.ui.conversor.EjemploConversor
import es.rafael.calcnumerica.nativa.ui.graficos.EjemploGrafico
import es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Lo hallado en el móvil tras los lotes 5 y 6 de las propuestas de A, en la app real. */
@RunWith(AndroidJUnit4::class)
class MejorasTrasLotes56UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun texto(etiqueta: String) = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    /** «Paso k de n» del globo, como (k, n). */
    private fun numeroDePaso(): Pair<Int, Int> = Regex("(\\d+) de (\\d+)").find(texto("recorrido_paso"))!!.destructured.let { (k, n) -> k.toInt() to n.toInt() }

    /**
     * El recorrido: cada toque en «Siguiente» pasa al paso siguiente (nunca repite el que se ve), también si a mitad del recorrido aparece un
     * elemento señalado que va antes (antes, el paso se guardaba como posición en una lista que entonces crecía y el toque volvía a caer en él).
     */
    @Test
    fun cadaToqueEnSiguienteCambiaDePasoAunqueAparezcanElementos() {
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.waitForIdle()
        assertFalse("en Inicio no está el editor", existe("editor_propio"))
        regla.runOnIdle { app.recorrido.empezar() }
        regla.waitUntil(5_000) { existe("recorrido_globo") }
        val falso = Any()
        var vueltas = 0
        var anterior = texto("recorrido_titulo")
        while (existe("recorrido") && vueltas++ < 20) {
            val (k, _) = numeroDePaso()
            val visto = regla.runOnIdle { Recorrido.visible(app.recorrido.paso, app.recorrido.objetivos.keys) }
            // en «Módulos» aparece el editor (va antes en el orden): el toque debe ir al paso posterior a «Módulos», no volver atrás ni repetir
            var esperado: Recorrido.Paso? = null
            if (visto == Recorrido.Paso.MODULOS) regla.runOnIdle {
                app.recorrido.apuntar("editor_propio", falso, Rect(0f, 300f, 400f, 400f))
                esperado = Recorrido.siguiente(visto, app.recorrido.objetivos.keys)
            }
            regla.onNodeWithTag("recorrido_siguiente").performClick()
            regla.waitForIdle()
            if (!existe("recorrido")) break
            val ahora = texto("recorrido_titulo")
            assertTrue("«Siguiente» repitió «$anterior»", ahora != anterior)
            val (k2, _) = numeroDePaso()
            assertTrue("el número de paso no avanzó (de $k a $k2)", k2 > k || visto == Recorrido.Paso.MODULOS)
            if (esperado != null) assertEquals("tras «Módulos», el paso siguiente", esperado, regla.runOnIdle { Recorrido.visible(app.recorrido.paso, app.recorrido.objetivos.keys) })
            anterior = ahora
        }
        regla.runOnIdle { app.recorrido.olvidar("editor_propio", falso) }
        assertFalse("el recorrido terminó", existe("recorrido"))
        assertTrue("pasó por varios pasos", vueltas >= 5)
    }

    private fun abrirGraficos(nivel: Nivel) {
        runBlocking { app.sesion.cambiarNivel(nivel) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_graficos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_graficos").assertIsDisplayed()
    }

    /**
     * Gráficos 2D con el armazón de los demás módulos: los ejemplos en su línea «Ejemplos para probar» (uno o más por modo), «Graficar» grande
     * y, al dibujar, el formulario plegado en su resumen con el lienzo a la vista.
     */
    @Test
    fun graficos2DTieneElEstiloComunYSusEjemplos() {
        abrirGraficos(Nivel.AVANZADO)
        assertTrue("falta la línea de ejemplos", existe("seccion_ejemplos"))
        assertFalse("ya no hay botón «Ejemplo» propio", existe("grafico_ejemplo"))
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        for (ej in EjemploGrafico.entries) assertTrue("falta el ejemplo $ej", existe(ej.etiqueta))
        regla.onNodeWithTag(EjemploGrafico.ROSA.etiqueta).performScrollTo().performClick()
        regla.enFormulario("grafico_modo_POLARES").assertIsSelected()
        regla.enFormulario("grafico_curva_0").assertTextContains("cos(4*t)", substring = true)
        regla.enFormulario("grafico_graficar").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("formulario_resumen") }
        regla.onNodeWithTag("formulario_resumen").assertTextContains(app.getString(ModoGrafico.POLARES.nombre), substring = true)
        regla.onNodeWithTag("grafico_lienzo").assertIsDisplayed()
        regla.onNodeWithTag("grafico_zoom_mas").assertIsDisplayed()
    }

    /** En el nivel Simple (solo cartesianas) se ofrecen solo los ejemplos de cartesianas, y son al menos tres. */
    @Test
    fun enNivelSimpleSoloLosEjemplosDeCartesianas() {
        abrirGraficos(Nivel.SIMPLE)
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        val cartesianas = EjemploGrafico.entries.filter { it.modo == ModoGrafico.CARTESIANAS }
        assertTrue(cartesianas.size >= 3)
        for (ej in EjemploGrafico.entries) assertEquals("$ej", ej.modo == ModoGrafico.CARTESIANAS, existe(ej.etiqueta))
    }

    /**
     * Tras calcular, al tocar un ejemplo de la línea de abajo (después del resultado), la pantalla vuelve arriba, al resumen con los datos del
     * ejemplo y «Cambiar los datos». Por omisión el ejemplo solo rellena: el resultado anterior, que ya no es de esos datos, deja de verse y
     * «Graficar» queda a mano debajo del resumen; al pulsarlo, el resultado nuevo con el resumen arriba.
     */
    @Test
    fun unEjemploTocadoTrasCalcularLlevaArribaAlResumenConCambiarLosDatos() {
        abrirGraficos(Nivel.AVANZADO)
        regla.tocarEjemplo(EjemploGrafico.ROSA.etiqueta)
        regla.enFormulario("grafico_graficar").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("formulario_resumen") }
        // la línea de ejemplos va después del resultado, abajo del todo
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag(EjemploGrafico.CUBICA.etiqueta).performScrollTo().performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("formulario_resumen").assertIsDisplayed().assertTextContains("x^3", substring = true)
        regla.onNodeWithTag("formulario_editar").assertIsDisplayed()
        assertFalse("el resultado de la rosa ya no se ve", existe("grafico_lienzo"))
        regla.onNodeWithTag("grafico_graficar").assertIsDisplayed().performClick()
        regla.waitUntil(30_000) { existe("grafico_lienzo") }
        regla.onNodeWithTag("formulario_resumen").assertIsDisplayed().assertTextContains("x^3", substring = true)
        // «Cambiar los datos» abre el formulario con los del ejemplo
        regla.onNodeWithTag("formulario_editar").performClick()
        regla.onNodeWithTag("grafico_curva_0").assertTextContains("x^3", substring = true)
    }

    /**
     * Lo mismo con «Rellena y calcula» y un módulo que, al tocar un ejemplo, borra el resultado anterior (el Conversor): arriba queda el resumen del
     * ejemplo con su resultado ya calculado debajo.
     */
    @Test
    fun conRellenaYCalculaElEjemploDeAbajoQuedaArribaConSuResultado() {
        runBlocking { app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true) } }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_conversor").performScrollTo().performClick()
        regla.tocarEjemplo(EjemploConversor.HERVIR.etiqueta)
        regla.waitUntil(10_000) { existe("formulario_resumen") }
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.onNodeWithTag(EjemploConversor.MILLA.etiqueta).performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("cv_resultado") && texto("cv_resultado").contains("km") }
        regla.onNodeWithTag("formulario_resumen").assertIsDisplayed().assertTextContains("1 mi → km", substring = true)
        regla.onNodeWithTag("formulario_editar").assertIsDisplayed()
        regla.onNodeWithTag("cv_resultado").assertTextContains("1,609344 km", substring = true)
    }

    /** Contorno con el ejemplo Robin calculado (formulario plegado) y, después, el ejemplo «Neumann incompatible» tocado en la línea de abajo. */
    private fun robinYLuegoIncompatible() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_contorno").performScrollTo().performClick()
        regla.tocarEjemplo("ct_ej_robin")
        regla.enFormulario("ct_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("formulario_resumen") && existe("texto_valor_ct") }
        regla.tocarEjemplo("ct_ej_incompatible")
        regla.waitForIdle()
    }

    /**
     * Hallado en la batería completa (2026-12-06): con un resultado a la vista, un ejemplo tocado abajo cuyo cálculo FALLA no enseñaba nunca el
     * error. Un fallo no cambia la clave del resultado (solo los éxitos pliegan), así que el «ejemplo aún sin calcular» seguía puesto y la zona del
     * resultado, oculta. Al calcular, el error se ve.
     */
    @Test
    fun unEjemploTocadoTrasCalcularQueFallaEnsenaSuError() {
        robinYLuegoIncompatible()
        regla.enFormulario("ct_calcular").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("texto_error_ct") }
        regla.onNodeWithTag("texto_error_ct", useUnmergedTree = true).performScrollTo().assertIsDisplayed().assertTextContains("incompatible", substring = true)
    }

    /** El Conversor con el armazón común: sus ejemplos en la línea de ejemplos, «Convertir» grande y el formulario plegado con el resultado. */
    @Test
    fun elConversorTieneElEstiloComunYSusEjemplos() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_conversor").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_conversor").assertIsDisplayed()
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        for (ej in EjemploConversor.entries) assertTrue("falta el ejemplo $ej", existe(ej.etiqueta))
        regla.onNodeWithTag(EjemploConversor.HERVIR.etiqueta).performScrollTo().performClick()
        regla.enFormulario("cv_convertir").performScrollTo().performClick()
        regla.waitUntil(10_000) { existe("formulario_resumen") }
        regla.onNodeWithTag("formulario_resumen").assertTextContains("100 °C → °F", substring = true)
        regla.onNodeWithTag("cv_resultado").assertTextContains("= 212 °F", substring = true)
    }
}
