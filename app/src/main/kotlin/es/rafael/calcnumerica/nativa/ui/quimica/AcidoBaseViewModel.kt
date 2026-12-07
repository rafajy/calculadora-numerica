package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.chem.AcidoBase
import es.rafael.calcnumerica.core.chem.ComponenteAB
import es.rafael.calcnumerica.core.chem.EquilibrioAB
import es.rafael.calcnumerica.core.chem.ValoracionAB
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosAcidoBase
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

/** Las dos operaciones del módulo «Ácido-base» (fase 26F). */
val OPERACIONES_ACIDO_BASE: List<MetodoId> = listOf(MetodoId.QUIM_PH, MetodoId.QUIM_VALORACION)

/** El formulario de «Ácido-base». */
data class EntradaAcidoBase(
    val operacion: MetodoId = MetodoId.QUIM_PH,
    /** Los componentes de la disolución (pH) o del analito (valoración), uno por línea. */
    val componentes: String = "ácido, 0.1, 4.74",
    /** El titulante: un componente. */
    val titulante: String = "base fuerte, 0.1",
    /** El volumen del analito (mL). */
    val v0: String = "25",
    /** El volumen final de titulante (mL). */
    val vFinal: String = "50",
    val puntos: String = "401",
    val pKw: String = "14",
)

enum class CampoAB(@StringRes val nombre: Int) {
    COMPONENTES(R.string.ab_campo_componentes), TITULANTE(R.string.ab_campo_titulante), V0(R.string.ab_campo_v0), V_FINAL(R.string.ab_campo_v_final),
    PUNTOS(R.string.ab_campo_puntos), PKW(R.string.ab_campo_pkw),
}

/** Los ejemplos: ácido débil, HCl muy diluido, tampón, fosfórico, amoniaco y cuatro valoraciones. */
enum class EjemploAB(@StringRes val nombre: Int, val entrada: EntradaAcidoBase) {
    ACETICO(R.string.ab_ej_acetico, EntradaAcidoBase()),
    DILUIDO(R.string.ab_ej_diluido, EntradaAcidoBase(componentes = "ácido fuerte, 1e-8")),
    TAMPON(R.string.ab_ej_tampon, EntradaAcidoBase(componentes = "ácido, 0.1, 4.76\nsal de ácido, 0.1, 4.76")),
    FOSFORICO(R.string.ab_ej_fosforico, EntradaAcidoBase(componentes = "ácido, 0.1, 2.15, 7.20, 12.35")),
    AMONIACO(R.string.ab_ej_amoniaco, EntradaAcidoBase(componentes = "base, 0.1, 9.25")),
    CARBONATO(R.string.ab_ej_carbonato, EntradaAcidoBase(componentes = "sal de ácido, 0.05, 6.35, 10.33")),
    VAL_FUERTE(R.string.ab_ej_val_fuerte, EntradaAcidoBase(operacion = MetodoId.QUIM_VALORACION, componentes = "ácido fuerte, 0.1")),
    VAL_ACETICO(R.string.ab_ej_val_acetico, EntradaAcidoBase(operacion = MetodoId.QUIM_VALORACION, componentes = "ácido, 0.1, 4.76")),
    VAL_FOSFORICO(R.string.ab_ej_val_fosforico, EntradaAcidoBase(operacion = MetodoId.QUIM_VALORACION, componentes = "ácido, 0.1, 2.15, 7.20, 12.35", v0 = "10", vFinal = "35")),
    VAL_AMONIACO(R.string.ab_ej_val_amoniaco, EntradaAcidoBase(operacion = MetodoId.QUIM_VALORACION, componentes = "base, 0.1, 9.25", titulante = "ácido fuerte, 0.1")),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploAB.queMuestra: Int
    get() = when (this) {
        EjemploAB.ACETICO -> R.string.ab_qm_acetico
        EjemploAB.DILUIDO -> R.string.ab_qm_diluido
        EjemploAB.TAMPON -> R.string.ab_qm_tampon
        EjemploAB.FOSFORICO -> R.string.ab_qm_fosforico
        EjemploAB.AMONIACO -> R.string.ab_qm_amoniaco
        EjemploAB.CARBONATO -> R.string.ab_qm_carbonato
        EjemploAB.VAL_FUERTE -> R.string.ab_qm_val_fuerte
        EjemploAB.VAL_ACETICO -> R.string.ab_qm_val_acetico
        EjemploAB.VAL_FOSFORICO -> R.string.ab_qm_val_fosforico
        EjemploAB.VAL_AMONIACO -> R.string.ab_qm_val_amoniaco
    }

class PresentacionAB(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaAB {
    data object Nada : SalidaAB
    data class ErrorEntrada(val campo: CampoAB, val motivo: Motivo) : SalidaAB
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionAB?, val entrada: EntradaAcidoBase? = null) : SalidaAB
}

data class EstadoAcidoBase(val entrada: EntradaAcidoBase = EntradaAcidoBase(), val salida: SalidaAB = SalidaAB.Nada, val enCurso: Boolean = false)

internal class PlanAB(val metodo: MetodoId, private val componentes: List<ComponenteAB>, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionAB? = when (v) {
        is EquilibrioAB -> PresentacionAB(componentes.firstOrNull { it.debil }?.let { GraficosAcidoBase.especiacion(AcidoBase.especiacion(it), v.ph) }, null)
        is ValoracionAB -> PresentacionAB(GraficosAcidoBase.curva(v), GraficosAcidoBase.derivada(v))
        else -> null
    }
}

internal object InterpreteAB {
    class Fallo(val campo: CampoAB, val motivo: Motivo)

    private class FalloCampo(val campo: CampoAB, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoAB, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun componentes(campo: CampoAB, texto: String): List<ComponenteAB> = when (val r = AcidoBase.leer(texto)) {
        is Resultado.Exito -> r.valor.componentes
        is Resultado.Fallo -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
    }

    fun planear(e: EntradaAcidoBase, contexto: Contexto): Pair<PlanAB?, Fallo?> = try {
        val comp = componentes(CampoAB.COMPONENTES, e.componentes)
        val pkw = numero(CampoAB.PKW, e.pKw, contexto)
        val plan = if (e.operacion == MetodoId.QUIM_VALORACION) {
            val t = componentes(CampoAB.TITULANTE, e.titulante)
            if (t.size != 1) throw FalloCampo(CampoAB.TITULANTE, Motivo.Texto("el titulante es un solo componente"))
            val v0 = numero(CampoAB.V0, e.v0, contexto).also { if (!(it > 0)) throw FalloCampo(CampoAB.V0, Motivo.Texto("debe ser positivo")) }
            val vf = numero(CampoAB.V_FINAL, e.vFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoAB.V_FINAL, Motivo.Texto("debe ser positivo")) }
            val n = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoAB.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            if (n !in 21..AcidoBase.MAX_PUNTOS) throw FalloCampo(CampoAB.PUNTOS, Motivo.Texto("entre 21 y ${AcidoBase.MAX_PUNTOS}"))
            PlanAB(e.operacion, comp) { ctx -> AcidoBase.valorar(comp, v0, t[0], vf, n, pkw, ctx) }
        } else {
            PlanAB(e.operacion, comp) { ctx -> AcidoBase.ph(comp, pkw, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Ácido-base» (fase 26F). */
class AcidoBaseViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoAcidoBase())
    val estado: StateFlow<EstadoAcidoBase> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaAcidoBase) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploAB) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "ph"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteAB.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaAB.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaAB.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionAB?>(null)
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
                it.copy(salida = SalidaAB.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
