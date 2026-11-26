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
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.CampoDirecciones
import es.rafael.calcnumerica.nativa.ui.edo.InterpreteEdo
import es.rafael.calcnumerica.nativa.ui.edo.esCampo
import es.rafael.calcnumerica.nativa.ui.edo.esIntegrador
import es.rafael.calcnumerica.nativa.ui.edo.pideH
import es.rafael.calcnumerica.nativa.ui.edo.pideTolerancia
import es.rafael.calcnumerica.nativa.ui.edo.EdoContenido
import es.rafael.calcnumerica.nativa.ui.edo.EjemploEdo
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.EstadoEdo
import es.rafael.calcnumerica.nativa.ui.edo.METODOS_EDO
import es.rafael.calcnumerica.nativa.ui.edo.PlanEdo
import es.rafael.calcnumerica.nativa.ui.edo.SalidaEdo
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de «EDO de valor inicial»: cada método (y el refinamiento y la comparativa) cabe en 320×640, 360×780 y horizontal con sus campos, eventos, gráficas y tablas. */
@RunWith(AndroidJUnit4::class)
class EdoDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    @Test
    fun cadaMetodoCabeEnTresTamanosConSusCamposLaGraficaYLaTabla() {
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEdo())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EdoContenido(estado, {}, {}, {}, { _: EjemploEdo -> }, null, {})
                    }
                }
            }
        }
        val sistema = SistemaEdo(listOf("x", "x′", "y")) { t, y, dy -> dy[0] = y[1]; dy[1] = -y[0]; dy[2] = y[0] - y[2] + 0 * t }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val metodos = METODOS_EDO.filter { !it.esCampo() } // el campo de direcciones tiene su propia prueba
        // fase 23D: Verlet y Yoshida necesitan un sistema mecánico q″ = a(q)
        val mecanico = SistemaEdo(listOf("x", "x′"), mecanico = true) { _, y, dy -> dy[0] = y[1]; dy[1] = -y[0] }
        val salidas = metodos.associateWith { m ->
            val esMecanico = m == MetodoId.EDO_VERLET || m == MetodoId.EDO_YOSHIDA4
            val plan = PlanEdo(
                m, if (esMecanico) mecanico else sistema, 0.0, 10.0, if (esMecanico) doubleArrayOf(1.0, 0.0) else doubleArrayOf(1.0, 0.0, 0.0),
                OpcionesEdo(paso = 0.01, evento = if (m.esIntegrador()) FuncionEvento { _, y -> y[0] } else null),
                base = MetodoId.EDO_RK4, niveles = 3, esquemas = listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_RK45),
                conservada = if (m.esIntegrador()) FuncionEvento { _, y -> y[0] * y[0] + y[1] * y[1] } else null,
            )
            val r = plan.ejecutar(ctx) as Resultado.Exito<ConSalidas>
            SalidaEdo.Terminada(m, r, 3, plan.presentar(r.valor))
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for (m in metodos) {
                ancho = w
                alto = h
                estado = EstadoEdo(EntradaEdo(metodo = m, ecuaciones = "x'' = -x\ny' = x - y", evento = "x"), checkNotNull(salidas[m]), estados = listOf("x", "x′", "y"))
                regla.waitForIdle()
                regla.abrirOpciones() // fase 16D: las opciones van plegadas
                val donde = "${w}x$h, $m"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ed_metodo", "ed_ayuda", "seccion_ejemplos", "ed_ecuaciones", "ed_iniciales", "ed_t0", "ed_t1", "ed_calcular", "tarjeta_resultado_ed")
                if (m.pideH()) etiquetas += "ed_paso"
                if (m.pideTolerancia()) etiquetas += listOf("ed_rtol", "ed_atol")
                if (Integrador.esAdaptativo(m)) etiquetas += "ed_puntos"
                when {
                    m.esIntegrador() -> etiquetas += listOf("ed_evento", "ed_evento_terminal", "ed_conservada", "ed_pasos", "ed_deriva_maxima", "ed_grafica_deriva", "ed_eventos", "ed_leyenda", "ed_grafica", "ed_fases_x_1", if (m == MetodoId.EDO_VERLET || m == MetodoId.EDO_YOSHIDA4) "ed_fases_y_1" else "ed_fases_y_2", "ed_fases", "ed_tabla")
                    m == MetodoId.EDO_REFINAMIENTO -> etiquetas += listOf("ed_base", "ed_niveles", "ed_refinamiento")
                    else -> etiquetas += listOf("ed_esquemas", "ed_esquema_edo_bdf2", "ed_comparativa")
                }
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

    @Test
    fun elCampoDeDireccionesCabeEnTresTamanosConUnaEcuacionYConUnSistema() {
        // fase 19I: las pendientes (con isoclinas y una trayectoria) y el plano de fases (con equilibrios)
        var ancho by mutableStateOf(320)
        var alto by mutableStateOf(640)
        var estado by mutableStateOf(EstadoEdo())
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) {
                        EdoContenido(estado, {}, {}, {}, { _: EjemploEdo -> }, null, {})
                    }
                }
            }
        }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val m = MetodoId.EDO_CAMPO_DIRECCIONES
        val casos = listOf(
            Triple("y' = y - t", listOf("y"), EntradaEdo(metodo = m, ecuaciones = "y' = y - t", xDesde = "-2", xHasta = "2", yDesde = "-2", yHasta = "3")),
            Triple("x'' = -sin(x) - 0.5*x'", listOf("x", "x′"), EntradaEdo(metodo = m, ecuaciones = "x'' = -sin(x) - 0.5*x'", xDesde = "-4", xHasta = "4")),
        ).map { (_, estados, e) ->
            val plan = checkNotNull(InterpreteEdo.planear(e, Contexto()).first)
            val r = plan.ejecutar(ctx) as Resultado.Exito<ConSalidas>
            val c = checkNotNull(plan.campo)
            val tr = (CampoDirecciones.trayectoria(plan.sistema, c.ventana, 0.0, 1.0, c.tiempo, ctx) as Resultado.Exito).valor
            EstadoEdo(e, SalidaEdo.Terminada(m, r, 3, plan.presentar(r.valor)), estados = estados, trayectorias = listOf(tr))
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((i, caso) in casos.withIndex()) {
                ancho = w
                alto = h
                estado = caso
                regla.waitForIdle()
                val donde = "${w}x$h, caso $i"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                val etiquetas = mutableListOf("ed_metodo", "ed_ayuda", "ed_ecuaciones", "ed_x_desde", "ed_x_hasta", "ed_y_desde", "ed_y_hasta", "ed_malla", "ed_calcular",
                    "tarjeta_resultado_ed", "ed_campo_leyenda", "ed_campo", "ed_trayectorias", "ed_punto", "ed_trazar", "ed_borrar_trayectorias")
                etiquetas += if (i == 0) listOf("ed_isoclinas") else listOf("ed_tiempo", "ed_equilibrio_0", "ed_equilibrio_1", "ed_equilibrio_2")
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
