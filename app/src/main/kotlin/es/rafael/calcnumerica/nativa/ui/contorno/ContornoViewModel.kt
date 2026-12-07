package es.rafael.calcnumerica.nativa.ui.contorno

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bvp.Condicion
import es.rafael.calcnumerica.core.bvp.DiferenciasFinitas
import es.rafael.calcnumerica.core.bvp.Disparo
import es.rafael.calcnumerica.core.bvp.EcuacionLineal
import es.rafael.calcnumerica.core.bvp.ProblemaContorno
import es.rafael.calcnumerica.core.bvp.SolucionContorno
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.plot.GraficosContorno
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

/** Los dos métodos (SPEC §14). */
internal val METODOS_CONTORNO: List<MetodoId> = listOf(MetodoId.BVP_DIFERENCIAS, MetodoId.BVP_DISPARO)

/** El tipo de condición de un extremo. */
enum class TipoCondicion { DIRICHLET, NEUMANN, ROBIN }

/** Los textos de la condición de un extremo: [valor] para Dirichlet y Neumann; [cy], [cd] y [gamma] para Robin. */
data class EntradaCondicion(val tipo: TipoCondicion = TipoCondicion.DIRICHLET, val valor: String = "", val cy: String = "1", val cd: String = "1", val gamma: String = "")

/** Los ejemplos del plan (rellenan las dos formas de la ecuación: g para el disparo y p, q, r para las diferencias). */
enum class EjemploContorno(
    @StringRes val nombre: Int, val g: String, val p: String, val q: String, val r: String, val a: String, val b: String,
    val izquierda: EntradaCondicion, val derecha: EntradaCondicion, val evaluar: String, val estimacion: String = "", val metodo: MetodoId? = null,
) {
    // auditoría 2026-11-29, CAMBIO-03 (DUDA-04): con disparo da 0,7071067812 a 1e-8; el de diferencias enseña el error de malla
    SENO(R.string.ct_ej_seno, "-y", "0", "-1", "0", "0", "pi/2", EntradaCondicion(valor = "0"), EntradaCondicion(valor = "1"), "pi/4", metodo = MetodoId.BVP_DISPARO),
    SENO_DIFERENCIAS(R.string.ct_ej_seno_diferencias, "-y", "0", "-1", "0", "0", "pi/2", EntradaCondicion(valor = "0"), EntradaCondicion(valor = "1"), "pi/4", metodo = MetodoId.BVP_DIFERENCIAS),
    PARABOLA(R.string.ct_ej_parabola, "2", "0", "0", "2", "0", "1", EntradaCondicion(TipoCondicion.NEUMANN, valor = "0"), EntradaCondicion(valor = "1"), "0.5"),
    ROBIN(R.string.ct_ej_robin, "0", "0", "0", "0", "0", "1", EntradaCondicion(valor = "0"), EntradaCondicion(TipoCondicion.ROBIN, cy = "1", cd = "1", gamma = "2"), "0.5"),
    INCOMPATIBLE(R.string.ct_ej_incompatible, "1", "0", "0", "1", "0", "1", EntradaCondicion(TipoCondicion.NEUMANN, valor = "0"), EntradaCondicion(TipoCondicion.NEUMANN, valor = "0"), ""),
    SIN_UNICIDAD(R.string.ct_ej_sin_unicidad, "0", "0", "0", "0", "0", "1", EntradaCondicion(TipoCondicion.NEUMANN, valor = "0"), EntradaCondicion(TipoCondicion.NEUMANN, valor = "0"), ""),
    NO_LINEAL(R.string.ct_ej_no_lineal, "1.5*y^2", "0", "0", "0", "0", "1", EntradaCondicion(valor = "4"), EntradaCondicion(valor = "1"), "0.5", estimacion = "-9", metodo = MetodoId.BVP_DISPARO),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploContorno.queMuestra: Int
    get() = when (this) {
    EjemploContorno.SENO -> R.string.ct_qm_seno
    EjemploContorno.SENO_DIFERENCIAS -> R.string.ct_qm_seno_diferencias
    EjemploContorno.PARABOLA -> R.string.ct_qm_parabola
    EjemploContorno.ROBIN -> R.string.ct_qm_robin
    EjemploContorno.INCOMPATIBLE -> R.string.ct_qm_incompatible
    EjemploContorno.SIN_UNICIDAD -> R.string.ct_qm_sin_unicidad
    EjemploContorno.NO_LINEAL -> R.string.ct_qm_no_lineal
    }


/** Los textos del formulario. Los parámetros (intervalo, N, tolerancia) son PROPIOS de esta página, no se comparten con las EDO de valor inicial. */
data class EntradaContorno(
    val metodo: MetodoId = MetodoId.BVP_DIFERENCIAS,
    val g: String = "",
    val p: String = "0",
    val q: String = "0",
    val r: String = "",
    val a: String = "0",
    val b: String = "1",
    val izquierda: EntradaCondicion = EntradaCondicion(),
    val derecha: EntradaCondicion = EntradaCondicion(),
    val n: String = "100",
    val rtol: String = "1e-10",
    val estimacion: String = "",
    val evaluar: String = "",
)

enum class CampoContorno(@StringRes val nombre: Int) {
    G(R.string.ct_campo_g), P(R.string.ct_campo_p), Q(R.string.ct_campo_q), R_(R.string.ct_campo_r), A(R.string.ct_campo_a), B(R.string.ct_campo_b),
    IZQUIERDA(R.string.ct_campo_izquierda), DERECHA(R.string.ct_campo_derecha), N(R.string.ct_campo_n), RTOL(R.string.ct_campo_rtol),
    ESTIMACION(R.string.ct_campo_estimacion), EVALUAR(R.string.ct_campo_evaluar),
}

class PresentacionContorno(val escena: PlotScene?, val tabla: Valor.Tabla)

sealed interface SalidaContorno {
    data object Nada : SalidaContorno
    data class ErrorEntrada(val campo: CampoContorno, val motivo: Motivo) : SalidaContorno
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionContorno?, val entrada: EntradaContorno? = null) : SalidaContorno
}

