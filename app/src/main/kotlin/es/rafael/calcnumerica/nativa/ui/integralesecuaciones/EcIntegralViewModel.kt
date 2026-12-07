package es.rafael.calcnumerica.nativa.ui.integralesecuaciones

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.quad.EcuacionesIntegrales
import es.rafael.calcnumerica.core.quad.SolucionIntegral
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

enum class OperacionEcIntegral(@StringRes val nombre: Int, val metodo: MetodoId) {
    FREDHOLM(R.string.ei_op_fredholm, MetodoId.INTEGRAL_FREDHOLM),
    VOLTERRA(R.string.ei_op_volterra, MetodoId.INTEGRAL_VOLTERRA),
    VALORES(R.string.ei_op_valores, MetodoId.INTEGRAL_VALORES_NUCLEO),
}

val OPERACIONES_EC_INTEGRAL: List<MetodoId> = OperacionEcIntegral.entries.map { it.metodo }

/** El formulario de «Ecuaciones integrales» (fase 27D): u(x) = f(x) + λ∫K(x, t)u(t) dt en [a, b] (o [a, x]). */
data class EntradaEcIntegral(
    val operacion: OperacionEcIntegral = OperacionEcIntegral.FREDHOLM,
    val f: String = "x",
    val nucleo: String = "x*t",
    val lambda: String = "1",
    val a: String = "0",
    val b: String = "1",
    val cuantos: String = "5",
)

enum class CampoEcIntegral(@StringRes val nombre: Int) { F(R.string.ei_f), NUCLEO(R.string.ei_nucleo), LAMBDA(R.string.ei_lambda), A(R.string.ei_a), B(R.string.ei_b), CUANTOS(R.string.ei_cuantos) }

enum class EjemploEcIntegral(@StringRes val nombre: Int, val entrada: EntradaEcIntegral) {
    DEGENERADO(R.string.ei_ej_degenerado, EntradaEcIntegral()),
    SUAVE(R.string.ei_ej_suave, EntradaEcIntegral(f = "exp(x) - (exp(x + 1) - 1)/(x + 1)", nucleo = "exp(x*t)")),
    EXPONENCIAL(R.string.ei_ej_exponencial, EntradaEcIntegral(operacion = OperacionEcIntegral.VOLTERRA, f = "1", nucleo = "1")),
    OSCILADOR(R.string.ei_ej_oscilador, EntradaEcIntegral(operacion = OperacionEcIntegral.VOLTERRA, f = "sin(x)", nucleo = "x - t", lambda = "-1", b = "2")),
    GREEN(R.string.ei_ej_green, EntradaEcIntegral(operacion = OperacionEcIntegral.VALORES, nucleo = "min(x,t)*(1 - max(x,t))")),
    SENO(R.string.ei_ej_seno, EntradaEcIntegral(f = "x", nucleo = "sin(x)*sin(t)", lambda = "0.5")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEcIntegral.queMuestra: Int
    get() = when (this) {
    EjemploEcIntegral.DEGENERADO -> R.string.ei_qm_degenerado
    EjemploEcIntegral.SUAVE -> R.string.ei_qm_suave
    EjemploEcIntegral.EXPONENCIAL -> R.string.ei_qm_exponencial
    EjemploEcIntegral.OSCILADOR -> R.string.ei_qm_oscilador
    EjemploEcIntegral.GREEN -> R.string.ei_qm_green
    EjemploEcIntegral.SENO -> R.string.ei_qm_seno
    }


sealed interface SalidaEcIntegral {
    data object Nada : SalidaEcIntegral
    data class ErrorEntrada(val campo: CampoEcIntegral, val motivo: Motivo) : SalidaEcIntegral
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val grafica: PlotScene?, val entrada: EntradaEcIntegral? = null) : SalidaEcIntegral
}

data class EstadoEcIntegral(val entrada: EntradaEcIntegral = EntradaEcIntegral(), val salida: SalidaEcIntegral = SalidaEcIntegral.Nada, val enCurso: Boolean = false)

internal class PlanEcIntegral(val op: OperacionEcIntegral, val f: String, val k: String, val lambda: Double, val a: Double, val b: Double, val cuantos: Int, val contexto: Contexto) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (op) {
        OperacionEcIntegral.FREDHOLM -> EcuacionesIntegrales.fredholm(f, k, lambda, a, b, contexto, ctx)
        OperacionEcIntegral.VOLTERRA -> EcuacionesIntegrales.volterra(f, k, lambda, a, b, contexto, ctx)
        OperacionEcIntegral.VALORES -> EcuacionesIntegrales.valoresCaracteristicos(k, a, b, cuantos, contexto, ctx)
    }

    fun grafica(v: ConSalidas): PlotScene? {
        val s = v as? SolucionIntegral ?: return null
        return PlotScene(listOf(Polilinea(s.xs, s.ys, Graficos2D.color(0), 2f)), EjeSpec("x"), EjeSpec("u"))
    }
}

internal object InterpreteEcIntegral {
    class Fallo(val campo: CampoEcIntegral, val motivo: Motivo)

    fun planear(e: EntradaEcIntegral, contexto: Contexto): Pair<PlanEcIntegral?, Fallo?> {
        val valores = e.operacion == OperacionEcIntegral.VALORES
        if (!valores && e.f.isBlank()) return null to Fallo(CampoEcIntegral.F, Motivo.Falta)
        if (e.nucleo.isBlank()) return null to Fallo(CampoEcIntegral.NUCLEO, Motivo.Falta)
        val lambda = if (valores) 1.0 else InterpreteRaices.escalar(e.lambda, contexto) ?: return null to Fallo(CampoEcIntegral.LAMBDA, Motivo.NoEsNumero)
        val a = InterpreteRaices.escalar(e.a, contexto) ?: return null to Fallo(CampoEcIntegral.A, Motivo.NoEsNumero)
        val b = InterpreteRaices.escalar(e.b, contexto) ?: return null to Fallo(CampoEcIntegral.B, Motivo.NoEsNumero)
        if (!(a < b)) return null to Fallo(CampoEcIntegral.B, Motivo.Texto("mayor que a"))
        val cuantos = if (!valores) 5 else e.cuantos.trim().toIntOrNull()?.takeIf { it in 1..50 } ?: return null to Fallo(CampoEcIntegral.CUANTOS, Motivo.Texto("un entero entre 1 y 50"))
        return PlanEcIntegral(e.operacion, e.f, e.nucleo, lambda, a, b, cuantos, contexto) to null
    }
}

/** Módulo «Ecuaciones integrales» (fase 27D, nivel Avanzado). */
class EcIntegralViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEcIntegral())
    val estado: StateFlow<EstadoEcIntegral> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEcIntegral) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.EC_INTEGRAL)?.let { m -> OperacionEcIntegral.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploEcIntegral) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("u")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEcIntegral.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEcIntegral.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEcIntegral.Nada, enCurso = true) }
        val grafica = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx).also { r -> if (r is Resultado.Exito) grafica.set(plan.grafica(r.valor)) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaEcIntegral.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, grafica.get(), entrada), enCurso = false) }
        }
    }
}
