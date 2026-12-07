package es.rafael.calcnumerica.nativa.ui.aproximacion

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.approx.AproxChebyshev
import es.rafael.calcnumerica.core.approx.AproxPade
import es.rafael.calcnumerica.core.approx.AproxTaylor
import es.rafael.calcnumerica.core.approx.Chebyshev
import es.rafael.calcnumerica.core.approx.ErrorAproximacion
import es.rafael.calcnumerica.core.approx.Pade
import es.rafael.calcnumerica.core.approx.Taylor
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
import es.rafael.calcnumerica.core.plot.GraficosAprox
import es.rafael.calcnumerica.core.plot.PlotScene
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

/** Los tres métodos del módulo Aproximación (fase 17E). */
enum class MetodoAprox(val metodo: MetodoId) { TAYLOR(MetodoId.APROX_TAYLOR), CHEBYSHEV(MetodoId.APROX_CHEBYSHEV), PADE(MetodoId.APROX_PADE) }

enum class CampoAprox(@StringRes val nombre: Int) {
    FUNCION(R.string.ap_campo_funcion), CENTRO(R.string.ap_campo_centro), A(R.string.ap_campo_a), B(R.string.ap_campo_b), GRADO(R.string.ap_campo_grado),
    L(R.string.ap_campo_l), M(R.string.ap_campo_m), TOLERANCIA(R.string.ap_campo_tolerancia),
}

data class EntradaAprox(
    val metodo: MetodoAprox = MetodoAprox.TAYLOR,
    val funcion: String = "",
    /** El centro c de Taylor y Padé. */
    val centro: String = "0",
    /** El intervalo de Chebyshev y, en todos, el de la gráfica y el error máximo. */
    val a: String = "-1",
    val b: String = "1",
    /** Grado de Taylor; en Chebyshev, vacío = adaptativo. */
    val grado: String = "8",
    val l: String = "2",
    val m: String = "2",
    val tolerancia: String = "1e-14",
)

