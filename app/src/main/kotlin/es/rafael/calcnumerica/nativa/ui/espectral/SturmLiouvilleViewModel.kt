package es.rafael.calcnumerica.nativa.ui.espectral

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bvp.AutovaloresSturmLiouville
import es.rafael.calcnumerica.core.bvp.Condicion
import es.rafael.calcnumerica.core.bvp.ProblemaSturmLiouville
import es.rafael.calcnumerica.core.bvp.SturmLiouville
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosEspectrales
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/** Una condición homogénea de un extremo: Dirichlet (y = 0), Neumann (y′ = 0) o Robin cy·y + cd·y′ = 0. */
data class CondicionHomogenea(val tipo: TipoCondicion = TipoCondicion.DIRICHLET, val cy: String = "1", val cd: String = "1")

/** El formulario de «Sturm–Liouville» (fase 23B): −(p y′)′ + q y = λ w y en [a, b]; p, q y w son expresiones en x. */
data class EntradaSturmLiouville(
    val p: String = "1",
    val q: String = "0",
    val w: String = "1",
    val a: String = "0",
    val b: String = "1",
    val izquierda: CondicionHomogenea = CondicionHomogenea(),
    val derecha: CondicionHomogenea = CondicionHomogenea(),
    val n: String = "200",
    val k: String = "4",
)

enum class CampoSturmLiouville(@StringRes val nombre: Int) {
    P(R.string.sl_campo_p), Q(R.string.sl_campo_q), W(R.string.sl_campo_w), A(R.string.sl_campo_a), B(R.string.sl_campo_b),
    IZQUIERDA(R.string.sl_campo_izquierda), DERECHA(R.string.sl_campo_derecha), N(R.string.sl_campo_n), K(R.string.sl_campo_k),
}

/** Los ejemplos: el del fichero, Neumann, Robin y coeficientes variables (Bessel). */
enum class EjemploSturmLiouville(@StringRes val nombre: Int, val entrada: EntradaSturmLiouville) {
    DIRICHLET(R.string.sl_ej_dirichlet, EntradaSturmLiouville()),
    NEUMANN(R.string.sl_ej_neumann, EntradaSturmLiouville(izquierda = CondicionHomogenea(TipoCondicion.NEUMANN), derecha = CondicionHomogenea(TipoCondicion.NEUMANN))),
    ROBIN(R.string.sl_ej_robin, EntradaSturmLiouville(izquierda = CondicionHomogenea(TipoCondicion.NEUMANN), derecha = CondicionHomogenea(TipoCondicion.ROBIN, "1", "1"))),
    BESSEL(R.string.sl_ej_bessel, EntradaSturmLiouville(p = "1 + x", w = "1 + x")),
    CUERDA(R.string.sl_ej_cuerda, EntradaSturmLiouville(p = "1", w = "1 + 3*sin(pi*x)^2", n = "400")),
    POZO(R.string.sl_ej_pozo, EntradaSturmLiouville(q = "100*(x - 0.5)^2")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploSturmLiouville.queMuestra: Int
    get() = when (this) {
    EjemploSturmLiouville.DIRICHLET -> R.string.sl_qm_dirichlet
    EjemploSturmLiouville.NEUMANN -> R.string.sl_qm_neumann
    EjemploSturmLiouville.ROBIN -> R.string.sl_qm_robin
    EjemploSturmLiouville.BESSEL -> R.string.sl_qm_bessel
    EjemploSturmLiouville.CUERDA -> R.string.sl_qm_cuerda
    EjemploSturmLiouville.POZO -> R.string.sl_qm_pozo
    }


class PresentacionSturmLiouville(val escena: PlotScene?)

sealed interface SalidaSturmLiouville {
    data object Nada : SalidaSturmLiouville
    data class ErrorEntrada(val campo: CampoSturmLiouville, val motivo: Motivo) : SalidaSturmLiouville
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionSturmLiouville?, val entrada: EntradaSturmLiouville? = null) : SalidaSturmLiouville
}

data class EstadoSturmLiouville(val entrada: EntradaSturmLiouville = EntradaSturmLiouville(), val salida: SalidaSturmLiouville = SalidaSturmLiouville.Nada, val enCurso: Boolean = false)

internal class PlanSturmLiouville(val problema: ProblemaSturmLiouville, val n: Int, val k: Int) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<AutovaloresSturmLiouville> = SturmLiouville.resolver(problema, n, k, ctx)
    fun presentar(r: AutovaloresSturmLiouville) = PresentacionSturmLiouville(GraficosEspectrales.autofunciones(r.x, r.funciones))
}

