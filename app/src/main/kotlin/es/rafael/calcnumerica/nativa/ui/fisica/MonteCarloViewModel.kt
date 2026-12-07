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
import es.rafael.calcnumerica.core.physics.BarridoIsing
import es.rafael.calcnumerica.core.physics.Caminatas
import es.rafael.calcnumerica.core.physics.DinamicaIsing
import es.rafael.calcnumerica.core.physics.MonteCarloFisico
import es.rafael.calcnumerica.core.physics.Percolacion
import es.rafael.calcnumerica.core.physics.SimulacionIsing
import es.rafael.calcnumerica.core.plot.GraficosMC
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

/** Las cuatro operaciones del módulo «Física estadística» (fase 26M). */
val OPERACIONES_MC: List<MetodoId> = listOf(MetodoId.FIS_ISING, MetodoId.FIS_ISING_BARRIDO, MetodoId.FIS_CAMINATA, MetodoId.FIS_PERCOLACION)

/** El nombre de cada dinámica. */
val DinamicaIsing.nombreRes: Int get() = when (this) { DinamicaIsing.METROPOLIS -> R.string.mc_metropolis; DinamicaIsing.WOLFF -> R.string.mc_wolff }

/** Para el informe, fuera de este paquete. */
fun nombreDinamicaIsing(d: DinamicaIsing): Int = d.nombreRes

/** El formulario de «Física estadística». */
data class EntradaMC(
    val operacion: MetodoId = MetodoId.FIS_ISING,
    val lado: String = "64",
    val temperatura: String = "1.8",
    val campo: String = "0",
    val barridos: String = "300",
    val dinamica: DinamicaIsing = DinamicaIsing.METROPOLIS,
    val fotogramas: String = "61",
    val semilla: String = "1",
    val tMin: String = "1.5",
    val tMax: String = "3.5",
    val nT: String = "21",
    val termalizacion: String = "300",
    val medida: String = "2000",
    val dimension: String = "2",
    val pasos: String = "1000",
    val caminantes: String = "2000",
    val p: String = "0.5927",
    val replicas: String = "100",
    val pMin: String = "0.5",
    val pMax: String = "0.7",
    val puntos: String = "11",
)

enum class CampoMC(@StringRes val nombre: Int) {
    LADO(R.string.mc_campo_lado), TEMPERATURA(R.string.mc_campo_temperatura), CAMPO(R.string.mc_campo_campo), BARRIDOS(R.string.mc_campo_barridos),
    FOTOGRAMAS(R.string.mc_campo_fotogramas), SEMILLA(R.string.mc_campo_semilla), T_MIN(R.string.mc_campo_t_min), T_MAX(R.string.mc_campo_t_max), N_T(R.string.mc_campo_n_t),
    TERMALIZACION(R.string.mc_campo_termalizacion), MEDIDA(R.string.mc_campo_medida), DIMENSION(R.string.mc_campo_dimension), PASOS(R.string.mc_campo_pasos),
    CAMINANTES(R.string.mc_campo_caminantes), P(R.string.mc_campo_p), REPLICAS(R.string.mc_campo_replicas), P_MIN(R.string.mc_campo_p_min), P_MAX(R.string.mc_campo_p_max), PUNTOS(R.string.mc_campo_puntos),
}

