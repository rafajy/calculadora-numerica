package es.rafael.calcnumerica.nativa.ui.polinomios

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.plot.GraficosPoli
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.poly.AritmeticaPolinomios
import es.rafael.calcnumerica.core.poly.OperacionPolinomio
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.core.poly.RaicesDePolinomio
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.LecturaDatos
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El formulario del módulo Polinomios: la operación, p y, si la operación los usa, q y los puntos x. */
data class EntradaPolinomios(
    val operacion: OperacionPolinomio = OperacionPolinomio.RAICES,
    /** Coeficientes de mayor a menor grado: `1, -3, 2`, `[1, -3, 2]` o el nombre de una variable vector. */
    val p: String = "",
    val q: String = "",
    /** Puntos donde evaluar: `2` o `0, 1, 2.5`. */
    val x: String = "",
)

enum class CampoPoli(@StringRes val nombre: Int) { P(R.string.pl_campo_p), Q(R.string.pl_campo_q), X(R.string.pl_campo_x) }

data class GraficoPoli(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaPolinomios {
    data object Nada : SalidaPolinomios
    data class ErrorEntrada(val campo: CampoPoli, val motivo: Motivo) : SalidaPolinomios
    data class Terminada(
        val operacion: OperacionPolinomio,
        val resultado: Resultado<ConSalidas>,
        val duracionMs: Long,
        val graficos: List<GraficoPoli>,
        val entrada: EntradaPolinomios? = null,
    ) : SalidaPolinomios
}

data class EstadoPolinomios(val entrada: EntradaPolinomios = EntradaPolinomios(), val salida: SalidaPolinomios = SalidaPolinomios.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído y validado. */
class PlanPoli(val operacion: OperacionPolinomio, val p: Polinomio, val q: Polinomio?, val x: DoubleArray?) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = AritmeticaPolinomios.calcular(operacion, p, q, x, ctx)
}

/** Lee el formulario: los coeficientes admiten expresiones y variables de la sesión, sin tocar `Ans`. */
object InterpretePoli {
    class Fallo(val campo: CampoPoli, val motivo: Motivo)

    fun planear(e: EntradaPolinomios, interprete: Interprete): Pair<PlanPoli?, Fallo?> {
        val p = polinomio(e.p, interprete).let { (v, m) -> v ?: return null to Fallo(CampoPoli.P, m!!) }
        val q = if (e.operacion.usaQ) polinomio(e.q, interprete).let { (v, m) -> v ?: return null to Fallo(CampoPoli.Q, m!!) } else null
        if (e.operacion == OperacionPolinomio.DIVISION && q != null && q.esCero) return null to Fallo(CampoPoli.Q, Motivo.Texto("no se puede dividir entre el polinomio nulo"))
        val x = if (e.operacion.usaX) numeros(e.x, interprete).let { (v, m) -> v ?: return null to Fallo(CampoPoli.X, m!!) } else null
        return PlanPoli(e.operacion, p, q, x) to null
    }

    private fun polinomio(texto: String, interprete: Interprete): Pair<Polinomio?, Motivo?> {
        val (c, m) = LecturaDatos.vector(texto, interprete)
        return if (c == null) null to m else Polinomio.deDescendentes(c) to null
    }

    private fun numeros(texto: String, interprete: Interprete): Pair<DoubleArray?, Motivo?> = LecturaDatos.vector(texto, interprete)
}

/** p(x) escrito como en un libro: `x³ − 6x² + 11x − 6` (los coeficientes con el formato de Ajustes; los 1 no se escriben). */
object FormulaPolinomio {
    private const val SUPER = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    private fun exponente(k: Int): String = if (k <= 1) "" else k.toString().map { SUPER[it - '0'] }.joinToString("")

    fun texto(p: Polinomio, variable: String = "x"): String {
        if (p.esCero) return "0"
        val sb = StringBuilder()
        for (k in p.grado downTo 0) {
            val c = p[k]
            if (c == 0.0) continue
            val negativo = c < 0
            val a = kotlin.math.abs(c)
            if (sb.isEmpty()) { if (negativo) sb.append("−") } else sb.append(if (negativo) " − " else " + ")
            if (k == 0 || a != 1.0) sb.append(a.aTexto())
            if (k >= 1) sb.append(variable).append(exponente(k))
        }
        return sb.toString()
    }
}

/** Módulo Polinomios (fase 17B): valida el formulario, calcula en segundo plano y prepara las gráficas. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploPolinomiosNombrado(@StringRes val nombre: Int, val operacion: OperacionPolinomio, val ajuste: (EntradaPolinomios) -> EntradaPolinomios = { it }) {
    RAICES(R.string.pl_ej_raices, OperacionPolinomio.RAICES),
    DERIVADA(R.string.pl_ej_derivada, OperacionPolinomio.DERIVADA),
    EVALUAR(R.string.pl_ej_evaluar, OperacionPolinomio.EVALUAR),
    PRIMITIVA(R.string.pl_ej_primitiva, OperacionPolinomio.PRIMITIVA),
    SUMA(R.string.pl_ej_suma, OperacionPolinomio.SUMA),
    PRODUCTO(R.string.pl_ej_producto, OperacionPolinomio.PRODUCTO),
    DIVISION(R.string.pl_ej_division, OperacionPolinomio.DIVISION),
}

/** Qué muestra cada ejemplo. */
val EjemploPolinomiosNombrado.queMuestra: Int
    get() = when (this) {
    EjemploPolinomiosNombrado.RAICES -> R.string.pl_qm_raices
    EjemploPolinomiosNombrado.DERIVADA -> R.string.pl_qm_derivada
    EjemploPolinomiosNombrado.EVALUAR -> R.string.pl_qm_evaluar
    EjemploPolinomiosNombrado.PRIMITIVA -> R.string.pl_qm_primitiva
    EjemploPolinomiosNombrado.SUMA -> R.string.pl_qm_suma
    EjemploPolinomiosNombrado.PRODUCTO -> R.string.pl_qm_producto
    EjemploPolinomiosNombrado.DIVISION -> R.string.pl_qm_division
    }

class PolinomiosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoPolinomios())
    val estado: StateFlow<EstadoPolinomios> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaPolinomios) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Un ejemplo de la operación elegida. */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionPolinomio.RAICES, OperacionPolinomio.DERIVADA -> e.copy(p = "1, -6, 11, -6")
                OperacionPolinomio.EVALUAR -> e.copy(p = "1, -3, 2", x = "0, 1, 2, 3")
                OperacionPolinomio.PRIMITIVA -> e.copy(p = "3, 2, 1")
                OperacionPolinomio.SUMA -> e.copy(p = "1, 0, -1", q = "2, 1")
                OperacionPolinomio.PRODUCTO -> e.copy(p = "1, -1", q = "1, 1")
                OperacionPolinomio.DIVISION -> e.copy(p = "1, 0, 0, -1", q = "1, -1")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploPolinomiosNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(if (_estado.value.entrada.operacion == OperacionPolinomio.RAICES) "raices" else "pol")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() {
        ejecutor.cancelar()
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpretePoli.planear(entrada, sesion.interprete)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaPolinomios.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaPolinomios.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaPolinomios.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanPoli, r: Resultado<ConSalidas>): List<GraficoPoli> {
        val raices = (r as? Resultado.Exito<*>)?.valor as? RaicesDePolinomio ?: return emptyList()
        return listOfNotNull(
            GraficosPoli.funcion(plan.p, raices.distintasRe, raices.distintasIm)?.let { GraficoPoli(R.string.pl_grafica_funcion, it, "pl_grafica_funcion") },
            GraficosPoli.planoComplejo(raices.distintasRe, raices.distintasIm)?.let { GraficoPoli(R.string.pl_grafica_plano, it, "pl_grafica_plano") },
        )
    }
}
