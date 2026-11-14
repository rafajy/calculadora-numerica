package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.ui.edo.EdoContenido
import es.rafael.calcnumerica.nativa.ui.edo.EjemploEdo
import es.rafael.calcnumerica.nativa.ui.edo.EstadoEdo
import es.rafael.calcnumerica.nativa.ui.raices.EstadoRaices
import es.rafael.calcnumerica.nativa.ui.raices.RaicesContenido
import es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.HostTecladoApp
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Fase 18B: con el teclado de la app en un módulo, en 320×640, 360×780 y horizontal, el campo con el foco queda a la vista (por encima del teclado
 * en vertical, a su izquierda en horizontal) y las 42 teclas, las pestañas y la barra caben enteras en la pantalla.
 */
@RunWith(AndroidJUnit4::class)
class TecladoModulosDisenoTest {
    private val regla = createComposeRule()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private fun dentro(b: DpRect, de: DpRect) = b.left >= de.left - 0.5.dp && b.right <= de.right + 0.5.dp && b.top >= de.top - 0.5.dp && b.bottom <= de.bottom + 0.5.dp

    @Test
    fun elCampoConElFocoYElTecladoSeVenEnTresTamanos() = comprobar(listOf("rz_funcion", "rz_max_iter"), emptyList()) {
        RaicesContenido(EstadoRaices(), {}, {}, {}, {}, null, {})
    }

    /** Fase 18C: en las ecuaciones de la EDO la barra lleva también «↵» y «′», y todo cabe en el teclado en los tres tamaños. */
    @Test
    fun laBarraConSaltoYPrimaCabeEnTresTamanos() = comprobar(listOf("ed_ecuaciones"), listOf("teclado_app_salto", "teclado_app_prima")) {
        EdoContenido(EstadoEdo(), {}, {}, {}, { _: EjemploEdo -> }, null, {})
    }

    private fun comprobar(campos: List<String>, botonesExtra: List<String>, contenido: @Composable () -> Unit) {
        val sesion = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    // cada tamaño, una pantalla nueva (como al girar el móvil)
                    key(ancho, alto) {
                        Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                            HostTecladoApp(sesion, pantalla = DpSize(ancho.dp, alto.dp)) { contenido() }
                        }
                    }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) for (campo in campos) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val donde = "$campo en ${w}x$h"
            regla.opcion(campo).performScrollTo().performClick()
            regla.waitUntil(5_000) { regla.onAllNodesWithTag("teclado_app").fetchSemanticsNodes().isNotEmpty() }
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val pantalla = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
            val teclado = regla.onNodeWithTag("teclado_app").getUnclippedBoundsInRoot()
            assertTrue("el teclado se sale de la pantalla: $donde: $teclado", dentro(teclado, pantalla))
            val f = regla.onNodeWithTag(campo).getUnclippedBoundsInRoot()
            assertTrue("el campo no se ve: $donde: $f", dentro(f, pantalla))
            if (w > h) {
                assertTrue("en horizontal el teclado no está a la derecha: $donde", teclado.left >= marco.left + w.dp / 2 - 1.dp)
                assertTrue("el campo queda detrás del teclado: $donde: $f, teclado $teclado", f.right <= teclado.left + 0.5.dp)
            } else {
                assertTrue("el campo queda detrás del teclado: $donde: $f, teclado $teclado", f.bottom <= teclado.top + 0.5.dp)
            }
            for (i in 0 until DisposicionTeclado.FILAS) for (j in 0 until DisposicionTeclado.COLUMNAS) {
                val b = regla.onNode(hasTestTag("tecla_${i}_$j") and hasAnyAncestor(hasTestTag("teclado_app"))).getUnclippedBoundsInRoot()
                assertTrue("la tecla $i,$j se sale del teclado: $donde: $b", dentro(b, teclado))
                assertTrue("la tecla $i,$j es demasiado pequeña: $donde: $b", b.bottom - b.top >= 24.dp && b.right - b.left >= 24.dp)
            }
            for (boton in listOf("teclado_app_android", "teclado_app_siguiente", "teclado_app_ocultar", "familia_todas") + botonesExtra) {
                val b = regla.onNode(hasTestTag(boton) and hasAnyAncestor(hasTestTag("teclado_app"))).getUnclippedBoundsInRoot()
                assertTrue("«$boton» se sale del teclado: $donde: $b", dentro(b, teclado))
            }
            // se oculta antes del siguiente tamaño
            regla.onNodeWithTag("teclado_app_ocultar").performClick()
            regla.waitForIdle()
        }
    }
}