/** Los ejemplos: Ising ordenado, crítico, desordenado y con campo, el barrido en T, caminatas en 2D y 3D, y la percolación crítica y subcrítica. */
enum class EjemploMC(@StringRes val nombre: Int, val entrada: EntradaMC) {
    ORDEN(R.string.mc_ej_orden, EntradaMC()),
    CRITICO(R.string.mc_ej_critico, EntradaMC(temperatura = "2.27", dinamica = DinamicaIsing.WOLFF)),
    DESORDEN(R.string.mc_ej_desorden, EntradaMC(temperatura = "3.5")),
    CAMPO(R.string.mc_ej_campo, EntradaMC(temperatura = "2.5", campo = "0.3")),
    BARRIDO(R.string.mc_ej_barrido, EntradaMC(operacion = MetodoId.FIS_ISING_BARRIDO, lado = "16", dinamica = DinamicaIsing.WOLFF)),
    CAMINATA_2D(R.string.mc_ej_caminata_2d, EntradaMC(operacion = MetodoId.FIS_CAMINATA)),
    CAMINATA_3D(R.string.mc_ej_caminata_3d, EntradaMC(operacion = MetodoId.FIS_CAMINATA, dimension = "3")),
    PERCOLACION(R.string.mc_ej_percolacion, EntradaMC(operacion = MetodoId.FIS_PERCOLACION)),
    SUBCRITICA(R.string.mc_ej_subcritica, EntradaMC(operacion = MetodoId.FIS_PERCOLACION, p = "0.45", replicas = "1")),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploMC.queMuestra: Int
    get() = when (this) {
        EjemploMC.ORDEN -> R.string.mc_qm_orden
        EjemploMC.CRITICO -> R.string.mc_qm_critico
        EjemploMC.DESORDEN -> R.string.mc_qm_desorden
        EjemploMC.CAMPO -> R.string.mc_qm_campo
        EjemploMC.BARRIDO -> R.string.mc_qm_barrido
        EjemploMC.CAMINATA_2D -> R.string.mc_qm_caminata_2d
        EjemploMC.CAMINATA_3D -> R.string.mc_qm_caminata_3d
        EjemploMC.PERCOLACION -> R.string.mc_qm_percolacion
        EjemploMC.SUBCRITICA -> R.string.mc_qm_subcritica
    }

/** Lo que se dibuja (la simulación de Ising se pinta fotograma a fotograma). */
class PresentacionMC(val ising: SimulacionIsing?, val escenas: List<Pair<Int, PlotScene>>)

sealed interface SalidaMC {
    data object Nada : SalidaMC
    data class ErrorEntrada(val campo: CampoMC, val motivo: Motivo) : SalidaMC
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionMC?, val entrada: EntradaMC? = null) : SalidaMC
}

data class EstadoMC(val entrada: EntradaMC = EntradaMC(), val salida: SalidaMC = SalidaMC.Nada, val enCurso: Boolean = false)

internal class PlanMC(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionMC? = when (v) {
        is SimulacionIsing -> PresentacionMC(v, listOf(R.string.mc_grafica_series to GraficosMC.series(v)))
        is BarridoIsing -> PresentacionMC(null, listOf(R.string.mc_grafica_m to GraficosMC.barrido(v, 0), R.string.mc_grafica_c to GraficosMC.barrido(v, 1), R.string.mc_grafica_chi to GraficosMC.barrido(v, 2), R.string.mc_grafica_e to GraficosMC.barrido(v, 3)))
        is Caminatas -> PresentacionMC(null, listOf(R.string.mc_grafica_r2 to GraficosMC.r2(v), R.string.mc_grafica_trayectorias to GraficosMC.trayectorias(v)))
        is Percolacion -> PresentacionMC(null, listOfNotNull(R.string.mc_grafica_racimos to GraficosMC.racimos(v), GraficosMC.atravesar(v)?.let { R.string.mc_grafica_atravesar to it }))
        else -> null
    }
}

internal object InterpreteMC {
    class Fallo(val campo: CampoMC, val motivo: Motivo)

    private class FalloCampo(val campo: CampoMC, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoMC, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoMC, texto: String, rango: IntRange): Int {
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    private fun semilla(texto: String) = texto.trim().toLongOrNull() ?: throw FalloCampo(CampoMC.SEMILLA, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)

