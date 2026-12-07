package es.rafael.calcnumerica.nativa.ui.edp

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
import es.rafael.calcnumerica.core.pde.Calor
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.core.pde.Frontera
import es.rafael.calcnumerica.core.pde.Onda
import es.rafael.calcnumerica.core.pde.Poisson
import es.rafael.calcnumerica.core.pde.ProblemaCalor
import es.rafael.calcnumerica.core.pde.ProblemaOnda
import es.rafael.calcnumerica.core.pde.ProblemaPoisson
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

/** Los tres problemas del módulo EDP (fase 17G). */
enum class TipoEdp { CALOR, ONDA, POISSON }

/** Robin (fase 18C): c_u·u + c_d·∂u/∂x = g (∂u/∂y abajo y arriba). */
enum class TipoFrontera { DIRICHLET, NEUMANN, ROBIN }

enum class CampoEdp(@StringRes val nombre: Int) {
    COEFICIENTE(R.string.pd_campo_coeficiente), A(R.string.pd_campo_a), B(R.string.pd_campo_b), C(R.string.pd_campo_c), D(R.string.pd_campo_d),
    T(R.string.pd_campo_t), INICIAL(R.string.pd_campo_inicial), VELOCIDAD(R.string.pd_campo_velocidad), FUENTE(R.string.pd_campo_fuente),
    F_POISSON(R.string.pd_campo_f_poisson), VALOR_IZQ(R.string.pd_campo_izq), VALOR_DER(R.string.pd_campo_der), VALOR_ABAJO(R.string.pd_campo_abajo),
    VALOR_ARRIBA(R.string.pd_campo_arriba), NX(R.string.pd_campo_nx), NY(R.string.pd_campo_ny), NT(R.string.pd_campo_nt),
    CU_IZQ(R.string.pd_campo_cu_izq), CD_IZQ(R.string.pd_campo_cd_izq), CU_DER(R.string.pd_campo_cu_der), CD_DER(R.string.pd_campo_cd_der),
    CU_ABAJO(R.string.pd_campo_cu_abajo), CD_ABAJO(R.string.pd_campo_cd_abajo), CU_ARRIBA(R.string.pd_campo_cu_arriba), CD_ARRIBA(R.string.pd_campo_cd_arriba),
}

data class EntradaEdp(
    val tipo: TipoEdp = TipoEdp.CALOR,
    val esquema: EsquemaCalor = EsquemaCalor.CRANK_NICOLSON,
    /** α (calor) o c (onda). */
    val coeficiente: String = "1",
    val a: String = "0",
    val b: String = "1",
    /** El intervalo en y de Poisson. */
    val c: String = "0",
    val d: String = "1",
    val t: String = "0.1",
    val inicial: String = "sin(pi*x)",
    val velocidad: String = "0",
    /** f(x, t) del calor (vacía: sin fuente). */
    val fuente: String = "",
    /** f(x, y) de Poisson (0: Laplace). */
    val fPoisson: String = "0",
    val tipoIzq: TipoFrontera = TipoFrontera.DIRICHLET,
    val valorIzq: String = "0",
    val tipoDer: TipoFrontera = TipoFrontera.DIRICHLET,
    val valorDer: String = "0",
    val tipoAbajo: TipoFrontera = TipoFrontera.DIRICHLET,
    val valorAbajo: String = "0",
    val tipoArriba: TipoFrontera = TipoFrontera.DIRICHLET,
    val valorArriba: String = "sin(pi*x)",
    /**
     * Coeficientes de Robin de cada lado (solo se leen con Robin). Por omisión, los que disipan con la derivada respecto al eje: c_u/c_d < 0 en el
     * extremo inicial (izquierda, abajo) y > 0 en el final (derecha, arriba).
     */
    val cuIzq: String = "1",
    val cdIzq: String = "-1",
    val cuDer: String = "1",
    val cdDer: String = "1",
    val cuAbajo: String = "1",
    val cdAbajo: String = "-1",
    val cuArriba: String = "1",
    val cdArriba: String = "1",
    val nx: String = "40",
    val ny: String = "32",
    val nt: String = "40",
)

sealed interface SalidaEdp {
    data object Nada : SalidaEdp
    data class ErrorEntrada(val campo: CampoEdp, val motivo: Motivo) : SalidaEdp
    data class Terminada(val tipo: TipoEdp, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaEdp? = null) : SalidaEdp
}

data class EstadoEdp(val entrada: EntradaEdp = EntradaEdp(), val salida: SalidaEdp = SalidaEdp.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído. */
class PlanEdp(val tipo: TipoEdp, private val calcular: (ContextoCalculo) -> Resultado<ConSalidas>, val trabajo: Long) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calcular(ctx)
}

