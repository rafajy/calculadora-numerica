package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.teclado.AccionTecla
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Magnitudes con unidad y constantes físicas en la calculadora, con el perfil de teclado «Ciencias» (fase 17H). */
@RunWith(AndroidJUnit4::class)
class UnidadesUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private var familia = FamiliaTeclas.FISICA

    /**
     * Pulsa la tecla [etiqueta]: en la familia que la tiene (cambiando de pestaña si hace falta) o en las fijas; si solo está con ⇧ (las llaves y
     * «→{» desde la fase 18B), pulsa antes la ⇧.
     */
    private fun pulsar(etiqueta: String) {
        val fijas = DisposicionTeclado.filas(familia)
        for ((i, fila) in fijas.withIndex()) for ((j, t) in fila.withIndex()) {
            if (t.etiqueta == etiqueta && (i >= DisposicionTeclado.FILAS_CIENTIFICAS || familia != FamiliaTeclas.ABC || i < DisposicionTeclado.FILAS_LETRAS)) {
                regla.onNodeWithTag("tecla_${i}_$j").performClick()
                return
            }
        }
        // en las letras no están todas las fijas: la ⇧ se busca en la pestaña de Física
        val base = if (familia == FamiliaTeclas.ABC) FamiliaTeclas.FISICA else familia
        val conBase = DisposicionTeclado.filas(base)
        for ((i, fila) in conBase.withIndex()) for ((j, t) in fila.withIndex()) {
            if (t.alternativa?.etiqueta == etiqueta && i >= DisposicionTeclado.FILAS_CIENTIFICAS) {
                if (base != familia) {
                    regla.onNodeWithTag("familia_${base.clave}").performClick()
                    familia = base
                    regla.waitForIdle()
                }
                val (si, sj) = conBase.withIndex().firstNotNullOf { (a, f) -> f.indexOfFirst { it.accion == AccionTecla.Alternativa }.takeIf { it >= 0 }?.let { a to it } }
                regla.onNodeWithTag("tecla_${si}_$sj").performClick()
                regla.onNodeWithTag("tecla_${i}_$j").performClick()
                return
            }
        }
        for (f in listOf(FamiliaTeclas.FISICA, FamiliaTeclas.ABC)) {
            val filas = DisposicionTeclado.filas(f)
            for ((i, fila) in filas.withIndex()) for ((j, t) in fila.withIndex()) {
                if (t.etiqueta == etiqueta) {
                    regla.onNodeWithTag("familia_${f.clave}").performClick()
                    familia = f
                    regla.waitForIdle()
                    regla.onNodeWithTag("tecla_${i}_$j").performClick()
                    return
                }
            }
        }
        throw AssertionError("no hay tecla «$etiqueta»")
    }

    private fun calcular() {
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("salida_simple").fetchSemanticsNodes().isNotEmpty() || regla.onAllNodesWithTag("texto_error_expr").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun conElPerfilCienciasSeEscribeYSeConvierteUnaMagnitud() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("perfil_ciencias").performClick()
        regla.onNodeWithTag("familia_fisica").assertIsDisplayed()
        assertTrue("Polinomios no está en Ciencias", regla.onAllNodesWithTag("familia_polinomios").fetchSemanticsNodes().isEmpty())
        // 3{km÷h} →{m÷s}
        for (t in listOf("3", "{", "k", "m", "÷", "h", "}", "→{", "m", "÷", "s", "}")) pulsar(t)
        regla.onNodeWithTag("editor_texto").assertTextEquals("3{km÷h}→{m÷s}")
        calcular()
        regla.onNodeWithTag("salida_simple").assertTextContains("0,8333333333333334 m/s", substring = true)
        // una constante con su unidad: _c
        familia = FamiliaTeclas.FISICA
        regla.onNodeWithTag("familia_fisica").performClick()
        pulsar("_c")
        calcular()
        regla.onNodeWithTag("salida_simple").assertTextContains("299792458 m/s", substring = true)
        // sumar metros y segundos es un error que lo dice
        for (t in listOf("3", "{", "m", "}", "+", "2", "{", "s", "}")) pulsar(t)
        regla.onNodeWithTag("boton_calcular_arriba").performClick()
        regla.waitUntil(10_000) { regla.onAllNodesWithTag("texto_error_expr").fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithTag("texto_error_expr").assertTextContains("dimensiones", substring = true)
        // el perfil elegido se ve en el menú y se puede volver al general
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("perfil_${PerfilTeclado.GENERAL.name.lowercase()}").performClick()
        regla.onNodeWithTag("familia_polinomios").assertIsDisplayed()
    }
}