    fun planear(e: EntradaMC, contexto: Contexto): Pair<PlanMC?, Fallo?> = try {
        val plan = when (e.operacion) {
            MetodoId.FIS_ISING_BARRIDO -> {
                val l = entero(CampoMC.LADO, e.lado, 2..MonteCarloFisico.MAX_LADO)
                val t0 = numero(CampoMC.T_MIN, e.tMin, contexto).also { if (!(it > 0)) throw FalloCampo(CampoMC.T_MIN, Motivo.Texto("debe ser positiva")) }
                val t1 = numero(CampoMC.T_MAX, e.tMax, contexto).also { if (!(it > t0)) throw FalloCampo(CampoMC.T_MAX, Motivo.Texto("debe ser mayor que T mínima")) }
                val n = entero(CampoMC.N_T, e.nT, 1..200)
                val h = numero(CampoMC.CAMPO, e.campo, contexto)
                val term = entero(CampoMC.TERMALIZACION, e.termalizacion, 0..1_000_000)
                val med = entero(CampoMC.MEDIDA, e.medida, 5 * MonteCarloFisico.BLOQUES..10_000_000)
                val t = DoubleArray(n) { if (n == 1) t0 else t0 + (t1 - t0) * it / (n - 1) }
                val s = semilla(e.semilla)
                PlanMC(e.operacion) { ctx -> MonteCarloFisico.barridoIsing(l, t, h, term, med, e.dinamica, s, ctx) }
            }
            MetodoId.FIS_CAMINATA -> {
                val d = entero(CampoMC.DIMENSION, e.dimension, 1..3)
                val n = entero(CampoMC.PASOS, e.pasos, 1..100_000)
                val r = entero(CampoMC.CAMINANTES, e.caminantes, 2..100_000)
                val s = semilla(e.semilla)
                PlanMC(e.operacion) { ctx -> MonteCarloFisico.caminatas(d, n, r, s, ctx) }
            }
            MetodoId.FIS_PERCOLACION -> {
                val l = entero(CampoMC.LADO, e.lado, 2..MonteCarloFisico.MAX_LADO)
                val p = numero(CampoMC.P, e.p, contexto).also { if (!(it in 0.0..1.0)) throw FalloCampo(CampoMC.P, Motivo.Texto("entre 0 y 1")) }
                val r = entero(CampoMC.REPLICAS, e.replicas, 1..10_000)
                val a = numero(CampoMC.P_MIN, e.pMin, contexto)
                val b = numero(CampoMC.P_MAX, e.pMax, contexto).also { if (!(it > a && it <= 1 && a >= 0)) throw FalloCampo(CampoMC.P_MAX, Motivo.Texto("0 ≤ p mín < p máx ≤ 1")) }
                val n = entero(CampoMC.PUNTOS, e.puntos, 2..201)
                val s = semilla(e.semilla)
                PlanMC(e.operacion) { ctx -> MonteCarloFisico.percolacion(l, p, r, a, b, n, s, ctx) }
            }
            else -> {
                val l = entero(CampoMC.LADO, e.lado, 2..MonteCarloFisico.MAX_LADO)
                val t = numero(CampoMC.TEMPERATURA, e.temperatura, contexto).also { if (!(it > 0)) throw FalloCampo(CampoMC.TEMPERATURA, Motivo.Texto("debe ser positiva")) }
                val h = numero(CampoMC.CAMPO, e.campo, contexto)
                if (h != 0.0 && e.dinamica == DinamicaIsing.WOLFF) throw FalloCampo(CampoMC.CAMPO, Motivo.Texto("Wolff solo vale con h = 0: usa Metropolis"))
                val b = entero(CampoMC.BARRIDOS, e.barridos, 1..1_000_000)
                val f = entero(CampoMC.FOTOGRAMAS, e.fotogramas, 2..201)
                val s = semilla(e.semilla)
                PlanMC(e.operacion) { ctx -> MonteCarloFisico.ising(l, t, h, b, e.dinamica, f, s, ctx) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Física estadística» (fase 26M). */
class MonteCarloViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoMC())
    val estado: StateFlow<EstadoMC> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaMC) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploMC) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "mc"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteMC.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaMC.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaMC.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionMC?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = entrada.operacion != MetodoId.FIS_CAMINATA,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaMC.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
