package es.rafael.calcnumerica.nativa.ui.fisica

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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.Circuito
import es.rafael.calcnumerica.core.physics.Circuitos
import es.rafael.calcnumerica.core.physics.DiagramaBode
import es.rafael.calcnumerica.core.physics.InicioTransitorio
import es.rafael.calcnumerica.core.physics.SolucionTransitoria
import es.rafael.calcnumerica.core.plot.GraficosBode
import es.rafael.calcnumerica.core.plot.GraficosCircuitos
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

/** Los cuatro análisis del módulo, en el orden del menú. */
val OPERACIONES_CIRCUITOS: List<MetodoId> = listOf(MetodoId.CIRC_CONTINUA, MetodoId.CIRC_ALTERNA, MetodoId.CIRC_BODE, MetodoId.CIRC_TRANSITORIO)

/** El formulario de «Circuitos» (fase 24A). */
data class EntradaCircuitos(
    val operacion: MetodoId = MetodoId.CIRC_CONTINUA,
    val netlist: String = "V1 1 0 10\nR1 1 2 1k\nR2 2 0 3k",
    /** Alterna: la frecuencia (vacío: la de la fuente senoidal). */
    val frecuencia: String = "",
    /** Bode: la fuente de entrada (vacío: la primera de tensión) y la salida. */
    val entrada: String = "",
    val salida: String = "V(2)",
    val fMin: String = "1",
    val fMax: String = "1e5",
    val puntos: String = "40",
    val tFinal: String = "5m",
    val paso: String = "1u",
    val desdeContinua: Boolean = false,
)

enum class CampoCirc(@StringRes val nombre: Int) {
    NETLIST(R.string.ci_campo_netlist), FRECUENCIA(R.string.ci_campo_frecuencia), ENTRADA(R.string.ci_campo_entrada), SALIDA(R.string.ci_campo_salida),
    F_MIN(R.string.ci_campo_f_min), F_MAX(R.string.ci_campo_f_max), PUNTOS(R.string.ci_campo_puntos), T_FINAL(R.string.ci_campo_t_final), PASO(R.string.ci_campo_paso),
}

private const val NETLIST_RLC = "V1 1 0 DC 1 AC 1\nR1 1 2 10\nL1 2 3 10m\nC1 3 0 10u"

