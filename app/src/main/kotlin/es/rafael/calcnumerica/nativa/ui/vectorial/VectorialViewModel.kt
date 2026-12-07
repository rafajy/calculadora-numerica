package es.rafael.calcnumerica.nativa.ui.vectorial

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
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.multi.CalculoVectorial
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.multi.Limite
import es.rafael.calcnumerica.core.plot.GraficosVectorial
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Vista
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

/** Las operaciones del módulo «Cálculo vectorial» (fase 25B) y su método. */
enum class OperacionVectorial(@StringRes val nombre: Int, val metodo: MetodoId) {
    OPERADORES(R.string.cv_op_operadores, MetodoId.CALC_VECTORIAL_OPERADORES),
    LONGITUD(R.string.cv_op_longitud, MetodoId.CALC_VECTORIAL_LINEA),
    LINEA_ESCALAR(R.string.cv_op_linea_escalar, MetodoId.CALC_VECTORIAL_LINEA),
    TRABAJO(R.string.cv_op_trabajo, MetodoId.CALC_VECTORIAL_LINEA),
    AREA(R.string.cv_op_area, MetodoId.CALC_VECTORIAL_SUPERFICIE),
    FLUJO(R.string.cv_op_flujo, MetodoId.CALC_VECTORIAL_SUPERFICIE),
    GREEN(R.string.cv_op_green, MetodoId.CALC_VECTORIAL_TEOREMA),
    STOKES(R.string.cv_op_stokes, MetodoId.CALC_VECTORIAL_TEOREMA),
    GAUSS(R.string.cv_op_gauss, MetodoId.CALC_VECTORIAL_TEOREMA),
    CONSERVATIVO(R.string.cv_op_conservativo, MetodoId.CALC_VECTORIAL_CONSERVATIVO);

    val usaFuncion get() = this == OPERADORES || this == LINEA_ESCALAR
    val usaCampo get() = this != LONGITUD && this != LINEA_ESCALAR && this != AREA
    val usaPunto get() = this == OPERADORES
    val usaCurva get() = this == LONGITUD || this == LINEA_ESCALAR || this == TRABAJO || this == GREEN || this == STOKES
    val usaSuperficie get() = this == AREA || this == FLUJO || this == STOKES || this == GAUSS
    val usaRegion get() = this == GREEN || this == GAUSS
    val usaCaja get() = this == CONSERVATIVO

    /** La dimensión de la región de Green (2) o de Gauss (3). */
    val dimensionRegion get() = if (this == GREEN) 2 else 3
}

/**
 * El formulario de «Cálculo vectorial»: las componentes de un campo, una curva o una superficie se separan con «;». Variables: x, y (, z) en f y
 * en F; t en la curva; u y v en la superficie; los límites de la región, como en «Integrales múltiples» (de la exterior a la interior).
 */
data class EntradaVectorial(
    val operacion: OperacionVectorial = OperacionVectorial.TRABAJO,
    val funcion: String = "x^2*y",
    val campo: String = "-y; x",
    val punto: String = "1; 2",
    val curva: String = "cos(t); sin(t)",
    val tA: String = "0",
    val tB: String = "2*pi",
    val superficie: String = "sin(u)*cos(v); sin(u)*sin(v); cos(u)",
    val uA: String = "0",
    val uB: String = "pi",
    val vA: String = "0",
    val vB: String = "2*pi",
    val coordenadas: Coordenadas = Coordenadas.POLARES,
    val limites: List<Pair<String, String>> = listOf("0" to "2*pi", "0" to "1", "" to ""),
    val cajaMin: String = "-1; -1",
    val cajaMax: String = "1; 1",
)

