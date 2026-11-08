package es.rafael.calcnumerica.core.opt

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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min

/**
 * Un problema de optimización con restricciones: minimizar f(x) con hᵢ(x) = 0 ([igualdades]), gⱼ(x) ≤ 0 ([desigualdades]) y [inferior] ≤ x ≤ [superior] (cotas;
 * `null` o ±∞ = sin cota).
 */
class ProblemaRestringido(
    val f: FuncionMultivariable,
    val igualdades: List<FuncionMultivariable> = emptyList(),
    val desigualdades: List<FuncionMultivariable> = emptyList(),
    val inferior: DoubleArray? = null,
    val superior: DoubleArray? = null,
) {
    /** ¿Solo hay cotas (ni igualdades ni desigualdades generales)? */
    val soloCotas: Boolean get() = igualdades.isEmpty() && desigualdades.isEmpty()
}

/**
 * Opciones de los métodos con restricciones: la [tolerancia] de optimalidad (relativa, como en la 8A), la de [tolFactibilidad] (las restricciones, normalizadas
 * por su gradiente, deben cumplirse hasta tolFactibilidad·(1 + ‖x‖∞): no depende de la escala de cada restricción) y el máximo de iteraciones (externas en
 * penalización y Lagrangiano aumentado).
 */
class OpcionesRestringidas(val tolerancia: Double = 1e-8, val tolFactibilidad: Double = 1e-8, val maxIteraciones: Int = 200)

/**
 * La solución de un problema con restricciones: [x], f(x), la [violacion] máxima de las restricciones (normalizada) y la comprobación [kkt] (independiente del
 * método, con multiplicadores por mínimos cuadrados). Nunca se afirma optimalidad global.
 */
class ResultadoRestringido internal constructor(
    val x: Valor.Vector,
    val fx: Double,
    val violacion: Double,
    val kkt: ResultadoKkt,
    /** Los iterados (externos en penalización y Lagrangiano aumentado), para dibujarlos sobre las curvas de nivel. */
    val trayectoria: List<DoubleArray> = emptyList(),
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", x))
        add(Salida("f(x)", Valor.Escalar(fx)))
        add(Salida("violación máxima", Valor.Escalar(violacion)))
        add(Salida("residuo KKT", Valor.Escalar(kkt.estacionariedad)))
        if (kkt.multiplicadoresIgualdad.isNotEmpty()) add(Salida("multiplicadores λ (igualdades)", Valor.Vector(kkt.multiplicadoresIgualdad)))
        if (kkt.multiplicadoresDesigualdad.isNotEmpty()) add(Salida("multiplicadores μ (desigualdades)", Valor.Vector(kkt.multiplicadoresDesigualdad)))
        if (kkt.multiplicadoresCotas.any { it != 0.0 }) add(Salida("multiplicadores de las cotas", Valor.Vector(kkt.multiplicadoresCotas)))
    }

    override fun toString() = "ResultadoRestringido(f=$fx, violación=$violacion, KKT=${kkt.cumple})"
}

/**
 * El problema tal como lo ven los métodos: f y cada restricción NORMALIZADAS (f̃ = f/s_f, c̃ = c/s_c con s_f = máx(‖∇f(x₀)‖∞·máx(1, ‖x₀‖∞), |f(x₀)|) y s_c =
 * ‖∇c(x₀)‖∞), así que multiplicar f o una restricción por 1e-8 o 1e8 no cambia nada; una restricción normalizada se mide en unidades de x. Cuenta las
 * evaluaciones. Un NaN se trata como +∞ (fuera del dominio).
 */
internal class ProblemaInterno(val p: ProblemaRestringido, val n: Int, private val ctx: ContextoCalculo) {
    private val of = Objetivo(p.f, ctx)
    private val oe = p.igualdades.map { Objetivo(it, ctx) }
    private val oi = p.desigualdades.map { Objetivo(it, ctx) }
    val lo = DoubleArray(n) { p.inferior?.getOrNull(it)?.takeIf { v -> !v.isNaN() } ?: Double.NEGATIVE_INFINITY }
    val hi = DoubleArray(n) { p.superior?.getOrNull(it)?.takeIf { v -> !v.isNaN() } ?: Double.POSITIVE_INFINITY }
    var sf = 1.0
        private set
    private val se = DoubleArray(oe.size) { 1.0 }
    private val si = DoubleArray(oi.size) { 1.0 }
    val mE: Int get() = oe.size
    val mI: Int get() = oi.size

    val evaluaciones: Long get() = of.evaluaciones + oe.sumOf { it.evaluaciones } + oi.sumOf { it.evaluaciones }

