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
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.multi.IntegralMultiple
import es.rafael.calcnumerica.core.multi.Limite
import es.rafael.calcnumerica.nativa.ui.multiples.EjemploMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.EntradaMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.EstadoMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.MultiplesContenido
import es.rafael.calcnumerica.nativa.ui.multiples.SalidaMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.coordenadasDe
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Integrales múltiples»: dobles y triples en cada sistema de coordenadas caben en 320×640, 360×780 y horizontal con el resultado y las mallas. */
@RunWith(AndroidJUnit4::class)
class MultiplesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaDimensionYSistemaCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoMultiple())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        MultiplesContenido(estado, {}, {}, {}, { _: EjemploMultiple -> }, null, {})
                    }
                }
            }
        }
        val uno = FuncionMultivariable { 1.0 }
        val lim = Limite(FuncionMultivariable { 0.0 }, FuncionMultivariable { 1.0 })
        val doble = IntegralMultiple.integrar(uno, listOf(lim, lim), Coordenadas.CARTESIANAS) as Resultado.Exito
        val triple = IntegralMultiple.integrar(uno, listOf(lim, lim, lim), Coordenadas.CARTESIANAS) as Resultado.Exito
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (d in 2..3) for (c in coordenadasDe(d)) {
                ancho = w
                alto = h
                @Suppress("UNCHECKED_CAST")
                val r = (if (d == 2) doble else triple) as Resultado<ConSalidas>
                estado = EstadoMultiple(EntradaMultiple(dimension = d, coordenadas = c, integrando = "1"), SalidaMultiple.Terminada(if (d == 2) MetodoId.MULTI_DOBLE else MetodoId.MULTI_TRIPLE, r, 3))
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $d, $c"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("mu_ayuda", "seccion_ejemplos", "mu_dim_2", "mu_dim_3", "mu_coord_${c.name.lowercase()}", "mu_jacobiano", "mu_integrando")
                for (j in 0 until d) etiquetas += listOf("mu_inf_$j", "mu_sup_$j")
                etiquetas += listOf("mu_puntos_3", "mu_puntos_5", "mu_tolerancia", "mu_calcular", "tarjeta_resultado_mu", "mu_mallas")
                for (tag in etiquetas) {
                    val nodo = regla.enFormulario(tag)
                    nodo.performScrollTo()
                    val r2 = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $r2", r2.left >= dentro.left - 0.5.dp && r2.right <= dentro.right + 0.5.dp)
                    assertTrue("$tag no cabe en el marco en $donde: $r2", masAltoQueElMarco(r2, dentro) || r2.top >= dentro.top - 0.5.dp && r2.bottom - r2.top > 5.dp)
                }
            }
        }
    }
}
