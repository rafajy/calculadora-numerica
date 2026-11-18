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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Todo desde el teclado propio (fase 16B): letras con mayúsculas, «Todas f(x)», «Matrices» y «Mis variables», sin el teclado de Android. */
@RunWith(AndroidJUnit4::class)
class TecladoPropioUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Pulsa la tecla que muestra [etiqueta] en la familia actual. */
    private fun tecla(familia: FamiliaTeclas, etiqueta: String, mayusculas: Boolean = false) {
        val filas = DisposicionTeclado.filas(familia, mayusculas = mayusculas)
        val i = filas.indexOfFirst { f -> f.any { it.etiqueta == etiqueta } }
        val j = filas[i].indexOfFirst { it.etiqueta == etiqueta }
        regla.onNodeWithTag("tecla_${i}_$j").performClick()
    }

    @Test
    fun conLasLetrasSeDefineUnaVariableYSaleEnMisVariables() {
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "precio") tecla(FamiliaTeclas.ABC, c.toString())
        tecla(FamiliaTeclas.ABC, "_")
        tecla(FamiliaTeclas.ABC, "⇪")
        tecla(FamiliaTeclas.ABC, "A", mayusculas = true)
        tecla(FamiliaTeclas.ABC, "=")
        regla.onNodeWithTag("familia_trig").performClick()
        tecla(FamiliaTeclas.TRIG, "4")
        regla.onNodeWithTag("editor_texto").assertTextEquals("precio_A=4")
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) { sesion.definiciones.value.variables.any { it.nombre == "precio_A" } }
        // «Mis var» la ofrece como tecla
        regla.onNodeWithTag("familia_mis_var").performClick()
        regla.onNodeWithTag("tecla_0_0").performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("precio_A")
    }

    /**
     * Fase 18D (`correcciones.txt`): una función de dos variables, con espacios y operadores, se escribe y se calcula solo con el teclado ABC,
     * sin volver al de la calculadora; también una matriz.
     */
    @Test
    fun conElTecladoABCSeEscribeUnaFuncionYUnaMatrizSinCambiarDeTeclado() {
        regla.onNodeWithTag("familia_abc").performClick()
        fun escribir(texto: String) {
            for (c in texto) tecla(FamiliaTeclas.ABC, c.toString())
        }
        escribir("f(x, y)=sin(x)÷(1+x^2 exp(−x))")
        regla.onNodeWithTag("editor_texto").assertTextEquals("f(x, y)=sin(x)÷(1+x^2 exp(−x))")
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) { sesion.definiciones.value.funciones.any { it.nombre == "f" } }
        // sigue en ABC: C borra y se calcula f(1, 2)
        regla.onNodeWithTag("familia_abc").assertIsDisplayed()
        tecla(FamiliaTeclas.ABC, "C")
        escribir("f(1, 2)")
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) {
            regla.onAllNodesWithTag("salida_simple").fetchSemanticsNodes().any { n ->
                n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.any { "0,61" in it.text }
            }
        }
        tecla(FamiliaTeclas.ABC, "C")
        escribir("[[1,2],[2,3]]")
        regla.onNodeWithTag("editor_texto").assertTextEquals("[[1,2],[2,3]]")
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) { regla.onAllNodesWithTag("texto_error_expr").fetchSemanticsNodes().isEmpty() && regla.onAllNodesWithTag("editor_texto").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("la matriz no da error", regla.onAllNodesWithTag("texto_error_expr").fetchSemanticsNodes().isEmpty())
    }

    /**
     * Fase 19A: `integral` se elige en «Todas f(x)» → «Métodos numéricos», el resto se escribe con ABC y, al calcular, el error estimado y el
     * método salen debajo del resultado.
     */
    @Test
    fun unaIntegralSeEligeEnMetodosYMuestraSuErrorEstimado() {
        regla.onNodeWithTag("familia_todas").performClick()
        regla.onNodeWithTag("paleta_grupo_metodos").performScrollTo().performClick()
        assertTrue("con el grupo Métodos salen solve, integral y deriv", existe("paleta_fn_solve") && existe("paleta_fn_deriv") && !existe("paleta_fn_sin"))
        regla.onNodeWithTag("paleta_fn_integral").performScrollTo().performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("integral(")
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "exp(−x^2), x, 0, 1)") tecla(FamiliaTeclas.ABC, c.toString())
        regla.onNodeWithTag("editor_texto").assertTextEquals("integral(exp(−x^2), x, 0, 1)")
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(10_000) { existe("salida_estimacion") }
        regla.onNodeWithTag("salida_simple").assertTextContains("0,746824132812427", substring = true)
        regla.onNodeWithTag("salida_estimacion", useUnmergedTree = true).assertTextContains("±", substring = true)
        regla.onNodeWithTag("salida_estimacion", useUnmergedTree = true).assertTextContains("Gauss", substring = true)
    }

    /**
     * Fase 21A: el «==» se elige en «Todas f(x)» → «Lógica y a trozos» (se inserta entre espacios), y 0.1 + 0.2 == 0.3 da 0 con «falso» debajo y el
     * aviso de la coma flotante, que propone isclose.
     */
    @Test
    fun unaComparacionSeEligeEnLogicaYSeLeeComoVerdaderoOFalso() {
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "0.1+0.2") tecla(FamiliaTeclas.ABC, c.toString())
        regla.onNodeWithTag("familia_todas").performClick()
        regla.onNodeWithTag("paleta_grupo_logica").performScrollTo().performClick()
        assertTrue("con el grupo Lógica salen if, piecewise y los operadores", existe("paleta_fn_if") && existe("paleta_fn_piecewise") && !existe("paleta_fn_sin"))
        regla.onNodeWithTag("paleta_fn_==").performScrollTo().performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("0.1+0.2 == ")
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "0.3") tecla(FamiliaTeclas.ABC, c.toString())
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(10_000) { existe("salida_logico") }
        regla.onNodeWithTag("salida_simple").assertTextEquals("0")
        regla.onNodeWithTag("salida_logico", useUnmergedTree = true).assertTextEquals("falso")
        regla.onNodeWithTag("salida_aviso_0", useUnmergedTree = true).assertTextContains("isclose", substring = true)
    }

    /** Fase 19D: `gamma` se elige en «Todas f(x)» → «Funciones especiales», y un polo da un error en español, no un número. */
    @Test
    fun lasFuncionesEspecialesSeEligenEnSuGrupoYUnPoloDaUnError() {
        regla.onNodeWithTag("familia_todas").performClick()
        regla.onNodeWithTag("paleta_grupo_especiales").performScrollTo().performClick()
        assertTrue("con el grupo Especiales salen gamma, besselj y lambertw", existe("paleta_fn_gamma") && existe("paleta_fn_besselj") && existe("paleta_fn_lambertw") && !existe("paleta_fn_sin"))
        regla.onNodeWithTag("paleta_fn_gamma").performScrollTo().performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("gamma(")
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "0.5)") tecla(FamiliaTeclas.ABC, c.toString())
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) { existe("salida_simple") }
        regla.onNodeWithTag("salida_simple").assertTextContains("1,77245385090551", substring = true)
        // Γ(−2): polo
        for (c in "gamma(−2)") tecla(FamiliaTeclas.ABC, c.toString())
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(5_000) { existe("texto_error_expr") }
        regla.onNodeWithTag("texto_error_expr").assertTextContains("polo", substring = true)
    }

    private fun etiqueta(i: Int, j: Int) = regla.onNodeWithTag("tecla_${i}_${j}_texto", useUnmergedTree = true)

    private fun alternativa(i: Int, j: Int) = regla.onNodeWithTag("tecla_${i}_${j}_alt", useUnmergedTree = true)

    /** Fase 18A: ⇧ da la alternativa de la siguiente tecla y vuelve sola al teclado normal; en Ajustes se quita. */
    @Test
    fun conLaTeclaShiftSeEscribenCorchetesYLlavesYSeQuitaEnAjustes() {
        // ( está en la fila 2, columna 3: muestra ( en grande y [ en pequeño
        etiqueta(2, 3).assertTextEquals("(")
        alternativa(2, 3).assertTextEquals("[")
        tecla(FamiliaTeclas.TRIG, "⇧")
        // con la ⇧ se invierten: [ en grande y ( en pequeño
        etiqueta(2, 3).assertTextEquals("[")
        alternativa(2, 3).assertTextEquals("(")
        etiqueta(0, 0).assertTextEquals("asin")
        tecla(FamiliaTeclas.TRIG, "(")
        // ya ha vuelto al teclado normal
        etiqueta(2, 3).assertTextEquals("(")
        tecla(FamiliaTeclas.TRIG, "7")
        tecla(FamiliaTeclas.TRIG, "⇧")
        tecla(FamiliaTeclas.TRIG, "×")
        tecla(FamiliaTeclas.TRIG, "⇧")
        tecla(FamiliaTeclas.TRIG, "sin")
        regla.onNodeWithTag("editor_texto").assertTextEquals("[7{asin(")
        // ⇧ dos veces: no escribe nada y vuelve al teclado normal
        tecla(FamiliaTeclas.TRIG, "⇧")
        tecla(FamiliaTeclas.TRIG, "⇧")
        etiqueta(0, 0).assertTextEquals("sin")
        regla.onNodeWithTag("editor_texto").assertTextEquals("[7{asin(")
        // en Ajustes se quita: vuelve el % a su sitio y no hay alternativas
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("aj_teclado_alternativo").performScrollTo().performClick()
        regla.waitUntil(5_000) { !sesion.ajustes.value.tecladoAlternativo }
        regla.onNodeWithTag("boton_volver").performClick()
        etiqueta(6, 3).assertTextEquals("%")
        assertTrue("sin el teclado alternativo no se dibujan alternativas", !existe("tecla_2_3_alt"))
    }

    @Test
    fun todasLasFuncionesSeEligenPorGrupoYSeInsertan() {
        regla.onNodeWithTag("familia_todas").performClick()
        regla.onNodeWithTag("paleta_funciones").assertIsDisplayed()
        // los grupos van en una sola fila (pedido al probar la 21C): la lista de funciones ocupa casi toda la paleta
        val grupos = regla.onNodeWithTag("paleta_grupos").getUnclippedBoundsInRoot()
        val paleta = regla.onNodeWithTag("paleta_funciones").getUnclippedBoundsInRoot()
        val lista = regla.onNodeWithTag("paleta_lista").getUnclippedBoundsInRoot()
        assertTrue("la fila de grupos mide ${grupos.bottom - grupos.top}", grupos.bottom - grupos.top <= 56.dp)
        assertTrue("la lista empieza en ${lista.top} de ${paleta.bottom}", (lista.bottom - lista.top) >= (paleta.bottom - paleta.top) * 0.6f)
        regla.onNodeWithTag("paleta_grupo_matrices").performScrollTo().performClick()
        assertTrue("con el grupo Matrices no salen las de otros grupos", !existe("paleta_fn_sin") && existe("paleta_fn_det"))
        regla.onNodeWithTag("paleta_fn_det").performScrollTo().performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("det(")
        // la pestaña «Matrices» tiene los corchetes: det([[1,2],[3,4]]) se escribe sin salir del teclado propio
        regla.onNodeWithTag("familia_matrices").performClick()
        tecla(FamiliaTeclas.MATRICES, "[[")
        regla.onNodeWithTag("editor_texto").assertTextEquals("det([[")
    }

    private fun nodoTecla(familia: FamiliaTeclas, etiqueta: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        val filas = DisposicionTeclado.filas(familia)
        val i = filas.indexOfFirst { f -> f.any { it.etiqueta == etiqueta } }
        val j = filas[i].indexOfFirst { it.etiqueta == etiqueta }
        return regla.onNodeWithTag("tecla_${i}_$j")
    }

    private fun mantener(familia: FamiliaTeclas, etiqueta: String, ms: Long) {
        regla.mainClock.autoAdvance = false
        nodoTecla(familia, etiqueta).performTouchInput { down(center) }
        regla.mainClock.advanceTimeBy(ms)
        nodoTecla(familia, etiqueta).performTouchInput { up() }
        regla.mainClock.autoAdvance = true
        regla.waitForIdle()
    }

    /** El texto del editor propio (es un Text, no un campo editable). */
    private fun editor(): String = regla.onNodeWithTag("editor_texto").fetchSemanticsNode().config.let { c ->
        c.getOrElse(SemanticsProperties.EditableText) { androidx.compose.ui.text.AnnotatedString(c.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString("") { it.text }) }.text
    }

    /** Pedido al probar la 21A: ⌫ mantenida sigue borrando (en los dos teclados); cualquier otra tecla mantenida da una sola pulsación. */
    @Test
    fun borrarSeRepiteAlMantenerlaYLasDemasTeclasNo() {
        mantener(FamiliaTeclas.TRIG, "7", 1_500)
        regla.onNodeWithTag("editor_texto").assertTextEquals("7")
        for (c in "123456789") tecla(FamiliaTeclas.TRIG, c.toString())
        regla.onNodeWithTag("editor_texto").assertTextEquals("7123456789")
        // un toque corto: un carácter
        mantener(FamiliaTeclas.TRIG, "⌫", 150)
        regla.onNodeWithTag("editor_texto").assertTextEquals("712345678")
        // mantenida 1 s: al tocar, a los 400 ms y luego cada 60 ms (más de 6)
        mantener(FamiliaTeclas.TRIG, "⌫", 1_000)
        assertTrue(editor(), editor().length <= 2)
        assertTrue("el editor se lee", editor().length < 9)
        // en ABC, igual
        regla.onNodeWithTag("familia_abc").performClick()
        for (c in "abcdef") tecla(FamiliaTeclas.ABC, c.toString())
        mantener(FamiliaTeclas.ABC, "g", 1_500)
        assertTrue(editor(), editor().endsWith("abcdefg"))
        mantener(FamiliaTeclas.ABC, "⌫", 1_000)
        regla.onNodeWithTag("editor_texto").assertTextEquals("")
    }

    /** Fase 20C: «Todas f(x)» tiene un buscador, que se combina con el grupo elegido. */
    @Test
    fun todasFxTieneBuscador() {
        regla.onNodeWithTag("familia_todas").performClick()
        regla.onNodeWithTag("paleta_buscar").performTextReplacement("gamma")
        regla.waitForIdle()
        assertTrue("al buscar «gamma» sale gamma y no sin", existe("paleta_fn_gamma") && !existe("paleta_fn_sin"))
        regla.onNodeWithTag("paleta_grupo_trig").performScrollTo().performClick()
        regla.onNodeWithTag("paleta_sin_resultados").assertIsDisplayed()
        regla.onNodeWithTag("paleta_grupo_todas").performScrollTo().performClick()
        regla.onNodeWithTag("paleta_fn_gamma").performScrollTo().performClick()
        regla.onNodeWithTag("editor_texto").assertTextEquals("gamma(")
    }
}
