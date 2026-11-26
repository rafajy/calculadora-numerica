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
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.MallaSuperficie
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.nativa.ui.graficos3d.EjemploTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.EntradaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.EstadoTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.SalidaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TipoTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TresDContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Gráficos 3D»: superficie y curva caben en 320×640, 360×780 y horizontal con el lienzo, los botones y la tarjeta. */
@RunWith(AndroidJUnit4::class)
class TresDDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun superficieYCurvaCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoTresD())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        TresDContenido(estado, {}, {}, {}, { _: EjemploTresD -> }, { _, _ -> }, {}, {}, null, {})
                    }
                }
            }
        }
        @Suppress("UNCHECKED_CAST")
        val sup = MallaSuperficie.muestrear(FuncionMultivariable { it[0] * it[1] }, -1.0, 1.0, -1.0, 1.0, 20) as Resultado<ConSalidas>
        @Suppress("UNCHECKED_CAST")
        val cur = Curva3D.muestrear(FuncionEscalar { Math.cos(it) }, FuncionEscalar { Math.sin(it) }, FuncionEscalar { it }, 0.0, 6.0, 100) as Resultado<ConSalidas>
        // fase 27G: un toro y un campo para los tipos nuevos
        @Suppress("UNCHECKED_CAST")
        val toro = es.rafael.calcnumerica.core.plot.Superficies3D.parametrica({ u, v -> doubleArrayOf((2 + 0.5 * Math.cos(v)) * Math.cos(u), (2 + 0.5 * Math.cos(v)) * Math.sin(u), 0.5 * Math.sin(v)) }, 0.0, 6.3, 0.0, 6.3, 20, 20, es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)) as Resultado<ConSalidas>
        @Suppress("UNCHECKED_CAST")
        val campo = es.rafael.calcnumerica.core.plot.Superficies3D.campo({ p -> doubleArrayOf(-p[1], p[0], 0.3) }, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0), 4, es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)) as Resultado<ConSalidas>
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (tipo in TipoTresD.entries) {
                ancho = w
                alto = h
                val salida = SalidaTresD.Terminada(tipo.metodo, when (tipo) { TipoTresD.SUPERFICIE -> sup; TipoTresD.CURVA -> cur; TipoTresD.CAMPO -> campo; else -> toro }, 3)
                estado = EstadoTresD(EntradaTresD(tipo = tipo), salida)
                regla.waitForIdle()
                val donde = "${w}x$h, $tipo"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("td_tipo_superficie", "td_tipo_curva", "td_tipo_parametrica", "td_tipo_campo", "seccion_ejemplos", "td_dibujar")
                etiquetas += when (tipo) {
                    TipoTresD.SUPERFICIE -> listOf("td_funcion", "td_x_min", "td_x_max", "td_y_min", "td_y_max", "td_malla")
                    TipoTresD.CURVA -> listOf("td_fx", "td_fy", "td_fz", "td_t0", "td_t1", "td_puntos")
                    TipoTresD.PARAMETRICA -> listOf("td_fx", "td_fy", "td_fz", "td_u0", "td_u1", "td_v0", "td_v1", "td_malla")
                    TipoTresD.REVOLUCION -> listOf("td_funcion", "td_x_min", "td_x_max", "td_malla")
                    TipoTresD.IMPLICITA -> listOf("td_funcion", "td_x_min", "td_y_max", "td_z_min", "td_z_max", "td_malla")
                    TipoTresD.CAMPO -> listOf("td_fx", "td_fy", "td_fz", "td_z_min", "td_z_max", "td_malla")
                }
                etiquetas += listOf("td_lienzo", "td_exportar_png", "td_vista_inicial", "td_acercar", "td_alejar", "tarjeta_resultado_td")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val r = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                }
            }
        }
    }
}
