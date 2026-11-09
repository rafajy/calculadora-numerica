package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.FormulaLegible

/** El campo y′ = f(t, y): escribe f(t, y) en [dy] (de la misma dimensión que [y]). */
fun interface CampoEdo {
    fun evaluar(t: Double, y: DoubleArray, dy: DoubleArray)
}

/** Un sistema de primer orden y′ = f(t, y) con sus estados nombrados (`y`, `y′`, `x`…). */
class SistemaEdo(val nombres: List<String>, val campo: CampoEdo) {
    val dimension: Int get() = nombres.size
    override fun toString() = "SistemaEdo(${nombres.joinToString()})"
}

/**
 * Las opciones de un integrador. [paso]: el h de los métodos de paso fijo (se ajusta para dividir el intervalo en un número entero de pasos).
 * [rtol] y [atol]: las tolerancias de Dormand-Prince; sin [atol], se toma rtol × la escala del problema (máx(‖y₀‖, ‖f(t₀, y₀)‖·|t₁ − t₀|)),
 * de modo que y·1e-8 y y·1e8 dan los mismos pasos. [puntosSalida]: los puntos equiespaciados de la salida densa de RK45. [comprobar]: repetir
 * con h/2 (o con rtol/10) para estimar el error.
 */
data class OpcionesEdo(
    val paso: Double? = null,
    val rtol: Double = 1e-10,
    val atol: Double? = null,
    val puntosSalida: Int = 201,
    val comprobar: Boolean = true,
    val maxPasos: Long = 1_000_000L,
)

/**
 * La solución: los instantes [t] de salida (los pasos, o una muestra de ellos si son muchos; en RK45, la rejilla de la salida densa) y el estado
 * [y] en cada uno. Salidas guardables: el estado final y la tabla (t, estados).
 */
class SolucionEdo internal constructor(
    val nombres: List<String>,
    t: DoubleArray,
    y: List<DoubleArray>,
    val pasosAceptados: Long,
    val pasosRechazados: Long,
) : ConSalidas {
    private val ts = t.copyOf()
    private val ys = y.map { it.copyOf() }
    val t: DoubleArray get() = ts.copyOf()
    val y: List<DoubleArray> get() = ys.map { it.copyOf() }

    /** El estado en el último instante. */
    fun final(): DoubleArray = ys.last().copyOf()

    fun tabla(): Valor.Tabla = Valor.Tabla(listOf("t") + nombres, ts.indices.map { k -> doubleArrayOf(ts[k]) + ys[k] })

    override fun salidas(): List<Salida> = listOf(
        Salida("estado en t = ${FormulaLegible.corto(ts.last())} (${nombres.joinToString(", ")})", Valor.Vector(final())),
        Salida("solución (t, ${nombres.joinToString(", ")})", tabla()),
    )

    override fun toString() = "SolucionEdo(${ts.size} instantes, $pasosAceptados pasos)"
}

/** Evalúa el campo contando, y convierte un valor no finito en un fallo tipado con el instante. */
internal class EvaluadorEdo(private val sistema: SistemaEdo, private val ctx: ContextoCalculo) {
    var evaluaciones = 0L
        private set

    class NoDefinida(val t: Double) : RuntimeException(null, null, false, false)

    fun ev(t: Double, y: DoubleArray, dy: DoubleArray) {
        evaluaciones++
        if (evaluaciones % 64 == 0L) ctx.punto()
        ctx.contarEvaluaciones(1)
        sistema.campo.evaluar(t, y, dy)
        for (v in dy) if (!v.isFinite()) throw NoDefinida(t)
    }

    fun error(e: NoDefinida) = ErrorNumerico.FuncionNoDefinida(e.t, "el sistema no está definido (o no es finito) en t = ${FormulaLegible.corto(e.t)}")
}
