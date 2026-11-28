package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Modulo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 29C: todos los módulos con el armazón común, en la app real. En cada uno se elige el primer ejemplo (si tiene) y se calcula desde la
 * cabecera; se exige que el formulario quede plegado, que la barra con la Calculadora siga a la vista y, si el resultado tiene cifra principal,
 * que vaya antes que el veredicto.
 */
@RunWith(AndroidJUnit4::class)
class ArmazonTodosTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun conEtiqueta(prefijo: String) = SemanticsMatcher("etiqueta que empieza por $prefijo") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefijo) == true }

    private fun hay(m: SemanticsMatcher) = regla.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun hay(etiqueta: String) = hay(hasTestTag(etiqueta))

    private fun abrir(m: Modulo) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        regla.onNodeWithTag("modulo_${m.name.lowercase()}").performScrollTo().performClick()
        regla.waitUntil(10_000) { hay("formulario_resumen") || hay(conEtiqueta("pantalla_")) && hay("cabecera_calcular") }
    }

    private fun comprobar(m: Modulo) {
        abrir(m)
        // el primer ejemplo, si lo hay (plegados en una línea que se despliega)
        if (hay("seccion_ejemplos")) regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")
        if (hay(ejemplo)) regla.onAllNodes(ejemplo).onFirst().performScrollTo().performClick()
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(90_000) { hay("formulario_resumen") }
        regla.waitForIdle()
        regla.onNodeWithTag("barra_calculadora").assertIsDisplayed()
        val valores = regla.onAllNodes(conEtiqueta("texto_valor_"), useUnmergedTree = true).fetchSemanticsNodes()
        val veredictos = regla.onAllNodes(conEtiqueta("estado_resultado_"), useUnmergedTree = true).fetchSemanticsNodes()
        if (valores.isNotEmpty() && veredictos.isNotEmpty()) {
            val v = valores.first().config[SemanticsProperties.TestTag]
            val e = veredictos.first().config[SemanticsProperties.TestTag]
            val bv = regla.onNodeWithTag(v, useUnmergedTree = true).getUnclippedBoundsInRoot()
            val be = regla.onNodeWithTag(e, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$m: la cifra principal ($v) no va antes que el veredicto ($e)", bv.top < be.top)
        }
        regla.onNodeWithTag("boton_volver").performClick()
    }

    private fun recorrer(modulos: List<Modulo>) {
        val fallos = mutableListOf<String>()
        for (m in modulos) {
            try {
                comprobar(m)
            } catch (t: Throwable) {
                fallos += "$m: ${t.message?.lineSequence()?.firstOrNull()}"
                // a la calculadora, para seguir con el siguiente
                if (hay("barra_calculadora")) regla.onNodeWithTag("barra_calculadora").performClick()
            }
        }
        assertTrue("módulos que no cumplen el armazón:\n" + fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test
    fun numerosAlgebraYCalculo() = recorrer(
        listOf(
            Modulo.COMA_FLOTANTE, Modulo.QUE_NUMERO, Modulo.ENTEROS, Modulo.COMBINATORIA, Modulo.GRAFOS, Modulo.POLINOMIOS, Modulo.ALGEBRA_POLI,
            Modulo.SIMPLIFICACION, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_EXACTA, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA,
            Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.APLICACIONES_INTEGRAL, Modulo.PRIMITIVAS, Modulo.SERIES, Modulo.TABLA_VALORES,
            Modulo.RAICES, Modulo.OPTIMIZACION,
        ),
    )

    @Test
    fun variasVariablesAproximacionYEcuaciones() = recorrer(
        listOf(
            Modulo.INTEGRALES_MULTIPLES, Modulo.VECTORIAL, Modulo.COMPLEJA, Modulo.INTERPOLACION, Modulo.APROXIMACION, Modulo.FOURIER, Modulo.LAPLACE,
            Modulo.EDO, Modulo.EDO_EXACTA, Modulo.CONTORNO, Modulo.STURM_LIOUVILLE, Modulo.RETARDOS, Modulo.EDP, Modulo.ELEMENTOS_FINITOS,
            Modulo.EC_INTEGRAL, Modulo.ITERACIONES, Modulo.CAOS,
        ),
    )

    @Test
    fun estadisticaVisualizacionYFisica() = recorrer(
        listOf(
            Modulo.ESTADISTICA, Modulo.MULTIVARIANTE, Modulo.FINANZAS, Modulo.GRAFICOS_3D, Modulo.MECANICA, Modulo.OSCILADORES, Modulo.ORBITAL, Modulo.FISICA_ESTADISTICA,
            Modulo.CIRCUITOS, Modulo.ELECTROSTATICA, Modulo.OPTICA, Modulo.SCHRODINGER, Modulo.SCHRODINGER_TIEMPO,
        ),
    )

    @Test
    fun quimicaBiologiaYHerramientas() = recorrer(
        listOf(
            Modulo.ESTEQUIOMETRIA, Modulo.TERMODINAMICA, Modulo.CINETICA_QUIMICA, Modulo.ACIDO_BASE, Modulo.CALOR_FISICO, Modulo.TUBERIAS, Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.GENETICA, Modulo.EPIDEMIAS,
            Modulo.NEURONAS, Modulo.TEJIDO, Modulo.REACCION_DIFUSION, Modulo.FARMACOCINETICA, Modulo.ENZIMAS, Modulo.PROGRAMAS, Modulo.COMPARACIONES, Modulo.LABORATORIOS,
        ),
    )
}
