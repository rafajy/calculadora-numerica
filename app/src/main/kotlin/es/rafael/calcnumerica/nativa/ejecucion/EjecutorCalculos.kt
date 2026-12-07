package es.rafael.calcnumerica.nativa.ejecucion

import es.rafael.calcnumerica.core.plataforma.Volatil
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Reloj
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Ejecuta [Trabajo]s de `:core` fuera del hilo principal, con cancelación, límites y progreso.
 *
 * - **Un solo trabajo activo por ejecutor** (uno por pantalla): [lanzar] cancela el anterior. Cada
 *   llamada devuelve su PROPIO flujo, de modo que el trabajo cancelado nunca pisa el estado del nuevo.
 * - **La cancelación es cooperativa**: [cancelar] (o cancelar el [alcance], p. ej. al destruirse el
 *   ViewModel) levanta una señal que el trabajo ve en su siguiente `ctx.punto()`.
 * - El estado final siempre llega a [EstadoTrabajo.Terminado], aunque el alcance esté ya cancelado.
 *
 * @param despachador por defecto [Dispatchers.Default]; inyectable para las pruebas.
 * @param alIniciarLargo se invoca antes de un trabajo marcado `largo` (copia de recuperación, fase 2C).
 */
class EjecutorCalculos(
    private val alcance: CoroutineScope,
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
    private val reloj: Reloj = Reloj.Sistema,
    private val alIniciarLargo: suspend () -> Unit = {},
) {
    private class Ejecucion {
        val cancelada = AtomicBoolean(false)
    }

    @Volatil
    private var actual: Ejecucion? = null

    fun <V : ConSalidas> lanzar(trabajo: Trabajo<V>, limites: Limites, largo: Boolean): StateFlow<EstadoTrabajo<V>> {
        cancelar()
        val estado = MutableStateFlow<EstadoTrabajo<V>>(EstadoTrabajo.EnCurso(null, null))
        val ejecucion = Ejecucion()
        actual = ejecucion
        val job = alcance.launch(despachador) {
            val limitador = LimitadorProgreso(reloj)
            var resultado: Resultado<V> = Resultado.fallo(ErrorNumerico.Cancelado)
            try {
                if (largo) alIniciarLargo()
                val ctx = ContextoLimitado(
                    limites = limites,
                    reloj = reloj,
                    cancelado = { ejecucion.cancelada.get() || !isActive },
                    alProgreso = { fraccion, etapa ->
                        if (limitador.permitir(fraccion, etapa)) estado.value = EstadoTrabajo.EnCurso(fraccion, etapa)
                    },
                )
                resultado = ejecutarProtegido(trabajo, ctx)
            } catch (e: CancellationException) {
                throw e // el resultado ya es Cancelado; el finally publica el estado final
            } catch (e: Exception) {
                resultado = Resultado.fallo(ErrorNumerico.ErrorInterno(e.message ?: e::class.simpleName.orEmpty(), e))
            } finally {
                estado.value = EstadoTrabajo.Terminado(resultado)
            }
        }
        // Red de seguridad: si el alcance estaba ya cancelado, el cuerpo puede no llegar a ejecutarse.
        job.invokeOnCompletion {
            if (estado.value !is EstadoTrabajo.Terminado) {
                estado.value = EstadoTrabajo.Terminado(Resultado.fallo(ErrorNumerico.Cancelado))
            }
        }
        return estado
    }

    /** Pide cancelar el trabajo en marcha (si lo hay). Inocuo si ya terminó. */
    fun cancelar() {
        actual?.cancelada?.set(true)
    }
}
