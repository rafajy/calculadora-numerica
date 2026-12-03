package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Accesibilidad (PLAN 15B): en las pantallas principales, TODO lo que se puede pulsar tiene un nombre que TalkBack puede leer (un texto o una
 * descripción) con alguna letra o cifra: un botón con solo un símbolo («↶», «⋮», «▾») necesita su descripción.
 */
@RunWith(AndroidJUnit4::class)
class AccesibilidadTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun nombre(n: SemanticsNode): String {
        val c = n.config
        val textos = c.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text } +
            c.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty() +
            c.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
        return textos.trim()
    }

    /** Los pulsables sin nombre de la pantalla actual (con su etiqueta de prueba, para encontrarlos). */
    private fun sinNombre(pantalla: String): List<String> {
        regla.waitForIdle()
        // los enlaces del glosario dentro de un texto (Fase 30C) no son nodos aparte para TalkBack: se leen dentro del texto que los contiene, que
        // es su nombre (Compose los marca con «LinkTestMarker» y los expone como ClickableSpan del texto padre)
        return regla.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filter { n -> n.config.none { it.key.name == "LinkTestMarker" } && nombre(n).none { it.isLetterOrDigit() } }
            .map { "$pantalla: ${it.config.getOrNull(SemanticsProperties.TestTag) ?: "(sin etiqueta)"} «${nombre(it)}»" }
    }

    @Test
    fun todoLoQueSePulsaTieneNombre() {
        val faltan = ArrayList<String>()
        faltan += sinNombre("calculadora")
        regla.onNodeWithTag("boton_modulos").performClick()
        faltan += sinNombre("catálogo")
        regla.onNodeWithTag("boton_ajustes").performClick()
        faltan += sinNombre("ajustes")
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_ayuda").performClick()
        faltan += sinNombre("ayuda")
        regla.onNodeWithTag("boton_volver").performClick()
        for (modulo in listOf("raices", "integrales", "matrices", "graficos", "optimizacion", "edo", "practicas")) {
            regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
            faltan += sinNombre(modulo)
            regla.onNodeWithTag("boton_volver").performClick()
        }
        assertTrue("pulsables sin nombre para TalkBack (${faltan.size}):\n" + faltan.joinToString("\n"), faltan.isEmpty())
    }
}
