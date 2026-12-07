package es.rafael.calcnumerica.nativa.ui.series

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosSeries
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.series.LadoLimite
import es.rafael.calcnumerica.core.series.Limites
import es.rafael.calcnumerica.core.series.MetodoSerie
import es.rafael.calcnumerica.core.series.Series
import es.rafael.calcnumerica.core.series.SumaSerie
import es.rafael.calcnumerica.core.series.Termino
import es.rafael.calcnumerica.core.series.ValorLimite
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
import kotlin.math.floor

/** Lo que se calcula en el módulo Series y límites (fase 17D). */
enum class OperacionSeries { SUMA, PRODUCTO, SERIE, LIMITE }

enum class CampoSeries(@StringRes val nombre: Int) {
    TERMINO(R.string.sr_campo_termino), INDICE(R.string.sr_campo_indice), DESDE(R.string.sr_campo_desde), HASTA(R.string.sr_campo_hasta),
    FUNCION(R.string.sr_campo_funcion), PUNTO(R.string.sr_campo_punto), TOLERANCIA(R.string.sr_campo_tolerancia),
}

fun OperacionSeries.campos(): Set<CampoSeries> = when (this) {
    OperacionSeries.SUMA, OperacionSeries.PRODUCTO -> setOf(CampoSeries.TERMINO, CampoSeries.INDICE, CampoSeries.DESDE, CampoSeries.HASTA)
    OperacionSeries.SERIE -> setOf(CampoSeries.TERMINO, CampoSeries.INDICE, CampoSeries.DESDE, CampoSeries.TOLERANCIA)
    OperacionSeries.LIMITE -> setOf(CampoSeries.FUNCION, CampoSeries.PUNTO, CampoSeries.TOLERANCIA)
}

data class EntradaSeries(
    val operacion: OperacionSeries = OperacionSeries.SERIE,
    /** El término a(k) (o el factor), en el índice [indice]. */
    val termino: String = "",
    val indice: String = "k",
    val desde: String = "1",
    val hasta: String = "10",
    val metodo: MetodoSerie = MetodoSerie.AUTOMATICO,
    /** f(x) del límite. */
    val funcion: String = "",
    /** El punto: un número, una expresión, inf o -inf. */
    val punto: String = "0",
    val lado: LadoLimite = LadoLimite.AMBOS,
    val tolerancia: String = "1e-10",
)

