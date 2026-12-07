package es.rafael.calcnumerica.nativa.ui.diagnostico

import java.lang.System
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.BateriaReferencias
import es.rafael.calcnumerica.core.common.CasoReferencia
import es.rafael.calcnumerica.core.common.InformeBateria
import es.rafael.calcnumerica.core.common.Limites
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** Estado de «Comprobar este móvil»: en curso con su avance (fracción y caso), o el [informe] del último intento (también si se canceló). */
data class EstadoAutoverificacion(
    val enCurso: Boolean = false,
    val fraccion: Double = 0.0,
    val etapa: String = "",
    val informe: InformeBateria? = null,
    val error: String? = null,
)

/**
 * Ejecuta la autoverificación (fase 21E) fuera del hilo principal, cancelable: cada caso con los límites por omisión (30 s, 10⁷ evaluaciones),
 * independientes de los Ajustes para que el resultado sea comparable entre móviles. El avance se publica como mucho cada 100 ms.
 */
class AutoverificacionViewModel(
    private val cargarCasos: () -> List<CasoReferencia>,
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoAutoverificacion())
    val estado: StateFlow<EstadoAutoverificacion> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun comprobar() {
        if (_estado.value.enCurso) return
        val bandera = AtomicBoolean(false)
        cancelado = bandera
        _estado.value = EstadoAutoverificacion(enCurso = true)
        trabajo = viewModelScope.launch {
            val salida = withContext(despachador) {
                try {
                    var ultimo = 0L
                    val informe = BateriaReferencias.ejecutar(cargarCasos(), Limites.Predeterminados, cancelado = { bandera.get() }, alProgreso = { f, etapa ->
                        val ahora = System.nanoTime()
                        if (ahora - ultimo > INTERVALO_NS) {
                            ultimo = ahora
                            _estado.update { it.copy(fraccion = f, etapa = etapa) }
                        }
                    })
                    EstadoAutoverificacion(informe = informe)
                } catch (e: RuntimeException) {
                    EstadoAutoverificacion(error = e.message ?: e::class.simpleName.orEmpty())
                }
            }
            _estado.value = salida
        }
    }

    fun cancelar() {
        cancelado?.set(true)
    }

    private companion object {
        const val INTERVALO_NS = 100_000_000L
    }
}
