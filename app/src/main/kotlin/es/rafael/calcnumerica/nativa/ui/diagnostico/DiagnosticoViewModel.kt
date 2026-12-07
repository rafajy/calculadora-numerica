package es.rafael.calcnumerica.nativa.ui.diagnostico

import java.lang.System
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.SumaCompensada
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo último que se calculó en el campo de expresión: el texto (para señalar el error) y su resultado. */
data class SalidaExpresion(val texto: String, val resultado: Resultado<Valor>)

/** Una variable de la sesión: [fuente] es su expresión si es viva, o `null` si guarda un valor fijo. */
data class LineaVariable(val nombre: String, val fuente: String?, val valor: Valor?)

/** Estado de la pantalla de diagnóstico. */
data class EstadoDiagnostico(
    val trabajo: EstadoTrabajo<Valor.Escalar> = EstadoTrabajo.Inactivo,
    val duracionMs: Long? = null,
    /** Valor exacto (mpmath) para comparar, si se conoce para ese número de términos. */
    val referencia: Double? = null,
    val salidaExpresion: SalidaExpresion? = null,
    val ans: Valor? = null,
    val variables: List<LineaVariable> = emptyList(),
    val funciones: List<String> = emptyList(),
    val modoAngulo: ModoAngulo = ModoAngulo.RADIANES,
)

class DiagnosticoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    // antes de cada cálculo largo se guarda una copia de recuperación del proyecto (rotación de 3, SPEC §3)
    private val ejecutor = EjecutorCalculos(viewModelScope, alIniciarLargo = { sesion.hacerCopiaDeRecuperacion() })
    private val ejecutorExpresiones = EjecutorCalculos(viewModelScope)
    private val interprete = sesion.interprete
    private val _estado = MutableStateFlow(EstadoDiagnostico())
    val estado: StateFlow<EstadoDiagnostico> = _estado
    private var observador: Job? = null
    private var observadorExpresion: Job? = null

    /**
     * Evalúa [texto] en la sesión (variables y funciones persisten mientras viva el ViewModel). Se ejecuta
     * fuera del hilo principal y es cancelable, como cualquier cálculo.
     */
    fun calcular(texto: String) {
        observadorExpresion?.cancel()
        observadorExpresion = viewModelScope.launch {
            sesion.esperarCarga()
            val flujo = ejecutorExpresiones.lanzar(Trabajo { ctx -> interprete.ejecutar(texto, ctx) }, sesion.limites, largo = false)
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<Valor>
            sesion.sincronizar()
            val vista = withContext(Dispatchers.Default) { vistaSesion() }
            _estado.update {
                it.copy(
                    salidaExpresion = SalidaExpresion(texto, fin.resultado),
                    ans = vista.ans,
                    variables = vista.variables,
                    funciones = vista.funciones,
                )
            }
        }
    }

    /** Radianes o grados para `sin`, `cos`, `tan`, sus inversas y `arg`; afecta a lo que se calcule a partir de ahora. */
    fun cambiarModoAngulo(modo: ModoAngulo) {
        _estado.update { it.copy(modoAngulo = modo) }
        viewModelScope.launch { sesion.cambiarModoAngulo(modo) } // se guarda con el proyecto
    }

    /** «Guardar en variable» desde cualquier tarjeta de resultado de este módulo. */
    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun nombreSugerido(): String = sesion.nombreLibre("r")

    private class VistaSesion(val ans: Valor?, val variables: List<LineaVariable>, val funciones: List<String>)

    private fun vistaSesion(): VistaSesion {
        val c = interprete.contexto
        return VistaSesion(
            ans = c.ans,
            variables = c.nombresVariables().map { LineaVariable(it, c.fuenteDe(it), interprete.valorDe(it)) },
            funciones = c.nombresFunciones().map { (interprete.valorDe(it) as? Valor.FuncionDefinida)?.descripcion ?: it },
        )
    }

    /**
     * Lanza la suma de Basilea de [terminos] términos con el límite de tiempo [maxTiempoMs].
     *
     * Esta demostración declara sus propios límites: sus términos no son evaluaciones de una función
     * del usuario, así que no se les aplica el tope por defecto de evaluaciones (10⁷), que cortaría la
     * suma de 10⁹ términos al 1 %.
     */
    fun sumar(terminos: Long, maxTiempoMs: Long = TIEMPO_MAXIMO_DEMO_MS) {
        val inicioNs = System.nanoTime()
        val flujo = ejecutor.lanzar(
            trabajo = SumaCompensada.trabajoBasilea(terminos),
            limites = Limites(
                maxEvaluaciones = Long.MAX_VALUE,
                maxTiempoMs = maxTiempoMs,
                maxCeldas = Limites.Predeterminados.maxCeldas,
            ),
            largo = true,
        )
        observador?.cancel()
        _estado.update { it.copy(trabajo = EstadoTrabajo.EnCurso(null, null), duracionMs = null, referencia = REFERENCIAS[terminos]) }
        observador = viewModelScope.launch {
            flujo.transformWhile { emit(it); it !is EstadoTrabajo.Terminado }.collect { t ->
                _estado.update {
                    it.copy(
                        trabajo = t,
                        duracionMs = if (t is EstadoTrabajo.Terminado) (System.nanoTime() - inicioNs) / 1_000_000L else null,
                    )
                }
            }
        }
    }

    fun cancelar() = ejecutor.cancelar()

    companion object {
        const val DIEZ_A_LA_7 = 10_000_000L
        const val DIEZ_A_LA_9 = 1_000_000_000L

        /** 10 minutos: holgado incluso para un móvil lento con 10⁹ términos. */
        const val TIEMPO_MAXIMO_DEMO_MS = 600_000L

        /** S(N) = ζ(2) − ψ₁(N+1) con mpmath 1.4.1 (tools/referencia/basilea.py), redondeado a double. */
        val REFERENCIAS: Map<Long, Double> = mapOf(
            DIEZ_A_LA_7 to 1.6449339668482315,
            DIEZ_A_LA_9 to 1.6449340658482265,
        )
    }
}
