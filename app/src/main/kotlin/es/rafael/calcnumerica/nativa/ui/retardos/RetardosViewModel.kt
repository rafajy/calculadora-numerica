package es.rafael.calcnumerica.nativa.ui.retardos

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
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
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.ode.EsquemaEde
import es.rafael.calcnumerica.core.ode.Estocasticas
import es.rafael.calcnumerica.core.ode.OrdenesEde
import es.rafael.calcnumerica.core.ode.ProblemaEstocastico
import es.rafael.calcnumerica.core.ode.ProblemaRetardo
import es.rafael.calcnumerica.core.ode.Retardo
import es.rafael.calcnumerica.core.ode.SimulacionEde
import es.rafael.calcnumerica.core.ode.SolucionRetardo
import es.rafael.calcnumerica.core.plot.GraficosEstocasticos
import es.rafael.calcnumerica.core.plot.PlotScene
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

/** Las operaciones del módulo «Retardos y EDE» (fase 25F). */
enum class OperacionRetardo(@StringRes val nombre: Int, val metodo: MetodoId) {
    RETARDO(R.string.re_op_retardo, MetodoId.DDE_PASOS),
    EULER_MARUYAMA(R.string.re_op_em, MetodoId.EDE_EULER_MARUYAMA),
    MILSTEIN(R.string.re_op_milstein, MetodoId.EDE_MILSTEIN),
    ORDENES(R.string.re_op_ordenes, MetodoId.EDE_ORDEN);

    val estocastica get() = this != RETARDO
}

val OPERACIONES_RETARDOS: List<MetodoId> = OperacionRetardo.entries.map { it.metodo }

/**
 * El formulario: los nombres de los [estados] (separados por «;»); en una ecuación con retardo, [deriva] da y′ de cada estado, y `y_1`, `y_2`…
 * son y(t − τ₁), y(t − τ₂)…; [historia] da y(t) para t ≤ t0. En una estocástica, dX = [deriva] dt + [difusion] dW.
 */
data class EntradaRetardo(
    val operacion: OperacionRetardo = OperacionRetardo.RETARDO,
    val estados: String = "y",
    val deriva: String = "-y_1",
    val difusion: String = "1",
    val retardos: String = "1",
    val historia: String = "1",
    val x0: String = "0",
    val t0: String = "0",
    val t1: String = "3",
    val pasos: String = "1000",
    val trayectorias: String = "1000",
    val semilla: String = "1",
)

enum class CampoRetardo(@StringRes val nombre: Int) {
    ESTADOS(R.string.re_estados), DERIVA(R.string.re_deriva), DIFUSION(R.string.re_difusion), RETARDOS(R.string.re_retardos), HISTORIA(R.string.re_historia), X0(R.string.re_x0),
    T0(R.string.re_t0), T1(R.string.re_t1), PASOS(R.string.re_pasos), TRAYECTORIAS(R.string.re_trayectorias), SEMILLA(R.string.re_semilla),
}

