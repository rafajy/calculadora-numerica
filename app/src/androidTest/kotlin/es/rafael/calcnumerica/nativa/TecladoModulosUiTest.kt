package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 18B: los campos de los módulos se escriben con el teclado de la app (por omisión). El teclado de Android sigue activado en el emulador
 * ([SesionLimpia] con teclado): así se comprueba de verdad que NO se abre.
 */
@RunWith(AndroidJUnit4::class)
class TecladoModulosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia(conTeclado = true)).around(regla)

    /** Una tecla del teclado de la app (no la de la calculadora): fila y columna de `DisposicionTeclado`. */
    private fun tecla(fila: Int, columna: Int): SemanticsNodeInteraction =
        regla.onNode(hasTestTag("tecla_${fila}_$columna") and hasAnyAncestor(hasTestTag("teclado_app")))

    // las teclas fijas: 7 8 9 ( ) C / 4 5 6 × ÷ ⌫ / 1 2 3 + − Ans / 0 . e , ^ π / ← → ! ⇧ = x
    private fun pulsar(vararg teclas: Pair<Int, Int>) {
        for ((i, j) in teclas) tecla(i, j).performClick()
        regla.waitForIdle()
    }

    private val siete = 2 to 0
    private val abre = 2 to 3
    private val cierra = 2 to 4
    private val limpiar = 2 to 5
    private val borrar = 3 to 5
    private val uno = 4 to 0
    private val dos = 4 to 1
    private val mas = 4 to 3
    private val izquierda = 6 to 0
    private val shift = 6 to 3
    private val equis = 6 to 5

    private fun texto(etiqueta: String): String =
        regla.onNodeWithTag(etiqueta).fetchSemanticsNode().config.getOrElse(SemanticsProperties.EditableText) { androidx.compose.ui.text.AnnotatedString("") }.text

    private fun enfocado(etiqueta: String): Boolean =
        regla.onNodeWithTag(etiqueta).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Focused) { false }

    private fun tecladoAndroidVisible(): Boolean =
        ViewCompat.getRootWindowInsets(regla.activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    private fun hay(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    private fun abrirRaices() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.waitForIdle()
    }

    @Test
    fun enRaicesElCampoSeEscribeConElTecladoDeLaAppEnElCursorYNoSeAbreElDeAndroid() {
        abrirRaices()
        assertFalse("sin campo con el foco no hay teclado", hay("teclado_app"))
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        assertTrue(enfocado("rz_funcion"))
        pulsar(limpiar, equis, mas, uno)
        assertEquals("x+1", texto("rz_funcion"))
        // en el cursor: ← dos veces y se escribe delante del +
        pulsar(izquierda, izquierda, siete)
        assertEquals("x7+1", texto("rz_funcion"))
        pulsar(borrar)
        assertEquals("x+1", texto("rz_funcion"))
        // la ⇧ de la 18A: «(» da «[», y vale una sola pulsación
        pulsar(shift, abre, abre)
        assertEquals("x[(+1", texto("rz_funcion"))
        // una función de la fila científica (Trig: sin)
        pulsar(limpiar, 0 to 0, equis, cierra)
        assertEquals("sin(x)", texto("rz_funcion"))
        // el teclado de Android no se ha abierto, y el campo sigue con el foco
        Thread.sleep(1500)
        regla.waitForIdle()
        assertFalse("se ha abierto el teclado de Android", tecladoAndroidVisible())
        assertTrue(enfocado("rz_funcion"))
    }

    @Test
    fun siguientePasaAlCampoSiguienteYOcultarQuitaElTeclado() {
        abrirRaices()
        regla.onNodeWithTag("rz_a").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        pulsar(limpiar, dos)
        regla.onNodeWithTag("teclado_app_siguiente").performClick()
        regla.waitForIdle()
        assertTrue("«Siguiente» no ha pasado a b", enfocado("rz_b"))
        pulsar(limpiar, siete)
        assertEquals("2", texto("rz_a"))
        assertEquals("7", texto("rz_b"))
        regla.onNodeWithTag("teclado_app_ocultar").performClick()
        regla.waitForIdle()
        assertFalse(hay("teclado_app"))
        assertFalse(enfocado("rz_b"))
        assertFalse(tecladoAndroidVisible())
    }

    @Test
    fun tocarCalcularOcultaElTecladoYArrastrarNo() {
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        // un arrastre (desplazar el formulario) no lo oculta: no es un toque
        regla.onNodeWithTag("rz_ejemplo").performTouchInput { swipe(Offset(centerX, centerY + 20f), Offset(centerX, centerY - 120f), 300) }
        regla.waitForIdle()
        assertTrue("un arrastre ha ocultado el teclado", hay("teclado_app"))
        // tocar en el propio campo (para mover el cursor) tampoco
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitForIdle()
        assertTrue("tocar el campo ha ocultado el teclado", hay("teclado_app"))
        // un toque fuera (el botón Calcular): se oculta y el botón calcula
        regla.onNodeWithTag("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(5_000) { !hay("teclado_app") }
        // el botón ha recibido la pulsación: calcula (o, con el formulario vacío, señala el error de entrada)
        regla.waitUntil(30_000) { hay("tarjeta_resultado_rz") || hay("rz_error_entrada") }
        assertFalse(enfocado("rz_funcion"))
    }

    @Test
    fun conAndroidSeAbreSuTecladoParaEseCampoYConAppSeVuelveAlDeLaApp() {
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        regla.onNodeWithTag("teclado_app_android").performClick()
        regla.waitForIdle()
        assertFalse("con el de Android no se muestran las teclas de la app", hay("teclado_app"))
        assertTrue("falta la barra para volver al de la app", hay("teclado_app_volver"))
        assertTrue(enfocado("rz_funcion"))
        try {
            regla.waitUntil(5_000) { tecladoAndroidVisible() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // se decide abajo
        }
        assumeTrue("el emulador no muestra teclado", tecladoAndroidVisible())
        regla.onNodeWithTag("teclado_app_volver").performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        regla.waitUntil(5_000) { !tecladoAndroidVisible() }
        assertTrue(enfocado("rz_funcion"))
    }

    @Test
    fun conElAjusteAndroidLosCamposUsanElTecladoDeAndroid() {
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        runBlocking { sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = false) } }
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitForIdle()
        Thread.sleep(1000)
        regla.waitForIdle()
        assertFalse(hay("teclado_app"))
        assertFalse(hay("teclado_app_volver"))
        try {
            regla.waitUntil(5_000) { tecladoAndroidVisible() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // se decide abajo
        }
        assumeTrue("el emulador no muestra teclado", tecladoAndroidVisible())
    }

    @Test
    fun laExpresionDeUnaVariableNuevaSeEscribeConElTecladoDeLaApp() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_variables_funciones").performScrollTo().performClick()
        regla.onNodeWithTag("boton_nueva_variable").performClick()
        // el nombre, con el de Android (es texto, no una expresión)
        regla.onNodeWithTag("campo_variable_nombre").performTextInput("k")
        regla.onNodeWithTag("campo_variable_expresion").performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        pulsar(dos, mas, siete)
        assertEquals("2+7", texto("campo_variable_expresion"))
        regla.onNodeWithTag("boton_definicion_guardar").performClick()
        regla.waitUntil(5_000) { !hay("dialogo_variable") }
        regla.waitUntil(5_000) { hay("variable_insertar_k") }
    }

    /** Fase 19B: la flecha Atrás del sistema cierra el teclado de la app (no el módulo); con el teclado ya cerrado, sí sale. */
    @Test
    fun atrasCierraElTecladoYNoElModulo() {
        abrirRaices()
        regla.onNodeWithTag("rz_funcion").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        atras()
        assertFalse("Atrás no ha cerrado el teclado", hay("teclado_app"))
        assertTrue("Atrás ha salido de Raíces", hay("pantalla_raices"))
        assertFalse(enfocado("rz_funcion"))
        atras()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        // en una celda de matriz
        regla.onNodeWithTag("modulo_matrices").performScrollTo().performClick()
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        atras()
        assertFalse(hay("teclado_app"))
        assertTrue(hay("pantalla_matrices"))
        // y en un diálogo con su propio teclado: se cierra el teclado, el diálogo sigue
        atras()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        regla.onNodeWithTag("modulo_variables_funciones").performScrollTo().performClick()
        regla.onNodeWithTag("boton_nueva_variable").performClick()
        regla.onNodeWithTag("campo_variable_expresion").performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        atras()
        assertFalse(hay("teclado_app"))
        assertTrue("Atrás ha cerrado el diálogo", hay("dialogo_variable"))
        atras()
        regla.waitUntil(5_000) { !hay("dialogo_variable") }
    }

    private fun atras() {
        androidx.test.espresso.Espresso.pressBack()
        regla.waitForIdle()
    }

    @Test
    fun unaCeldaDeLaMatrizSeEscribeConElTecladoDeLaApp() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_matrices").performScrollTo().performClick()
        regla.onNodeWithTag("mt_a_celda_0_0").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app") }
        pulsar(limpiar, uno, dos)
        assertEquals("12", texto("mt_a_celda_0_0"))
        // las celdas no son de varias líneas: sin ↵
        assertFalse(hay("teclado_app_salto"))
    }

    @Test
    fun enLasEcuacionesDeLaEdoHaySaltoDeLinea() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo").performScrollTo().performClick()
        regla.onNodeWithTag("ed_ecuaciones").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app_salto") }
        pulsar(limpiar, equis)
        regla.onNodeWithTag("teclado_app_salto").performClick()
        pulsar(uno)
        assertEquals("x\n1", texto("ed_ecuaciones"))
    }

    /** Fase 18C: la tecla ′ de la barra escribe la prima de las derivadas; con ella se escribe y resuelve x'' = −x. */
    @Test
    fun conLaTeclaPrimaSeEscribeUnaEdoDeOrdenDosYSeResuelve() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo").performScrollTo().performClick()
        regla.onNodeWithTag("ed_ecuaciones").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app_prima") }
        val menos = 4 to 4
        val igual = 6 to 4
        pulsar(limpiar, equis)
        regla.onNodeWithTag("teclado_app_prima").performClick()
        regla.onNodeWithTag("teclado_app_prima").performClick()
        pulsar(igual, menos, equis)
        assertEquals("x''=−x", texto("ed_ecuaciones"))
        // en un campo sin derivadas (las condiciones iniciales) no hay tecla ′
        regla.onNodeWithTag("ed_iniciales").performScrollTo().performClick()
        regla.waitForIdle()
        assertTrue(enfocado("ed_iniciales"))
        assertFalse("la tecla ′ sale en un campo sin derivadas", hay("teclado_app_prima"))
        regla.onNodeWithTag("teclado_app_ocultar").performClick()
        regla.waitForIdle()
        // x(0) = 1, x′(0) = 0 hasta t = π
        regla.onNodeWithTag("ed_iniciales").performScrollTo().performTextReplacement("1, 0")
        regla.onNodeWithTag("ed_t0").performScrollTo().performTextReplacement("0")
        regla.onNodeWithTag("ed_t1").performScrollTo().performTextReplacement("pi")
        regla.onNodeWithTag("ed_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { hay("tarjeta_resultado_ed") || hay("ed_error_entrada") }
        assertFalse("error de entrada con x''=−x", hay("ed_error_entrada"))
    }

    /** La tecla ′ también en g(t, y, y′) del disparo de Contorno. */
    @Test
    fun laTeclaPrimaSaleEnGDelDisparoDeContorno() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_contorno").performScrollTo().performClick()
        regla.waitForIdle()
        if (!hay("ct_g")) regla.onNodeWithTag("ct_metodo_bvp_disparo").performScrollTo().performClick()
        regla.onNodeWithTag("ct_g").performScrollTo().performClick()
        regla.waitUntil(5_000) { hay("teclado_app_prima") }
        pulsar(limpiar)
        regla.onNodeWithTag("teclado_app_prima").performClick()
        regla.waitForIdle()
        assertEquals("'", texto("ct_g"))
    }
}
