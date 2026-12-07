package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.BordeRD
import es.rafael.calcnumerica.core.bio.DispersionTuring
import es.rafael.calcnumerica.core.bio.ModeloRD
import es.rafael.calcnumerica.core.bio.ProblemaRD
import es.rafael.calcnumerica.core.bio.ReaccionDifusion
import es.rafael.calcnumerica.core.bio.SimulacionRD
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosRD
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
import kotlin.math.sqrt

/** Las dos operaciones del módulo «Reacción-difusión» (fase 26I). */
val OPERACIONES_RD: List<MetodoId> = listOf(MetodoId.BIO_REACCION_DIFUSION, MetodoId.BIO_TURING)

/** El nombre de cada modelo. */
val ModeloRD.nombreRes: Int get() = when (this) { ModeloRD.FISHER_KPP -> R.string.rd_modelo_fisher; ModeloRD.GRAY_SCOTT -> R.string.rd_modelo_gray_scott; ModeloRD.SCHNAKENBERG -> R.string.rd_modelo_schnakenberg; ModeloRD.ESCRITO -> R.string.rd_modelo_escrito }

/** Para el informe, fuera de este paquete. */
fun nombreModeloRD(m: ModeloRD): Int = m.nombreRes

/** El formulario de «Reacción-difusión». */
data class EntradaRD(
    val operacion: MetodoId = MetodoId.BIO_REACCION_DIFUSION,
    val modelo: ModeloRD = ModeloRD.FISHER_KPP,
    val parametros: String = "r = 1",
    val du: String = "1",
    val dv: String = "1",
    val f: String = "a - (b + 1)*u + u^2*v",
    val g: String = "b*u - u^2*v",
    val dosD: Boolean = false,
    val periodico: Boolean = false,
    val celdas: String = "1000",
    val longitud: String = "200",
    val dt: String = "0.05",
    val tFinal: String = "60",
    val fotogramas: String = "61",
    val semilla: String = "1",
)

enum class CampoRD(@StringRes val nombre: Int) {
    PARAMETROS(R.string.rd_campo_parametros), DU(R.string.rd_campo_du), DV(R.string.rd_campo_dv), F(R.string.rd_campo_f), G(R.string.rd_campo_g),
    CELDAS(R.string.rd_campo_celdas), LONGITUD(R.string.rd_campo_longitud), DT(R.string.rd_campo_dt), T_FINAL(R.string.rd_campo_t_final),
    FOTOGRAMAS(R.string.rd_campo_fotogramas), SEMILLA(R.string.rd_campo_semilla),
}

/** Los ejemplos: el frente de Fisher (1D y 2D), Gray–Scott (manchas y laberinto), Schnakenberg (1D y 2D), su dispersión y un bruselador escrito. */
enum class EjemploRD(@StringRes val nombre: Int, val entrada: EntradaRD) {
    FISHER(R.string.rd_ej_fisher, EntradaRD()),
    FISHER_2D(R.string.rd_ej_fisher_2d, EntradaRD(dosD = true, celdas = "96", longitud = "100", dt = "0.1", tFinal = "30", fotogramas = "31")),
    MANCHAS(R.string.rd_ej_manchas, EntradaRD(modelo = ModeloRD.GRAY_SCOTT, parametros = "F = 0.037, k = 0.06", du = "2e-5", dv = "1e-5", dosD = true, periodico = true, celdas = "64", longitud = "0.64", dt = "1", tFinal = "1500", fotogramas = "31")),
    LABERINTO(R.string.rd_ej_laberinto, EntradaRD(modelo = ModeloRD.GRAY_SCOTT, parametros = "F = 0.029, k = 0.057", du = "2e-5", dv = "1e-5", dosD = true, periodico = true, celdas = "64", longitud = "0.64", dt = "1", tFinal = "2000", fotogramas = "41")),
    RAYAS(R.string.rd_ej_rayas, EntradaRD(modelo = ModeloRD.SCHNAKENBERG, parametros = "a = 0.1, b = 0.9, gamma = 1", dv = "20", periodico = true, celdas = "256", longitud = "100", dt = "0.05", tFinal = "200", fotogramas = "41")),
    TURING_2D(R.string.rd_ej_turing_2d, EntradaRD(modelo = ModeloRD.SCHNAKENBERG, parametros = "a = 0.1, b = 0.9, gamma = 1", dv = "20", dosD = true, periodico = true, celdas = "64", longitud = "60", dt = "0.1", tFinal = "150", fotogramas = "31")),
    DISPERSION(R.string.rd_ej_dispersion, EntradaRD(operacion = MetodoId.BIO_TURING, modelo = ModeloRD.SCHNAKENBERG, parametros = "a = 0.1, b = 0.9, gamma = 1", dv = "20")),
    BRUSELADOR(R.string.rd_ej_bruselador, EntradaRD(modelo = ModeloRD.ESCRITO, parametros = "a = 4.5, b = 7.5, u0 = 4.5, v0 = 1.7", du = "2", dv = "16", periodico = true, celdas = "200", longitud = "50", dt = "0.01", tFinal = "60", fotogramas = "31")),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploRD.queMuestra: Int
    get() = when (this) {
        EjemploRD.FISHER -> R.string.rd_qm_fisher
        EjemploRD.FISHER_2D -> R.string.rd_qm_fisher_2d
        EjemploRD.MANCHAS -> R.string.rd_qm_manchas
        EjemploRD.LABERINTO -> R.string.rd_qm_laberinto
        EjemploRD.RAYAS -> R.string.rd_qm_rayas
        EjemploRD.TURING_2D -> R.string.rd_qm_turing_2d
        EjemploRD.DISPERSION -> R.string.rd_qm_dispersion
        EjemploRD.BRUSELADOR -> R.string.rd_qm_bruselador
    }

/** Lo que se dibuja: la simulación (sus fotogramas se pintan al vuelo), el frente y la dispersión. */
class PresentacionRD(val simulacion: SimulacionRD?, val frente: PlotScene?, val dispersion: PlotScene?, val datosDispersion: DispersionTuring?)

sealed interface SalidaRD {
    data object Nada : SalidaRD
    data class ErrorEntrada(val campo: CampoRD, val motivo: Motivo) : SalidaRD
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionRD?, val entrada: EntradaRD? = null) : SalidaRD
}