/** Los ejemplos del plan. */
enum class EjemploRetardo(@StringRes val nombre: Int, val entrada: EntradaRetardo) {
    DECAIMIENTO(R.string.re_ej_decaimiento, EntradaRetardo()),
    MACKEY_GLASS(R.string.re_ej_mackey_glass, EntradaRetardo(estados = "x", deriva = "0.2*x_1/(1 + x_1^10) - 0.1*x", retardos = "17", historia = "0.5", t1 = "500")),
    HUTCHINSON(R.string.re_ej_hutchinson, EntradaRetardo(estados = "N", deriva = "N*(1 - N_1)", retardos = "2", historia = "0.5", t1 = "40")),
    ORNSTEIN(R.string.re_ej_ornstein, EntradaRetardo(operacion = OperacionRetardo.EULER_MARUYAMA, estados = "x", deriva = "-x", difusion = "1", x0 = "0", t1 = "10", pasos = "1000", trayectorias = "2000")),
    BROWNIANO(R.string.re_ej_browniano, EntradaRetardo(operacion = OperacionRetardo.MILSTEIN, estados = "S", deriva = "0.5*S", difusion = "0.3*S", x0 = "1", t1 = "1", pasos = "500", trayectorias = "5000")),
    ORDENES(R.string.re_ej_ordenes, EntradaRetardo(operacion = OperacionRetardo.ORDENES, estados = "S", deriva = "0.5*S", difusion = "0.8*S", x0 = "1", t1 = "1", trayectorias = "500")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploRetardo.queMuestra: Int
    get() = when (this) {
    EjemploRetardo.DECAIMIENTO -> R.string.re_qm_decaimiento
    EjemploRetardo.MACKEY_GLASS -> R.string.re_qm_mackey_glass
    EjemploRetardo.HUTCHINSON -> R.string.re_qm_hutchinson
    EjemploRetardo.ORNSTEIN -> R.string.re_qm_ornstein
    EjemploRetardo.BROWNIANO -> R.string.re_qm_browniano
    EjemploRetardo.ORDENES -> R.string.re_qm_ordenes
    }


/** Lo dibujado: la solución (o trayectorias) y, en las estocásticas, el histograma final. */
class DibujosRetardo(val principal: PlotScene, val histograma: PlotScene?)

sealed interface SalidaRetardo {
    data object Nada : SalidaRetardo
    data class ErrorEntrada(val campo: CampoRetardo, val motivo: Motivo) : SalidaRetardo
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val dibujos: DibujosRetardo?, val entrada: EntradaRetardo? = null) : SalidaRetardo
}

data class EstadoRetardo(val entrada: EntradaRetardo = EntradaRetardo(), val salida: SalidaRetardo = SalidaRetardo.Nada, val enCurso: Boolean = false)

internal class PlanRetardo(val metodo: MetodoId, val nombres: List<String>, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo) = calculo(ctx)

    fun dibujar(v: ConSalidas): DibujosRetardo? = when (v) {
        is SolucionRetardo -> DibujosRetardo(GraficosEstocasticos.retardo(v, nombres), null)
        is SimulacionEde -> DibujosRetardo(GraficosEstocasticos.trayectorias(v, 0, nombres[0]), GraficosEstocasticos.histograma(v, 0, nombres[0]))
        is OrdenesEde -> DibujosRetardo(GraficosEstocasticos.ordenes(v), null)
        else -> null
    }
}

internal object InterpreteRetardo {
    class Fallo(val campo: CampoRetardo, val motivo: Motivo)

    private class FalloCampo(val campo: CampoRetardo, val motivo: Motivo) : ExcepcionLigera(null)

    private fun partes(t: String) = t.split(';').map { it.trim() }

