package es.rafael.calcnumerica.nativa.ui.primitivas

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
import es.rafael.calcnumerica.core.symbolic.Integrar
import es.rafael.calcnumerica.core.symbolic.PrimitivaSimbolica
import es.rafael.calcnumerica.core.symbolic.Supuestos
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

val OPERACIONES_PRIMITIVAS: List<MetodoId> = listOf(MetodoId.SIMB_PRIMITIVA)

/** El formulario de «Primitivas» (fase 27B): f, la variable, si es positiva y los límites opcionales de la integral definida. */
data class EntradaPrimitiva(
    val funcion: String = "x*exp(x)",
    val variable: String = "x",
    val positiva: Boolean = false,
    val a: String = "0",
    val b: String = "1",
)

enum class CampoPrimitiva(@StringRes val nombre: Int) { FUNCION(R.string.pri_funcion), VARIABLE(R.string.pri_variable), A(R.string.pri_a), B(R.string.pri_b) }

enum class EjemploPrimitiva(@StringRes val nombre: Int, val entrada: EntradaPrimitiva) {
    PARTES(R.string.pri_ej_partes, EntradaPrimitiva()),
    ATAN(R.string.pri_ej_atan, EntradaPrimitiva(funcion = "1/(1 + x^2)")),
    SENO2(R.string.pri_ej_seno2, EntradaPrimitiva(funcion = "sin(x)^2", a = "0", b = "pi")),
    SUSTITUCION(R.string.pri_ej_sustitucion, EntradaPrimitiva(funcion = "x*exp(x^2)")),
    RACIONAL(R.string.pri_ej_racional, EntradaPrimitiva(funcion = "(x^3 + 2)/((x - 1)^2*(x^2 + 1))", a = "2", b = "3")),
    NO_ELEMENTAL(R.string.pri_ej_no_elemental, EntradaPrimitiva(funcion = "exp(x^2)")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploPrimitiva.queMuestra: Int
    get() = when (this) {
    EjemploPrimitiva.PARTES -> R.string.pri_qm_partes
    EjemploPrimitiva.ATAN -> R.string.pri_qm_atan
    EjemploPrimitiva.SENO2 -> R.string.pri_qm_seno2
    EjemploPrimitiva.SUSTITUCION -> R.string.pri_qm_sustitucion
    EjemploPrimitiva.RACIONAL -> R.string.pri_qm_racional
    EjemploPrimitiva.NO_ELEMENTAL -> R.string.pri_qm_no_elemental
    }


sealed interface SalidaPrimitiva {
    data object Nada : SalidaPrimitiva
    data class ErrorEntrada(val campo: CampoPrimitiva, val motivo: Motivo) : SalidaPrimitiva
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val grafica: PlotScene?, val entrada: EntradaPrimitiva? = null) : SalidaPrimitiva
}

data class EstadoPrimitiva(val entrada: EntradaPrimitiva = EntradaPrimitiva(), val salida: SalidaPrimitiva = SalidaPrimitiva.Nada, val enCurso: Boolean = false)

internal class PlanPrimitiva(val fuente: String, val v: String, val supuestos: Supuestos, val a: Double?, val b: Double?, val contexto: Contexto) {
    @Suppress("UNCHECKED_CAST")
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = (if (a != null && b != null) Integrar.definida(fuente, v, a, b, supuestos, contexto.modoAngulo, contexto, ctx)
    else Integrar.primitiva(fuente, v, supuestos, contexto.modoAngulo, contexto, ctx)) as Resultado<ConSalidas>

    /** f y F en [a, b] (o en [−3, 3]), con F desplazada para valer 0 en el extremo izquierdo. */
    fun grafica(p: PrimitivaSimbolica): PlotScene? {
        val f = (CompiladorReal.compilar(fuente, listOf(v), contexto) as? Analizado.Ok)?.valor ?: return null
        val F = (CompiladorReal.compilar(p.texto, listOf(v), contexto) as? Analizado.Ok)?.valor ?: return null
        val x0 = a ?: -3.0; val x1 = b ?: 3.0
        val n = 300
        val xs = DoubleArray(n + 1) { x0 + (x1 - x0) * it / n }
        val fy = DoubleArray(n + 1) { f.evaluar(doubleArrayOf(xs[it])).let { y -> if (y.isFinite()) y else Double.NaN } }
        val base = F.evaluar(doubleArrayOf(x0)).takeIf { it.isFinite() } ?: 0.0
        val Fy = DoubleArray(n + 1) { F.evaluar(doubleArrayOf(xs[it])).let { y -> if (y.isFinite()) y - base else Double.NaN } }
        return PlotScene(listOf(Polilinea(xs, fy, Graficos2D.color(0), 2f), Polilinea(xs, Fy, Graficos2D.color(2), 2f)), EjeSpec(v), EjeSpec(""))
    }
}

internal object InterpretePrimitiva {
    class Fallo(val campo: CampoPrimitiva, val motivo: Motivo)

    fun planear(e: EntradaPrimitiva, contexto: Contexto): Pair<PlanPrimitiva?, Fallo?> {
        if (e.funcion.isBlank()) return null to Fallo(CampoPrimitiva.FUNCION, Motivo.Falta)
        val v = e.variable.trim()
        if (v.isEmpty()) return null to Fallo(CampoPrimitiva.VARIABLE, Motivo.Falta)
        if (!Regex("[A-Za-z][A-Za-z0-9]*").matches(v)) return null to Fallo(CampoPrimitiva.VARIABLE, Motivo.Texto("un nombre de letras y cifras"))
        val a = if (e.a.isBlank()) null else InterpreteRaices.escalar(e.a, contexto) ?: return null to Fallo(CampoPrimitiva.A, Motivo.NoEsNumero)
        val b = if (e.b.isBlank()) null else InterpreteRaices.escalar(e.b, contexto) ?: return null to Fallo(CampoPrimitiva.B, Motivo.NoEsNumero)
        if ((a == null) != (b == null)) return null to Fallo(if (a == null) CampoPrimitiva.A else CampoPrimitiva.B, Motivo.Texto("los dos límites o ninguno"))
        val sup = if (e.positiva) Supuestos(positivos = setOf(v)) else Supuestos()
        return PlanPrimitiva(e.funcion, v, sup, a, b, contexto) to null
    }
}

/** Módulo «Primitivas» (fase 27B, nivel Avanzado). */
class PrimitivasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoPrimitiva())
    val estado: StateFlow<EstadoPrimitiva> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaPrimitiva) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploPrimitiva) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("F")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda la primitiva como función de la sesión: F(x) = … */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val p = ((_estado.value.salida as? SalidaPrimitiva.Terminada)?.resultado as? Resultado.Exito)?.valor as? PrimitivaSimbolica ?: return
        viewModelScope.launch { alTerminar(sesion.definir("$nombre(${p.variable}) = ${p.texto}")) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpretePrimitiva.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaPrimitiva.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaPrimitiva.Nada, enCurso = true) }
        val grafica = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx).also { r -> if (r is Resultado.Exito) grafica.set(plan.grafica(r.valor as PrimitivaSimbolica)) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaPrimitiva.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, grafica.get(), entrada), enCurso = false) }
        }
    }
}