    fun proyectar(x: DoubleArray): DoubleArray = DoubleArray(n) { min(max(x[it], lo[it]), hi[it]) }

    /** Calcula las escalas en x₀ (ya proyectado); el error si f o alguna restricción no está definida ahí. */
    fun escalar(x0: DoubleArray): ErrorNumerico? {
        val f0 = of.ev(x0)
        if (!f0.isFinite()) return ErrorNumerico.FuncionNoDefinida(null, "f no está definida (o no es finita) en el punto inicial")
        val gf = gradiente(of, x0)
        val xn = max(1.0, normaInf(x0))
        sf = max(gf?.let { normaInf(it) * xn } ?: 0.0, abs(f0))
        // si x₀ es (casi) un punto estacionario de valor ≈ 0, el gradiente y el valor no dan la escala de f: se toma su variación a una distancia unidad
        val sonda = sondaEscala(x0, f0, xn)
        if (!(sf > 1e-6 * sonda)) sf = sonda
        if (!(sf > 0.0 && sf.isFinite())) sf = 1.0
        for ((k, o) in oe.withIndex()) {
            val c = o.ev(x0)
            if (!c.isFinite()) return ErrorNumerico.FuncionNoDefinida(null, "la igualdad ${k + 1} no está definida en el punto inicial")
            se[k] = gradiente(o, x0)?.let { normaInf(it) }?.takeIf { it > 0.0 && it.isFinite() } ?: max(abs(c), 1.0)
        }
        for ((k, o) in oi.withIndex()) {
            val c = o.ev(x0)
            if (!c.isFinite()) return ErrorNumerico.FuncionNoDefinida(null, "la desigualdad ${k + 1} no está definida en el punto inicial")
            si[k] = gradiente(o, x0)?.let { normaInf(it) }?.takeIf { it > 0.0 && it.isFinite() } ?: max(abs(c), 1.0)
        }
        return null
    }

    /** máx |f(x₀ ± L·eᵢ) − f(x₀)| con L = máx(1, ‖x₀‖∞): cuánto cambia f a la distancia típica del problema. */
    private fun sondaEscala(x0: DoubleArray, f0: Double, l: Double): Double {
        var m = 0.0
        val z = x0.copyOf()
        for (i in 0 until n) for (s in doubleArrayOf(1.0, -1.0)) {
            z[i] = x0[i] + s * l
            val v = of.ev(z)
            if (v.isFinite()) m = max(m, abs(v - f0))
            z[i] = x0[i]
        }
        return m
    }

    fun f(x: DoubleArray): Double = of.ev(x) / sf
    fun fOriginal(x: DoubleArray): Double = of.ev(x)
    fun h(x: DoubleArray): DoubleArray = DoubleArray(oe.size) { oe[it].ev(x) / se[it] }
    fun g(x: DoubleArray): DoubleArray = DoubleArray(oi.size) { oi[it].ev(x) / si[it] }
    fun gradF(x: DoubleArray): DoubleArray? = gradiente(of, x)?.let { v -> DoubleArray(n) { v[it] / sf } }

    /** La hessiana de f normalizada (por filas), por diferencias centradas; `null` si f no está definida alrededor de x. */
    fun hessianaF(x: DoubleArray, fNormalizada: Double): DoubleArray? = Diferencias.hessiana(of, x, fNormalizada * sf)?.let { h -> DoubleArray(h.size) { h[it] / sf } }
    fun jacH(x: DoubleArray): List<DoubleArray>? = oe.mapIndexed { k, o -> gradiente(o, x)?.let { v -> DoubleArray(n) { v[it] / se[k] } } ?: return null }
    fun jacG(x: DoubleArray): List<DoubleArray>? = oi.mapIndexed { k, o -> gradiente(o, x)?.let { v -> DoubleArray(n) { v[it] / si[k] } } ?: return null }

    /** ∇²L = ∇²f + Σλᵢ∇²hᵢ + Σμⱼ∇²gⱼ en las unidades ORIGINALES (por filas), por diferencias centradas; `null` si alguna no está definida alrededor de x. */
    fun hessianaLagrangiana(x: DoubleArray, lam: DoubleArray, mu: DoubleArray): DoubleArray? {
        val h = Diferencias.hessiana(of, x, of.ev(x)) ?: return null
        for ((k, o) in oe.withIndex()) if (lam[k] != 0.0) { val hk = Diferencias.hessiana(o, x, o.ev(x)) ?: return null; for (i in h.indices) h[i] += lam[k] * hk[i] }
        for ((k, o) in oi.withIndex()) if (mu[k] != 0.0) { val hk = Diferencias.hessiana(o, x, o.ev(x)) ?: return null; for (i in h.indices) h[i] += mu[k] * hk[i] }
        return h
    }