/** Lee el formulario de EDP. */
object InterpreteEdp {
    class Fallo(val campo: CampoEdp, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEdp, val motivo: Motivo) : Exception()

    fun planear(e: EntradaEdp, contexto: Contexto): Pair<PlanEdp?, Fallo?> {
        try {
            fun numero(campo: CampoEdp, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoEdp, texto: String, min: Int, max: Int): Int {
                val v = numero(campo, texto)
                if (v != kotlin.math.floor(v)) throw FalloCampo(campo, Motivo.NoEsEntero)
                if (v < min || v > max) throw FalloCampo(campo, Motivo.Texto("debe estar entre $min y $max"))
                return v.toInt()
            }
            fun funcion1(campo: CampoEdp, texto: String, variable: String): (Double) -> Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val f = when (val r = CompiladorReal.compilar(texto, listOf(variable), contexto)) {
                    is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
                    is Analizado.Ok -> r.valor
                }
                return { v -> f.evaluar(doubleArrayOf(v)) }
            }
            fun funcion2(campo: CampoEdp, texto: String, v1: String, v2: String): (Double, Double) -> Double {
                val f = when (val r = CompiladorReal.compilar(texto, listOf(v1, v2), contexto)) {
                    is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
                    is Analizado.Ok -> r.valor
                }
                return { p, q -> f.evaluar(doubleArrayOf(p, q)) }
            }
            /** Una condición; [cu] y [cd] son los coeficientes de Robin (campo y texto), que solo se leen con Robin. */
            fun frontera(tipo: TipoFrontera, campo: CampoEdp, texto: String, variable: String, cu: Pair<CampoEdp, String>, cd: Pair<CampoEdp, String>): Frontera {
                val f = funcion1(campo, texto, variable)
                return when (tipo) {
                    TipoFrontera.DIRICHLET -> Frontera.Dirichlet(f)
                    TipoFrontera.NEUMANN -> Frontera.Neumann(f)
                    TipoFrontera.ROBIN -> {
                        val vu = numero(cu.first, cu.second)
                        val vd = numero(cd.first, cd.second)
                        if (vu == 0.0 && vd == 0.0) throw FalloCampo(cd.first, Motivo.Texto("c_u y c_d no pueden ser los dos 0"))
                        Frontera.Robin(vu, vd, f)
                    }
                }
            }
            fun izquierda(variable: String) = frontera(e.tipoIzq, CampoEdp.VALOR_IZQ, e.valorIzq, variable, CampoEdp.CU_IZQ to e.cuIzq, CampoEdp.CD_IZQ to e.cdIzq)
            fun derecha(variable: String) = frontera(e.tipoDer, CampoEdp.VALOR_DER, e.valorDer, variable, CampoEdp.CU_DER to e.cuDer, CampoEdp.CD_DER to e.cdDer)
            val a = numero(CampoEdp.A, e.a)
            val b = numero(CampoEdp.B, e.b)
            if (!(a < b)) throw FalloCampo(CampoEdp.B, Motivo.Texto("debe ser mayor que a"))
            val nx = entero(CampoEdp.NX, e.nx, 2, 100_000)
            if (e.tipo == TipoEdp.POISSON) {
                val c = numero(CampoEdp.C, e.c)
                val d = numero(CampoEdp.D, e.d)
                if (!(c < d)) throw FalloCampo(CampoEdp.D, Motivo.Texto("debe ser mayor que c"))
                val ny = entero(CampoEdp.NY, e.ny, 2, 100_000)
                if ((nx + 1L) * (ny + 1) > Poisson.MAX_NODOS) throw FalloCampo(CampoEdp.NY, Motivo.Texto("como mucho ${Poisson.MAX_NODOS} nodos en total"))
                if (e.fPoisson.isBlank()) throw FalloCampo(CampoEdp.F_POISSON, Motivo.Falta)
                val p = ProblemaPoisson(
                    a, b, c, d, funcion2(CampoEdp.F_POISSON, e.fPoisson, "x", "y"),
                    izquierda("y"), derecha("y"),
                    frontera(e.tipoAbajo, CampoEdp.VALOR_ABAJO, e.valorAbajo, "x", CampoEdp.CU_ABAJO to e.cuAbajo, CampoEdp.CD_ABAJO to e.cdAbajo),
                    frontera(e.tipoArriba, CampoEdp.VALOR_ARRIBA, e.valorArriba, "x", CampoEdp.CU_ARRIBA to e.cuArriba, CampoEdp.CD_ARRIBA to e.cdArriba),
                )
                return PlanEdp(TipoEdp.POISSON, { ctx -> Poisson.resolver(p, nx, ny, ctx) }, (nx + 1L) * (ny + 1)) to null
            }
            val coef = numero(CampoEdp.COEFICIENTE, e.coeficiente)
            if (!(coef > 0)) throw FalloCampo(CampoEdp.COEFICIENTE, Motivo.Texto("debe ser positivo"))
            val t = numero(CampoEdp.T, e.t)
            if (!(t > 0)) throw FalloCampo(CampoEdp.T, Motivo.Texto("debe ser positivo"))
            val nt = entero(CampoEdp.NT, e.nt, 1, 10_000_000)
            if ((nx + 1L) * nt > Calor.MAX_TRABAJO) throw FalloCampo(CampoEdp.NT, Motivo.Texto("(intervalos + 1) × pasos no puede pasar de ${Calor.MAX_TRABAJO}"))
            val inicial = funcion1(CampoEdp.INICIAL, e.inicial, "x")
            val izq = izquierda("t")
            val der = derecha("t")
            return when (e.tipo) {
                TipoEdp.CALOR -> {
                    val fuente = if (e.fuente.isBlank()) null else funcion2(CampoEdp.FUENTE, e.fuente, "x", "t")
                    val p = ProblemaCalor(coef, a, b, t, inicial, izq, der, fuente)
                    PlanEdp(TipoEdp.CALOR, { ctx -> Calor.resolver(p, nx, nt, e.esquema, ctx) }, (nx + 1L) * nt) to null
                }
                else -> {
                    val p = ProblemaOnda(coef, a, b, t, inicial, funcion1(CampoEdp.VELOCIDAD, e.velocidad, "x"), izq, der)
                    PlanEdp(TipoEdp.ONDA, { ctx -> Onda.resolver(p, nx, nt, ctx) }, (nx + 1L) * nt) to null
                }
            }
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }
}

