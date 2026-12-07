package es.rafael.calcnumerica.nativa.ui.algebrapoli

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.symbolic.AlgebraPolinomios
import es.rafael.calcnumerica.core.symbolic.FactorizacionExacta
import es.rafael.calcnumerica.core.symbolic.FraccionesSimples
import es.rafael.calcnumerica.core.symbolic.McdPolinomios
import es.rafael.calcnumerica.core.symbolic.Polinomio
import es.rafael.calcnumerica.core.symbolic.RaicesExactas
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Las operaciones del módulo «Álgebra de polinomios» (fase 27A). */
enum class OperacionAlgebraPoli(@StringRes val nombre: Int, val metodo: MetodoId) {
    FACTORIZAR(R.string.ap_op_factorizar, MetodoId.POLI_FACTORIZAR_EXACTO),
    FRACCIONES(R.string.ap_op_fracciones, MetodoId.POLI_FRACCIONES_SIMPLES),
    MCD(R.string.ap_op_mcd, MetodoId.POLI_MCD),
    RAICES(R.string.ap_op_raices, MetodoId.POLI_RAICES_EXACTAS),
}

val OPERACIONES_ALGEBRA_POLI: List<MetodoId> = OperacionAlgebraPoli.entries.map { it.metodo }

/** El formulario: la expresión (un polinomio o, en fracciones simples, un cociente), la segunda (para el mcd) y la variable. */
data class EntradaAlgebraPoli(
    val operacion: OperacionAlgebraPoli = OperacionAlgebraPoli.FACTORIZAR,
    val expresion: String = "x^4 - 1",
    val segunda: String = "x^2 - 2*x + 1",
    val variable: String = "x",
)

enum class CampoAlgebraPoli(@StringRes val nombre: Int) { EXPRESION(R.string.ap_expresion), SEGUNDA(R.string.ap_segunda), VARIABLE(R.string.ap_variable) }

enum class EjemploAlgebraPoli(@StringRes val nombre: Int, val entrada: EntradaAlgebraPoli) {
    CUARTICA(R.string.ap_ej_cuartica, EntradaAlgebraPoli()),
    DOS_CUADRATICOS(R.string.ap_ej_cuadraticos, EntradaAlgebraPoli(expresion = "x^4 + 3*x^2 + 2")),
    FRACCION(R.string.ap_ej_fraccion, EntradaAlgebraPoli(operacion = OperacionAlgebraPoli.FRACCIONES, expresion = "1/(x^2 - 1)")),
    FRACCION_REPETIDA(R.string.ap_ej_repetida, EntradaAlgebraPoli(operacion = OperacionAlgebraPoli.FRACCIONES, expresion = "(x^3 + 2)/((x - 1)^2*(x^2 + 1))")),
    MCD(R.string.ap_ej_mcd, EntradaAlgebraPoli(operacion = OperacionAlgebraPoli.MCD, expresion = "x^2 - 1", segunda = "x^2 - 2*x + 1")),
    RAICES(R.string.ap_ej_raices, EntradaAlgebraPoli(operacion = OperacionAlgebraPoli.RAICES, expresion = "(x^2 - 2)*(x^2 + x + 1)")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploAlgebraPoli.queMuestra: Int
    get() = when (this) {
    EjemploAlgebraPoli.CUARTICA -> R.string.ap_qm_cuartica
    EjemploAlgebraPoli.DOS_CUADRATICOS -> R.string.ap_qm_dos_cuadraticos
    EjemploAlgebraPoli.FRACCION -> R.string.ap_qm_fraccion
    EjemploAlgebraPoli.FRACCION_REPETIDA -> R.string.ap_qm_fraccion_repetida
    EjemploAlgebraPoli.MCD -> R.string.ap_qm_mcd
    EjemploAlgebraPoli.RAICES -> R.string.ap_qm_raices
    }


sealed interface SalidaAlgebraPoli {
    data object Nada : SalidaAlgebraPoli
    data class ErrorEntrada(val campo: CampoAlgebraPoli, val motivo: Motivo) : SalidaAlgebraPoli
    /** [texto]: la forma legible (factorizada, fracciones simples, mcd y mcm…); [expandida]: el polinomio expandido. */
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val texto: List<String>, val entrada: EntradaAlgebraPoli? = null) : SalidaAlgebraPoli
}

data class EstadoAlgebraPoli(val entrada: EntradaAlgebraPoli = EntradaAlgebraPoli(), val salida: SalidaAlgebraPoli = SalidaAlgebraPoli.Nada, val enCurso: Boolean = false)

internal class PlanAlgebraPoli(val operacion: OperacionAlgebraPoli, val a: Pair<Polinomio, Polinomio>, val b: Polinomio?, val v: String) {
    fun ejecutar(): Resultado<ConSalidas> = when (operacion) {
        OperacionAlgebraPoli.FACTORIZAR -> AlgebraPolinomios.factorizarResultado(a.first, v)
        OperacionAlgebraPoli.FRACCIONES -> AlgebraPolinomios.fraccionesSimples(a.first, a.second)
        OperacionAlgebraPoli.MCD -> AlgebraPolinomios.mcdResultado(a.first, b!!)
        OperacionAlgebraPoli.RAICES -> AlgebraPolinomios.raicesExactas(a.first)
    }

