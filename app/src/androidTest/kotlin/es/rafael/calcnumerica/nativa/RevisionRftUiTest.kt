package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Lo que pidió el dueño tras probar las propuestas de A (`rft.txt`, 2026-12-05): la barra en una fila, ningún dato a media anchura si no tiene
 * otro al lado y Ajustes con un desplegable de secciones en vez de un botón por sección.
 */
@RunWith(AndroidJUnit4::class)
class RevisionRftUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** La barra de la app en una sola fila: todos sus botones a la misma altura y la barra, de 54 dp como antes de la reforma. */
    private fun barraEnUnaFila(donde: String) {
        val barra = regla.onNodeWithTag("barra_app").getUnclippedBoundsInRoot()
        assertTrue("la barra mide ${barra.bottom - barra.top} de alto en $donde", barra.bottom - barra.top <= 56.dp)
        val calc = regla.onNodeWithTag("barra_calculadora").getUnclippedBoundsInRoot()
        val modulos = regla.onNodeWithTag("boton_modulos").getUnclippedBoundsInRoot()
        assertTrue("Módulos no va en la fila de Calculadora en $donde", (modulos.top - calc.top).value in -0.5f..0.5f)
    }

    /** rft 1: la barra superior en una fila, en la calculadora y en un módulo. */
    @Test
    fun laBarraVaEnUnaFila() {
        barraEnUnaFila("la calculadora")
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
        barraEnUnaFila("Raíces")
    }

    /**
     * Ningún elemento de la rejilla [contenedor] queda solo en su fila a media anchura: si no tiene otro al lado, ocupa toda la fila. Los
     * elementos son los hijos del contenedor (cada loseta o métrica es un nodo).
     */
    private fun sinMediaAnchuraSola(contenedor: String) {
        val caja = regla.onNodeWithTag(contenedor).getUnclippedBoundsInRoot()
        val hijos = regla.onNodeWithTag(contenedor).onChildren().fetchSemanticsNodes()
        assertTrue("$contenedor no tiene elementos", hijos.isNotEmpty())
        val densidad = regla.activity.resources.displayMetrics.density
        val filas = hijos.groupBy { (it.boundsInRoot.top / densidad).toInt() }
        for ((arriba, fila) in filas) {
            if (fila.size != 1) continue
            val ancho = fila[0].boundsInRoot.width / densidad
            assertTrue("en $contenedor, el elemento de la fila a $arriba dp mide $ancho dp de ${caja.right - caja.left}", ancho >= (caja.right - caja.left).value - 1f)
        }
    }

    /** rft 2: en Raíces, «Interpretación y precisión» (f(raíz) y las demás losetas) y las métricas, sin datos a media anchura solos. */
    @Test
    fun enRaicesNingunDatoQuedaAMediaAnchuraSolo() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.waitForIdle()
        regla.onNodeWithTag("losetas_rz").performScrollTo()
        sinMediaAnchuraSola("losetas_rz")
        regla.onNodeWithTag("metricas_rz").performScrollTo()
        sinMediaAnchuraSola("metricas_rz")
    }

    /** rft 2: en EDO exactas, las soluciones fundamentales (y demás losetas) tampoco quedan a media anchura solas. */
    @Test
    fun enEdoExactasNingunDatoQuedaAMediaAnchuraSolo() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_edo_exacta").performScrollTo().performClick()
        regla.enFormulario("ee_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_ee") }
        regla.waitForIdle()
        regla.onNodeWithTag("losetas_ee").performScrollTo()
        sinMediaAnchuraSola("losetas_ee")
    }

    /** rft 2: la última tarea de Inicio («Ver todo»), sola en su fila, ocupa todo el ancho. */
    @Test
    fun enInicioLaUltimaTareaOcupaLaFila() {
        regla.onNodeWithTag("barra_inicio").performClick()
        val primera = regla.onNodeWithTag("ini_tarea_cuenta").getUnclippedBoundsInRoot()
        val segunda = regla.onNodeWithTag("ini_tarea_ecuacion").getUnclippedBoundsInRoot()
        val ultima = regla.onNodeWithTag("ini_tarea_todo").performScrollTo().getUnclippedBoundsInRoot()
        // con 9 tareas en 2 o 3 columnas, la última va sola (2 columnas) o completa su fila (3)
        if (segunda.left >= primera.right && regla.onAllNodesWithTag("ini_tarea_estadistica").fetchSemanticsNodes().isNotEmpty()) {
            val sola = (ultima.top - regla.onNodeWithTag("ini_tarea_edo").getUnclippedBoundsInRoot().top).value > 0.5f
            if (sola) assertTrue("«Ver todo» mide ${ultima.right - ultima.left}", ultima.right - ultima.left >= segunda.right - primera.left - 1.dp)
        }
    }

    /** rft 4: Ajustes, con un solo desplegable de secciones (no un botón por sección); elegir una lleva a ella. */
    @Test
    fun ajustesLlevaUnDesplegableDeSecciones() {
        runBlocking { sesion.cambiarNivel(Nivel.SIMPLE) }
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        val indice = regla.onNodeWithTag("aj_indice").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("el índice ocupa ${indice.bottom - indice.top} de alto", indice.bottom - indice.top <= 56.dp)
        // cerrado, no se ve ningún botón de sección
        assertTrue(!existe("aj_ir_aspecto"))
        regla.onNodeWithTag("aj_indice").performClick()
        for (s in listOf("uso", "aspecto", "resultados", "ayudas", "teclado", "limites", "app")) assertTrue("falta $s en el desplegable", existe("aj_ir_$s"))
        regla.onNodeWithTag("aj_ir_app").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("aj_version").assertIsDisplayed()
    }

    /**
     * rft 3: los módulos que dibujan su resultado a mano tienen, tras calcular, la misma franja de acciones que los demás (Copiar e Informe PDF
     * siempre; Guardar donde se guarda), con las mismas etiquetas.
     */
    @Test
    fun losModulosConResultadoPropioTienenLasMismasAcciones() {
        runBlocking { sesion.cambiarNivel(Nivel.AVANZADO) }
        for ((modulo, p) in listOf("enteros" to "ne", "coma_flotante" to "cf", "finanzas" to "fi", "aplicaciones_integral" to "ai", "algebra_exacta" to "ex", "estequiometria" to "qu")) {
            regla.onNodeWithTag("boton_modulos").performClick()
            regla.onNodeWithTag("modulo_$modulo").performScrollTo().performClick()
            regla.enFormulario("${p}_calcular").performScrollTo().performClick()
            regla.waitUntil(30_000) { existe("acciones_resultado_$p") }
            for (b in listOf("boton_copiar_$p", "boton_pdf_$p", "boton_guardar_$p")) assertTrue("falta $b en $modulo", existe(b))
            regla.onNodeWithTag("boton_volver").performClick()
        }
    }
}
