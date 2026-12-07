package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosCinetica
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.reactions.AjusteCinetica
import es.rafael.calcnumerica.core.reactions.Cinetica
import es.rafael.calcnumerica.core.reactions.ComparacionEstocastica
import es.rafael.calcnumerica.core.reactions.Reacciones
import es.rafael.calcnumerica.core.reactions.RedReacciones
import es.rafael.calcnumerica.core.reactions.SimulacionCinetica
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

/** Las tres operaciones del módulo «Cinética química» (fase 26O). */
val OPERACIONES_CINETICA: List<MetodoId> = listOf(MetodoId.REAC_CINETICA, MetodoId.REAC_AJUSTE_K, MetodoId.REAC_CINETICA_ESTOCASTICA)

private const val MM = "E + S -> C : k1\nC -> E + S : km1\nC -> E + P : k2"
private const val CONSECUTIVAS = "A -> B : k1\nB -> C : k2"

/** El formulario de «Cinética química». */
data class EntradaCinetica(
    val operacion: MetodoId = MetodoId.REAC_CINETICA,
    val mecanismo: String = CONSECUTIVAS,
    val parametros: String = "k1 = 1.3, k2 = 0.4",
    val iniciales: String = "A = 1",
    val tFinal: String = "10",
    val puntos: String = "201",
    val metodo: MetodoId = MetodoId.EDO_BDF2_ADAPTATIVO,
    val logaritmico: Boolean = false,
    val intermedias: String = "",
    val ajustar: String = "k1, k2",
    val observadas: String = "B, C",
    val datos: String = "0.5, 0.4300, 0.0455\n1, 0.5718, 0.1631\n1.5, 0.5867, 0.2706\n2, 0.5367, 0.3771\n3, 0.4082, 0.5719\n4, 0.2844, 0.7127\n6, 0.1356, 0.8750\n8, 0.0595, 0.9360\n10, 0.0252, 0.9821",
    val realizaciones: String = "200",
    val semilla: String = "1",
    val nivel: String = "95",
)

enum class CampoCin(@StringRes val nombre: Int) {
    MECANISMO(R.string.cq_campo_mecanismo), PARAMETROS(R.string.cq_campo_parametros), INICIALES(R.string.cq_campo_iniciales), T_FINAL(R.string.cq_campo_t_final),
    PUNTOS(R.string.cq_campo_puntos), INTERMEDIAS(R.string.cq_campo_intermedias), AJUSTAR(R.string.cq_campo_ajustar), OBSERVADAS(R.string.cq_campo_observadas),
    DATOS(R.string.cq_campo_datos), REALIZACIONES(R.string.cq_campo_realizaciones), SEMILLA(R.string.cq_campo_semilla), NIVEL(R.string.cq_campo_nivel),
}