data class GraficoAprox(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

/** Lo calculado, presentado: la fórmula a precisión completa (para guardarla como función), o por qué no la hay, y el error máximo medido. */
class PresentacionAprox(val expresion: String?, val errorMaximo: Double?, val enX: Double?)

sealed interface SalidaAprox {
    data object Nada : SalidaAprox
    data class ErrorEntrada(val campo: CampoAprox, val motivo: Motivo) : SalidaAprox
    data class Terminada(
        val metodo: MetodoAprox, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoAprox>,
        val presentacion: PresentacionAprox?, val entrada: EntradaAprox? = null,
    ) : SalidaAprox
}

data class EstadoAprox(val entrada: EntradaAprox = EntradaAprox(), val salida: SalidaAprox = SalidaAprox.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído. */
class PlanAprox(val metodo: MetodoAprox, val fuente: String, val f: (Double) -> Double, val c: Double, val a: Double, val b: Double, val grado: Int?, val l: Int, val m: Int, val tol: Double) {
    fun ejecutar(contexto: Contexto, ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoAprox.TAYLOR -> Taylor.desdeExpresion(fuente, "x", contexto, c, grado!!, ctx)
        MetodoAprox.CHEBYSHEV -> Chebyshev.interpolante(f, a, b, grado, tol, ctx)
        MetodoAprox.PADE -> when (val t = Taylor.desdeExpresion(fuente, "x", contexto, c, l + m, ctx)) {
            is Resultado.Fallo -> t
            is Resultado.Exito -> Pade.aproximante(t.valor.coeficientes, l, m, c, ctx = ctx)
        }
    }
}

/** Lee el formulario de Aproximación. */
object InterpreteAprox {
    class Fallo(val campo: CampoAprox, val motivo: Motivo)

    private class FalloCampo(val campo: CampoAprox, val motivo: Motivo) : Exception()

    fun planear(e: EntradaAprox, contexto: Contexto): Pair<PlanAprox?, Fallo?> {
        try {
            fun numero(campo: CampoAprox, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoAprox, texto: String, max: Int): Int {
                val v = numero(campo, texto)
                if (v != kotlin.math.floor(v)) throw FalloCampo(campo, Motivo.NoEsEntero)
                if (v < 0 || v > max) throw FalloCampo(campo, Motivo.Texto("debe estar entre 0 y $max"))
                return v.toInt()
            }
            if (e.funcion.isBlank()) throw FalloCampo(CampoAprox.FUNCION, Motivo.Falta)
            val fr = when (val r = CompiladorReal.compilar(e.funcion, listOf("x"), contexto)) {
                is Analizado.Error -> throw FalloCampo(CampoAprox.FUNCION, Motivo.Texto(r.error.mensaje))
                is Analizado.Ok -> r.valor
            }
            val f = { x: Double -> fr.evaluar(doubleArrayOf(x)) }
            val a = numero(CampoAprox.A, e.a)
            val b = numero(CampoAprox.B, e.b)
            if (!(a < b)) throw FalloCampo(CampoAprox.B, Motivo.Texto("debe ser mayor que a"))
            val c = if (e.metodo == MetodoAprox.CHEBYSHEV) 0.0 else numero(CampoAprox.CENTRO, e.centro)
            val grado = when (e.metodo) {
                MetodoAprox.TAYLOR -> entero(CampoAprox.GRADO, e.grado, Taylor.GRADO_MAXIMO)
                MetodoAprox.CHEBYSHEV -> if (e.grado.isBlank()) null else entero(CampoAprox.GRADO, e.grado, Chebyshev.GRADO_MAXIMO)
                MetodoAprox.PADE -> null
            }
            val l = if (e.metodo == MetodoAprox.PADE) entero(CampoAprox.L, e.l, 40) else 0
            val m = if (e.metodo == MetodoAprox.PADE) entero(CampoAprox.M, e.m, 20) else 0
            val tol = if (e.metodo == MetodoAprox.CHEBYSHEV && grado == null) numero(CampoAprox.TOLERANCIA, e.tolerancia).also {
                if (!(it > 0 && it < 1)) throw FalloCampo(CampoAprox.TOLERANCIA, Motivo.Texto("debe estar entre 0 y 1"))
            } else 1e-14
            return PlanAprox(e.metodo, e.funcion, f, c, a, b, grado, l, m, tol) to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }
}

/** Módulo Aproximación de funciones (fase 17E). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploAproximacionNombrado(@StringRes val nombre: Int, val operacion: MetodoAprox, val ajuste: (EntradaAprox) -> EntradaAprox = { it }) {
    TAYLOR_EXP(R.string.apx_ej_taylor_exp, MetodoAprox.TAYLOR),
    RUNGE(R.string.apx_ej_runge, MetodoAprox.CHEBYSHEV),
    PADE_EXP(R.string.apx_ej_pade_exp, MetodoAprox.PADE),
    TAYLOR_SIN(R.string.apx_ej_taylor_sin, MetodoAprox.TAYLOR, { it.copy(funcion = "sin(x)", grado = "9", a = "-pi", b = "pi") }),
    ESQUINA(R.string.apx_ej_esquina, MetodoAprox.CHEBYSHEV, { it.copy(funcion = "abs(x)", grado = "20") }),
    PADE_TAN(R.string.apx_ej_pade_tan, MetodoAprox.PADE, { it.copy(funcion = "tan(x)", l = "3", m = "2", a = "-1.4", b = "1.4") }),
    LOGARITMO(R.string.apx_ej_logaritmo, MetodoAprox.TAYLOR, { it.copy(funcion = "ln(1+x)", centro = "0", grado = "10", a = "-0.5", b = "0.9") }),
}

/** Qué muestra cada ejemplo. */
val EjemploAproximacionNombrado.queMuestra: Int
    get() = when (this) {
    EjemploAproximacionNombrado.TAYLOR_EXP -> R.string.apx_qm_taylor_exp
    EjemploAproximacionNombrado.RUNGE -> R.string.apx_qm_runge
    EjemploAproximacionNombrado.PADE_EXP -> R.string.apx_qm_pade_exp
    EjemploAproximacionNombrado.TAYLOR_SIN -> R.string.apx_qm_taylor_sin
    EjemploAproximacionNombrado.ESQUINA -> R.string.apx_qm_esquina
    EjemploAproximacionNombrado.PADE_TAN -> R.string.apx_qm_pade_tan
    EjemploAproximacionNombrado.LOGARITMO -> R.string.apx_qm_logaritmo
    }

class AproximacionViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoAprox())
    val estado: StateFlow<EstadoAprox> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaAprox) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.metodo) {
                MetodoAprox.TAYLOR -> e.copy(funcion = "exp(x)", centro = "0", grado = "6", a = "-2", b = "2")
                MetodoAprox.CHEBYSHEV -> e.copy(funcion = "1/(1+25x^2)", a = "-1", b = "1", grado = "")
                MetodoAprox.PADE -> e.copy(funcion = "exp(x)", centro = "0", l = "2", m = "2", a = "-2", b = "2")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploAproximacionNombrado) {
        cambiar(_estado.value.entrada.copy(metodo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("aprox")

    fun nombreFuncion(): String = sesion.nombreLibre("p")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** «Guardar como función»: `nombre(x) = <la aproximación a precisión completa>`. */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val expr = ((_estado.value.salida as? SalidaAprox.Terminada)?.presentacion?.expresion)
            ?: return alTerminar(ErrorNumerico.ParametroInvalido("función", "no hay ninguna aproximación que se pueda escribir como fórmula"))
        val n = nombre.trim()
        if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(n)) return alTerminar(ErrorNumerico.ExpresionInvalida(0, "«$n» no es un nombre válido"))
        viewModelScope.launch { alTerminar(sesion.definir("$n(x) = $expr")) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val (plan, fallo) = InterpreteAprox.planear(entrada, contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaAprox.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaAprox.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(contexto, ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val (graficos, presentacion) = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaAprox.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, presentacion, entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanAprox, r: Resultado<ConSalidas>): Pair<List<GraficoAprox>, PresentacionAprox?> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList<GraficoAprox>() to null
        val (p, expr) = when (v) {
            is AproxTaylor -> ({ x: Double -> v.evaluar(x) }) to v.expresion("x")
            is AproxChebyshev -> ({ x: Double -> v.evaluar(x) }) to v.expresion("x")
            is AproxPade -> ({ x: Double -> v.evaluar(x) }) to v.expresion("x")
            else -> return emptyList<GraficoAprox>() to null
        }
        val marca = if (plan.metodo == MetodoAprox.CHEBYSHEV) null else plan.c
        val err = ErrorAproximacion.maximo(plan.f, p, plan.a, plan.b)
        val graficos = listOfNotNull(
            GraficosAprox.comparacion(plan.f, p, plan.a, plan.b, marca)?.let { GraficoAprox(R.string.ap_grafica_comparacion, it, "ap_grafica_comparacion") },
            GraficosAprox.error(plan.f, p, plan.a, plan.b)?.let { GraficoAprox(R.string.ap_grafica_error, it, "ap_grafica_error") },
        )
        return graficos to PresentacionAprox(expr, err.error, err.x)
    }
}
