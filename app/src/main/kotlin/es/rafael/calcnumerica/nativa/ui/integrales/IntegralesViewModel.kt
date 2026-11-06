package es.rafael.calcnumerica.nativa.ui.integrales

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosInteg
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.quad.GaussKronrodAdaptativo
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.Integral
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.quad.Romberg
import es.rafael.calcnumerica.core.quad.SimpsonAdaptativo
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Los métodos de integración en el orden del menú: el adaptativo de Gauss-Kronrod primero (es el recomendado). */
internal val METODOS_INTEGRACION: List<MetodoId> = listOf(
    MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_ROMBERG,
    MetodoId.INTEG_GAUSS_LEGENDRE5, MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_TRAPECIO,
    MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO,
)

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaInteg(
    val metodo: MetodoId = MetodoId.INTEG_GK_ADAPTATIVO,
    val funcion: String = "",
    val a: String = "",
    val b: String = "",
    val n: String = "8",
    val tolAbs: String = "0",
    val tolRel: String = "1e-10",
    val maxSubdivisiones: String = "20000",
    val niveles: String = "15",
)

enum class CampoInteg(@StringRes val nombre: Int) {
    FUNCION(R.string.ig_campo_funcion), A(R.string.ig_campo_a), B(R.string.ig_campo_b), N(R.string.ig_campo_n),
    TOL_ABS(R.string.rz_campo_tol_abs), TOL_REL(R.string.rz_campo_tol_rel), MAX_SUB(R.string.ig_campo_max_sub), NIVELES(R.string.ig_campo_niveles),
}

class GraficoInteg(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaInteg {
    data object Nada : SalidaInteg
    data class ErrorEntrada(val campo: CampoInteg, val motivo: Motivo) : SalidaInteg
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoInteg>) : SalidaInteg
}

data class EstadoInteg(val entrada: EntradaInteg = EntradaInteg(), val salida: SalidaInteg = SalidaInteg.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanInteg(
    val metodo: MetodoId,
    val f: FuncionEscalar,
    val a: Double,
    val b: Double,
    val n: Int,
    val parametros: ParametrosIntegral,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<Integral> = when (metodo) {
        MetodoId.INTEG_SIMPSON_ADAPTATIVO -> SimpsonAdaptativo.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_ROMBERG -> Romberg.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_GK_ADAPTATIVO -> GaussKronrodAdaptativo.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_GK_GLOBAL -> GaussKronrodGlobal.integrar(f, a, b, parametros, ctx)
        else -> Compuestas.integrar(metodo, f, a, b, n, ctx)
    }
}

internal object InterpreteInteg {
    class Fallo(val campo: CampoInteg, val motivo: Motivo)

    private class FalloCampo(val campo: CampoInteg, val motivo: Motivo) : RuntimeException(null, null, false, false)

    fun planear(e: EntradaInteg, contexto: Contexto): Pair<PlanInteg?, Fallo?> {
        try {
            val usa = e.metodo.parametros
            fun numero(campo: CampoInteg, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoInteg, texto: String): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
            }
            if (e.funcion.isBlank()) throw FalloCampo(CampoInteg.FUNCION, Motivo.Falta)
            val f = InterpreteRaices.compilar(e.funcion, contexto) ?: throw FalloCampo(CampoInteg.FUNCION, InterpreteRaices.motivoDeCompilacion(e.funcion, contexto))
            val a = numero(CampoInteg.A, e.a)
            val b = numero(CampoInteg.B, e.b)
            val n = if (ParametroId.NUM_SUBINTERVALOS in usa) {
                val n = entero(CampoInteg.N, e.n)
                if (n < 1) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser al menos 1"))
                when (e.metodo) {
                    MetodoId.INTEG_SIMPSON_13 -> if (n % 2 != 0) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser par (Simpson 1/3 toma los puntos de dos en dos subintervalos)"))
                    MetodoId.INTEG_SIMPSON_38 -> if (n % 3 != 0) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser múltiplo de 3 (Simpson 3/8 toma los puntos de tres en tres subintervalos)"))
                    else -> Unit
                }
                if (n > Compuestas.N_MAXIMO) throw FalloCampo(CampoInteg.N, Motivo.Texto("como máximo ${Compuestas.N_MAXIMO}"))
                n
            } else 1
            val tolerancias = ParametroId.TOLERANCIA_RELATIVA in usa
            val tolAbs = if (tolerancias) numero(CampoInteg.TOL_ABS, e.tolAbs) else 0.0
            val tolRel = if (tolerancias) numero(CampoInteg.TOL_REL, e.tolRel) else 1e-10
            val maxSub = if (ParametroId.MAX_SUBDIVISIONES in usa) entero(CampoInteg.MAX_SUB, e.maxSubdivisiones) else 20_000
            val niveles = if (ParametroId.NIVELES_RICHARDSON in usa) entero(CampoInteg.NIVELES, e.niveles) else 15
            val parametros = ParametrosIntegral(tolAbs, tolRel, maxSub, niveles)
            parametros.problema()?.let { throw FalloCampo(campoDe(it), Motivo.Texto(it.motivo)) }
            return PlanInteg(e.metodo, f, a, b, n, parametros) to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }

    private fun campoDe(e: ErrorNumerico.ParametroInvalido) = when {
        "absoluta" in e.parametro -> CampoInteg.TOL_ABS
        "relativa" in e.parametro -> CampoInteg.TOL_REL
        "subdivisiones" in e.parametro -> CampoInteg.MAX_SUB
        else -> CampoInteg.NIVELES
    }
}

/** Módulo Integrales 1D (SPEC §6): valida el formulario, calcula en segundo plano (cancelable) y prepara las gráficas. */
class IntegralesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoInteg())
    val estado: StateFlow<EstadoInteg> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaInteg) = _estado.update { it.copy(entrada = entrada) }

    /** Un ejemplo: ∫₀¹ e^(−x²) dx = 0,7468241328124270 (con n adecuado a la regla elegida). */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(e.copy(funcion = "exp(-x^2)", a = "0", b = "1", n = if (e.metodo == MetodoId.INTEG_SIMPSON_38) "9" else "8"))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("integral")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteInteg.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaInteg.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaInteg.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, Limites.Predeterminados, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaInteg.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanInteg, r: Resultado<ConSalidas>): List<GraficoInteg> {
        val integral = (r as? Resultado.Exito<*>)?.valor as? Integral
        // en una regla compuesta, la «partición» son sus n subintervalos (si caben)
        val bordes = integral?.bordes?.takeIf { it.isNotEmpty() }
            ?: if (integral != null && plan.n in 1..150 && plan.metodo != MetodoId.INTEG_ROMBERG) DoubleArray(plan.n + 1) { plan.a + (plan.b - plan.a) * it / plan.n } else DoubleArray(0)
        return listOfNotNull(
            GraficosInteg.convergencia(plan.metodo, r.traza)?.let { GraficoInteg(R.string.ig_grafica_convergencia, it, "ig_grafica_convergencia") },
            GraficosInteg.funcion(plan.f, plan.a, plan.b, bordes)?.let { GraficoInteg(R.string.ig_grafica_funcion, it, "ig_grafica_funcion") },
        )
    }
}