/** Los ejemplos: primer orden, consecutivas, equilibrio, Robertson, Michaelis–Menten por estado estacionario, el bruselador, un ajuste y pocas moléculas. */
enum class EjemploCin(@StringRes val nombre: Int, val entrada: EntradaCinetica) {
    CONSECUTIVAS(R.string.cq_ej_consecutivas, EntradaCinetica()),
    PRIMER_ORDEN(R.string.cq_ej_primer_orden, EntradaCinetica(mecanismo = "A -> B : k", parametros = "k = 0.7", iniciales = "A = 2", tFinal = "6")),
    EQUILIBRIO(R.string.cq_ej_equilibrio, EntradaCinetica(mecanismo = "A -> B : kf\nB -> A : kr", parametros = "kf = 2, kr = 0.5", iniciales = "A = 1", tFinal = "4")),
    ROBERTSON(R.string.cq_ej_robertson, EntradaCinetica(mecanismo = "A -> B : 0.04\n2 B -> B + C : 3e7\nB + C -> A + C : 1e4", parametros = "", iniciales = "A = 1", tFinal = "4e10", puntos = "161", logaritmico = true)),
    MICHAELIS(R.string.cq_ej_michaelis, EntradaCinetica(mecanismo = MM, parametros = "k1 = 10, km1 = 5, k2 = 2", iniciales = "E = 0.01, S = 10", tFinal = "800", intermedias = "E, C")),
    BRUSELADOR(R.string.cq_ej_bruselador, EntradaCinetica(mecanismo = "0 -> X : a\nX -> Y : b\n2 X + Y -> 3 X : 1\nX -> 0 : 1", parametros = "a = 1, b = 3", iniciales = "X = 1, Y = 1", tFinal = "40", puntos = "801")),
    AJUSTE(R.string.cq_ej_ajuste, EntradaCinetica(operacion = MetodoId.REAC_AJUSTE_K, parametros = "k1 = 0.5, k2 = 1")),
    POCAS(R.string.cq_ej_pocas, EntradaCinetica(operacion = MetodoId.REAC_CINETICA_ESTOCASTICA, mecanismo = "A + B -> C : k", parametros = "k = 0.01", iniciales = "A = 30, B = 20", tFinal = "20", puntos = "101")),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploCin.queMuestra: Int
    get() = when (this) {
        EjemploCin.CONSECUTIVAS -> R.string.cq_qm_consecutivas
        EjemploCin.PRIMER_ORDEN -> R.string.cq_qm_primer_orden
        EjemploCin.EQUILIBRIO -> R.string.cq_qm_equilibrio
        EjemploCin.ROBERTSON -> R.string.cq_qm_robertson
        EjemploCin.MICHAELIS -> R.string.cq_qm_michaelis
        EjemploCin.BRUSELADOR -> R.string.cq_qm_bruselador
        EjemploCin.AJUSTE -> R.string.cq_qm_ajuste
        EjemploCin.POCAS -> R.string.cq_qm_pocas
    }

class PresentacionCin(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaCin {
    data object Nada : SalidaCin
    data class ErrorEntrada(val campo: CampoCin, val motivo: Motivo) : SalidaCin
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionCin?, val entrada: EntradaCinetica? = null) : SalidaCin
}

data class EstadoCinetica(val entrada: EntradaCinetica = EntradaCinetica(), val salida: SalidaCin = SalidaCin.Nada, val enCurso: Boolean = false)

internal class PlanCin(
    val metodo: MetodoId,
    private val red: RedReacciones,
    private val x0: DoubleArray,
    private val logaritmico: Boolean,
    private val contexto: Contexto,
    private val correr: (ContextoCalculo) -> Resultado<ConSalidas>,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionCin? = when (v) {
        is SimulacionCinetica -> PresentacionCin(GraficosCinetica.concentraciones(v, logaritmico), GraficosCinetica.estacionario(v, logaritmico) ?: GraficosCinetica.concentraciones(v, logaritmico, logC = true))
        is AjusteCinetica -> {
            val fin = v.t.max()
            val fino = DoubleArray(201) { fin * it / 200 }
            val s = (Cinetica.simular(red, v.todos, x0, fin, contexto, tiempos = fino, ctx = ContextoLimitado(Limites.Predeterminados)) as? Resultado.Exito)?.valor
            val curvas = s?.let { sim -> v.observadas.map { n -> val j = sim.especies.indexOf(n); DoubleArray(fino.size) { sim.y[it][j] } } }
            PresentacionCin(curvas?.let { GraficosCinetica.ajuste(v, fino, it) }, null)
        }
        is ComparacionEstocastica -> PresentacionCin(GraficosCinetica.estocastico(v), GraficosCinetica.trayectorias(v, 0))
        else -> null
    }
}

internal object InterpreteCin {
    class Fallo(val campo: CampoCin, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCin, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoCin, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoCin, texto: String, rango: IntRange): Int {
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    /** «nombre = valor» separados por comas, punto y coma o líneas. */
    private fun asignaciones(campo: CampoCin, texto: String, contexto: Contexto): Map<String, Double> {
        val m = LinkedHashMap<String, Double>()
        for (parte in texto.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val i = parte.indexOf('=')
            if (i <= 0) throw FalloCampo(campo, Motivo.Texto("«$parte» debe ser «nombre = valor»"))
            val nombre = parte.substring(0, i).trim()
            m[nombre] = InterpreteRaices.escalar(parte.substring(i + 1).trim(), contexto) ?: throw FalloCampo(campo, Motivo.Texto("el valor de «$nombre» no es un número"))
        }
        return m
    }

    private fun nombres(texto: String) = texto.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }

    fun planear(e: EntradaCinetica, contexto: Contexto): Pair<PlanCin?, Fallo?> = try {
        val red = when (val r = Reacciones.leer(e.mecanismo)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> throw FalloCampo(CampoCin.MECANISMO, Motivo.Texto(r.error.mensaje))
        }
        val parametros = asignaciones(CampoCin.PARAMETROS, e.parametros, contexto)
        val ini = asignaciones(CampoCin.INICIALES, e.iniciales, contexto)
        ini.keys.firstOrNull { it !in red.especies }?.let { throw FalloCampo(CampoCin.INICIALES, Motivo.Texto("«$it» no es una especie del mecanismo (${red.especies.joinToString(", ")})")) }
        val x0 = DoubleArray(red.especies.size) { ini[red.especies[it]] ?: 0.0 }
        val plan = when (e.operacion) {
            MetodoId.REAC_AJUSTE_K -> {
                val ajustar = nombres(e.ajustar).ifEmpty { throw FalloCampo(CampoCin.AJUSTAR, Motivo.Falta) }
                ajustar.firstOrNull { it !in parametros }?.let { throw FalloCampo(CampoCin.AJUSTAR, Motivo.Texto("«$it» no tiene valor inicial en los parámetros")) }
                val obs = nombres(e.observadas).ifEmpty { throw FalloCampo(CampoCin.OBSERVADAS, Motivo.Falta) }
                obs.firstOrNull { it !in red.especies }?.let { throw FalloCampo(CampoCin.OBSERVADAS, Motivo.Texto("«$it» no es una especie del mecanismo")) }
                val filas = e.datos.lines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.mapIndexed { k, l ->
                    val partes = l.split(',', ';', '\t').map { it.trim() }.filter { it.isNotEmpty() }
                    if (partes.size != obs.size + 1) throw FalloCampo(CampoCin.DATOS, Motivo.Texto("la fila ${k + 1} debe tener ${obs.size + 1} números (t y ${obs.joinToString(", ")})"))
                    DoubleArray(partes.size) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(CampoCin.DATOS, Motivo.Texto("fila ${k + 1}: «${partes[it]}» no es un número")) }
                }
                if (filas.isEmpty()) throw FalloCampo(CampoCin.DATOS, Motivo.Falta)
                val t = DoubleArray(filas.size) { filas[it][0] }
                for (k in 1 until t.size) if (!(t[k] > t[k - 1])) throw FalloCampo(CampoCin.DATOS, Motivo.Texto("los tiempos deben ser crecientes"))
                val datos = Array(filas.size) { filas[it].copyOfRange(1, filas[it].size) }
                val nivel = numero(CampoCin.NIVEL, e.nivel, contexto).also { if (!(it >= 50 && it < 100)) throw FalloCampo(CampoCin.NIVEL, Motivo.Texto("entre 50 y 99,9 (%)")) } / 100
                PlanCin(e.operacion, red, x0, false, contexto) { ctx -> Cinetica.ajustar(red, parametros, ajustar, x0, t, obs, datos, contexto, e.metodo, nivel, ctx) }
            }
            MetodoId.REAC_CINETICA_ESTOCASTICA -> {
                val moleculas = LongArray(x0.size) { k -> x0[k].let { v -> if (v < 0 || v != Math.rint(v) || v > 1e7) throw FalloCampo(CampoCin.INICIALES, Motivo.Texto("en la estocástica son números enteros de moléculas (≤ 10⁷)")) else v.toLong() } }
                val t1 = numero(CampoCin.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCin.T_FINAL, Motivo.Texto("debe ser positivo")) }
                val n = entero(CampoCin.PUNTOS, e.puntos, 3..Cinetica.MAX_PUNTOS)
                val r = entero(CampoCin.REALIZACIONES, e.realizaciones, 1..5000)
                val semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoCin.SEMILLA, if (e.semilla.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
                PlanCin(e.operacion, red, x0, false, contexto) { ctx -> Cinetica.estocastico(red, parametros, moleculas, t1, r, semilla, n, contexto, ctx) }
            }
            else -> {
                val t1 = numero(CampoCin.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCin.T_FINAL, Motivo.Texto("debe ser positivo")) }
                val n = entero(CampoCin.PUNTOS, e.puntos, 3..Cinetica.MAX_PUNTOS)
                val inter = nombres(e.intermedias)
                inter.firstOrNull { it !in red.especies }?.let { throw FalloCampo(CampoCin.INTERMEDIAS, Motivo.Texto("«$it» no es una especie del mecanismo")) }
                PlanCin(e.operacion, red, x0, e.logaritmico, contexto) { ctx -> Cinetica.simular(red, parametros, x0, t1, contexto, e.metodo, 1e-10, n, e.logaritmico, inter, ctx = ctx) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Cinética química» (fase 26O). */
class CineticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCinetica())
    val estado: StateFlow<EstadoCinetica> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCinetica) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCin) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "cin"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val (plan, fallo) = InterpreteCin.planear(entrada, contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCin.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCin.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionCin?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = entrada.operacion != MetodoId.REAC_CINETICA,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaCin.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
