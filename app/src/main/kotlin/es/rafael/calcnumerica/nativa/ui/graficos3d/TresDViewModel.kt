package es.rafael.calcnumerica.nativa.ui.graficos3d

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
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.MallaSuperficie
import es.rafael.calcnumerica.core.roots.FuncionEscalar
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

enum class TipoTresD { SUPERFICIE, CURVA }

/** Los casos del plan. */
enum class EjemploTresD(@StringRes val nombre: Int, val tipo: TipoTresD, val f: String = "", val a: String = "", val b: String = "", val fx: String = "", val fy: String = "", val fz: String = "", val t1: String = "") {
    ONDAS(R.string.td_ej_ondas, TipoTresD.SUPERFICIE, f = "sin(x)*cos(y)", a = "-pi", b = "pi"),
    SILLA(R.string.td_ej_silla, TipoTresD.SUPERFICIE, f = "x^2 - y^2", a = "-2", b = "2"),
    HELICE(R.string.td_ej_helice, TipoTresD.CURVA, fx = "cos(t)", fy = "sin(t)", fz = "t", t1 = "4*pi"),
}

/** Los textos del formulario. */
data class EntradaTresD(
    val tipo: TipoTresD = TipoTresD.SUPERFICIE,
    val funcion: String = "",
    val xMin: String = "-3", val xMax: String = "3", val yMin: String = "-3", val yMax: String = "3",
    val malla: String = "60",
    val fx: String = "", val fy: String = "", val fz: String = "",
    val t0: String = "0", val t1: String = "",
    val puntos: String = "400",
)

enum class CampoTresD(@StringRes val nombre: Int) {
    FUNCION(R.string.td_campo_funcion), X_MIN(R.string.td_campo_x_min), X_MAX(R.string.td_campo_x_max), Y_MIN(R.string.td_campo_y_min), Y_MAX(R.string.td_campo_y_max),
    MALLA(R.string.td_campo_malla), FX(R.string.td_campo_fx), FY(R.string.td_campo_fy), FZ(R.string.td_campo_fz), T0(R.string.td_campo_t0), T1(R.string.td_campo_t1), PUNTOS(R.string.td_campo_puntos),
}

sealed interface SalidaTresD {
    data object Nada : SalidaTresD
    data class ErrorEntrada(val campo: CampoTresD, val motivo: Motivo) : SalidaTresD
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaTresD? = null) : SalidaTresD
}

/** [camara]: la vista actual (se gira y se acerca con los dedos sin volver a muestrear). */
data class EstadoTresD(val entrada: EntradaTresD = EntradaTresD(), val salida: SalidaTresD = SalidaTresD.Nada, val enCurso: Boolean = false, val camara: Camara = Camara.Inicial)

internal fun interface PlanTresD {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas>
}

internal object InterpreteTresD {
    class Fallo(val campo: CampoTresD, val motivo: Motivo)

    private class FalloCampo(val campo: CampoTresD, val motivo: Motivo) : RuntimeException(null, null, false, false)

    fun planear(e: EntradaTresD, contexto: Contexto): Pair<Pair<MetodoId, PlanTresD>?, Fallo?> {
        try {
            fun numero(campo: CampoTresD, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoTresD, texto: String, min: Int, max: Int): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val v = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
                if (v !in min..max) throw FalloCampo(campo, Motivo.Texto("debe estar entre $min y $max"))
                return v
            }
            fun compilar(campo: CampoTresD, texto: String, variables: List<String>) = when (val r = if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta) else CompiladorReal.compilar(texto.trim().removePrefix("z =").removePrefix("z=").trim(), variables, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
            }
            if (e.tipo == TipoTresD.SUPERFICIE) {
                val f = compilar(CampoTresD.FUNCION, e.funcion, listOf("x", "y"))
                val xa = numero(CampoTresD.X_MIN, e.xMin)
                val xb = numero(CampoTresD.X_MAX, e.xMax)
                if (!(xb > xa)) throw FalloCampo(CampoTresD.X_MAX, Motivo.Texto("debe ser mayor que x mín"))
                val ya = numero(CampoTresD.Y_MIN, e.yMin)
                val yb = numero(CampoTresD.Y_MAX, e.yMax)
                if (!(yb > ya)) throw FalloCampo(CampoTresD.Y_MAX, Motivo.Texto("debe ser mayor que y mín"))
                val n = entero(CampoTresD.MALLA, e.malla, 2, MallaSuperficie.MAX_N)
                return (MetodoId.GRAF3D_SUPERFICIE to PlanTresD { ctx -> MallaSuperficie.muestrear(FuncionMultivariable { f.evaluar(it) }, xa, xb, ya, yb, n, ctx) }) to null
            }
            val fx = compilar(CampoTresD.FX, e.fx, listOf("t"))
            val fy = compilar(CampoTresD.FY, e.fy, listOf("t"))
            val fz = compilar(CampoTresD.FZ, e.fz, listOf("t"))
            val t0 = numero(CampoTresD.T0, e.t0)
            val t1 = numero(CampoTresD.T1, e.t1)
            if (!(t1 > t0)) throw FalloCampo(CampoTresD.T1, Motivo.Texto("debe ser mayor que t₀"))
            val puntos = entero(CampoTresD.PUNTOS, e.puntos, 2, 20_000)
            return (MetodoId.GRAF3D_CURVA to PlanTresD { ctx -> Curva3D.muestrear(FuncionEscalar { fx.evaluar(it) }, FuncionEscalar { fy.evaluar(it) }, FuncionEscalar { fz.evaluar(it) }, t0, t1, puntos, ctx) }) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }
}

/** Módulo Gráficos 3D (SPEC §8): muestrea en segundo plano (cancelable) y gira o acerca la vista sin volver a muestrear. */
class TresDViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoTresD())
    val estado: StateFlow<EstadoTresD> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaTresD) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploTresD) {
        val e = _estado.value.entrada
        cambiar(when (ej.tipo) {
            TipoTresD.SUPERFICIE -> e.copy(tipo = ej.tipo, funcion = ej.f, xMin = ej.a, xMax = ej.b, yMin = ej.a, yMax = ej.b)
            TipoTresD.CURVA -> e.copy(tipo = ej.tipo, fx = ej.fx, fy = ej.fy, fz = ej.fz, t0 = "0", t1 = ej.t1)
        })
    }

    /** Gira la vista: [dAzimut] y [dElevacion] en radianes. */
    fun girar(dAzimut: Double, dElevacion: Double) = _estado.update { it.copy(camara = it.camara.conGiro(dAzimut, dElevacion)) }

    fun acercar(factor: Double) = _estado.update { it.copy(camara = it.camara.conZoom(factor)) }

    fun vistaInicial() = _estado.update { it.copy(camara = Camara.Inicial) }

    fun nombreSugerido(): String = sesion.nombreLibre("malla")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteTresD.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaTresD.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val (metodo, trabajo) = plan
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaTresD.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> trabajo.ejecutar(ctx) }, Limites.Predeterminados, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaTresD.Terminada(metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada = entradaCalculo), enCurso = false) }
        }
    }
}
