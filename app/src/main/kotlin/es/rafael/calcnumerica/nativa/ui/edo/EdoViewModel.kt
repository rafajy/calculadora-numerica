package es.rafael.calcnumerica.nativa.ui.edo

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.plot.GraficosEdo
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

/** Los métodos en el orden del menú (SPEC §13; los implícitos llegan en la 10B). */
internal val METODOS_EDO: List<MetodoId> = Integrador.METODOS

/** Si el método es de paso fijo (pide h) o adaptativo (pide tolerancias). */
internal fun MetodoId.esPasoFijo(): Boolean = this != MetodoId.EDO_RK45

/** Los ejemplos que rellenan el formulario. */
enum class EjemploEdo(@StringRes val nombre: Int, val ecuaciones: String, val iniciales: String, val t0: String, val t1: String) {
    EXPONENCIAL(R.string.ed_ej_exponencial, "y' = y", "1", "0", "1"),
    OSCILADOR(R.string.ed_ej_oscilador, "y'' = -y", "1, 0", "0", "pi"),
    LOTKA_VOLTERRA(R.string.ed_ej_lotka, "x' = x - x*y\ny' = x*y - y", "2, 1", "0", "20"),
    VAN_DER_POL(R.string.ed_ej_van_der_pol, "x'' = 2*(1 - x^2)*x' - x", "2, 0", "0", "20"),
}

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaEdo(
    val metodo: MetodoId = MetodoId.EDO_RK45,
    val ecuaciones: String = "",
    val iniciales: String = "",
    val t0: String = "0",
    val t1: String = "",
    val paso: String = "0.01",
    val rtol: String = "1e-10",
    val atol: String = "",
    val puntos: String = "201",
)

enum class CampoEdo(@StringRes val nombre: Int) {
    ECUACIONES(R.string.ed_campo_ecuaciones), INICIALES(R.string.ed_campo_iniciales), T0(R.string.ed_campo_t0), T1(R.string.ed_campo_t1),
    PASO(R.string.ed_campo_paso), RTOL(R.string.ed_campo_rtol), ATOL(R.string.ed_campo_atol), PUNTOS(R.string.ed_campo_puntos),
}

/** La gráfica y la tabla, preparadas en segundo plano. */
class PresentacionEdo(val escena: PlotScene?, val tabla: Valor.Tabla, val nombres: List<String>, val pasos: Long, val rechazados: Long)

sealed interface SalidaEdo {
    data object Nada : SalidaEdo
    data class ErrorEntrada(val campo: CampoEdo, val motivo: Motivo) : SalidaEdo
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEdo?) : SalidaEdo
}

/** [estados]: los estados que salen de las ecuaciones escritas (para saber en qué orden van las condiciones iniciales), o `null`. */
data class EstadoEdo(val entrada: EntradaEdo = EntradaEdo(), val salida: SalidaEdo = SalidaEdo.Nada, val enCurso: Boolean = false, val estados: List<String>? = null)

internal class PlanEdo(val metodo: MetodoId, val sistema: SistemaEdo, val t0: Double, val t1: Double, val y0: DoubleArray, val opciones: OpcionesEdo) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<SolucionEdo> = Integrador.resolver(metodo, sistema, t0, t1, y0, opciones, ctx)

    fun presentar(s: SolucionEdo): PresentacionEdo = PresentacionEdo(GraficosEdo.estados(s), s.tabla(), s.nombres, s.pasosAceptados, s.pasosRechazados)
}

internal object InterpreteEdo {
    class Fallo(val campo: CampoEdo, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEdo, val motivo: Motivo) : RuntimeException(null, null, false, false)

