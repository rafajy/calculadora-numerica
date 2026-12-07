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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.BordeFresnel
import es.rafael.calcnumerica.core.physics.Difraccion
import es.rafael.calcnumerica.core.physics.Optica
import es.rafael.calcnumerica.core.physics.RefraccionSnell
import es.rafael.calcnumerica.core.physics.SistemaParaxial
import es.rafael.calcnumerica.core.physics.TipoAbertura
import es.rafael.calcnumerica.core.plot.GraficosOptica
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

/** Las cuatro operaciones del módulo «Óptica» (fase 26K). */
val OPERACIONES_OPTICA: List<MetodoId> = listOf(MetodoId.FIS_OPTICA_PARAXIAL, MetodoId.FIS_OPTICA_SNELL, MetodoId.FIS_FRAUNHOFER, MetodoId.FIS_FRESNEL_BORDE)

/** La abertura de Fraunhofer: las tres cerradas o una escrita (por FFT). */
enum class ModoAbertura(@StringRes val nombre: Int) { RENDIJA(R.string.op_abertura_rendija), DOBLE(R.string.op_abertura_doble), RED(R.string.op_abertura_red), ESCRITA(R.string.op_abertura_escrita) }

/** El formulario de «Óptica» (longitudes en las mismas unidades: µm en la difracción, mm o cm en la paraxial). */
data class EntradaOptica(
    val operacion: MetodoId = MetodoId.FIS_OPTICA_PARAXIAL,
    val elementos: String = "lente 10",
    val objeto: String = "30",
    val altura: String = "1",
    val indices: String = "1.5, 1",
    val angulo: String = "30",
    val abertura: ModoAbertura = ModoAbertura.RENDIJA,
    val a: String = "5",
    val d: String = "20",
    val n: String = "6",
    val lambda: String = "0.5",
    val maximo: String = "30",
    val tramos: String = "-2.5 2.5",
    val z: String = "1000",
    val xMin: String = "-60",
    val xMax: String = "120",
)

enum class CampoOpt(@StringRes val nombre: Int) {
    ELEMENTOS(R.string.op_campo_elementos), OBJETO(R.string.op_campo_objeto), ALTURA(R.string.op_campo_altura), INDICES(R.string.op_campo_indices),
    ANGULO(R.string.op_campo_angulo), A(R.string.op_campo_a), D(R.string.op_campo_d), N(R.string.op_campo_n), LAMBDA(R.string.op_campo_lambda),
    MAXIMO(R.string.op_campo_maximo), TRAMOS(R.string.op_campo_tramos), Z(R.string.op_campo_z), X_MIN(R.string.op_campo_x_min), X_MAX(R.string.op_campo_x_max),
}

/** Los ejemplos: lente, lupa, doblete, lente gruesa, telescopio, reflexión total, tres capas, rendija, red, doble rendija por FFT y borde. */
enum class EjemploOpt(@StringRes val nombre: Int, val entrada: EntradaOptica) {
    LENTE(R.string.op_ej_lente, EntradaOptica()),
    LUPA(R.string.op_ej_lupa, EntradaOptica(objeto = "5")),
    DOBLETE(R.string.op_ej_doblete, EntradaOptica(elementos = "lente 20\nlente -30", objeto = "100")),
    GRUESA(R.string.op_ej_gruesa, EntradaOptica(elementos = "lente gruesa 50 -50 10 1.5", objeto = "200", altura = "5")),
    TELESCOPIO(R.string.op_ej_telescopio, EntradaOptica(elementos = "lente 100\nespacio 120\nlente 20", objeto = "5000", altura = "50")),
    REFLEXION_TOTAL(R.string.op_ej_reflexion_total, EntradaOptica(operacion = MetodoId.FIS_OPTICA_SNELL, angulo = "45")),
    CAPAS(R.string.op_ej_capas, EntradaOptica(operacion = MetodoId.FIS_OPTICA_SNELL, indices = "1, 1.5, 1.33", angulo = "60")),
    RENDIJA(R.string.op_ej_rendija, EntradaOptica(operacion = MetodoId.FIS_FRAUNHOFER)),
    RED(R.string.op_ej_red, EntradaOptica(operacion = MetodoId.FIS_FRAUNHOFER, abertura = ModoAbertura.RED, a = "1", d = "4", n = "6", maximo = "40")),
    DOBLE_FFT(R.string.op_ej_doble_fft, EntradaOptica(operacion = MetodoId.FIS_FRAUNHOFER, abertura = ModoAbertura.ESCRITA, tramos = "-3 -2; 2 3", maximo = "20")),
    BORDE(R.string.op_ej_borde, EntradaOptica(operacion = MetodoId.FIS_FRESNEL_BORDE)),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploOpt.queMuestra: Int
    get() = when (this) {
        EjemploOpt.LENTE -> R.string.op_qm_lente
        EjemploOpt.LUPA -> R.string.op_qm_lupa
        EjemploOpt.DOBLETE -> R.string.op_qm_doblete
        EjemploOpt.GRUESA -> R.string.op_qm_gruesa
        EjemploOpt.TELESCOPIO -> R.string.op_qm_telescopio
        EjemploOpt.REFLEXION_TOTAL -> R.string.op_qm_reflexion_total
        EjemploOpt.CAPAS -> R.string.op_qm_capas
        EjemploOpt.RENDIJA -> R.string.op_qm_rendija
        EjemploOpt.RED -> R.string.op_qm_red
        EjemploOpt.DOBLE_FFT -> R.string.op_qm_doble_fft
        EjemploOpt.BORDE -> R.string.op_qm_borde
    }

class PresentacionOpt(val primera: PlotScene?)

sealed interface SalidaOpt {
    data object Nada : SalidaOpt
    data class ErrorEntrada(val campo: CampoOpt, val motivo: Motivo) : SalidaOpt
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionOpt?, val entrada: EntradaOptica? = null) : SalidaOpt
}

