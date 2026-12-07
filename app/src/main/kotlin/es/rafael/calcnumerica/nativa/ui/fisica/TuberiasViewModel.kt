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
import es.rafael.calcnumerica.core.physics.FriccionTuberia
import es.rafael.calcnumerica.core.physics.NudoRed
import es.rafael.calcnumerica.core.physics.RedTuberias
import es.rafael.calcnumerica.core.physics.TramoRed
import es.rafael.calcnumerica.core.physics.Tuberias
import es.rafael.calcnumerica.core.plot.GraficosTuberias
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

/** Las dos operaciones del módulo «Tuberías» (fase 26N). */
val OPERACIONES_TUBERIAS: List<MetodoId> = listOf(MetodoId.FIS_TUBERIA, MetodoId.FIS_RED_TUBERIAS)

/** El formulario (SI: m, m³/s, m²/s, kg/m³). */
data class EntradaTuberias(
    val operacion: MetodoId = MetodoId.FIS_TUBERIA,
    val diametro: String = "0.2",
    val rugosidad: String = "0.05e-3",
    val caudal: String = "0.05",
    val viscosidad: String = "1e-6",
    val longitud: String = "1000",
    val densidad: String = "1000",
    /** Nudos «nombre, H, altura» (depósito) o «nombre, Q, demanda». */
    val nudos: String = "A, H, 100\nB, Q, 0.03\nC, Q, 0.02\nD, Q, 0.04\nE, H, 90",
    /** Tramos «desde, hasta, L, D, ε». */
    val tramos: String = "A, B, 500, 0.3, 5e-5\nB, C, 400, 0.2, 5e-5\nC, D, 300, 0.2, 5e-5\nB, D, 600, 0.25, 5e-5\nE, D, 800, 0.2, 5e-5\nA, C, 900, 0.15, 5e-5",
)

enum class CampoTub(@StringRes val nombre: Int) {
    DIAMETRO(R.string.tu_campo_diametro), RUGOSIDAD(R.string.tu_campo_rugosidad), CAUDAL(R.string.tu_campo_caudal), VISCOSIDAD(R.string.tu_campo_viscosidad),
    LONGITUD(R.string.tu_campo_longitud), DENSIDAD(R.string.tu_campo_densidad), NUDOS(R.string.tu_campo_nudos), TRAMOS(R.string.tu_campo_tramos),
}

/** Los ejemplos: agua por una tubería de acero comercial, un flujo laminar de aceite, la red con dos depósitos y una sola tubería entre dos depósitos. */
enum class EjemploTub(@StringRes val nombre: Int, val entrada: EntradaTuberias) {
    AGUA(R.string.tu_ej_agua, EntradaTuberias()),
    ACEITE(R.string.tu_ej_aceite, EntradaTuberias(diametro = "0.05", caudal = "0.001", viscosidad = "1e-4", rugosidad = "0", densidad = "900", longitud = "100")),
    RED(R.string.tu_ej_red, EntradaTuberias(operacion = MetodoId.FIS_RED_TUBERIAS)),
    DOS_DEPOSITOS(R.string.tu_ej_dos_depositos, EntradaTuberias(operacion = MetodoId.FIS_RED_TUBERIAS, nudos = "A, H, 100\nB, H, 80", tramos = "A, B, 1000, 0.2, 5e-5")),
    RUGOSA(R.string.tu_ej_rugosa, EntradaTuberias(diametro = "0.3", caudal = "0.2", rugosidad = "0.001")),
    CAPILAR(R.string.tu_ej_capilar, EntradaTuberias(diametro = "0.01", caudal = "1e-5")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploTub.queMuestra: Int
    get() = when (this) {
    EjemploTub.AGUA -> R.string.tu_qm_agua
    EjemploTub.ACEITE -> R.string.tu_qm_aceite
    EjemploTub.RED -> R.string.tu_qm_red
    EjemploTub.DOS_DEPOSITOS -> R.string.tu_qm_dos_depositos
    EjemploTub.RUGOSA -> R.string.tu_qm_rugosa
    EjemploTub.CAPILAR -> R.string.tu_qm_capilar
    }


sealed interface SalidaTub {
    data object Nada : SalidaTub
    data class ErrorEntrada(val campo: CampoTub, val motivo: Motivo) : SalidaTub
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val grafica: PlotScene?, val entrada: EntradaTuberias? = null) : SalidaTub
}

data class EstadoTuberias(val entrada: EntradaTuberias = EntradaTuberias(), val salida: SalidaTub = SalidaTub.Nada, val enCurso: Boolean = false)

internal class PlanTub(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)
    fun presentar(v: ConSalidas): PlotScene? = when (v) {
        is FriccionTuberia -> GraficosTuberias.moody(v)
        is RedTuberias -> GraficosTuberias.red(v)
        else -> null
    }
}

