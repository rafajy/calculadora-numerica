package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.CurvaFI
import es.rafael.calcnumerica.core.bio.ModeloNeurona
import es.rafael.calcnumerica.core.bio.Neuronas
import es.rafael.calcnumerica.core.bio.SimulacionNeurona
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosNeuronas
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

/** Los dos modelos del módulo «Neuronas» (fase 26H). */
val OPERACIONES_NEURONAS: List<MetodoId> = listOf(MetodoId.BIO_NEURONA_HH, MetodoId.BIO_NEURONA_FHN)

/** Simular con una corriente o barrer la corriente (curva f–I y bifurcación). */
enum class ModoNeurona(@StringRes val nombre: Int) { SIMULAR(R.string.ne_modo_simular), BARRIDO(R.string.ne_modo_barrido) }

/** El formulario de «Neuronas». */
data class EntradaNeuronas(
    val operacion: MetodoId = MetodoId.BIO_NEURONA_HH,
    val modo: ModoNeurona = ModoNeurona.SIMULAR,
    val corriente: String = "10",
    val tFinal: String = "100",
    val iMin: String = "0",
    val iMax: String = "15",
    val puntos: String = "16",
)

enum class CampoNeu(@StringRes val nombre: Int) {
    CORRIENTE(R.string.ne_campo_corriente), T_FINAL(R.string.ne_campo_t_final), I_MIN(R.string.ne_campo_i_min), I_MAX(R.string.ne_campo_i_max), PUNTOS(R.string.ne_campo_puntos),
}

/** Los ejemplos: un tren de potenciales en HH, un estímulo subumbral, la curva f–I de HH, FHN oscilando y su bifurcación. */
enum class EjemploNeu(@StringRes val nombre: Int, val entrada: EntradaNeuronas) {
    HH_TREN(R.string.ne_ej_hh_tren, EntradaNeuronas()),
    HH_SUBUMBRAL(R.string.ne_ej_hh_subumbral, EntradaNeuronas(corriente = "3")),
    HH_FI(R.string.ne_ej_hh_fi, EntradaNeuronas(modo = ModoNeurona.BARRIDO, iMin = "0", iMax = "15", puntos = "16", tFinal = "200")),
    FHN_CICLO(R.string.ne_ej_fhn_ciclo, EntradaNeuronas(operacion = MetodoId.BIO_NEURONA_FHN, corriente = "0.5", tFinal = "200")),
    FHN_HOPF(R.string.ne_ej_fhn_hopf, EntradaNeuronas(operacion = MetodoId.BIO_NEURONA_FHN, modo = ModoNeurona.BARRIDO, iMin = "0", iMax = "1.5", puntos = "16", tFinal = "300")),
    HH_FUERTE(R.string.ne_ej_hh_fuerte, EntradaNeuronas(corriente = "15")),
    FHN_REPOSO(R.string.ne_ej_fhn_reposo, EntradaNeuronas(operacion = MetodoId.BIO_NEURONA_FHN, corriente = "0", tFinal = "100")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploNeu.queMuestra: Int
    get() = when (this) {
    EjemploNeu.HH_TREN -> R.string.ne_qm_hh_tren
    EjemploNeu.HH_SUBUMBRAL -> R.string.ne_qm_hh_subumbral
    EjemploNeu.HH_FI -> R.string.ne_qm_hh_fi
    EjemploNeu.FHN_CICLO -> R.string.ne_qm_fhn_ciclo
    EjemploNeu.FHN_HOPF -> R.string.ne_qm_fhn_hopf
    EjemploNeu.HH_FUERTE -> R.string.ne_qm_hh_fuerte
    EjemploNeu.FHN_REPOSO -> R.string.ne_qm_fhn_reposo
    }


class PresentacionNeu(val primera: PlotScene?, val segunda: PlotScene?, val tercera: PlotScene?)

sealed interface SalidaNeu {
    data object Nada : SalidaNeu
    data class ErrorEntrada(val campo: CampoNeu, val motivo: Motivo) : SalidaNeu
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionNeu?, val entrada: EntradaNeuronas? = null) : SalidaNeu
}

data class EstadoNeuronas(val entrada: EntradaNeuronas = EntradaNeuronas(), val salida: SalidaNeu = SalidaNeu.Nada, val enCurso: Boolean = false)

internal class PlanNeu(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionNeu? = when (v) {
        is SimulacionNeurona -> PresentacionNeu(GraficosNeuronas.voltaje(v), GraficosNeuronas.fases(v), GraficosNeuronas.compuertas(v))
        is CurvaFI -> PresentacionNeu(GraficosNeuronas.frecuencias(v), GraficosNeuronas.estabilidad(v), null)
        else -> null
    }
}

internal object InterpreteNeu {
    class Fallo(val campo: CampoNeu, val motivo: Motivo)

    private class FalloCampo(val campo: CampoNeu, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoNeu, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    fun planear(e: EntradaNeuronas, contexto: Contexto): Pair<PlanNeu?, Fallo?> = try {
        val modelo = if (e.operacion == MetodoId.BIO_NEURONA_HH) ModeloNeurona.HODGKIN_HUXLEY else ModeloNeurona.FITZHUGH_NAGUMO
        val tope = if (modelo == ModeloNeurona.HODGKIN_HUXLEY) 1000.0 else 100.0
        val t = numero(CampoNeu.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoNeu.T_FINAL, Motivo.Texto("debe ser positivo")) }
        if (t > (if (modelo == ModeloNeurona.HODGKIN_HUXLEY) 20_000.0 else 100_000.0)) throw FalloCampo(CampoNeu.T_FINAL, Motivo.Texto("demasiado largo"))
        val plan = if (e.modo == ModoNeurona.SIMULAR) {
            val i = numero(CampoNeu.CORRIENTE, e.corriente, contexto).also { if (kotlin.math.abs(it) > tope) throw FalloCampo(CampoNeu.CORRIENTE, Motivo.Texto("|I| ≤ ${tope.toInt()}")) }
            PlanNeu(e.operacion) { ctx -> Neuronas.simular(modelo, i, t, null, 2001, ctx) }
        } else {
            val a = numero(CampoNeu.I_MIN, e.iMin, contexto)
            val b = numero(CampoNeu.I_MAX, e.iMax, contexto)
            if (kotlin.math.abs(a) > tope) throw FalloCampo(CampoNeu.I_MIN, Motivo.Texto("|I| ≤ ${tope.toInt()}"))
            if (kotlin.math.abs(b) > tope) throw FalloCampo(CampoNeu.I_MAX, Motivo.Texto("|I| ≤ ${tope.toInt()}"))
            if (!(b > a)) throw FalloCampo(CampoNeu.I_MAX, Motivo.Texto("mayor que I mín"))
            val n = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoNeu.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            if (n !in 2..Neuronas.MAX_PUNTOS) throw FalloCampo(CampoNeu.PUNTOS, Motivo.Texto("entre 2 y ${Neuronas.MAX_PUNTOS}"))
            PlanNeu(e.operacion) { ctx -> Neuronas.barrido(modelo, a, b, n, t, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Neuronas» (fase 26H). */
class NeuronasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoNeuronas())
    val estado: StateFlow<EstadoNeuronas> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaNeuronas) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploNeu) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "neurona"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteNeu.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaNeu.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaNeu.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionNeu?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = entrada.modo == ModoNeurona.BARRIDO,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaNeu.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
