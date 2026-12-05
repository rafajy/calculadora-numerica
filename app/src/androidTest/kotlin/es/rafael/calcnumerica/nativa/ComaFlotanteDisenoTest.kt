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
import es.rafael.calcnumerica.nativa.ui.comaflotante.CampoComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.ComaFlotanteContenido
import es.rafael.calcnumerica.nativa.ui.comaflotante.DemoComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.EntradaComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.EstadoComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.InterpreteComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.SalidaComaFlotante
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del laboratorio de coma flotante (fase 21D) en 320×640, 360×780 y horizontal: los tres formularios, un error y los resultados (también MIN_VALUE, con 751 cifras). */
@RunWith(AndroidJUnit4::class)
class ComaFlotanteDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun salida(e: EntradaComaFlotante) = InterpreteComaFlotante.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoComaFlotante())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ComaFlotanteContenido(estado, {}, {}, {}, {}, AccionGuardar({ "x" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val base = EntradaComaFlotante()
        val decimal = base.conDemo(DemoComaFlotante.DECIMAL)
        val cancelacion = base.conDemo(DemoComaFlotante.CANCELACION)
        val suma = base.conDemo(DemoComaFlotante.SUMA).copy(n = "1000")
        val minimo = base.copy(x = "0x0000000000000001", y = "")
        val comunes = listOf("cf_demo_decimal", "cf_demo_cancelacion", "cf_demo_suma", "cf_demo_subnormales", "cf_op_numero", "cf_op_formulas", "cf_op_suma", "cf_ayuda", "cf_calcular")
        val casos = listOf(
            EstadoComaFlotante(decimal) to comunes + listOf("cf_x", "cf_y"),
            EstadoComaFlotante(cancelacion) to comunes + listOf("cf_f1", "cf_f2", "cf_referencia", "cf_punto", "cf_desde", "cf_hasta", "cf_puntos", "cf_escala_log", "cf_escala_lineal"),
            EstadoComaFlotante(suma) to comunes + listOf("cf_termino", "cf_n"),
            EstadoComaFlotante(decimal.copy(x = "0x3FB9"), SalidaComaFlotante.ErrorEntrada(CampoComaFlotante.X, Motivo.Texto("tras 0x van 16 cifras hexadecimales (los 64 bits)"))) to listOf("cf_error_entrada"),
            EstadoComaFlotante(decimal, salida(decimal)) to listOf("cf_x_bits", "cf_x_clase", "cf_x_exponente", "cf_distancia", "boton_guardar_cf"),
            EstadoComaFlotante(minimo, salida(minimo)) to listOf("cf_x_bits", "cf_x_clase", "boton_guardar_cf"),
            EstadoComaFlotante(cancelacion, salida(cancelacion)) to listOf("cf_en_punto", "cf_kappa", "cf_grafica", "boton_guardar_cf"),
            EstadoComaFlotante(suma, salida(suma)) to listOf("cf_sumas", "boton_guardar_cf"),
            EstadoComaFlotante(decimal, SalidaComaFlotante.Interrumpido("Cálculo cancelado")) to listOf("cf_interrumpido"),
            EstadoComaFlotante(suma, enCurso = true) to listOf("cf_progreso", "cf_cancelar"),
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