internal object InterpreteTub {
    class Fallo(val campo: CampoTub, val motivo: Motivo)

    private class FalloCampo(val campo: CampoTub, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoTub, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoTub, texto: String, contexto: Contexto) = numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    private fun partes(linea: String) = linea.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

    fun planear(e: EntradaTuberias, contexto: Contexto): Pair<PlanTub?, Fallo?> = try {
        val nu = positivo(CampoTub.VISCOSIDAD, e.viscosidad, contexto)
        val plan = if (e.operacion == MetodoId.FIS_TUBERIA) {
            val d = positivo(CampoTub.DIAMETRO, e.diametro, contexto)
            val eps = numero(CampoTub.RUGOSIDAD, e.rugosidad, contexto).also { if (it < 0 || it > d / 10) throw FalloCampo(CampoTub.RUGOSIDAD, Motivo.Texto("entre 0 y D/10")) }
            val q = positivo(CampoTub.CAUDAL, e.caudal, contexto)
            val l = positivo(CampoTub.LONGITUD, e.longitud, contexto)
            val rho = positivo(CampoTub.DENSIDAD, e.densidad, contexto)
            PlanTub(e.operacion) { ctx -> Tuberias.tuberia(d, eps, q, nu, l, rho, Tuberias.G, ctx) }
        } else {
            val nombres = ArrayList<String>()
            val nudos = ArrayList<NudoRed>()
            e.nudos.lines().forEachIndexed { k, l ->
                if (l.isBlank()) return@forEachIndexed
                val p = partes(l)
                if (p.size != 3) throw FalloCampo(CampoTub.NUDOS, Motivo.Texto("línea ${k + 1}: nombre, H o Q, valor"))
                if (p[0] in nombres) throw FalloCampo(CampoTub.NUDOS, Motivo.Texto("el nudo «${p[0]}» está repetido"))
                val v = InterpreteRaices.escalar(p[2], contexto) ?: throw FalloCampo(CampoTub.NUDOS, Motivo.Texto("línea ${k + 1}: «${p[2]}» no es un número"))
                nombres.add(p[0])
                nudos.add(when (p[1].uppercase()) {
                    "H" -> NudoRed(p[0], v, 0.0)
                    "Q" -> NudoRed(p[0], null, v)
                    else -> throw FalloCampo(CampoTub.NUDOS, Motivo.Texto("línea ${k + 1}: el tipo es H (depósito) o Q (demanda)"))
                })
            }
            if (nudos.size < 2) throw FalloCampo(CampoTub.NUDOS, Motivo.Texto("al menos dos nudos"))
            val tramos = ArrayList<TramoRed>()
            e.tramos.lines().forEachIndexed { k, l ->
                if (l.isBlank()) return@forEachIndexed
                val p = partes(l)
                if (p.size != 5) throw FalloCampo(CampoTub.TRAMOS, Motivo.Texto("línea ${k + 1}: desde, hasta, L, D, ε"))
                val a = nombres.indexOf(p[0]).takeIf { it >= 0 } ?: throw FalloCampo(CampoTub.TRAMOS, Motivo.Texto("línea ${k + 1}: no hay ningún nudo «${p[0]}»"))
                val b = nombres.indexOf(p[1]).takeIf { it >= 0 } ?: throw FalloCampo(CampoTub.TRAMOS, Motivo.Texto("línea ${k + 1}: no hay ningún nudo «${p[1]}»"))
                val v = DoubleArray(3) { InterpreteRaices.escalar(p[2 + it], contexto) ?: throw FalloCampo(CampoTub.TRAMOS, Motivo.Texto("línea ${k + 1}: «${p[2 + it]}» no es un número")) }
                tramos.add(TramoRed(a, b, v[0], v[1], v[2]))
            }
            if (tramos.isEmpty()) throw FalloCampo(CampoTub.TRAMOS, Motivo.Falta)
            PlanTub(e.operacion) { ctx -> Tuberias.red(nudos, tramos, nu, Tuberias.G, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Tuberías» (fase 26N). */
class TuberiasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoTuberias())
    val estado: StateFlow<EstadoTuberias> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaTuberias) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploTub) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "tub"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteTub.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaTub.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaTub.Nada, enCurso = true) }
        val grafica = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) grafica.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaTub.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, grafica.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