data class GraficoSeries(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaSeries {
    data object Nada : SalidaSeries
    data class ErrorEntrada(val campo: CampoSeries, val motivo: Motivo) : SalidaSeries
    data class Terminada(val operacion: OperacionSeries, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoSeries>, val entrada: EntradaSeries? = null) : SalidaSeries
}

data class EstadoSeries(val entrada: EntradaSeries = EntradaSeries(), val salida: SalidaSeries = SalidaSeries.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído y compilado. */
class PlanSeries(val operacion: OperacionSeries, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>, val f: ((Double) -> Double)?, val punto: Double) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calculo(ctx)
}

/** Lee el formulario: el término y la función se compilan (valen las variables y funciones de la sesión). */
object InterpreteSeries {
    class Fallo(val campo: CampoSeries, val motivo: Motivo)

    private class FalloCampo(val campo: CampoSeries, val motivo: Motivo) : Exception()

    private val NOMBRE = Regex("[A-Za-z_][A-Za-z0-9_]*")

    /** inf, +inf, ∞ → +∞; -inf, −inf, −∞ → −∞; si no, null. */
    fun infinito(texto: String): Double? = when (texto.trim().replace('−', '-').replace(" ", "")) {
        "inf", "+inf", "∞", "+∞" -> Double.POSITIVE_INFINITY
        "-inf", "-∞" -> Double.NEGATIVE_INFINITY
        else -> null
    }

    fun planear(e: EntradaSeries, contexto: Contexto): Pair<PlanSeries?, Fallo?> {
        try {
            fun compilar(campo: CampoSeries, texto: String, variable: String): (Double) -> Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return when (val r = CompiladorReal.compilar(texto, listOf(variable), contexto)) {
                    is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
                    is Analizado.Ok -> { x: Double -> r.valor.evaluar(doubleArrayOf(x)) }
                }
            }
            fun entero(campo: CampoSeries, texto: String): Long {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val v = InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
                if (v != floor(v) || kotlin.math.abs(v) > 9e15) throw FalloCampo(campo, Motivo.NoEsEntero)
                return v.toLong()
            }
            fun tolerancia(): Double {
                val t = InterpreteRaices.escalar(e.tolerancia, contexto) ?: throw FalloCampo(CampoSeries.TOLERANCIA, Motivo.NoEsNumero)
                if (!(t > 0 && t < 0.1)) throw FalloCampo(CampoSeries.TOLERANCIA, Motivo.Texto("debe estar entre 0 y 0,1"))
                return t
            }
            return when (e.operacion) {
                OperacionSeries.SUMA, OperacionSeries.PRODUCTO, OperacionSeries.SERIE -> {
                    val k = e.indice.trim()
                    if (!NOMBRE.matches(k)) throw FalloCampo(CampoSeries.INDICE, Motivo.Texto("debe ser un nombre, como k o n"))
                    // pi, e, i, Ans, inf y e1, e2… no pueden ser índices (una variable del usuario con ese nombre, sí: el índice la tapa)
                    if (k in setOf("pi", "e", "i", "Ans", "inf") || Regex("e[0-9]+").matches(k)) throw FalloCampo(CampoSeries.INDICE, Motivo.Texto("«$k» está reservado; usa k, n o j"))
                    val a = compilar(CampoSeries.TERMINO, e.termino, k)
                    val t = Termino { kk -> a(kk.toDouble()) }
                    val desde = entero(CampoSeries.DESDE, e.desde)
                    if (e.operacion == OperacionSeries.SERIE) {
                        val tol = tolerancia()
                        PlanSeries(e.operacion, { ctx -> Series.infinita(t, desde, e.metodo, tol, ctx) }, null, 0.0) to null
                    } else {
                        val hasta = entero(CampoSeries.HASTA, e.hasta)
                        if (hasta - desde >= Series.MAX_TERMINOS_FINITA) throw FalloCampo(CampoSeries.HASTA, Motivo.Texto("como mucho ${Series.MAX_TERMINOS_FINITA} términos"))
                        val prod = e.operacion == OperacionSeries.PRODUCTO
                        PlanSeries(e.operacion, { ctx -> if (prod) Series.producto(t, desde, hasta, ctx) else Series.finita(t, desde, hasta, ctx) }, null, 0.0) to null
                    }
                }
                OperacionSeries.LIMITE -> {
                    val f = compilar(CampoSeries.FUNCION, e.funcion, "x")
                    if (e.punto.isBlank()) throw FalloCampo(CampoSeries.PUNTO, Motivo.Falta)
                    val c = infinito(e.punto) ?: InterpreteRaices.escalar(e.punto, contexto) ?: throw FalloCampo(CampoSeries.PUNTO, Motivo.Texto("debe ser un número, inf o -inf"))
                    val tol = tolerancia()
                    PlanSeries(e.operacion, { ctx -> Limites.limite(f, c, e.lado, maxOf(tol, 1e-12), ctx) }, f, c) to null
                }
            }
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }
}

/** Módulo Series y límites (fase 17D). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploSeriesNombrado(@StringRes val nombre: Int, val operacion: OperacionSeries, val ajuste: (EntradaSeries) -> EntradaSeries = { it }) {
    SUMA(R.string.sr_ej_suma, OperacionSeries.SUMA),
    PRODUCTO(R.string.sr_ej_producto, OperacionSeries.PRODUCTO),
    BASILEA(R.string.sr_ej_basilea, OperacionSeries.SERIE),
    LIMITE(R.string.sr_ej_limite, OperacionSeries.LIMITE),
    ALTERNADA(R.string.sr_ej_alternada, OperacionSeries.SERIE, { it.copy(termino = "(-1)^(k+1)/k") }),
    LEIBNIZ(R.string.sr_ej_leibniz, OperacionSeries.SERIE, { it.copy(termino = "4*(-1)^k/(2*k+1)", desde = "0") }),
    LATERALES(R.string.sr_ej_laterales, OperacionSeries.LIMITE, { it.copy(funcion = "abs(x)/x") }),
}

/** Qué muestra cada ejemplo. */
val EjemploSeriesNombrado.queMuestra: Int
    get() = when (this) {
    EjemploSeriesNombrado.SUMA -> R.string.sr_qm_suma
    EjemploSeriesNombrado.PRODUCTO -> R.string.sr_qm_producto
    EjemploSeriesNombrado.BASILEA -> R.string.sr_qm_basilea
    EjemploSeriesNombrado.LIMITE -> R.string.sr_qm_limite
    EjemploSeriesNombrado.ALTERNADA -> R.string.sr_qm_alternada
    EjemploSeriesNombrado.LEIBNIZ -> R.string.sr_qm_leibniz
    EjemploSeriesNombrado.LATERALES -> R.string.sr_qm_laterales
    }

class SeriesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoSeries())
    val estado: StateFlow<EstadoSeries> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaSeries) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionSeries.SUMA -> e.copy(termino = "1/k^2", indice = "k", desde = "1", hasta = "1000")
                OperacionSeries.PRODUCTO -> e.copy(termino = "1 - 1/k^2", indice = "k", desde = "2", hasta = "1000")
                OperacionSeries.SERIE -> e.copy(termino = "1/k^2", indice = "k", desde = "1", metodo = MetodoSerie.AUTOMATICO)
                OperacionSeries.LIMITE -> e.copy(funcion = "sin(x)/x", punto = "0", lado = LadoLimite.AMBOS)
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploSeriesNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(if (_estado.value.entrada.operacion == OperacionSeries.LIMITE) "lim" else "suma")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteSeries.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaSeries.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaSeries.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaSeries.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanSeries, r: Resultado<ConSalidas>): List<GraficoSeries> {
        val exito = r as? Resultado.Exito<*> ?: return emptyList()
        return listOfNotNull(
            (exito.valor as? SumaSerie)?.takeIf { plan.operacion == OperacionSeries.SERIE }?.let { s ->
                exito.traza?.let { GraficosSeries.sumasParciales(it, s.valor) }?.let { GraficoSeries(R.string.sr_grafica_parciales, it, "sr_grafica_parciales") }
            },
            (exito.valor as? ValorLimite)?.let { l -> plan.f?.let { GraficosSeries.cercaDelPunto(it, plan.punto, l.valor) }?.let { GraficoSeries(R.string.sr_grafica_limite, it, "sr_grafica_limite") } },
        )
    }
}
