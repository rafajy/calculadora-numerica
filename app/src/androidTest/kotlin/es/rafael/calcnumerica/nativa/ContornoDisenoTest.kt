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
import es.rafael.calcnumerica.core.bvp.Condicion
import es.rafael.calcnumerica.core.bvp.EcuacionLineal
import es.rafael.calcnumerica.core.bvp.ProblemaContorno
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.nativa.ui.contorno.ContornoContenido
import es.rafael.calcnumerica.nativa.ui.contorno.EjemploContorno
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaCondicion
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaContorno
import es.rafael.calcnumerica.nativa.ui.contorno.EstadoContorno
import es.rafael.calcnumerica.nativa.ui.contorno.METODOS_CONTORNO
import es.rafael.calcnumerica.nativa.ui.contorno.PlanContorno
import es.rafael.calcnumerica.nativa.ui.contorno.SalidaContorno
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Problemas de contorno»: los dos métodos y los tres tipos de condición caben en 320×640, 360×780 y horizontal con la gráfica y la tabla. */
@RunWith(AndroidJUnit4::class)
class ContornoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun losDosMetodosYLasCondicionesCabenEnTresTamanosConGraficaYTabla() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoContorno())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ContornoContenido(estado, {}, {}, {}, { _: EjemploContorno -> }, null, {})
                    }
                }
            }
        }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val problema = ProblemaContorno(0.0, 1.0, Condicion.dirichlet(0.0), Condicion.robin(1.0, 1.0, 2.0))
        val salidas = METODOS_CONTORNO.associateWith { m ->
            val plan = PlanContorno(m, problema, 50, doubleArrayOf(0.5), sistema = SistemaEdo(listOf("y", "y′")) { _, _, d -> d[0] = 0.0; d[1] = 0.0 }.let { s -> SistemaEdo(s.nombres) { _, v, d -> d[0] = v[1]; d[1] = 0.0 } }, ecuacion = EcuacionLineal({ 0.0 }, { 0.0 }, { 0.0 }))
            @Suppress("UNCHECKED_CAST")
            val r = plan.ejecutar(ctx) as Resultado.Exito<es.rafael.calcnumerica.core.bvp.SolucionContorno>
            SalidaContorno.Terminada(m, r as Resultado<ConSalidas>, 3, plan.presentar(r.valor))
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (m in METODOS_CONTORNO) {
                for (tipo in TipoCondicion.entries) {
                    ancho = w
                    alto = h
                    estado = EstadoContorno(EntradaContorno(metodo = m, izquierda = EntradaCondicion(tipo, valor = "0"), derecha = EntradaCondicion(TipoCondicion.ROBIN, gamma = "2")), checkNotNull(salidas[m]))
                    regla.waitForIdle()
                    regla.abrirOpciones() // fase 16D: las opciones van plegadas
                    val donde = "${w}x$h, $m, $tipo"
                    val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                    val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                    val etiquetas = mutableListOf("ct_metodo_bvp_diferencias", "ct_metodo_bvp_disparo", "ct_ayuda", "seccion_ejemplos", "ct_a", "ct_b", "ct_a_cond_robin", "ct_b_cond_cy", "ct_b_cond_cd", "ct_b_cond_gamma", "ct_n", "ct_evaluar", "ct_calcular")
                    etiquetas += if (m == MetodoId.BVP_DISPARO) listOf("ct_g", "ct_rtol", "ct_estimacion") else listOf("ct_p", "ct_q", "ct_r")
                    etiquetas += if (tipo == TipoCondicion.ROBIN) listOf("ct_a_cond_cy", "ct_a_cond_gamma") else listOf("ct_a_cond_valor")
                    etiquetas += listOf("tarjeta_resultado_ct", "ct_leyenda", "ct_grafica", "ct_tabla")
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
}