    private fun numero(campo: CampoRetardo, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoRetardo, texto: String): Int = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)

    private fun compilar(campo: CampoRetardo, texto: String, vars: List<String>, cuantas: Int, contexto: Contexto): List<FuncionReal> {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val ps = partes(texto)
        if (ps.size != cuantas) throw FalloCampo(campo, Motivo.Texto("hacen falta $cuantas expresiones separadas por «;» (una por estado), hay ${ps.size}"))
        return ps.map { p ->
            when (val r = CompiladorReal.compilar(p, vars, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <V : ConSalidas> r(x: Resultado<V>): Resultado<ConSalidas> = x as Resultado<ConSalidas>

    fun planear(e: EntradaRetardo, contexto: Contexto): Pair<PlanRetardo?, Fallo?> = try {
        val nombres = partes(e.estados).filter { it.isNotEmpty() }
        if (nombres.isEmpty()) throw FalloCampo(CampoRetardo.ESTADOS, Motivo.Falta)
        if (nombres.any { !Regex("[A-Za-z][A-Za-z0-9]*").matches(it) } || nombres.toSet().size != nombres.size) {
            throw FalloCampo(CampoRetardo.ESTADOS, Motivo.Texto("nombres distintos de letras y cifras (sin «_»), separados por «;»"))
        }
        val n = nombres.size
        val t0 = numero(CampoRetardo.T0, e.t0, contexto)
        val t1 = numero(CampoRetardo.T1, e.t1, contexto)
        if (t1 <= t0) throw FalloCampo(CampoRetardo.T1, Motivo.Texto("debe ser mayor que t0"))
        val plan = if (!e.operacion.estocastica) {
            val tau = partes(e.retardos).map { numero(CampoRetardo.RETARDOS, it, contexto) }
            if (tau.any { it <= 0 }) throw FalloCampo(CampoRetardo.RETARDOS, Motivo.Texto("cada retardo debe ser positivo"))
            val vars = listOf("t") + nombres + tau.indices.flatMap { k -> nombres.map { "${it}_${k + 1}" } }
            val f = compilar(CampoRetardo.DERIVA, e.deriva, vars, n, contexto)
            val h = compilar(CampoRetardo.HISTORIA, e.historia, listOf("t"), n, contexto)
            val p = ProblemaRetardo(
                f = { t, y, ret ->
                    val arg = DoubleArray(vars.size)
                    arg[0] = t
                    for (i in 0 until n) arg[1 + i] = y[i]
                    for (k in ret.indices) for (i in 0 until n) arg[1 + n + k * n + i] = ret[k][i]
                    DoubleArray(n) { f[it].evaluar(arg) }
                },
                retardos = tau.toDoubleArray(), historia = { t -> val a = doubleArrayOf(t); DoubleArray(n) { h[it].evaluar(a) } }, t0 = t0, t1 = t1,
            )
            PlanRetardo(MetodoId.DDE_PASOS, nombres) { ctx -> r(Retardo.resolver(p, ctx = ctx)) }
        } else {
            val vars = listOf("t") + nombres
            val a = compilar(CampoRetardo.DERIVA, e.deriva, vars, n, contexto)
            val b = compilar(CampoRetardo.DIFUSION, e.difusion, vars, n, contexto)
            val x0 = partes(e.x0).map { numero(CampoRetardo.X0, it, contexto) }
            if (x0.size != n) throw FalloCampo(CampoRetardo.X0, Motivo.Texto("un valor por estado ($n)"))
            val trayectorias = entero(CampoRetardo.TRAYECTORIAS, e.trayectorias).also { if (it !in 1..100_000) throw FalloCampo(CampoRetardo.TRAYECTORIAS, Motivo.Texto("entre 1 y 100000")) }
            val semilla = numero(CampoRetardo.SEMILLA, e.semilla, contexto).toLong()
            fun ev(fs: List<FuncionReal>) = { t: Double, x: DoubleArray -> val arg = DoubleArray(n + 1); arg[0] = t; for (i in 0 until n) arg[1 + i] = x[i]; DoubleArray(n) { fs[it].evaluar(arg) } }
            val p = ProblemaEstocastico(ev(a), ev(b), x0.toDoubleArray(), t0, t1)
            when (e.operacion) {
                OperacionRetardo.ORDENES -> PlanRetardo(MetodoId.EDE_ORDEN, nombres) { ctx -> r(Estocasticas.ordenes(p, trayectorias.coerceAtMost(5000), semilla, ctx = ctx)) }
                else -> {
                    val pasos = entero(CampoRetardo.PASOS, e.pasos).also { if (it !in 1..1_000_000) throw FalloCampo(CampoRetardo.PASOS, Motivo.Texto("entre 1 y 10⁶")) }
                    val esquema = if (e.operacion == OperacionRetardo.MILSTEIN) EsquemaEde.MILSTEIN else EsquemaEde.EULER_MARUYAMA
                    PlanRetardo(esquema.metodo, nombres) { ctx -> r(Estocasticas.simular(p, esquema, pasos, trayectorias, semilla, ctx = ctx)) }
                }
            }
        }
        plan to null
    } catch (x: FalloCampo) {
        null to Fallo(x.campo, x.motivo)
    }
}

/** Módulo «Retardos y EDE» (fase 25F, nivel Avanzado). */
class RetardosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoRetardo())
    val estado: StateFlow<EstadoRetardo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaRetardo) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.RETARDOS)?.let { m -> OperacionRetardo.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploRetardo) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("sol")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteRetardo.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaRetardo.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaRetardo.Nada, enCurso = true) }
        val dibujos = AtomicReference<DibujosRetardo?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) dibujos.set(plan.dibujar(r.valor))
                r
            },
            sesion.limites, largo = entrada.operacion.estocastica,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaRetardo.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, dibujos.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
