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
import es.rafael.calcnumerica.core.opt.Bfgs
import es.rafael.calcnumerica.core.opt.CompararOptimizacion
import es.rafael.calcnumerica.core.opt.OpcionesOptimizacion
import es.rafael.calcnumerica.core.opt.ClasificarEstacionario
import es.rafael.calcnumerica.core.opt.CompararRestringida
import es.rafael.calcnumerica.core.opt.Multinicio
import es.rafael.calcnumerica.core.opt.OpcionesMultinicio
import es.rafael.calcnumerica.core.opt.OpcionesPareto
import es.rafael.calcnumerica.core.opt.Pareto
import es.rafael.calcnumerica.core.plot.GraficosOpt
import es.rafael.calcnumerica.nativa.ui.optimizacion.esLineal
import es.rafael.calcnumerica.nativa.ui.optimizacion.esPareto
import es.rafael.calcnumerica.core.opt.ProblemaRestringido
import es.rafael.calcnumerica.core.opt.Sqp
import es.rafael.calcnumerica.nativa.ui.optimizacion.conCotas
import es.rafael.calcnumerica.nativa.ui.optimizacion.conRestricciones
import es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.EstadoOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.METODOS_OPTIMIZACION_PUBLICOS
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionContenido
import es.rafael.calcnumerica.nativa.ui.optimizacion.SalidaOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.esUnaVariable
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «Optimización»: cada operación cabe en 320×640, 360×780 y horizontal, con sus campos, el diagnóstico y la tabla de comparación. */
@RunWith(AndroidJUnit4::class)
class OptimizacionDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaOperacionCabeEnTresTamanosConSusCamposSuDiagnosticoYSuTabla() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoOptimizacion())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        OptimizacionContenido(estado, {}, {}, {}, {}, {}, null)
                    }
                }
            }
        }
        val ros = FuncionMultivariable { v -> 100.0 * (v[1] - v[0] * v[0]) * (v[1] - v[0] * v[0]) + (1.0 - v[0]) * (1.0 - v[0]) }
        val x0 = doubleArrayOf(-1.2, 1.0)
        val comparacion = CompararOptimizacion.de(ros, x0, OpcionesOptimizacion(maxIteraciones = 5000)) as Resultado.Exito<ConSalidas>
        val bfgs = Bfgs.minimizar(ros, x0) as Resultado.Exito<ConSalidas>
        val desigualdad = ProblemaRestringido(
            FuncionMultivariable { (it[0] - 1.0) * (it[0] - 1.0) + (it[1] - 2.0) * (it[1] - 2.0) }, desigualdades = listOf(FuncionMultivariable { it[0] + it[1] - 2.0 }),
            inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY),
        )
        val sqp = Sqp.minimizar(desigualdad, doubleArrayOf(0.0, 0.0)) as Resultado.Exito<ConSalidas>
        val comparacionR = CompararRestringida.de(desigualdad, doubleArrayOf(0.0, 0.0)) as Resultado.Exito<ConSalidas>
        val bfgsR = Bfgs.minimizar(ros, x0) as Resultado.Exito<es.rafael.calcnumerica.core.opt.ResultadoOptimizacion>
        val escenaCurvas = GraficosOpt.curvasConTrayectoria({ x, y -> ros.evaluar(doubleArrayOf(x, y)) }, bfgsR.valor.trayectoria)
        val himmel = FuncionMultivariable { (it[0] * it[0] + it[1] - 11.0).let { a -> a * a } + (it[0] + it[1] * it[1] - 7.0).let { b -> b * b } }
        val multinicio = Multinicio.minimizar(himmel, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), OpcionesMultinicio(arranques = 12)) as Resultado.Exito<ConSalidas>
        val frente = Pareto.epsilonRestriccion(FuncionMultivariable { (it[0] - 1.0) * (it[0] - 1.0) + it[1] * it[1] }, FuncionMultivariable { (it[0] + 1.0) * (it[0] + 1.0) + it[1] * it[1] }, doubleArrayOf(0.0, 1.0), OpcionesPareto(puntos = 9)) as Resultado.Exito<es.rafael.calcnumerica.core.opt.FrenteDePareto>
        val escenaFrente = GraficosOpt.frentePareto(frente.valor.puntos.map { it.f1 to it.f2 })
        val wyndor = es.rafael.calcnumerica.core.opt.ProblemaLineal(
            listOf("x", "y"), doubleArrayOf(3.0, 5.0), maximizar = true,
            restricciones = listOf(
                es.rafael.calcnumerica.core.opt.RestriccionLineal(doubleArrayOf(1.0, 0.0), es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL, 4.0),
                es.rafael.calcnumerica.core.opt.RestriccionLineal(doubleArrayOf(0.0, 2.0), es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL, 12.0),
                es.rafael.calcnumerica.core.opt.RestriccionLineal(doubleArrayOf(3.0, 2.0), es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL, 18.0),
            ),
        )
        val lineal = es.rafael.calcnumerica.core.opt.ProgramacionLineal.resolver(wyndor) as Resultado.Exito<ConSalidas>
        val escenaLineal = GraficosOpt.programacionLineal(wyndor, doubleArrayOf(2.0, 6.0), 36.0)
        val entera = es.rafael.calcnumerica.core.opt.RamificacionYPoda.resolver(es.rafael.calcnumerica.core.opt.ProblemaLineal(wyndor.nombres, wyndor.objetivo, true, wyndor.restricciones, enteras = setOf(0, 1))) as Resultado.Exito<ConSalidas>
        val clasif = ClasificarEstacionario.sinRestricciones(FuncionMultivariable { it[0] * it[0] - it[1] * it[1] }, doubleArrayOf(0.0, 0.0)) as Resultado.Exito<ConSalidas>
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (op in METODOS_OPTIMIZACION_PUBLICOS) {
                ancho = w
                alto = h
                val salida = when (op) {
                    MetodoId.OPT_COMPARAR -> SalidaOptimizacion.Terminada(op, comparacion, 3)
                    MetodoId.OPT_BFGS -> SalidaOptimizacion.Terminada(op, bfgs, 3, escenaCurvas)
                    MetodoId.OPT_MULTINICIO -> SalidaOptimizacion.Terminada(op, multinicio, 3, escenaCurvas)
                    MetodoId.OPT_PARETO_EPSILON -> SalidaOptimizacion.Terminada(op, frente, 3, escenaFrente)
                    MetodoId.OPT_CLASIFICAR -> SalidaOptimizacion.Terminada(op, clasif, 3)
                    MetodoId.OPT_SQP -> SalidaOptimizacion.Terminada(op, sqp, 3)
                    MetodoId.OPT_COMPARAR_RESTRINGIDO -> SalidaOptimizacion.Terminada(op, comparacionR, 3)
                    MetodoId.OPT_PROGRAMACION_LINEAL -> SalidaOptimizacion.Terminada(op, lineal, 3, escenaLineal)
                    MetodoId.OPT_PROGRAMACION_ENTERA -> SalidaOptimizacion.Terminada(op, entera, 3, escenaLineal)
                    else -> SalidaOptimizacion.Nada
                }
                estado = EstadoOptimizacion(EntradaOptimizacion(operacion = op), salida)
                regla.waitForIdle()
                if (!esLineal(op)) regla.abrirOpciones() // fase 16D: las opciones van plegadas (la programación lineal no tiene)
                val donde = "${w}x$h, $op"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ot_operacion", "seccion_ejemplos", "ot_funcion", "ot_calcular")
                if (op != MetodoId.OPT_CLASIFICAR && !esLineal(op) && !es.rafael.calcnumerica.nativa.ui.optimizacion.esGlobal(op)) etiquetas += listOf("ot_tolerancia", "ot_max_iter")
                etiquetas += if (esUnaVariable(op)) listOf("ot_a", "ot_b") else listOf("ot_variables")
                if (!esUnaVariable(op) && !es.rafael.calcnumerica.nativa.ui.optimizacion.enCaja(op) && !esLineal(op)) etiquetas += "ot_punto"
                if (es.rafael.calcnumerica.nativa.ui.optimizacion.esGlobal(op)) etiquetas += "ot_semilla"
                if (esPareto(op)) etiquetas += listOf("ot_funcion2", "ot_puntos")
                if (op == MetodoId.OPT_MULTINICIO) etiquetas += listOf("ot_arranques", "ot_semilla", "ot_minimos", "ot_grafica")
                if (op == MetodoId.OPT_SENSIBILIDAD) etiquetas += listOf("ot_parametro", "ot_p0", "ot_p1", "ot_puntos")
                if (op == MetodoId.OPT_PARETO_EPSILON || op == MetodoId.OPT_BFGS) etiquetas += "ot_grafica"
                if (op == MetodoId.OPT_COMPARAR) etiquetas += "ot_tabla"
                if (op == MetodoId.OPT_BFGS || op == MetodoId.OPT_CLASIFICAR) etiquetas += "ot_clasificacion"
                if (conRestricciones(op)) etiquetas += "ot_restricciones"
                if (conCotas(op)) etiquetas += listOf("ot_inferiores", "ot_superiores")
                if (op == MetodoId.OPT_SQP) etiquetas += "ot_kkt"
                if (op == MetodoId.OPT_COMPARAR_RESTRINGIDO) etiquetas += "ot_tabla_r"
                if (esLineal(op)) etiquetas += listOf("ot_ayuda_lineal", "ot_maximizar", "ot_minimizar", "ot_restricciones", "ot_libres", "ot_lp_restricciones", "ot_lp_restriccion_2", "ot_grafica")
                if (op == MetodoId.OPT_PROGRAMACION_LINEAL) etiquetas += listOf("ot_lp_variables", "ot_lp_variable_1")
                if (op == MetodoId.OPT_PROGRAMACION_ENTERA) etiquetas += listOf("ot_enteras", "ot_max_nodos", "ot_lp_nodos")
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
