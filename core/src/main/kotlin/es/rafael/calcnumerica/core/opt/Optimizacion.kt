package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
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
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.MatrizDensa
import es.rafael.calcnumerica.core.linalg.Normas
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Opciones de la optimización en n variables: la [tolerancia] RELATIVA (el gradiente relativo máx|gᵢ|·máx(|xᵢ|, 1) debe ser ≤ tolerancia·máx(|f(x)|, |f(x₀)|) y el
 * último paso pequeño; para los métodos sin derivadas, el tamaño del símplice o del ciclo ≤ tolerancia·(1 + ‖x‖∞)) y el máximo de [maxIteraciones].
 * No depende de la escala de f: multiplicar f por 1e-8 o 1e8 no cambia nada.
 */
class OpcionesOptimizacion(val tolerancia: Double = 1e-8, val maxIteraciones: Int = 1000)

/** Qué es un punto estacionario según los autovalores de la hessiana. */
enum class TipoPunto { MINIMO_LOCAL, MAXIMO_LOCAL, SILLA, INDETERMINADO }

/**
 * El resultado de minimizar f: el punto [x], [fx], ‖∇f(x)‖∞ y, si se pudo calcular, los [autovalores] de la hessiana numérica (ascendentes) y la [clasificacion]
 * del punto. Un punto de silla o un máximo con gradiente nulo NO es un mínimo y se dice; un mínimo es siempre solo «candidato»: nunca se afirma optimalidad global.
 */
class ResultadoOptimizacion internal constructor(
    val x: Valor.Vector,
    val fx: Double,
    val normaGradiente: Double,
    val autovalores: Valor.Vector?,
    val clasificacion: TipoPunto?,
    /** Los iterados x₀, x₁, …, x (para dibujarlos sobre las curvas de nivel). */
    val trayectoria: List<DoubleArray> = emptyList(),
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", x))
        add(Salida("f(x)", Valor.Escalar(fx)))
        add(Salida("‖∇f(x)‖∞", Valor.Escalar(normaGradiente)))
        autovalores?.let { add(Salida("autovalores de la hessiana", it)) }
    }

    override fun toString() = "ResultadoOptimizacion(f=$fx, ${clasificacion ?: "sin clasificar"})"
}

/** Evalúa f contando evaluaciones; un NaN (f no definida) se trata como +∞: así los métodos no entran en un hueco del dominio. */
internal class Objetivo(private val f: FuncionMultivariable, private val ctx: ContextoCalculo) {
    var evaluaciones = 0L
        private set

    fun ev(x: DoubleArray): Double {
        ctx.punto()
        ctx.contarEvaluaciones(1)
        evaluaciones++
        val v = f.evaluar(x)
        return if (v.isNaN()) Double.POSITIVE_INFINITY else v
    }

    /** Fase 22D: el gradiente y la hessiana exactos, si la función los da (cada uno cuenta como una evaluación). */
    private val exacta = f as? es.rafael.calcnumerica.core.deriv.ConGradiente

    fun gradienteExacto(x: DoubleArray): DoubleArray? = exacta?.let { e ->
        ctx.punto(); ctx.contarEvaluaciones(1); evaluaciones++
        e.gradiente(x)?.takeIf { g -> g.all { it.isFinite() } }
    }

    fun hessianaExacta(x: DoubleArray): DoubleArray? = exacta?.let { e ->
        ctx.punto(); ctx.contarEvaluaciones(1); evaluaciones++
        e.hessiana(x)?.takeIf { h -> h.all { it.isFinite() } }
    }
}

/** Gradiente y hessiana por diferencias finitas centradas. */
internal object Diferencias {
    private const val EPS = 2.220446049250313E-16
    private val H_GRADIENTE = cbrt(EPS)
    val H_HESSIANA: Double = sqrt(sqrt(EPS))

    /** ∇f(x) con diferencias centradas, o `null` si f no está definida (o no es finita) en algún x ± hᵢeᵢ. */
    fun gradiente(o: Objetivo, x: DoubleArray): DoubleArray? {
        o.gradienteExacto(x)?.let { return it }
        val g = DoubleArray(x.size)
        for (i in x.indices) {
            val h = H_GRADIENTE * max(abs(x[i]), 1.0)
            val xi = x[i]
            x[i] = xi + h
            val fp = o.ev(x)
            val hp = x[i] - xi
            x[i] = xi - h
            val fm = o.ev(x)
            val hm = xi - x[i]
            x[i] = xi
            if (!fp.isFinite() || !fm.isFinite()) return null
            g[i] = (fp - fm) / (hp + hm)
        }
        return g
    }

