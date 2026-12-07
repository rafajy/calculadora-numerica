package es.rafael.calcnumerica.nativa.ui.espectral

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.EstadosSchrodinger
import es.rafael.calcnumerica.core.physics.ProblemaSchrodinger
import es.rafael.calcnumerica.core.physics.Schrodinger
import es.rafael.calcnumerica.core.physics.UnidadesSchrodinger
import es.rafael.calcnumerica.core.plot.GraficosEspectrales
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.bvp.SturmLiouville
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

/** El formulario de «Schrödinger 1D» (fase 23C): V(x), la masa, las unidades, el dominio con sus paredes, la malla y cuántos estados. */
data class EntradaSchrodinger(
    val v: String = "x^2/2",
    val masa: String = "1",
    val unidades: UnidadesSchrodinger = UnidadesSchrodinger.ADIMENSIONALES,
    val a: String = "-8",
    val b: String = "8",
    val paredA: Boolean = false,
    val paredB: Boolean = false,
    val n: String = "800",
    val k: String = "5",
    /** Dibujar |ψ|² en lugar de ψ. */
    val densidad: Boolean = false,
)

enum class CampoSchrodinger(@StringRes val nombre: Int) {
    V(R.string.sch_campo_v), MASA(R.string.sch_campo_masa), A(R.string.sl_campo_a), B(R.string.sl_campo_b), N(R.string.sl_campo_n), K(R.string.sch_campo_k),
}

/** La biblioteca de potenciales (en unidades adimensionales, ħ = m = 1, salvo el del electrón). */
enum class PotencialSchrodinger(@StringRes val nombre: Int, val entrada: EntradaSchrodinger) {
    OSCILADOR(R.string.sch_pot_oscilador, EntradaSchrodinger()),
    POZO_INFINITO(R.string.sch_pot_pozo_infinito, EntradaSchrodinger(v = "0", a = "0", b = "1", paredA = true, paredB = true, k = "4")),
    POZO_FINITO(R.string.sch_pot_pozo_finito, EntradaSchrodinger(v = "if(abs(x) < 1, 0, 10)", a = "-6", b = "6", n = "1200", k = "3")),
    DOBLE_POZO(R.string.sch_pot_doble_pozo, EntradaSchrodinger(v = "5*(x^2 - 1)^2", a = "-4", b = "4", k = "4")),
    MORSE(R.string.sch_pot_morse, EntradaSchrodinger(v = "10*(1 - exp(-x))^2", a = "-2.5", b = "16", n = "1600", k = "3")),
    TRIANGULAR(R.string.sch_pot_triangular, EntradaSchrodinger(v = "x", a = "0", b = "20", paredA = true, n = "1600", k = "4")),
    ELECTRON_1NM(R.string.sch_pot_electron, EntradaSchrodinger(v = "0", unidades = UnidadesSchrodinger.ELECTRON_NM_EV, a = "0", b = "1", paredA = true, paredB = true, k = "3")),
}

sealed interface SalidaSchrodinger {
    data object Nada : SalidaSchrodinger
    data class ErrorEntrada(val campo: CampoSchrodinger, val motivo: Motivo) : SalidaSchrodinger
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaSchrodinger? = null) : SalidaSchrodinger
}

data class EstadoSchrodinger(val entrada: EntradaSchrodinger = EntradaSchrodinger(), val salida: SalidaSchrodinger = SalidaSchrodinger.Nada, val enCurso: Boolean = false)

internal class PlanSchrodinger(val problema: ProblemaSchrodinger, val n: Int, val k: Int) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<EstadosSchrodinger> = Schrodinger.resolver(problema, n, k, ctx)
}

/** La gráfica de V con las ψₙ (o |ψₙ|²) desplazadas a su energía; se rehace al cambiar «|ψ|²» sin volver a calcular. */
fun escenaSchrodinger(r: EstadosSchrodinger, densidad: Boolean): PlotScene? = GraficosEspectrales.schrodinger(r.x, r.v, r.energias.aArray(), r.funciones, densidad)

internal object InterpreteSchrodinger {
    class Fallo(val campo: CampoSchrodinger, val motivo: Motivo)

    private class FalloCampo(val campo: CampoSchrodinger, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(e: EntradaSchrodinger, contexto: Contexto): Pair<PlanSchrodinger?, Fallo?> = try {
        fun numero(campo: CampoSchrodinger, texto: String): Double {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        }
        fun entero(campo: CampoSchrodinger, texto: String): Int {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
        }
        if (e.v.isBlank()) throw FalloCampo(CampoSchrodinger.V, Motivo.Falta)
        val vf = when (val c = CompiladorReal.compilar(e.v, listOf("x"), contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> throw FalloCampo(CampoSchrodinger.V, Motivo.Texto(c.error.mensaje))
        }
        val masa = numero(CampoSchrodinger.MASA, e.masa)
        if (!(masa > 0)) throw FalloCampo(CampoSchrodinger.MASA, Motivo.Texto("debe ser positiva"))
        val a = numero(CampoSchrodinger.A, e.a)
        val b = numero(CampoSchrodinger.B, e.b)
        if (!(b > a)) throw FalloCampo(CampoSchrodinger.B, Motivo.Texto("debe ser mayor que a"))
        val n = entero(CampoSchrodinger.N, e.n)
        if (n !in SturmLiouville.MIN_N..SturmLiouville.MAX_N) throw FalloCampo(CampoSchrodinger.N, Motivo.Texto("debe estar entre ${SturmLiouville.MIN_N} y ${SturmLiouville.MAX_N}"))
        val k = entero(CampoSchrodinger.K, e.k)
        if (k !in 1..200) throw FalloCampo(CampoSchrodinger.K, Motivo.Texto("debe estar entre 1 y 200"))
        PlanSchrodinger(ProblemaSchrodinger({ x -> vf.evaluar(x) }, masa, e.unidades, a, b, e.paredA, e.paredB), n, k) to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Schrödinger 1D» (fase 23C). */
class SchrodingerViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoSchrodinger())
    val estado: StateFlow<EstadoSchrodinger> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaSchrodinger) = _estado.update { it.copy(entrada = entrada) }

    /**
     * Un potencial de la biblioteca: rellena V, el dominio, las paredes y las unidades (conserva lo de dibujar |ψ|²); con Ajustes → «Rellena y
     * calcula», calcula.
     */
    fun potencial(p: PotencialSchrodinger) {
        cambiar(p.entrada.copy(densidad = _estado.value.entrada.densidad))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("psi")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteSchrodinger.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaSchrodinger.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaSchrodinger.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaSchrodinger.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada), enCurso = false)
            }
        }
    }
}
