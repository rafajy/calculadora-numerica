package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.ContrasteHardyWeinberg
import es.rafael.calcnumerica.core.bio.Genetica
import es.rafael.calcnumerica.core.bio.SeleccionGenetica
import es.rafael.calcnumerica.core.bio.WrightFisher
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosGenetica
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

/** Las tres operaciones del módulo «Genética de poblaciones» (fase 26G). */
val OPERACIONES_GENETICA: List<MetodoId> = listOf(MetodoId.BIO_HARDY_WEINBERG, MetodoId.BIO_SELECCION, MetodoId.BIO_WRIGHT_FISHER)

/** El formulario de «Genética de poblaciones». */
data class EntradaGenetica(
    val operacion: MetodoId = MetodoId.BIO_HARDY_WEINBERG,
    val nAA: String = "298",
    val nAa: String = "489",
    val naa: String = "213",
    val p0: String = "0.5",
    /** Eficacias de AA, Aa y aa. */
    val eficacias: String = "1, 1, 1",
    val mu: String = "0",
    val nu: String = "0",
    val generaciones: String = "200",
    val n: String = "50",
    val replicas: String = "1000",
    val semilla: String = "1",
)

enum class CampoGen(@StringRes val nombre: Int) {
    N_AA(R.string.ge_campo_naa), N_AA_HET(R.string.ge_campo_naa_het), N_AA_REC(R.string.ge_campo_naa_rec), P0(R.string.ge_campo_p0), EFICACIAS(R.string.ge_campo_eficacias),
    MU(R.string.ge_campo_mu), NU(R.string.ge_campo_nu), GENERACIONES(R.string.ge_campo_generaciones), N(R.string.ge_campo_n), REPLICAS(R.string.ge_campo_replicas), SEMILLA(R.string.ge_campo_semilla),
}