enum class CampoVect(@StringRes val nombre: Int) {
    FUNCION(R.string.cv_funcion), CAMPO(R.string.cv_campo), PUNTO(R.string.cv_punto), CURVA(R.string.cv_curva), T_A(R.string.cv_t_a), T_B(R.string.cv_t_b),
    SUPERFICIE(R.string.cv_superficie), U_A(R.string.cv_u_a), U_B(R.string.cv_u_b), V_A(R.string.cv_v_a), V_B(R.string.cv_v_b),
    LIM1_A(R.string.cv_limite), LIM1_B(R.string.cv_limite), LIM2_A(R.string.cv_limite), LIM2_B(R.string.cv_limite), LIM3_A(R.string.cv_limite), LIM3_B(R.string.cv_limite),
    CAJA_MIN(R.string.cv_caja_min), CAJA_MAX(R.string.cv_caja_max),
}

/** Los ejemplos: los de la validación del plan y uno de cada teorema. */
enum class EjemploVectorial(@StringRes val nombre: Int, val entrada: EntradaVectorial) {
    LONGITUD(R.string.cv_ej_longitud, EntradaVectorial(operacion = OperacionVectorial.LONGITUD)),
    TRABAJO(R.string.cv_ej_trabajo, EntradaVectorial()),
    GREEN(R.string.cv_ej_green, EntradaVectorial(operacion = OperacionVectorial.GREEN)),
    AREA_ESFERA(R.string.cv_ej_area, EntradaVectorial(operacion = OperacionVectorial.AREA)),
    GAUSS(R.string.cv_ej_gauss, EntradaVectorial(operacion = OperacionVectorial.GAUSS, campo = "x; y; z", coordenadas = Coordenadas.ESFERICAS, limites = listOf("0" to "2*pi", "0" to "pi", "0" to "1"))),
    STOKES(R.string.cv_ej_stokes, EntradaVectorial(operacion = OperacionVectorial.STOKES, campo = "-y; x; 0", uB = "pi/2", curva = "cos(t); sin(t); 0")),
    CONSERVATIVO(R.string.cv_ej_conservativo, EntradaVectorial(operacion = OperacionVectorial.CONSERVATIVO, campo = "2*x*y; x^2; 1", cajaMin = "-1; -1; -1", cajaMax = "1; 1; 1")),
    OPERADORES(R.string.cv_ej_operadores, EntradaVectorial(operacion = OperacionVectorial.OPERADORES, funcion = "x^2*y + z", campo = "x*y; y*z; z*x", punto = "1; 2; 3")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploVectorial.queMuestra: Int
    get() = when (this) {
    EjemploVectorial.LONGITUD -> R.string.cv_qm_longitud
    EjemploVectorial.TRABAJO -> R.string.cv_qm_trabajo
    EjemploVectorial.GREEN -> R.string.cv_qm_green
    EjemploVectorial.AREA_ESFERA -> R.string.cv_qm_area_esfera
    EjemploVectorial.GAUSS -> R.string.cv_qm_gauss
    EjemploVectorial.STOKES -> R.string.cv_qm_stokes
    EjemploVectorial.CONSERVATIVO -> R.string.cv_qm_conservativo
    EjemploVectorial.OPERADORES -> R.string.cv_qm_operadores
    }


/** Los métodos del menú del módulo (cada uno una vez). */
val OPERACIONES_VECTORIAL: List<MetodoId> = OperacionVectorial.entries.map { it.metodo }.distinct()

sealed interface SalidaVectorial {
    data object Nada : SalidaVectorial
    data class ErrorEntrada(val campo: CampoVect, val motivo: Motivo) : SalidaVectorial
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val dibujo: PlotScene?, val entrada: EntradaVectorial? = null) : SalidaVectorial
}

data class EstadoVectorial(val entrada: EntradaVectorial = EntradaVectorial(), val salida: SalidaVectorial = SalidaVectorial.Nada, val enCurso: Boolean = false)

internal class PlanVectorial(val metodo: MetodoId, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>, private val dibujo: () -> PlotScene?) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calculo(ctx)
    fun dibujar(): PlotScene? = dibujo()
}