data class EstadoRD(val entrada: EntradaRD = EntradaRD(), val salida: SalidaRD = SalidaRD.Nada, val enCurso: Boolean = false)

internal class PlanRD(val metodo: MetodoId, private val problema: ProblemaRD, private val contexto: Contexto, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionRD? {
        val disp = if (problema.modelo.especies == 2) (ReaccionDifusion.dispersion(problema, contexto) as? Resultado.Exito)?.valor else null
        return when (v) {
            is SimulacionRD -> {
                val teorica = if (problema.modelo == ModeloRD.FISHER_KPP) 2 * sqrt(problema.parametros.getValue("r") * problema.du) else null
                PresentacionRD(v, GraficosRD.frente(v, teorica), disp?.let { GraficosRD.dispersion(it) }, disp)
            }
            is DispersionTuring -> PresentacionRD(null, null, GraficosRD.dispersion(v), v)
            else -> null
        }
    }
}

internal object InterpreteRD {
    class Fallo(val campo: CampoRD, val motivo: Motivo)

    private class FalloCampo(val campo: CampoRD, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoRD, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoRD, texto: String, contexto: Contexto) = numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    private fun entero(campo: CampoRD, texto: String, rango: IntRange): Int {
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    fun planear(e: EntradaRD, contexto: Contexto): Pair<PlanRD?, Fallo?> = try {
        val par = LinkedHashMap<String, Double>()
        for (parte in e.parametros.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val i = parte.indexOf('=')
            if (i <= 0) throw FalloCampo(CampoRD.PARAMETROS, Motivo.Texto("«$parte» debe ser «nombre = valor»"))
            val n = parte.substring(0, i).trim()
            par[n] = InterpreteRaices.escalar(parte.substring(i + 1).trim(), contexto) ?: throw FalloCampo(CampoRD.PARAMETROS, Motivo.Texto("el valor de «$n» no es un número"))
        }
        e.modelo.parametros.firstOrNull { it !in par }?.let { throw FalloCampo(CampoRD.PARAMETROS, Motivo.Texto("falta «$it» (${e.modelo.parametros.joinToString(", ")})")) }
        val du = positivo(CampoRD.DU, e.du, contexto)
        val dv = if (e.modelo.especies == 2) positivo(CampoRD.DV, e.dv, contexto) else 1.0
        val turing = e.operacion == MetodoId.BIO_TURING
        if (turing && e.modelo.especies < 2) throw FalloCampo(CampoRD.PARAMETROS, Motivo.Texto("el análisis de Turing necesita dos especies: elige otro modelo"))
        val base = ProblemaRD(e.modelo, par, du, dv, e.f, e.g)
        val plan = if (turing) PlanRD(e.operacion, base, contexto) { ReaccionDifusion.dispersion(base, contexto) } else {
            val dim = if (e.dosD) 2 else 1
            val n = entero(CampoRD.CELDAS, e.celdas, 8..(if (dim == 1) ReaccionDifusion.MAX_CELDAS_1D else ReaccionDifusion.MAX_LADO_2D))
            val p = base.copy(
                dimension = dim, celdas = n, longitud = positivo(CampoRD.LONGITUD, e.longitud, contexto), borde = if (e.periodico) BordeRD.PERIODICO else BordeRD.NEUMANN,
                dt = positivo(CampoRD.DT, e.dt, contexto), tFinal = positivo(CampoRD.T_FINAL, e.tFinal, contexto), fotogramas = entero(CampoRD.FOTOGRAMAS, e.fotogramas, 2..201),
                semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoRD.SEMILLA, if (e.semilla.isBlank()) Motivo.Falta else Motivo.NoEsEntero),
            )
            PlanRD(e.operacion, p, contexto) { ctx -> ReaccionDifusion.simular(p, contexto, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Reacción-difusión» (fase 26I). */
class ReaccionDifusionViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoRD())
    val estado: StateFlow<EstadoRD> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaRD) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploRD) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "rd"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val (plan, fallo) = InterpreteRD.planear(entrada, contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaRD.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaRD.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionRD?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = entrada.operacion == MetodoId.BIO_REACCION_DIFUSION,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaRD.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