    fun planear(e: EntradaEdo, contexto: Contexto): Pair<PlanEdo?, Fallo?> {
        try {
            if (e.ecuaciones.isBlank()) throw FalloCampo(CampoEdo.ECUACIONES, Motivo.Falta)
            val sistema = when (val a = ParserSistema.analizar(e.ecuaciones, contexto)) {
                is Analizado.Ok -> a.valor
                is Analizado.Error -> throw FalloCampo(CampoEdo.ECUACIONES, Motivo.Texto((a.error as? ErrorNumerico.ParametroInvalido)?.motivo ?: a.error.mensaje))
            }
            fun numero(campo: CampoEdo, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            val valores = e.iniciales.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (valores.isEmpty()) throw FalloCampo(CampoEdo.INICIALES, Motivo.Falta)
            if (valores.size != sistema.dimension) {
                throw FalloCampo(CampoEdo.INICIALES, Motivo.Texto("hacen falta ${sistema.dimension} valores, uno por estado (${sistema.nombres.joinToString(", ")}), y hay ${valores.size}"))
            }
            val y0 = DoubleArray(valores.size) { i -> InterpreteRaices.escalar(valores[i], contexto) ?: throw FalloCampo(CampoEdo.INICIALES, Motivo.Texto("«${valores[i]}» no es un número")) }
            val t0 = numero(CampoEdo.T0, e.t0)
            val t1 = numero(CampoEdo.T1, e.t1)
            if (t0 == t1) throw FalloCampo(CampoEdo.T1, Motivo.Texto("debe ser distinto de t₀"))
            val opciones = if (e.metodo.esPasoFijo()) {
                val h = numero(CampoEdo.PASO, e.paso)
                if (!(h > 0)) throw FalloCampo(CampoEdo.PASO, Motivo.Texto("debe ser positivo"))
                OpcionesEdo(paso = h)
            } else {
                val rtol = numero(CampoEdo.RTOL, e.rtol)
                if (!(rtol >= 1e-14 && rtol < 1)) throw FalloCampo(CampoEdo.RTOL, Motivo.Texto("debe estar entre 1e-14 y 1"))
                val atol = if (e.atol.isBlank()) null else numero(CampoEdo.ATOL, e.atol).also { if (!(it >= 0)) throw FalloCampo(CampoEdo.ATOL, Motivo.Texto("debe ser ≥ 0")) }
                if (e.puntos.isBlank()) throw FalloCampo(CampoEdo.PUNTOS, Motivo.Falta)
                val puntos = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoEdo.PUNTOS, Motivo.NoEsEntero)
                if (puntos !in 2..20_000) throw FalloCampo(CampoEdo.PUNTOS, Motivo.Texto("debe estar entre 2 y 20000"))
                OpcionesEdo(rtol = rtol, atol = atol, puntosSalida = puntos)
            }
            return PlanEdo(e.metodo, sistema, t0, t1, y0, opciones) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    /** Los estados de unas ecuaciones (sin errores: `null` si no se leen). */
    fun estados(ecuaciones: String, contexto: Contexto): List<String>? =
        if (ecuaciones.isBlank()) null else (ParserSistema.analizar(ecuaciones, contexto) as? Analizado.Ok)?.valor?.nombres
}

/** Módulo EDO de valor inicial (SPEC §13): valida el formulario, integra en segundo plano (cancelable) y prepara la tabla y la gráfica. */
class EdoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEdo())
    val estado: StateFlow<EstadoEdo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEdo) = _estado.update {
        val estados = if (entrada.ecuaciones == it.entrada.ecuaciones && it.estados != null) it.estados else InterpreteEdo.estados(entrada.ecuaciones, sesion.interprete.contexto)
        it.copy(entrada = entrada, estados = estados)
    }

    fun ejemplo(e: EjemploEdo) = cambiar(_estado.value.entrada.copy(ecuaciones = e.ecuaciones, iniciales = e.iniciales, t0 = e.t0, t1 = e.t1))

    fun nombreSugerido(): String = sesion.nombreLibre("edo")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val (plan, fallo) = InterpreteEdo.planear(_estado.value.entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEdo.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEdo.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEdo?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            Limites.Predeterminados, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaEdo.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }), enCurso = false)
            }
        }
    }
}
