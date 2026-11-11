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
import es.rafael.calcnumerica.core.ode.Comparativa
import es.rafael.calcnumerica.core.ode.ComparativaEdo
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.ode.Refinamiento
import es.rafael.calcnumerica.core.ode.RefinamientoEdo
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

/** Los métodos en el orden del menú (SPEC §13): los integradores y, al final, el refinamiento de malla y la comparativa. */
internal val METODOS_EDO: List<MetodoId> = Integrador.METODOS + listOf(MetodoId.EDO_REFINAMIENTO, MetodoId.EDO_COMPARATIVA)

/** Los integradores de paso fijo (los que admite el refinamiento de malla). */
internal val METODOS_PASO_FIJO: List<MetodoId> = Integrador.METODOS.filter { !Integrador.esAdaptativo(it) }

/** Si la operación pide h (los de paso fijo, el refinamiento y la comparativa). */
internal fun MetodoId.pideH(): Boolean = this in METODOS_PASO_FIJO || this == MetodoId.EDO_REFINAMIENTO || this == MetodoId.EDO_COMPARATIVA

/** Si la operación pide tolerancias (los adaptativos y la comparativa). */
internal fun MetodoId.pideTolerancia(): Boolean = Integrador.esAdaptativo(this) || this == MetodoId.EDO_COMPARATIVA

/** Si es un integrador (admite eventos y puntos de salida si es adaptativo). */
internal fun MetodoId.esIntegrador(): Boolean = this in Integrador.METODOS

/** Si el método es de paso fijo (pide h) o adaptativo (pide tolerancias). */
internal fun MetodoId.esPasoFijo(): Boolean = this in METODOS_PASO_FIJO

/** Los ejemplos que rellenan el formulario. */
enum class EjemploEdo(@StringRes val nombre: Int, val ecuaciones: String, val iniciales: String, val t0: String, val t1: String, val evento: String = "", val metodo: MetodoId? = null) {
    EXPONENCIAL(R.string.ed_ej_exponencial, "y' = y", "1", "0", "1", evento = "y - 2"),
    OSCILADOR(R.string.ed_ej_oscilador, "y'' = -y", "1, 0", "0", "pi"),
    LOTKA_VOLTERRA(R.string.ed_ej_lotka, "x' = x - x*y\ny' = x*y - y", "2, 1", "0", "20"),
    VAN_DER_POL(R.string.ed_ej_van_der_pol, "x'' = 2*(1 - x^2)*x' - x", "2, 0", "0", "20"),
    RIGIDA(R.string.ed_ej_rigida, "y' = -1000*y + 3000 - 2000*exp(-t)", "0", "0", "1", metodo = MetodoId.EDO_BDF2_ADAPTATIVO),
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
    /** g(t, y) = 0 (opcional). */
    val evento: String = "",
    val eventoTerminal: Boolean = false,
    /** El método de paso fijo del refinamiento de malla. */
    val base: MetodoId = MetodoId.EDO_RK4,
    val niveles: String = "5",
    /** Los esquemas de la comparativa (2 a 4). */
    val esquemas: List<MetodoId> = listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_RK45),
)

enum class CampoEdo(@StringRes val nombre: Int) {
    ECUACIONES(R.string.ed_campo_ecuaciones), INICIALES(R.string.ed_campo_iniciales), T0(R.string.ed_campo_t0), T1(R.string.ed_campo_t1),
    PASO(R.string.ed_campo_paso), RTOL(R.string.ed_campo_rtol), ATOL(R.string.ed_campo_atol), PUNTOS(R.string.ed_campo_puntos),
    EVENTO(R.string.ed_campo_evento), NIVELES(R.string.ed_campo_niveles), ESQUEMAS(R.string.ed_campo_esquemas),
}

/** Lo que se muestra, preparado en segundo plano: la solución (gráfica, tabla, eventos y lo necesario para el diagrama de fases) o una tabla. */
class PresentacionEdo(
    val escena: PlotScene?,
    val tabla: Valor.Tabla,
    val nombres: List<String>,
    val pasos: Long,
    val rechazados: Long,
    /** La solución (para dibujar el diagrama de fases con los ejes que se elijan). */
    val solucion: SolucionEdo? = null,
    val eventos: Valor.Tabla? = null,
    val comparativa: ComparativaEdo? = null,
)

sealed interface SalidaEdo {
    data object Nada : SalidaEdo
    data class ErrorEntrada(val campo: CampoEdo, val motivo: Motivo) : SalidaEdo
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEdo?, val entrada: EntradaEdo? = null) : SalidaEdo
}

/** [estados]: los estados que salen de las ecuaciones escritas (para saber en qué orden van las condiciones iniciales), o `null`. */
data class EstadoEdo(val entrada: EntradaEdo = EntradaEdo(), val salida: SalidaEdo = SalidaEdo.Nada, val enCurso: Boolean = false, val estados: List<String>? = null)

