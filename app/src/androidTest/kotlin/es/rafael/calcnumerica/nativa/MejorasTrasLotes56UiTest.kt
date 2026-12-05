package es.rafael.calcnumerica.nativa

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.dominio.Recorrido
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
}
