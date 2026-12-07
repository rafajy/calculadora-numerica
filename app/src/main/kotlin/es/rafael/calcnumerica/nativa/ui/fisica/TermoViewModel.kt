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
import es.rafael.calcnumerica.core.physics.CicloTermo
import es.rafael.calcnumerica.core.physics.Ciclos
import es.rafael.calcnumerica.core.physics.EcuacionEstado
import es.rafael.calcnumerica.core.physics.EstadoInicial
import es.rafael.calcnumerica.core.physics.Gas
import es.rafael.calcnumerica.core.physics.IsotermasGas
import es.rafael.calcnumerica.core.physics.Termodinamica
import es.rafael.calcnumerica.core.plot.GraficosTermo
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

/** Las dos operaciones del módulo «Termodinámica» (fase 26L). */
val OPERACIONES_TERMO: List<MetodoId> = listOf(MetodoId.FIS_TERMO_GAS, MetodoId.FIS_TERMO_CICLO)

/** El nombre de cada ecuación de estado. */
val EcuacionEstado.nombreRes: Int get() = when (this) { EcuacionEstado.IDEAL -> R.string.tm_ec_ideal; EcuacionEstado.VAN_DER_WAALS -> R.string.tm_ec_vdw; EcuacionEstado.REDLICH_KWONG -> R.string.tm_ec_rk }

/** Para el informe, fuera de este paquete. */
fun nombreEcuacionEstado(e: EcuacionEstado): Int = e.nombreRes

/** El ciclo: los cuatro clásicos o uno escrito por procesos. */
enum class TipoCiclo(@StringRes val nombre: Int) { CARNOT(R.string.tm_ciclo_carnot), OTTO(R.string.tm_ciclo_otto), DIESEL(R.string.tm_ciclo_diesel), BRAYTON(R.string.tm_ciclo_brayton), ESCRITO(R.string.tm_ciclo_escrito) }

/** El formulario de «Termodinámica» (bar, L, K). */
data class EntradaTermo(
    val operacion: MetodoId = MetodoId.FIS_TERMO_GAS,
    val ecuacion: EcuacionEstado = EcuacionEstado.VAN_DER_WAALS,
    val a: String = "3.640",
    val b: String = "0.04267",
    val temperaturas: String = "260, 280, 300, 304, 320",
    val vMin: String = "0.06",
    val vMax: String = "1.5",
    val ciclo: TipoCiclo = TipoCiclo.CARNOT,
    val gamma: String = "1.4",
    val n: String = "1",
    val tc: String = "600",
    val tf: String = "300",
    val v1: String = "1",
    val v2: String = "3",
    val t1: String = "300",
    val r: String = "8",
    val t3: String = "1500",
    val rc: String = "2",
    val rp: String = "10",
    val pInicial: String = "2",
    val vInicial: String = "1",
    val procesos: String = "isobaro V = 3\nisocoro P = 1\nisobaro V = 1\nisocoro P = 2",
)

enum class CampoTm(@StringRes val nombre: Int) {
    A(R.string.tm_campo_a), B(R.string.tm_campo_b), TEMPERATURAS(R.string.tm_campo_temperaturas), V_MIN(R.string.tm_campo_v_min), V_MAX(R.string.tm_campo_v_max),
    GAMMA(R.string.tm_campo_gamma), N(R.string.tm_campo_n), TC(R.string.tm_campo_tc), TF(R.string.tm_campo_tf), V1(R.string.tm_campo_v1), V2(R.string.tm_campo_v2),
    T1(R.string.tm_campo_t1), R_COMP(R.string.tm_campo_r), T3(R.string.tm_campo_t3), RC(R.string.tm_campo_rc), RP(R.string.tm_campo_rp),
    P_INICIAL(R.string.tm_campo_p_inicial), V_INICIAL(R.string.tm_campo_v_inicial), PROCESOS(R.string.tm_campo_procesos),
}

