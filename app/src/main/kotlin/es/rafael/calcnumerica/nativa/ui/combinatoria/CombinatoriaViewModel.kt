package es.rafael.calcnumerica.nativa.ui.combinatoria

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
import es.rafael.calcnumerica.core.opt.Combinatoria
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.multivariante.InterpreteMultivariante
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

enum class OperacionCombinatoria(@StringRes val nombre: Int, val metodo: MetodoId) {
    HUNGARO(R.string.cb_op_hungaro, MetodoId.OPT_HUNGARO),
    TRANSPORTE(R.string.cb_op_transporte, MetodoId.OPT_TRANSPORTE),
    QP(R.string.cb_op_qp, MetodoId.OPT_QP),
    NNLS(R.string.cb_op_nnls, MetodoId.OPT_NNLS),
}

val OPERACIONES_COMBINATORIA: List<MetodoId> = OperacionCombinatoria.entries.map { it.metodo }

/**
 * El formulario de «Asignación y transporte» (fase 27F): [matriz] son los costes (húngaro y transporte), G (QP) o A (NNLS); [vector1] la oferta, c o b;
 * [vector2] la demanda; [igualdades] y [desigualdades] del QP, una por línea con los coeficientes y el término al final.
 */
data class EntradaCombinatoria(
    val operacion: OperacionCombinatoria = OperacionCombinatoria.HUNGARO,
    val matriz: String = "82 83 69 92\n77 37 49 92\n11 69 5 86\n8 9 98 23",
    val vector1: String = "",
    val vector2: String = "",
    val igualdades: String = "",
    val desigualdades: String = "",
    val maximizar: Boolean = false,
)

enum class CampoCombinatoria(@StringRes val nombre: Int) { MATRIZ(R.string.cb_matriz), VECTOR1(R.string.cb_vector1), VECTOR2(R.string.cb_demanda), IGUALDADES(R.string.cb_igualdades), DESIGUALDADES(R.string.cb_desigualdades) }

enum class EjemploCombinatoria(@StringRes val nombre: Int, val entrada: EntradaCombinatoria) {
    HUNGARO(R.string.cb_ej_hungaro, EntradaCombinatoria()),
    TRANSPORTE(R.string.cb_ej_transporte, EntradaCombinatoria(operacion = OperacionCombinatoria.TRANSPORTE, matriz = "8 6 10 9\n9 12 13 7\n14 9 16 5", vector1 = "35, 50, 40", vector2 = "45, 20, 30, 30")),
    QP(R.string.cb_ej_qp, EntradaCombinatoria(operacion = OperacionCombinatoria.QP, matriz = "2 0\n0 2", vector1 = "-2, -4", desigualdades = "1 1 2\n-1 0 0\n0 -1 0")),
    NNLS(R.string.cb_ej_nnls, EntradaCombinatoria(operacion = OperacionCombinatoria.NNLS, matriz = "1 0\n0 1\n1 1", vector1 = "2, -1, 1")),
    HUNGARO_LIBRO(R.string.cb_ej_hungaro_libro, EntradaCombinatoria(matriz = "9 2 7 8\n6 4 3 7\n5 8 1 8\n7 6 9 4")),
    DOS_ALMACENES(R.string.cb_ej_dos_almacenes, EntradaCombinatoria(operacion = OperacionCombinatoria.TRANSPORTE, matriz = "2 3 1\n5 4 8", vector1 = "20, 30", vector2 = "10, 25, 15")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCombinatoria.queMuestra: Int
    get() = when (this) {
    EjemploCombinatoria.HUNGARO -> R.string.cb_qm_hungaro
    EjemploCombinatoria.TRANSPORTE -> R.string.cb_qm_transporte
    EjemploCombinatoria.QP -> R.string.cb_qm_qp
    EjemploCombinatoria.NNLS -> R.string.cb_qm_nnls
    EjemploCombinatoria.HUNGARO_LIBRO -> R.string.cb_qm_hungaro_libro
    EjemploCombinatoria.DOS_ALMACENES -> R.string.cb_qm_dos_almacenes
    }


sealed interface SalidaCombinatoria {
    data object Nada : SalidaCombinatoria
    data class ErrorEntrada(val campo: CampoCombinatoria, val motivo: Motivo) : SalidaCombinatoria
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaCombinatoria? = null) : SalidaCombinatoria
}

data class EstadoCombinatoria(val entrada: EntradaCombinatoria = EntradaCombinatoria(), val salida: SalidaCombinatoria = SalidaCombinatoria.Nada, val enCurso: Boolean = false)

internal class PlanCombinatoria(val e: EntradaCombinatoria, val m: List<DoubleArray>, val v1: DoubleArray, val v2: DoubleArray, val eq: List<DoubleArray>, val iq: List<DoubleArray>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (e.operacion) {
        OperacionCombinatoria.HUNGARO -> Combinatoria.asignar(m.toTypedArray(), e.maximizar, ctx)
        OperacionCombinatoria.TRANSPORTE -> Combinatoria.transporte(m.toTypedArray(), v1, v2, ctx)
        OperacionCombinatoria.QP -> Combinatoria.qp(DoubleArray(m.size * m.size) { m[it / m.size][it % m.size] }, v1, eq.map { it.copyOf(it.size - 1) }, DoubleArray(eq.size) { eq[it].last() }, iq.map { it.copyOf(it.size - 1) }, DoubleArray(iq.size) { iq[it].last() }, ctx)
        OperacionCombinatoria.NNLS -> Combinatoria.nnls(m.toTypedArray(), v1, ctx)
    }
}

internal object InterpreteCombinatoria {
    class Fallo(val campo: CampoCombinatoria, val motivo: Motivo)

