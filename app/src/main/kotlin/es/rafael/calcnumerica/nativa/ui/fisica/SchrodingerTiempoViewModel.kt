package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.EvolucionSchrodinger
import es.rafael.calcnumerica.core.physics.PaqueteGaussiano
import es.rafael.calcnumerica.core.physics.SchrodingerTiempo
import es.rafael.calcnumerica.core.plot.GraficosSchrodingerTiempo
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

/** La única operación del módulo «Schrödinger en el tiempo» (fase 26J). */
val OPERACIONES_SCHRODINGER_TIEMPO: List<MetodoId> = listOf(MetodoId.FIS_SCHRODINGER_TIEMPO)

/** El formulario (ħ = 1). */
data class EntradaSchrodingerTiempo(
    val potencial: String = "if(x >= 0, if(x <= 1, 1, 0), 0)",
    val masa: String = "1",
    val a: String = "-100",
    val b: String = "100",
    val n: String = "2000",
    val x0: String = "-30",
    val sigma0: String = "4",
    val k0: String = "1.2",
    val dt: String = "0.05",
    val tFinal: String = "50",
    val absorbente: Boolean = true,
    val umbral: String = "1",
)

enum class CampoSchT(@StringRes val nombre: Int) {
    POTENCIAL(R.string.sq_campo_potencial), MASA(R.string.sq_campo_masa), A(R.string.sq_campo_a), B(R.string.sq_campo_b), N(R.string.sq_campo_n),
    X0(R.string.sq_campo_x0), SIGMA0(R.string.sq_campo_sigma0), K0(R.string.sq_campo_k0), DT(R.string.sq_campo_dt), T_FINAL(R.string.sq_campo_t_final), UMBRAL(R.string.sq_campo_umbral),
}

/** Los ejemplos: el efecto túnel, la barrera por encima, el paquete libre, el oscilador y un escalón. */
enum class EjemploSchT(@StringRes val nombre: Int, val entrada: EntradaSchrodingerTiempo) {
    TUNEL(R.string.sq_ej_tunel, EntradaSchrodingerTiempo()),
    ENCIMA(R.string.sq_ej_encima, EntradaSchrodingerTiempo(k0 = "1.6", tFinal = "40")),
    LIBRE(R.string.sq_ej_libre, EntradaSchrodingerTiempo(potencial = "0", a = "-60", b = "60", x0 = "0", sigma0 = "2", k0 = "0", tFinal = "16", absorbente = false, umbral = "0", n = "1600", dt = "0.02")),
    OSCILADOR(R.string.sq_ej_oscilador, EntradaSchrodingerTiempo(potencial = "x^2/2", a = "-15", b = "15", x0 = "3", sigma0 = "sqrt(0.5)", k0 = "0", tFinal = "12.566", absorbente = false, umbral = "0", n = "1500", dt = "0.01")),
    ESCALON(R.string.sq_ej_escalon, EntradaSchrodingerTiempo(potencial = "if(x >= 0, 0.5, 0)", k0 = "1.2", umbral = "0")),
    BARRERA_ANCHA(R.string.sq_ej_barrera_ancha, EntradaSchrodingerTiempo(potencial = "if(abs(x) < 2, 1, 0)")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploSchT.queMuestra: Int
    get() = when (this) {
    EjemploSchT.TUNEL -> R.string.sq_qm_tunel
    EjemploSchT.ENCIMA -> R.string.sq_qm_encima
    EjemploSchT.LIBRE -> R.string.sq_qm_libre
    EjemploSchT.OSCILADOR -> R.string.sq_qm_oscilador
    EjemploSchT.ESCALON -> R.string.sq_qm_escalon
    EjemploSchT.BARRERA_ANCHA -> R.string.sq_qm_barrera_ancha
    }


class PresentacionSchT(val posicion: PlotScene, val probabilidades: PlotScene)

sealed interface SalidaSchT {
    data object Nada : SalidaSchT
    data class ErrorEntrada(val campo: CampoSchT, val motivo: Motivo) : SalidaSchT
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionSchT?, val entrada: EntradaSchrodingerTiempo? = null) : SalidaSchT
}

data class EstadoSchrodingerTiempo(val entrada: EntradaSchrodingerTiempo = EntradaSchrodingerTiempo(), val salida: SalidaSchT = SalidaSchT.Nada, val enCurso: Boolean = false)

internal class PlanSchT(private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    val metodo: MetodoId = MetodoId.FIS_SCHRODINGER_TIEMPO
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)
    fun presentar(v: ConSalidas): PresentacionSchT? = (v as? EvolucionSchrodinger)?.let { PresentacionSchT(GraficosSchrodingerTiempo.posicion(it), GraficosSchrodingerTiempo.probabilidades(it)) }
}