internal object InterpreteSturmLiouville {
    class Fallo(val campo: CampoSturmLiouville, val motivo: Motivo)

    private class FalloCampo(val campo: CampoSturmLiouville, val motivo: Motivo) : ExcepcionLigera(null)

    /** Robin: cy·y + cd·y′ = 0; Dirichlet y Neumann como sus casos (1, 0) y (0, 1). */
    fun condicion(campo: CampoSturmLiouville, c: CondicionHomogenea, contexto: Contexto): Condicion = when (c.tipo) {
        TipoCondicion.DIRICHLET -> Condicion.dirichlet(0.0)
        TipoCondicion.NEUMANN -> Condicion.neumann(0.0)
        TipoCondicion.ROBIN -> {
            fun num(t: String): Double {
                if (t.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(t, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            val cy = num(c.cy)
            val cd = num(c.cd)
            if (cy == 0.0 && cd == 0.0) throw FalloCampo(campo, Motivo.Texto("cy y cd no pueden ser los dos 0"))
            Condicion.robin(cy, cd, 0.0)
        }
    }

    fun planear(e: EntradaSturmLiouville, contexto: Contexto): Pair<PlanSturmLiouville?, Fallo?> = try {
        fun numero(campo: CampoSturmLiouville, texto: String): Double {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        }
        fun entero(campo: CampoSturmLiouville, texto: String): Int {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
        }
        fun funcion(campo: CampoSturmLiouville, texto: String): (Double) -> Double {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            val f = when (val c = CompiladorReal.compilar(texto, listOf("x"), contexto)) {
                is Analizado.Ok -> c.valor
                is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
            }
            return { t -> f.evaluar(t) }
        }
        val a = numero(CampoSturmLiouville.A, e.a)
        val b = numero(CampoSturmLiouville.B, e.b)
        if (!(b > a)) throw FalloCampo(CampoSturmLiouville.B, Motivo.Texto("debe ser mayor que a"))
        val n = entero(CampoSturmLiouville.N, e.n)
        if (n !in SturmLiouville.MIN_N..SturmLiouville.MAX_N) throw FalloCampo(CampoSturmLiouville.N, Motivo.Texto("debe estar entre ${SturmLiouville.MIN_N} y ${SturmLiouville.MAX_N}"))
        val k = entero(CampoSturmLiouville.K, e.k)
        if (k !in 1..200) throw FalloCampo(CampoSturmLiouville.K, Motivo.Texto("debe estar entre 1 y 200"))
        val problema = ProblemaSturmLiouville(
            funcion(CampoSturmLiouville.P, e.p), funcion(CampoSturmLiouville.Q, e.q), funcion(CampoSturmLiouville.W, e.w), a, b,
            condicion(CampoSturmLiouville.IZQUIERDA, e.izquierda, contexto), condicion(CampoSturmLiouville.DERECHA, e.derecha, contexto),
        )
        PlanSturmLiouville(problema, n, k) to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Sturm–Liouville» (fase 23B): valida, calcula en segundo plano (cancelable) y prepara la gráfica de las autofunciones. */
class SturmLiouvilleViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoSturmLiouville())
    val estado: StateFlow<EstadoSturmLiouville> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaSturmLiouville) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploSturmLiouville) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("sl")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteSturmLiouville.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaSturmLiouville.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaSturmLiouville.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionSturmLiouville?>(null)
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
                it.copy(salida = SalidaSturmLiouville.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }

    companion object {
        val METODO = MetodoId.SL_DIFERENCIAS
    }
}
