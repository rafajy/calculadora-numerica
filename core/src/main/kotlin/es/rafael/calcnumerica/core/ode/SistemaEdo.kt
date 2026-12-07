package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.FormulaLegible
import kotlin.math.abs

/** El campo y′ = f(t, y): escribe f(t, y) en [dy] (de la misma dimensión que [y]). */
fun interface CampoEdo {
    fun evaluar(t: Double, y: DoubleArray, dy: DoubleArray)
}

/** La función de un evento g(t, y) = 0 (SPEC §13): se busca cada instante en que cambia de signo. */
/** El jacobiano J[i][k] = ∂fᵢ/∂y_k en (t, y); devuelve false si algún elemento no es finito. */
fun interface JacobianoEdo {
    fun evaluar(t: Double, y: DoubleArray, j: Array<DoubleArray>): Boolean
}

fun interface FuncionEvento {
    fun evaluar(t: Double, y: DoubleArray): Double
}

/** Un evento hallado: el instante [t], el estado [y] en él y el [residuo] |g(t, y)| (cuánto se cumple g = 0 en la solución calculada). */
class EventoEdo(val t: Double, y: DoubleArray, val residuo: Double) {
    private val estado = y.copyOf()
    val y: DoubleArray get() = estado.copyOf()
    override fun toString() = "EventoEdo(t=$t, |g|=$residuo)"
}

/**
 * Un sistema de primer orden y′ = f(t, y) con sus estados nombrados (`y`, `y′`, `x`…). [autonomo]: se sabe que f no depende de t (lo decide
 * [ParserSistema] mirando las expresiones; un sistema construido a mano se da por no autónomo salvo que se diga).
 */
class SistemaEdo(
    val nombres: List<String>,
    val autonomo: Boolean = false,
    /**
     * Fase 23D: el sistema es MECÁNICO SEPARABLE q″ = a(t, q): los estados van por parejas (q, q′), la derivada de q es q′ y la aceleración no
     * depende de las velocidades. Es lo que necesitan Störmer–Verlet y Yoshida.
     */
    val mecanico: Boolean = false,
    /** Fase 24D: el jacobiano ∂f/∂y analítico, si se conoce (lo usan los implícitos en lugar de las diferencias). */
    val jacobiano: JacobianoEdo? = null,
    /**
     * Auditoría 2026-11-29 (BUG-001): variables o funciones de la sesión con el nombre de un estado. Dentro de la EDO el estado las tapa
     * (los nombres locales mandan en el compilador); el integrador lo avisa.
     */
    val tapadas: List<String> = emptyList(),
    val campo: CampoEdo,
) {
    val dimension: Int get() = nombres.size
    override fun toString() = "SistemaEdo(${nombres.joinToString()})"
}

/**
 * Las opciones de un integrador. [paso]: el h de los métodos de paso fijo (se ajusta para dividir el intervalo en un número entero de pasos).
 * [rtol] y [atol]: las tolerancias de Dormand-Prince; sin [atol], se toma rtol × la escala del problema (máx(‖y₀‖, ‖f(t₀, y₀)‖·|t₁ − t₀|)),
 * de modo que y·1e-8 y y·1e8 dan los mismos pasos. [puntosSalida]: los puntos equiespaciados de la salida densa de RK45. [comprobar]: repetir
 * con h/2 (o con rtol/10) para estimar el error. [evento]: g(t, y) cuyos ceros se buscan en cada paso (con la salida densa y TOMS 748);
 * [eventoTerminal]: detenerse en el primero.
 */
data class OpcionesEdo(
    val paso: Double? = null,
    val rtol: Double = 1e-10,
    val atol: Double? = null,
    val puntosSalida: Int = 201,
    val comprobar: Boolean = true,
    val maxPasos: Long = 1_000_000L,
    val evento: FuncionEvento? = null,
    val eventoTerminal: Boolean = false,
)

/**
 * La solución: los instantes [t] de salida (los pasos, o una muestra de ellos si son muchos; en RK45 y los adaptativos, la rejilla de la salida
 * densa), el estado [y] en cada uno, la derivada f(t, y) en cada uno (para guardar cada estado como spline) y los [eventos] hallados. Salidas
 * guardables: el estado final, la tabla (t, estados), cada estado como función tabulada y la tabla de eventos.
 */
