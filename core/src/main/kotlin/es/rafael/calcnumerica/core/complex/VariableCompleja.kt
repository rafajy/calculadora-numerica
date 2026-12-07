package es.rafael.calcnumerica.core.complex

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.multi.CalculoVectorial
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Rejilla
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.LimitesInfinitos
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fase 25C: una función compleja w = f(z), z = x + iy: devuelve (Re w, Im w), o null si no está definida en z. */
fun interface FuncionDeZ {
    fun evaluar(x: Double, y: Double): DoubleArray?
}

/** Fase 25C: un contorno cerrado recorrido en sentido positivo (antihorario). */
sealed interface ContornoComplejo {
    /** El punto del contorno con parámetro s ∈ [0, 1]. */
    fun punto(s: Double): DoubleArray

    /** Una escala de longitud del contorno (para pasos y tolerancias). */
    val escala: Double

    /** ¿Está (x, y) dentro? */
    fun contiene(x: Double, y: Double): Boolean

    /** |z − c| = r. */
    data class Circulo(val cx: Double, val cy: Double, val r: Double) : ContornoComplejo {
        override fun punto(s: Double) = doubleArrayOf(cx + r * cos(2 * PI * s), cy + r * sin(2 * PI * s))
        override val escala get() = r
        override fun contiene(x: Double, y: Double) = hypot(x - cx, y - cy) < r
    }

    /** El borde de [x0, x1] × [y0, y1]. */
    data class Rectangulo(val x0: Double, val x1: Double, val y0: Double, val y1: Double) : ContornoComplejo {
        private val w get() = x1 - x0
        private val h get() = y1 - y0
        override fun punto(s: Double): DoubleArray {
            val p = 2 * (w + h)
            var d = (s - floor(s)) * p
            if (d < w) return doubleArrayOf(x0 + d, y0)
            d -= w
            if (d < h) return doubleArrayOf(x1, y0 + d)
            d -= h
            if (d < w) return doubleArrayOf(x1 - d, y1)
            d -= w
            return doubleArrayOf(x0, y1 - d)
        }
        override val escala get() = max(w, h)
        override fun contiene(x: Double, y: Double) = x > x0 && x < x1 && y > y0 && y < y1

        /** Los cuatro lados, en orden: (desde, hasta). */
        fun lados(): List<Pair<DoubleArray, DoubleArray>> = listOf(
            doubleArrayOf(x0, y0) to doubleArrayOf(x1, y0), doubleArrayOf(x1, y0) to doubleArrayOf(x1, y1),
            doubleArrayOf(x1, y1) to doubleArrayOf(x0, y1), doubleArrayOf(x0, y1) to doubleArrayOf(x0, y0),
        )
    }

    /** z(t) = (x(t), y(t)) con t ∈ [a, b]; debe ser cerrada (z(a) = z(b)) para los teoremas. */
    class Parametrico(val z: (Double) -> DoubleArray, val a: Double, val b: Double) : ContornoComplejo {
        private val muestra: List<DoubleArray> by lazy { (0..512).map { z(a + (b - a) * it / 512) } }
        override fun punto(s: Double) = z(a + (b - a) * s)
        override val escala: Double get() {
            val xs = muestra.map { it[0] }; val ys = muestra.map { it[1] }
            return max(xs.max() - xs.min(), ys.max() - ys.min())
        }
        override fun contiene(x: Double, y: Double): Boolean {
            var giro = 0.0
            for (k in 0 until muestra.size - 1) {
                val a0 = atan2(muestra[k][1] - y, muestra[k][0] - x)
                val a1 = atan2(muestra[k + 1][1] - y, muestra[k + 1][0] - x)
                var d = a1 - a0
                while (d > PI) d -= 2 * PI
                while (d < -PI) d += 2 * PI
                giro += d
            }
            return abs(giro) > PI
        }
    }
}

/** Un número complejo como resultado: [re] + i[im], con un [nombre] para la salida. */
class IntegralCompleja internal constructor(val re: Double, val im: Double, val nombre: String = "integral") : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida(nombre, Valor.Complejo(re, im)))
    override fun toString() = "IntegralCompleja($re, $im)"
}

/** El residuo de f en un punto y el [orden] del polo (0: regular; −1: parece una singularidad esencial). */
class ResiduoComplejo internal constructor(val re: Double, val im: Double, val orden: Int, val radio: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("residuo", Valor.Complejo(re, im)), Salida("orden", Valor.Escalar(orden.toDouble())))
}