    /** Las escalas para devolver los multiplicadores en las unidades originales: λ = λ̃·s_f/s_c. */
    fun escalaIgualdad(k: Int) = sf / se[k]
    fun escalaDesigualdad(k: Int) = sf / si[k]

    /** La violación máxima (∞) de las restricciones normalizadas y de las cotas, a partir de valores ya calculados. */
    fun violacionDe(x: DoubleArray, hv: DoubleArray, gv: DoubleArray): Double {
        var v = 0.0
        for (c in hv) v = max(v, abs(c))
        for (c in gv) v = max(v, max(0.0, c))
        for (i in 0 until n) v = max(v, max(lo[i] - x[i], x[i] - hi[i]).coerceAtLeast(0.0))
        return if (v.isNaN()) Double.POSITIVE_INFINITY else v
    }

    fun violacion(x: DoubleArray): Double = violacionDe(x, h(x), g(x))

    /** ¿Cumple x las restricciones hasta tolFactibilidad·(1 + ‖x‖∞)? */
    fun factible(v: Double, x: DoubleArray, op: OpcionesRestringidas) = v <= op.tolFactibilidad * (1.0 + normaInf(x))

    companion object {
        private val H = cbrt(2.220446049250313E-16)

        /** Gradiente por diferencias centradas; donde un lado no está definido (una cota del dominio) se usa la diferencia de un solo lado. `null` si no se puede. */
        fun gradiente(o: Objetivo, x: DoubleArray): DoubleArray? {
            val g = DoubleArray(x.size)
            val f0 by lazy { o.ev(x) }
            for (i in x.indices) {
                val h = H * max(abs(x[i]), 1.0)
                val xi = x[i]
                x[i] = xi + h; val fp = o.ev(x); val hp = x[i] - xi
                x[i] = xi - h; val fm = o.ev(x); val hm = xi - x[i]
                x[i] = xi
                g[i] = when {
                    fp.isFinite() && fm.isFinite() -> (fp - fm) / (hp + hm)
                    fp.isFinite() && f0.isFinite() -> (fp - f0) / hp
                    fm.isFinite() && f0.isFinite() -> (f0 - fm) / hm
                    else -> return null
                }
            }
            return g
        }
    }
}

/** Las comprobaciones previas comunes: punto, cotas (tamaño, NaN y si son compatibles), opciones y, para los métodos de solo cotas, que no haya más restricciones. */
internal fun validarRestringido(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas, nombre: String, soloCotas: Boolean): ErrorNumerico? {
    if (x0.isEmpty() || x0.any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("punto inicial", "hace falta un número finito por variable")
    val n = x0.size
    for ((cota, v) in listOf("inferiores" to p.inferior, "superiores" to p.superior)) {
        if (v != null && v.size != n) return ErrorNumerico.ProblemaIncompatible("hay ${v.size} cotas $cota y $n variables")
        if (v != null && v.any { it.isNaN() }) return ErrorNumerico.ParametroInvalido("cotas $cota", "contienen NaN")
    }
    for (i in 0 until n) {
        val l = p.inferior?.get(i) ?: Double.NEGATIVE_INFINITY
        val u = p.superior?.get(i) ?: Double.POSITIVE_INFINITY
        if (l > u) return ErrorNumerico.ProblemaIncompatible("el problema es infactible: la cota inferior de la variable ${i + 1} (${f3(l)}) es mayor que la superior (${f3(u)})")
    }
    if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * 2.220446049250313E-16 && op.tolerancia < 1.0)) return ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε ≈ 1,8e-15 y 1")
    if (!(op.tolFactibilidad.isFinite() && op.tolFactibilidad >= 8.0 * 2.220446049250313E-16 && op.tolFactibilidad < 1.0)) return ErrorNumerico.ParametroInvalido("tolerancia de factibilidad", "debe estar entre 8·ε ≈ 1,8e-15 y 1")
    if (op.maxIteraciones !in 1..1_000_000) return ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe ser un entero entre 1 y 1 000 000")
    if (soloCotas && !p.soloCotas) {
        return ErrorNumerico.ProblemaIncompatible("$nombre solo admite cotas (l ≤ x ≤ u); para igualdades o desigualdades generales use penalización, Lagrangiano aumentado o SQP")
    }
    return null
}

internal fun infactible(detalle: String): ErrorNumerico = ErrorNumerico.ProblemaIncompatible("el problema parece infactible: $detalle")