    /** La hessiana (n×n por filas, simetrizada) con paso hᵢ = [factor]·ε^(1/4)·máx(|xᵢ|, 1), o `null` si f no está definida alrededor. */
    fun hessiana(o: Objetivo, x: DoubleArray, fx: Double, factor: Double = 1.0): DoubleArray? {
        o.hessianaExacta(x)?.let { return it }
        val n = x.size
        val h = DoubleArray(n) { factor * H_HESSIANA * max(abs(x[it]), 1.0) }
        val a = DoubleArray(n * n)
        val z = x.copyOf()
        for (i in 0 until n) {
            z[i] = x[i] + h[i]; val fp = o.ev(z)
            z[i] = x[i] - h[i]; val fm = o.ev(z)
            z[i] = x[i]
            if (!fp.isFinite() || !fm.isFinite()) return null
            a[i * n + i] = (fp - 2.0 * fx + fm) / (h[i] * h[i])
        }
        for (i in 0 until n) for (j in i + 1 until n) {
            z[i] = x[i] + h[i]; z[j] = x[j] + h[j]; val fpp = o.ev(z)
            z[j] = x[j] - h[j]; val fpm = o.ev(z)
            z[i] = x[i] - h[i]; val fmm = o.ev(z)
            z[j] = x[j] + h[j]; val fmp = o.ev(z)
            z[i] = x[i]; z[j] = x[j]
            if (!fpp.isFinite() || !fpm.isFinite() || !fmm.isFinite() || !fmp.isFinite()) return null
            val v = (fpp - fpm - fmp + fmm) / (4.0 * h[i] * h[j])
            a[i * n + j] = v
            a[j * n + i] = v
        }
        return a
    }
}

internal object Validacion {
    fun entrada(x0: DoubleArray, op: OpcionesOptimizacion): ErrorNumerico? {
        if (x0.isEmpty() || x0.any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("punto inicial", "hace falta un número finito por variable")
        if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * 2.220446049250313E-16 && op.tolerancia < 1.0)) {
            return ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε ≈ 1,8e-15 y 1 (es relativa: 1e-8 = ocho cifras)")
        }
        if (op.maxIteraciones !in 1..10_000_000) return ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe ser un entero entre 1 y 10 000 000")
        return null
    }
}

internal fun f3(x: Double) = "%.3g".formatearRaiz(x)

internal fun normaInf(v: DoubleArray): Double = Normas.normaInf(v)

internal fun norma2(v: DoubleArray): Double = Normas.norma2(v)

/** El gradiente relativo máx|gᵢ|·máx(|xᵢ|, 1) ≤ tolerancia·máx(|f(x)|, |f(x₀)|) (con f ≡ 0 se pide gradiente nulo). */
internal fun gradienteRelativo(g: DoubleArray, x: DoubleArray, fx: Double, f0: Double): Double {
    var m = 0.0
    for (i in g.indices) m = max(m, abs(g[i]) * max(abs(x[i]), 1.0))
    val fs = max(abs(fx), abs(f0))
    return if (fs == 0.0) (if (m == 0.0) 0.0 else Double.POSITIVE_INFINITY) else m / fs
}

/** ¿Parece f no acotada inferiormente? (f = −∞, o x se ha ido más de 10¹² veces más lejos que el punto inicial). */
internal fun noAcotada(x0Norma: Double, x: DoubleArray, fx: Double): Boolean = fx == Double.NEGATIVE_INFINITY || normaInf(x) > 1e12 * max(1.0, x0Norma)

internal fun fallaNoAcotada(o: Objetivo, x: DoubleArray, k: Int, max: Int, traza: TrazaOpt): Resultado<ResultadoOptimizacion> =
    Resultado.fallo(
        ErrorNumerico.NoConverge(k, max, "la función parece no estar acotada inferiormente: f decrece sin límite al alejarse (‖x‖∞ = ${f3(normaInf(x))}); no hay mínimo", diverge = true),
        Valor.Vector(x), k, o.evaluaciones, emptyList(), traza.construir(),
    )

internal fun noConverge(o: Objetivo, x: DoubleArray, k: Int, max: Int, detalle: String, traza: TrazaOpt): Resultado<ResultadoOptimizacion> =
    Resultado.fallo(ErrorNumerico.NoConverge(k, max, detalle), Valor.Vector(x), k, o.evaluaciones, emptyList(), traza.construir())

/** La traza de un método: una fila por iteración con las columnas que le son propias. */
internal class TrazaOpt(private val columnas: List<String>) {
    private val filas = ArrayList<DoubleArray>()
    private val puntos = ArrayList<DoubleArray>()

    /** Anota un punto de la trayectoria (los iterados x₀, x₁…): la dibujan las curvas de nivel. */
    fun punto(x: DoubleArray) {
        if (puntos.isEmpty() || !puntos.last().contentEquals(x)) puntos.add(x.copyOf())
    }

    /** La trayectoria (como mucho ≈ 500 puntos: se conserva el primero y el último). */
    fun trayectoria(): List<DoubleArray> {
        val salto = (puntos.size + 499) / 500
        return if (salto <= 1) puntos.toList() else puntos.filterIndexed { i, _ -> i % salto == 0 || i == puntos.lastIndex }
    }

    fun anotar(vararg v: Double) {
        require(v.size == columnas.size)
        filas.add(v)
    }

    fun construir(): Traza? {
        if (filas.isEmpty()) return null
        val salto = (filas.size + 399) / 400
        val elegidas = if (salto <= 1) filas else filas.filterIndexed { i, _ -> i % salto == 0 || i == filas.lastIndex }
        return Traza(columnas, elegidas)
    }
}

