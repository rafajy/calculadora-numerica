package es.rafael.calcnumerica.nativa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Las subfases aplazadas de la fase 26 en la interfaz real: los ocho módulos desde el catálogo, con un ejemplo cada uno (A, C, F, I, K, L, M y O). */
@RunWith(AndroidJUnit4::class)
class Fase26bUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun abrir(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    /** El texto de [etiqueta] (en el árbol fusionado: una loseta de la fase 29A junta su nombre y su valor en un nodo). */
    private fun texto(etiqueta: String): String {
        regla.onNodeWithTag(etiqueta).performScrollTo()
        return regla.onNodeWithTag(etiqueta).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    /** Pulsa el ejemplo [ejemplo] (y la operación [op] si se da), calcula y espera la tarjeta. */
    private fun calcular(prefijo: String, ejemplo: String, op: String? = null) {
        regla.abrirFormulario() // fase 29A: tras calcular, el formulario del armazón queda plegado
        op?.let { regla.onNodeWithTag(it).performScrollTo().performClick() }
        // los ejemplos van en una sección plegable (o, con el armazón de la fase 29A, en la fila de arriba)
        if (!existe(ejemplo)) regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        regla.tocarEjemplo(ejemplo)
        regla.onNodeWithTag("${prefijo}_calcular").performScrollTo().performClick()
        regla.waitUntil(120_000) { existe("tarjeta_resultado_$prefijo") || existe("${prefijo}_error_entrada") }
        regla.onNodeWithTag("tarjeta_resultado_$prefijo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun enzimasMichaelisYEc50() {
        abrir("modulo_enzimas", "pantalla_enzimas")
        calcular("en", "en_ej_michaelis")
        assertTrue(texto("en_res_param_0"), "Vmax = " in texto("en_res_param_0"))
        regla.enFormulario("en_res_linealizadas").performScrollTo().assertIsDisplayed()
        calcular("en", "en_ej_ec50")
        assertTrue(texto("en_res_dosis_0"), "EC50 = 0,1" in texto("en_res_dosis_0"))
    }


    @Test
    fun acidoBaseDiluidoYValoracion() {
        abrir("modulo_acido_base", "pantalla_acido_base")
        calcular("ab", "ab_ej_diluido")
        assertTrue(texto("ab_res_ph"), "6,97829" in texto("ab_res_ph"))
        calcular("ab", "ab_ej_val_fuerte")
        assertTrue(texto("ab_res_equivalencias"), "25,0000 mL (pH 7,000" in texto("ab_res_equivalencias"))
    }


    @Test
    fun farmacocineticaOralYRepetidas() {
        abrir("modulo_farmacocinetica", "pantalla_farmacocinetica")
        regla.onNodeWithTag("pk_aviso").assertIsDisplayed()
        calcular("pk", "pk_ej_oral")
        assertTrue(texto("pk_res_cmax"), "a t = 1,98" in texto("pk_res_cmax"))
        calcular("pk", "pk_ej_repetidas")
        regla.enFormulario("pk_res_estacionario").performScrollTo().assertIsDisplayed()
    }


    @Test
    fun cineticaRobertsonYEstacionario() {
        abrir("modulo_cinetica_quimica", "pantalla_cinetica_quimica")
        calcular("cq", "cq_ej_robertson")
        assertTrue(texto("cq_res_conservadas"), "1 cantidades conservadas" in texto("cq_res_conservadas"))
        calcular("cq", "cq_ej_michaelis")
        regla.enFormulario("cq_res_estacionario").performScrollTo().assertIsDisplayed()
    }


    @Test
    fun opticaLenteYReflexionTotal() {
        abrir("modulo_optica", "pantalla_optica")
        calcular("op", "op_ej_lente")
        assertTrue(texto("op_res_imagen"), "s′ = 15,0000" in texto("op_res_imagen"))
        calcular("op", "op_ej_reflexion_total")
        regla.enFormulario("op_res_total").performScrollTo().assertIsDisplayed()
    }


    @Test
    fun termodinamicaMaxwellYCarnot() {
        abrir("modulo_termodinamica", "pantalla_termodinamica")
        calcular("tm", "tm_ej_co2_vdw")
        assertTrue(texto("tm_res_t_1"), "presión de vapor 52,8426" in texto("tm_res_t_1"))
        calcular("tm", "tm_ej_carnot")
        assertTrue(texto("tm_res_rendimiento"), "η = 50,000" in texto("tm_res_rendimiento"))
    }


    @Test
    fun reaccionDifusionFisherYTuring() {
        abrir("modulo_reaccion_difusion", "pantalla_reaccion_difusion")
        calcular("rd", "rd_ej_fisher")
        assertTrue(texto("rd_res_velocidad"), "teórica 2√(rD) = 2,0000" in texto("rd_res_velocidad"))
        calcular("rd", "rd_ej_dispersion")
        assertTrue(texto("rd_res_banda"), "Banda de Turing" in texto("rd_res_banda"))
    }


    @Test
    fun fisicaEstadisticaIsingYPercolacion() {
        abrir("modulo_fisica_estadistica", "pantalla_fisica_estadistica")
        calcular("mc", "mc_ej_orden")
        regla.enFormulario("mc_reproducir").performScrollTo().assertIsDisplayed()
        calcular("mc", "mc_ej_subcritica")
        assertTrue(texto("mc_res_racimos"), "atraviesa de arriba abajo? no" in texto("mc_res_racimos"))
    }
}