/** Los ejemplos: los dos de continua, la carga RC y el RLC (validación del fichero), la resonancia y un filtro, y el RLC en alterna. */
enum class EjemploCirc(@StringRes val nombre: Int, val entrada: EntradaCircuitos) {
    DIVISOR(R.string.ci_ej_divisor, EntradaCircuitos()),
    WHEATSTONE(R.string.ci_ej_wheatstone, EntradaCircuitos(netlist = "V1 1 0 10\nR1 1 2 100\nR2 1 3 200\nR3 2 0 300\nR4 3 0 400\nR5 2 3 500")),
    RC(R.string.ci_ej_rc, EntradaCircuitos(operacion = MetodoId.CIRC_TRANSITORIO, netlist = "V1 1 0 DC 5\nR1 1 2 1k\nC1 2 0 1u", tFinal = "5m", paso = "1u")),
    RLC(R.string.ci_ej_rlc, EntradaCircuitos(operacion = MetodoId.CIRC_TRANSITORIO, netlist = NETLIST_RLC, tFinal = "10m", paso = "1u")),
    RESONANCIA(R.string.ci_ej_resonancia, EntradaCircuitos(operacion = MetodoId.CIRC_BODE, netlist = NETLIST_RLC, salida = "V(1,2)", fMin = "10", fMax = "100k", puntos = "40")),
    FILTRO(R.string.ci_ej_filtro, EntradaCircuitos(operacion = MetodoId.CIRC_BODE, netlist = "V1 ent 0 AC 1\nR1 ent sal 1k\nC1 sal 0 1u", salida = "V(sal)", fMin = "1", fMax = "100k", puntos = "40")),
    ALTERNA(R.string.ci_ej_alterna, EntradaCircuitos(operacion = MetodoId.CIRC_ALTERNA, netlist = NETLIST_RLC, frecuencia = "1000")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCirc.queMuestra: Int
    get() = when (this) {
    EjemploCirc.DIVISOR -> R.string.ci_qm_divisor
    EjemploCirc.WHEATSTONE -> R.string.ci_qm_wheatstone
    EjemploCirc.RC -> R.string.ci_qm_rc
    EjemploCirc.RLC -> R.string.ci_qm_rlc
    EjemploCirc.RESONANCIA -> R.string.ci_qm_resonancia
    EjemploCirc.FILTRO -> R.string.ci_qm_filtro
    EjemploCirc.ALTERNA -> R.string.ci_qm_alterna
    }


/** Lo preparado en segundo plano: las escenas con su título. */
class PresentacionCirc(val escenas: List<Pair<Int, PlotScene>>)

sealed interface SalidaCirc {
    data object Nada : SalidaCirc
    data class ErrorEntrada(val campo: CampoCirc, val motivo: Motivo) : SalidaCirc
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionCirc?, val entrada: EntradaCircuitos? = null) : SalidaCirc
}

data class EstadoCircuitos(val entrada: EntradaCircuitos = EntradaCircuitos(), val salida: SalidaCirc = SalidaCirc.Nada, val enCurso: Boolean = false)

internal class PlanCirc(
    val metodo: MetodoId, val circuito: Circuito, val frecuencia: Double? = null, val entrada: String? = null, val salida: String = "",
    val fMin: Double = 1.0, val fMax: Double = 10.0, val puntos: Int = 10, val tFinal: Double = 1.0, val paso: Double = 1.0, val inicio: InicioTransitorio = InicioTransitorio.REPOSO,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.CIRC_ALTERNA -> Circuitos.alterna(circuito, frecuencia, ctx)
        MetodoId.CIRC_BODE -> Circuitos.bode(circuito, entrada, salida, fMin, fMax, puntos, ctx)
        MetodoId.CIRC_TRANSITORIO -> Circuitos.transitorio(circuito, tFinal, paso, inicio, ctx)
        else -> Circuitos.continua(circuito, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionCirc? = when (v) {
        is DiagramaBode -> GraficosBode.de(v).let { (m, f) -> PresentacionCirc(listOf(R.string.ci_grafica_magnitud to m, R.string.ci_grafica_fase to f)) }
        is SolucionTransitoria -> PresentacionCirc(
            listOfNotNull(
                GraficosCircuitos.tensiones(v)?.let { R.string.ci_grafica_tensiones to it },
                GraficosCircuitos.corrientes(v)?.let { R.string.ci_grafica_corrientes to it },
                GraficosCircuitos.energia(v)?.let { R.string.ci_grafica_energia to it },
            ),
        )
        else -> null
    }
}

internal object InterpreteCirc {
    class Fallo(val campo: CampoCirc, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCirc, val motivo: Motivo) : ExcepcionLigera(null)

    /** Un número con sufijo SPICE («10k», «1u») o una expresión de la calculadora. */
    private fun numero(campo: CampoCirc, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return Circuitos.valor(texto.trim()) ?: InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    fun planear(e: EntradaCircuitos, contexto: Contexto): Pair<PlanCirc?, Fallo?> = try {
        val c = when (val r = Circuitos.leer(e.netlist)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> throw FalloCampo(CampoCirc.NETLIST, Motivo.Texto(r.error.mensaje))
        }
        when (e.operacion) {
            MetodoId.CIRC_ALTERNA -> {
                val f = if (e.frecuencia.isBlank()) null else numero(CampoCirc.FRECUENCIA, e.frecuencia, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCirc.FRECUENCIA, Motivo.Texto("debe ser positiva")) }
                PlanCirc(e.operacion, c, frecuencia = f) to null
            }
            MetodoId.CIRC_BODE -> {
                if (e.salida.isBlank()) throw FalloCampo(CampoCirc.SALIDA, Motivo.Falta)
                val a = numero(CampoCirc.F_MIN, e.fMin, contexto)
                val b = numero(CampoCirc.F_MAX, e.fMax, contexto)
                if (!(a > 0)) throw FalloCampo(CampoCirc.F_MIN, Motivo.Texto("debe ser positiva"))
                if (!(b > a)) throw FalloCampo(CampoCirc.F_MAX, Motivo.Texto("debe ser mayor que la mínima"))
                val p = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoCirc.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
                if (p !in 2..1000) throw FalloCampo(CampoCirc.PUNTOS, Motivo.Texto("entre 2 y 1000"))
                if (e.entrada.isNotBlank() && c.elemento(e.entrada.trim())?.fuente == null) throw FalloCampo(CampoCirc.ENTRADA, Motivo.Texto("«${e.entrada.trim()}» no es una fuente del circuito"))
                PlanCirc(e.operacion, c, entrada = e.entrada.ifBlank { null }, salida = e.salida, fMin = a, fMax = b, puntos = p) to null
            }
            MetodoId.CIRC_TRANSITORIO -> {
                val t = numero(CampoCirc.T_FINAL, e.tFinal, contexto)
                if (!(t > 0)) throw FalloCampo(CampoCirc.T_FINAL, Motivo.Texto("debe ser positivo"))
                val h = numero(CampoCirc.PASO, e.paso, contexto)
                if (!(h > 0)) throw FalloCampo(CampoCirc.PASO, Motivo.Texto("debe ser positivo"))
                if (t / h > Circuitos.MAX_PASOS) throw FalloCampo(CampoCirc.PASO, Motivo.Texto("son demasiados pasos (como mucho ${Circuitos.MAX_PASOS}): aumente h"))
                PlanCirc(e.operacion, c, tFinal = t, paso = h, inicio = if (e.desdeContinua) InicioTransitorio.CONTINUA else InicioTransitorio.REPOSO) to null
            }
            else -> PlanCirc(e.operacion, c) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Circuitos» (fase 24A). */
class CircuitosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCircuitos())
    val estado: StateFlow<EstadoCircuitos> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCircuitos) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCirc) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("circ")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCirc.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCirc.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCirc.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionCirc?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaCirc.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