    /** Las líneas de texto que acompañan al resultado. */
    fun textos(v0: ConSalidas): List<String> = when (v0) {
        is FactorizacionExacta -> listOf(AlgebraPolinomios.texto(a.first, v), v0.texto)
        is FraccionesSimples -> listOf(AlgebraPolinomios.texto(v0.numerador, v) + "  /  " + AlgebraPolinomios.texto(v0.denominador, v), AlgebraPolinomios.texto(v0, v))
        is McdPolinomios -> listOf(AlgebraPolinomios.texto(v0.mcd, v), AlgebraPolinomios.texto(v0.mcm, v), "(" + AlgebraPolinomios.texto(v0.s, v) + ")·a + (" + AlgebraPolinomios.texto(v0.t, v) + ")·b = mcd")
        is RaicesExactas -> v0.raices.map { r -> r.texto + (if (r.multiplicidad > 1) "  (×${r.multiplicidad})" else "") }
        else -> emptyList()
    }
}

internal object InterpreteAlgebraPoli {
    class Fallo(val campo: CampoAlgebraPoli, val motivo: Motivo)

    private val NOMBRE = Regex("[A-Za-z][A-Za-z0-9]*")

    fun planear(e: EntradaAlgebraPoli): Pair<PlanAlgebraPoli?, Fallo?> {
        val v = e.variable.trim()
        if (v.isEmpty()) return null to Fallo(CampoAlgebraPoli.VARIABLE, Motivo.Falta)
        if (!NOMBRE.matches(v)) return null to Fallo(CampoAlgebraPoli.VARIABLE, Motivo.Texto("un nombre de letras y cifras"))
        if (e.expresion.isBlank()) return null to Fallo(CampoAlgebraPoli.EXPRESION, Motivo.Falta)
        val a = AlgebraPolinomios.leerFraccion(e.expresion, v) ?: return null to Fallo(CampoAlgebraPoli.EXPRESION, Motivo.Texto("no es un polinomio (ni un cociente de polinomios) en $v con coeficientes exactos"))
        if (e.operacion != OperacionAlgebraPoli.FRACCIONES && a.second.grado > 0) {
            return null to Fallo(CampoAlgebraPoli.EXPRESION, Motivo.Texto("debe ser un polinomio (sin denominador en $v); los cocientes van en «Fracciones simples»"))
        }
        // un polinomio con denominador constante: el numerador escalado
        val pa = if (a.second.grado == 0) a.first.por(es.rafael.calcnumerica.core.linalg.Racional.UNO / a.second.principal) to Polinomio.UNO else a
        var b: Polinomio? = null
        if (e.operacion == OperacionAlgebraPoli.MCD) {
            if (e.segunda.isBlank()) return null to Fallo(CampoAlgebraPoli.SEGUNDA, Motivo.Falta)
            val f = AlgebraPolinomios.leerFraccion(e.segunda, v)
            if (f == null || f.second.grado > 0) return null to Fallo(CampoAlgebraPoli.SEGUNDA, Motivo.Texto("no es un polinomio en $v con coeficientes exactos"))
            b = f.first.por(es.rafael.calcnumerica.core.linalg.Racional.UNO / f.second.principal)
        }
        return PlanAlgebraPoli(e.operacion, pa, b, v) to null
    }
}

/** Módulo «Álgebra de polinomios» (fase 27A, nivel Intermedio). */
class AlgebraPoliViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoAlgebraPoli())
    val estado: StateFlow<EstadoAlgebraPoli> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaAlgebraPoli) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.ALGEBRA_POLI)?.let { m -> OperacionAlgebraPoli.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploAlgebraPoli) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("p")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteAlgebraPoli.planear(entrada)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaAlgebraPoli.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaAlgebraPoli.Nada, enCurso = true) }
        val textos = java.util.concurrent.atomic.AtomicReference<List<String>>(emptyList())
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { _ -> plan.ejecutar().also { r -> if (r is Resultado.Exito) textos.set(plan.textos(r.valor)) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaAlgebraPoli.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, textos.get(), entrada), enCurso = false) }
        }
    }
}
