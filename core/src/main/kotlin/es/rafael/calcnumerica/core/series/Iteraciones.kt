package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.TodasLasRaices
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** La aplicación que se itera: xₙ₊₁ = g(xₙ, r). Un NaN o un infinito = g no está definida ahí. */
fun interface Aplicacion {
    fun en(x: Double, r: Double): Double
}

/** Estabilidad de un punto fijo (por |g′|) o de un ciclo (por |μ|, su multiplicador). */
enum class Estabilidad {
    /** |g′| < 1: atrae las órbitas cercanas. */
    ESTABLE,

    /** |g′| > 1: las repele. */
    INESTABLE,

    /** |g′| = 1 (dentro del error de la derivada): el criterio lineal no decide; es donde nacen las bifurcaciones. */
    INDIFERENTE,

    /** La derivada no se pudo calcular (g no está definida alrededor del punto). */
    DESCONOCIDA,
}

/** Un punto fijo x* = g(x*) con g′(x*) (`null` si no se pudo calcular). */
class PuntoFijo(val x: Double, val derivada: Double?, val estabilidad: Estabilidad)

/** Un ciclo de período [periodo] (≥ 1; 1 = la órbita converge a un punto fijo), sus puntos en orden creciente y su multiplicador μ = Π g′(cᵢ). */
class Ciclo(val periodo: Int, puntos: DoubleArray, val multiplicador: Double?, val estabilidad: Estabilidad) {
    val puntos: DoubleArray = puntos.sortedArray()
}

/**
 * La órbita x₀, x₁ = g(x₀), …, xₙ ([iterados]), los puntos fijos de g en la ventana [[a], [b]], el ciclo al que llega (si llega a uno de
 * período ≤ [Iteraciones.PERIODO_MAXIMO]) y el exponente de Lyapunov ([lyapunov]; `null` si no se pudo estimar; [superestable] si es −∞).
 */
class Orbita internal constructor(
    val r: Double,
    private val xs: DoubleArray,
    val puntosFijos: List<PuntoFijo>,
    val ciclo: Ciclo?,
    val lyapunov: Double?,
    val superestable: Boolean,
    val a: Double,
    val b: Double,
) : ConSalidas {
    val iterados: DoubleArray get() = xs.copyOf()
    val n: Int get() = xs.size - 1

    override fun salidas(): List<Salida> = buildList {
        add(Salida("xₙ", Valor.Escalar(xs.last())))
        add(Salida("Iterados", Valor.Vector(xs)))
        ciclo?.let { add(Salida("Ciclo", Valor.Vector(it.puntos))) }
        if (puntosFijos.isNotEmpty()) add(Salida("Puntos fijos", Valor.Vector(DoubleArray(puntosFijos.size) { puntosFijos[it].x })))
        lyapunov?.takeIf { it.isFinite() }?.let { add(Salida("λ", Valor.Escalar(it))) }
    }

    override fun toString() = "Orbita(r=$r, n=$n, ciclo=${ciclo?.periodo}, λ=$lyapunov)"
}

/** Entre [rDesde] y [rHasta] (dos valores de la malla con período detectado) el período pasa de [de] a [a]. */
class CambioPeriodo(val de: Int, val a: Int, val rDesde: Double, val rHasta: Double)

/**
 * El diagrama de bifurcación: para cada r de [rs], los puntos dibujados (pares ([puntosR], [puntosX])), el período detectado ([periodos]:
 * [SIN_PERIODO] si no se detecta ninguno ≤ 64, [ESCAPA] si la órbita escapa o sale del dominio) y λ(r) ([lyapunov]: NaN si no se pudo, −∞ si es
 * superestable). [cambios]: dónde cambia el período, encerrado entre dos r de la malla.
 */
