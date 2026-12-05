package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.enteros.CampoEnteros
import es.rafael.calcnumerica.nativa.ui.enteros.EnterosContenido
import es.rafael.calcnumerica.nativa.ui.enteros.EntradaEnteros
import es.rafael.calcnumerica.nativa.ui.enteros.EstadoEnteros
import es.rafael.calcnumerica.nativa.ui.enteros.InterpreteEnteros
import es.rafael.calcnumerica.nativa.ui.enteros.OperacionEnteros
import es.rafael.calcnumerica.nativa.ui.enteros.SalidaEnteros
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo «Números enteros» (fase 21C) en 320×640, 360×780 y horizontal: los cuatro formularios, un error y los resultados, también con enteros de cientos de cifras. */
@RunWith(AndroidJUnit4::class)
class EnterosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun salida(e: EntradaEnteros) = InterpreteEnteros.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEnteros())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EnterosContenido(estado, {}, {}, {}, {}, AccionGuardar({ "F" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val factorizar = EntradaEnteros(n = "2^67 - 1")
        val grande = EntradaEnteros(n = "2^600 + 3^400 * 7")
        val euclides = EntradaEnteros(operacion = OperacionEnteros.EUCLIDES, a = "2^300 - 1", b = "2^200 + 1")
        val fraccion = EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "pi", terminos = "30")
        val bases = EntradaEnteros(operacion = OperacionEnteros.BASES, numero = "2^200", deBase = "10", aBase = "36").let { it.copy(numero = java.math.BigInteger.ONE.shiftLeft(200).toString()) }
        val comunes = listOf("ne_op_factorizar", "ne_op_euclides", "ne_op_fraccion", "ne_op_bases", "ne_ayuda", "ne_calcular", "ne_ejemplo")
        val casos = listOf(
            EstadoEnteros(factorizar) to comunes + "ne_n",
            EstadoEnteros(euclides) to comunes + listOf("ne_a", "ne_b"),
            EstadoEnteros(fraccion) to comunes + listOf("ne_x", "ne_terminos"),
            EstadoEnteros(bases) to comunes + listOf("ne_numero", "ne_de_base", "ne_a_base"),
            EstadoEnteros(factorizar.copy(n = "12 + x"), SalidaEnteros.ErrorEntrada(CampoEnteros.N, Motivo.Texto("carácter 6: «x» no vale aquí: se esperaba un entero"))) to listOf("ne_error_entrada"),
            EstadoEnteros(factorizar, salida(factorizar)) to listOf("ne_resumen", "ne_pasos", "boton_guardar_ne"),
            EstadoEnteros(grande, salida(grande)) to listOf("ne_resumen", "ne_pasos", "boton_guardar_ne", "ne_no_cabe"),
            EstadoEnteros(euclides, salida(euclides)) to listOf("ne_filas", "boton_guardar_ne", "ne_no_cabe"),
            EstadoEnteros(fraccion, salida(fraccion)) to listOf("ne_nota_double", "ne_convergentes", "boton_guardar_ne"),
            EstadoEnteros(bases, salida(bases)) to listOf("boton_guardar_ne", "ne_no_cabe"),
            EstadoEnteros(factorizar, SalidaEnteros.Interrumpido("Cálculo cancelado"), enCurso = false) to listOf("ne_interrumpido"),
            EstadoEnteros(factorizar, enCurso = true) to listOf("ne_progreso", "ne_cancelar"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                estado = caso.first
                regla.waitForIdle()
                val donde = "${w}x$h, caso $k"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in caso.second) {
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp * 0.8f || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