/**
 * Cierra un método con éxito: calcula el gradiente y clasifica el punto con la hessiana ([Diagnostico]). Si es un mínimo, avisa de que es un **mínimo local
 * candidato** (no se garantiza que sea el global) y estima el error con el paso de Newton ‖H⁻¹g‖∞; si es una silla, un máximo o no se puede decidir, lo dice y NO da
 * error estimado ni supera la comprobación.
 */
internal fun cerrarExito(
    o: Objetivo, x: DoubleArray, fx: Double, f0: Double, k: Int, criterio: CriterioParada, metodo: MetodoId, traza: TrazaOpt, avisosPrevios: List<Aviso>, ctx: ContextoCalculo,
): Resultado<ResultadoOptimizacion> {
    traza.punto(x)
    val cl = Diagnostico.clasificar(o, x, fx)
    val g = cl?.gradiente ?: Diferencias.gradiente(o, x)
    val ng = g?.let { normaInf(it) } ?: Double.NaN
    val avisos = ArrayList(avisosPrevios)
    val esMinimo = cl?.tipo == TipoPunto.MINIMO_LOCAL
    var error: ErrorEstimado? = null
    when (cl?.tipo) {
        TipoPunto.MINIMO_LOCAL -> {
            avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "x es un mínimo local candidato (gradiente ≈ 0 y hessiana definida positiva: autovalores de ${f3(cl.autovalores.first())} a ${f3(cl.autovalores.last())}); no se garantiza que sea el mínimo global."))
            val n = x.size
            val h = MatrizDensa(n, n, cl.hessiana!!.copyOf())
            val lu = LU.factorizarDensa(h, ctx)
            if (!lu.singular && g != null) {
                val d = LU.resolver(lu, g)
                normaInf(d).takeIf { it.isFinite() }?.let { error = ErrorEstimado(it, if (normaInf(x) > 0.0) it / normaInf(x) else null, OrigenError.PASO_SUCESIVO) }
            }
        }
        TipoPunto.MAXIMO_LOCAL -> avisos.add(Aviso(CodigoAviso.GENERAL, "El gradiente es ≈ 0 pero la hessiana es definida NEGATIVA: x es un máximo local, no un mínimo."))
        TipoPunto.SILLA -> avisos.add(Aviso(CodigoAviso.GENERAL, "El gradiente es ≈ 0 pero la hessiana tiene autovalores de los dos signos (de ${f3(cl.autovalores.first())} a ${f3(cl.autovalores.last())}): x es un punto de silla, no un mínimo."))
        TipoPunto.INDETERMINADO -> avisos.add(Aviso(CodigoAviso.GENERAL, "La hessiana es singular o inestable al cambiar el paso (algún autovalor ≈ 0): no se puede confirmar que x sea un mínimo, solo que es un punto estacionario."))
        null -> avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "No se pudo clasificar el punto con la hessiana (f no está definida alrededor de x, o hay demasiadas variables): es un punto estacionario, no se sabe si un mínimo."))
    }
    return Resultado.exito(
        ResultadoOptimizacion(Valor.Vector(x), fx, ng, cl?.let { Valor.Vector(it.autovalores) }, cl?.tipo, traza.trayectoria()), criterio, metodo,
        errorEstimado = error,
        residuo = g?.let { Residuo(norma2(it), max(abs(fx), abs(f0)), "‖∇f(x)‖₂ frente a máx(|f(x)|, |f(x₀)|)") },
        iteraciones = k, evaluaciones = o.evaluaciones, avisos = avisos,
        comprobacion = Comprobacion("gradiente ≈ 0 y hessiana definida positiva (mínimo local)", esMinimo, if (g != null) gradienteRelativo(g, x, fx, f0) else Double.NaN),
        traza = traza.construir(),
    )
}

/**
 * El método ya no puede avanzar (ningún paso reduce f, o el paso es menor que el redondeo): es éxito (precisión de máquina) solo si el gradiente relativo ya es
 * ≤ 1000·tolerancia; si no, es un fallo (un gradiente numérico con ruido, un valle muy estrecho o un mínimo no diferenciable).
 */
internal fun estancado(
    o: Objetivo, x: DoubleArray, fx: Double, g: DoubleArray?, f0: Double, k: Int, op: OpcionesOptimizacion, metodo: MetodoId, traza: TrazaOpt, avisos: List<Aviso>, motivo: String, ctx: ContextoCalculo,
): Resultado<ResultadoOptimizacion> {
    val rel = g?.let { gradienteRelativo(it, x, fx, f0) } ?: Double.POSITIVE_INFINITY
    return if (rel <= 1000.0 * op.tolerancia) {
        cerrarExito(o, x, fx, f0, k, CriterioParada.PrecisionMaquina, metodo, traza, avisos, ctx)
    } else {
        noConverge(o, x, k, op.maxIteraciones, "el método se estancó con gradiente relativo ${f3(rel)} frente a la tolerancia ${f3(op.tolerancia)}: $motivo", traza)
    }
}