/** Un cero (orden > 0) o un polo (orden < 0) encontrado dentro de un contorno. */
data class PuntoSingular(val re: Double, val im: Double, val orden: Int)

/** Los ceros y polos dentro del contorno, y el [balance] N − P del principio del argumento (contados con su orden). */
class CerosYPolos internal constructor(val balance: Int, val puntos: List<PuntoSingular>) : ConSalidas {
    val ceros: Int get() = puntos.filter { it.orden > 0 }.sumOf { it.orden }
    val polos: Int get() = puntos.filter { it.orden < 0 }.sumOf { -it.orden }
    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("N − P", Valor.Escalar(balance.toDouble())),
        if (puntos.isEmpty()) null else Salida("puntos", Valor.Tabla(listOf("re", "im", "orden"), puntos.map { doubleArrayOf(it.re, it.im, it.orden.toDouble()) })),
    )
}

/**
 * **Variable compleja** (fase 25C, PM06; Ahlfors, *Complex Analysis*, 3.ª ed., cap. 4; Henrici, *Applied and Computational Complex Analysis*,
 * vol. 1; Trefethen y Weideman, «The exponentially convergent trapezoidal rule», SIAM Rev. 56, 2014):
 * - ∮ f dz en un círculo por la regla del trapecio (convergencia exponencial para f analítica en un anillo), y en un rectángulo o un contorno
 *   paramétrico por Gauss-Kronrod;
 * - residuos y orden de un polo por los coeficientes de Laurent (trapecio en un círculo pequeño, como una FFT);
 * - ceros y polos dentro de un contorno: el principio del argumento da N − P (variación del argumento de f a lo largo del contorno) y una
 *   búsqueda en rejilla con Newton y el índice local (variación del argumento en un círculo pequeño) da cada punto con su orden;
 * - integrales reales ∫ℝ f por residuos en el semiplano superior, contrastadas con la 4C;
 * - coloreado de dominio e imagen de una rejilla.
 */
object VariableCompleja {
    private const val MAX_TRAPECIO = 1 shl 18
    private const val MAX_ORDEN = 16
    private fun ctx0(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)

    // ---------- integrales de contorno ----------

    /** ∮ f dz en |z − c| = r con la regla del trapecio de [n] puntos (null si f no está definida en algún nodo). */
    fun trapecioCirculo(f: FuncionDeZ, cx: Double, cy: Double, r: Double, n: Int): DoubleArray? {
        var sr = 0.0; var si = 0.0
        for (j in 0 until n) {
            val t = 2 * PI * j / n
            val c = cos(t); val s = sin(t)
            val w = f.evaluar(cx + r * c, cy + r * s) ?: return null
            if (!w[0].isFinite() || !w[1].isFinite()) return null
            // dz = i r e^{iθ} dθ
            val dzr = -r * s; val dzi = r * c
            sr += w[0] * dzr - w[1] * dzi
            si += w[0] * dzi + w[1] * dzr
        }
        val h = 2 * PI / n
        return doubleArrayOf(sr * h, si * h)
    }