/** Los ejemplos: CO₂ con Van der Waals y con Redlich–Kwong, el gas ideal y los ciclos de Carnot, Otto, Diesel, Brayton y uno escrito. */
enum class EjemploTm(@StringRes val nombre: Int, val entrada: EntradaTermo) {
    CO2_VDW(R.string.tm_ej_co2_vdw, EntradaTermo()),
    CO2_RK(R.string.tm_ej_co2_rk, EntradaTermo(ecuacion = EcuacionEstado.REDLICH_KWONG, a = "64.6", b = "0.02968", temperaturas = "260, 280, 300, 304, 320", vMin = "0.045")),
    IDEAL(R.string.tm_ej_ideal, EntradaTermo(ecuacion = EcuacionEstado.IDEAL, temperaturas = "200, 300, 400")),
    CARNOT(R.string.tm_ej_carnot, EntradaTermo(operacion = MetodoId.FIS_TERMO_CICLO)),
    OTTO(R.string.tm_ej_otto, EntradaTermo(operacion = MetodoId.FIS_TERMO_CICLO, ciclo = TipoCiclo.OTTO)),
    DIESEL(R.string.tm_ej_diesel, EntradaTermo(operacion = MetodoId.FIS_TERMO_CICLO, ciclo = TipoCiclo.DIESEL, r = "18")),
    BRAYTON(R.string.tm_ej_brayton, EntradaTermo(operacion = MetodoId.FIS_TERMO_CICLO, ciclo = TipoCiclo.BRAYTON, t3 = "1400")),
    ESCRITO(R.string.tm_ej_escrito, EntradaTermo(operacion = MetodoId.FIS_TERMO_CICLO, ciclo = TipoCiclo.ESCRITO, gamma = "1.6667")),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploTm.queMuestra: Int
    get() = when (this) {
        EjemploTm.CO2_VDW -> R.string.tm_qm_co2_vdw
        EjemploTm.CO2_RK -> R.string.tm_qm_co2_rk
        EjemploTm.IDEAL -> R.string.tm_qm_ideal
        EjemploTm.CARNOT -> R.string.tm_qm_carnot
        EjemploTm.OTTO -> R.string.tm_qm_otto
        EjemploTm.DIESEL -> R.string.tm_qm_diesel
        EjemploTm.BRAYTON -> R.string.tm_qm_brayton
        EjemploTm.ESCRITO -> R.string.tm_qm_escrito
    }

class PresentacionTm(val primera: PlotScene?)

sealed interface SalidaTm {
    data object Nada : SalidaTm
    data class ErrorEntrada(val campo: CampoTm, val motivo: Motivo) : SalidaTm
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionTm?, val entrada: EntradaTermo? = null) : SalidaTm
}

data class EstadoTermo(val entrada: EntradaTermo = EntradaTermo(), val salida: SalidaTm = SalidaTm.Nada, val enCurso: Boolean = false)

internal class PlanTm(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionTm? = when (v) {
        is IsotermasGas -> PresentacionTm(GraficosTermo.isotermas(v))
        is CicloTermo -> PresentacionTm(GraficosTermo.ciclo(v))
        else -> null
    }
}

internal object InterpreteTm {
    class Fallo(val campo: CampoTm, val motivo: Motivo)

