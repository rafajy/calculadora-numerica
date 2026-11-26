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
import es.rafael.calcnumerica.core.sparse.CompararDispersos
import es.rafael.calcnumerica.core.sparse.Dispersas
import es.rafael.calcnumerica.core.sparse.OpcionesDispersas
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.nativa.ui.dispersos.DispersosContenido
import es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.EstadoDispersos
import es.rafael.calcnumerica.nativa.ui.dispersos.InfoDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.METODOS_DISPERSOS_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.dispersos.SalidaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoEntradaDispersa
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Álgebra dispersa»: cada modo de entrada y cada operación caben en 320×640, 360×780 y horizontal, y las tablas no se salen del ancho. */
@RunWith(AndroidJUnit4::class)
class DispersosDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaModoDeEntradaYCadaOperacionCabenEnTresTamanosConSuTabla() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoDispersos())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        DispersosContenido(estado, {}, {}, {}, {}, null)
                    }
                }
            }
        }
        val a = Dispersas.poisson1D(40).csr!!
        val b = a.multiplicar(DoubleArray(40) { 1.0 })
        val opciones = OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 3000, reinicio = 40, precondicionador = TipoPrecondicionador.ILU0)
        val tablaMetodos = CompararDispersos.metodos(a, b, opciones) as Resultado.Exito<ConSalidas>
        val tablaPrec = CompararDispersos.precondicionadores(MetodoId.SPARSE_PCG, a, b, opciones) as Resultado.Exito<ConSalidas>
        val info = InfoDispersa(40, 40, a.nnz, a.celdas())
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (modo in TipoEntradaDispersa.entries) for (op in METODOS_DISPERSOS_PUBLICOS) {
                ancho = w
                alto = h
                val salida = when {
                    modo == TipoEntradaDispersa.GENERADOR && op == MetodoId.SPARSE_COMPARAR -> SalidaDispersa.Terminada(op, tablaMetodos, 4, info, null)
                    modo == TipoEntradaDispersa.GENERADOR && op == MetodoId.SPARSE_COMPARAR_PREC -> SalidaDispersa.Terminada(op, tablaPrec, 4, info, null)
                    else -> SalidaDispersa.Nada
                }
                estado = EstadoDispersos(EntradaDispersa(operacion = op, tipoEntrada = modo), salida)
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $modo, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val eigs = op == MetodoId.SPARSE_EIGS // fase 23A: sin b, sin precondicionador ni tolerancias; k y σ
                val etiquetas = if (eigs) mutableListOf("dp_operacion", "dp_num_autovalores", "dp_sigma", "dp_eigs_ayuda", "dp_calcular") else mutableListOf("dp_operacion", "dp_tolerancia", "dp_max_iter", "dp_calcular")
                etiquetas += when (modo) {
                    TipoEntradaDispersa.GENERADOR -> listOf("dp_tamano")
                    TipoEntradaDispersa.TRIDIAGONAL -> listOf("dp_n", "dp_inferior", "dp_diagonal", "dp_superior")
                    TipoEntradaDispersa.COO -> listOf("dp_coo", "dp_coo_filas", "dp_coo_columnas")
                    TipoEntradaDispersa.ARCHIVO -> listOf("dp_archivo_ninguno", "dp_archivo_elegir") // con archivo: ImportarMatrizUiTest
                } + "dp_exportar_mtx"
                if (op == MetodoId.SPARSE_COMPARAR_PREC) etiquetas += "dp_metodo_base" else if (!eigs) etiquetas += "dp_prec_ninguno"
                if (op == MetodoId.SPARSE_GMRES || op == MetodoId.SPARSE_COMPARAR) etiquetas += "dp_reinicio"
                if (salida != SalidaDispersa.Nada) etiquetas += listOf("dp_tabla", "dp_info")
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
