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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.ui.programas.EjemploProgramas
import es.rafael.calcnumerica.nativa.ui.programas.EstadoProgramas
import es.rafael.calcnumerica.nativa.ui.programas.InterpreteProgramas
import es.rafael.calcnumerica.nativa.ui.programas.SalidaProgramas
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Programas» (fase 27J) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos, su dibujo y su resultado. */
@RunWith(AndroidJUnit4::class)
class ProgramasDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaEjemploYSuResultadoCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoProgramas())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        es.rafael.calcnumerica.nativa.ui.programas.ProgramasContenido(estado, listOf(es.rafael.calcnumerica.nativa.ui.programas.EjemploProgramas.FACTORIAL.entrada.fuente), es.rafael.calcnumerica.nativa.ui.programas.AccionesProgramas(), null, {})
                    }
                }
            }
        }
        val casos = EjemploProgramas.entries.map { it.entrada }
        val salidas = casos.map { e ->
            val (plan, _) = InterpreteProgramas.planear(e.copy(pasoAPaso = true), Contexto())
            val r = es.rafael.calcnumerica.core.common.ejecutarProtegido(es.rafael.calcnumerica.core.common.Trabajo { c -> plan!!.ejecutar(c) }, ContextoLimitado(Limites.Predeterminados.copy(maxEvaluaciones = 100_000)))
            e to SalidaProgramas.Terminada(r, 7, e)
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((e, s) in salidas) {
                ancho = w
                alto = h
                estado = EstadoProgramas(e, s)
                regla.waitForIdle()
                val donde = "${w}x$h, ${e.argumentos}"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("pg_guardado_0", "pg_fuente", "pg_guardar", "pg_argumentos", "pg_paso_a_paso", "enlace_ficha", "pg_calcular", "tarjeta_resultado_pg")
                if (s.resultado is Resultado.Exito) etiquetas += listOf("pg_valor", "pg_traza")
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