/** Fallo con las restricciones aún incumplidas: con su aviso [CodigoAviso.RESTRICCIONES_INCUMPLIDAS] y la última aproximación. */
internal fun falloIncumplidas(pi: ProblemaInterno, x: DoubleArray, v: Double, k: Int, max: Int, traza: TrazaOpt, detalle: String): Resultado<ResultadoRestringido> =
    Resultado.fallo(
        ErrorNumerico.NoConverge(k, max, detalle), Valor.Vector(x), k, pi.evaluaciones,
        listOf(Aviso(CodigoAviso.RESTRICCIONES_INCUMPLIDAS, "Las restricciones siguen incumplidas: violación máxima ${f3(v)} (normalizada); x NO es una solución del problema.")),
        traza.construir(),
    )

internal fun falloNoAcotadaR(pi: ProblemaInterno, x: DoubleArray, k: Int, max: Int, traza: TrazaOpt): Resultado<ResultadoRestringido> =
    Resultado.fallo(
        ErrorNumerico.NoConverge(k, max, "la función parece no estar acotada inferiormente en la región factible: f decrece sin límite al alejarse (‖x‖∞ = ${f3(normaInf(x))}); no hay mínimo", diverge = true),
        Valor.Vector(x), k, pi.evaluaciones, emptyList(), traza.construir(),
    )

/**
 * Cierra un método con éxito: la comprobación KKT ([Kkt]) es OBLIGATORIA e independiente del método (multiplicadores por mínimos cuadrados). Si se cumple, x es un
 * **mínimo local candidato** (no se comprueban las condiciones de segundo orden ni se garantiza el global); si no, se dice qué falla y no se da error estimado.
 */
internal fun cerrarRestringido(
    pi: ProblemaInterno, x: DoubleArray, k: Int, criterio: CriterioParada, metodo: MetodoId, traza: TrazaOpt, avisosPrevios: List<Aviso>, pasoFinal: Double?, ctx: ContextoCalculo,
): Resultado<ResultadoRestringido> {
    traza.punto(x)
    val kkt = Kkt.evaluar(pi, x, ctx)
    val v = pi.violacion(x)
    val avisos = ArrayList(avisosPrevios)
    if (kkt.cumple) {
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "x cumple las condiciones de Karush-Kuhn-Tucker: es un mínimo local candidato (no se comprueban las de segundo orden y no se garantiza que sea el mínimo global)."))
    } else {
        avisos.add(Aviso(CodigoAviso.GENERAL, "x NO cumple las condiciones KKT (${kkt.motivo}): no se puede afirmar que sea un mínimo, ni siquiera local."))
    }
    if (v > 0.0) avisos.add(Aviso(CodigoAviso.GENERAL, "Las restricciones se cumplen hasta ${f3(v)} (violación máxima normalizada por el gradiente de cada restricción)."))
    val error = if (kkt.cumple && pasoFinal != null && pasoFinal.isFinite()) ErrorEstimado(pasoFinal, if (normaInf(x) > 0.0) pasoFinal / normaInf(x) else null, OrigenError.PASO_SUCESIVO) else null
    return Resultado.exito(
        ResultadoRestringido(Valor.Vector(x), pi.fOriginal(x), v, kkt, traza.trayectoria()), criterio, metodo,
        errorEstimado = error,
        residuo = Residuo(kkt.estacionariedad, 1.0, "estacionariedad KKT ‖∇f + Σ multiplicadores·∇restricciones‖∞ relativa"),
        iteraciones = k, evaluaciones = pi.evaluaciones, avisos = avisos,
        comprobacion = Comprobacion("condiciones KKT: estacionariedad, factibilidad, signo de los multiplicadores y complementariedad", kkt.cumple, kkt.estacionariedad),
        traza = traza.construir(),
    )
}

/**
 * Fase de **restauración**: minimiza la violación ψ(x) = ½Σh̃ᵢ² + ½Σmáx(0, g̃ⱼ)² dentro de las cotas. Si ni así se baja de la tolerancia de factibilidad, el problema
 * parece infactible (con lo que se ha podido explorar desde x: es un mínimo local de la violación).
 */
internal fun restaurar(pi: ProblemaInterno, x: DoubleArray, op: OpcionesRestringidas, ctx: ContextoCalculo): Pair<DoubleArray, Double> {
    val psi = { z: DoubleArray -> 0.5 * (pi.h(z).sumOf { it * it } + pi.g(z).sumOf { max(0.0, it).let { m -> m * m } }) }
    val grad = { z: DoubleArray -> gradienteCombinado(pi, z, { it }, { gz -> DoubleArray(gz.size) { max(0.0, gz[it]) } }, conF = false) }
    val r = NucleoCotas.minimizar(psi, x, pi.lo, pi.hi, 1e-12, 2000, ctx, gradienteDado = grad)
    return r.x to pi.violacion(r.x)
}