internal object InterpreteVectorial {
    class Fallo(val campo: CampoVect, val motivo: Motivo)

    private class FalloCampo(val campo: CampoVect, val motivo: Motivo) : ExcepcionLigera(null)

    private val XYZ = listOf("x", "y", "z")

    private fun partes(texto: String): List<String> = texto.split(';').map { it.trim() }

    /** Componentes separadas por «;» compiladas en [vars]; [cuantas] componentes si se exige un número. */
    private fun componentes(campo: CampoVect, texto: String, vars: List<String>, contexto: Contexto, cuantas: Set<Int>): List<es.rafael.calcnumerica.core.expr.FuncionReal> {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val ps = partes(texto)
        if (ps.size !in cuantas) throw FalloCampo(campo, Motivo.Texto("hacen falta ${cuantas.joinToString(" o ")} componentes separadas por «;» (hay ${ps.size})"))
        return ps.map { p ->
            if (p.isEmpty()) throw FalloCampo(campo, Motivo.Texto("una componente está vacía"))
            when (val r = CompiladorReal.compilar(p, vars, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
            }
        }
    }

    private fun numero(campo: CampoVect, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun numeros(campo: CampoVect, texto: String, contexto: Contexto): DoubleArray {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return partes(texto).map { numero(campo, it, contexto) }.toDoubleArray()
    }

    private fun campoDe(texto: String, dim: Set<Int>, contexto: Contexto): CampoVectorial {
        val n = partes(texto).size
        val fs = componentes(CampoVect.CAMPO, texto, XYZ.take(if (n in dim) n else dim.max()), contexto, dim)
        return CampoVectorial { x -> DoubleArray(fs.size) { fs[it].evaluar(x) } }
    }

    private fun funcionDe(texto: String, n: Int, contexto: Contexto): FuncionMultivariable {
        val f = componentes(CampoVect.FUNCION, texto, XYZ.take(n), contexto, setOf(1))[0]
        return FuncionMultivariable { x -> f.evaluar(x) }
    }

    private fun curvaDe(e: EntradaVectorial, dim: Set<Int>, contexto: Contexto): (Double) -> DoubleArray {
        val fs = componentes(CampoVect.CURVA, e.curva, listOf("t"), contexto, dim)
        return { t -> val a = doubleArrayOf(t); DoubleArray(fs.size) { fs[it].evaluar(a) } }
    }

    private fun superficieDe(e: EntradaVectorial, contexto: Contexto): (Double, Double) -> DoubleArray {
        val fs = componentes(CampoVect.SUPERFICIE, e.superficie, listOf("u", "v"), contexto, setOf(3))
        return { u, v -> val a = doubleArrayOf(u, v); DoubleArray(3) { fs[it].evaluar(a) } }
    }

    private fun regionDe(e: EntradaVectorial, d: Int, contexto: Contexto): List<Limite> {
        val vars = e.coordenadas.variables(d)
        val campos = listOf(CampoVect.LIM1_A to CampoVect.LIM1_B, CampoVect.LIM2_A to CampoVect.LIM2_B, CampoVect.LIM3_A to CampoVect.LIM3_B)
        return (0 until d).map { j ->
            fun limite(texto: String, campo: CampoVect): FuncionMultivariable {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val h = when (val r = CompiladorReal.compilar(texto, vars.take(j), contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
                }
                return FuncionMultivariable { v -> h.evaluar(v) }
            }
            Limite(limite(e.limites[j].first, campos[j].first), limite(e.limites[j].second, campos[j].second))
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <V : ConSalidas> r(x: Resultado<V>): Resultado<ConSalidas> = x as Resultado<ConSalidas>

    fun planear(e: EntradaVectorial, contexto: Contexto): Pair<PlanVectorial?, Fallo?> = try {
        val op = e.operacion
        val m = op.metodo
        val plan: PlanVectorial = when (op) {
            OperacionVectorial.OPERADORES -> {
                val p = numeros(CampoVect.PUNTO, e.punto, contexto)
                if (p.size !in 2..3) throw FalloCampo(CampoVect.PUNTO, Motivo.Texto("un punto de 2 o 3 coordenadas separadas por «;»"))
                val f = if (e.funcion.isBlank()) null else funcionDe(e.funcion, p.size, contexto)
                val F = if (e.campo.isBlank()) null else campoDe(e.campo, setOf(p.size), contexto)
                if (f == null && F == null) throw FalloCampo(CampoVect.FUNCION, Motivo.Texto("escribe una función, un campo o los dos"))
                PlanVectorial(m, { r(CalculoVectorial.enPunto(f, F, p)) }) {
                    if (p.size == 2 && F != null) {
                        val w = Vista(p[0] - 2, p[0] + 2, p[1] - 2, p[1] + 2)
                        GraficosVectorial.plano(F, emptyList(), w, listOf(p))
                    } else if (p.size == 3 && F != null) GraficosVectorial.espacio(F, listOf(p), null) else null
                }
            }
            OperacionVectorial.LONGITUD, OperacionVectorial.LINEA_ESCALAR, OperacionVectorial.TRABAJO -> {
                val curva = curvaDe(e, setOf(2, 3), contexto)
                val a = numero(CampoVect.T_A, e.tA, contexto)
                val b = numero(CampoVect.T_B, e.tB, contexto)
                val n = curva(a).size
                val F = if (op == OperacionVectorial.TRABAJO) campoDe(e.campo, setOf(n), contexto) else null
                val f = if (op == OperacionVectorial.LINEA_ESCALAR) funcionDe(e.funcion, n, contexto) else null
                PlanVectorial(m, { ctx ->
                    when (op) {
                        OperacionVectorial.LONGITUD -> r(CalculoVectorial.longitud(curva, a, b, ctx = ctx))
                        OperacionVectorial.LINEA_ESCALAR -> r(CalculoVectorial.lineaEscalar(f!!, curva, a, b, ctx = ctx))
                        else -> r(CalculoVectorial.trabajo(F!!, curva, a, b, ctx = ctx))
                    }
                }) { dibujoCurva(F, curva, a, b, n) }
            }
            OperacionVectorial.AREA, OperacionVectorial.FLUJO -> {
                val s = superficieDe(e, contexto)
                val (u0, u1, v0, v1) = rectangulo(e, contexto)
                val F = if (op == OperacionVectorial.FLUJO) campoDe(e.campo, setOf(3), contexto) else null
                PlanVectorial(m, { ctx -> if (F == null) r(CalculoVectorial.area(s, u0, u1, v0, v1, ctx = ctx)) else r(CalculoVectorial.flujo(F, s, u0, u1, v0, v1, ctx = ctx)) }) {
                    GraficosVectorial.espacio(F, null, GraficosVectorial.mallaSuperficie(s, u0, u1, v0, v1))
                }
            }
            OperacionVectorial.GREEN -> {
                val curva = curvaDe(e, setOf(2), contexto)
                val a = numero(CampoVect.T_A, e.tA, contexto)
                val b = numero(CampoVect.T_B, e.tB, contexto)
                val F = campoDe(e.campo, setOf(2), contexto)
                if (!e.coordenadas.admite(2)) throw FalloCampo(CampoVect.LIM1_A, Motivo.Texto("en el plano: cartesianas o polares"))
                val region = regionDe(e, 2, contexto)
                PlanVectorial(m, { ctx -> r(CalculoVectorial.green(F, curva, a, b, region, e.coordenadas, ctx = ctx)) }) { dibujoCurva(F, curva, a, b, 2) }
            }
            OperacionVectorial.STOKES -> {
                val s = superficieDe(e, contexto)
                val (u0, u1, v0, v1) = rectangulo(e, contexto)
                val curva = curvaDe(e, setOf(3), contexto)
                val a = numero(CampoVect.T_A, e.tA, contexto)
                val b = numero(CampoVect.T_B, e.tB, contexto)
                val F = campoDe(e.campo, setOf(3), contexto)
                PlanVectorial(m, { ctx -> r(CalculoVectorial.stokes(F, s, u0, u1, v0, v1, curva, a, b, ctx = ctx)) }) {
                    GraficosVectorial.espacio(F, GraficosVectorial.muestrearCurva(curva, a, b), GraficosVectorial.mallaSuperficie(s, u0, u1, v0, v1))
                }
            }
            OperacionVectorial.GAUSS -> {
                val s = superficieDe(e, contexto)
                val (u0, u1, v0, v1) = rectangulo(e, contexto)
                val F = campoDe(e.campo, setOf(3), contexto)
                if (!e.coordenadas.admite(3)) throw FalloCampo(CampoVect.LIM1_A, Motivo.Texto("en el espacio: cartesianas, cilíndricas o esféricas"))
                val region = regionDe(e, 3, contexto)
                PlanVectorial(m, { ctx -> r(CalculoVectorial.gauss(F, s, u0, u1, v0, v1, region, e.coordenadas, ctx = ctx)) }) {
                    GraficosVectorial.espacio(F, null, GraficosVectorial.mallaSuperficie(s, u0, u1, v0, v1))
                }
            }
            OperacionVectorial.CONSERVATIVO -> {
                val lo = numeros(CampoVect.CAJA_MIN, e.cajaMin, contexto)
                val hi = numeros(CampoVect.CAJA_MAX, e.cajaMax, contexto)
                if (lo.size !in 2..3) throw FalloCampo(CampoVect.CAJA_MIN, Motivo.Texto("2 o 3 números separados por «;»"))
                if (hi.size != lo.size) throw FalloCampo(CampoVect.CAJA_MAX, Motivo.Texto("tantos números como el mínimo (${lo.size})"))
                val F = campoDe(e.campo, setOf(lo.size), contexto)
                PlanVectorial(m, { ctx -> r(CalculoVectorial.conservativo(F, lo, hi, ctx)) }) {
                    if (lo.size == 2) GraficosVectorial.plano(F, emptyList(), Vista(lo[0], hi[0], lo[1], hi[1])) else GraficosVectorial.espacio(F, listOf(lo, hi), null)
                }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }

    private fun rectangulo(e: EntradaVectorial, contexto: Contexto): List<Double> = listOf(
        numero(CampoVect.U_A, e.uA, contexto), numero(CampoVect.U_B, e.uB, contexto), numero(CampoVect.V_A, e.vA, contexto), numero(CampoVect.V_B, e.vB, contexto),
    )

    private fun dibujoCurva(F: CampoVectorial?, curva: (Double) -> DoubleArray, a: Double, b: Double, n: Int): PlotScene {
        val c = GraficosVectorial.muestrearCurva(curva, a, b)
        return if (n == 2) GraficosVectorial.plano(F, listOf(c), GraficosVectorial.ventana(c)) else GraficosVectorial.espacio(F, c, null)
    }
}

/** Módulo «Cálculo vectorial» (fase 25B, nivel Intermedio). */
class VectorialViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoVectorial())
    val estado: StateFlow<EstadoVectorial> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaVectorial) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.VECTORIAL)?.let { m -> OperacionVectorial.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploVectorial) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** Cambia de operación; en Green y Gauss pone unas coordenadas que valgan para su dimensión. */
    fun operacion(op: OperacionVectorial) {
        val e = _estado.value.entrada
        val coord = if (op.usaRegion && !e.coordenadas.admite(op.dimensionRegion)) Coordenadas.CARTESIANAS else e.coordenadas
        cambiar(e.copy(operacion = op, coordenadas = coord))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("vec")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteVectorial.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaVectorial.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaVectorial.Nada, enCurso = true) }
        val dibujo = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) dibujo.set(plan.dibujar())
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaVectorial.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, dibujo.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
