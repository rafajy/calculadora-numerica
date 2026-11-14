package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Con el teclado del sistema abierto (los campos de los módulos lo usan), la ventana NO se desplaza (`adjustResize`) y el campo en el que se
 * escribe queda por encima del teclado. Hallado en la fase 15B: en Android 7 la ventana entera subía (`adjustPan`) y parte de la pantalla quedaba
 * fuera.
 *
 * Desde la fase 18B los campos de los módulos usan por omisión el teclado de la app: estas pruebas eligen en Ajustes el de Android.
 */
@RunWith(AndroidJUnit4::class)
class TecladoDelSistemaTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia(conTeclado = true, tecladoAppEnModulos = false)).around(regla)

    @Test
    fun elCampoEnElQueSeEscribeQuedaPorEncimaDelTeclado() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_raices").performScrollTo().performClick()
        val campo = regla.opcion("rz_max_iter")
        campo.performScrollTo().performClick()
        campo.performTextInput("0")
        regla.waitForIdle()
        val vista = regla.activity.window.decorView
        fun tecladoVisible() = ViewCompat.getRootWindowInsets(vista)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        // el teclado tarda en aparecer (más si la prueba anterior lo acaba de reactivar)
        try {
            regla.waitUntil(5_000) { tecladoVisible() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // se decide abajo
        }
        val inserciones = ViewCompat.getRootWindowInsets(vista)
        assumeTrue("el emulador no muestra teclado", inserciones?.isVisible(WindowInsetsCompat.Type.ime()) == true)
        val teclado = inserciones!!.getInsets(WindowInsetsCompat.Type.ime()).bottom
        Thread.sleep(1500) // la animación del teclado
        regla.waitForIdle()
        val r = campo.fetchSemanticsNode().boundsInWindow
        assertTrue("la ventana se ha desplazado (adjustPan): el campo está en $r", r.top >= 0f)
        assertTrue("el campo ($r) queda detrás del teclado (que empieza en ${vista.height - teclado})", r.bottom <= vista.height - teclado + 1f)
    }

    /**
     * En Gráficos, al abrirse el teclado del sistema el alto disponible bajaba de golpe y la pantalla pasaba al diseño de dos paneles: el campo se
     * volvía a crear, perdía el foco y el teclado se cerraba al instante (hallado en el móvil tras la 17D). El teclado debe seguir abierto.
     */
    @Test
    fun enGraficosElTecladoNoSeCierraAlEscribir() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_graficos").performScrollTo().performClick()
        val campo = regla.onNodeWithTag("grafico_curva_0")
        campo.performScrollTo().performClick()
        val vista = regla.activity.window.decorView
        fun tecladoVisible() = ViewCompat.getRootWindowInsets(vista)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        try {
            regla.waitUntil(5_000) { tecladoVisible() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // se decide abajo
        }
        assumeTrue("el emulador no muestra teclado", tecladoVisible())
        Thread.sleep(2000) // la animación del teclado y el posible cambio de diseño
        regla.waitForIdle()
        assertTrue("el teclado se ha cerrado solo", tecladoVisible())
        val enfocado = regla.onNodeWithTag("grafico_curva_0").fetchSemanticsNode().config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Focused) { false }
        assertTrue("el campo ha perdido el foco", enfocado)
    }
}
