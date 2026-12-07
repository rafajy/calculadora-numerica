package es.rafael.calcnumerica.nativa.ui.edoexacta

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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.symbolic.EdoExacta
import es.rafael.calcnumerica.core.symbolic.Simbolico
import es.rafael.calcnumerica.core.symbolic.SolucionEdoExacta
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

val OPERACIONES_EDO_EXACTA: List<MetodoId> = listOf(MetodoId.EDO_EXACTA)

/** El formulario de «EDO exactas» (fase 27C): la ecuación lineal, las variables y las condiciones iniciales opcionales. */
data class EntradaEdoExacta(
    val ecuacion: String = "y'' + y = 0",
    val tiempo: String = "t",
    val incognita: String = "y",
    val t0: String = "0",
    val valores: String = "1, 0",
)

enum class CampoEdoExacta(@StringRes val nombre: Int) { ECUACION(R.string.ee_ecuacion), TIEMPO(R.string.ee_tiempo), INCOGNITA(R.string.ee_incognita), T0(R.string.ee_t0), VALORES(R.string.ee_valores) }

enum class EjemploEdoExacta(@StringRes val nombre: Int, val entrada: EntradaEdoExacta) {
    OSCILADOR(R.string.ee_ej_oscilador, EntradaEdoExacta()),
    DOS_EXPONENCIALES(R.string.ee_ej_dos_exp, EntradaEdoExacta(ecuacion = "y'' - 3*y' + 2*y = 0", t0 = "", valores = "")),
    GAUSSIANA(R.string.ee_ej_gaussiana, EntradaEdoExacta(ecuacion = "y' = -2*t*y", valores = "1")),
    AMORTIGUADO(R.string.ee_ej_amortiguado, EntradaEdoExacta(ecuacion = "y'' + 2*y' + 5*y = 0", valores = "0, 2")),
    RESONANCIA(R.string.ee_ej_resonancia, EntradaEdoExacta(ecuacion = "y'' + y = cos(t)", valores = "0, 0")),
    FACTOR_INTEGRANTE(R.string.ee_ej_factor, EntradaEdoExacta(ecuacion = "y' + y = t", valores = "0")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEdoExacta.queMuestra: Int
    get() = when (this) {
    EjemploEdoExacta.OSCILADOR -> R.string.ee_qm_oscilador
    EjemploEdoExacta.DOS_EXPONENCIALES -> R.string.ee_qm_dos_exponenciales
    EjemploEdoExacta.GAUSSIANA -> R.string.ee_qm_gaussiana
    EjemploEdoExacta.AMORTIGUADO -> R.string.ee_qm_amortiguado
    EjemploEdoExacta.RESONANCIA -> R.string.ee_qm_resonancia
    EjemploEdoExacta.FACTOR_INTEGRANTE -> R.string.ee_qm_factor_integrante
    }


sealed interface SalidaEdoExacta {
    data object Nada : SalidaEdoExacta
    data class ErrorEntrada(val campo: CampoEdoExacta, val motivo: Motivo) : SalidaEdoExacta
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val grafica: PlotScene?, val entrada: EntradaEdoExacta? = null) : SalidaEdoExacta
}

data class EstadoEdoExacta(val entrada: EntradaEdoExacta = EntradaEdoExacta(), val salida: SalidaEdoExacta = SalidaEdoExacta.Nada, val enCurso: Boolean = false)

internal class PlanEdoExacta(val ecuacion: String, val t: String, val y: String, val t0: Double?, val valores: List<Double>, val contexto: Contexto) {
    @Suppress("UNCHECKED_CAST")
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = EdoExacta.resolver(ecuacion, t, y, t0, valores, ctx) as Resultado<ConSalidas>

    /** La solución particular en [t0, t0 + 10] o, sin condiciones, las soluciones fundamentales en [0, 5]. */
    fun grafica(s: SolucionEdoExacta): PlotScene? {
        val curvas = s.particular?.let { listOf(it) } ?: s.base.take(4)
        val x0 = t0 ?: 0.0; val x1 = x0 + (if (t0 != null) 10.0 else 5.0)
        val n = 300
        val xs = DoubleArray(n + 1) { x0 + (x1 - x0) * it / n }
        val lineas = curvas.mapIndexedNotNull { i, e ->
            val f = (CompiladorReal.compilar(Simbolico.aTexto(e), listOf(t), contexto) as? Analizado.Ok)?.valor ?: return@mapIndexedNotNull null
            Polilinea(xs, DoubleArray(n + 1) { f.evaluar(doubleArrayOf(xs[it])).let { v -> if (v.isFinite()) v else Double.NaN } }, Graficos2D.color(i), 2f)
        }
        return if (lineas.isEmpty()) null else PlotScene(lineas, EjeSpec(t), EjeSpec(y))
    }
}

internal object InterpreteEdoExacta {
    class Fallo(val campo: CampoEdoExacta, val motivo: Motivo)

    private val nombre = Regex("[A-Za-z][A-Za-z0-9]*")

    fun planear(e: EntradaEdoExacta, contexto: Contexto): Pair<PlanEdoExacta?, Fallo?> {
        if (e.ecuacion.isBlank()) return null to Fallo(CampoEdoExacta.ECUACION, Motivo.Falta)
        val t = e.tiempo.trim(); val y = e.incognita.trim()
        if (!nombre.matches(t)) return null to Fallo(CampoEdoExacta.TIEMPO, Motivo.Texto("un nombre de letras y cifras"))
        if (!nombre.matches(y) || y == t) return null to Fallo(CampoEdoExacta.INCOGNITA, Motivo.Texto("un nombre distinto del tiempo"))
        val t0 = if (e.t0.isBlank()) null else InterpreteRaices.escalar(e.t0, contexto) ?: return null to Fallo(CampoEdoExacta.T0, Motivo.NoEsNumero)
        val valores = if (e.valores.isBlank()) emptyList() else e.valores.split(',', ';').map { InterpreteRaices.escalar(it.trim(), contexto) ?: return null to Fallo(CampoEdoExacta.VALORES, Motivo.NoEsNumero) }
        if (t0 == null && valores.isNotEmpty()) return null to Fallo(CampoEdoExacta.T0, Motivo.Texto("hace falta t0 para las condiciones iniciales"))
        if (t0 != null && valores.isEmpty()) return null to Fallo(CampoEdoExacta.VALORES, Motivo.Falta)
        return PlanEdoExacta(e.ecuacion, t, y, t0, valores, contexto) to null
    }
}

/** Módulo «EDO exactas» (fase 27C, nivel Avanzado). */
class EdoExactaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEdoExacta())
    val estado: StateFlow<EstadoEdoExacta> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEdoExacta) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploEdoExacta) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("y")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda la solución particular como función de la sesión: y(t) = … */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val s = _estado.value.salida as? SalidaEdoExacta.Terminada ?: return
        val sol = (s.resultado as? Resultado.Exito)?.valor as? SolucionEdoExacta ?: return
        val p = sol.particular ?: return
        val t = s.entrada?.tiempo?.trim() ?: "t"
        viewModelScope.launch { alTerminar(sesion.definir("$nombre($t) = ${Simbolico.aTexto(p)}")) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEdoExacta.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEdoExacta.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEdoExacta.Nada, enCurso = true) }
        val grafica = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx).also { r -> if (r is Resultado.Exito) grafica.set(plan.grafica(r.valor as SolucionEdoExacta)) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaEdoExacta.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, grafica.get(), entrada), enCurso = false) }
        }
    }
}