/** Módulo Ecuaciones en derivadas parciales (fase 17G). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploEdpNombrado(@StringRes val nombre: Int, val operacion: TipoEdp, val ajuste: (EntradaEdp) -> EntradaEdp = { it }) {
    CALOR(R.string.pd_ej_calor, TipoEdp.CALOR),
    ONDA(R.string.pd_ej_onda, TipoEdp.ONDA),
    LAPLACE(R.string.pd_ej_laplace, TipoEdp.POISSON),
    ESCALON(R.string.pd_ej_escalon, TipoEdp.CALOR, { it.copy(inicial = "if(x < 0.5, 1, 0)") }),
    PULSO(R.string.pd_ej_pulso, TipoEdp.ONDA, { it.copy(inicial = "exp(-100*(x-0.5)^2)") }),
    FUENTE(R.string.pd_ej_fuente, TipoEdp.POISSON, { it.copy(fPoisson = "1", valorArriba = "0") }),
}

/** Qué muestra cada ejemplo. */
val EjemploEdpNombrado.queMuestra: Int
    get() = when (this) {
    EjemploEdpNombrado.CALOR -> R.string.pd_qm_calor
    EjemploEdpNombrado.ONDA -> R.string.pd_qm_onda
    EjemploEdpNombrado.LAPLACE -> R.string.pd_qm_laplace
    EjemploEdpNombrado.ESCALON -> R.string.pd_qm_escalon
    EjemploEdpNombrado.PULSO -> R.string.pd_qm_pulso
    EjemploEdpNombrado.FUENTE -> R.string.pd_qm_fuente
    }

class EdpViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEdp())
    val estado: StateFlow<EstadoEdp> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEdp) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() {
        val e = _estado.value.entrada
        val d = TipoFrontera.DIRICHLET
        cambiar(
            when (e.tipo) {
                TipoEdp.CALOR -> e.copy(
                    esquema = EsquemaCalor.CRANK_NICOLSON, coeficiente = "1", a = "0", b = "1", t = "0.1", inicial = "sin(pi*x)", fuente = "",
                    tipoIzq = d, valorIzq = "0", tipoDer = d, valorDer = "0", nx = "40", nt = "40",
                )
                TipoEdp.ONDA -> e.copy(
                    coeficiente = "1", a = "0", b = "1", t = "2", inicial = "sin(pi*x)", velocidad = "0", tipoIzq = d, valorIzq = "0", tipoDer = d, valorDer = "0",
                    nx = "50", nt = "125",
                )
                TipoEdp.POISSON -> e.copy(
                    a = "0", b = "1", c = "0", d = "1", fPoisson = "0", tipoIzq = d, valorIzq = "0", tipoDer = d, valorDer = "0", tipoAbajo = d, valorAbajo = "0",
                    tipoArriba = d, valorArriba = "sin(pi*x)", nx = "32", ny = "32",
                )
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploEdpNombrado) {
        cambiar(_estado.value.entrada.copy(tipo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("u")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEdp.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaEdp.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEdp.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = plan.trabajo > 5_000_000L)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaEdp.Terminada(plan.tipo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, entrada), enCurso = false) }
        }
    }
}