internal class PlanEdo(
    val metodo: MetodoId,
    val sistema: SistemaEdo,
    val t0: Double,
    val t1: Double,
    val y0: DoubleArray,
    val opciones: OpcionesEdo,
    val base: MetodoId = MetodoId.EDO_RK4,
    val niveles: Int = 5,
    val esquemas: List<MetodoId> = emptyList(),
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.EDO_REFINAMIENTO -> Refinamiento.refinar(base, sistema, t0, t1, y0, checkNotNull(opciones.paso), niveles, ctx)
        MetodoId.EDO_COMPARATIVA -> Comparativa.comparar(esquemas, sistema, t0, t1, y0, opciones, ctx)
        else -> Integrador.resolver(metodo, sistema, t0, t1, y0, opciones, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionEdo? = when (v) {
        is SolucionEdo -> PresentacionEdo(GraficosEdo.estados(v), v.tabla(), v.nombres, v.pasosAceptados, v.pasosRechazados, v, v.tablaEventos().takeIf { v.eventos.isNotEmpty() })
        is RefinamientoEdo -> PresentacionEdo(null, v.tabla(), v.nombres, v.filas.last().pasos.toLong(), 0)
        is ComparativaEdo -> {
            val primera = v.comparacion.filas.firstNotNullOfOrNull { (it.resultado as? Resultado.Exito)?.valor }
            PresentacionEdo(primera?.let { GraficosEdo.estados(it) }, primera?.tabla() ?: Valor.Tabla(listOf("t"), emptyList()), primera?.nombres.orEmpty(), 0, 0, comparativa = v)
        }
        else -> null
    }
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
            val m = e.metodo
            val h = if (m.pideH()) numero(CampoEdo.PASO, e.paso).also { if (!(it > 0)) throw FalloCampo(CampoEdo.PASO, Motivo.Texto("debe ser positivo")) } else null
            var opciones = OpcionesEdo(paso = h)
            if (m.pideTolerancia()) {
                val rtol = numero(CampoEdo.RTOL, e.rtol)
                if (!(rtol >= 1e-14 && rtol < 1)) throw FalloCampo(CampoEdo.RTOL, Motivo.Texto("debe estar entre 1e-14 y 1"))
                val atol = if (e.atol.isBlank()) null else numero(CampoEdo.ATOL, e.atol).also { if (!(it >= 0)) throw FalloCampo(CampoEdo.ATOL, Motivo.Texto("debe ser ≥ 0")) }
                opciones = opciones.copy(rtol = rtol, atol = atol)
            }
            if (Integrador.esAdaptativo(m)) {
                if (e.puntos.isBlank()) throw FalloCampo(CampoEdo.PUNTOS, Motivo.Falta)
                val puntos = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoEdo.PUNTOS, Motivo.NoEsEntero)
                if (puntos !in 2..20_000) throw FalloCampo(CampoEdo.PUNTOS, Motivo.Texto("debe estar entre 2 y 20000"))
                opciones = opciones.copy(puntosSalida = puntos)
            }
            if (m.esIntegrador() && e.evento.isNotBlank()) {
                val g: FuncionEvento = when (val a = ParserSistema.analizarEvento(e.evento, e.ecuaciones, contexto)) {
                    is Analizado.Ok -> a.valor
                    is Analizado.Error -> throw FalloCampo(CampoEdo.EVENTO, Motivo.Texto((a.error as? ErrorNumerico.ParametroInvalido)?.motivo ?: a.error.mensaje))
                }
                opciones = opciones.copy(evento = g, eventoTerminal = e.eventoTerminal)
            }
            var niveles = 5
            if (m == MetodoId.EDO_REFINAMIENTO) {
                if (e.niveles.isBlank()) throw FalloCampo(CampoEdo.NIVELES, Motivo.Falta)
                niveles = e.niveles.trim().toIntOrNull() ?: throw FalloCampo(CampoEdo.NIVELES, Motivo.NoEsEntero)
                if (niveles !in 2..Refinamiento.MAX_NIVELES) throw FalloCampo(CampoEdo.NIVELES, Motivo.Texto("debe estar entre 2 y ${Refinamiento.MAX_NIVELES}"))
            }
            if (m == MetodoId.EDO_COMPARATIVA && e.esquemas.size !in 2..4) throw FalloCampo(CampoEdo.ESQUEMAS, Motivo.Texto("elige de 2 a 4 esquemas (hay ${e.esquemas.size})"))
            return PlanEdo(m, sistema, t0, t1, y0, opciones, e.base, niveles, e.esquemas) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    /** Los estados de unas ecuaciones (sin errores: `null` si no se leen). */
    fun estados(ecuaciones: String, contexto: Contexto): List<String>? =
        if (ecuaciones.isBlank()) null else (ParserSistema.analizar(ecuaciones, contexto) as? Analizado.Ok)?.valor?.nombres
}

/** Módulo EDO de valor inicial (SPEC §13): valida el formulario, integra en segundo plano (cancelable) y prepara la tabla y las gráficas. */
class EdoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEdo())
    val estado: StateFlow<EstadoEdo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEdo) = _estado.update {
        val estados = if (entrada.ecuaciones == it.entrada.ecuaciones && it.estados != null) it.estados else InterpreteEdo.estados(entrada.ecuaciones, sesion.interprete.contexto)
        it.copy(entrada = entrada, estados = estados)
    }

    fun ejemplo(e: EjemploEdo) {
        val actual = _estado.value.entrada
        cambiar(actual.copy(ecuaciones = e.ecuaciones, iniciales = e.iniciales, t0 = e.t0, t1 = e.t1, evento = e.evento, eventoTerminal = false, metodo = e.metodo ?: actual.metodo))
    }

    /** Pone o quita un esquema de la comparativa (como mucho 4). */
    fun alternarEsquema(m: MetodoId) {
        val e = _estado.value.entrada
        val nuevos = if (m in e.esquemas) e.esquemas - m else if (e.esquemas.size < 4) e.esquemas + m else e.esquemas
        cambiar(e.copy(esquemas = nuevos))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("edo")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteEdo.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEdo.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEdo.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEdo?>(null)
        val largo = plan.metodo == MetodoId.EDO_REFINAMIENTO || plan.metodo == MetodoId.EDO_COMPARATIVA
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            Limites.Predeterminados, largo = largo,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaEdo.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada = entradaCalculo), enCurso = false)
            }
        }
    }
}