    private fun vector(t: String, contexto: Contexto): DoubleArray? = t.split(',', ';', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: return null }.toDoubleArray()

    fun planear(e: EntradaCombinatoria, contexto: Contexto): Pair<PlanCombinatoria?, Fallo?> {
        if (e.matriz.isBlank()) return null to Fallo(CampoCombinatoria.MATRIZ, Motivo.Falta)
        val m = InterpreteMultivariante.leerFilas(e.matriz, contexto) ?: return null to Fallo(CampoCombinatoria.MATRIZ, Motivo.NoEsNumero)
        if (m.isEmpty() || m.any { it.size != m[0].size }) return null to Fallo(CampoCombinatoria.MATRIZ, Motivo.Texto("todas las filas con el mismo número de valores"))
        val op = e.operacion
        if (op == OperacionCombinatoria.QP && m.size != m[0].size) return null to Fallo(CampoCombinatoria.MATRIZ, Motivo.Texto("G debe ser cuadrada"))
        val usaV1 = op != OperacionCombinatoria.HUNGARO
        val v1 = if (!usaV1) DoubleArray(0) else {
            if (e.vector1.isBlank()) return null to Fallo(CampoCombinatoria.VECTOR1, Motivo.Falta)
            vector(e.vector1, contexto) ?: return null to Fallo(CampoCombinatoria.VECTOR1, Motivo.NoEsNumero)
        }
        val esperado = when (op) { OperacionCombinatoria.TRANSPORTE, OperacionCombinatoria.NNLS -> m.size; OperacionCombinatoria.QP -> m[0].size; else -> 0 }
        if (usaV1 && v1.size != esperado) return null to Fallo(CampoCombinatoria.VECTOR1, Motivo.Texto("hacen falta $esperado valores"))
        val v2 = if (op != OperacionCombinatoria.TRANSPORTE) DoubleArray(0) else {
            if (e.vector2.isBlank()) return null to Fallo(CampoCombinatoria.VECTOR2, Motivo.Falta)
            (vector(e.vector2, contexto) ?: return null to Fallo(CampoCombinatoria.VECTOR2, Motivo.NoEsNumero)).also { if (it.size != m[0].size) return null to Fallo(CampoCombinatoria.VECTOR2, Motivo.Texto("hacen falta ${m[0].size} valores")) }
        }
        fun restr(t: String, campo: CampoCombinatoria): List<DoubleArray>? {
            if (op != OperacionCombinatoria.QP || t.isBlank()) return emptyList()
            val f = InterpreteMultivariante.leerFilas(t, contexto) ?: return null
            if (f.any { it.size != m.size + 1 }) return null
            return f
        }
        val eq = restr(e.igualdades, CampoCombinatoria.IGUALDADES) ?: return null to Fallo(CampoCombinatoria.IGUALDADES, Motivo.Texto("cada línea: ${m.size} coeficientes y el término"))
        val iq = restr(e.desigualdades, CampoCombinatoria.DESIGUALDADES) ?: return null to Fallo(CampoCombinatoria.DESIGUALDADES, Motivo.Texto("cada línea: ${m.size} coeficientes y el término"))
        return PlanCombinatoria(e, m, v1, v2, eq, iq) to null
    }
}

/** Módulo «Asignación y transporte» (fase 27F, nivel Avanzado). */
class CombinatoriaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCombinatoria())
    val estado: StateFlow<EstadoCombinatoria> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCombinatoria) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCombinatoria) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCombinatoria.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCombinatoria.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCombinatoria.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaCombinatoria.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada), enCurso = false) }
        }
    }
}
