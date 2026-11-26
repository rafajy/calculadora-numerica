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
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.dominio.EjecutorEjemplos
import es.rafael.calcnumerica.nativa.dominio.Fichas
import es.rafael.calcnumerica.nativa.dominio.PasoAPaso
import es.rafael.calcnumerica.nativa.ui.docente.DocenteContenido
import es.rafael.calcnumerica.nativa.ui.docente.EjecucionEjemplo
import es.rafael.calcnumerica.nativa.ui.docente.EstadoDocente
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del modo docente: la lista y una ficha con su ejemplo y el paso a paso caben en tres tamaños. */
@RunWith(AndroidJUnit4::class)
class DocenteDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun laListaYLaFichaCabenEnTresTamanos() {
        val fichas = Fichas.cargar(InstrumentationRegistry.getInstrumentation().targetContext.resources)
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoDocente(cargando = false, fichas = fichas))
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DocenteContenido(estado, {}, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        fun detalle(id: MetodoId): EstadoDocente {
            val f = fichas.getValue(id)
            val r = EjecutorEjemplos.ejecutar(id, f.ejemplo!!, Contexto(), ContextoLimitado(Limites.Predeterminados))
            return EstadoDocente(cargando = false, fichas = fichas, abierta = id, ejecucion = EjecucionEjemplo.Terminado(r, 3, r.traza?.let { PasoAPaso(it, f.plantilla) }), paso = 1)
        }
        val conPasos = listOf("doc_idea", "doc_formula", "doc_hipotesis", "doc_convergencia", "doc_cuando", "doc_referencia", "doc_ejemplo", "doc_ejecutar",
            "tarjeta_resultado_doc", "doc_paso_numero", "doc_paso_texto", "doc_paso_valores", "doc_paso_primero", "doc_paso_anterior", "doc_paso_siguiente", "doc_paso_ultimo", "doc_ver_tabla")
        val casos = listOf(
            // fase 20D: la lista empieza con los módulos cerrados; uno abierto muestra sus fichas
            EstadoDocente(cargando = false, fichas = fichas) to listOf("doc_buscar", "doc_lista", "doc_area_expr", "doc_area_roots"),
            EstadoDocente(cargando = false, fichas = fichas, abiertas = setOf(Area.EXPR)) to listOf("doc_area_expr", "doc_ficha_evaluar_expresion"),
            detalle(MetodoId.BISECCION) to conPasos,
            // la de fórmula más larga, con un sistema y una tabla de iteraciones ancha
            detalle(MetodoId.OPT_NEWTON) to conPasos,
            detalle(MetodoId.MATRICES_KRON) to listOf("doc_formula", "doc_ejecutar", "tarjeta_resultado_doc"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, etiquetas) in casos) {
                ancho = w
                alto = h
                estado = e
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.abierta ?: "lista"}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    if (e.abierta != null) nodo.performScrollTo()
                    val r = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r", masAltoQueElMarco(r, dentro) || r.top >= dentro.top - 0.5.dp && r.bottom - r.top > 5.dp)
                }
            }
        }
    }
}
