package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Modulo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Pedido tras probar los ejemplos de Álgebra dispersa: al calcular «Simétrica indefinida», entre «Paso a paso» y los ejemplos aparecía un bloque de
 * texto suelto («A: 100×100 · no nulos…»), fuera de toda caja. En ningún módulo ni tipo de cálculo debe quedar texto del resultado suelto: todo va en
 * una caja de bordes redondeados (una `Surface` de Material: tarjeta, recuadro con título, botón), que en la semántica es un grupo de recorrido.
 *
 * En cada módulo del armazón común (las listas de [ArmazonTodosTest]) se calcula CADA ejemplo y se exige que todo texto de la zona del resultado
 * (`zona_resultado`) tenga, entre él y la zona, una caja o un elemento que se toca (un enlace, una pestaña).
 *
 * Pedido después (Determinante en Matrices: la tarjeta del resultado no tenía título): TODO recuadro de la pantalla del módulo (`contenido_modulo`,
 * lo que se desplaza bajo la barra) dice qué tiene dentro con un título, marcado como encabezado (`heading`, que TalkBack anuncia como tal). Y tras
 * «Cambiar los datos», los ejemplos y los últimos cálculos siguen debajo del resultado (antes subían bajo Calcular, entre el formulario y el
 * resultado).
 */
