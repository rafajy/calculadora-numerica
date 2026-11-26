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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.GraficosEstad
import es.rafael.calcnumerica.core.stats.Descriptiva
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.ui.estadistica.CampoEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.EntradaEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.EstadisticaContenido
import es.rafael.calcnumerica.nativa.ui.estadistica.EstadoEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.GraficoEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.OperacionEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.SalidaEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.campos
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño del módulo Estadística (fase 17C): cada operación y distribución, con y sin resultado, cabe en 320×640, 360×780 y horizontal. */
@RunWith(AndroidJUnit4::class)
class EstadisticaDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private val etiquetaDe = mapOf(
        CampoEstad.DATOS to "st_datos", CampoEstad.DATOS2 to "st_datos2", CampoEstad.A to "st_a", CampoEstad.B to "st_b", CampoEstad.X to "st_x", CampoEstad.P to "st_p",
        CampoEstad.NIVEL to "st_nivel", CampoEstad.MU0 to "st_mu0", CampoEstad.EXITOS to "st_exitos", CampoEstad.N to "st_n", CampoEstad.ESPERADOS to "st_esperados",
        CampoEstad.C to "st_c", CampoEstad.REPLICAS to "st_replicas", CampoEstad.SEMILLA to "st_semilla",
        CampoEstad.TABLA to "st_tabla", CampoEstad.COLUMNA_Y to "st_columna_y", CampoEstad.COLUMNAS_X to "st_columnas_x", CampoEstad.GRUPOS to "st_grupos",
    )

    @Test
    fun cadaOperacionCabeEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEstad())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EstadisticaContenido(estado, {}, {}, {}, {}, {}, null, {})
                    }
                }
            }
        }
        val datos = doubleArrayOf(2.5, 3.1, 4.7, 1.8, 3.3, 5.2, 2.9, 4.1, 3.8, 6.0, 2.2, 3.6)
        val desc = Descriptiva.de(datos)
        val hist = GraficoEstad(es.rafael.calcnumerica.nativa.R.string.st_grafica_histograma, GraficosEstad.histograma((desc as Resultado.Exito).valor.histograma)!!, "st_grafica_histograma")
        @Suppress("UNCHECKED_CAST")
        val conResultado = SalidaEstad.Terminada(OperacionEstad.DESCRIPTIVA, desc as Resultado<ConSalidas>, 2, listOf(hist))
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in OperacionEstad.entries) for (dist in if (op == OperacionEstad.DISTRIBUCION) TipoDistribucion.entries else if (op == OperacionEstad.QQ) listOf(TipoDistribucion.HIPERGEOMETRICA) else listOf(TipoDistribucion.NORMAL)) {
                for (salida in listOf(SalidaEstad.Nada, if (op == OperacionEstad.DESCRIPTIVA) conResultado else SalidaEstad.Nada)) {
                    ancho = w
                    alto = h
                    estado = EstadoEstad(EntradaEstad(operacion = op, distribucion = dist), salida)
                    regla.waitForIdle()
                    val donde = "${w}x$h, $op, $dist, ${salida::class.simpleName}"
                    val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                    val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                    val etiquetas = op.campos(dist).map { etiquetaDe.getValue(it) } + listOf("st_op_${op.name.lowercase()}", "st_ayuda", "st_calcular", "st_ejemplo", "st_pestana_una", "st_pestana_varias") +
                        (if (op == OperacionEstad.DISTRIBUCION || op == OperacionEstad.QQ) listOf("st_dist_${dist.name.lowercase()}") else emptyList()) +
                        (if (op == OperacionEstad.BOOTSTRAP) listOf("st_est_mediana") else emptyList()) +
                        (if (salida !== SalidaEstad.Nada) listOf("tarjeta_resultado_st", "st_grafica_histograma") else emptyList())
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

    /** Fase 21J: los resultados de «Varias variables» (tablas con nombre y su gráfica) caben, con los datos de los ejemplos. */
    @Test
    fun losResultadosDeVariasVariablesCabenEnTresTamanos() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEstad())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EstadisticaContenido(estado, {}, {}, {}, {}, {}, null, {}, onImportarCsv = {})
                    }
                }
            }
        }
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = es.rafael.calcnumerica.nativa.ui.estadistica.EstadisticaViewModel(sesion)
        val salidas = OperacionEstad.entries.filter { it.varias || it in setOf(OperacionEstad.MANN_WHITNEY, OperacionEstad.WILCOXON, OperacionEstad.BOOTSTRAP, OperacionEstad.QQ) }.associateWith { op ->
            vm.cambiar(EntradaEstad(operacion = op))
            vm.ejemplo()
            vm.calcular()
            kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEstad.Terminada } } }
        }
        val propias = mapOf(
            OperacionEstad.REGRESION to listOf("st_tabla_coeficientes", "st_resumen_regresion", "st_conclusion", "st_grafica_residuos"),
            OperacionEstad.CORRELACION to listOf("st_tabla_correlaciones", "st_grafica_dispersion"),
            OperacionEstad.ANOVA to listOf("st_tabla_anova", "st_tabla_grupos", "st_resumen_anova", "st_conclusion", "st_grafica_grupos"),
            OperacionEstad.KRUSKAL_WALLIS to listOf("st_tipo_p", "st_conclusion", "st_grafica_grupos"),
            OperacionEstad.MANN_WHITNEY to listOf("st_tipo_p", "st_conclusion"),
            OperacionEstad.WILCOXON to listOf("st_tipo_p", "st_conclusion"),
            OperacionEstad.BOOTSTRAP to listOf("st_est_mediana", "st_grafica_bootstrap"),
            OperacionEstad.QQ to listOf("st_dist_normal", "st_grafica_qq"),
        )
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((op, e) in salidas) {
                ancho = w
                alto = h
                estado = e
                regla.waitForIdle()
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in op.campos(e.entrada.distribucion).map { etiquetaDe.getValue(it) } + listOfNotNull(if (op.varias) "st_importar_csv" else null, "tarjeta_resultado_st") + propias.getValue(op)) {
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
