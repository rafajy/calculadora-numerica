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
import es.rafael.calcnumerica.nativa.ui.quimica.CampoQuimica
import es.rafael.calcnumerica.nativa.ui.quimica.EntradaQuimica
import es.rafael.calcnumerica.nativa.ui.quimica.EstadoQuimica
import es.rafael.calcnumerica.nativa.ui.quimica.InterpreteQuimica
import es.rafael.calcnumerica.nativa.ui.quimica.OperacionQuimica
import es.rafael.calcnumerica.nativa.ui.quimica.QuimicaContenido
import es.rafael.calcnumerica.nativa.ui.quimica.SalidaQuimica
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Estequiometría» (fase 21I) en 320×640, 360×780 y horizontal: los formularios, un error y los tres resultados. */
@RunWith(AndroidJUnit4::class)
class QuimicaDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private fun salida(e: EntradaQuimica) = InterpreteQuimica.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun losFormulariosYLosResultadosCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoQuimica())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        QuimicaContenido(estado, {}, {}, {}, {}, AccionGuardar({ "x" }, { _, _, _ -> }), {})
                    }
                }
            }
        }
        val comunes = OperacionQuimica.entries.map { "qu_op_${it.name.lowercase()}" } + listOf("qu_ayuda", "qu_calcular", "qu_ejemplo")
        val largo = EntradaQuimica(reaccion = "KMnO4 + HCl -> KCl + MnCl2 + H2O + Cl2")
        val masa = EntradaQuimica(operacion = OperacionQuimica.MASA_MOLAR, formula = "K4[Fe(CN)6]·3H2O")
        val cant = EntradaQuimica(operacion = OperacionQuimica.CANTIDADES)
        val casos = listOf(
            EstadoQuimica(cant) to comunes + listOf("qu_reaccion", "qu_cantidades", "qu_rendimiento"),
            EstadoQuimica(masa) to comunes + listOf("qu_formula"),
            EstadoQuimica(EntradaQuimica(reaccion = ""), SalidaQuimica.ErrorEntrada(CampoQuimica.REACCION, Motivo.Falta)) to listOf("qu_error_entrada"),
            EstadoQuimica(largo, salida(largo)) to listOf("qu_ecuacion", "qu_balance", "boton_guardar_qu"),
            EstadoQuimica(masa, salida(masa)) to listOf("qu_masa", "qu_composicion", "boton_guardar_qu"),
            EstadoQuimica(cant, salida(cant)) to listOf("qu_ecuacion", "qu_limitante", "qu_avance", "qu_tabla", "boton_guardar_qu"),
            EstadoQuimica(cant, enCurso = true) to listOf("qu_progreso", "qu_cancelar"),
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
                    // la ecuación larga puede partirse en líneas, pero no salirse
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.bottom - b.top > h.dp * 0.8f || (b.top >= dentro.top - 0.5.dp && b.bottom <= dentro.bottom + 0.5.dp))
                }
            }
        }
    }
}
