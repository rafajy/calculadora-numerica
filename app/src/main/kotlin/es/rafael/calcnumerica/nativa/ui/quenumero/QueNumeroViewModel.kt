package es.rafael.calcnumerica.nativa.ui.quenumero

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
import es.rafael.calcnumerica.core.numtheory.Reconocimiento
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

/** El formulario de «¿Qué número es?» (fase 25D): el número (una expresión; por omisión Ans) y sus cifras fiables (vacío: todas). */
data class EntradaQueNumero(val numero: String = "Ans", val cifras: String = "")

enum class CampoQueNumero(@StringRes val nombre: Int) { NUMERO(R.string.qn_numero), CIFRAS(R.string.qn_cifras) }

/** Los ejemplos del plan. */
enum class EjemploQueNumero(@StringRes val nombre: Int, val entrada: EntradaQueNumero) {
    ZETA2(R.string.qn_ej_zeta2, EntradaQueNumero("1.6449340668482264")),
    PI4(R.string.qn_ej_pi4, EntradaQueNumero("0.7853981633974483")),
    RAIZ2PI(R.string.qn_ej_raiz2pi, EntradaQueNumero("2.5066282746310002")),
    RAIZ2(R.string.qn_ej_raiz2, EntradaQueNumero("1.4142135623730951")),
    REDONDEADO(R.string.qn_ej_redondeado, EntradaQueNumero("0.785398", "6")),
    NADA(R.string.qn_ej_nada, EntradaQueNumero("0.3819660112501052 + 1e-7")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploQueNumero.queMuestra: Int
    get() = when (this) {
    EjemploQueNumero.ZETA2 -> R.string.qn_qm_zeta2
    EjemploQueNumero.PI4 -> R.string.qn_qm_pi4
    EjemploQueNumero.RAIZ2PI -> R.string.qn_qm_raiz2pi
    EjemploQueNumero.RAIZ2 -> R.string.qn_qm_raiz2
    EjemploQueNumero.REDONDEADO -> R.string.qn_qm_redondeado
    EjemploQueNumero.NADA -> R.string.qn_qm_nada
    }


sealed interface SalidaQueNumero {
    data object Nada : SalidaQueNumero
    data class ErrorEntrada(val campo: CampoQueNumero, val motivo: Motivo) : SalidaQueNumero
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaQueNumero? = null) : SalidaQueNumero
}

data class EstadoQueNumero(val entrada: EntradaQueNumero = EntradaQueNumero(), val salida: SalidaQueNumero = SalidaQueNumero.Nada, val enCurso: Boolean = false)

internal class PlanQueNumero(val x: Double, val cifras: Double) {
    val metodo = MetodoId.RECONOCER_CONSTANTE

    @Suppress("UNCHECKED_CAST")
    fun ejecutar(@Suppress("UNUSED_PARAMETER") ctx: ContextoCalculo): Resultado<ConSalidas> = Reconocimiento.reconocer(x, cifras) as Resultado<ConSalidas>
}

internal object InterpreteQueNumero {
    class Fallo(val campo: CampoQueNumero, val motivo: Motivo)

    fun planear(e: EntradaQueNumero, contexto: Contexto): Pair<PlanQueNumero?, Fallo?> {
        if (e.numero.isBlank()) return null to Fallo(CampoQueNumero.NUMERO, Motivo.Falta)
        val x = InterpreteRaices.escalar(e.numero, contexto) ?: return null to Fallo(CampoQueNumero.NUMERO, Motivo.NoEsNumero)
        val cifras = if (e.cifras.isBlank()) Reconocimiento.CIFRAS_DOUBLE else {
            val c = InterpreteRaices.escalar(e.cifras, contexto) ?: return null to Fallo(CampoQueNumero.CIFRAS, Motivo.NoEsNumero)
            if (!(c >= 1 && c <= 15.65)) return null to Fallo(CampoQueNumero.CIFRAS, Motivo.Texto("entre 1 y 15,65"))
            c
        }
        return PlanQueNumero(x, cifras) to null
    }
}

/** Módulo «¿Qué número es?» (fase 25D, nivel Intermedio). */
class QueNumeroViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoQueNumero())
    val estado: StateFlow<EstadoQueNumero> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaQueNumero) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploQueNumero) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** Desde la calculadora: el último resultado (Ans), con todas sus cifras. */
    fun desdeAns() {
        cambiar(EntradaQueNumero())
        calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteQueNumero.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaQueNumero.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaQueNumero.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaQueNumero.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada), enCurso = false) }
        }
    }
}
