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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import es.rafael.calcnumerica.nativa.ui.compleja.ComplejaContenido
import es.rafael.calcnumerica.nativa.ui.compleja.EjemploCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.EstadoCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.InterpreteCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.OperacionCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.SalidaCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.TipoContorno
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Variable compleja» (fase 25C) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class ComplejaDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoCompleja())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        ComplejaContenido(estado, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val casos = EjemploCompleja.entries.map { it.entrada } + EjemploCompleja.CONTORNO_POLO.entrada.copy(tipo = TipoContorno.RECTANGULO) +
            EjemploCompleja.CONTORNO_POLO.entrada.copy(tipo = TipoContorno.PARAMETRICO)
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteCompleja.planear(e, Contexto())
            val r = plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
            e to SalidaCompleja.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.dibujar(it.valor) }, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoCompleja(e, s)
                regla.waitForIdle()
                val op = e.operacion
                val donde = "${w}x$h, $op, ${e.tipo}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("vc_operaciones", "enlace_ficha", "vc_funcion", "vc_vx0", "vc_vx1", "vc_vy0", "vc_vy1", "vc_calcular", "vc_grafica_coloreado", "tarjeta_resultado_vc")
                if (op.usaContorno) {
                    etiquetas += "vc_tipos"
                    etiquetas += when (e.tipo) {
                        TipoContorno.CIRCULO -> listOf("vc_centro", "vc_radio")
                        TipoContorno.RECTANGULO -> listOf("vc_x0", "vc_x1", "vc_y0", "vc_y1")
                        TipoContorno.PARAMETRICO -> listOf("vc_curva", "vc_t_a", "vc_t_b")
                    }
                }
                if (op == OperacionCompleja.RESIDUO) etiquetas += listOf("vc_punto", "vc_orden")
                if (op == OperacionCompleja.INTEGRAL_REAL) etiquetas += "vc_r"
                if (op == OperacionCompleja.CEROS_POLOS) etiquetas += "vc_puntos"
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                }
            }
        }
    }
}