internal object InterpreteSchT {
    class Fallo(val campo: CampoSchT, val motivo: Motivo)

    private class FalloCampo(val campo: CampoSchT, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoSchT, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    fun planear(e: EntradaSchrodingerTiempo, contexto: Contexto): Pair<PlanSchT?, Fallo?> = try {
        if (e.potencial.isBlank()) throw FalloCampo(CampoSchT.POTENCIAL, Motivo.Falta)
        val vf = when (val c = CompiladorReal.compilar(e.potencial, listOf("x"), contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> throw FalloCampo(CampoSchT.POTENCIAL, Motivo.Texto(c.error.mensaje))
        }
        val masa = numero(CampoSchT.MASA, e.masa, contexto).also { if (!(it > 0)) throw FalloCampo(CampoSchT.MASA, Motivo.Texto("debe ser positiva")) }
        val a = numero(CampoSchT.A, e.a, contexto)
        val b = numero(CampoSchT.B, e.b, contexto)
        if (!(b > a)) throw FalloCampo(CampoSchT.B, Motivo.Texto("mayor que a"))
        val n = e.n.trim().toIntOrNull() ?: throw FalloCampo(CampoSchT.N, if (e.n.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in 50..4000) throw FalloCampo(CampoSchT.N, Motivo.Texto("entre 50 y 4000"))
        val x0 = numero(CampoSchT.X0, e.x0, contexto)
        val s0 = numero(CampoSchT.SIGMA0, e.sigma0, contexto).also { if (!(it > 0)) throw FalloCampo(CampoSchT.SIGMA0, Motivo.Texto("debe ser positiva")) }
        if (x0 - 3 * s0 < a || x0 + 3 * s0 > b) throw FalloCampo(CampoSchT.X0, Motivo.Texto("el paquete (x₀ ± 3σ₀) debe caber en [a, b]"))
        if (s0 < 3 * (b - a) / (n + 1)) throw FalloCampo(CampoSchT.SIGMA0, Motivo.Texto("al menos 3·Δx: aumente N"))
        val k0 = numero(CampoSchT.K0, e.k0, contexto)
        val dt = numero(CampoSchT.DT, e.dt, contexto).also { if (!(it > 0)) throw FalloCampo(CampoSchT.DT, Motivo.Texto("debe ser positivo")) }
        val tf = numero(CampoSchT.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoSchT.T_FINAL, Motivo.Texto("debe ser positivo")) }
        if (tf / dt > SchrodingerTiempo.MAX_PASOS) throw FalloCampo(CampoSchT.DT, Motivo.Texto("más de ${SchrodingerTiempo.MAX_PASOS} pasos: aumente Δt"))
        val umbral = numero(CampoSchT.UMBRAL, e.umbral, contexto)
        PlanSchT { ctx -> SchrodingerTiempo.evolucionar({ x -> vf.evaluar(x) }, masa, a, b, n, PaqueteGaussiano(x0, s0, k0), dt, tf, e.absorbente, umbral, 100, ctx) } to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Schrödinger en el tiempo» (fase 26J). */
class SchrodingerTiempoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoSchrodingerTiempo())
    val estado: StateFlow<EstadoSchrodingerTiempo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaSchrodingerTiempo) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploSchT) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "psi"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteSchT.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaSchT.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaSchT.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionSchT?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = true,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaSchT.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
