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
        // tras los lotes 5 y 6 (prueba de uniformidad): cada módulo ofrece al menos tres ejemplos
        val ejemplos = regla.onAllNodes(ejemplo).fetchSemanticsNodes().size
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
        if (m !in SIN_EJEMPLOS_AUN) assertTrue("$m: tiene $ejemplos ejemplos (como mínimo, ${MINIMO_EJEMPLOS})", ejemplos >= MINIMO_EJEMPLOS)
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
    fun numerosAlgebraYCalculo() = recorrer(NUMEROS_ALGEBRA_CALCULO)

    @Test
    fun variasVariablesAproximacionYEcuaciones() = recorrer(VARIAS_VARIABLES_ECUACIONES)

    @Test
    fun estadisticaVisualizacionYFisica() = recorrer(ESTADISTICA_VISUALIZACION_FISICA)

    @Test
    fun quimicaBiologiaYHerramientas() = recorrer(QUIMICA_BIOLOGIA_HERRAMIENTAS)

    /**
     * Prueba de uniformidad (tras los lotes 5 y 6, cuando Gráficos 2D y el Conversor se habían quedado fuera del armazón sin que nada avisara):
     * todo módulo del catálogo está en una de las listas de arriba, salvo los que no son un cálculo con formulario ([SIN_ARMAZON]) y los que
     * abren la misma pantalla que otro ya comprobado.
     */
    @Test
    fun todoModuloDeCalculoSeComprueba() {
        val comprobados = NUMEROS_ALGEBRA_CALCULO + VARIAS_VARIABLES_ECUACIONES + ESTADISTICA_VISUALIZACION_FISICA + QUIMICA_BIOLOGIA_HERRAMIENTAS
        val rutas = comprobados.map { it.ruta }.toSet()
        val faltan = Modulo.entries.filter { it !in comprobados && it !in SIN_ARMAZON && it.ruta !in rutas }
        assertTrue("módulos de cálculo que ninguna lista comprueba: $faltan", faltan.isEmpty())
    }

    companion object {
        /** El mínimo de ejemplos de cada módulo de cálculo. */
        const val MINIMO_EJEMPLOS = 3

        /** Números, álgebra y cálculo. */
        val NUMEROS_ALGEBRA_CALCULO = listOf(
            Modulo.COMA_FLOTANTE, Modulo.QUE_NUMERO, Modulo.ENTEROS, Modulo.COMBINATORIA, Modulo.GRAFOS, Modulo.POLINOMIOS, Modulo.ALGEBRA_POLI,
            Modulo.SIMPLIFICACION, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_EXACTA, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA,
            Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.APLICACIONES_INTEGRAL, Modulo.PRIMITIVAS, Modulo.SERIES, Modulo.TABLA_VALORES,
            Modulo.RAICES, Modulo.OPTIMIZACION,
        )

        /** Varias variables, aproximación y ecuaciones. */
        val VARIAS_VARIABLES_ECUACIONES = listOf(
            Modulo.INTEGRALES_MULTIPLES, Modulo.VECTORIAL, Modulo.COMPLEJA, Modulo.INTERPOLACION, Modulo.APROXIMACION, Modulo.FOURIER, Modulo.LAPLACE,
            Modulo.EDO, Modulo.EDO_EXACTA, Modulo.CONTORNO, Modulo.STURM_LIOUVILLE, Modulo.RETARDOS, Modulo.EDP, Modulo.ELEMENTOS_FINITOS,
            Modulo.EC_INTEGRAL, Modulo.ITERACIONES, Modulo.CAOS,
        )

        /** Estadística, visualización (Gráficos 2D y 3D) y física. */
        val ESTADISTICA_VISUALIZACION_FISICA = listOf(
            Modulo.ESTADISTICA, Modulo.MULTIVARIANTE, Modulo.FINANZAS, Modulo.GRAFICOS, Modulo.GRAFICOS_3D, Modulo.MECANICA, Modulo.OSCILADORES, Modulo.ORBITAL, Modulo.FISICA_ESTADISTICA,
            Modulo.CIRCUITOS, Modulo.ELECTROSTATICA, Modulo.OPTICA, Modulo.SCHRODINGER, Modulo.SCHRODINGER_TIEMPO,
        )

        /** Química, biología y herramientas (Programas, Comparaciones, Laboratorios, Conversor). */
        val QUIMICA_BIOLOGIA_HERRAMIENTAS = listOf(
            Modulo.ESTEQUIOMETRIA, Modulo.TERMODINAMICA, Modulo.CINETICA_QUIMICA, Modulo.ACIDO_BASE, Modulo.CALOR_FISICO, Modulo.TUBERIAS, Modulo.CRECIMIENTO, Modulo.ECOLOGIA, Modulo.GENETICA, Modulo.EPIDEMIAS,
            Modulo.NEURONAS, Modulo.TEJIDO, Modulo.REACCION_DIFUSION, Modulo.FARMACOCINETICA, Modulo.ENZIMAS, Modulo.PROGRAMAS, Modulo.COMPARACIONES, Modulo.LABORATORIOS, Modulo.CONVERSOR,
        )

        /**
         * Los que aún no tienen línea de ejemplos (hallado al crear esta prueba, 2026-12-05): Coma flotante, Matrices, Sistemas y Álgebra +
         * (la misma pantalla) y Álgebra dispersa. Pendiente de decidir con el dueño; ningún módulo nuevo puede entrar aquí.
         */
        val SIN_EJEMPLOS_AUN = setOf(Modulo.COMA_FLOTANTE, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA)

        /** Lo que no es un cálculo con formulario: la calculadora, Mis datos, proyectos, cuaderno, catálogos, prácticas, docente y diagnóstico. */
        val SIN_ARMAZON = setOf(
            Modulo.CALCULADORA, Modulo.VARIABLES_FUNCIONES, Modulo.PROYECTOS, Modulo.CUADERNO, Modulo.ESPECIALIZADOS, Modulo.PRACTICAS,
            Modulo.MODO_DOCENTE, Modulo.DIAGNOSTICO,
        )
    }
}
