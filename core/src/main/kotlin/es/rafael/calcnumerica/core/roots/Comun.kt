package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/**
 * Una función real de una variable. Contrato: devuelve el valor, o NaN (o un infinito) si la función no está definida en [x]
 * (división por cero, raíz de un negativo, desbordamiento…); es lo que da `CompiladorReal`. Un método convierte eso en un
 * `ErrorNumerico.FuncionNoDefinida`, nunca lo propaga como número.
 */
fun interface FuncionEscalar {
    fun evaluar(x: Double): Double
}

/**
 * Tolerancias y límite de iteraciones (SPEC §4). Un método para cuando el error estimado de x cumple
 * `|error| ≤ tolAbs + tolRel·|x|`: así vale con raíces de 1e-8 y de 1e8 (la parte relativa) y también con raíces en 0 (la absoluta).
 * No dependen de la escala de f: los métodos deciden con x (o con el signo de f), no con el tamaño de f(x).
 */
data class ParametrosRaiz(val tolAbs: Double = 1e-12, val tolRel: Double = 1e-12, val maxIter: Int = 100) {
    /** Tolerancia efectiva en el punto [x]. */
    fun tol(x: Double): Double = tolAbs + tolRel * abs(x)

    /** El motivo por el que los parámetros no valen, o `null` si valen. */
    fun problema(): ErrorNumerico.ParametroInvalido? = when {
        !tolAbs.isFinite() || tolAbs < 0.0 -> ErrorNumerico.ParametroInvalido("tolerancia absoluta", "debe ser un número no negativo")
        !tolRel.isFinite() || tolRel < 0.0 -> ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe ser un número no negativo")
        tolAbs == 0.0 && tolRel == 0.0 -> ErrorNumerico.ParametroInvalido("tolerancias", "no pueden ser las dos 0")
        tolAbs == 0.0 && tolRel < EPS -> ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe ser al menos ${EPS} (la precisión de un double)")
        maxIter !in 1..MAX_ITERACIONES -> ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe estar entre 1 y $MAX_ITERACIONES")
        else -> null
    }

    companion object {
        const val MAX_ITERACIONES = 100_000
    }
}

/** La raíz encontrada y f en ella. */
class Raiz(val x: Double, val fx: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("Raíz", Valor.Escalar(x)), Salida("f(raíz)", Valor.Escalar(fx)))
    override fun toString() = "Raiz(x=$x, f(x)=$fx)"
}

internal const val EPS = 2.220446049250313E-16

/** La función no está definida (o no es finita) en [x]. */
internal class FuncionIndefinida(val x: Double) : ExcepcionLigera(null)

/** Una función del usuario que cuenta cada evaluación en el contexto y rechaza lo que no sea un número finito. */
internal class FuncionContada(private val f: FuncionEscalar, private val ctx: ContextoCalculo) {
    fun en(x: Double): Double {
        ctx.contarEvaluaciones(1)
        val y = f.evaluar(x)
        if (!y.isFinite()) throw FuncionIndefinida(x)
        return y
    }
}

/** Un método abierto no puede seguir (derivada nula, denominador nulo…). */
internal class RupturaInterna(val detalle: String) : ExcepcionLigera(null)

/**
 * Estado común de una ejecución de un método de raíces: contadores, traza, avisos y el cierre con la COMPROBACIÓN POSTERIOR
 * (SPEC §15). Todos los métodos devuelven por aquí un éxito verificado o un fallo tipado; ninguno devuelve un NaN.
 *
 * La traza siempre empieza por las columnas `k`, `x` y `f(x)`: la gráfica del residuo se apoya en ellas.
 */