@RunWith(AndroidJUnit4::class)
class ResultadoEnCajasTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()

    private fun conEtiqueta(prefijo: String) = SemanticsMatcher("etiqueta que empieza por $prefijo") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefijo) == true }

    private val calculando = SemanticsMatcher("calculando") { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_calculando") == true }

    private fun hay(m: SemanticsMatcher) = regla.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun hay(etiqueta: String) = hay(hasTestTag(etiqueta))

    private val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")

    /** ¿El nodo es una caja (una `Surface` de Material 3 se marca como contenedor: `isContainer`) o algo que se toca? */
    @Suppress("DEPRECATION")
    private fun esCaja(n: SemanticsNode) =
        n.config.getOrNull(SemanticsProperties.IsContainer) == true || n.config.getOrNull(SemanticsProperties.IsTraversalGroup) == true ||
            n.config.getOrNull(SemanticsActions.OnClick) != null || n.config.getOrNull(SemanticsProperties.Role) != null

    /** ¿Hay una caja entre el texto [n] (incluido) y la zona del resultado? */
    private fun enCaja(n: SemanticsNode): Boolean {
        var p: SemanticsNode? = n
        while (p != null && p.config.getOrNull(SemanticsProperties.TestTag) != "zona_resultado") {
            if (esCaja(p)) return true
            p = p.parent
        }
        return false
    }

    /**
     * ¿Es una `Surface` de Material? Material 3 la marca como contenedor; una zona que se desliza a lo ancho (una tabla, una fórmula larga) también,
     * pero tiene su eje de desplazamiento y no es un recuadro (una selección de texto solo agrupa el recorrido).
     */
    @Suppress("DEPRECATION")
    private fun esSurface(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.IsContainer) == true &&
        n.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) == null && n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) == null

    /** ¿El nodo es un recuadro (una `Surface` que no se toca: tarjeta, recuadro de color)? Los botones y las fichas que se tocan no cuentan. */
    private fun esRecuadro(n: SemanticsNode) = esSurface(n) && n.config.getOrNull(SemanticsActions.OnClick) == null && n.config.getOrNull(SemanticsProperties.Role) == null

    /** El recuadro (o botón) más cercano que contiene a [n] (sin contar el propio [n]), o `null`. */
    private fun recuadroDe(n: SemanticsNode): SemanticsNode? {
        var p = n.parent
        while (p != null) {
            if (esSurface(p)) return p
            p = p.parent
        }
        return null
    }

    /**
     * Los recuadros sin título de la pantalla del módulo (lo primero que dicen, para reconocerlos). Un recuadro sin título propio vale si es EL
     * contenido de un recuadro con título (la tabla de «Tabla de iteraciones», la rejilla de la matriz «A⁻¹ (2×2)»): ese título ya dice qué es.
     */
    private fun recuadrosSinTitulo(): List<String> {
        val dentro = hasAnyAncestor(hasTestTag("contenido_modulo"))
        val titulados = regla.onAllNodes(dentro and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { recuadroDe(it)?.id }.toSet()
        val sinTitulo = regla.onAllNodes(dentro, useUnmergedTree = true).fetchSemanticsNodes().filter { esRecuadro(it) && it.id !in titulados }
        val porPadre = sinTitulo.groupBy { recuadroDe(it)?.id }
        return sinTitulo.filterNot { r -> val padre = recuadroDe(r)?.id; padre != null && padre in titulados && porPadre[padre]?.size == 1 }.map { r ->
            val textos = regla.onAllNodes(hasAnyAncestor(SemanticsMatcher("el recuadro ${r.id}") { it.id == r.id }) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
                .fetchSemanticsNodes().take(2).joinToString(" | ") { it.config[SemanticsProperties.Text].joinToString(" ") { t -> t.text }.take(40) }
            "recuadro sin título [${r.config.getOrNull(SemanticsProperties.TestTag) ?: "sin etiqueta"}]: $textos"
        }
    }

    private fun arriba(etiqueta: String) = regla.onAllNodes(hasTestTag(etiqueta), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y

    /** Tras «Cambiar los datos»: los ejemplos y los últimos cálculos, debajo del resultado; y los recuadros del formulario, con título. */
    private fun comprobarAlCambiarDatos(m: Modulo): List<String> {
        if (!hay("formulario_editar")) return emptyList()
        regla.onNodeWithTag("formulario_editar").performScrollTo().performClick()
        regla.waitForIdle()
        val fallos = recuadrosSinTitulo().distinct().map { "$m · al cambiar los datos: $it" }.toMutableList()
        val resultado = arriba("zona_resultado") ?: return fallos + "$m: al cambiar los datos no se ve el resultado"
        for (fila in listOf("fila_ejemplos", "historial")) {
            val y = arriba(fila) ?: continue
            if (y < resultado) fallos += "$m: al cambiar los datos, «$fila» queda encima del resultado"
        }
        return fallos
    }

    /** Los textos sueltos del resultado que se ve (los primeros caracteres de cada uno). */
    private fun sueltos(): List<String> =
        regla.onAllNodes(hasAnyAncestor(hasTestTag("zona_resultado")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().filterNot { enCaja(it) }
            .map { it.config[SemanticsProperties.Text].joinToString(" ") { t -> t.text }.take(60) }

    private fun abrir(m: Modulo) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        regla.onNodeWithTag("modulo_${m.name.lowercase()}").performScrollTo().performClick()
        regla.waitUntil(10_000) { hay("formulario_resumen") || hay(conEtiqueta("pantalla_")) && hay("cabecera_calcular") }
    }

    private fun etiquetasDeEjemplos(): List<String> {
        fun leer() = regla.onAllNodes(ejemplo, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        var etiquetas = leer()
        if (etiquetas.isEmpty() && hay("seccion_ejemplos")) {
            regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
            etiquetas = leer()
        }
        return etiquetas.distinct()
    }

    /** Calcula cada ejemplo de [m] («Rellena y calcula») y devuelve los textos sueltos que dejó cada uno. */
    private fun comprobar(m: Modulo): List<String> {
        abrir(m)
        val fallos = mutableListOf<String>()
        for (e in etiquetasDeEjemplos()) {
            regla.tocarEjemplo(e)
            regla.waitForIdle()
            regla.waitUntil(150_000) { !hay(calculando) }
            regla.waitForIdle()
            for (t in sueltos().distinct()) fallos += "$m · $e: «$t»"
            for (t in recuadrosSinTitulo().distinct()) fallos += "$m · $e: $t"
        }
        fallos += comprobarAlCambiarDatos(m)
        regla.onNodeWithTag("boton_volver").performClick()
        return fallos
    }

    private fun recorrer(modulos: List<Modulo>) {
        runBlocking { app.sesion.cambiarAjustes { it.copy(ejemploCalcula = true) } }
        val fallos = mutableListOf<String>()
        for (m in modulos) {
            try {
                fallos += comprobar(m)
            } catch (t: Throwable) {
                fallos += "$m: no se pudo recorrer (${t.message?.lineSequence()?.firstOrNull()})"
                if (hay("barra_calculadora")) regla.onNodeWithTag("barra_calculadora").performClick()
            }
        }
        assertTrue("texto suelto, recuadros sin título o ejemplos fuera de sitio:\n" + fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test
    fun numerosAlgebraYCalculo() = recorrer(ArmazonTodosTest.NUMEROS_ALGEBRA_CALCULO)

    @Test
    fun variasVariablesAproximacionYEcuaciones() = recorrer(ArmazonTodosTest.VARIAS_VARIABLES_ECUACIONES)

    @Test
    fun estadisticaVisualizacionYFisica() = recorrer(ArmazonTodosTest.ESTADISTICA_VISUALIZACION_FISICA)

    @Test
    fun quimicaBiologiaYHerramientas() = recorrer(ArmazonTodosTest.QUIMICA_BIOLOGIA_HERRAMIENTAS)
}