    /** ∮ f dz sobre el [contorno]. */
    fun integral(f: FuncionDeZ, contorno: ContornoComplejo, tolRel: Double = 1e-12, ctx: ContextoCalculo = ctx0()): Resultado<IntegralCompleja> {
        if (!(contorno.escala > 0) || !contorno.escala.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("contorno", "el contorno debe tener tamaño positivo y finito"))
        return when (contorno) {
            is ContornoComplejo.Circulo -> circulo(f, contorno, tolRel, ctx)
            is ContornoComplejo.Rectangulo -> tramos(f, contorno.lados().map { (p, q) -> { t: Double -> doubleArrayOf(p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1])) } to doubleArrayOf(q[0] - p[0], q[1] - p[1]) }, tolRel, ctx)
            is ContornoComplejo.Parametrico -> parametrico(f, contorno, tolRel, ctx)
        }
    }

    private fun circulo(f: FuncionDeZ, c: ContornoComplejo.Circulo, tolRel: Double, ctx: ContextoCalculo): Resultado<IntegralCompleja> {
        var n = 16
        var anterior: DoubleArray? = null
        var evaluaciones = 0L
        while (n <= MAX_TRAPECIO) {
            ctx.punto()
            // nodos: un valor no definido, o uno que domina a los demás (un polo sobre el contorno), es un error
            val valores = (0 until n).map { j -> val t = 2 * PI * j / n; f.evaluar(c.cx + c.r * cos(t), c.cy + c.r * sin(t)) }
            evaluaciones += n
            ctx.contarEvaluaciones(n)
            valores.withIndex().firstOrNull { (_, w) -> w == null || !w[0].isFinite() || !w[1].isFinite() }?.let { (j, _) ->
                return noDefinida(c.punto(j.toDouble() / n), evaluaciones)
            }
            val mods = valores.map { hypot(it!![0], it[1]) }
            val mediana = mods.sorted()[n / 2]
            val jMax = mods.indices.maxBy { mods[it] }
            if (mods[jMax] > 1e10 * max(mediana, Double.MIN_VALUE)) return noDefinida(c.punto(jMax.toDouble() / n), evaluaciones)
            val v = trapecioCirculo(f, c.cx, c.cy, c.r, n)!!
            val escala = 2 * PI * c.r * mods.average()
            val previo = anterior
            if (previo != null) {
                val dif = hypot(v[0] - previo[0], v[1] - previo[1])
                if (dif <= max(tolRel * escala, 64 * 2.220446049250313e-16 * escala)) {
                    return Resultado.exito(
                        IntegralCompleja(v[0], v[1]), CriterioParada.ToleranciaCombinada(0.0, tolRel), MetodoId.COMPLEJA_CONTORNO,
                        errorEstimado = ErrorEstimado(dif, null, OrigenError.DIFERENCIA_ENTRE_MALLAS), evaluaciones = evaluaciones,
                        comprobacion = Comprobacion("el trapecio con la mitad de puntos", true, dif),
                    )
                }
            }
            anterior = v
            n *= 2
        }
        return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "el trapecio no converge con $MAX_TRAPECIO puntos: ¿hay una singularidad muy cerca del contorno?"), anterior?.let { Valor.Complejo(it[0], it[1]) }, evaluaciones = evaluaciones)
    }

    private fun noDefinida(p: DoubleArray, evaluaciones: Long) = Resultado.fallo(
        ErrorNumerico.FuncionNoDefinida(p[0], "f no está definida (o tiene un polo) sobre el contorno, cerca de z = ${FormulaLegible.corto(p[0])} + ${FormulaLegible.corto(p[1])}i"),
        evaluaciones = evaluaciones,
    )

    /** ∫ f(z(t)) z′(t) dt por Gauss-Kronrod sobre cada tramo t ∈ [0, 1] con z′ constante ([tramos] = (z(t), z′)). */
    private fun tramos(f: FuncionDeZ, tramos: List<Pair<(Double) -> DoubleArray, DoubleArray>>, tolRel: Double, ctx: ContextoCalculo): Resultado<IntegralCompleja> {
        var re = 0.0; var im = 0.0; var err = 0.0; var ev = 0L
        for ((z, d) in tramos) {
            for (parte in 0..1) {
                val r = GaussKronrodGlobal.integrar(FuncionEscalar { t ->
                    val p = z(t)
                    val w = f.evaluar(p[0], p[1]) ?: return@FuncionEscalar Double.NaN
                    if (parte == 0) w[0] * d[0] - w[1] * d[1] else w[0] * d[1] + w[1] * d[0]
                }, 0.0, 1.0, ParametrosIntegral(tolRel = max(tolRel, 1e-13)), ctx)
                when (r) {
                    is Resultado.Fallo -> return r
                    is Resultado.Exito -> {
                        if (parte == 0) re += r.valor.valor else im += r.valor.valor
                        err += r.errorEstimado?.absoluto ?: 0.0
                        ev += r.evaluaciones
                    }
                }
            }
        }
        return Resultado.exito(
            IntegralCompleja(re, im), CriterioParada.ToleranciaCombinada(0.0, tolRel), MetodoId.COMPLEJA_CONTORNO,
            errorEstimado = ErrorEstimado(err, null, OrigenError.EMBEBIDO), evaluaciones = ev,
        )
    }

    private fun parametrico(f: FuncionDeZ, c: ContornoComplejo.Parametrico, tolRel: Double, ctx: ContextoCalculo): Resultado<IntegralCompleja> {
        if (!c.a.isFinite() || !c.b.isFinite() || c.a == c.b) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "t va de a a b, finitos y distintos"))
        val L = min(1.0, abs(c.b - c.a))
        var re = 0.0; var im = 0.0; var err = 0.0; var ev = 0L
        for (parte in 0..1) {
            val r = GaussKronrodGlobal.integrar(FuncionEscalar { t ->
                val d = CalculoVectorial.derivada(c.z, t, CalculoVectorial.paso(t, L)) ?: return@FuncionEscalar Double.NaN
                val p = c.z(t)
                val w = f.evaluar(p[0], p[1]) ?: return@FuncionEscalar Double.NaN
                if (parte == 0) w[0] * d[0] - w[1] * d[1] else w[0] * d[1] + w[1] * d[0]
            }, c.a, c.b, ParametrosIntegral(tolRel = max(tolRel, 1e-13)), ctx)
            when (r) {
                is Resultado.Fallo -> return r
                is Resultado.Exito -> {
                    if (parte == 0) re = r.valor.valor else im = r.valor.valor
                    err += r.errorEstimado?.absoluto ?: 0.0
                    ev += r.evaluaciones
                }
            }
        }
        val z0 = c.z(c.a); val z1 = c.z(c.b)
        val avisos = if (hypot(z1[0] - z0[0], z1[1] - z0[1]) > 1e-9 * c.escala) listOf(Aviso(CodigoAviso.GENERAL, "la curva no es cerrada: z(a) ≠ z(b); es una integral de línea, no de contorno")) else emptyList()
        return Resultado.exito(
            IntegralCompleja(re, im), CriterioParada.ToleranciaCombinada(0.0, tolRel), MetodoId.COMPLEJA_CONTORNO,
            errorEstimado = ErrorEstimado(err, null, OrigenError.EMBEBIDO), evaluaciones = ev, avisos = avisos,
        )
    }

    // ---------- residuos ----------

    /**
     * Los coeficientes de Laurent escalados cₖ = aₖ·ρᵏ, k = −[m]…−1, por el trapecio de [n] puntos en |z − z0| = ρ, y el mayor |f| en el
     * círculo; null si f no está definida en algún nodo.
     */
    private fun laurent(f: FuncionDeZ, x0: Double, y0: Double, rho: Double, n: Int, m: Int): Pair<Array<DoubleArray>, Double>? {
        val wr = DoubleArray(n); val wi = DoubleArray(n)
        var maximo = 0.0
        for (j in 0 until n) {
            val t = 2 * PI * j / n
            val w = f.evaluar(x0 + rho * cos(t), y0 + rho * sin(t)) ?: return null
            if (!w[0].isFinite() || !w[1].isFinite()) return null
            wr[j] = w[0]; wi[j] = w[1]
            maximo = max(maximo, hypot(w[0], w[1]))
        }
        // c₋ₖ = (1/n) Σ f_j e^{+ikθ_j}
        val c = Array(m) { kk ->
            val k = kk + 1
            var sr = 0.0; var si = 0.0
            for (j in 0 until n) {
                val t = 2 * PI * ((k.toLong() * j) % n) / n
                val co = cos(t); val s = sin(t)
                sr += wr[j] * co - wi[j] * s
                si += wr[j] * s + wi[j] * co
            }
            doubleArrayOf(sr / n, si / n)
        }
        return c to maximo
    }

    /** Residuo y orden con un radio dado; null si f no está definida en el círculo. */
    private fun residuoCon(f: FuncionDeZ, x0: Double, y0: Double, rho: Double): Triple<DoubleArray, Int, Double>? {
        val n = 128
        val (c, maximo) = laurent(f, x0, y0, rho, n, MAX_ORDEN + 1) ?: return null
        val umbral = 1e-9 * maximo
        var orden = 0
        for (k in MAX_ORDEN + 1 downTo 1) if (hypot(c[k - 1][0], c[k - 1][1]) > umbral) { orden = k; break }
        if (orden > MAX_ORDEN) orden = -1
        // a₋₁ = ρ·c₋₁
        return Triple(doubleArrayOf(rho * c[0][0], rho * c[0][1]), orden, maximo)
    }

    /**
     * El residuo de f en z0 = ([x0], [y0]) y el orden del polo: los coeficientes de Laurent en |z − z0| = ρ. Se contrasta con ρ/2 (si difieren,
     * hay otra singularidad dentro del círculo y se reduce ρ).
     */
    fun residuo(f: FuncionDeZ, x0: Double, y0: Double, radio: Double? = null): Resultado<ResiduoComplejo> {
        if (!x0.isFinite() || !y0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "z0 debe ser finito"))
        var rho = radio ?: (0.1 * max(1.0, hypot(x0, y0)))
        if (!(rho > 0) || !rho.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("radio", "debe ser positivo"))
        repeat(12) {
            val a = residuoCon(f, x0, y0, rho)
            val b = residuoCon(f, x0, y0, rho / 2)
            if (a != null && b != null) {
                val dif = hypot(a.first[0] - b.first[0], a.first[1] - b.first[1])
                val tam = max(hypot(a.first[0], a.first[1]), 1e-9 * a.third * rho)
                if (a.second == b.second && dif <= 1e-8 * tam + 1e-13 * a.third * rho) {
                    val avisos = if (a.second < 0) listOf(Aviso(CodigoAviso.GENERAL, "más de $MAX_ORDEN términos de la parte principal: parece una singularidad esencial")) else emptyList()
                    return Resultado.exito(
                        ResiduoComplejo(a.first[0], a.first[1], a.second, rho), CriterioParada.PasosFijos(2L), MetodoId.COMPLEJA_RESIDUO,
                        errorEstimado = ErrorEstimado(dif, null, OrigenError.DIFERENCIA_ENTRE_MALLAS), evaluaciones = 256L,
                        avisos = avisos, comprobacion = Comprobacion("el mismo cálculo con radio ρ/2", true, dif),
                    )
                }
            }
            rho /= 4
        }
        return Resultado.fallo(ErrorNumerico.NoConverge(12, 12, "el residuo cambia con el radio del círculo: f no está definida cerca de z0 o hay singularidades muy próximas"))
    }

    // ---------- principio del argumento ----------

    /** La variación del argumento de f a lo largo de la curva p(s), s ∈ [0, 1], en vueltas; null si f se anula o no está definida en ella. */
    private fun vueltas(f: FuncionDeZ, p: (Double) -> DoubleArray, ctx: ContextoCalculo): Double? {
        fun w(s: Double): DoubleArray? = p(s).let { f.evaluar(it[0], it[1]) }?.takeIf { it[0].isFinite() && it[1].isFinite() && (it[0] != 0.0 || it[1] != 0.0) }
        var total = 0.0
        val n = 256
        var s0 = 0.0
        var w0 = w(0.0) ?: return null
        for (k in 1..n) {
            ctx.punto()
            val s1 = k.toDouble() / n
            val w1 = w(s1) ?: return null
            total += tramo(::w, s0, w0, s1, w1, 0) ?: return null
            s0 = s1; w0 = w1
        }
        return total / (2 * PI)
    }

    private fun delta(a: DoubleArray, b: DoubleArray): Double = atan2(a[0] * b[1] - a[1] * b[0], a[0] * b[0] + a[1] * b[1])

    private fun tramo(w: (Double) -> DoubleArray?, s0: Double, w0: DoubleArray, s1: Double, w1: DoubleArray, nivel: Int): Double? {
        val d = delta(w0, w1)
        if (abs(d) <= PI / 4) return d
        if (nivel > 40) return null
        val sm = (s0 + s1) / 2
        val wm = w(sm) ?: return null
        val a = tramo(w, s0, w0, sm, wm, nivel + 1) ?: return null
        val b = tramo(w, sm, wm, s1, w1, nivel + 1) ?: return null
        return a + b
    }

    /** El índice local de f en (x, y): la variación del argumento en un círculo de radio [rho] (orden del cero > 0, del polo < 0). */
    private fun indiceLocal(f: FuncionDeZ, x: Double, y: Double, rho: Double, ctx: ContextoCalculo): Int? {
        val v = vueltas(f, { s -> doubleArrayOf(x + rho * cos(2 * PI * s), y + rho * sin(2 * PI * s)) }, ctx) ?: return null
        val k = v.roundToInt()
        return if (abs(v - k) < 0.05) k else null
    }

    /** Newton complejo para un cero de g (derivada por diferencias centradas); null si no converge o sale de [dentro]. */
    private fun newton(g: FuncionDeZ, x0: Double, y0: Double, escala: Double, dentro: (Double, Double) -> Boolean): DoubleArray? {
        var x = x0; var y = y0
        val h = 1e-6 * escala
        for (it in 0 until 200) {
            val w = g.evaluar(x, y) ?: return null
            if (w[0] == 0.0 && w[1] == 0.0) return doubleArrayOf(x, y)
            val a = g.evaluar(x + h, y) ?: return null
            val b = g.evaluar(x - h, y) ?: return null
            val dr = (a[0] - b[0]) / (2 * h); val di = (a[1] - b[1]) / (2 * h)
            val d2 = dr * dr + di * di
            if (d2 == 0.0 || !d2.isFinite()) return null
            val sr = (w[0] * dr + w[1] * di) / d2; val si = (w[1] * dr - w[0] * di) / d2
            x -= sr; y -= si
            if (!x.isFinite() || !y.isFinite() || !dentro(x, y)) return null
            if (hypot(sr, si) <= 1e-15 * max(escala, hypot(x, y))) return doubleArrayOf(x, y)
        }
        return doubleArrayOf(x, y) // convergencia lineal (cero múltiple): el índice local decidirá
    }

    /**
     * Los ceros y polos de f dentro del [contorno], con su orden: N − P por el principio del argumento en el contorno; cada punto por una
     * rejilla de [rejilla]² nodos (mínimos de |f| y de |1/f|), Newton y el índice local. Si la suma de los órdenes no es N − P, se avisa de que
     * la búsqueda no los encontró todos.
     */
    fun cerosYPolos(f: FuncionDeZ, contorno: ContornoComplejo, rejilla: Int = 48, ctx: ContextoCalculo = ctx0()): Resultado<CerosYPolos> {
        val escala = contorno.escala
        if (!(escala > 0) || !escala.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("contorno", "el contorno debe tener tamaño positivo y finito"))
        val balance = vueltas(f, contorno::punto, ctx)
            ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f se anula o no está definida sobre el contorno: el principio del argumento no se puede aplicar"))
        val n = balance.roundToInt()
        if (abs(balance - n) > 0.05) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "la variación del argumento no es un número entero de vueltas (${FormulaLegible.corto(balance)}): ¿f es meromorfa dentro del contorno?"))
        // la caja del contorno
        val muestra = (0..256).map { contorno.punto(it / 256.0) }
        val xMin = muestra.minOf { it[0] }; val xMax = muestra.maxOf { it[0] }
        val yMin = muestra.minOf { it[1] }; val yMax = muestra.maxOf { it[1] }
        val k = rejilla
        val mod = Array(k) { DoubleArray(k) }
        val xs = DoubleArray(k) { xMin + (xMax - xMin) * (it + 0.5) / k }
        val ys = DoubleArray(k) { yMin + (yMax - yMin) * (it + 0.5) / k }
        for (i in 0 until k) for (j in 0 until k) {
            mod[i][j] = if (!contorno.contiene(xs[i], ys[j])) Double.NaN else f.evaluar(xs[i], ys[j])?.let { hypot(it[0], it[1]) }?.takeIf { it.isFinite() } ?: Double.POSITIVE_INFINITY
        }
        ctx.contarEvaluaciones(k * k)
        val inversa = FuncionDeZ { x, y -> f.evaluar(x, y)?.let { w -> val d = w[0] * w[0] + w[1] * w[1]; if (d == 0.0) null else doubleArrayOf(w[0] / d, -w[1] / d) } ?: doubleArrayOf(0.0, 0.0) }
        val candidatos = ArrayList<DoubleArray>()
        for (i in 0 until k) for (j in 0 until k) {
            val m = mod[i][j]
            if (m.isNaN()) continue
            var esMin = true; var esMax = true
            for (di in -1..1) for (dj in -1..1) {
                if (di == 0 && dj == 0) continue
                val ii = i + di; val jj = j + dj
                if (ii !in 0 until k || jj !in 0 until k) continue
                val v = mod[ii][jj]
                if (v.isNaN()) continue
                if (v < m) esMin = false
                if (v > m) esMax = false
            }
            if (esMin && m.isFinite()) newton(f, xs[i], ys[j], escala, contorno::contiene)?.let { candidatos.add(it) }
            if (esMax) newton(inversa, xs[i], ys[j], escala, contorno::contiene)?.let { candidatos.add(it) }
        }
        // sin repetidos
        val unicos = ArrayList<DoubleArray>()
        for (c in candidatos) if (unicos.none { hypot(it[0] - c[0], it[1] - c[1]) < 1e-5 * escala }) unicos.add(c)
        val puntos = ArrayList<PuntoSingular>()
        for (c in unicos) {
            ctx.punto()
            val otros = unicos.filter { it !== c }.minOfOrNull { hypot(it[0] - c[0], it[1] - c[1]) } ?: Double.POSITIVE_INFINITY
            val borde = muestra.minOf { hypot(it[0] - c[0], it[1] - c[1]) }
            val rho = minOf(0.3 * otros, 0.5 * borde, 0.05 * escala)
            val orden = indiceLocal(f, c[0], c[1], rho, ctx) ?: indiceLocal(f, c[0], c[1], rho / 3, ctx) ?: continue
            if (orden != 0) puntos.add(PuntoSingular(c[0], c[1], orden))
        }
        puntos.sortWith(compareBy({ -it.orden.coerceAtLeast(0) }, { it.re }, { it.im }))
        val suma = puntos.sumOf { it.orden }
        val ok = suma == n
        val avisos = if (ok) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "el principio del argumento da N − P = $n, pero los puntos encontrados suman $suma: la búsqueda en la rejilla no los ha encontrado todos (pruebe un contorno más pequeño)"))
        return Resultado.exito(
            CerosYPolos(n, puntos), CriterioParada.PasosFijos(unicos.size.toLong()), MetodoId.COMPLEJA_CEROS_POLOS,
            avisos = avisos, comprobacion = Comprobacion("la suma de los órdenes = N − P del contorno", ok, abs(suma - n).toDouble()),
        )
    }

    // ---------- integrales reales ----------

    /**
     * ∫_{−∞}^{∞} f(x) dx = 2πi Σ Res(f, polos del semiplano superior), si |z·f(z)| → 0 en el semicírculo (f decae como 1/|z|² o más). Los polos se
     * buscan en [−R, R] × (0, R]; se contrasta con la integral directa por cambio de variable (4C).
     */
    fun integralReal(f: FuncionDeZ, R: Double = 10.0, ctx: ContextoCalculo = ctx0()): Resultado<IntegralCompleja> {
        // decaimiento: |z f(z)| en el semicírculo debe bajar al menos 10 veces de R = 1e2 a R = 1e4
        fun maxZf(r: Double): Double = (0..32).maxOf { j -> val t = PI * j / 32; f.evaluar(r * cos(t), r * sin(t))?.let { r * hypot(it[0], it[1]) } ?: Double.POSITIVE_INFINITY }
        val m2 = maxZf(1e2); val m4 = maxZf(1e4)
        if (!(m4 <= 0.1 * m2) && !(m4 == 0.0)) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("f no decae como 1/|z|² en el semiplano superior (|z·f(z)| no tiende a 0): el semicírculo no se anula y el teorema de los residuos no da la integral"))
        }
        val caja = ContornoComplejo.Rectangulo(-R, R, 1e-3 * R, R)
        val cp = cerosYPolos(f, caja, 64, ctx)
        if (cp is Resultado.Fallo) return cp
        cp as Resultado.Exito
        val polos = cp.valor.puntos.filter { it.orden < 0 }
        var sr = 0.0; var si = 0.0
        for (p in polos) {
            val otros = (polos.filter { it !== p }.map { hypot(it.re - p.re, it.im - p.im) } + p.im).min()
            val r = residuo(f, p.re, p.im, 0.3 * otros)
            if (r is Resultado.Fallo) return r
            r as Resultado.Exito
            sr += r.valor.re; si += r.valor.im
        }
        // 2πi (sr + i si) = −2π si + 2πi sr
        val re = -2 * PI * si
        val im = 2 * PI * sr
        val avisos = cp.avisos.toMutableList()
        val directa = LimitesInfinitos.integrar(FuncionEscalar { x -> f.evaluar(x, 0.0)?.get(0) ?: Double.NaN }, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, ParametrosIntegral(tolRel = 1e-10), ctx)
        val comprobacion = (directa as? Resultado.Exito)?.let {
            val d = abs(it.valor.valor - re)
            Comprobacion("la integral directa por cambio de variable (4C)", d <= 1e-7 * max(abs(re), 1e-300) + 10 * (it.errorEstimado?.absoluto ?: 0.0), d)
        }
        if (directa is Resultado.Fallo) avisos.add(Aviso(CodigoAviso.GENERAL, "la integral directa (4C) no se pudo calcular para contrastar: ${directa.error.mensaje}"))
        if (abs(im) > 1e-10 * max(abs(re), 1e-300)) avisos.add(Aviso(CodigoAviso.GENERAL, "la parte imaginaria no es nula: ¿f no es real en el eje real?"))
        if (comprobacion != null && !comprobacion.superada) avisos.add(Aviso(CodigoAviso.GENERAL, "no coincide con la integral directa: puede haber polos fuera de [−R, R] × (0, R] o muy cerca del eje real"))
        return Resultado.exito(
            IntegralCompleja(re, im), CriterioParada.PasosFijos(polos.size.toLong()), MetodoId.COMPLEJA_INTEGRAL_REAL, avisos = avisos, comprobacion = comprobacion,
        )
    }

    // ---------- gráficos ----------

    /** El color de w: tono = argumento (rojo en 0, verde en 2π/3, azul en 4π/3) y brillo en bandas de log₂|w| (curvas de nivel del módulo). */
    fun color(w: DoubleArray?): Int {
        if (w == null || !w[0].isFinite() || !w[1].isFinite()) return 0xFF9E9E9E.toInt()
        val m = hypot(w[0], w[1])
        if (m == 0.0) return 0xFF000000.toInt()
        var h = atan2(w[1], w[0]) / (2 * PI)
        if (h < 0) h += 1.0
        val banda = ln(m) / ln(2.0)
        val f = banda - floor(banda)
        val v = 0.62 + 0.38 * f
        val s = 0.85
        val (r, g, b) = hsv(h, s, v)
        return (0xFF shl 24) or ((r * 255).roundToInt() shl 16) or ((g * 255).roundToInt() shl 8) or (b * 255).roundToInt()
    }

    private fun hsv(h: Double, s: Double, v: Double): Triple<Double, Double, Double> {
        val i = floor(h * 6).toInt() % 6
        val f = h * 6 - floor(h * 6)
        val p = v * (1 - s); val q = v * (1 - f * s); val t = v * (1 - (1 - f) * s)
        return when (i) { 0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t); 3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q) }
    }

    /** El coloreado de dominio de f en [x0, x1] × [y0, y1] con [n] × [n] celdas. */
    fun coloreado(f: FuncionDeZ, x0: Double, x1: Double, y0: Double, y1: Double, n: Int = 160, marcas: List<PuntoSingular> = emptyList()): PlotScene {
        val colores = IntArray(n * n)
        for (fila in 0 until n) {
            val y = y0 + (y1 - y0) * (fila + 0.5) / n
            for (col in 0 until n) colores[fila * n + col] = color(f.evaluar(x0 + (x1 - x0) * (col + 0.5) / n, y))
        }
        val prim = ArrayList<Primitiva>()
        prim.add(Rejilla(x0, x1, y0, y1, n, n, colores))
        val ceros = marcas.filter { it.orden > 0 }; val polos = marcas.filter { it.orden < 0 }
        if (ceros.isNotEmpty()) prim.add(Puntos(DoubleArray(ceros.size) { ceros[it].re }, DoubleArray(ceros.size) { ceros[it].im }, 0xFFFFFFFF.toInt(), 5f))
        if (polos.isNotEmpty()) prim.add(Puntos(DoubleArray(polos.size) { polos[it].re }, DoubleArray(polos.size) { polos[it].im }, 0xFF000000.toInt(), 5f))
        return PlotScene(prim, EjeSpec("Re z", min = x0, max = x1), EjeSpec("Im z", min = y0, max = y1))
    }

    /** El contorno como polilínea, para dibujarlo encima del coloreado. */
    fun polilineaContorno(c: ContornoComplejo): Polilinea {
        val p = (0..400).map { c.punto(it / 400.0) }
        return Polilinea(DoubleArray(p.size) { p[it][0] }, DoubleArray(p.size) { p[it][1] }, 0xFFFFFFFF.toInt(), 2f)
    }

    /** La imagen por f de las rectas x = cte. (azul) e y = cte. (naranja) de una rejilla de [n] × [n] celdas en [x0, x1] × [y0, y1]. */
    fun imagenRejilla(f: FuncionDeZ, x0: Double, x1: Double, y0: Double, y1: Double, n: Int = 10): PlotScene {
        val m = 16 * n
        val prim = ArrayList<Primitiva>()
        fun linea(p: (Double) -> DoubleArray, color: Int) {
            val xs = DoubleArray(m + 1); val ys = DoubleArray(m + 1)
            for (k in 0..m) {
                val z = p(k.toDouble() / m)
                val w = f.evaluar(z[0], z[1])?.takeIf { it[0].isFinite() && it[1].isFinite() && hypot(it[0], it[1]) < 1e12 }
                xs[k] = w?.get(0) ?: Double.NaN; ys[k] = w?.get(1) ?: Double.NaN
            }
            prim.add(Polilinea(xs, ys, color, 1.4f))
        }
        for (i in 0..n) { val x = x0 + (x1 - x0) * i / n; linea({ s -> doubleArrayOf(x, y0 + (y1 - y0) * s) }, 0xFF1F4E8C.toInt()) }
        for (j in 0..n) { val y = y0 + (y1 - y0) * j / n; linea({ s -> doubleArrayOf(x0 + (x1 - x0) * s, y) }, 0xFFE65100.toInt()) }
        return PlotScene(prim, EjeSpec("Re w"), EjeSpec("Im w"))
    }
}
