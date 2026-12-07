package es.rafael.calcnumerica.nativa.ui.edo

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import es.rafael.calcnumerica.core.common.AreaAsistente
import es.rafael.calcnumerica.core.common.Asistente
import es.rafael.calcnumerica.core.common.Hallazgo
import es.rafael.calcnumerica.core.common.PreguntaAsistente
import es.rafael.calcnumerica.core.common.Respuesta
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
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
import es.rafael.calcnumerica.core.ode.CampoDirecciones
import es.rafael.calcnumerica.core.ode.CampoPendientes
import es.rafael.calcnumerica.core.ode.Comparativa
import es.rafael.calcnumerica.core.ode.PlanoFases
import es.rafael.calcnumerica.core.ode.Trayectoria
import es.rafael.calcnumerica.core.ode.VentanaPlano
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
internal val METODOS_EDO: List<MetodoId> = Integrador.METODOS + listOf(MetodoId.EDO_REFINAMIENTO, MetodoId.EDO_COMPARATIVA, MetodoId.EDO_CAMPO_DIRECCIONES)

/** Si es el campo de direcciones (fase 19I): no pide condiciones iniciales ni intervalo, sino una ventana. */
internal fun MetodoId.esCampo(): Boolean = this == MetodoId.EDO_CAMPO_DIRECCIONES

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
enum class EjemploEdo(
    @StringRes val nombre: Int, val ecuaciones: String, val iniciales: String, val t0: String, val t1: String, val evento: String = "", val metodo: MetodoId? = null,
    /** La ventana (x desde, x hasta, y desde, y hasta) de los ejemplos del campo de direcciones. */
    val ventana: List<String>? = null,
    /** Fase 23D: la cantidad conservada E(t, estados) cuya deriva se dibuja, y el paso. */
    val conservada: String = "",
    val paso: String? = null,
) {
    EXPONENCIAL(R.string.ed_ej_exponencial, "y' = y", "1", "0", "1", evento = "y - 2"),
    OSCILADOR(R.string.ed_ej_oscilador, "y'' = -y", "1, 0", "0", "pi"),
    LOTKA_VOLTERRA(R.string.ed_ej_lotka, "x' = x - x*y\ny' = x*y - y", "2, 1", "0", "20"),
    VAN_DER_POL(R.string.ed_ej_van_der_pol, "x'' = 2*(1 - x^2)*x' - x", "2, 0", "0", "20"),
    RIGIDA(R.string.ed_ej_rigida, "y' = -1000*y + 3000 - 2000*exp(-t)", "0", "0", "1", metodo = MetodoId.EDO_BDF2_ADAPTATIVO),
    PENDIENTES(R.string.ed_ej_pendientes, "y' = y - t", "", "0", "1", metodo = MetodoId.EDO_CAMPO_DIRECCIONES, ventana = listOf("-2", "2", "-2", "3")),
    FASES_LOTKA(R.string.ed_ej_fases_lotka, "x' = 2/3*x - 4/3*x*y\ny' = x*y - y", "", "0", "1", metodo = MetodoId.EDO_CAMPO_DIRECCIONES, ventana = listOf("-0.25", "3", "-0.25", "2")),
    KEPLER(
        R.string.ed_ej_kepler, "x'' = -x/(x^2 + y^2)^1.5\ny'' = -y/(x^2 + y^2)^1.5", "1, 0, 0, 1", "0", "100", metodo = MetodoId.EDO_VERLET,
        conservada = "(x'^2 + y'^2)/2 - 1/sqrt(x^2 + y^2)", paso = "0.01",
    ),
    PENDULO(R.string.ed_ej_pendulo, "x'' = -sin(x) - 0.5*x'", "", "0", "1", metodo = MetodoId.EDO_CAMPO_DIRECCIONES, ventana = listOf("-4", "4", "-3", "3")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEdo.queMuestra: Int
    get() = when (this) {
    EjemploEdo.EXPONENCIAL -> R.string.ed_qm_exponencial
    EjemploEdo.OSCILADOR -> R.string.ed_qm_oscilador
    EjemploEdo.LOTKA_VOLTERRA -> R.string.ed_qm_lotka_volterra
    EjemploEdo.VAN_DER_POL -> R.string.ed_qm_van_der_pol
    EjemploEdo.RIGIDA -> R.string.ed_qm_rigida
    EjemploEdo.PENDIENTES -> R.string.ed_qm_pendientes
    EjemploEdo.FASES_LOTKA -> R.string.ed_qm_fases_lotka
    EjemploEdo.KEPLER -> R.string.ed_qm_kepler
    EjemploEdo.PENDULO -> R.string.ed_qm_pendulo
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
    /** El campo de direcciones (fase 19I): la ventana, las flechas por eje, las isoclinas (una ecuación) y el tiempo de cada trayectoria (sistema). */
    val xDesde: String = "-3",
    val xHasta: String = "3",
    val yDesde: String = "-3",
    val yHasta: String = "3",
    val malla: String = "20",
    val isoclinas: String = "-1, 0, 1",
    val tiempo: String = "20",
    /** El punto por el que trazar una trayectoria escribiéndolo (la alternativa a tocar la gráfica). */
    val punto: String = "",
    /** Fase 23D: una cantidad que debería conservarse, E(t, estados) (opcional): se dibuja su deriva. */
    val conservada: String = "",
)

enum class CampoEdo(@StringRes val nombre: Int) {
    ECUACIONES(R.string.ed_campo_ecuaciones), INICIALES(R.string.ed_campo_iniciales), T0(R.string.ed_campo_t0), T1(R.string.ed_campo_t1),
    PASO(R.string.ed_campo_paso), RTOL(R.string.ed_campo_rtol), ATOL(R.string.ed_campo_atol), PUNTOS(R.string.ed_campo_puntos),
    EVENTO(R.string.ed_campo_evento), NIVELES(R.string.ed_campo_niveles), ESQUEMAS(R.string.ed_campo_esquemas),
    X_DESDE(R.string.ed_campo_x_desde), X_HASTA(R.string.ed_campo_x_hasta), Y_DESDE(R.string.ed_campo_y_desde), Y_HASTA(R.string.ed_campo_y_hasta),
    MALLA(R.string.ed_campo_malla), ISOCLINAS(R.string.ed_campo_isoclinas), TIEMPO(R.string.ed_campo_tiempo), PUNTO(R.string.ed_campo_punto),
    CONSERVADA(R.string.ed_campo_conservada),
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
    /** El campo de direcciones (fase 19I): el de pendientes de una ecuación o el plano de fases de un sistema. */
    val pendientes: CampoPendientes? = null,
    val fases: PlanoFases? = null,
    /** Fase 23D: la deriva de la cantidad conservada y su gráfica. */
    val deriva: es.rafael.calcnumerica.core.ode.DerivaConservada? = null,
    val escenaDeriva: PlotScene? = null,
)

sealed interface SalidaEdo {
    data object Nada : SalidaEdo
    data class ErrorEntrada(val campo: CampoEdo, val motivo: Motivo) : SalidaEdo
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEdo?, val entrada: EntradaEdo? = null) : SalidaEdo
}

/** [estados]: los estados que salen de las ecuaciones escritas (para saber en qué orden van las condiciones iniciales), o `null`. */
data class EstadoEdo(
    val entrada: EntradaEdo = EntradaEdo(),
    val salida: SalidaEdo = SalidaEdo.Nada,
    val enCurso: Boolean = false,
    val estados: List<String>? = null,
    /** Las trayectorias trazadas sobre el campo de direcciones (la más reciente al final) y el error del último trazado, si falló. */
    val trayectorias: List<Trayectoria> = emptyList(),
    val errorTrazo: String? = null,
    val trazando: Boolean = false,
)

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
    val campo: PlanCampo? = null,
    val conservada: FuncionEvento? = null,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.EDO_CAMPO_DIRECCIONES -> checkNotNull(campo).let { c ->
            if (sistema.dimension == 1) CampoDirecciones.pendientes(sistema, c.ventana, c.malla, c.isoclinas, ctx) else CampoDirecciones.fases(sistema, c.ventana, c.malla, ctx)
        }
        MetodoId.EDO_REFINAMIENTO -> Refinamiento.refinar(base, sistema, t0, t1, y0, checkNotNull(opciones.paso), niveles, ctx)
        MetodoId.EDO_COMPARATIVA -> Comparativa.comparar(esquemas, sistema, t0, t1, y0, opciones, ctx)
        else -> Integrador.resolver(metodo, sistema, t0, t1, y0, opciones, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionEdo? = when (v) {
        is SolucionEdo -> {
            val d = conservada?.let { es.rafael.calcnumerica.core.ode.DerivaConservada.de(v, it) }
            PresentacionEdo(
                GraficosEdo.estados(v), v.tabla(), v.nombres, v.pasosAceptados, v.pasosRechazados, v, v.tablaEventos().takeIf { v.eventos.isNotEmpty() },
                deriva = d, escenaDeriva = d?.let { GraficosEdo.deriva(it) },
            )
        }
        is RefinamientoEdo -> PresentacionEdo(null, v.tabla(), v.nombres, v.filas.last().pasos.toLong(), 0)
        is CampoPendientes -> PresentacionEdo(null, Valor.Tabla(listOf("t"), emptyList()), v.nombres, 0, 0, pendientes = v)
        is PlanoFases -> PresentacionEdo(null, Valor.Tabla(listOf("t"), emptyList()), v.nombres, 0, 0, fases = v)
        is ComparativaEdo -> {
            val primera = v.comparacion.filas.firstNotNullOfOrNull { (it.resultado as? Resultado.Exito)?.valor }
            PresentacionEdo(primera?.let { GraficosEdo.estados(it) }, primera?.tabla() ?: Valor.Tabla(listOf("t"), emptyList()), primera?.nombres.orEmpty(), 0, 0, comparativa = v)
        }
        else -> null
    }
}

/** Lo que pide el campo de direcciones: la ventana, las flechas por eje, las isoclinas y el tiempo de las trayectorias (solo en un sistema). */
internal class PlanCampo(val ventana: VentanaPlano, val malla: Int, val isoclinas: DoubleArray, val tiempo: Double?)

internal object InterpreteEdo {
    class Fallo(val campo: CampoEdo, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEdo, val motivo: Motivo) : ExcepcionLigera(null)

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
            if (e.metodo.esCampo()) return PlanEdo(e.metodo, sistema, 0.0, 1.0, DoubleArray(sistema.dimension), OpcionesEdo(), campo = planCampo(e, sistema, contexto, ::numero)) to null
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
            val conservada: FuncionEvento? = if (m.esIntegrador() && e.conservada.isNotBlank()) {
                when (val a = ParserSistema.analizarEvento(e.conservada, e.ecuaciones, contexto)) {
                    is Analizado.Ok -> a.valor
                    is Analizado.Error -> throw FalloCampo(CampoEdo.CONSERVADA, Motivo.Texto((a.error as? ErrorNumerico.ParametroInvalido)?.motivo ?: a.error.mensaje))
                }
            } else null
            var niveles = 5
            if (m == MetodoId.EDO_REFINAMIENTO) {
                if (e.niveles.isBlank()) throw FalloCampo(CampoEdo.NIVELES, Motivo.Falta)
                niveles = e.niveles.trim().toIntOrNull() ?: throw FalloCampo(CampoEdo.NIVELES, Motivo.NoEsEntero)
                if (niveles !in 2..Refinamiento.MAX_NIVELES) throw FalloCampo(CampoEdo.NIVELES, Motivo.Texto("debe estar entre 2 y ${Refinamiento.MAX_NIVELES}"))
            }
            if (m == MetodoId.EDO_COMPARATIVA && e.esquemas.size !in 2..4) throw FalloCampo(CampoEdo.ESQUEMAS, Motivo.Texto("elige de 2 a 4 esquemas (hay ${e.esquemas.size})"))
            return PlanEdo(m, sistema, t0, t1, y0, opciones, e.base, niveles, e.esquemas, conservada = conservada) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    private fun planCampo(e: EntradaEdo, sistema: SistemaEdo, contexto: Contexto, numero: (CampoEdo, String) -> Double): PlanCampo {
        if (sistema.dimension > 2) {
            throw FalloCampo(CampoEdo.ECUACIONES, Motivo.Texto("el campo de direcciones es de una ecuación y′ = f(t, y) o de un sistema de 2 estados; hay ${sistema.dimension} (${sistema.nombres.joinToString(", ")})"))
        }
        if (sistema.dimension == 2 && !sistema.autonomo) throw FalloCampo(CampoEdo.ECUACIONES, Motivo.Texto("el plano de fases necesita un sistema autónomo: las ecuaciones no pueden usar t"))
        val x0 = numero(CampoEdo.X_DESDE, e.xDesde)
        val x1 = numero(CampoEdo.X_HASTA, e.xHasta)
        if (!(x1 > x0)) throw FalloCampo(CampoEdo.X_HASTA, Motivo.Texto("debe ser mayor que «desde»"))
        val y0 = numero(CampoEdo.Y_DESDE, e.yDesde)
        val y1 = numero(CampoEdo.Y_HASTA, e.yHasta)
        if (!(y1 > y0)) throw FalloCampo(CampoEdo.Y_HASTA, Motivo.Texto("debe ser mayor que «desde»"))
        val ventana = VentanaPlano(x0, x1, y0, y1)
        ventana.motivoInvalida()?.let { throw FalloCampo(CampoEdo.X_DESDE, Motivo.Texto(it)) }
        if (e.malla.isBlank()) throw FalloCampo(CampoEdo.MALLA, Motivo.Falta)
        val malla = e.malla.trim().toIntOrNull() ?: throw FalloCampo(CampoEdo.MALLA, Motivo.NoEsEntero)
        if (malla !in CampoDirecciones.MIN_MALLA..CampoDirecciones.MAX_MALLA) throw FalloCampo(CampoEdo.MALLA, Motivo.Texto("debe estar entre ${CampoDirecciones.MIN_MALLA} y ${CampoDirecciones.MAX_MALLA}"))
        val isoclinas = if (sistema.dimension == 1) {
            val textos = e.isoclinas.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (textos.size > CampoDirecciones.MAX_ISOCLINAS) throw FalloCampo(CampoEdo.ISOCLINAS, Motivo.Texto("como mucho ${CampoDirecciones.MAX_ISOCLINAS} valores (hay ${textos.size})"))
            DoubleArray(textos.size) { i -> InterpreteRaices.escalar(textos[i], contexto) ?: throw FalloCampo(CampoEdo.ISOCLINAS, Motivo.Texto("«${textos[i]}» no es un número")) }
        } else DoubleArray(0)
        val tiempo = if (sistema.dimension == 2) numero(CampoEdo.TIEMPO, e.tiempo).also { if (!(it > 0)) throw FalloCampo(CampoEdo.TIEMPO, Motivo.Texto("debe ser positivo")) } else null
        return PlanCampo(ventana, malla, isoclinas, tiempo)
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

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.EDO)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    fun ejemplo(e: EjemploEdo) {
        val actual = _estado.value.entrada
        var nueva = actual.copy(
            ecuaciones = e.ecuaciones, iniciales = e.iniciales, t0 = e.t0, t1 = e.t1, evento = e.evento, eventoTerminal = false, metodo = e.metodo ?: actual.metodo,
            conservada = e.conservada, paso = e.paso ?: actual.paso,
        )
        e.ventana?.let { (a, b, c, d) -> nueva = nueva.copy(xDesde = a, xHasta = b, yDesde = c, yHasta = d) }
        cambiar(nueva)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** El problema del último campo de direcciones calculado (para trazar trayectorias sobre él). */
    private var ultimoCampo: PlanEdo? = null
    private val ejecutorTrazo = EjecutorCalculos(viewModelScope)
    private var observadorTrazo: Job? = null

    /**
     * Traza la trayectoria por (x, y) sobre el último campo de direcciones (fase 19I): RK45 hacia delante y hacia atrás. Se guardan como mucho
     * [MAX_TRAYECTORIAS] (la más antigua sale).
     */
    fun trazar(x: Double, y: Double) {
        val plan = ultimoCampo ?: return
        val c = checkNotNull(plan.campo)
        _estado.update { it.copy(trazando = true, errorTrazo = null) }
        val flujo = ejecutorTrazo.lanzar(Trabajo { ctx -> CampoDirecciones.trayectoria(plan.sistema, c.ventana, x, y, c.tiempo, ctx) }, sesion.limites, largo = false)
        observadorTrazo?.cancel()
        observadorTrazo = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<Trayectoria>
            _estado.update {
                when (val r = fin.resultado) {
                    is Resultado.Exito -> it.copy(trayectorias = (it.trayectorias + r.valor).takeLast(MAX_TRAYECTORIAS), trazando = false)
                    is Resultado.Fallo -> it.copy(errorTrazo = r.error.mensaje, trazando = false)
                }
            }
        }
    }

    /** Traza por el punto escrito en el campo «punto» («x, y»); un texto que no son dos números deja el error junto al campo. */
    fun trazarPuntoEscrito() {
        val partes = _estado.value.entrada.punto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        val valores = partes.map { InterpreteRaices.escalar(it, sesion.interprete.contexto) }
        if (valores.size != 2 || valores.any { it == null }) {
            _estado.update { it.copy(errorTrazo = "escribe el punto como «x, y», por ejemplo 1, 0.5") }
            return
        }
        trazar(checkNotNull(valores[0]), checkNotNull(valores[1]))
    }

    fun borrarTrayectorias() = _estado.update { it.copy(trayectorias = emptyList(), errorTrazo = null) }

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

    companion object {
        const val MAX_TRAYECTORIAS = 12
    }

    /** Fase 21L: el problema escrito para el asistente: el sistema, el intervalo y las condiciones iniciales (si se leen bien). */
    fun problemaAsistente(): ProblemaAsistente {
        val e = _estado.value.entrada
        val (plan, fallo) = InterpreteEdo.planear(e.copy(metodo = MetodoId.EDO_RK45), sesion.interprete.contexto)
        if (plan == null) return ProblemaAsistente(AreaAsistente.EDO, null, fallo?.motivo?.let { (it as? Motivo.Texto)?.mensaje } ?: "el problema no está completo")
        val delFormulario = if (e.metodo in Integrador.METODOS && MetodoId.EDO_RK45 != e.metodo && e.metodo !in setOf(MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO)) {
            listOf(Hallazgo(PreguntaAsistente.EDO_PASO_FIJO, Respuesta.SI, "el método elegido es de paso fijo"))
        } else emptyList()
        return ProblemaAsistente(AreaAsistente.EDO, { ctx -> Asistente.sondearEdo(plan.sistema, plan.t0, plan.t1, plan.y0, ctx) }, null, delFormulario)
    }

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteEdo.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEdo.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        ultimoCampo = null
        _estado.update { it.copy(salida = SalidaEdo.Nada, enCurso = true, trayectorias = emptyList(), errorTrazo = null) }
        val presentacion = AtomicReference<PresentacionEdo?>(null)
        val largo = plan.metodo == MetodoId.EDO_REFINAMIENTO || plan.metodo == MetodoId.EDO_COMPARATIVA
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = largo,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            if (plan.metodo.esCampo() && fin.resultado is Resultado.Exito) ultimoCampo = plan
            _estado.update {
                it.copy(salida = SalidaEdo.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada = entradaCalculo), enCurso = false)
            }
        }
    }
}