internal class Corrida(
    val metodo: MetodoId,
    val ctx: ContextoCalculo,
    funcion: FuncionEscalar,
    extras: List<String> = emptyList(),
) {
    private val columnas = listOf("k", "x", "f(x)") + extras
    private val filas = ArrayList<DoubleArray>()
    private val evaluacionesIniciales = ctx.evaluaciones
    val f = FuncionContada(funcion, ctx)
    val avisos = ArrayList<Aviso>()
    var iteraciones = 0
    var mayorResiduo = 0.0
        private set

    fun evaluaciones(): Long = ctx.evaluaciones - evaluacionesIniciales

    /** Anota la iteración [k] con el punto [x], su [fx] y las columnas extra. */
    fun fila(k: Int, x: Double, fx: Double, vararg extras: Double) {
        iteraciones = k
        mayorResiduo = max(mayorResiduo, abs(fx))
        filas.add(doubleArrayOf(k.toDouble(), x, fx, *extras))
    }

    fun traza(): Traza = Traza(columnas, filas)

    fun fallo(error: ErrorNumerico, mejor: Double? = null): Resultado<Raiz> =
        Resultado.fallo(error, mejor?.let { Valor.Escalar(it) }, iteraciones, evaluaciones(), avisos, traza())

    /** Ejecuta [cuerpo] traduciendo una función indefinida y una ruptura del método a un fallo tipado. */
    inline fun proteger(cuerpo: () -> Resultado<Raiz>): Resultado<Raiz> = try {
        cuerpo()
    } catch (e: FuncionIndefinida) {
        fallo(ErrorNumerico.FuncionNoDefinida(e.x, "no es un número real finito (división por cero, raíz de un negativo, desbordamiento…)"))
    } catch (e: RupturaInterna) {
        fallo(ErrorNumerico.RupturaMetodo(e.detalle))
    }

    /**
     * Cierra con éxito (si pasa la comprobación) o con fallo.
     *
     * @param escala tamaño típico de |f| al empezar (para juzgar el residuo sin depender de las unidades de f)
     * @param tolX tolerancia en x alcanzada
     * @param pendiente |f'| aproximada cerca de la raíz (0 si no se conoce): un residuo compatible con ella y con la tolerancia en x vale
     * @param extremosEncierro |f| en los extremos del encierro final (para detectar un polo), o `null` si no hay encierro
     */
    fun cerrar(
        x: Double,
        criterio: CriterioParada,
        errorAbs: Double,
        origen: OrigenError,
        escala: Double,
        tolX: Double,
        pendiente: Double = 0.0,
        extremosEncierro: Double? = null,
    ): Resultado<Raiz> {
        val fx = f.en(x) // reevaluación posterior: nunca se confía en el último valor guardado
        mayorResiduo = max(mayorResiduo, abs(fx))
        val veredicto = ComprobacionRaiz.juzgar(fx, x, escala, mayorResiduo, tolX, pendiente, extremosEncierro)
        if (veredicto.error != null) return fallo(ErrorNumerico.RaizNoVerificada(x, abs(fx), veredicto.error), x)
        return Resultado.exito(
            Raiz(x, fx),
            criterio,
            metodo,
            errorEstimado = ErrorEstimado(errorAbs.coerceAtLeast(0.0), if (x != 0.0) abs(errorAbs / x) else null, origen),
            residuo = Residuo(abs(fx), max(escala, abs(fx)), "|f(x)|"),
            iteraciones = iteraciones,
            evaluaciones = evaluaciones(),
            avisos = avisos,
            comprobacion = veredicto.comprobacion,
            traza = traza(),
        )
    }
}

/** El veredicto de la comprobación: [error] es el motivo (en español) si el valor NO es una raíz. */
internal class Veredicto(val comprobacion: Comprobacion, val error: String?)

/**
 * Comprobación posterior automática de una raíz (SPEC §15: «validar residuo»). Reevalúa f en x y juzga:
 *
 * - si f(x) = 0, es una raíz exacta;
 * - si hay encierro y |f| en sus extremos es MAYOR que al empezar, el «cambio de signo» es una discontinuidad (un polo como el de
 *   `1/x` o `tan x`), no una raíz;
 * - si no, el residuo relativo |f(x)| / escala ha de ser pequeño ([RESIDUO_MAXIMO]); también vale un residuo compatible con la
 *   pendiente de f y la tolerancia en x (una función muy empinada, o un x₀ casi en la raíz, donde la escala es diminuta).
 */
internal object ComprobacionRaiz {
    const val RESIDUO_MAXIMO = 1e-6
    private const val FACTOR_PENDIENTE = 100.0
    private const val FRACCION_SALTO = 0.25

    fun juzgar(fx: Double, x: Double, escala: Double, mayorResiduo: Double, tolX: Double, pendiente: Double, extremosEncierro: Double?): Veredicto {
        val absFx = abs(fx)
        val referencia = if (escala > 0.0) escala else mayorResiduo
        val relativo = if (absFx == 0.0) 0.0 else if (referencia > 0.0) absFx / referencia else Double.POSITIVE_INFINITY
        fun comp(ok: Boolean, nombre: String) = Comprobacion("Reevaluación de f(x): $nombre", ok, relativo)
        if (absFx == 0.0) return Veredicto(comp(true, "f(x) = 0 exacto"), null)
        if (extremosEncierro != null && escala > 0.0 && extremosEncierro > 4.0 * escala) {
            return Veredicto(
                comp(false, "discontinuidad"),
                "hay un cambio de signo, pero |f| crece al acercarse a x en lugar de anularse: es una discontinuidad (un polo), no una raíz",
            )
        }
        if (relativo <= RESIDUO_MAXIMO) return Veredicto(comp(true, "residuo relativo ${"%.1e".formatear(relativo)}"), null)
        // una pendiente enorme excusa un residuo no pequeño, pero NO si |f| en los extremos del encierro no baja al estrecharlo: eso es un salto
        val encierroSeCierra = extremosEncierro == null || escala <= 0.0 || extremosEncierro <= FRACCION_SALTO * escala
        if (encierroSeCierra && pendiente > 0.0 && absFx <= FACTOR_PENDIENTE * pendiente * (tolX + 4.0 * EPS * abs(x))) {
            return Veredicto(comp(true, "residuo compatible con la pendiente de f"), null)
        }
        return Veredicto(
            comp(false, "residuo grande"),
            "el residuo no es pequeño (${"%.1e".formatear(relativo)} veces el tamaño inicial de |f|)",
        )
    }
}