    private class FalloCampo(val campo: CampoTm, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoTm, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoTm, texto: String, contexto: Contexto) = numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    fun planear(e: EntradaTermo, contexto: Contexto): Pair<PlanTm?, Fallo?> = try {
        val plan = if (e.operacion == MetodoId.FIS_TERMO_CICLO) {
            val gamma = numero(CampoTm.GAMMA, e.gamma, contexto).also { if (!(it > 1 && it <= 5.0 / 3 + 1e-4)) throw FalloCampo(CampoTm.GAMMA, Motivo.Texto("entre 1 (sin llegar) y 5/3")) }.coerceAtMost(5.0 / 3)
            val n = positivo(CampoTm.N, e.n, contexto)
            val def = when (e.ciclo) {
                TipoCiclo.CARNOT -> {
                    val tc = positivo(CampoTm.TC, e.tc, contexto)
                    val tf = positivo(CampoTm.TF, e.tf, contexto).also { if (it >= tc) throw FalloCampo(CampoTm.TF, Motivo.Texto("debe ser menor que la temperatura caliente")) }
                    val v1 = positivo(CampoTm.V1, e.v1, contexto)
                    val v2 = positivo(CampoTm.V2, e.v2, contexto).also { if (it <= v1) throw FalloCampo(CampoTm.V2, Motivo.Texto("la expansión isoterma: V₂ > V₁")) }
                    Ciclos.carnot(tc, tf, n, v1, v2)
                }
                TipoCiclo.OTTO -> Ciclos.otto(n, positivo(CampoTm.T1, e.t1, contexto), positivo(CampoTm.R_COMP, e.r, contexto), positivo(CampoTm.T3, e.t3, contexto))
                TipoCiclo.DIESEL -> Ciclos.diesel(n, positivo(CampoTm.T1, e.t1, contexto), positivo(CampoTm.R_COMP, e.r, contexto), positivo(CampoTm.RC, e.rc, contexto))
                TipoCiclo.BRAYTON -> Ciclos.brayton(n, positivo(CampoTm.T1, e.t1, contexto), positivo(CampoTm.RP, e.rp, contexto), positivo(CampoTm.T3, e.t3, contexto))
                TipoCiclo.ESCRITO -> {
                    val pasos = when (val r = Termodinamica.leerCiclo(e.procesos)) {
                        is Resultado.Exito -> r.valor.pasos
                        is Resultado.Fallo -> throw FalloCampo(CampoTm.PROCESOS, Motivo.Texto(r.error.mensaje))
                    }
                    EstadoInicial(positivo(CampoTm.P_INICIAL, e.pInicial, contexto), positivo(CampoTm.V_INICIAL, e.vInicial, contexto)) to pasos
                }
            }
            PlanTm(e.operacion) { Termodinamica.ciclo(def, gamma, n) }
        } else {
            val gas = if (e.ecuacion == EcuacionEstado.IDEAL) Gas(EcuacionEstado.IDEAL) else Gas(e.ecuacion, positivo(CampoTm.A, e.a, contexto), positivo(CampoTm.B, e.b, contexto))
            val t = e.temperaturas.split(',', ';', ' ').filter { it.isNotBlank() }.map { InterpreteRaices.escalar(it.trim(), contexto) ?: throw FalloCampo(CampoTm.TEMPERATURAS, Motivo.Texto("«${it.trim()}» no es un número")) }
            if (t.isEmpty()) throw FalloCampo(CampoTm.TEMPERATURAS, Motivo.Falta)
            if (t.size > Termodinamica.MAX_TEMPERATURAS) throw FalloCampo(CampoTm.TEMPERATURAS, Motivo.Texto("como mucho ${Termodinamica.MAX_TEMPERATURAS}"))
            if (t.any { it <= 0 }) throw FalloCampo(CampoTm.TEMPERATURAS, Motivo.Texto("deben ser positivas (K)"))
            val v0 = positivo(CampoTm.V_MIN, e.vMin, contexto).also { if (it <= gas.b) throw FalloCampo(CampoTm.V_MIN, Motivo.Texto("debe ser mayor que b")) }
            val v1 = positivo(CampoTm.V_MAX, e.vMax, contexto).also { if (it <= v0) throw FalloCampo(CampoTm.V_MAX, Motivo.Texto("debe ser mayor que V mínimo")) }
            PlanTm(e.operacion) { ctx -> Termodinamica.isotermas(gas, t.toDoubleArray(), v0, v1, 401, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Termodinámica» (fase 26L). */
class TermoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoTermo())
    val estado: StateFlow<EstadoTermo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaTermo) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploTm) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "termo"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteTm.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaTm.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaTm.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionTm?>(null)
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
                it.copy(salida = SalidaTm.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