class Bifurcacion internal constructor(
    val rs: DoubleArray,
    val periodos: IntArray,
    val lyapunov: DoubleArray,
    val puntosR: DoubleArray,
    val puntosX: DoubleArray,
    val cambios: List<CambioPeriodo>,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filasL = rs.indices.filter { lyapunov[it].isFinite() }.map { doubleArrayOf(rs[it], lyapunov[it]) }
        val filasP = List(puntosR.size) { doubleArrayOf(puntosR[it], puntosX[it]) }
        return listOf(Salida("λ(r)", Valor.Tabla(listOf("r", "λ"), filasL)), Salida("Puntos", Valor.Tabla(listOf("r", "x"), filasP)))
    }

    override fun toString() = "Bifurcacion(${rs.size} valores de r, ${puntosR.size} puntos, cambios=${cambios.map { "${it.de}→${it.a}" }})"

    companion object {
        const val SIN_PERIODO = 0
        const val ESCAPA = -1
    }
}

/**
 * **Iteración de una aplicación** xₙ₊₁ = g(xₙ, r) (fase 19H; Strogatz, *Nonlinear Dynamics and Chaos*, cap. 10; Alligood, Sauer y Yorke, *Chaos*,
 * caps. 1 y 3).
 *
 * - **Puntos fijos** en la ventana: raíces de g(x) − x con «todas las raíces» (fase 3B); su estabilidad por |g′(x*)| (derivada central de 5
 *   puntos, ≈ 1e-12 relativo): < 1 estable, > 1 inestable, = 1 dentro de 1e-7 indiferente (ahí nacen las bifurcaciones: el criterio lineal no
 *   decide).
 * - **Ciclos**: tras [TRANSITORIO_LYAPUNOV] + [MUESTRAS_LYAPUNOV] iteraciones se busca el menor período p ≤ [PERIODO_MAXIMO] con |xₘ₋ⱼ − xₘ₋ⱼ₋ₚ| ≤
 *   tol·escala, se afina con Newton sobre gᵖ(x) − x ((gᵖ)′ = Π g′ por la regla de la cadena) y se reduce al período mínimo (una órbita que se acerca
 *   despacio y alternando a un punto fijo parece un ciclo 2 hasta que Newton la lleva al punto fijo). El multiplicador μ = Π g′(cᵢ) da su estabilidad.
 * - **Exponente de Lyapunov** λ = (1/N) Σ ln|g′(xₖ)| sobre N = [MUESTRAS_LYAPUNOV] iterados tras un transitorio (derivada central de 2 puntos): λ < 0
 *   en un atractor periódico (ln|μ|/p), λ > 0 en el caos (ln 2 en la logística con r = 4), −∞ si algún g′(xₖ) es 0 exacto (superestable).
 *
 * Una órbita que **escapa** (|x| > [ESCAPE]) o sale del dominio de g no se da por buena: es un fallo tipado si ocurre dentro de las n iteraciones
 * pedidas y un aviso (sin ciclo ni λ) si ocurre después. Nada de esto es una prueba: una órbita caótica, o un ciclo de período mayor que 64, sale
 * «sin ciclo detectado».
 */
object Iteraciones {
    const val MAX_ITERACIONES = 10_000
    const val TRANSITORIO_LYAPUNOV = 1_000
    const val MUESTRAS_LYAPUNOV = 100_000
    const val PERIODO_MAXIMO = 64
    const val ESCAPE = 1e150
    const val MAX_VALORES_R = 2000
    const val MAX_TRANSITORIO = 100_000
    const val MAX_PUNTOS = 2000

    private const val EPS = 2.220446049250313e-16
    private const val H5 = 7.4e-4 // ε^(1/5): paso de la derivada de 5 puntos
    private const val H2 = 6.06e-6 // ε^(1/3): paso de la derivada central de 2 puntos
    private const val TOL_ESTABILIDAD = 1e-7
    private const val TOL_CICLO_ORBITA = 1e-9
    private const val TOL_CICLO_DIAGRAMA = 1e-6

    /** «1,234567890» con 10 cifras, para los mensajes. */
    private fun fmt(x: Double): String = if (x == 0.0) "0" else "%.10g".formatearRaiz(x).let { t ->
        if ('e' in t) t else t.trimEnd('0').trimEnd('.')
    }

    private fun invalido(parametro: String, motivo: String) = Resultado.fallo(ErrorNumerico.ParametroInvalido(parametro, motivo))

    private fun fuera(x: Double) = !x.isFinite() || abs(x) > ESCAPE