data class EstadoContorno(val entrada: EntradaContorno = EntradaContorno(), val salida: SalidaContorno = SalidaContorno.Nada, val enCurso: Boolean = false)

internal class PlanContorno(
    val metodo: MetodoId, val problema: ProblemaContorno, val n: Int, val puntos: DoubleArray,
    val sistema: SistemaEdo? = null, val ecuacion: EcuacionLineal? = null, val rtol: Double = 1e-10, val estimacion: Double? = null,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<SolucionContorno> = when (metodo) {
        MetodoId.BVP_DISPARO -> Disparo.resolver(checkNotNull(sistema), problema, n, puntos, estimacion, rtol, ctx = ctx)
        else -> DiferenciasFinitas.resolver(checkNotNull(ecuacion), problema, n, puntos, ctx = ctx)
    }

    fun presentar(s: SolucionContorno) = PresentacionContorno(GraficosContorno.solucion(s), s.tabla())
}

internal object InterpreteContorno {
    class Fallo(val campo: CampoContorno, val motivo: Motivo)

    private class FalloCampo(val campo: CampoContorno, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(e: EntradaContorno, contexto: Contexto): Pair<PlanContorno?, Fallo?> {
        try {
            fun numero(campo: CampoContorno, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun funcion(campo: CampoContorno, texto: String): (Double) -> Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val f = when (val c = CompiladorReal.compilar(texto, listOf("t"), contexto)) {
                    is Analizado.Ok -> c.valor
                    is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
                }
                return { t -> f.evaluar(t) }
            }
            fun condicion(campo: CampoContorno, c: EntradaCondicion): Condicion = when (c.tipo) {
                TipoCondicion.DIRICHLET -> Condicion.dirichlet(numero(campo, c.valor))
                TipoCondicion.NEUMANN -> Condicion.neumann(numero(campo, c.valor))
                TipoCondicion.ROBIN -> {
                    val cy = numero(campo, c.cy)
                    val cd = numero(campo, c.cd)
                    if (cy == 0.0 && cd == 0.0) throw FalloCampo(campo, Motivo.Texto("cy y cd no pueden ser los dos 0"))
                    Condicion.robin(cy, cd, numero(campo, c.gamma))
                }
            }
            val a = numero(CampoContorno.A, e.a)
            val b = numero(CampoContorno.B, e.b)
            if (!(b > a)) throw FalloCampo(CampoContorno.B, Motivo.Texto("debe ser mayor que a"))
            val problema = ProblemaContorno(a, b, condicion(CampoContorno.IZQUIERDA, e.izquierda), condicion(CampoContorno.DERECHA, e.derecha))
            if (e.n.isBlank()) throw FalloCampo(CampoContorno.N, Motivo.Falta)
            val n = e.n.trim().toIntOrNull() ?: throw FalloCampo(CampoContorno.N, Motivo.NoEsEntero)
            val maxN = if (e.metodo == MetodoId.BVP_DISPARO) 20_000 else DiferenciasFinitas.MAX_SUBINTERVALOS
            if (n !in 2..maxN) throw FalloCampo(CampoContorno.N, Motivo.Texto("debe estar entre 2 y $maxN"))
            val textos = e.evaluar.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val puntos = DoubleArray(textos.size) { k ->
                val v = InterpreteRaices.escalar(textos[k], contexto) ?: throw FalloCampo(CampoContorno.EVALUAR, Motivo.Texto("«${textos[k]}» no es un número"))
                if (v < a || v > b) throw FalloCampo(CampoContorno.EVALUAR, Motivo.Texto("t = ${textos[k]} está fuera de [a, b]"))
                v
            }
            if (e.metodo == MetodoId.BVP_DISPARO) {
                if (e.g.isBlank()) throw FalloCampo(CampoContorno.G, Motivo.Falta)
                val sistema = when (val s = ParserSistema.analizar("y'' = ${e.g}", contexto)) {
                    is Analizado.Ok -> s.valor
                    is Analizado.Error -> throw FalloCampo(CampoContorno.G, Motivo.Texto(((s.error as? ErrorNumerico.ParametroInvalido)?.motivo ?: s.error.mensaje).removePrefix("línea 1: ")))
                }
                val rtol = numero(CampoContorno.RTOL, e.rtol)
                if (!(rtol >= 1e-14 && rtol < 1)) throw FalloCampo(CampoContorno.RTOL, Motivo.Texto("debe estar entre 1e-14 y 1"))
                val estimacion = if (e.estimacion.isBlank()) null else numero(CampoContorno.ESTIMACION, e.estimacion)
                return PlanContorno(e.metodo, problema, n, puntos, sistema = sistema, rtol = rtol, estimacion = estimacion) to null
            }
            val ec = EcuacionLineal(funcion(CampoContorno.P, e.p), funcion(CampoContorno.Q, e.q), funcion(CampoContorno.R_, e.r))
            return PlanContorno(e.metodo, problema, n, puntos, ecuacion = ec) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }
}

/** Página de problemas de contorno (SPEC §14): valida, resuelve en segundo plano (cancelable) y prepara la tabla y la gráfica. */
class ContornoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoContorno())
    val estado: StateFlow<EstadoContorno> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaContorno) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.CONTORNO)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    fun ejemplo(ej: EjemploContorno) {
        val e = _estado.value.entrada
        cambiar(e.copy(
            g = ej.g, p = ej.p, q = ej.q, r = ej.r, a = ej.a, b = ej.b, izquierda = ej.izquierda, derecha = ej.derecha, evaluar = ej.evaluar,
            estimacion = ej.estimacion, metodo = ej.metodo ?: e.metodo,
        ))
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("contorno")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteContorno.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaContorno.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaContorno.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionContorno?>(null)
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
                it.copy(salida = SalidaContorno.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada = entradaCalculo), enCurso = false)
            }
        }
    }
}