data class EstadoOptica(val entrada: EntradaOptica = EntradaOptica(), val salida: SalidaOpt = SalidaOpt.Nada, val enCurso: Boolean = false)

internal class PlanOpt(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionOpt? = when (v) {
        is SistemaParaxial -> PresentacionOpt(GraficosOptica.diagrama(v))
        is RefraccionSnell -> PresentacionOpt(GraficosOptica.snell(v))
        is Difraccion -> PresentacionOpt(GraficosOptica.difraccion(v))
        is BordeFresnel -> PresentacionOpt(GraficosOptica.borde(v))
        else -> null
    }
}

internal object InterpreteOpt {
    class Fallo(val campo: CampoOpt, val motivo: Motivo)

    private class FalloCampo(val campo: CampoOpt, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoOpt, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoOpt, texto: String, contexto: Contexto) = numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    fun planear(e: EntradaOptica, contexto: Contexto): Pair<PlanOpt?, Fallo?> = try {
        val plan = when (e.operacion) {
            MetodoId.FIS_OPTICA_SNELL -> {
                val n = e.indices.split(',', ';', ' ').filter { it.isNotBlank() }.map { InterpreteRaices.escalar(it.trim(), contexto) ?: throw FalloCampo(CampoOpt.INDICES, Motivo.Texto("«${it.trim()}» no es un número")) }
                if (n.size < 2) throw FalloCampo(CampoOpt.INDICES, Motivo.Texto("hacen falta al menos dos índices"))
                val ang = numero(CampoOpt.ANGULO, e.angulo, contexto)
                PlanOpt(e.operacion) { Optica.snell(n.toDoubleArray(), ang) }
            }
            MetodoId.FIS_FRAUNHOFER -> {
                val lambda = positivo(CampoOpt.LAMBDA, e.lambda, contexto)
                val maximo = numero(CampoOpt.MAXIMO, e.maximo, contexto).also { if (!(it > 0 && it < 90)) throw FalloCampo(CampoOpt.MAXIMO, Motivo.Texto("entre 0° y 90°")) }
                if (e.abertura == ModoAbertura.ESCRITA) {
                    val tramos = e.tramos.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { t ->
                        val p = t.split(',', ' ', '\t').filter { it.isNotBlank() }
                        if (p.size != 2) throw FalloCampo(CampoOpt.TRAMOS, Motivo.Texto("cada tramo es «x₁ x₂»"))
                        val a = InterpreteRaices.escalar(p[0], contexto) ?: throw FalloCampo(CampoOpt.TRAMOS, Motivo.Texto("«${p[0]}» no es un número"))
                        val b = InterpreteRaices.escalar(p[1], contexto) ?: throw FalloCampo(CampoOpt.TRAMOS, Motivo.Texto("«${p[1]}» no es un número"))
                        a to b
                    }
                    if (tramos.isEmpty()) throw FalloCampo(CampoOpt.TRAMOS, Motivo.Falta)
                    PlanOpt(e.operacion) { Optica.fraunhoferAbertura(tramos, lambda, maximo) }
                } else {
                    val a = positivo(CampoOpt.A, e.a, contexto)
                    val tipo = when (e.abertura) { ModoAbertura.DOBLE -> TipoAbertura.DOBLE; ModoAbertura.RED -> TipoAbertura.RED; else -> TipoAbertura.RENDIJA }
                    val d = if (tipo == TipoAbertura.RENDIJA) 0.0 else positivo(CampoOpt.D, e.d, contexto)
                    val n = if (tipo == TipoAbertura.RED) e.n.trim().toIntOrNull() ?: throw FalloCampo(CampoOpt.N, if (e.n.isBlank()) Motivo.Falta else Motivo.NoEsEntero) else 2
                    PlanOpt(e.operacion) { Optica.fraunhofer(tipo, a, d, n, lambda, maximo) }
                }
            }
            MetodoId.FIS_FRESNEL_BORDE -> {
                val lambda = positivo(CampoOpt.LAMBDA, e.lambda, contexto)
                val z = positivo(CampoOpt.Z, e.z, contexto)
                val x0 = numero(CampoOpt.X_MIN, e.xMin, contexto)
                val x1 = numero(CampoOpt.X_MAX, e.xMax, contexto)
                if (!(x1 > x0)) throw FalloCampo(CampoOpt.X_MAX, Motivo.Texto("debe ser mayor que x mínimo"))
                PlanOpt(e.operacion) { ctx -> Optica.bordeFresnel(lambda, z, x0, x1, 1001, ctx) }
            }
            else -> {
                val elementos = when (val r = Optica.leer(e.elementos)) {
                    is Resultado.Exito -> r.valor.elementos
                    is Resultado.Fallo -> throw FalloCampo(CampoOpt.ELEMENTOS, Motivo.Texto(r.error.mensaje))
                }
                val s = positivo(CampoOpt.OBJETO, e.objeto, contexto)
                val h = numero(CampoOpt.ALTURA, e.altura, contexto).also { if (it == 0.0) throw FalloCampo(CampoOpt.ALTURA, Motivo.Texto("distinta de 0")) }
                PlanOpt(e.operacion) { Optica.paraxial(elementos, s, h) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Óptica» (fase 26K). */
class OpticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoOptica())
    val estado: StateFlow<EstadoOptica> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaOptica) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploOpt) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "opt"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteOpt.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaOpt.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaOpt.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionOpt?>(null)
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
                it.copy(salida = SalidaOpt.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