    /** g′(x) por la fórmula central de 5 puntos (error O(h⁴) + O(ε/h)); con un paso 16 veces menor si la primera no está definida. */
    private fun derivada5(g: Aplicacion, r: Double, x: Double, escala: Double): Double? {
        var h = H5 * max(abs(x), 0.1 * escala).coerceAtLeast(Double.MIN_VALUE * 1e10)
        repeat(2) {
            val d = (g.en(x - 2 * h, r) - 8 * g.en(x - h, r) + 8 * g.en(x + h, r) - g.en(x + 2 * h, r)) / (12 * h)
            if (d.isFinite()) return d
            h /= 16
        }
        return null
    }

    private fun estabilidad(d: Double?): Estabilidad = when {
        d == null -> Estabilidad.DESCONOCIDA
        abs(d) < 1 - TOL_ESTABILIDAD -> Estabilidad.ESTABLE
        abs(d) > 1 + TOL_ESTABILIDAD -> Estabilidad.INESTABLE
        else -> Estabilidad.INDIFERENTE
    }

    /**
     * El ciclo al que llega la cola [cola] de una órbita (sus últimos valores, el último al final), o `null`. Período candidato por repetición
     * dentro de [tol]·[escala], Newton sobre gᵖ(x) − x y período mínimo de los puntos afinados.
     */
    private fun ciclo(g: Aplicacion, r: Double, cola: DoubleArray, escala: Double, tol: Double): Ciclo? {
        val m = cola.size - 1
        val umbral = tol * escala
        var p = 0
        for (q in 1..min(PERIODO_MAXIMO, m)) {
            val repeticiones = min(2 * q, m - q + 1)
            if ((0 until repeticiones).all { j -> abs(cola[m - j] - cola[m - j - q]) <= umbral }) { p = q; break }
        }
        if (p == 0) return null
        // Newton sobre G(x) = gᵖ(x) − x desde el último valor; si se aleja o no mejora, se queda el valor sin afinar
        fun imagen(x: Double): Double { var y = x; repeat(p) { y = g.en(y, r) }; return y }
        val inicio = cola[m]
        val residuoInicial = abs(imagen(inicio) - inicio)
        var x = inicio
        for (k in 0 until 30) {
            var y = x
            var dp = 1.0
            for (i in 0 until p) {
                val d = derivada5(g, r, y, escala) ?: break
                dp *= d
                y = g.en(y, r)
            }
            val gx = y - x
            val den = dp - 1
            if (gx == 0.0 || den == 0.0 || !den.isFinite() || !gx.isFinite()) break
            val paso = gx / den
            val nuevo = x - paso
            if (!nuevo.isFinite() || abs(nuevo - inicio) > 1e-3 * escala) { x = inicio; break }
            x = nuevo
            if (abs(paso) <= 4 * EPS * max(abs(x), EPS * escala)) break
        }
        if (!(abs(imagen(x) - x) <= residuoInicial)) x = inicio
        val pts = DoubleArray(p)
        pts[0] = x
        for (i in 1 until p) pts[i] = g.en(pts[i - 1], r)
        if (pts.any { fuera(it) }) return null
        // el período mínimo: el menor divisor q de p con los puntos repetidos cada q
        val q = (1..p).first { q -> p % q == 0 && (0 until p).all { i -> abs(pts[i] - pts[(i + q) % p]) <= umbral } }
        var mu: Double? = 1.0
        for (i in 0 until q) {
            val d = derivada5(g, r, pts[i], escala)
            mu = if (d == null || mu == null) null else mu * d
        }
        return Ciclo(q, pts.copyOf(q), mu, estabilidad(mu))
    }