/** Los ejemplos: el grupo sanguíneo MN, la sobredominancia, la selección direccional, la deriva neutral y deriva con selección. */
enum class EjemploGen(@StringRes val nombre: Int, val entrada: EntradaGenetica) {
    MN(R.string.ge_ej_mn, EntradaGenetica()),
    SOBREDOMINANCIA(R.string.ge_ej_sobredominancia, EntradaGenetica(operacion = MetodoId.BIO_SELECCION, p0 = "0.05", eficacias = "0.8, 1, 0.7", generaciones = "150")),
    DIRECCIONAL(R.string.ge_ej_direccional, EntradaGenetica(operacion = MetodoId.BIO_SELECCION, p0 = "0.01", eficacias = "1, 0.95, 0.9", generaciones = "400")),
    DERIVA(R.string.ge_ej_deriva, EntradaGenetica(operacion = MetodoId.BIO_WRIGHT_FISHER, n = "20", p0 = "0.25", generaciones = "2000", replicas = "2000")),
    DERIVA_SELECCION(R.string.ge_ej_deriva_seleccion, EntradaGenetica(operacion = MetodoId.BIO_WRIGHT_FISHER, n = "50", p0 = "0.1", eficacias = "1.1, 1.05, 1", generaciones = "2000", replicas = "1000")),
    HW_RECHAZO(R.string.ge_ej_hw_rechazo, EntradaGenetica(nAA = "70", nAa = "20", naa = "60")),
    LETAL(R.string.ge_ej_letal, EntradaGenetica(operacion = MetodoId.BIO_SELECCION, p0 = "0.5", eficacias = "1, 1, 0", generaciones = "200")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploGen.queMuestra: Int
    get() = when (this) {
    EjemploGen.MN -> R.string.ge_qm_mn
    EjemploGen.SOBREDOMINANCIA -> R.string.ge_qm_sobredominancia
    EjemploGen.DIRECCIONAL -> R.string.ge_qm_direccional
    EjemploGen.DERIVA -> R.string.ge_qm_deriva
    EjemploGen.DERIVA_SELECCION -> R.string.ge_qm_deriva_seleccion
    EjemploGen.HW_RECHAZO -> R.string.ge_qm_hw_rechazo
    EjemploGen.LETAL -> R.string.ge_qm_letal
    }


class PresentacionGen(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaGen {
    data object Nada : SalidaGen
    data class ErrorEntrada(val campo: CampoGen, val motivo: Motivo) : SalidaGen
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionGen?, val entrada: EntradaGenetica? = null) : SalidaGen
}

data class EstadoGenetica(val entrada: EntradaGenetica = EntradaGenetica(), val salida: SalidaGen = SalidaGen.Nada, val enCurso: Boolean = false)

internal class PlanGen(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionGen? = when (v) {
        is ContrasteHardyWeinberg -> PresentacionGen(GraficosGenetica.hardyWeinberg(v), null)
        is SeleccionGenetica -> PresentacionGen(GraficosGenetica.seleccion(v), null)
        is WrightFisher -> PresentacionGen(GraficosGenetica.trayectorias(v), GraficosGenetica.tiempos(v))
        else -> null
    }
}

internal object InterpreteGen {
    class Fallo(val campo: CampoGen, val motivo: Motivo)

    private class FalloCampo(val campo: CampoGen, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoGen, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoGen, texto: String, rango: LongRange): Long {
        val n = texto.trim().toLongOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    private fun frecuencia(campo: CampoGen, texto: String, contexto: Contexto): Double =
        numero(campo, texto, contexto).also { if (!(it in 0.0..1.0)) throw FalloCampo(campo, Motivo.Texto("entre 0 y 1")) }

    private fun eficacias(texto: String, contexto: Contexto): DoubleArray {
        val partes = texto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.size != 3) throw FalloCampo(CampoGen.EFICACIAS, Motivo.Texto("tres números: AA, Aa, aa"))
        val w = DoubleArray(3) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(CampoGen.EFICACIAS, Motivo.Texto("«${partes[it]}» no es un número")) }
        if (w.any { it < 0 } || w.all { it == 0.0 }) throw FalloCampo(CampoGen.EFICACIAS, Motivo.Texto("≥ 0 y no todas 0"))
        return w
    }

    fun planear(e: EntradaGenetica, contexto: Contexto): Pair<PlanGen?, Fallo?> = try {
        val plan = when (e.operacion) {
            MetodoId.BIO_HARDY_WEINBERG -> {
                val a = entero(CampoGen.N_AA, e.nAA, 0L..50_000_000L)
                val b = entero(CampoGen.N_AA_HET, e.nAa, 0L..50_000_000L)
                val c = entero(CampoGen.N_AA_REC, e.naa, 0L..50_000_000L)
                if (a + b + c == 0L) throw FalloCampo(CampoGen.N_AA, Motivo.Texto("hace falta al menos un individuo"))
                PlanGen(e.operacion) { Genetica.hardyWeinberg(a, b, c) }
            }
            MetodoId.BIO_SELECCION -> {
                val p0 = frecuencia(CampoGen.P0, e.p0, contexto)
                val w = eficacias(e.eficacias, contexto)
                val mu = frecuencia(CampoGen.MU, e.mu, contexto)
                val nu = frecuencia(CampoGen.NU, e.nu, contexto)
                val g = entero(CampoGen.GENERACIONES, e.generaciones, 1L..Genetica.MAX_GENERACIONES.toLong()).toInt()
                PlanGen(e.operacion) { ctx -> Genetica.seleccion(p0, w, mu, nu, g, ctx) }
            }
            else -> {
                val n = entero(CampoGen.N, e.n, 1L..Genetica.MAX_N.toLong()).toInt()
                val p0 = frecuencia(CampoGen.P0, e.p0, contexto)
                val w = eficacias(e.eficacias, contexto)
                val mu = frecuencia(CampoGen.MU, e.mu, contexto)
                val nu = frecuencia(CampoGen.NU, e.nu, contexto)
                val g = entero(CampoGen.GENERACIONES, e.generaciones, 1L..Genetica.MAX_GENERACIONES.toLong()).toInt()
                val r = entero(CampoGen.REPLICAS, e.replicas, 1L..Genetica.MAX_REPLICAS.toLong()).toInt()
                if (g.toLong() * r > 50_000_000L) throw FalloCampo(CampoGen.REPLICAS, Motivo.Texto("generaciones × réplicas como mucho 5·10⁷"))
                val semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoGen.SEMILLA, if (e.semilla.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
                PlanGen(e.operacion) { ctx -> Genetica.wrightFisher(n, p0, w, mu, nu, g, r, semilla, ctx) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Genética de poblaciones» (fase 26G). */
class GeneticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoGenetica())
    val estado: StateFlow<EstadoGenetica> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaGenetica) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploGen) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "gen"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteGen.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaGen.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaGen.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionGen?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = entrada.operacion == MetodoId.BIO_WRIGHT_FISHER,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaGen.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