class SolucionEdo internal constructor(
    val nombres: List<String>,
    t: DoubleArray,
    y: List<DoubleArray>,
    val pasosAceptados: Long,
    val pasosRechazados: Long,
    derivadas: List<DoubleArray>? = null,
    val eventos: List<EventoEdo> = emptyList(),
) : ConSalidas {
    private val ts = t.copyOf()
    private val ys = y.map { it.copyOf() }
    private val fs = derivadas?.map { it.copyOf() }
    val t: DoubleArray get() = ts.copyOf()
    val y: List<DoubleArray> get() = ys.map { it.copyOf() }

    /** El estado en el último instante. */
    fun final(): DoubleArray = ys.last().copyOf()

    fun tabla(): Valor.Tabla = Valor.Tabla(listOf("t") + nombres, ts.indices.map { k -> doubleArrayOf(ts[k]) + ys[k] })

    fun tablaEventos(): Valor.Tabla = Valor.Tabla(listOf("t") + nombres + "|g|", eventos.map { e -> doubleArrayOf(e.t) + e.y + e.residuo })

    /**
     * El estado [i] como función tabulada de t: un **spline cúbico con las segundas derivadas de la propia solución** (y″ = d f/dt, por
     * diferencias de f en la rejilla, de orden 2), así que entre los instantes de salida el error es O(h⁴) y no el O(h²) de la interpolación
     * lineal. `null` si los instantes no son estrictamente monótonos (o son menos de 2).
     */
    fun comoTabulada(i: Int): Valor.FuncionTabulada? {
        val n = ts.size
        if (n < 2) return null
        val creciente = ts[n - 1] > ts[0]
        for (k in 1 until n) if (if (creciente) ts[k] <= ts[k - 1] else ts[k] >= ts[k - 1]) return null
        val orden = if (creciente) (0 until n).toList() else (n - 1 downTo 0).toList()
        val x = DoubleArray(n) { ts[orden[it]] }
        val v = DoubleArray(n) { ys[orden[it]][i] }
        val f = fs?.let { d -> DoubleArray(n) { d[orden[it]][i] } }
        val m = if (f == null || n < 3) null else DoubleArray(n) { k ->
            val (a, b, c) = when (k) { 0 -> Triple(0, 1, 2); n - 1 -> Triple(n - 3, n - 2, n - 1); else -> Triple(k - 1, k, k + 1) }
            derivadaCuadratica(x[a], x[b], x[c], f[a], f[b], f[c], x[k])
        }
        return Valor.FuncionTabulada(x, v, m?.takeIf { arr -> arr.all { it.isFinite() } })
    }

    override fun salidas(): List<Salida> = buildList {
        add(Salida("estado en t = ${FormulaLegible.corto(ts.last())} (${nombres.joinToString(", ")})", Valor.Vector(final())))
        add(Salida("solución (t, ${nombres.joinToString(", ")})", tabla()))
        for (i in nombres.indices.take(MAX_TABULADAS)) comoTabulada(i)?.let { add(Salida("${nombres[i]}(t) como función tabulada", it)) }
        if (eventos.isNotEmpty()) add(Salida("eventos (t, ${nombres.joinToString(", ")}, |g|)", tablaEventos()))
    }

    override fun toString() = "SolucionEdo(${ts.size} instantes, $pasosAceptados pasos)"

    companion object {
        const val MAX_TABULADAS = 6

        /** La derivada en [en] de la parábola que pasa por (x₀, f₀), (x₁, f₁), (x₂, f₂) (abscisas cualesquiera). */
        internal fun derivadaCuadratica(x0: Double, x1: Double, x2: Double, f0: Double, f1: Double, f2: Double, en: Double): Double =
            f0 * (2 * en - x1 - x2) / ((x0 - x1) * (x0 - x2)) + f1 * (2 * en - x0 - x2) / ((x1 - x0) * (x1 - x2)) + f2 * (2 * en - x0 - x1) / ((x2 - x0) * (x2 - x1))
    }
}

/**
 * La tolerancia absoluta de los adaptativos: la [fija] que dé el usuario o, si no, **rtol × el mayor |yᵢ| visto hasta ahora**, empezando por
 * máx(‖y₀‖∞, 10⁻³·‖f(t₀, y₀)‖∞·|t₁ − t₀|) (1 si las dos son 0). Crece con la solución, así que y·1e-8 y y·1e8 dan los mismos pasos, y una f
 * enorme al principio (un problema rígido) no la infla.
 */
internal class ToleranciaAbsoluta(private val fija: Double?, private val rtol: Double, inicial: Double) {
    private var maximo = inicial
    fun valor(): Double = fija ?: (rtol * maximo)
    fun ver(y: DoubleArray) {
        for (v in y) if (abs(v) > maximo) maximo = abs(v)
    }
}

/** Evalúa el campo contando, y convierte un valor no finito en un fallo tipado con el instante. */
internal class EvaluadorEdo(private val sistema: SistemaEdo, private val ctx: ContextoCalculo) {
    var evaluaciones = 0L
        private set

    class NoDefinida(val t: Double) : ExcepcionLigera(null)

    fun ev(t: Double, y: DoubleArray, dy: DoubleArray) {
        evaluaciones++
        if (evaluaciones % 64 == 0L) ctx.punto()
        ctx.contarEvaluaciones(1)
        sistema.campo.evaluar(t, y, dy)
        for (v in dy) if (!v.isFinite()) throw NoDefinida(t)
    }

    /** El jacobiano analítico del sistema en (t, y), o null si no lo tiene (o no es finito). */
    fun jacobianoAnalitico(t: Double, y: DoubleArray): Array<DoubleArray>? {
        val jf = sistema.jacobiano ?: return null
        val n = y.size
        val j = Array(n) { DoubleArray(n) }
        return if (jf.evaluar(t, y, j) && j.all { f -> f.all { it.isFinite() } }) j else null
    }

    fun error(e: NoDefinida) = ErrorNumerico.FuncionNoDefinida(e.t, "el sistema no está definido (o no es finito) en t = ${FormulaLegible.corto(e.t)}")
}