    /**
     * La órbita de [x0] con [n] iteraciones (la tabla), los puntos fijos en [[a], [b]] (si los dos son `null`, la ventana abarca los iterados con un
     * 10 % de margen), el ciclo y λ.
     */
    fun orbita(g: Aplicacion, r: Double, x0: Double, n: Int, a: Double?, b: Double?, ctx: ContextoCalculo): Resultado<Orbita> {
        if (n !in 1..MAX_ITERACIONES) return invalido("iteraciones", "deben ser de 1 a $MAX_ITERACIONES")
        if (!x0.isFinite()) return invalido("x₀", "debe ser un número finito")
        if (!r.isFinite()) return invalido("r", "debe ser un número finito")
        if ((a == null) != (b == null)) return invalido("ventana", "da los dos extremos o ninguno")
        if (a != null && b != null && (!a.isFinite() || !b.isFinite() || a == b)) return invalido("ventana", "hace falta un intervalo finito con desde ≠ hasta")
        ctx.reservarCeldas(4L * (n + 1))
        val xs = DoubleArray(n + 1)
        xs[0] = x0
        val total = TRANSITORIO_LYAPUNOV + MUESTRAS_LYAPUNOV
        val avisos = ArrayList<Aviso>()
        var x = x0
        var evaluaciones = 0
        var escapa: Int? = null
        // la escala del problema (paso de las derivadas, tolerancia de los ciclos): la ventana, o los iterados
        var escala = if (a != null && b != null) abs(b - a) else max(abs(x0), Double.MIN_VALUE)
        var sumaL = 0.0
        var compL = 0.0
        var menosInfinito = false
        var sinDerivada = 0
        fun traza(hasta: Int) = Traza(listOf("n", "x(n)", "x(n) − x(n−1)"), List(hasta + 1) { k -> doubleArrayOf(k.toDouble(), xs[k], if (k == 0) Double.NaN else xs[k] - xs[k - 1]) })
        for (k in 1..total) {
            if (k % 1024 == 0) {
                ctx.contarEvaluaciones(evaluaciones); evaluaciones = 0
                ctx.punto()
            }
            if (k == n + 1 && a == null) escala = max(escala, xs.maxOf { abs(it) })
            if (k - 1 >= TRANSITORIO_LYAPUNOV) {
                val h = H2 * max(abs(x), 0.1 * escala).coerceAtLeast(Double.MIN_VALUE * 1e10)
                val d = (g.en(x + h, r) - g.en(x - h, r)) / (2 * h)
                evaluaciones += 2
                when {
                    !d.isFinite() -> sinDerivada++
                    d == 0.0 -> menosInfinito = true
                    else -> {
                        val t = ln(abs(d))
                        val s = sumaL + t
                        compL += if (abs(sumaL) >= abs(t)) (sumaL - s) + t else (t - s) + sumaL
                        sumaL = s
                    }
                }
            }
            val y = g.en(x, r)
            evaluaciones++
            if (fuera(y)) {
                ctx.contarEvaluaciones(evaluaciones)
                if (k <= n) {
                    val t = traza(k - 1)
                    return if (y.isFinite() || y.isInfinite()) {
                        Resultado.fallo(ErrorNumerico.NoConverge(k, n, "la órbita escapa a infinito: |x${sub(k)}| > ${fmt(ESCAPE)}", diverge = true), Valor.Vector(xs.copyOf(k)), k, ctx.evaluaciones, traza = t)
                    } else {
                        Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "g no está definida en x${sub(k - 1)} (iteración $k)"), Valor.Vector(xs.copyOf(k)), k, ctx.evaluaciones, traza = t)
                    }
                }
                escapa = k
                avisos.add(Aviso(CodigoAviso.GENERAL, "La órbita escapa a infinito o sale del dominio de g en la iteración $k: no hay ciclo ni exponente de Lyapunov."))
                break
            }
            x = y
            if (k <= n) xs[k] = y
        }
        ctx.contarEvaluaciones(evaluaciones)
        val va = a ?: run {
            val lo = xs.min(); val hi = xs.max(); val w = if (hi > lo) hi - lo else max(abs(lo), 1.0)
            lo - 0.1 * w
        }
        val vb = b ?: run {
            val lo = xs.min(); val hi = xs.max(); val w = if (hi > lo) hi - lo else max(abs(lo), 1.0)
            hi + 0.1 * w
        }
        val lo = min(va, vb)
        val hi = max(va, vb)
        if (a == null) escala = max(escala, hi - lo)
        // puntos fijos: raíces de g(x) − x en la ventana
        val fijos = ArrayList<PuntoFijo>()
        val tolRaiz = ParametrosRaiz(tolAbs = 1e-14 * (hi - lo), tolRel = 1e-13)
        when (val rr = TodasLasRaices.buscar(FuncionEscalar { t -> g.en(t, r) - t }, lo, hi, tolRaiz, ctx)) {
            is Resultado.Exito -> rr.valor.raices.forEach { raiz ->
                val d = derivada5(g, r, raiz.x, escala)
                fijos.add(PuntoFijo(raiz.x, d, estabilidad(d)))
            }
            is Resultado.Fallo -> avisos.add(
                Aviso(CodigoAviso.GENERAL, if (rr.error is ErrorNumerico.SinRaices) "No hay puntos fijos de g en [${fmt(lo)}, ${fmt(hi)}]." else "Puntos fijos: ${rr.error.mensaje}"),
            )
        }
        var ciclo: Ciclo? = null
        var lyapunov: Double? = null
        if (escapa == null) {
            val cola = DoubleArray(2 * PERIODO_MAXIMO + 1)
            cola[0] = x
            var ok = true
            for (i in 1 until cola.size) {
                cola[i] = g.en(cola[i - 1], r)
                if (fuera(cola[i])) { ok = false; break }
            }
            ctx.contarEvaluaciones(cola.size)
            if (ok) ciclo = ciclo(g, r, cola, max(escala, cola.maxOf { abs(it) }), TOL_CICLO_ORBITA)
            if (ciclo == null) avisos.add(Aviso(CodigoAviso.GENERAL, "No se detecta ningún ciclo de período ≤ $PERIODO_MAXIMO tras $total iteraciones (puede ser caos, un período mayor o una convergencia muy lenta)."))
            when {
                sinDerivada > 0 -> avisos.add(Aviso(CodigoAviso.GENERAL, "g′ no se pudo calcular en $sinDerivada iterados: no hay exponente de Lyapunov."))
                menosInfinito -> avisos.add(Aviso(CodigoAviso.GENERAL, "g′ = 0 en algún iterado: λ = −∞ (órbita superestable)."))
                else -> lyapunov = (sumaL + compL) / MUESTRAS_LYAPUNOV
            }
        }
        val orbita = Orbita(r, xs, fijos.sortedBy { it.x }, ciclo, lyapunov, menosInfinito && sinDerivada == 0 && escapa == null, lo, hi)
        return Resultado.exito(
            orbita, CriterioParada.PasosFijos(n.toLong()), MetodoId.ITERACION_ORBITA,
            iteraciones = n, evaluaciones = ctx.evaluaciones, avisos = avisos, traza = traza(n),
        )
    }

    /** Subíndice de una iteración: x₁₂. */
    private fun sub(k: Int): String = k.toString().map { "₀₁₂₃₄₅₆₇₈₉"[it - '0'] }.joinToString("")

    /**
     * El diagrama de bifurcación: [valoresR] valores de r equiespaciados de [rDesde] a [rHasta]; para cada uno, [transitorio] iteraciones desde
     * [x0] que no se dibujan y [puntos] que sí, con λ(r) sobre esos [puntos] y su período (tolerancia 1e-6, más gruesa que en la órbita).
     */
    fun bifurcacion(g: Aplicacion, rDesde: Double, rHasta: Double, valoresR: Int, x0: Double, transitorio: Int, puntos: Int, ctx: ContextoCalculo): Resultado<Bifurcacion> {
        if (!rDesde.isFinite() || !rHasta.isFinite() || rDesde == rHasta) return invalido("r", "hace falta un intervalo de r finito con desde ≠ hasta")
        if (valoresR !in 2..MAX_VALORES_R) return invalido("valores de r", "deben ser de 2 a $MAX_VALORES_R")
        if (transitorio !in 0..MAX_TRANSITORIO) return invalido("transitorio", "debe ser de 0 a $MAX_TRANSITORIO iteraciones")
        if (puntos !in 1..MAX_PUNTOS) return invalido("puntos por r", "deben ser de 1 a $MAX_PUNTOS")
        if (!x0.isFinite()) return invalido("x₀", "debe ser un número finito")
        ctx.reservarCeldas(2L * valoresR * puntos + 3L * valoresR)
        val rs = DoubleArray(valoresR) { if (it == valoresR - 1) rHasta else rDesde + (rHasta - rDesde) * it / (valoresR - 1) }
        val periodos = IntArray(valoresR)
        val lyap = DoubleArray(valoresR)
        val pr = DoubleArray(valoresR * puntos)
        val px = DoubleArray(valoresR * puntos)
        var usados = 0
        var escapan = 0
        var sinDerivada = 0
        val rec = DoubleArray(puntos)
        for (i in 0 until valoresR) {
            ctx.punto()
            ctx.progreso(i.toDouble() / valoresR, null)
            val r = rs[i]
            var x = x0
            var ok = true
            var ev = 0
            for (t in 1..transitorio) {
                if (t % 4096 == 0) { ctx.contarEvaluaciones(ev); ev = 0; ctx.punto() }
                x = g.en(x, r); ev++
                if (fuera(x)) { ok = false; break }
            }
            var suma = 0.0
            var menosInf = false
            var falla = false
            if (ok) {
                for (k in 0 until puntos) {
                    val h = H2 * max(abs(x), 0.1 * abs(x0)).coerceAtLeast(Double.MIN_VALUE * 1e10)
                    val d = (g.en(x + h, r) - g.en(x - h, r)) / (2 * h)
                    when {
                        !d.isFinite() -> falla = true
                        d == 0.0 -> menosInf = true
                        else -> suma += ln(abs(d))
                    }
                    x = g.en(x, r)
                    ev += 3
                    if (fuera(x)) { ok = false; break }
                    rec[k] = x
                }
            }
            ctx.contarEvaluaciones(ev)
            if (!ok) {
                periodos[i] = Bifurcacion.ESCAPA
                lyap[i] = Double.NaN
                escapan++
                continue
            }
            for (k in 0 until puntos) { pr[usados] = r; px[usados] = rec[k]; usados++ }
            lyap[i] = when {
                falla -> { sinDerivada++; Double.NaN }
                menosInf -> Double.NEGATIVE_INFINITY
                else -> suma / puntos
            }
            val escala = max(rec.maxOf { abs(it) }, abs(x0)).coerceAtLeast(Double.MIN_VALUE)
            periodos[i] = if (puntos >= 3) ciclo(g, r, rec, escala, TOL_CICLO_DIAGRAMA)?.periodo ?: Bifurcacion.SIN_PERIODO else Bifurcacion.SIN_PERIODO
        }
        if (escapan == valoresR) {
            return Resultado.fallo(ErrorNumerico.NoConverge(transitorio, transitorio, "con ningún valor de r la órbita se mantiene acotada y dentro del dominio de g", diverge = true))
        }
        val cambios = ArrayList<CambioPeriodo>()
        var previo = -1
        for (i in 0 until valoresR) {
            if (periodos[i] <= 0) continue
            if (previo >= 0 && periodos[i] != periodos[previo]) cambios.add(CambioPeriodo(periodos[previo], periodos[i], rs[previo], rs[i]))
            previo = i
        }
        val avisos = ArrayList<Aviso>()
        if (escapan > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "En $escapan de los $valoresR valores de r la órbita escapa a infinito o sale del dominio de g: esos r no tienen puntos."))
        if (sinDerivada > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "En $sinDerivada valores de r no se pudo calcular g′: no tienen λ."))
        avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Los cambios de período se localizan entre dos valores de r de la malla (paso ${fmt((rHasta - rDesde) / (valoresR - 1))}); cerca de una bifurcación la órbita converge despacio y puede quedar sin período detectado."))
        val diagrama = Bifurcacion(rs, periodos, lyap, pr.copyOf(usados), px.copyOf(usados), cambios)
        val traza = Traza(listOf("r", "período", "λ"), List(valoresR) { i ->
            doubleArrayOf(rs[i], if (periodos[i] > 0) periodos[i].toDouble() else Double.NaN, lyap[i])
        })
        return Resultado.exito(
            diagrama, CriterioParada.PasosFijos(valoresR.toLong() * (transitorio + puntos)), MetodoId.ITERACION_BIFURCACION,
            iteraciones = valoresR, evaluaciones = ctx.evaluaciones, avisos = avisos, traza = traza,
        )
    }
}
